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

    /** The Battlegrounds mode: on for every character but Default (0.85). */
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
    /** 0.86: asked for during Gojo's third M1, before its blow was over: 0 the dash, 1 the first ability; -1 nothing. */
    private int gojoNext = -1;
    private boolean sentBlockHeld;
    private int stepTicks;
    /** 0.175: whom Muichiro throws himself at, at the end of his dash; how close he comes. */
    private net.minecraft.world.entity.LivingEntity divedAt;
    private static final double DIVE_TO = 1.15, DIVE_FROM = 1.0;
    /** 0.83: Gojo's forward dash just ended: his straight right follows. */
    private boolean gojoPunchDue;
    private Vec3 stepVector = Vec3.ZERO;

    private ClientCombatController() {}

    // ================================================================== queries
    public boolean isActive() { return active; }

    /** Battlegrounds mode on (independently of the item in hand). */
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

    /** 0.198: the game rule shortCooldowns has been turned on. */
    void shorten() {
        for (int i = 0; i < dashReadyAt.length; i++) dashReadyAt[i] = Math.min(dashReadyAt[i], clientTicks + dev.bgblades.combat.MoveRules.SHORT);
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
        gojoPunchDue = false;
        gojoNext = -1;
    }

    /** The vanilla attack key was pressed while combat mode is active. */
    public void interceptAttack() {
        Minecraft mc = Minecraft.getInstance();
        if (active && mc.player != null && ClientCharacters.of(mc.player).strikes()) m1BufferAge = 0;
    }

    // ================================================================== tick (START of client tick)
    public void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) return;
        clientTicks++;
        CombatConfig cfg = CombatConfig.get();
        boolean inGui = mc.screen != null, moves = ClientCharacters.of(player).moves(), parries = ClientCharacters.of(player).parries(); // (Igris: only his M1s for now; 0.174: Muichiro parries too)

        // 0.72: the ultimate (the server has the last word: bar full, on his feet, nothing under way)
        while (KeybindManager.ULTIMATE.consumeClick()) {
            if (inGui || !active || !ClientCharacters.of(player).ultimate() || !(dev.bgblades.client.hud.UltimateHud.ready() && player.onGround() || dev.bgblades.client.hud.UltimateHud.endless()) // (0.198: without an end: the key again calls it off)
                    || type != CombatStateType.IDLE && type != CombatStateType.ENDLAG || dev.bgblades.client.fx.AkazaFx.isBusy(player)) continue;
            seq++;
            NetworkManager.sendToServer(new NetworkManager.AbilityMsg(4, seq));
        }
        while (KeybindManager.TRANSFORM.consumeClick()) {
            if (dev.bgblades.client.fx.SrUltFx.playing(player) || dev.bgblades.client.fx.GojoHonoredFx.playing(player) || dev.bgblades.client.fx.GenosUltFx.playing(player) || dev.bgblades.client.fx.SrPunishFx.playing(player) || dev.bgblades.client.fx.SrRuinFx.playing(player) || dev.bgblades.client.fx.SrLegsFx.playing(player) || dev.bgblades.client.fx.SrNovaFx.playing(player) || dev.bgblades.client.fx.GojoComboFx.playing(player) || dev.bgblades.client.fx.GojoPullFx.playing(player) || dev.bgblades.client.fx.GojoRedFx.playing(player) || dev.bgblades.client.fx.GojoCounterFx.playing(player) || dev.bgblades.client.fx.GojoVoidFx.stuck(player)) continue;
            if (inGui) continue;
            // 0.85: there is no stance to go in and out of any more: the key is the wheel of the characters, up while it is held
            if (KeybindManager.TRANSFORM.isDown() && player.isAlive() && !player.isSpectator()) mc.setScreen(new dev.bgblades.client.hud.CharacterWheel());
            inGui = mc.screen != null;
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
                    // 0.83: Gojo's forward dash always ends in a straight right, target or not
                    if (type == CombatStateType.DASHING && dashDir == DashDirection.FORWARD && cfg.dashSlashEnabled
                            && ClientCharacters.of(player) == dev.bgblades.combat.CharacterType.GOJO) gojoPunchDue = true;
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
            // drain our own keys so they do not fire later
            while (KeybindManager.DASH.consumeClick()) { }
            while (KeybindManager.ABILITY_1.consumeClick()) { }
            while (KeybindManager.ABILITY_2.consumeClick()) { }
            while (KeybindManager.ABILITY_3.consumeClick()) { }
            while (KeybindManager.ABILITY_4.consumeClick()) { }
            return;
        }

        // block key F also swaps hands in vanilla: swallow the swap while in combat mode
        while (mc.options.keySwapOffhand.consumeClick()) { }

        // 0.126: Gojo's third stays on his hand till the key comes up
        boolean third = !inGui && KeybindManager.ABILITY_3.isDown();
        if (dev.bgblades.client.fx.GojoShotFx.letGo(player, third) | dev.bgblades.client.fx.GenosShotFx.letGo(player, third)) // (0.228: so does Genos')
            NetworkManager.sendToServer(new NetworkManager.AbilityMsg(dev.bgblades.combat.GojoShotSystem.RELEASE, ++seq));

        // in the middle of an ability: nothing else
        if (dev.bgblades.client.fx.AkazaFx.isBusy(player) || dev.bgblades.client.fx.GojoVoidFx.stuck(player) || dev.bgblades.client.fx.GojoBlueFx.pull(player) != null) {
            // 0.136: but the key of the third during Gojo's second, between the fist and the blast: it goes on in red
            while (KeybindManager.ABILITY_3.consumeClick()) {
                if (!inGui && dev.bgblades.client.fx.GojoPullFx.canTurnRed(player) && !dev.bgblades.client.hud.UltimateHud.running() && dev.bgblades.client.fx.AkazaFx.cooldown(2) <= 0)
                    NetworkManager.sendToServer(new NetworkManager.AbilityMsg(dev.bgblades.combat.GojoRedSystem.ASK, ++seq));
            }
            while (KeybindManager.DASH.consumeClick()) { }
            // 0.142: and the key of Akaza's first again at its end: there is more of it
            while (KeybindManager.ABILITY_1.consumeClick()) if (!inGui) askMore(player);
            // 0.188: and the key of the blue sphere again: enough of it
            while (KeybindManager.ABILITY_2.consumeClick())
                // (0.232: Genos' first, after the blast: the arm goes after it)
                if (!inGui && dev.bgblades.client.fx.GenosBlazeFx.canHurl(player)) NetworkManager.sendToServer(new NetworkManager.AbilityMsg(dev.bgblades.combat.GenosBlazeSystem.ARM, ++seq));
                else if (!inGui && dev.bgblades.client.fx.GenosFlyFx.again(player)) NetworkManager.sendToServer(new NetworkManager.AbilityMsg(dev.bgblades.combat.GenosFlySystem.AGAIN, ++seq)); // (0.233: he flies: the blast)
                else if (!inGui && dev.bgblades.client.fx.GojoBlueFx.stays(player)) NetworkManager.sendToServer(new NetworkManager.AbilityMsg(dev.bgblades.combat.GojoBlueSystem.AGAIN, ++seq));
            while (KeybindManager.ABILITY_3.consumeClick()) { }
            // 0.190: and the key of the purple sphere again: off with it
            while (KeybindManager.ABILITY_4.consumeClick())
                if (!inGui && dev.bgblades.client.fx.GojoPurpleFx.held(player)) NetworkManager.sendToServer(new NetworkManager.AbilityMsg(dev.bgblades.combat.GojoPurpleSystem.AGAIN, ++seq));
            m1BufferAge = -1;
            sendBlock(false);
            if (type == CombatStateType.BLOCKING) setType(CombatStateType.IDLE, -1);
            return;
        }
        while (KeybindManager.ABILITY_1.consumeClick()) {
            if (!inGui && !askMore(player)) tryAbility(player, 0);
        }
        while (KeybindManager.ABILITY_2.consumeClick()) {
            if (!inGui) tryAbility(player, 1);
        }
        while (KeybindManager.ABILITY_3.consumeClick()) {
            if (!inGui) tryAbility(player, 2);
        }
        while (KeybindManager.ABILITY_4.consumeClick()) {
            if (!inGui) tryAbility(player, 3);
        }

        // 0.86: what was asked for during Gojo's third M1 comes as soon as its blow is over
        if (gojoNext >= 0 && !(PlayerStateManager.isGojoThird(type, attack) && stateTicks < attack.cancelTick())) {
            int next = gojoNext;
            gojoNext = -1;
            if (PlayerStateManager.isGojoThird(type, attack)) {
                if (next > 0) tryAbility(player, next - 1);
                else tryDash(player, cfg);
            }
        }

        boolean blockDown = !inGui && parries && KeybindManager.BLOCK.isDown();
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
        // forward dash into a target: the dash ends in a straight right (validated by the server)
        if (type == CombatStateType.DASHING && dashDir == DashDirection.FORWARD && cfg.dashSlashEnabled && parries && stateTicks >= 1
                && dashSlashTarget(mc, player, cfg) != null) {
            startDashSlash(player);
        }
        if (gojoPunchDue) {
            gojoPunchDue = false;
            if (type == CombatStateType.IDLE) startDashSlash(player);
        }

        // M1: press is buffered (InteractionKeyMappingTriggered), holding the key keeps the combo going
        if (!inGui && ClientCharacters.of(player).strikes() && mc.options.keyAttack.isDown() && m1BufferAge < 0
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
        CombatAction action = CombatAction.m1(index, ClientCharacters.of(player), airborne);
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = (index + 1) % 4;
        comboExpiresAt = clientTicks + def.comboTicks() + cfg.comboResetTicks;

        seq++;
        predictedSeq = seq;
        predictedAction = action;
        NetworkManager.sendToServer(new NetworkManager.M1Msg(seq, airborne, jumpHeld));

        float rad = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        if (action == CombatAction.GOJO_M1_4_AIR) {
            // 0.87: up a little for the turn (over a target SrM1Fx takes him where the heel needs him)
            Vec3 v = player.getDeltaMovement();
            player.setDeltaMovement(v.x + forward.x * 0.12, Math.max(v.y, 0.34), v.z + forward.z * 0.12);
            player.fallDistance = 0;
            stepTicks = 0;
        } else if (airborne) {
            hoverTicks = Math.max(hoverTicks, cfg.airHoverTicks / 2);
        } else if (dev.bgblades.combat.AkazaM1.is(action) && dev.bgblades.combat.AkazaM1.find(player, forward, action) != null) {
            stepTicks = 0; // SrM1Fx walks him up to the target
        } else {
            stepVector = forward.scale(cfg.m1StepForward * (action.isFinisher() ? 1.6 : 1.0));
            stepTicks = 2;
        }
        AnimationSystem.playAction(player, action);
        EffectsManager.onAction(player, action);
    }

    /** 0.84: a character picked in the wheel: asked to the server, which answers with becomes(). */
    public void pick(LocalPlayer player, dev.bgblades.combat.CharacterType c) {
        if (c == null || c == ClientCharacters.of(player) && c.fights() == combatModeEnabled) return;
        if (dev.bgblades.client.fx.SrUltFx.playing(player) || dev.bgblades.client.fx.AkazaFx.isBusy(player) || dev.bgblades.client.hud.UltimateHud.running()
                || type.isIncapacitated() || !player.isAlive()) {
            player.displayClientMessage(Component.translatable("message.bgblades.character_ultimate"), true);
            return;
        }
        NetworkManager.sendToServer(new NetworkManager.SelectCharacterMsg(c.ordinal()));
    }

    /** 0.85: he is this character from now on. A character always fights, Default never does; intro = just chosen: its first
     *  animation, during which he does nothing else. */
    void becomes(LocalPlayer player, dev.bgblades.combat.CharacterType c, boolean intro) {
        boolean same = combatModeEnabled == c.fights() && !intro;
        combatModeEnabled = c.fights();
        BladeClient.show(player, c, intro);
        if (same) return;
        nextComboIndex = 0;
        m1BufferAge = -1;
        predictedSeq = -1;
        gojoPunchDue = false;
        stepTicks = 0;
        if (!combatModeEnabled) {
            if (!type.isIncapacitated()) setType(CombatStateType.IDLE, -1);
            predictedAction = null;
            return;
        }
        // (the characters fight with bare hands and the hotbar is locked: an empty slot is taken in hand, if there is one)
        if (!player.getMainHandItem().isEmpty()) {
            int free = -1;
            for (int i = 0; i < 9 && free < 0; i++) if (player.getInventory().getItem(i).isEmpty()) free = i;
            if (free >= 0) player.getInventory().selected = free;
            else if (CombatConfig.get().requireEmptyHand) player.displayClientMessage(Component.translatable("message.bgblades.no_free_hand"), false);
        }
        CombatAction into = BladeClient.intro(c);
        if (!intro || into == null) return;
        AttackDefinition def = AttackDefinition.of(into);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        predictedAction = into;
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(0, v.y, 0);
    }

    /** True while the local player plays a character of the mod (anything but Default). */
    public boolean isTransformed() { return combatModeEnabled; }

    private void tryDash(LocalPlayer player, CombatConfig cfg) {
        if (!PlayerStateManager.canStartDash(type, stateTicks, attack)) {
            if (PlayerStateManager.isGojoThird(type, attack)) gojoNext = 0;
            return;
        }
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
        CombatAction dashAction = dir.action;
        predictedAction = dashAction;
        NetworkManager.sendToServer(new NetworkManager.DashMsg(seq, dir.ordinal()));
        AnimationSystem.playAction(player, dashAction);
        EffectsManager.onAction(player, dashAction);
    }

    /** The nearest living target right in front of the dashing player (within dashSlashTriggerRange), or null. */
    private static net.minecraft.world.entity.LivingEntity dashSlashTarget(Minecraft mc, LocalPlayer player, CombatConfig cfg) {
        float rad = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        net.minecraft.world.phys.AABB box = player.getBoundingBox().expandTowards(fwd.scale(cfg.dashSlashTriggerRange
                + (ClientCharacters.of(player) == dev.bgblades.combat.CharacterType.MUICHIRO ? DIVE_FROM : 0))).inflate(0.25, 0.1, 0.25);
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
        gojoPunchDue = false;
        CombatAction action = CombatAction.dashBlow(ClientCharacters.of(player));
        divedAt = action == CombatAction.MUICHIRO_DASH_SLASH ? dashSlashTarget(Minecraft.getInstance(), player, CombatConfig.get()) : null;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = 0;
        m1BufferAge = -1;
        seq++;
        predictedSeq = seq;
        predictedAction = action;
        NetworkManager.sendToServer(new NetworkManager.DashMsg(seq, NetworkManager.DASH_SLASH_CODE));
        // the run stops on the target: the body plants and strikes
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(v.x * 0.15, v.y, v.z * 0.15);
        stepTicks = 0;
        AnimationSystem.playAction(player, action);
        EffectsManager.onAction(player, action);
    }

    private boolean askMore(LocalPlayer player) {
        if (!dev.bgblades.client.fx.SrComboFx.more(player.getId())) return false;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(dev.bgblades.combat.SrBarrageSystem.MORE, ++seq));
        return true;
    }

    /** Abilities 1-4 (Z, X, C, G): asked to the server, which finds the target and runs the whole move. */
    private void tryAbility(LocalPlayer player, int ability) {
        boolean nul = ClientCharacters.of(player) == dev.bgblades.combat.CharacterType.GOJO;
        if (ability >= ClientCharacters.of(player).abilities()) return;
        if (!PlayerStateManager.canStartAbility(type, stateTicks, attack)) {
            if (PlayerStateManager.isGojoThird(type, attack)) gojoNext = ability + 1;
            return;
        }
        // (0.233: Genos' second in the air: he flies: GenosFlySystem; 0.246: his third: held up there: GenosShotSystem)
        if ((nul || ClientCharacters.of(player) == dev.bgblades.combat.CharacterType.GENOS && ability != 1 && (ability != 2 || dev.bgblades.client.hud.UltimateHud.running()) || ability == 2 && ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.GENOS || ability == 3 && dev.bgblades.config.CombatConfig.get().srDragonsOnG && !dev.bgblades.client.hud.UltimateHud.running() || ability > 3 || ability <= 1 && dev.bgblades.client.hud.UltimateHud.running() && ClientCharacters.of(player) != dev.bgblades.combat.CharacterType.GENOS) && !player.onGround()) return;
        if (dev.bgblades.client.fx.AkazaFx.cooldown(ability) > 0 || dev.bgblades.client.fx.AkazaFx.isBusy(player)) return;
        seq++;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(ability, seq));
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
        // 0.188: a blue sphere has him
        Vec3 pull = dev.bgblades.client.fx.GojoBlueFx.pull(player);
        if (pull != null) {
            knockdownPin = null;
            player.setDeltaMovement(pull);
            player.fallDistance = 0;
            return;
        }
        // 0.233: Genos carried by his thrusters
        Vec3 fly = dev.bgblades.client.fx.GenosFlyFx.steer(player);
        if (fly != null) {
            knockdownPin = null;
            player.setDeltaMovement(fly);
            player.fallDistance = 0;
            return;
        }
        if (type == CombatStateType.KNOCKDOWN) {
            // blown away (4th M1): fly first, the pin starts where we land
            // (still sliding = still being launched by the server: wait for it to stop)
            if (knockdownPin == null && (!player.onGround() || stateTicks <= 2 || dev.bgblades.client.fx.SrNovaFx.holds(player) // (0.106: it is still sliding)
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
        } else if (type == CombatStateType.ATTACKING && attack != null && attack.action() == CombatAction.MUICHIRO_DASH_SLASH && stateTicks <= 10) {
            // up to the target until the blow lands, then he stands
            Vec3 to = divedAt == null || !divedAt.isAlive() ? Vec3.ZERO : divedAt.position().subtract(player.position()).multiply(1, 0, 1);
            double d = to.length(), step = stateTicks > 3 || d < 1e-3 ? 0 : Mth.clamp((d - DIVE_TO) / Math.max(1, 3 - stateTicks), 0, 0.9);
            player.setDeltaMovement(step == 0 ? 0 : to.x / d * step, Math.min(v.y, 0), step == 0 ? 0 : to.z / d * step);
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
                attack = AttackDefinition.of(action);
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
