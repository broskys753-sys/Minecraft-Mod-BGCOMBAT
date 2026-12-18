package dev.bgblades.client;

import dev.bgblades.CombatHooks;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.DashDirection;
import dev.bgblades.combat.PlayerStateManager;
import dev.bgblades.combat.data.AttackDefinition;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * The local player's side: input, PREDICTION of the server state machine (same PlayerStateManager rules,
 * same config timings), dash movement, and reconciliation with the server answers.
 */
public final class ClientCombatController {
    public static final ClientCombatController INSTANCE = new ClientCombatController();
    private static final int INPUT_BUFFER_TICKS = 4;

    /** Transformed (key V): the blades are out and the Battlegrounds mode is on. */
    private boolean combatModeEnabled = false;
    private boolean active;

    private long clientTicks;
    private CombatStateType type = CombatStateType.IDLE;
    private int stateTicks;
    private int stateDuration = -1;
    private AttackDefinition attack;
    private int nextComboIndex;
    private long comboExpiresAt;
    private final long[] dashReadyAt = new long[DashDirection.values().length];
    private Vec3 dashVector = Vec3.ZERO;
    private DashDirection dashDir = DashDirection.FORWARD;
    private long blockAllowedAt;
    private int hoverTicks;
    private float guard = -1;

    private int seq;
    private int predictedSeq = -1;
    private CombatAction predictedAction;
    private int m1BufferAge = -1;
    private boolean sentBlockHeld;
    private int stepTicks;
    private Vec3 stepVector = Vec3.ZERO;

    private ClientCombatController() {}

    // ================================================================== queries
    public boolean isActive() { return active; }

    /** Battlegrounds mode switched on with the toggle key (independently of the item in hand). */
    public boolean isCombatModeEnabled() { return combatModeEnabled; }

    public CombatStateType type() { return type; }

    public boolean isBlockingVisual() {
        return active && (type == CombatStateType.BLOCKING || type == CombatStateType.BLOCK_STAGGER);
    }

    public boolean isMovementLocked() { return type.isIncapacitated(); }

    public float guard() { return guard < 0 ? CombatConfig.get().guardMax : guard; }

    public float dashCooldownFraction(DashDirection dir) {
        long remaining = dashReadyAt[dir.ordinal()] - clientTicks;
        if (remaining <= 0) return 0f;
        return Mth.clamp(remaining / (float) Math.max(1, dir.cooldown(CombatConfig.get())), 0f, 1f);
    }

    /** Seconds left before the dash in this direction is ready again (0 = ready). */
    public float dashCooldownSeconds(DashDirection dir) {
        long remaining = dashReadyAt[dir.ordinal()] - clientTicks;
        return remaining <= 0 ? 0f : remaining / 20f;
    }

    // ================================================================== lifecycle
    public void reset() {
        combatModeEnabled = false;
        BladeClient.clear();
        active = false;
        type = CombatStateType.IDLE;
        stateTicks = 0;
        stateDuration = -1;
        attack = null;
        nextComboIndex = 0;
        comboExpiresAt = 0;
        Arrays.fill(dashReadyAt, 0);
        blockAllowedAt = 0;
        hoverTicks = 0;
        guard = -1;
        predictedSeq = -1;
        predictedAction = null;
        m1BufferAge = -1;
        sentBlockHeld = false;
        stepTicks = 0;
    }

    public void syncCombatMode() {
        if (Minecraft.getInstance().getConnection() == null) return;
        NetworkManager.sendToServer(new NetworkManager.CombatModeMsg(combatModeEnabled));
    }

    /** The vanilla attack key was pressed while combat mode is active. */
    public void interceptAttack() {
        if (active) m1BufferAge = 0;
    }

    // ================================================================== tick (START of client tick)
    public void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) return;
        clientTicks++;
        CombatConfig cfg = CombatConfig.get();
        boolean inGui = mc.screen != null;

        while (KeybindManager.TRANSFORM.consumeClick()) {
            if (!inGui) toggleTransform(player, cfg);
        }
        while (KeybindManager.CHARACTER.consumeClick()) {
            if (inGui) continue;
            if (combatModeEnabled) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.bgblades.character_transformed"), true);
            } else {
                NetworkManager.sendToServer(new NetworkManager.SelectCharacterMsg(ClientCharacters.of(player).next().ordinal()));
            }
        }
        // (no regeneration key any more: cut limbs grow back by themselves 15 s after they were lost)
        while (KeybindManager.REGEN.consumeClick()) { }

        boolean wasActive = active;
        active = combatModeEnabled && player.isAlive() && !player.isSpectator()
                && !CombatHooks.isEpicFightBattleMode(player)
                && !ClientLimbs.cannotFight(player) // down, regenerating, or no arms left
                && (!cfg.requireEmptyHand || player.getMainHandItem().isEmpty());
        if (!active && wasActive) {
            if (type == CombatStateType.BLOCKING) setType(CombatStateType.IDLE, -1);
            if (predictedAction != null && predictedAction.isAttack()) AnimationSystem.stopAction(player);
            m1BufferAge = -1;
        }

        // predicted timeline
        stateTicks++;
        switch (type) {
            case ATTACKING -> {
                if (attack == null || stateTicks >= attack.totalTicks()) {
                    if (attack != null && attack.action().isFinisher()) {
                        setType(CombatStateType.ENDLAG, cfg.comboEndlagTicks);
                        nextComboIndex = 0;
                    } else {
                        setType(CombatStateType.IDLE, -1);
                    }
                }
            }
            case DASHING, HITSTUN, BLOCK_STAGGER, GUARD_BROKEN, KNOCKDOWN, ENDLAG -> {
                if (stateDuration >= 0 && stateTicks >= stateDuration) {
                    setType(type == CombatStateType.BLOCK_STAGGER && sentBlockHeld ? CombatStateType.BLOCKING : CombatStateType.IDLE, -1);
                }
            }
            default -> {
            }
        }
        if (guard < 0) guard = cfg.guardMax;
        if (!isBlockingVisual() && guard < cfg.guardMax) guard = Math.min(cfg.guardMax, guard + cfg.guardRegenPerSecond / 20f);

        applyMovement(player, cfg);

        if (!active) {
            sendBlock(false);
            // drain our own keys so they do not fire later - but with no arms left, the impale rush still runs
            boolean armlessRush = combatModeEnabled && player.isAlive() && !player.isSpectator() && !ClientLimbs.isDowned(player)
                    && !CombatHooks.isEpicFightBattleMode(player) && ClientLimbs.cannotFight(player)
                    && (!cfg.requireEmptyHand || player.getMainHandItem().isEmpty()) && !ClientRush.isBusy(player);
            while (KeybindManager.DASH.consumeClick()) { }
            while (KeybindManager.ABILITY_1.consumeClick()) { }
            while (KeybindManager.ABILITY_2.consumeClick()) { }
            while (KeybindManager.ABILITY_3.consumeClick()) { }
            while (KeybindManager.ABILITY_4.consumeClick()) { }
            return;
        }

        // block key F also swaps hands in vanilla: swallow the swap while in combat mode
        while (mc.options.keySwapOffhand.consumeClick()) { }

        // the dark wings: nothing else - but in flight G again is the dive
        if (ClientWings.isBusy(player) || ClientLeap.isBusy(player) || ClientSpin.isBusy(player) || ClientMkStorm.isBusy(player) || ClientMkReaper.isBusy(player) || ClientMkCounter.isBusy(player)
                || dev.bgblades.client.fx.SeiranFx.isBusy(player)) {
            while (KeybindManager.DASH.consumeClick()) { }
            while (KeybindManager.ABILITY_1.consumeClick()) { }
            while (KeybindManager.ABILITY_2.consumeClick()) { }
            while (KeybindManager.ABILITY_3.consumeClick()) { }
            while (KeybindManager.ABILITY_4.consumeClick()) {
                if (!inGui && ClientWings.isFlying(player) && !ClientLeap.isBusy(player) && !ClientSpin.isBusy(player)) {
                    seq++;
                    NetworkManager.sendToServer(new NetworkManager.AbilityMsg(3, seq));
                }
            }
            m1BufferAge = -1;
            sendBlock(false);
            if (type == CombatStateType.BLOCKING) setType(CombatStateType.IDLE, -1);
            return;
        }
        // in the middle of the impale: nothing else
        if (ClientImpale.isBusy(player) || ClientTendrils.isBusy(player) || ClientRush.isBusy(player) || ClientCounter.isBusy(player) || ClientForest.isBusy(player) || ClientFlurry.isBusy(player)
                || ClientSlash.isBusy(player) || ClientSky.isBusy(player) || ClientMkStrike.isBusy(player)) {
            while (KeybindManager.DASH.consumeClick()) { }
            while (KeybindManager.ABILITY_1.consumeClick()) { }
            while (KeybindManager.ABILITY_2.consumeClick()) { }
            while (KeybindManager.ABILITY_3.consumeClick()) { }
            while (KeybindManager.ABILITY_4.consumeClick()) { }
            m1BufferAge = -1;
            sendBlock(false);
            if (type == CombatStateType.BLOCKING) setType(CombatStateType.IDLE, -1);
            return;
        }
        while (KeybindManager.ABILITY_1.consumeClick()) {
            if (!inGui) trySlash(player);
        }
        while (KeybindManager.ABILITY_2.consumeClick()) {
            if (!inGui) trySpin(player);
        }
        while (KeybindManager.ABILITY_3.consumeClick()) {
            if (!inGui) tryLeap(player);
        }
        while (KeybindManager.ABILITY_4.consumeClick()) {
            if (!inGui) tryWings(player);
        }

        boolean blockDown = !inGui && KeybindManager.BLOCK.isDown();
        sendBlock(blockDown);
        if (blockDown && clientTicks >= blockAllowedAt
                && (type == CombatStateType.IDLE || type == CombatStateType.ATTACKING)
                && PlayerStateManager.canStartBlock(type, stateTicks, attack)) {
            setType(CombatStateType.BLOCKING, -1);
        } else if (!blockDown && type == CombatStateType.BLOCKING) {
            setType(CombatStateType.IDLE, -1);
        }

        while (KeybindManager.DASH.consumeClick()) {
            if (!inGui) tryDash(player, cfg);
        }
        // forward dash into a target: the dash ends in a lunging blade slash (validated by the server)
        if (type == CombatStateType.DASHING && dashDir == DashDirection.FORWARD && cfg.dashSlashEnabled && stateTicks >= 1
                && (dashSlashTarget(mc, player, cfg) != null
                    || (ClientCharacters.isMalakor(player) && stateTicks >= cfg.mkDashCutAt))) {
            startDashSlash(player);
        }

        // M1: press is buffered (InteractionKeyMappingTriggered), holding the key keeps the combo going
        if (!inGui && mc.options.keyAttack.isDown() && m1BufferAge < 0
                && PlayerStateManager.canStartM1(type, stateTicks, attack)) {
            m1BufferAge = 0;
        }
        if (m1BufferAge >= 0) {
            if (PlayerStateManager.canStartM1(type, stateTicks, attack)) {
                startM1(mc, player, cfg);
                m1BufferAge = -1;
            } else if (++m1BufferAge > INPUT_BUFFER_TICKS || !PlayerStateManager.canBufferM1(type)) {
                m1BufferAge = -1;
            }
        }
    }

    private void setType(CombatStateType t, int duration) {
        type = t;
        stateTicks = 0;
        stateDuration = duration;
        if (t != CombatStateType.ATTACKING) attack = null;
    }

    private void sendBlock(boolean held) {
        if (held == sentBlockHeld) return;
        sentBlockHeld = held;
        NetworkManager.sendToServer(new NetworkManager.BlockMsg(held));
    }

    private void startM1(Minecraft mc, LocalPlayer player, CombatConfig cfg) {
        if (clientTicks > comboExpiresAt) nextComboIndex = 0;
        boolean airborne = !player.onGround() && !player.isInWater();
        boolean jumpHeld = mc.options.keyJump.isDown();
        int index = nextComboIndex;
        CombatAction action = CombatAction.attackFor(index, airborne, jumpHeld).forCharacter(ClientCharacters.of(player));
        AttackDefinition def = AttackDefinition.of(action, ClientLimbs.oneArmRight(player) != null);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = (index + 1) % 4;
        comboExpiresAt = clientTicks + def.totalTicks() + cfg.comboResetTicks;

        seq++;
        predictedSeq = seq;
        predictedAction = action;
        NetworkManager.sendToServer(new NetworkManager.M1Msg(seq, airborne, jumpHeld));

        float rad = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        if (action == CombatAction.M1_4_AIR_KICK) {
            // the flying kick happens in the air: jump if the jump key was pressed on the ground this tick,
            // and hang a little so the kick reads before landing
            if (player.onGround()) player.jumpFromGround();
            // the flip carries the player a little forward, onto the target
            float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
            Vec3 v0 = player.getDeltaMovement();
            player.setDeltaMovement(v0.x - Mth.sin(yawRad) * 0.28, v0.y, v0.z + Mth.cos(yawRad) * 0.28);
            hoverTicks = Math.max(hoverTicks, cfg.airHoverTicks);
        } else if (airborne) {
            hoverTicks = Math.max(hoverTicks, cfg.airHoverTicks / 2);
        } else {
            stepVector = forward.scale(cfg.m1StepForward * (action.isFinisher() ? 1.6 : 1.0));
            stepTicks = 2;
        }
        AnimationSystem.playAction(player, action);
        EffectsManager.onAction(player, action);
    }

    /**
     * Key V: the transformation (the blades burst out of the forearms, the horns out of the forehead: a short
     * animation during which nothing else can be done), or back to normal (they sink back in).
     */
    private void toggleTransform(LocalPlayer player, CombatConfig cfg) {
        if (!combatModeEnabled) {
            if (!player.isAlive() || player.isSpectator() || type.isIncapacitated() || type == CombatStateType.ATTACKING
                    || type == CombatStateType.DASHING) return;
            combatModeEnabled = true;
            syncCombatMode();
            AttackDefinition def = AttackDefinition.of(CombatAction.TRANSFORM.forCharacter(ClientCharacters.of(player)));
            setType(CombatStateType.ATTACKING, def.totalTicks());
            attack = def;
            nextComboIndex = 0;
            m1BufferAge = -1;
            predictedSeq = -1;
            predictedAction = CombatAction.TRANSFORM;
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(0, v.y, 0);
            AnimationSystem.playAction(player, CombatAction.TRANSFORM);
            BladeClient.onLocalTransform(player, true);
        } else {
            if (type == CombatStateType.ATTACKING && attack != null
                    && (attack.action() == CombatAction.TRANSFORM || attack.action() == CombatAction.MK_TRANSFORM
                    || attack.action() == CombatAction.KR_TRANSFORM || attack.action() == CombatAction.SR_TRANSFORM)) return;
            combatModeEnabled = false;
            syncCombatMode();
            if (type == CombatStateType.ATTACKING || type == CombatStateType.BLOCKING) setType(CombatStateType.IDLE, -1);
            AnimationSystem.playAction(player, CombatAction.RETRACT);
            BladeClient.onLocalTransform(player, false);
        }
    }

    /** True while the local player is transformed (blades out). */
    public boolean isTransformed() { return combatModeEnabled; }

    private void tryDash(LocalPlayer player, CombatConfig cfg) {
        if (!PlayerStateManager.canStartDash(type, stateTicks, attack)) return;
        if (player.isFallFlying() || player.isPassenger()) return;
        DashDirection dir = readDashDirection(player);
        if (clientTicks < dashReadyAt[dir.ordinal()]) return;

        setType(CombatStateType.DASHING, dir.duration(cfg));
        dashDir = dir;
        dashVector = dir.vector(player.getYRot()).scale(dir.speed(cfg));
        long readyAt = clientTicks + dir.cooldown(cfg);
        if (cfg.dashSharedCooldown) {
            Arrays.fill(dashReadyAt, readyAt);
        } else {
            dashReadyAt[dir.ordinal()] = readyAt;
            if (dir == DashDirection.LEFT) dashReadyAt[DashDirection.RIGHT.ordinal()] = readyAt;
            if (dir == DashDirection.RIGHT) dashReadyAt[DashDirection.LEFT.ordinal()] = readyAt;
        }
        m1BufferAge = -1;
        seq++;
        predictedSeq = seq;
        CombatAction dashAction = dir.action.forCharacter(ClientCharacters.of(player));
        predictedAction = dashAction;
        NetworkManager.sendToServer(new NetworkManager.DashMsg(seq, dir.ordinal()));
        AnimationSystem.playAction(player, dashAction);
        EffectsManager.onAction(player, dashAction);
    }

    /** The nearest living target right in front of the dashing player (within dashSlashTriggerRange), or null. */
    private static net.minecraft.world.entity.LivingEntity dashSlashTarget(Minecraft mc, LocalPlayer player, CombatConfig cfg) {
        float rad = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        net.minecraft.world.phys.AABB box = player.getBoundingBox().expandTowards(fwd.scale(cfg.dashSlashTriggerRange)).inflate(0.25, 0.1, 0.25);
        net.minecraft.world.entity.LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (net.minecraft.world.entity.LivingEntity e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isSpectator() && e.isAttackable()
                        && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)
                        && !(e instanceof net.minecraft.world.entity.player.Player p && p.isCreative()))) {
            Vec3 to = new Vec3(e.getX() - player.getX(), 0, e.getZ() - player.getZ());
            double d = to.length();
            if (d > 1e-3 && to.scale(1 / d).dot(fwd) < 0.35) continue; // not in front
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    private void startDashSlash(LocalPlayer player) {
        CombatAction action = CombatAction.DASH_SLASH.forCharacter(ClientCharacters.of(player));
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = 0;
        m1BufferAge = -1;
        seq++;
        predictedSeq = seq;
        predictedAction = action;
        NetworkManager.sendToServer(new NetworkManager.DashMsg(seq, NetworkManager.DASH_SLASH_CODE));
        // the run stops on the target: the body plants and cuts (Malakor's X cut keeps some of the rush)
        Vec3 v = player.getDeltaMovement();
        double keep = action == CombatAction.MK_DASH_X ? 0.55 : 0.15;
        player.setDeltaMovement(v.x * keep, v.y, v.z * keep);
        stepTicks = 0;
        AnimationSystem.playAction(player, action);
        EffectsManager.onAction(player, action);
    }

    /** Ability 1 - impale: asked to the server (it checks the reach and runs the whole thing). */
    /** Ability 1 - shadow slash: the stance asked to the server; ClientSlash tells it when the key is let go. */
    private void trySlash(LocalPlayer player) {
        if (ClientCharacters.isMalakor(player)) {
            tryMkStrike(player);
            return;
        }
        if (ClientCharacters.isSeiran(player)) {
            // Seiran's ability 1 - the barrage: asked to the server (it finds the target and runs it all)
            if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
            if (dev.bgblades.client.fx.SeiranFx.cooldownLeft() > 0 || dev.bgblades.client.fx.SeiranFx.isBusy(player)) return;
            seq++;
            NetworkManager.sendToServer(new NetworkManager.AbilityMsg(0, seq));
            return;
        }
        if (ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.BLADES) return;
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientSlash.cooldownLeft() > 0 || ClientSlash.isBusy(player)) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(0, seq));
    }

    /** Malakor's ability 1 - the eye gouge: asked to the server (it runs the whole thing). Needs both arms. */
    private void tryMkStrike(LocalPlayer player) {
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientMkStrike.cooldownLeft() > 0 || ClientMkStrike.isBusy(player)) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT
                || ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_L, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(0, seq));
    }

    /** Ability 3 - impale rush: asked to the server (it runs the stance, the catch and the throw; ClientRush drives the run). */
    private void tryRush(LocalPlayer player) {
        if (ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.BLADES) return;
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientRush.cooldownLeft() > 0) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(2, seq));
    }

    /** Ability 3 - the dark leap: asked to the server (on the ground, both arms; the jump is flown by ClientLeap). */
    /** Malakor's ability 3 - the reaping: asked to the server. Needs both arms. */
    private void tryMkReaper(LocalPlayer player) {
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientMkReaper.cooldownLeft() > 0 || ClientMkReaper.isBusy(player) || ClientMkStrike.isBusy(player) || ClientMkStorm.isBusy(player)) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT
                || ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_L, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(2, seq));
    }

    private void tryLeap(LocalPlayer player) {
        if (ClientCharacters.isMalakor(player)) {
            tryMkReaper(player);
            return;
        }
        if (ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.BLADES) return;
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientLeap.cooldownLeft() > 0 || ClientLeap.isBusy(player) || !player.onGround()) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT
                || ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_L, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(2, seq));
    }

    /** Ability 4 - the dark wings: asked to the server (it runs the sprouting and the rise; the flight is ours). */
    /** Malakor's ability 4 - the counter: asked to the server. Needs both arms. */
    private void tryMkCounter(LocalPlayer player) {
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientMkCounter.cooldownLeft() > 0 || ClientMkCounter.isBusy(player) || ClientMkStrike.isBusy(player) || ClientMkStorm.isBusy(player)
                || ClientMkReaper.isBusy(player)) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT
                || ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_L, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(3, seq));
    }

    private void tryWings(LocalPlayer player) {
        if (ClientCharacters.isMalakor(player)) {
            tryMkCounter(player);
            return;
        }
        if (ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.BLADES) return;
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientWings.cooldownLeft() > 0 || ClientWings.isBusy(player)) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(3, seq));
    }

    /** Ability 4 (old) - blade flurry: asked to the server (it runs the whole thing). Both arms. */
    private void tryFlurry(LocalPlayer player) {
        if (ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.BLADES) return;
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientFlurry.cooldownLeft() > 0) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT
                || ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_L, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(3, seq));
    }

    /** Malakor's ability 2 - the storm of cuts: asked to the server (it runs the whole thing). Needs both arms. */
    private void tryMkStorm(LocalPlayer player) {
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientMkStorm.cooldownLeft() > 0 || ClientMkStorm.isBusy(player) || ClientMkStrike.isBusy(player)) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT
                || ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_L, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(1, seq));
    }

    /** Ability 2 - the black whirl: asked to the server (it turns him and deals the blow). Needs both arms. */
    private void trySpin(LocalPlayer player) {
        if (ClientCharacters.isMalakor(player)) {
            tryMkStorm(player);
            return;
        }
        if (ClientCharacters.isSeiran(player)) {
            // 0.63: Seiran's ability 2 - the 0.59 barrage
            if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
            if (dev.bgblades.client.fx.SeiranFx.cooldown2Left() > 0 || dev.bgblades.client.fx.SeiranFx.isBusy(player)) return;
            seq++;
            NetworkManager.sendToServer(new NetworkManager.AbilityMsg(1, seq));
            return;
        }
        if (ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.BLADES) return;
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientSpin.cooldownLeft() > 0 || ClientSpin.isBusy(player)) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT
                || ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_L, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(1, seq));
    }

    /** Ability 2 (old) - sky skewer: asked to the server (it kicks, launches and runs the whole thing). Needs both arms, on the ground. */
    private void trySky(LocalPlayer player) {
        if (ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.BLADES) return;
        if (type != CombatStateType.IDLE && type != CombatStateType.ENDLAG) return;
        if (ClientSky.cooldownLeft() > 0 || !player.onGround()) return;
        if (ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_R, 0f) != dev.bgblades.combat.LimbSystem.INTACT
                || ClientLimbs.shownCut(player, dev.bgblades.combat.LimbSystem.ARM_L, 0f) != dev.bgblades.combat.LimbSystem.INTACT) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(1, seq));
    }

    /** A/D → side dash, S → back dash, otherwise (W or nothing) → forward dash. */
    private static DashDirection readDashDirection(LocalPlayer player) {
        boolean left = player.input.left, right = player.input.right;
        if (left != right) return left ? DashDirection.LEFT : DashDirection.RIGHT;
        if (player.input.down && !player.input.up) return DashDirection.BACK;
        return DashDirection.FORWARD;
    }

    /** Where the local player was knocked down: it stays on that spot while lying (no root-motion slide). */
    private Vec3 knockdownPin;

    private void applyMovement(LocalPlayer player, CombatConfig cfg) {
        // the impale rush: ClientRush runs the body along the look
        if (ClientRush.isRunning(player)) return;
        if (type == CombatStateType.KNOCKDOWN) {
            // blown away (4th M1): fly first, the pin starts where we land
            // (still sliding = still being launched by the server: wait for it to stop)
            if (knockdownPin == null && (!player.onGround() || stateTicks <= 2
                    || player.getDeltaMovement().horizontalDistanceSqr() > 0.01)) return;
            if (knockdownPin == null) knockdownPin = player.position();
            if (player.getX() != knockdownPin.x || player.getZ() != knockdownPin.z) {
                player.setPos(knockdownPin.x, player.getY(), knockdownPin.z);
            }
            Vec3 kv = player.getDeltaMovement();
            player.setDeltaMovement(0.0, kv.y, 0.0);
            return;
        }
        knockdownPin = null;
        Vec3 v = player.getDeltaMovement();
        if (type == CombatStateType.DASHING) {
            // the forward dash follows the camera while it lasts (steer left / right by looking there)
            if (dashDir == DashDirection.FORWARD) dashVector = dashDir.vector(player.getYRot()).scale(dashDir.speed(cfg));
            double ease = stateTicks >= dashDir.duration(cfg) - 2 ? 0.55 : 1.0;
            double y = player.onGround() ? v.y : Math.max(v.y * 0.6, -0.12);
            player.setDeltaMovement(dashVector.x * ease, y, dashVector.z * ease);
            player.fallDistance = 0;
        } else if (stepTicks > 0) {
            stepTicks--;
            player.setDeltaMovement(v.x + stepVector.x, v.y, v.z + stepVector.z);
        }
        if (hoverTicks > 0) {
            hoverTicks--;
            Vec3 nv = player.getDeltaMovement();
            if (!player.onGround() && nv.y < -0.04) {
                player.setDeltaMovement(nv.x, -0.04, nv.z);
                player.fallDistance = 0;
            }
        }
    }

    // ================================================================== server answers
    public void onReject(Minecraft mc, int rejectedSeq) {
        if (rejectedSeq != predictedSeq || mc.player == null) return;
        if (type == CombatStateType.ATTACKING || type == CombatStateType.DASHING) {
            if (type == CombatStateType.DASHING) {
                Vec3 v = mc.player.getDeltaMovement();
                mc.player.setDeltaMovement(v.x * 0.2, v.y, v.z * 0.2);
            }
            setType(CombatStateType.IDLE, -1);
            AnimationSystem.stopAction(mc.player);
        }
        predictedSeq = -1;
        predictedAction = null;
    }

    public void onOwnAction(Minecraft mc, CombatAction action, int actionSeq) {
        LocalPlayer player = mc.player;
        if (player == null) return;
        if (actionSeq >= 0 && actionSeq == predictedSeq) {
            if (action != predictedAction && action.isAttack()) {
                attack = AttackDefinition.of(action, ClientLimbs.oneArmRight(player) != null);
                predictedAction = action;
                AnimationSystem.playAction(player, action);
            }
            return;
        }
        if (actionSeq < 0) AnimationSystem.playAction(player, action);
    }

    public void onSelfState(CombatStateType serverType, int serverTicks, int serverDuration, int serverHover, float serverGuard,
                            int serverNextCombo, int[] dashRemaining, int blockRemaining) {
        guard = serverGuard;
        hoverTicks = Math.max(hoverTicks, serverHover);
        for (int i = 0; i < dashReadyAt.length && i < dashRemaining.length; i++) {
            dashReadyAt[i] = Math.max(dashReadyAt[i], clientTicks + dashRemaining[i]);
        }
        blockAllowedAt = Math.max(blockAllowedAt, clientTicks + blockRemaining);
        boolean imposed = serverType.isIncapacitated() || serverType == CombatStateType.BLOCK_STAGGER
                || serverType == CombatStateType.ENDLAG;
        if (imposed && type != serverType) {
            type = serverType;
            stateTicks = serverTicks;
            stateDuration = serverDuration;
            attack = null;
            m1BufferAge = -1;
            predictedSeq = -1;
            if (serverType.isIncapacitated()) nextComboIndex = 0;
        } else if (serverType == CombatStateType.IDLE && type.isIncapacitated()) {
            setType(CombatStateType.IDLE, -1);
        } else if (serverType == CombatStateType.IDLE && type == CombatStateType.IDLE) {
            nextComboIndex = serverNextCombo;
        }
    }
}
