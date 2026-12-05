package dev.bgcombat.combat;

import dev.bgcombat.BGCombat;
import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.combat.state.CombatStates;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
10:import dev.bgcombat.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Ability 2 - Explosive Sky Grab (server, authoritative). A sequence of phases, each starting only when the
 * previous one succeeded:
 * <pre>
 * UPPERCUT (attack, M1System)  --hit-->  WINDOW (target flying up ~15 blocks, stunned)
 *   --X again, validated-->  PURSUIT (the player flies up, propelled by a second explosion; client-driven flight)
 *   --hand reaches the foot, validated-->  HOLD (catch 0.3 s + spin 3 s: the target hangs from the hand)
 *   -->  THROW (release at tick 4 toward where the player looks at that moment) --> LaunchSystem (walls) --> landing
 * </pre>
 * A miss, a timeout, a dead/removed/invalid target or the player being interrupted ends the sequence cleanly
 * (everybody gets an END message, nobody stays stuck, the target falls and lands in a knockdown).
 */
public final class SkyGrabSystem {
    public static final int NONE = 0, WINDOW = 1, PURSUIT = 2, HOLD = 3, THROW = 4;
    /** Ticks of sky_grab_spin: catch 0.3 s + spin 3 s. */
    public static final int CATCH_TICKS = 6;
    public static final int HOLD_TICKS = 66;
    /** Release tick inside sky_throw. */
    public static final int RELEASE_TICK = 4;
    /** Player model scale (rig units to blocks). */
    public static final float MODEL_SCALE = 0.9375f;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    /** Right hand position at every tick of sky_grab_spin (0..66) then sky_throw (1..4): x right, y forward, z up (rig units). */
    static final float[] HAND = {
            0.530f, 0.755f, 1.632f, 0.505f, 0.801f, 1.615f, 0.439f, 0.881f, 1.576f, 0.421f, 0.916f, 1.514f,
            0.425f, 0.889f, 1.506f, 0.488f, 0.587f, 1.594f, 0.530f, 0.384f, 1.537f, 0.341f, 0.642f, 1.344f,
            0.118f, 0.714f, 1.350f, -0.123f, 0.710f, 1.356f, -0.355f, 0.624f, 1.361f, -0.547f, 0.459f, 1.367f,
            -0.671f, 0.233f, 1.373f, -0.706f, -0.029f, 1.379f, -0.641f, -0.290f, 1.385f, -0.477f, -0.512f, 1.390f,
            -0.236f, -0.655f, 1.396f, 0.048f, -0.691f, 1.402f, 0.327f, -0.607f, 1.407f, 0.549f, -0.411f, 1.413f,
            0.669f, -0.135f, 1.419f, 0.658f, 0.171f, 1.424f, 0.510f, 0.445f, 1.430f, 0.250f, 0.625f, 1.435f,
            -0.068f, 0.666f, 1.441f, -0.372f, 0.552f, 1.446f, -0.588f, 0.303f, 1.452f, -0.657f, -0.024f, 1.457f,
            -0.554f, -0.346f, 1.462f, -0.300f, -0.576f, 1.468f, 0.040f, -0.644f, 1.473f, 0.369f, -0.525f, 1.478f,
            0.589f, -0.246f, 1.483f, 0.625f, 0.111f, 1.488f, 0.460f, 0.433f, 1.493f, 0.141f, 0.612f, 1.498f,
            -0.227f, 0.581f, 1.504f, -0.515f, 0.344f, 1.509f, -0.615f, -0.019f, 1.513f, -0.482f, -0.374f, 1.518f,
            -0.162f, -0.584f, 1.523f, 0.223f, -0.559f, 1.528f, 0.516f, -0.304f, 1.533f, 0.589f, 0.081f, 1.538f,
            0.406f, 0.430f, 1.542f, 0.041f, 0.586f, 1.547f, -0.342f, 0.473f, 1.552f, -0.563f, 0.136f, 1.556f,
            -0.509f, -0.265f, 1.561f, -0.203f, -0.532f, 1.565f, 0.206f, -0.527f, 1.570f, 0.512f, -0.242f, 1.570f,
            0.538f, 0.179f, 1.570f, 0.260f, 0.504f, 1.570f, -0.172f, 0.541f, 1.570f, -0.505f, 0.257f, 1.570f,
            -0.535f, -0.185f, 1.570f, -0.232f, -0.516f, 1.570f, 0.221f, -0.521f, 1.570f, 0.535f, -0.186f, 1.570f,
            0.495f, 0.276f, 1.570f, 0.119f, 0.555f, 1.570f, -0.344f, 0.451f, 1.570f, -0.566f, 0.027f, 1.570f,
            -0.379f, -0.420f, 1.570f, 0.090f, -0.558f, 1.570f, 0.495f, -0.275f, 1.570f, 0.620f, -0.462f, 1.315f,
            0.663f, -0.466f, 1.187f, 0.540f, 0.867f, 1.400f, 0.041f, 1.067f, 1.465f,
    };

    private SkyGrabSystem() {}

    // ================================================================== requests (key X)

    /** X: the uppercut, or - while the window is open - the pursuit. */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (s.skyPhase == WINDOW) requestPursuit(player, s, seq);
        else requestUppercut(player, s, seq);
    }

    private static void requestUppercut(ServerPlayer player, CombatState s, int seq) {
        long now = player.level().getGameTime();
        if (!CombatSystem.canUseCombat(player, s) || now < s.ability2ReadyAt || s.skyPhase != NONE
                || !PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        AttackDefinition def = AttackDefinition.of(CombatAction.SKY_UPPERCUT);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.bufferedM1 = false;
        s.nextComboIndex = 0;
        s.lastSeq = seq;
        // a miss costs the short cooldown; a hit extends it to the full one
        s.ability2ReadyAt = now + CombatConfig.get().skyGrabMissCooldownTicks;
        s.selfDirty = true;
        NetworkManager.sendAction(player, CombatAction.SKY_UPPERCUT, seq);
    }

    private static void requestPursuit(ServerPlayer player, CombatState s, int seq) {
        CombatConfig cfg = CombatConfig.get();
        long now = player.level().getGameTime();
        LivingEntity target = target(player, s);
        boolean ok = target != null && now - s.skyPhaseStart <= cfg.skyGrabPursuitWindowTicks + 2
                && player.distanceTo(target) < 32 && CombatSystem.canUseCombat(player, s) && !s.type().isIncapacitated();
        if (!ok) {
            NetworkManager.sendReject(player, seq);
            end(player, s, target, false);
            return;
        }
        s.skyPhase = PURSUIT;
        s.skyPhaseStart = now;
        AttackDefinition def = AttackDefinition.of(CombatAction.SKY_PURSUIT);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.lastSeq = seq;
        s.noFallUntilLanding = true;
        NetworkManager.sendAction(player, CombatAction.SKY_PURSUIT, seq);
        NetworkManager.sendSkyGrab(player, target, PURSUIT);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky pursuit: player {} target {}", player.position(), target.position());
    }

    /** The pursuing client says its hand reached the foot: checked against the server's positions (with latency slack). */
    public static void requestGrab(ServerPlayer player, int seq) {
        CombatConfig cfg = CombatConfig.get();
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        LivingEntity target = target(player, s);
        if (s.skyPhase != PURSUIT || target == null) return;
        Vec3 hand = player.position().add(0, 1.45, 0).add(Vec3.directionFromRotation(0, player.getYRot()).scale(0.5));
        double d = hand.distanceTo(target.position());
        if (d > cfg.skyGrabServerReach || now - s.skyPhaseStart > cfg.skyGrabPursuitMaxTicks + 6) {
            if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky grab REFUSED d={} t={}", d, now - s.skyPhaseStart);
            end(player, s, target, false);
            return;
        }
        s.skyPhase = HOLD;
        s.skyPhaseStart = now;
        AttackDefinition def = AttackDefinition.of(CombatAction.SKY_GRAB_SPIN);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        CombatState ts = CombatStates.get(target);
        ts.heldBy = player.getId();
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        ts.fallOnLanding = true;
        ts.launchRemaining = 0;
        ts.noFallUntilLanding = true;
        if (!(target instanceof Player)) target.setNoGravity(true);
        CombatSystem.playOnMob(target, CombatAction.SKY_GRABBED);
        NetworkManager.sendAction(player, CombatAction.SKY_GRAB_SPIN, -1);
        NetworkManager.sendSkyGrab(player, target, HOLD);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky GRAB d={} after {} ticks at {}", d, now - s.skyPhaseStart, player.position());
    }

    // ================================================================== the uppercut lands

    /** Called by CombatSystem.applyHit for SKY_UPPERCUT once the damage went through. */
    public static void onUppercutHit(LivingEntity attacker, LivingEntity target, CombatState ts) {
        CombatConfig cfg = CombatConfig.get();
        long now = attacker.level().getGameTime();
        double kb = 1.0 - Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = cfg.skyGrabGroundTicks;
        ts.launchRemaining = 0;
        ts.noFallUntilLanding = true;
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        // straight up: a physical push, ~15 blocks
        target.setDeltaMovement(0, cfg.skyGrabLaunchVelocity * Math.max(0.35, kb), 0);
        target.hurtMarked = true;
        target.setOnGround(false);
        CombatSystem.playOnMob(target, CombatAction.SKY_LAUNCHED);
        CombatState s = CombatStates.get(attacker);
        s.ability2ReadyAt = now + cfg.skyGrabCooldownTicks;
        s.selfDirty = true;
        if (attacker instanceof ServerPlayer player) {
            s.skyPhase = WINDOW;
            s.skyTarget = target.getId();
            s.skyPhaseStart = now;
            NetworkManager.sendSkyGrab(player, target, WINDOW);
        }
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky uppercut hit {} at {}", target.getType().toShortString(), target.position());
    }

    // ================================================================== tick (every attacker in a sequence)

    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        if (s.noFallUntilLanding) {
            e.fallDistance = 0;
            if (e.onGround() && s.skyPhase == NONE && s.heldBy < 0 && e.tickCount % 2 == 0) s.noFallUntilLanding = false;
        }
        if (s.skyPhase == NONE || !(e instanceof ServerPlayer player)) return;
        long now = e.level().getGameTime();
        int t = (int) (now - s.skyPhaseStart);
        LivingEntity target = target(player, s);
        if (target == null || !target.isAlive()) {
            end(player, s, target, false);
            return;
        }
        // interrupted (stunned, knocked down...): the sequence stops, the target is let go
        boolean ownAction = s.is(CombatStateType.ATTACKING) && s.attack != null && (s.attack.action() == CombatAction.SKY_UPPERCUT
                || s.attack.action() == CombatAction.SKY_PURSUIT || s.attack.action() == CombatAction.SKY_GRAB_SPIN
                || s.attack.action() == CombatAction.SKY_THROW);
        switch (s.skyPhase) {
            case WINDOW -> {
                if (t > cfg.skyGrabPursuitWindowTicks + 2 || CombatStates.get(target).heldBy >= 0) end(player, s, target, false);
            }
            case PURSUIT -> {
                if (!ownAction || t > cfg.skyGrabPursuitMaxTicks + 6) {
                    if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky pursuit failed (t={}, own={})", t, ownAction);
                    end(player, s, target, false);
                }
            }
            case HOLD -> {
                if (!ownAction || !CombatSystem.canUseCombat(player, s)) {
                    end(player, s, target, true);
                    return;
                }
                hold(player, target, Math.min(t, HOLD_TICKS));
                if (t >= HOLD_TICKS) {
                    s.skyPhase = THROW;
                    s.skyPhaseStart = now;
                    AttackDefinition def = AttackDefinition.of(CombatAction.SKY_THROW);
                    s.setType(CombatStateType.ATTACKING, def.totalTicks());
                    s.attack = def;
                    NetworkManager.sendAction(player, CombatAction.SKY_THROW, -1);
                    NetworkManager.sendSkyGrab(player, target, THROW);
                }
            }
            case THROW -> {
                if (t < RELEASE_TICK) {
                    hold(player, target, HOLD_TICKS + t);
                } else {
                    release(player, s, target, cfg);
                }
            }
            default -> {
            }
        }
    }

    /** Keeps the held target's foot on the hand (server side: clients draw it exactly on the animated hand). */
    private static void hold(ServerPlayer player, LivingEntity target, int tick) {
        Vec3 hand = handAt(player, tick);
        CombatState ts = CombatStates.get(target);
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        target.fallDistance = 0;
        if (target instanceof Player) {
            // a held player is placed by its own client (on the hand it sees); the server only keeps it stunned
            return;
        }
        target.setPos(hand.x, hand.y, hand.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        float yaw = (float) (Mth.atan2(player.getZ() - hand.z, player.getX() - hand.x) * Mth.RAD_TO_DEG) - 90f;
        target.setYRot(yaw);
        target.setYHeadRot(yaw);
        target.yBodyRot = yaw;
    }

    /** World position of the right hand at a tick of the grab (from HAND, rotated by the player's yaw). */
    public static Vec3 handAt(Entity player, int tick) {
        int i = Mth.clamp(tick, 0, HAND.length / 3 - 1) * 3;
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return player.position().add(right.scale(HAND[i] * MODEL_SCALE)).add(fwd.scale(HAND[i + 1] * MODEL_SCALE))
                .add(0, HAND[i + 2] * MODEL_SCALE, 0);
    }

    /** Tick 4 of the throw: the foot is let go, the body flies toward where the player looks NOW. */
    private static void release(ServerPlayer player, CombatState s, LivingEntity target, CombatConfig cfg) {
        CombatState ts = CombatStates.get(target);
        Vec3 look = player.getLookAngle();
        ts.heldBy = -1;
        if (!(target instanceof Player)) target.setNoGravity(false);
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.punch(player), cfg.skyGrabThrowDamage);
        ts.setType(CombatStateType.KNOCKDOWN, 200);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = cfg.skyGrabGroundTicks;
        ts.noFallUntilLanding = true;
        double vy = Mth.clamp(look.y * cfg.skyGrabThrowSpeed, -1.2, 0.9) + cfg.skyGrabThrowLift;
        LaunchSystem.launchAlong(player, target, ts, look, cfg.skyGrabThrowSpeed, cfg.skyGrabThrowDistance, vy);
        CombatSystem.playOnMob(target, CombatAction.SKY_THROWN);
        NetworkManager.sendSkyGrab(player, target, NONE);
        s.skyPhase = NONE;
        s.skyTarget = -1;
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky THROW look={} from {} target {}", look, player.position(), target.position());
    }

    /** Ends the sequence (miss, timeout, invalid target, interrupted). dropTarget: it was held - let it fall. */
    public static void end(ServerPlayer player, CombatState s, LivingEntity target, boolean dropTarget) {
        if (target != null) {
            CombatState ts = CombatStates.get(target);
            if (ts.heldBy == player.getId()) {
                ts.heldBy = -1;
                if (!(target instanceof Player)) target.setNoGravity(false);
                ts.setType(CombatStateType.KNOCKDOWN, 200);
                ts.fallOnLanding = true;
            }
        }
        boolean wasActive = s.skyPhase >= PURSUIT;
        s.skyPhase = NONE;
        s.skyTarget = -1;
        if (wasActive && s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action() != CombatAction.SKY_UPPERCUT) {
            s.setType(CombatStateType.IDLE, -1); // control back to the player (it falls without fall damage)
            s.selfDirty = true;
        }
        NetworkManager.sendSkyGrab(player, target, -1);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky sequence ended (drop={})", dropTarget);
    }

    private static LivingEntity target(ServerPlayer player, CombatState s) {
        if (s.skyTarget < 0) return null;
        Entity e = player.level().getEntity(s.skyTarget);
        return e instanceof LivingEntity l && l.isAlive() && !l.isRemoved() ? l : null;
    }
}
