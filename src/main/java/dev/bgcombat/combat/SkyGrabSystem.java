package dev.bgcombat.combat;

import dev.bgcombat.BGCombat;
import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.combat.state.CombatStates;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import dev.bgcombat.registry.ModDamageTypes;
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
            0.410f, 0.892f, 1.510f, 0.372f, 0.615f, 1.629f, 0.361f, 0.418f, 1.606f, 0.209f, 0.541f, 1.479f,
            0.026f, 0.574f, 1.486f, -0.161f, 0.545f, 1.492f, -0.330f, 0.454f, 1.499f, -0.461f, 0.309f, 1.505f,
            -0.534f, 0.124f, 1.511f, -0.536f, -0.077f, 1.517f, -0.463f, -0.267f, 1.523f, -0.322f, -0.418f, 1.529f,
            -0.131f, -0.504f, 1.535f, 0.080f, -0.508f, 1.541f, 0.276f, -0.426f, 1.547f, 0.423f, -0.269f, 1.553f,
            0.491f, -0.062f, 1.558f, 0.463f, 0.154f, 1.564f, 0.343f, 0.339f, 1.570f, 0.152f, 0.451f, 1.575f,
            -0.070f, 0.464f, 1.580f, -0.274f, 0.372f, 1.585f, -0.412f, 0.194f, 1.591f, -0.447f, -0.029f, 1.596f,
            -0.368f, -0.241f, 1.601f, -0.195f, -0.387f, 1.605f, 0.029f, -0.426f, 1.610f, 0.241f, -0.344f, 1.615f,
            0.380f, -0.163f, 1.620f, 0.403f, 0.063f, 1.624f, 0.300f, 0.267f, 1.629f, 0.104f, 0.382f, 1.633f,
            -0.123f, 0.369f, 1.637f, -0.304f, 0.232f, 1.641f, -0.375f, 0.016f, 1.645f, -0.310f, -0.200f, 1.649f,
            -0.131f, -0.338f, 1.653f, 0.094f, -0.344f, 1.657f, 0.277f, -0.215f, 1.660f, 0.345f, -0.002f, 1.664f,
            0.269f, 0.208f, 1.667f, 0.081f, 0.325f, 1.671f, -0.139f, 0.299f, 1.674f, -0.292f, 0.140f, 1.677f,
            -0.309f, -0.079f, 1.680f, -0.180f, -0.256f, 1.683f, 0.033f, -0.307f, 1.686f, 0.235f, -0.201f, 1.686f,
            0.309f, 0.017f, 1.686f, 0.210f, 0.229f, 1.686f, -0.013f, 0.310f, 1.686f, -0.229f, 0.209f, 1.686f,
            -0.309f, -0.020f, 1.686f, -0.197f, -0.238f, 1.686f, 0.041f, -0.306f, 1.686f, 0.255f, -0.175f, 1.686f,
            0.301f, 0.074f, 1.686f, 0.142f, 0.276f, 1.686f, -0.116f, 0.288f, 1.686f, -0.295f, 0.096f, 1.686f,
            -0.261f, -0.166f, 1.686f, -0.033f, -0.307f, 1.686f, 0.221f, -0.216f, 1.686f, 0.403f, -0.484f, 1.462f,
            0.552f, -0.538f, 1.250f, 0.535f, 0.838f, 1.440f, 0.041f, 1.067f, 1.465f,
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
