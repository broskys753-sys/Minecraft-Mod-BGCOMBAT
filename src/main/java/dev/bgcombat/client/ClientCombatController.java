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
    private long ability3ReadyAt;
    private int slamTicks;
    private boolean seizeRequested;
    /** Explosive Pursuit & Grab: ticks into the own step, grab requested, the spin's advance direction. */
    private int pgTicks;
    private boolean grabRequested;
    private Vec3 pgAdvance = Vec3.ZERO;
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
        pgMovement(mc, player, cfg);
        slamMovement(mc, player, cfg);

        if (!active) {
            sendBlock(false);
            // drain our own keys so they do not fire later
            while (KeybindManager.DASH.consumeClick()) { }
            while (KeybindManager.ABILITY_1.consumeClick()) { }
            while (KeybindManager.ABILITY_2.consumeClick()) { }
            while (KeybindManager.ABILITY_3.consumeClick()) { }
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
            if (!inGui) tryPursuitGrab(player, cfg);
        }
        while (KeybindManager.ABILITY_3.consumeClick()) {
            if (!inGui) trySlam(player, cfg);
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

    // ================================================================== ability 2: Explosive Pursuit & Grab
    /** X: the first activation, or the second one while the blasted target hangs in the air. */
    private void tryPursuitGrab(LocalPlayer player, CombatConfig cfg) {
        if (ClientPursuitGrab.windowOpen()) {
            // second press: the server answers with the PURSUIT step (or a reject)
            seq++;
            NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 3));
            return;
        }
        if (ClientPursuitGrab.ownStep != dev.bgcombat.combat.PursuitGrabSystem.NONE) return;
        if (clientTicks < ability2ReadyAt || !PlayerStateManager.canStartDash(type, stateTicks, attack)) return;
        CombatAction action = CombatAction.PG_POSE;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = 0;
        ability2ReadyAt = clientTicks + cfg.pgCooldownTicks;
        seq++;
        predictedSeq = seq;
        predictedAction = action;
        ClientPursuitGrab.setOwnStep(dev.bgcombat.combat.PursuitGrabSystem.POSE);
        pgTicks = 0;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 3));
        AnimationSystem.playAction(player, action);
    }

    /** Server: the sequence moved to a step (-1: over). */
    public void onPgStep(int step) {
        Minecraft mc = Minecraft.getInstance();
        pgTicks = 0;
        if (step < 0) {
            if (type == CombatStateType.ATTACKING && attack != null && attack.action().isPursuitGrab()) {
                setType(CombatStateType.IDLE, -1);
                if (mc.player != null) AnimationSystem.stopAction(mc.player);
            }
            return;
        }
        CombatAction action = switch (step) {
            case dev.bgcombat.combat.PursuitGrabSystem.POSE -> CombatAction.PG_POSE;
            case dev.bgcombat.combat.PursuitGrabSystem.PROPEL -> CombatAction.PG_PROPEL;
            case dev.bgcombat.combat.PursuitGrabSystem.BLAST -> CombatAction.PG_BLAST;
            case dev.bgcombat.combat.PursuitGrabSystem.PURSUIT -> CombatAction.PG_PURSUIT;
            case dev.bgcombat.combat.PursuitGrabSystem.HOLD -> CombatAction.PG_GRAB_SPIN;
            case dev.bgcombat.combat.PursuitGrabSystem.THROW -> CombatAction.PG_THROW;
            default -> null;
        };
        if (action == null) return;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        predictedAction = action;
        if (step == dev.bgcombat.combat.PursuitGrabSystem.PURSUIT) grabRequested = false;
        if (step == dev.bgcombat.combat.PursuitGrabSystem.HOLD && mc.player != null) {
            pgAdvance = Vec3.directionFromRotation(0, mc.player.getYRot());
        }
    }

    /** Movement of each step: rooted in the poses, the rush steered by the camera, the homing pursuit, the
     *  advance while spinning. */
    private void pgMovement(Minecraft mc, LocalPlayer player, CombatConfig cfg) {
        int step = ClientPursuitGrab.ownStep;
        if (step == dev.bgcombat.combat.PursuitGrabSystem.NONE || step == dev.bgcombat.combat.PursuitGrabSystem.WINDOW) return;
        pgTicks++;
        Vec3 v = player.getDeltaMovement();
        switch (step) {
            case dev.bgcombat.combat.PursuitGrabSystem.PROPEL -> {
                if (pgTicks <= cfg.pgPropelTicks) {
                    // the explosion behind: ~8 blocks, the camera steers
                    double sp = cfg.pgPropelDistance / Math.max(1.0, cfg.pgPropelTicks - 0.6);
                    if (pgTicks == cfg.pgPropelTicks) sp *= 0.4;
                    Vec3 dir = Vec3.directionFromRotation(0, player.getYRot());
                    player.setDeltaMovement(dir.x * sp, Math.min(v.y, 0.0), dir.z * sp);
                }
            }
            case dev.bgcombat.combat.PursuitGrabSystem.PURSUIT -> {
                net.minecraft.world.entity.Entity target = mc.level.getEntity(ClientPursuitGrab.ownTarget);
                if (target == null || pgTicks > cfg.pgPursuitMaxTicks + 8) return;
                double dx = target.getX() - player.getX(), dz = target.getZ() - player.getZ();
                if (dx * dx + dz * dz > 0.04) {
                    float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
                    player.setYRot(Mth.approachDegrees(player.getYRot(), yaw, 30f));
                    player.setYBodyRot(player.getYRot());
                }
                Vec3 fwd = Vec3.directionFromRotation(0, player.getYRot());
                Vec3 hand = player.position().add(0, 0.9, 0).add(fwd.scale(0.6));
                Vec3 to = target.position().subtract(hand); // its CURRENT position
                double d = to.length();
                if (grabRequested) {
                    player.setDeltaMovement(0, Math.min(v.y, 0.0), 0);
                } else if (d <= cfg.pgGrabReach) {
                    grabRequested = true;
                    NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 5));
                    player.setDeltaMovement(0, Math.min(v.y, 0.0), 0);
                } else if (pgTicks > 2) {
                    Vec3 vel = to.scale(Math.min(cfg.pgPursuitSpeed, d) / d);
                    player.setDeltaMovement(vel.x, Math.max(vel.y, Math.min(v.y, 0.0)), vel.z);
                }
                player.fallDistance = 0;
            }
            case dev.bgcombat.combat.PursuitGrabSystem.HOLD -> {
                // spinning on itself, moving fast wherever the movement keys say (relative to the camera)
                float fwdIn = player.input.forwardImpulse, leftIn = player.input.leftImpulse;
                double len = Math.sqrt(fwdIn * fwdIn + leftIn * leftIn);
                if (len < 0.01) {
                    player.setDeltaMovement(v.x * 0.5, v.y, v.z * 0.5);
                } else {
                    float r = player.getYRot() * Mth.DEG_TO_RAD;
                    Vec3 f = new Vec3(-Mth.sin(r), 0, Mth.cos(r));
                    Vec3 l = new Vec3(Mth.cos(r), 0, Mth.sin(r));
                    Vec3 dir = f.scale(fwdIn / len).add(l.scale(leftIn / len));
                    player.setDeltaMovement(dir.x * cfg.pgSpinMoveSpeed, v.y, dir.z * cfg.pgSpinMoveSpeed);
                }
            }
            default -> player.setDeltaMovement(0, Math.min(v.y, 0.0), 0); // POSE, BLAST, THROW: rooted
        }
    }

    // ================================================================== ability 3: Explosive Slam
    private void trySlam(LocalPlayer player, CombatConfig cfg) {
        if (ClientSlam.ownStep != dev.bgcombat.combat.SlamSystem.NONE || ClientPursuitGrab.ownStep != dev.bgcombat.combat.PursuitGrabSystem.NONE) return;
        if (clientTicks < ability3ReadyAt || !PlayerStateManager.canStartDash(type, stateTicks, attack)) return;
        if (player.isPassenger() || player.isFallFlying()) return;
        CombatAction action = CombatAction.SLAM_RUSH;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        nextComboIndex = 0;
        ability3ReadyAt = clientTicks + cfg.slamCooldownTicks;
        seq++;
        predictedSeq = seq;
        predictedAction = action;
        ClientSlam.setOwnStep(dev.bgcombat.combat.SlamSystem.RUSH);
        slamTicks = 0;
        seizeRequested = false;
        NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 7));
        AnimationSystem.playAction(player, action);
    }

    /** Server: the slam moved to a step (-1: over, 0: slammed). */
    public void onSlamStep(int step) {
        Minecraft mc = Minecraft.getInstance();
        slamTicks = 0;
        if (step < 0) {
            if (type == CombatStateType.ATTACKING && attack != null && attack.action().isSlam()) {
                setType(CombatStateType.IDLE, -1);
                if (mc.player != null) AnimationSystem.stopAction(mc.player);
            }
            return;
        }
        CombatAction action = switch (step) {
            case dev.bgcombat.combat.SlamSystem.TACKLE -> CombatAction.SLAM_TACKLE;
            case dev.bgcombat.combat.SlamSystem.DRAG -> CombatAction.SLAM_DRAG;
            case dev.bgcombat.combat.SlamSystem.LIFT -> CombatAction.SLAM_LIFT;
            case dev.bgcombat.combat.SlamSystem.SLAM -> CombatAction.SLAM_SLAM;
            default -> null;
        };
        if (action == null) return;
        AttackDefinition def = AttackDefinition.of(action);
        setType(CombatStateType.ATTACKING, def.totalTicks());
        attack = def;
        predictedAction = action;
    }

    /** The rush (explosion behind, the camera steers; touching a target asks the server to seize it), the drag
     *  (forward, the camera steers); rooted otherwise. */
    private void slamMovement(Minecraft mc, LocalPlayer player, CombatConfig cfg) {
        int step = ClientSlam.ownStep;
        if (step == dev.bgcombat.combat.SlamSystem.NONE) return;
        slamTicks++;
        Vec3 v = player.getDeltaMovement();
        Vec3 dir = Vec3.directionFromRotation(0, player.getYRot());
        switch (step) {
            case dev.bgcombat.combat.SlamSystem.RUSH -> {
                if (seizeRequested || slamTicks > cfg.slamRushTicks) {
                    player.setDeltaMovement(v.x * 0.3, Math.min(v.y, 0.0), v.z * 0.3);
                    return;
                }
                if (slamTicks >= 2 && slamTarget(mc, player, cfg) != null) {
                    seizeRequested = true;
                    NetworkManager.sendToServer(new NetworkManager.AbilityMsg(seq, 8));
                    player.setDeltaMovement(v.x * 0.2, Math.min(v.y, 0.0), v.z * 0.2);
                    return;
                }
                double sp = slamTicks < 3 ? cfg.slamRushSpeed * (0.5 + 0.25 * slamTicks) : cfg.slamRushSpeed;
                player.setDeltaMovement(dir.x * sp, Math.min(v.y, 0.0), dir.z * sp);
                player.fallDistance = 0;
            }
            case dev.bgcombat.combat.SlamSystem.DRAG -> {
                double sp = cfg.slamDragSpeed * Math.min(1.0, slamTicks / 3.0);
                if (slamTicks > dev.bgcombat.combat.SlamSystem.DRAG_TICKS - 3) sp *= 0.3;
                player.setDeltaMovement(dir.x * sp, v.y, dir.z * sp);
            }
            default -> player.setDeltaMovement(0, Math.min(v.y, 0.0), 0);
        }
    }

    /** A living target right in front, within the seize range. */
    private static net.minecraft.world.entity.LivingEntity slamTarget(Minecraft mc, LocalPlayer player, CombatConfig cfg) {
        float rad = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        net.minecraft.world.phys.AABB box = player.getBoundingBox().expandTowards(fwd.scale(cfg.slamGrabRange)).inflate(0.35, 0.3, 0.35);
        for (net.minecraft.world.entity.LivingEntity e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isSpectator() && e.isAttackable()
                        && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)
                        && !(e instanceof net.minecraft.world.entity.player.Player p && p.isCreative()))) {
            Vec3 to = new Vec3(e.getX() - player.getX(), 0, e.getZ() - player.getZ());
            double d = to.length();
            if (d > 1e-3 && to.scale(1 / d).dot(fwd) < 0.35) continue;
            return e;
        }
        return null;
    }

    public float ability3CooldownFraction() {
        long remaining = ability3ReadyAt - clientTicks;
        int total = Math.max(1, CombatConfig.get().slamCooldownTicks);
        return remaining <= 0 ? 0f : Math.min(1f, remaining / (float) total);
    }

    public float ability3CooldownSeconds() {
        long remaining = ability3ReadyAt - clientTicks;
        return remaining <= 0 ? 0f : remaining / 20f;
    }

    public float ability2CooldownFraction() {
        long remaining = ability2ReadyAt - clientTicks;
        int total = Math.max(1, CombatConfig.get().pgCooldownTicks);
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
        if (predictedAction == CombatAction.PG_POSE) {
            ability2ReadyAt = clientTicks;
            ClientPursuitGrab.setOwnStep(dev.bgcombat.combat.PursuitGrabSystem.NONE);
        }
        if (predictedAction == CombatAction.SLAM_RUSH) {
            ability3ReadyAt = clientTicks;
            ClientSlam.setOwnStep(dev.bgcombat.combat.SlamSystem.NONE);
        }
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
                            int serverNextCombo, int[] dashRemaining, int blockRemaining, int abilityRemaining, int ability2Remaining, int ability3Remaining) {
        abilityReadyAt = Math.max(abilityReadyAt, clientTicks + abilityRemaining);
        // the sky grab's cooldown can go DOWN (a miss) or up (a hit): the server's value wins
        ability2ReadyAt = clientTicks + ability2Remaining;
        ability3ReadyAt = clientTicks + ability3Remaining;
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
