package dev.bgcombat.client;

import dev.bgcombat.CombatHooks;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.EffectsManager;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.combat.DashDirection;
import dev.bgcombat.combat.PlayerStateManager;
import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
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

    private boolean combatModeEnabled = true;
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
    private long abilityReadyAt;
    private long ability2ReadyAt;
    /** Pursuit flight (Explosive Sky Grab): ticks flown, grab requested. */
    private int pursuitTicks;
    private boolean grabRequested;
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
        combatModeEnabled = CombatConfig.get().combatModeDefaultOn;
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

        while (KeybindManager.TOGGLE_COMBAT.consumeClick()) {
            combatModeEnabled = !combatModeEnabled;
            syncCombatMode();
            player.displayClientMessage(Component.translatable(combatModeEnabled ? "message.bgcombat.combat_on" : "message.bgcombat.combat_off"), true);
        }

        boolean wasActive = active;
        active = combatModeEnabled && player.isAlive() && !player.isSpectator()
                && !CombatHooks.isEpicFightBattleMode(player)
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
        skyMovement(mc, player, cfg);

        if (!active) {
            sendBlock(false);
            // drain our own keys so they do not fire later
            while (KeybindManager.DASH.consumeClick()) { }
            while (KeybindManager.ABILITY_1.consumeClick()) { }
            while (KeybindManager.ABILITY_2.consumeClick()) { }
            return;
        }

        // block key F also swaps hands in vanilla: swallow the swap while in combat mode
        while (mc.options.keySwapOffhand.consumeClick()) { }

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
        // forward dash into a target: the dash ends in a quick explosive punch (validated by the server)
        if (type == CombatStateType.DASHING && dashDir == DashDirection.FORWARD && cfg.dashPunchEnabled && stateTicks >= 1
                && dashPunchTarget(mc, player, cfg) != null) {
            startDashPunch(player, cfg);
        }
        while (KeybindManager.ABILITY_1.consumeClick()) {
            if (!inGui) tryExplosivePunch(player, cfg);
        }
        while (KeybindManager.ABILITY_2.consumeClick()) {
            if (!inGui) trySkyGrab(player, cfg);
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
        CombatAction action = CombatAction.attackFor(index, airborne, jumpHeld);
        AttackDefinition def = AttackDefinition.of(action);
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

    /** Ability 1: the Explosive Punch (predicted here, validated by the server: AbilitySystem). */
    private void tryExplosivePunch(LocalPlayer player, CombatConfig cfg) {
        if (clientTicks < abilityReadyAt || !PlayerStateManager.canStartDash(type, stateTicks, attack)) return;
        CombatAction action = CombatAction.ABILITY_EXPLOSIVE_PUNCH;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = 0;
        abilityReadyAt = clientTicks + cfg.explosivePunchCooldownTicks;
        seq++;
        predictedSeq = seq;
        predictedAction = action;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 1));
        // the punch carries the body forward (the step lands with the fist)
        float rad = player.getYRot() * Mth.DEG_TO_RAD;
        stepVector = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad)).scale(cfg.m1StepForward * 1.8);
        stepTicks = 2;
        AnimationSystem.playAction(player, action);
        EffectsManager.onAction(player, action);
    }

    /** The nearest living target right in front of the dashing player (within dashPunchTriggerRange), or null. */
    private static net.minecraft.world.entity.LivingEntity dashPunchTarget(Minecraft mc, LocalPlayer player, CombatConfig cfg) {
        float rad = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        net.minecraft.world.phys.AABB box = player.getBoundingBox().expandTowards(fwd.scale(cfg.dashPunchTriggerRange)).inflate(0.25, 0.1, 0.25);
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

    private void startDashPunch(LocalPlayer player, CombatConfig cfg) {
        CombatAction action = CombatAction.DASH_PUNCH;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = 0;
        m1BufferAge = -1;
        seq++;
        predictedSeq = seq;
        predictedAction = action;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 2));
        // the run stops on the target: the body plants and punches
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(v.x * 0.15, v.y, v.z * 0.15);
        stepTicks = 0;
        AnimationSystem.playAction(player, action);
        EffectsManager.onAction(player, action);
    }

    // ================================================================== ability 2: Explosive Sky Grab
    /** X: the uppercut, or - while the target flies up after a hit - the pursuit. */
    private void trySkyGrab(LocalPlayer player, CombatConfig cfg) {
        if (ClientSkyGrab.windowOpen()) {
            startPursuit(player, cfg);
            return;
        }
        if (ClientSkyGrab.ownPhase != dev.bgcombat.combat.SkyGrabSystem.NONE) return;
        if (clientTicks < ability2ReadyAt || !PlayerStateManager.canStartDash(type, stateTicks, attack)) return;
        CombatAction action = CombatAction.SKY_UPPERCUT;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = 0;
        ability2ReadyAt = clientTicks + cfg.skyGrabMissCooldownTicks;
        seq++;
        predictedSeq = seq;
        predictedAction = action;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 3));
        AnimationSystem.playAction(player, action);
        EffectsManager.onAction(player, action);
    }

    private void startPursuit(LocalPlayer player, CombatConfig cfg) {
        CombatAction action = CombatAction.SKY_PURSUIT;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        seq++;
        predictedSeq = seq;
        predictedAction = action;
        pursuitTicks = 0;
        grabRequested = false;
        ClientSkyGrab.setOwnPhase(dev.bgcombat.combat.SkyGrabSystem.PURSUIT);
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 3));
        AnimationSystem.playAction(player, action);
        dev.bgcombat.client.fx.ExplosionFx.skyPursuit((net.minecraft.client.multiplayer.ClientLevel) player.level(), player.position(), Vec3.ZERO);
        player.setDeltaMovement(player.getDeltaMovement().x * 0.3, 0.9, player.getDeltaMovement().z * 0.3);
    }

    /** Server: the sequence moved on (HOLD: caught; THROW: throwing; -1: over). */
    public void onSkyPhase(int phase) {
        Minecraft mc = Minecraft.getInstance();
        if (phase == dev.bgcombat.combat.SkyGrabSystem.HOLD || phase == dev.bgcombat.combat.SkyGrabSystem.THROW) {
            CombatAction action = phase == dev.bgcombat.combat.SkyGrabSystem.HOLD ? CombatAction.SKY_GRAB_SPIN : CombatAction.SKY_THROW;
            AttackDefinition def = AttackDefinition.of(action);
            setType(CombatStateType.ATTACKING, def.totalTicks());
            attack = def;
            predictedAction = action;
        } else if (type == CombatStateType.ATTACKING && attack != null && attack.action() != CombatAction.SKY_UPPERCUT
                && attack.action().name().startsWith("SKY_")) {
            setType(CombatStateType.IDLE, -1);
            if (mc.player != null) AnimationSystem.stopAction(mc.player);
        }
    }

    /** The flight to the target, the hover while spinning, the hover until the release. */
    private void skyMovement(Minecraft mc, LocalPlayer player, CombatConfig cfg) {
        int phase = ClientSkyGrab.ownPhase;
        if (phase == dev.bgcombat.combat.SkyGrabSystem.PURSUIT) {
            net.minecraft.world.entity.Entity target = mc.level.getEntity(ClientSkyGrab.ownTarget);
            pursuitTicks++;
            if (target == null || pursuitTicks > cfg.skyGrabPursuitMaxTicks + 8) {
                ClientSkyGrab.setOwnPhase(dev.bgcombat.combat.SkyGrabSystem.NONE);
                onSkyPhase(-1);
                return;
            }
            // face the target (horizontal) and fly so that the right hand meets its feet
            double dx = target.getX() - player.getX(), dz = target.getZ() - player.getZ();
            if (dx * dx + dz * dz > 0.04) {
                float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
                player.setYRot(Mth.approachDegrees(player.getYRot(), yaw, 25f));
                player.setYBodyRot(player.getYRot());
            }
            float r = player.getYRot() * Mth.DEG_TO_RAD;
            Vec3 fwd = new Vec3(-Mth.sin(r), 0, Mth.cos(r));
            Vec3 hand = player.position().add(0, 1.45, 0).add(fwd.scale(0.5));
            Vec3 foot = target.position().add(target.getDeltaMovement());
            Vec3 to = foot.subtract(hand);
            double d = to.length();
            if (grabRequested) {
                player.setDeltaMovement(target.getDeltaMovement().x, Math.max(target.getDeltaMovement().y, -0.06), target.getDeltaMovement().z);
            } else if (d <= cfg.skyGrabReach) {
                grabRequested = true;
                NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 5));
                player.setDeltaMovement(Vec3.ZERO);
            } else if (pursuitTicks > 2) {
                player.setDeltaMovement(to.scale(Math.min(cfg.skyGrabPursuitSpeed, d) / d));
            }
            player.fallDistance = 0;
        } else if (phase == dev.bgcombat.combat.SkyGrabSystem.HOLD || phase == dev.bgcombat.combat.SkyGrabSystem.THROW) {
            // hovering, slowly coming down, while spinning; until the release
            long t = ClientSkyGrab.now() - ClientSkyGrab.ownPhaseTick;
            boolean hover = phase == dev.bgcombat.combat.SkyGrabSystem.HOLD || t <= dev.bgcombat.combat.SkyGrabSystem.RELEASE_TICK + 1;
            if (hover) {
                boolean nearGround = !mc.level.noCollision(player, player.getBoundingBox().move(0, -2.4, 0));
                player.setDeltaMovement(0, nearGround || player.onGround() ? 0.0 : -cfg.skyGrabSpinDescent, 0);
            }
            player.fallDistance = 0;
        }
    }

    public float ability2CooldownFraction() {
        long remaining = ability2ReadyAt - clientTicks;
        int total = Math.max(1, CombatConfig.get().skyGrabCooldownTicks);
        return remaining <= 0 ? 0f : Math.min(1f, remaining / (float) total);
    }

    public float ability2CooldownSeconds() {
        long remaining = ability2ReadyAt - clientTicks;
        return remaining <= 0 ? 0f : remaining / 20f;
    }

    /** 0 = ready, 1 = just used. */
    public float abilityCooldownFraction() {
        long remaining = abilityReadyAt - clientTicks;
        int total = Math.max(1, CombatConfig.get().explosivePunchCooldownTicks);
        return remaining <= 0 ? 0f : Math.min(1f, remaining / (float) total);
    }

    public float abilityCooldownSeconds() {
        long remaining = abilityReadyAt - clientTicks;
        return remaining <= 0 ? 0f : remaining / 20f;
    }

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
        predictedAction = dir.action;
        NetworkManager.sendToServer(new NetworkManager.DashMsg(seq, dir.ordinal()));
        AnimationSystem.playAction(player, dir.action);
        EffectsManager.onAction(player, dir.action);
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
        if (predictedAction == CombatAction.ABILITY_EXPLOSIVE_PUNCH) abilityReadyAt = clientTicks; // not used after all
        if (predictedAction == CombatAction.SKY_UPPERCUT) ability2ReadyAt = clientTicks;
        if (predictedAction == CombatAction.SKY_PURSUIT) ClientSkyGrab.setOwnPhase(dev.bgcombat.combat.SkyGrabSystem.NONE);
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
                            int serverNextCombo, int[] dashRemaining, int blockRemaining, int abilityRemaining, int ability2Remaining) {
        abilityReadyAt = Math.max(abilityReadyAt, clientTicks + abilityRemaining);
        // the sky grab's cooldown can go DOWN (a miss) or up (a hit): the server's value wins
        ability2ReadyAt = clientTicks + ability2Remaining;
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
