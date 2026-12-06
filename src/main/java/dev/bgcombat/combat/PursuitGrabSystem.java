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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ability 2 - Explosive Pursuit & Grab (server, authoritative). Two presses of the same key:
 * <pre>
 * 1st: POSE (arms drawn back) -> PROPEL (explosion behind: ~8 blocks forward, client-driven, the camera steers)
 *      -> BLAST (brake, hands crossed, thrust: the big explosion; the target hit is thrown away and then HANGS
 *      stunned in the air ~1 block above the ground) -> WINDOW
 * 2nd: PURSUIT (explosion behind, catapulted at the target's CURRENT position) -> HOLD (the hand closes on its
 *      foot, then 3 s spinning while advancing; the target hangs from the hand) -> THROW (released at tick 4
 *      toward where the player looks at that moment; walls break; it lands, lies down, gets up)
 * </pre>
 * Every step starts only if the previous one succeeded; a miss, a timeout, an invalid target or an interrupted
 * player ends it cleanly (the target falls into a normal knockdown, the player gets its controls back).
 */
public final class PursuitGrabSystem {
    public static final int NONE = 0, POSE = 1, PROPEL = 2, BLAST = 3, WINDOW = 4, PURSUIT = 5, HOLD = 6, THROW = 7;
    public static final int POSE_TICKS = 12, BLAST_TICKS = 24, BLAST_IMPACT = 9;
    /** pg_grab_spin: catch 0.3 s + spin 3 s; release tick inside pg_throw. */
    public static final int CATCH_TICKS = 6, HOLD_TICKS = 66, RELEASE_TICK = 4, THROW_TICKS = 18;
    public static final float MODEL_SCALE = 0.9375f;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    /** Right hand at every tick of pg_grab_spin (0..66) then pg_throw (1..4): x right, y forward, z up (rig units). */
    static final float[] HAND = {
            0.439f, 0.067f, 0.720f, 0.411f, 0.599f, 0.649f, 0.370f, 1.019f, 0.867f, 0.370f, 1.018f, 0.869f,
            0.370f, 1.018f, 0.869f, 0.393f, 0.824f, 1.297f, 0.418f, 0.503f, 1.408f, 0.235f, 0.615f, 1.322f,
            0.027f, 0.653f, 1.347f, -0.188f, 0.622f, 1.363f, -0.384f, 0.519f, 1.370f, -0.536f, 0.352f, 1.369f,
            -0.622f, 0.137f, 1.359f, -0.625f, -0.098f, 1.336f, -0.540f, -0.323f, 1.310f, -0.372f, -0.502f, 1.298f,
            -0.144f, -0.604f, 1.313f, 0.110f, -0.607f, 1.336f, 0.347f, -0.505f, 1.349f, 0.524f, -0.311f, 1.346f,
            0.604f, -0.056f, 1.327f, 0.565f, 0.212f, 1.301f, 0.409f, 0.439f, 1.276f, 0.164f, 0.573f, 1.298f,
            -0.119f, 0.581f, 1.316f, -0.376f, 0.453f, 1.328f, -0.544f, 0.215f, 1.317f, -0.576f, -0.077f, 1.294f,
            -0.457f, -0.351f, 1.265f, -0.215f, -0.531f, 1.279f, 0.089f, -0.562f, 1.294f, 0.368f, -0.430f, 1.306f,
            0.538f, -0.167f, 1.291f, 0.540f, 0.149f, 1.271f, 0.369f, 0.418f, 1.245f, 0.074f, 0.549f, 1.274f,
            -0.247f, 0.492f, 1.284f, -0.481f, 0.261f, 1.280f, -0.539f, -0.066f, 1.260f, -0.394f, -0.368f, 1.221f,
            -0.096f, -0.528f, 1.258f, 0.242f, -0.475f, 1.270f, 0.480f, -0.226f, 1.264f, 0.514f, 0.119f, 1.236f,
            0.324f, 0.414f, 1.216f, -0.011f, 0.523f, 1.250f, -0.342f, 0.391f, 1.255f, -0.511f, 0.075f, 1.238f,
            -0.431f, -0.278f, 1.186f, -0.136f, -0.491f, 1.224f, 0.229f, -0.452f, 1.241f, 0.477f, -0.172f, 1.234f,
            0.464f, 0.206f, 1.190f, 0.189f, 0.472f, 1.214f, -0.199f, 0.468f, 1.241f, -0.472f, 0.186f, 1.234f,
            -0.461f, -0.211f, 1.189f, -0.163f, -0.480f, 1.218f, 0.242f, -0.445f, 1.242f, 0.493f, -0.120f, 1.230f,
            0.418f, 0.288f, 1.173f, 0.058f, 0.505f, 1.228f, -0.345f, 0.373f, 1.242f, -0.507f, -0.024f, 1.216f,
            -0.302f, -0.407f, 1.196f, 0.128f, -0.490f, 1.239f, 0.465f, -0.203f, 1.235f, 0.560f, -0.379f, 1.144f,
            0.665f, -0.460f, 1.113f, 0.245f, 1.032f, 1.278f, -0.012f, 1.092f, 1.275f,
    };

    private PursuitGrabSystem() {}

    public static int stepTicks(CombatAction a) {
        CombatConfig cfg = CombatConfig.get();
        return switch (a) {
            case PG_POSE -> POSE_TICKS;
            case PG_PROPEL -> cfg.pgPropelTicks + 1;
            case PG_BLAST -> BLAST_TICKS;
            case PG_PURSUIT -> cfg.pgPursuitMaxTicks + 8;
            case PG_GRAB_SPIN -> HOLD_TICKS + 4;
            case PG_THROW -> THROW_TICKS;
            default -> 20;
        };
    }

    private static CombatAction actionOf(int step) {
        return switch (step) {
            case POSE -> CombatAction.PG_POSE;
            case PROPEL -> CombatAction.PG_PROPEL;
            case BLAST -> CombatAction.PG_BLAST;
            case PURSUIT -> CombatAction.PG_PURSUIT;
            case HOLD -> CombatAction.PG_GRAB_SPIN;
            default -> CombatAction.PG_THROW;
        };
    }

    // ================================================================== key presses

    /** Key X: the first activation, or the second one while the blasted target hangs in the air. */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (s.pgStep == WINDOW || (s.pgStep == BLAST && s.pgTarget >= 0)) {
            requestPursuit(player, s, seq);
            return;
        }
        long now = player.level().getGameTime();
        if (!CombatSystem.canUseCombat(player, s) || now < s.ability2ReadyAt || s.pgStep != NONE
                || !PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.ability2ReadyAt = now + CombatConfig.get().pgCooldownTicks;
        s.pgTarget = -1;
        s.lastSeq = seq;
        s.nextComboIndex = 0;
        s.bufferedM1 = false;
        setStep(player, s, POSE, seq);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server pg: pose at {}", player.position());
    }

    private static void requestPursuit(ServerPlayer player, CombatState s, int seq) {
        CombatConfig cfg = CombatConfig.get();
        long now = player.level().getGameTime();
        LivingEntity target = target(player, s);
        boolean ok = target != null && CombatStates.get(target).suspendUntil > now && player.distanceTo(target) < 24
                && CombatSystem.canUseCombat(player, s) && !s.type().isIncapacitated();
        if (!ok) {
            NetworkManager.sendReject(player, seq);
            return;
        }
        CombatState ts = CombatStates.get(target);
        ts.suspendUntil = Math.max(ts.suspendUntil, now + cfg.pgPursuitMaxTicks + 10); // it waits in the air
        s.lastSeq = seq;
        setStep(player, s, PURSUIT, seq);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server pg pursuit: player {} target {}", player.position(), target.position());
    }

    /** The pursuing client: the hand reached the foot (checked against the server's positions, latency slack). */
    public static void requestGrab(ServerPlayer player, int seq) {
        CombatConfig cfg = CombatConfig.get();
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        LivingEntity target = target(player, s);
        if (s.pgStep != PURSUIT || target == null) return;
        Vec3 hand = player.position().add(0, 0.9, 0).add(Vec3.directionFromRotation(0, player.getYRot()).scale(0.6));
        double d = hand.distanceTo(target.position());
        if (d > cfg.pgServerReach || now - s.pgStepStart > cfg.pgPursuitMaxTicks + 6) {
            if (DEBUG) BGCombat.LOGGER.info("[autotest] server pg grab REFUSED d={} t={}", d, now - s.pgStepStart);
            end(player, s);
            return;
        }
        Vec3 adv = Vec3.directionFromRotation(0, player.getYRot());
        s.pgAdvX = adv.x;
        s.pgAdvZ = adv.z;
        CombatState ts = CombatStates.get(target);
        ts.heldBy = player.getId();
        ts.suspendUntil = 0;
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        ts.fallOnLanding = false;
        ts.launchRemaining = 0;
        ts.noFallUntilLanding = true;
        if (!(target instanceof Player)) target.setNoGravity(true);
        CombatSystem.playOnMob(target, CombatAction.PG_GRABBED);
        setStep(player, s, HOLD, -1);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server pg GRAB d={} target {} (y above ground {})", d, target.position(), heightAboveGround(target));
    }

    private static void setStep(ServerPlayer player, CombatState s, int step, int seq) {
        CombatAction a = actionOf(step);
        s.pgStep = step;
        s.pgStepStart = player.level().getGameTime();
        if (step != WINDOW) {
            AttackDefinition def = AttackDefinition.of(a);
            s.setType(CombatStateType.ATTACKING, def.totalTicks());
            s.attack = def;
            s.hitThisAttack.clear();
            NetworkManager.sendAction(player, a, seq);
        }
        NetworkManager.sendPg(player, step, s.pgTarget);
    }

    // ================================================================== tick

    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        long now = e.level().getGameTime();
        if (s.noFallUntilLanding) {
            e.fallDistance = 0;
            if (e.onGround() && s.heldBy < 0 && s.suspendUntil <= now && !s.is(CombatStateType.KNOCKDOWN) && e.tickCount % 2 == 0) {
                s.noFallUntilLanding = false;
            }
        }
        if (s.suspendUntil > 0) suspend(e, s, cfg, now);
        if (s.pgStep == NONE || !(e instanceof ServerPlayer player)) return;
        int t = (int) (now - s.pgStepStart);
        LivingEntity target = target(player, s);
        if (s.pgStep == WINDOW) {
            if (target == null || t > cfg.pgWindowTicks) end(player, s); // too late: it falls
            return;
        }
        boolean own = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action().isPursuitGrab();
        if (!own || !CombatSystem.canUseCombat(player, s) || (s.pgStep >= PURSUIT && target == null)) {
            end(player, s);
            return;
        }
        switch (s.pgStep) {
            case POSE -> {
                if (t >= POSE_TICKS) setStep(player, s, PROPEL, -1);
            }
            case PROPEL -> {
                if (t >= cfg.pgPropelTicks) setStep(player, s, BLAST, -1);
            }
            case BLAST -> {
                if (t == BLAST_IMPACT) {
                    LivingEntity main = blast(player, s, cfg);
                    if (main == null) {
                        s.ability2ReadyAt = now + cfg.pgMissCooldownTicks;
                        s.selfDirty = true;
                    } else {
                        s.pgTarget = main.getId();
                        NetworkManager.sendPg(player, WINDOW, s.pgTarget); // the second press is possible now
                    }
                }
                if (t >= BLAST_TICKS) {
                    if (target(player, s) != null) {
                        s.pgStep = WINDOW;
                        s.pgStepStart = now - (BLAST_TICKS - BLAST_IMPACT);
                        s.setType(CombatStateType.IDLE, -1); // free to move while it hangs there
                        s.selfDirty = true;
                    } else {
                        end(player, s);
                    }
                }
            }
            case PURSUIT -> {
                if (t > cfg.pgPursuitMaxTicks + 6) {
                    if (DEBUG) BGCombat.LOGGER.info("[autotest] server pg pursuit failed (t={})", t);
                    end(player, s);
                }
            }
            case HOLD -> {
                hold(player, target, Math.min(t, HOLD_TICKS));
                if (t >= HOLD_TICKS) setStep(player, s, THROW, -1);
            }
            case THROW -> {
                if (t < RELEASE_TICK) hold(player, target, HOLD_TICKS + t);
                else release(player, s, target, cfg);
            }
            default -> end(player, s);
        }
    }

    /** Hanging stunned in the air ~1 block above the ground (it keeps drifting from the blast's push). */
    private static void suspend(LivingEntity e, CombatState s, CombatConfig cfg, long now) {
        if (s.heldBy >= 0) return;
        if (now >= s.suspendUntil || !e.isAlive()) {
            // nobody came: it falls, lies on the ground, gets up
            s.suspendUntil = 0;
            if (!(e instanceof Player)) e.setNoGravity(false);
            if (s.is(CombatStateType.KNOCKDOWN)) {
                s.fallOnLanding = true;
                s.fallTicks = cfg.pgGroundTicks;
            }
            return;
        }
        double h = heightAboveGround(e);
        if (!(e instanceof Player)) e.setNoGravity(h < 8);
        if (h >= 8) return;
        Vec3 v = e.getDeltaMovement();
        double vy = Mth.clamp((cfg.pgSuspendHeight - h) * 0.35, -0.45, 0.45);
        e.setDeltaMovement(v.x * (LaunchSystem.isLaunching(s) ? 1.0 : 0.8), vy, v.z * (LaunchSystem.isLaunching(s) ? 1.0 : 0.8));
        e.hurtMarked = true;
        e.fallDistance = 0;
    }

    private static double heightAboveGround(Entity e) {
        Vec3 from = e.position().add(0, 0.05, 0);
        BlockHitResult hit = e.level().clip(new ClipContext(from, from.add(0, -8.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return hit.getType() == HitResult.Type.MISS ? 99 : e.getY() - hit.getLocation().y;
    }

    // ================================================================== the hits

    /** The big explosion: everybody in a cone in front (in sight) is hit, stunned and thrown away to hang in the air. */
    private static LivingEntity blast(ServerPlayer player, CombatState s, CombatConfig cfg) {
        Vec3 fwd = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 eye = player.position().add(0, 1.0, 0);
        double cos = Math.cos(Math.toRadians(cfg.pgBlastAngle));
        List<LivingEntity> hit = new ArrayList<>();
        Vec3 c = eye.add(fwd.scale(cfg.pgBlastRange * 0.5));
        for (LivingEntity t : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(cfg.pgBlastRange + 1),
                t -> t != player && HitboxSystem.isValidTarget(player, t))) {
            Vec3 to = t.position().add(0, t.getBbHeight() * 0.5, 0).subtract(eye);
            Vec3 h = new Vec3(to.x, 0, to.z);
            if (to.length() > cfg.pgBlastRange + t.getBbWidth() * 0.5) continue;
            if (to.length() > 1.2 && h.lengthSqr() > 1e-4 && h.normalize().dot(fwd) < cos) continue;
            if (!inSight(player, eye, t)) continue;
            hit.add(t);
        }
        hit.sort(Comparator.comparingDouble(player::distanceToSqr));
        LivingEntity main = null;
        long now = player.level().getGameTime();
        for (LivingEntity t : hit) {
            CombatState ts = CombatStates.get(t);
            if (now < ts.invulnerableUntil) continue;
            Vec3 pos = t.position().add(0, t.getBbHeight() * 0.6, 0);
            if (BlockSystem.blocks(t, ts, player.position())) {
                NetworkManager.sendHit(player, t, BlockSystem.absorb(t, ts, 3, now), pos);
                continue;
            }
            t.invulnerableTime = 0;
            if (!t.hurt(ModDamageTypes.punch(player), cfg.pgBlastDamage) || !t.isAlive()) continue;
            double kb = 1.0 - Mth.clamp(t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
            Vec3 away = new Vec3(t.getX() - player.getX(), 0, t.getZ() - player.getZ());
            away = away.lengthSqr() < 1e-4 ? fwd : away.normalize();
            ts.setType(CombatStateType.KNOCKDOWN, 400);
            ts.knockdownX = Double.NaN;
            ts.knockdownZ = Double.NaN;
            ts.fallOnLanding = false;
            ts.bufferedM1 = false;
            ts.blockHeld = false;
            ts.noFallUntilLanding = true;
            ts.suspendUntil = now + cfg.pgWindowTicks + 4;
            LaunchSystem.launchAlong(player, t, ts, away, cfg.pgBlastThrowSpeed * Math.max(0.3, kb), cfg.pgBlastThrowDistance * Math.max(0.3, kb), 0.35);
            CombatSystem.playOnMob(t, CombatAction.PG_BLASTED);
            NetworkManager.sendHit(player, t, HitKind.HIT, pos, CombatAction.PG_BLASTED);
            if (main == null) main = t;
        }
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server pg BLAST: {} caught, main={}", hit.size(), main == null ? null : main.position());
        return main;
    }

    /** Keeps the held target's foot on the hand (server side; clients draw it exactly on the animated hand). */
    private static void hold(ServerPlayer player, LivingEntity target, int tick) {
        Vec3 hand = handAt(player, tick);
        CombatState ts = CombatStates.get(target);
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        target.fallDistance = 0;
        if (target instanceof Player) return; // a held player is placed by its own client
        target.setPos(hand.x, hand.y, hand.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        target.setYRot(player.yBodyRot);
        target.setYHeadRot(player.yBodyRot);
        target.yBodyRot = player.yBodyRot;
    }

    public static Vec3 handAt(Entity player, int tick) {
        int i = Mth.clamp(tick, 0, HAND.length / 3 - 1) * 3;
        float yaw = (player instanceof LivingEntity l ? l.yBodyRot : player.getYRot()) * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return player.position().add(right.scale(HAND[i] * MODEL_SCALE)).add(fwd.scale(HAND[i + 1] * MODEL_SCALE))
                .add(0, HAND[i + 2] * MODEL_SCALE, 0);
    }

    /** Release (tick 4 of the throw): the body flies toward where the player looks NOW. */
    private static void release(ServerPlayer player, CombatState s, LivingEntity target, CombatConfig cfg) {
        CombatState ts = CombatStates.get(target);
        Vec3 look = player.getLookAngle();
        ts.heldBy = -1;
        if (!(target instanceof Player)) target.setNoGravity(false);
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.punch(player), cfg.pgThrowDamage);
        ts.setType(CombatStateType.KNOCKDOWN, 200);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = cfg.pgGroundTicks;
        ts.noFallUntilLanding = true;
        double vy = Mth.clamp(look.y * cfg.pgThrowSpeed, -0.8, 0.9) + cfg.pgThrowLift;
        LaunchSystem.launchAlong(player, target, ts, look, cfg.pgThrowSpeed, cfg.pgThrowDistance, vy);
        CombatSystem.playOnMob(target, CombatAction.PG_THROWN);
        NetworkManager.sendPg(player, NONE, target.getId()); // = thrown
        s.pgStep = NONE;
        s.pgTarget = -1;
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server pg THROW look={} from {} target {}", look, player.position(), target.position());
    }

    /** Ends the sequence cleanly (miss, timeout, invalid target, interrupted). */
    public static void end(ServerPlayer player, CombatState s) {
        LivingEntity target = target(player, s);
        if (target != null) {
            CombatState ts = CombatStates.get(target);
            if (ts.heldBy == player.getId() || ts.suspendUntil > 0) {
                ts.heldBy = -1;
                ts.suspendUntil = 0;
                if (!(target instanceof Player)) target.setNoGravity(false);
                if (ts.is(CombatStateType.KNOCKDOWN)) {
                    ts.fallOnLanding = true;
                    ts.fallTicks = CombatConfig.get().pgGroundTicks;
                }
            }
        }
        boolean ownAction = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action().isPursuitGrab();
        s.pgStep = NONE;
        s.pgTarget = -1;
        if (ownAction) {
            s.setType(CombatStateType.IDLE, -1);
            s.selfDirty = true;
        }
        NetworkManager.sendPg(player, -1, -1);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server pg sequence ended");
    }

    private static boolean inSight(ServerPlayer player, Vec3 from, LivingEntity t) {
        Vec3 to = t.position().add(0, t.getBbHeight() * 0.5, 0);
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    private static LivingEntity target(ServerPlayer player, CombatState s) {
        if (s.pgTarget < 0) return null;
        Entity e = player.level().getEntity(s.pgTarget);
        return e instanceof LivingEntity l && l.isAlive() && !l.isRemoved() ? l : null;
    }
}
