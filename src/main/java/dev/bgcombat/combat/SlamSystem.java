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

/**
 * Ability 3 - Explosive Slam (server, authoritative). The target must be right in front; one press:
 * <pre>
 * TACKLE the right hand seizes it by the NECK and slams it down on its back (first explosion)
 * DRAG   running fast, grinding it along the ground by the neck (the camera steers)
 * LIFT   standing up, it is lifted overhead by the neck
 * SPIN   a fast spin on the spot (3 turns), the body flung out at arm's length
 * SLAM   smashed into the ground in front: the big explosion; the target bounces high, falls, lies down
 * </pre>
 * The held target's neck is on the player's animated right hand: the server places mobs from the authored hand
 * table, the clients read the real hand from Epic Fight every frame (ClientSlam).
 */
public final class SlamSystem {
    public static final int NONE = 0, TACKLE = 1, DRAG = 2, LIFT = 3, SPIN = 4, SLAM = 5;
    public static final int TACKLE_TICKS = 14, TACKLE_IMPACT = 10, DRAG_TICKS = 28, LIFT_TICKS = 10, SPIN_TICKS = 16,
            SLAM_TICKS = 24, SLAM_IMPACT = 6;
    /** First row of each step in HAND. */
    private static final int[] HAND_START = {0, 0, 14, 42, 52, 68};
    private static final int[] HAND_LEN = {1, 14, 28, 10, 16, 7};
    public static final float MODEL_SCALE = 0.9375f;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    /** Right hand (x right, y forward, z up; rig units) at every tick: tackle, drag, lift, spin, slam up to the impact. */
    static final float[] HAND = {
            0.386f, 0.791f, 1.370f, 0.388f, 0.768f, 1.462f, 0.391f, 0.607f, 1.670f, 0.391f, 0.574f, 1.693f,
            0.392f, 0.541f, 1.726f, 0.393f, 0.492f, 1.766f, 0.393f, 0.362f, 1.840f, 0.393f, 0.315f, 1.866f,
            0.388f, 1.051f, 1.095f, 0.377f, 1.062f, 0.436f, 0.375f, 1.026f, 0.365f, 0.375f, 1.019f, 0.360f,
            0.374f, 1.009f, 0.352f, 0.374f, 1.002f, 0.347f, 0.373f, 0.997f, 0.345f, 0.387f, 0.949f, 0.551f,
            0.408f, 0.867f, 0.560f, 0.410f, 0.858f, 0.653f, 0.410f, 0.868f, 0.664f, 0.411f, 0.878f, 0.572f,
            0.411f, 0.878f, 0.667f, 0.410f, 0.868f, 0.660f, 0.410f, 0.858f, 0.558f, 0.410f, 0.858f, 0.653f,
            0.410f, 0.868f, 0.660f, 0.411f, 0.878f, 0.572f, 0.411f, 0.878f, 0.667f, 0.410f, 0.868f, 0.660f,
            0.410f, 0.858f, 0.558f, 0.410f, 0.858f, 0.653f, 0.410f, 0.868f, 0.660f, 0.411f, 0.878f, 0.572f,
            0.411f, 0.878f, 0.667f, 0.410f, 0.868f, 0.660f, 0.410f, 0.858f, 0.558f, 0.410f, 0.858f, 0.653f,
            0.410f, 0.868f, 0.660f, 0.411f, 0.878f, 0.572f, 0.411f, 0.878f, 0.667f, 0.410f, 0.868f, 0.660f,
            0.410f, 0.858f, 0.558f, 0.410f, 0.857f, 0.557f, 0.410f, 0.857f, 0.557f, 0.421f, 0.843f, 0.629f,
            0.454f, 0.846f, 0.840f, 0.493f, 0.818f, 1.124f, 0.518f, 0.723f, 1.406f, 0.525f, 0.509f, 1.679f,
            0.469f, 0.057f, 1.915f, 0.427f, -0.196f, 1.912f, 0.417f, -0.252f, 1.901f, 0.416f, -0.258f, 1.899f,
            0.413f, -0.274f, 1.895f, 0.429f, 0.182f, 1.918f, 0.083f, 0.436f, 1.943f, -0.322f, 0.280f, 1.926f,
            -0.387f, -0.159f, 1.911f, -0.011f, -0.419f, 1.929f, 0.396f, -0.167f, 1.888f, 0.303f, 0.329f, 1.839f,
            -0.230f, 0.408f, 1.834f, -0.462f, -0.067f, 1.794f, -0.081f, -0.459f, 1.822f, 0.422f, -0.200f, 1.825f,
            0.288f, 0.369f, 1.796f, -0.313f, 0.348f, 1.833f, -0.383f, -0.267f, 1.778f, 0.239f, -0.400f, 1.834f,
            0.407f, 0.414f, 1.763f, 0.415f, 0.216f, 1.829f, 0.392f, -0.452f, 1.827f, 0.362f, -0.321f, 1.880f,
            0.341f, 1.144f, 1.063f, 0.275f, 1.008f, 0.292f, 0.268f, 0.939f, 0.233f,
    };

    private SlamSystem() {}

    public static int stepTicks(CombatAction a) {
        return switch (a) {
            case SLAM_TACKLE -> TACKLE_TICKS;
            case SLAM_DRAG -> DRAG_TICKS;
            case SLAM_LIFT -> LIFT_TICKS;
            case SLAM_SPIN -> SPIN_TICKS;
            case SLAM_SLAM -> SLAM_TICKS;
            default -> 20;
        };
    }

    public static CombatAction actionOf(int step) {
        return switch (step) {
            case TACKLE -> CombatAction.SLAM_TACKLE;
            case DRAG -> CombatAction.SLAM_DRAG;
            case LIFT -> CombatAction.SLAM_LIFT;
            case SPIN -> CombatAction.SLAM_SPIN;
            default -> CombatAction.SLAM_SLAM;
        };
    }

    /** The target's clip of each step. */
    public static CombatAction victimOf(int step) {
        return switch (step) {
            case TACKLE -> CombatAction.SLAM_V_TACKLE;
            case DRAG -> CombatAction.SLAM_V_DRAG;
            case LIFT -> CombatAction.SLAM_V_LIFT;
            case SPIN -> CombatAction.SLAM_V_SPIN;
            default -> CombatAction.SLAM_V_SLAM;
        };
    }

    /** The authored right hand at tick t of a step, in the world, for a player at pos with body yaw yawDeg. */
    public static Vec3 handAt(Vec3 pos, float yawDeg, int step, int t) {
        int s = Mth.clamp(step, 1, 5);
        int i = (HAND_START[s] + Mth.clamp(t, 0, HAND_LEN[s] - 1)) * 3;
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return pos.add(right.scale(HAND[i] * MODEL_SCALE)).add(fwd.scale(HAND[i + 1] * MODEL_SCALE)).add(0, HAND[i + 2] * MODEL_SCALE, 0);
    }

    // ================================================================== key press

    /** Key C: only with a target right in front, close. */
    public static void request(ServerPlayer player, int seq) {
        CombatConfig cfg = CombatConfig.get();
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        LivingEntity target = null;
        if (CombatSystem.canUseCombat(player, s) && now >= s.ability3ReadyAt && s.slamStep == NONE && s.pgStep == PursuitGrabSystem.NONE
                && PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)) {
            target = findTarget(player, cfg.slamGrabRange + 0.8); // latency slack
        }
        if (target == null) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam REFUSED (nobody right in front)");
            return;
        }
        s.lastSeq = seq;
        s.nextComboIndex = 0;
        s.bufferedM1 = false;
        CombatState ts = CombatStates.get(target);
        if (BlockSystem.blocks(target, ts, player.position())) {
            // a guard stops the grab: the guard takes it
            NetworkManager.sendHit(player, target, BlockSystem.absorb(target, ts, 3, now), target.position().add(0, target.getBbHeight() * 0.6, 0));
            s.ability3ReadyAt = now + cfg.slamCooldownTicks / 3;
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.ability3ReadyAt = now + cfg.slamCooldownTicks;
        s.slamTarget = target.getId();
        ts.heldBy = player.getId();
        ts.suspendUntil = 0;
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = false;
        ts.launchRemaining = 0;
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        ts.noFallUntilLanding = true;
        if (!(target instanceof Player)) target.setNoGravity(true);
        setStep(player, s, TACKLE, seq);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam SEIZE {} at {} (player {})", target.getType().toShortString(), target.position(), player.position());
    }

    /** The nearest valid target right in front (within range of the player's side), in sight. */
    private static LivingEntity findTarget(ServerPlayer player, double reach) {
        Vec3 fwd = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 c = player.position().add(0, 0.9, 0);
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        long now = player.level().getGameTime();
        for (LivingEntity t : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(reach + 1),
                t -> t != player && HitboxSystem.isValidTarget(player, t))) {
            Vec3 to = new Vec3(t.getX() - player.getX(), 0, t.getZ() - player.getZ());
            double d = to.length() - t.getBbWidth() * 0.5 - player.getBbWidth() * 0.5;
            if (d > reach || Math.abs(t.getY() - player.getY()) > 1.8) continue;
            if (to.length() > 0.3 && to.normalize().dot(fwd) < 0.5) continue; // in front
            CombatState ts = CombatStates.get(t);
            if (now < ts.invulnerableUntil || ts.heldBy >= 0) continue;
            if (player.level().clip(new ClipContext(c, t.position().add(0, t.getBbHeight() * 0.5, 0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            if (d < bestD) {
                bestD = d;
                best = t;
            }
        }
        return best;
    }

    private static void setStep(ServerPlayer player, CombatState s, int step, int seq) {
        CombatAction a = actionOf(step);
        s.slamStep = step;
        s.slamStepStart = player.level().getGameTime();
        AttackDefinition def = AttackDefinition.of(a);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        NetworkManager.sendAction(player, a, seq);
        LivingEntity target = target(player, s);
        if (target != null) CombatSystem.playOnMob(target, victimOf(step));
        NetworkManager.sendSlam(player, step, s.slamTarget);
    }

    // ================================================================== tick

    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        if (s.slamStep == NONE || !(e instanceof ServerPlayer player)) return;
        long now = e.level().getGameTime();
        int t = (int) (now - s.slamStepStart);
        LivingEntity target = target(player, s);
        boolean own = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action().isSlam();
        if (!own || !CombatSystem.canUseCombat(player, s) || (s.slamTarget >= 0 && target == null)) {
            end(player, s);
            return;
        }
        switch (s.slamStep) {
            case TACKLE -> {
                hold(player, target, TACKLE, t);
                if (t == TACKLE_IMPACT) tackleImpact(player, target, cfg);
                if (t >= TACKLE_TICKS) setStep(player, s, DRAG, -1);
            }
            case DRAG -> {
                hold(player, target, DRAG, t);
                if (t >= DRAG_TICKS) setStep(player, s, LIFT, -1);
            }
            case LIFT -> {
                hold(player, target, LIFT, t);
                if (t >= LIFT_TICKS) setStep(player, s, SPIN, -1);
            }
            case SPIN -> {
                hold(player, target, SPIN, t);
                if (t >= SPIN_TICKS) setStep(player, s, SLAM, -1);
            }
            case SLAM -> {
                if (t < SLAM_IMPACT) hold(player, target, SLAM, t);
                else if (t == SLAM_IMPACT && target != null) slamImpact(player, s, target, cfg);
                if (t >= SLAM_TICKS) end(player, s);
            }
            default -> end(player, s);
        }
    }

    private static void hold(ServerPlayer player, LivingEntity target, int step, int t) {
        CombatState ts = CombatStates.get(target);
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        target.fallDistance = 0;
        if (target instanceof Player) return; // a held player is placed by its own client
        Vec3 p = handAt(player.position(), player.yBodyRot, step, t);
        target.setPos(p.x, p.y, p.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        target.setYRot(player.yBodyRot);
        target.setYHeadRot(player.yBodyRot);
        target.yBodyRot = player.yBodyRot;
    }

    /** Slammed down on its back. */
    private static void tackleImpact(ServerPlayer player, LivingEntity target, CombatConfig cfg) {
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.punch(player), cfg.slamTackleDamage);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam TACKLE impact on {} at {} hp={}", target.getType().toShortString(), target.position(), target.getHealth());
    }

    /** Smashed into the ground: the target bounces high and lies down; everybody around is blown away. */
    private static void slamImpact(ServerPlayer player, CombatState s, LivingEntity target, CombatConfig cfg) {
        CombatState ts = CombatStates.get(target);
        Vec3 fwd = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 hand = handAt(player.position(), player.yBodyRot, SLAM, SLAM_IMPACT);
        Vec3 crater = ground(player, hand);
        if (!(target instanceof Player)) {
            target.setPos(crater.x, crater.y, crater.z);
            target.setNoGravity(false);
        }
        ts.heldBy = -1;
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.punch(player), cfg.slamDamage);
        double kb = 1.0 - Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        ts.setType(CombatStateType.KNOCKDOWN, 200);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = cfg.slamGroundTicks;
        ts.noFallUntilLanding = true;
        target.setDeltaMovement(fwd.x * 0.25 * kb, cfg.slamBounce * Math.max(0.5, kb), fwd.z * 0.25 * kb);
        target.hurtMarked = true;
        CombatSystem.playOnMob(target, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(player, target, HitKind.HIT, crater.add(0, 0.4, 0), CombatAction.BLAST_FLYING);

        int around = 0;
        double r = cfg.slamSplashRadius;
        Vec3 c = crater.add(0, 0.6, 0);
        for (LivingEntity o : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 1),
                o -> o != player && o != target && HitboxSystem.isValidTarget(player, o))) {
            Vec3 oc = o.position().add(0, o.getBbHeight() * 0.5, 0);
            if (oc.distanceTo(c) > r + o.getBbWidth() * 0.5) continue;
            if (player.level().clip(new ClipContext(c, oc, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            Vec3 away = new Vec3(o.getX() - c.x, 0, o.getZ() - c.z);
            away = away.lengthSqr() < 1e-4 ? fwd : away.normalize();
            CombatSystem.stunHit(player, o, cfg.slamSplashDamage, 18, away, cfg.slamSplashKnockback, 0.5, CombatAction.STUN_GUT);
            around++;
        }
        s.slamTarget = -1;
        NetworkManager.sendSlam(player, NONE, target.getId()); // = slammed: the clients let go
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam SLAM impact on {} at {} hp={} around={}", target.getType().toShortString(),
                target.position(), target.getHealth(), around);
    }

    /** The ground right under p (up to 3 blocks down), or p. */
    public static Vec3 ground(Entity e, Vec3 p) {
        Vec3 from = p.add(0, 0.6, 0);
        BlockHitResult hit = e.level().clip(new ClipContext(from, from.add(0, -3.6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return hit.getType() == HitResult.Type.MISS ? p : hit.getLocation();
    }

    /** Ends the sequence cleanly (invalid target, interrupted, or the slam is over). */
    public static void end(ServerPlayer player, CombatState s) {
        LivingEntity target = target(player, s);
        if (target != null) {
            CombatState ts = CombatStates.get(target);
            if (ts.heldBy == player.getId()) {
                ts.heldBy = -1;
                if (!(target instanceof Player)) target.setNoGravity(false);
                if (ts.is(CombatStateType.KNOCKDOWN)) {
                    ts.fallOnLanding = true;
                    ts.fallTicks = CombatConfig.get().slamGroundTicks;
                }
            }
        }
        boolean ownAction = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action().isSlam();
        s.slamStep = NONE;
        s.slamTarget = -1;
        if (ownAction) {
            s.setType(CombatStateType.IDLE, -1);
            s.selfDirty = true;
        }
        NetworkManager.sendSlam(player, -1, -1);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam sequence ended");
    }

    private static LivingEntity target(ServerPlayer player, CombatState s) {
        if (s.slamTarget < 0) return null;
        Entity e = player.level().getEntity(s.slamTarget);
        return e instanceof LivingEntity l && l.isAlive() && !l.isRemoved() ? l : null;
    }
}
