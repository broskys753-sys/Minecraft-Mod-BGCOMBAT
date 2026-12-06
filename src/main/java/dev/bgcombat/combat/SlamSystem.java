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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Ability 3 - Explosive Slam (server, authoritative), one press:
 * <pre>
 * RUSH   explosion behind, lunge forward (client-driven, the camera steers); a target reached is seized
 * TACKLE thrown down on its back: explosion, crater, rocks
 * DRAG   dragged along the ground (the camera steers), a scraping trail
 * LIFT   lifted overhead, energy builds up
 * SLAM   smashed into the ground: the big explosion; the target bounces high, falls, lies down
 * </pre>
 * While held the target is placed every tick at {@link #offset} in front of the player (clients do the same
 * every frame, so it follows the player exactly).
 */
public final class SlamSystem {
    public static final int NONE = 0, RUSH = 1, TACKLE = 2, DRAG = 3, LIFT = 4, SLAM = 5;
    public static final int TACKLE_TICKS = 12, TACKLE_IMPACT = 8, DRAG_TICKS = 22, LIFT_TICKS = 16, SLAM_TICKS = 24, SLAM_IMPACT = 6;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    private SlamSystem() {}

    public static int stepTicks(CombatAction a) {
        CombatConfig cfg = CombatConfig.get();
        return switch (a) {
            case SLAM_RUSH -> cfg.slamRushTicks + 8;
            case SLAM_TACKLE -> TACKLE_TICKS;
            case SLAM_DRAG -> DRAG_TICKS;
            case SLAM_LIFT -> LIFT_TICKS;
            case SLAM_SLAM -> SLAM_TICKS;
            default -> 20;
        };
    }

    private static CombatAction actionOf(int step) {
        return switch (step) {
            case RUSH -> CombatAction.SLAM_RUSH;
            case TACKLE -> CombatAction.SLAM_TACKLE;
            case DRAG -> CombatAction.SLAM_DRAG;
            case LIFT -> CombatAction.SLAM_LIFT;
            default -> CombatAction.SLAM_SLAM;
        };
    }

    /**
     * Where the held target's origin is at tick t of a step, in the player's frame (blocks):
     * x right, y up, z forward. Shared by the server and the clients.
     */
    public static Vec3 offset(int step, float t) {
        switch (step) {
            case TACKLE:
                return new Vec3(0, 0, Mth.lerp(Mth.clamp(t / TACKLE_IMPACT, 0f, 1f), 1.0f, 0.9f));
            case DRAG:
                return new Vec3(0, 0, Mth.lerp(Mth.clamp(t / 4f, 0f, 1f), 0.9f, 0.85f));
            case LIFT: {
                if (t <= 6) {
                    float k = smooth(t / 6f);
                    return new Vec3(0, Mth.lerp(k, 0f, 1.0f), Mth.lerp(k, 0.85f, 0.6f));
                }
                float k = smooth(Mth.clamp((t - 6) / 6f, 0f, 1f));
                return new Vec3(0, Mth.lerp(k, 1.0f, 1.77f), Mth.lerp(k, 0.6f, -0.15f));
            }
            case SLAM: {
                if (t <= 2) {
                    float k = Mth.clamp(t / 2f, 0f, 1f);
                    return new Vec3(0, Mth.lerp(k, 1.77f, 1.75f), Mth.lerp(k, -0.15f, -0.35f));
                }
                if (t <= 4) {
                    float k = (t - 2) / 2f;
                    return new Vec3(0, Mth.lerp(k, 1.75f, 1.9f), Mth.lerp(k, -0.35f, 0.6f));
                }
                float k = Mth.clamp((t - 4) / 2f, 0f, 1f);
                return new Vec3(0, Mth.lerp(k * k, 1.9f, 0.0f), Mth.lerp(k, 0.6f, 1.0f));
            }
            default:
                return new Vec3(0, 0, 1.0);
        }
    }

    private static float smooth(float k) {
        k = Mth.clamp(k, 0f, 1f);
        return k * k * (3 - 2 * k);
    }

    /** Player-frame offset to the world, for a player at pos with body yaw yawDeg. */
    public static Vec3 toWorld(Vec3 pos, float yawDeg, Vec3 off) {
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return pos.add(right.scale(off.x)).add(0, off.y, 0).add(fwd.scale(off.z));
    }

    /** The held target's body yaw: lying across, in front of the player. */
    public static float targetYaw(float playerYaw) {
        return playerYaw + 90f;
    }

    // ================================================================== key presses

    /** Key C. */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        if (!CombatSystem.canUseCombat(player, s) || now < s.ability3ReadyAt || s.slamStep != NONE
                || s.pgStep != PursuitGrabSystem.NONE
                || !PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.ability3ReadyAt = now + CombatConfig.get().slamCooldownTicks;
        s.slamTarget = -1;
        s.lastSeq = seq;
        s.nextComboIndex = 0;
        s.bufferedM1 = false;
        setStep(player, s, RUSH, seq);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam: rush at {}", player.position());
    }

    /** The rushing client touched somebody: the nearest valid target in front, in reach, is seized. */
    public static void requestSeize(ServerPlayer player, int seq) {
        CombatConfig cfg = CombatConfig.get();
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        if (s.slamStep != RUSH || now - s.slamStepStart > cfg.slamRushTicks + 6) return;
        Vec3 fwd = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 c = player.position().add(0, 0.9, 0);
        double reach = cfg.slamGrabRange + 1.2; // latency slack
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity t : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(reach + 1),
                t -> t != player && HitboxSystem.isValidTarget(player, t))) {
            Vec3 to = new Vec3(t.getX() - player.getX(), 0, t.getZ() - player.getZ());
            double d = to.length() - t.getBbWidth() * 0.5;
            if (d > reach || Math.abs(t.getY() - player.getY()) > 2.5) continue;
            if (d > 0.6 && to.normalize().dot(fwd) < 0.3) continue;
            CombatState ts = CombatStates.get(t);
            if (now < ts.invulnerableUntil || ts.heldBy >= 0) continue;
            if (player.level().clip(new ClipContext(c, t.position().add(0, t.getBbHeight() * 0.5, 0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            if (d < bestD) {
                bestD = d;
                best = t;
            }
        }
        if (best == null) {
            if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam seize REFUSED (nobody in reach)");
            return;
        }
        CombatState ts = CombatStates.get(best);
        if (BlockSystem.blocks(best, ts, player.position())) {
            // a guard stops the tackle: the guard takes the hit, the rush ends
            NetworkManager.sendHit(player, best, BlockSystem.absorb(best, ts, 3, now), best.position().add(0, best.getBbHeight() * 0.6, 0));
            s.ability3ReadyAt = now + cfg.slamMissCooldownTicks;
            end(player, s);
            return;
        }
        s.slamTarget = best.getId();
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
        if (!(best instanceof Player)) best.setNoGravity(true);
        CombatSystem.playOnMob(best, CombatAction.STUN_GUT);
        setStep(player, s, TACKLE, -1);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam SEIZE {} d={} at {}", best.getType().toShortString(), bestD, best.position());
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
        NetworkManager.sendSlam(player, step, s.slamTarget);
    }

    // ================================================================== tick

    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        if (s.slamStep == NONE || !(e instanceof ServerPlayer player)) return;
        long now = e.level().getGameTime();
        int t = (int) (now - s.slamStepStart);
        LivingEntity target = target(player, s);
        boolean own = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action().isSlam();
        if (!own || !CombatSystem.canUseCombat(player, s) || (s.slamStep >= TACKLE && s.slamTarget >= 0 && target == null)) {
            end(player, s);
            return;
        }
        switch (s.slamStep) {
            case RUSH -> {
                if (t > cfg.slamRushTicks + 6) {
                    if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam rush missed");
                    s.ability3ReadyAt = now + cfg.slamMissCooldownTicks;
                    end(player, s);
                }
            }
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
                if (t >= LIFT_TICKS) setStep(player, s, SLAM, -1);
            }
            case SLAM -> {
                if (t < SLAM_IMPACT) hold(player, target, SLAM, t);
                else if (t == SLAM_IMPACT) slamImpact(player, s, target, cfg);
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
        Vec3 p = toWorld(player.position(), player.yBodyRot, offset(step, t));
        target.setPos(p.x, p.y, p.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        float yaw = targetYaw(player.yBodyRot);
        target.setYRot(yaw);
        target.setYHeadRot(yaw);
        target.yBodyRot = yaw;
    }

    /** Thrown down on its back. */
    private static void tackleImpact(ServerPlayer player, LivingEntity target, CombatConfig cfg) {
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.punch(player), cfg.slamTackleDamage);
        CombatSystem.playOnMob(target, CombatAction.SLAM_HELD);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam TACKLE impact on {} at {} hp={}", target.getType().toShortString(), target.position(), target.getHealth());
    }

    /** Smashed into the ground: the target bounces high and lies down; everybody around is blown away. */
    private static void slamImpact(ServerPlayer player, CombatState s, LivingEntity target, CombatConfig cfg) {
        CombatState ts = CombatStates.get(target);
        Vec3 fwd = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 crater = toWorld(player.position(), player.yBodyRot, new Vec3(0, 0, 1.0));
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

        // the blast around the crater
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
            CombatSystem.stunHit(player, o, cfg.slamSplashDamage, 16, away, cfg.slamSplashKnockback, 0.45, CombatAction.STUN_GUT);
            around++;
        }
        s.slamTarget = -1;
        NetworkManager.sendSlam(player, NONE, target.getId()); // = slammed: the clients let go
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server slam SLAM impact on {} at {} hp={} around={}", target.getType().toShortString(),
                target.position(), target.getHealth(), around);
    }

    /** Ends the sequence cleanly (miss, invalid target, interrupted, or the slam is over). */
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