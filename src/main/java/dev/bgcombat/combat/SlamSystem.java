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
 * Ability 3 - Explosive Rampage (server, authoritative), copied from the reference video. The target must be right
 * in front; one press, one scripted sequence (tools/efanim/anims_rg.py):
 * <pre>
 * 0-13 crouch | 15 gut punch, the target folds in two | held on the fist | 42, 48 two knees | 58-80 a barrage of
 * punches | 85 uppercut (it flies up), hop | 100 caught by the wrist | giant swing (fast spin) | 122 smashed into
 * the ground in front (the big explosion), released | 140 over
 * </pre>
 * The target is put every tick at ORIGIN (the player's model frame) with the player's body yaw; its clip
 * (rg_victim) moves its body from there, in step with the player's rg_combo.
 */
public final class SlamSystem {
    public static final int NONE = 0, RUN = 1;
    public static final int T_PUNCH = 15, T_KNEE1 = 42, T_KNEE2 = 48, T_BARRAGE0 = 58, T_BARRAGE1 = 80, T_UPPER = 85,
            T_HOP = 87, T_CATCH = 100, T_SPIN_END = 118, T_SLAM = 122, T_END = 140;
    public static final float MODEL_SCALE = 0.9375f;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    /** Target entity origin (x right, y forward, z up; rig units) at every tick up to the slam. */
    static final float[] ORIGIN = {
            0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f,
            0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f,
            0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f,
            0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f, 0.000f, 1.000f, 0.000f, 0.000f, 1.100f, 0.030f,
            0.000f, 1.122f, 0.007f, 0.000f, 1.183f, 0.000f, 0.000f, 1.205f, 0.000f, 0.000f, 1.180f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.280f, 0.060f, 0.000f, 1.255f, 0.030f,
            0.000f, 1.230f, 0.000f, 0.000f, 1.205f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f,
            0.000f, 1.280f, 0.060f, 0.000f, 1.255f, 0.030f, 0.000f, 1.230f, 0.000f, 0.000f, 1.205f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.180f, 0.000f, 0.000f, 1.225f, 0.000f, 0.000f, 1.214f, 0.000f,
            0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f, 0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f,
            0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f, 0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f,
            0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f, 0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f,
            0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f, 0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f,
            0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f, 0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f,
            0.000f, 1.248f, 0.000f, 0.000f, 1.225f, 0.000f, 0.000f, 1.202f, 0.000f, 0.000f, 1.191f, 0.000f,
            0.000f, 1.180f, 0.000f, 0.000f, 1.000f, 0.036f, 0.000f, 1.012f, 0.763f, 0.000f, 1.024f, 1.392f,
            0.000f, 1.036f, 1.925f, 0.000f, 1.048f, 2.361f, 0.000f, 1.060f, 2.700f, 0.000f, 1.072f, 2.942f,
            0.000f, 1.084f, 3.088f, 0.000f, 1.096f, 3.136f, 0.000f, 1.108f, 3.088f, 0.000f, 1.120f, 2.942f,
            0.000f, 1.132f, 2.700f, 0.099f, 0.891f, 2.290f, 0.387f, 0.392f, 1.655f, 0.759f, 0.393f, 0.916f,
            1.248f, 0.859f, 0.745f, 1.247f, 1.241f, 1.066f, 1.238f, 1.439f, 1.366f, 0.737f, 1.826f, 1.548f,
            0.092f, 1.976f, 1.553f, -0.595f, 1.882f, 1.500f, -1.204f, 1.554f, 1.465f, -1.798f, 0.831f, 1.473f,
            -1.966f, -0.241f, 1.534f, -1.497f, -1.297f, 1.555f, -0.446f, -1.930f, 1.517f, 0.843f, -1.792f, 1.452f,
            1.803f, -0.820f, 1.474f, 1.884f, 0.613f, 1.547f, 0.910f, 1.759f, 1.541f, -0.658f, 1.868f, 1.459f,
            -1.841f, 0.732f, 1.479f, -1.726f, -0.971f, 1.554f, -0.257f, -1.964f, 1.504f, 1.071f, -1.531f, 2.286f,
            0.547f, -0.370f, 3.100f, 0.195f, 2.497f, 1.125f, -0.020f, 2.189f, 0.193f,
    };

    private SlamSystem() {}

    public static int stepTicks(CombatAction a) {
        return T_END;
    }

    public static boolean isBarrage(int t) {
        return t >= T_BARRAGE0 && t <= T_BARRAGE1 && (t - T_BARRAGE0) % 2 == 0;
    }

    /** The target's place at (fractional) tick t, for a player at pos with body yaw yawDeg. */
    public static Vec3 originAt(Vec3 pos, float yawDeg, float t) {
        int n = ORIGIN.length / 3;
        float c = Mth.clamp(t, 0f, n - 1f);
        int i0 = (int) Math.floor(c), i1 = Math.min(n - 1, i0 + 1);
        float f = c - i0;
        double x = Mth.lerp(f, ORIGIN[i0 * 3], ORIGIN[i1 * 3]) * MODEL_SCALE;
        double y = Mth.lerp(f, ORIGIN[i0 * 3 + 1], ORIGIN[i1 * 3 + 1]) * MODEL_SCALE;
        double z = Mth.lerp(f, ORIGIN[i0 * 3 + 2], ORIGIN[i1 * 3 + 2]) * MODEL_SCALE;
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return pos.add(right.scale(x)).add(fwd.scale(y)).add(0, z, 0);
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
            if (DEBUG) BGCombat.LOGGER.info("[autotest] server rampage REFUSED (nobody right in front)");
            return;
        }
        s.lastSeq = seq;
        s.nextComboIndex = 0;
        s.bufferedM1 = false;
        CombatState ts = CombatStates.get(target);
        if (BlockSystem.blocks(target, ts, player.position())) {
            NetworkManager.sendHit(player, target, BlockSystem.absorb(target, ts, 3, now), target.position().add(0, target.getBbHeight() * 0.6, 0));
            s.ability3ReadyAt = now + cfg.slamCooldownTicks / 3;
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.ability3ReadyAt = now + cfg.slamCooldownTicks;
        s.slamTarget = target.getId();
        s.slamStep = RUN;
        s.slamStepStart = now;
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
        AttackDefinition def = AttackDefinition.of(CombatAction.RG_COMBO);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        NetworkManager.sendAction(player, CombatAction.RG_COMBO, seq);
        CombatSystem.playOnMob(target, CombatAction.RG_VICTIM);
        NetworkManager.sendSlam(player, RUN, s.slamTarget);
        hold(player, target, 0);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server rampage START on {} at {} (player {})", target.getType().toShortString(), target.position(), player.position());
    }

    /** The nearest valid target right in front, in sight. */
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
            if (to.length() > 0.3 && to.normalize().dot(fwd) < 0.5) continue;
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

    // ================================================================== tick

    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        if (s.slamStep == NONE || !(e instanceof ServerPlayer player)) return;
        long now = e.level().getGameTime();
        int t = (int) (now - s.slamStepStart);
        LivingEntity target = target(player, s);
        boolean own = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action() == CombatAction.RG_COMBO;
        if (!own || !CombatSystem.canUseCombat(player, s) || (s.slamTarget >= 0 && target == null)) {
            end(player, s);
            return;
        }
        if (target != null && t <= T_SLAM) {
            if (t < T_SLAM) hold(player, target, t);
            if (t == T_PUNCH) hit(player, target, cfg.slamPunchDamage, "punch");
            else if (t == T_KNEE1 || t == T_KNEE2) hit(player, target, cfg.slamKneeDamage, "knee");
            else if (isBarrage(t)) hit(player, target, cfg.slamBarrageDamage, null);
            else if (t == T_UPPER) hit(player, target, cfg.slamUpperDamage, "uppercut");
            else if (t == T_SLAM) slamImpact(player, s, target, cfg);
        }
        if (t >= T_END) end(player, s);
    }

    private static void hold(ServerPlayer player, LivingEntity target, int t) {
        CombatState ts = CombatStates.get(target);
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        target.fallDistance = 0;
        if (target instanceof Player) return; // a held player is placed by its own client
        Vec3 p = originAt(player.position(), player.yBodyRot, t);
        target.setPos(p.x, p.y, p.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        target.setYRot(player.yBodyRot);
        target.setYHeadRot(player.yBodyRot);
        target.yBodyRot = player.yBodyRot;
    }

    private static void hit(ServerPlayer player, LivingEntity target, float dmg, String what) {
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.punch(player), dmg);
        target.invulnerableTime = 0;
        if (DEBUG && what != null) BGCombat.LOGGER.info("[autotest] server rampage {} on {} at {} hp={}", what, target.getType().toShortString(), target.position(), target.getHealth());
    }

    /** Smashed into the ground: released lying in the crater; everybody around is blown away. */
    private static void slamImpact(ServerPlayer player, CombatState s, LivingEntity target, CombatConfig cfg) {
        CombatState ts = CombatStates.get(target);
        Vec3 fwd = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 crater = ground(player, originAt(player.position(), player.yBodyRot, T_SLAM));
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
        target.setDeltaMovement(fwd.x * 0.1 * kb, cfg.slamBounce * Math.max(0.5, kb), fwd.z * 0.1 * kb);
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
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server rampage SLAM on {} at {} hp={} around={}", target.getType().toShortString(),
                target.position(), target.getHealth(), around);
    }

    /** The ground right under p (up to 3 blocks down), or p. */
    public static Vec3 ground(Entity e, Vec3 p) {
        Vec3 from = p.add(0, 0.6, 0);
        BlockHitResult hit = e.level().clip(new ClipContext(from, from.add(0, -3.6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return hit.getType() == HitResult.Type.MISS ? p : hit.getLocation();
    }

    /** Ends the sequence cleanly (invalid target, interrupted, or over). */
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
        boolean ownAction = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action() == CombatAction.RG_COMBO;
        s.slamStep = NONE;
        s.slamTarget = -1;
        if (ownAction) {
            s.setType(CombatStateType.IDLE, -1);
            s.selfDirty = true;
        }
        NetworkManager.sendSlam(player, -1, -1);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server rampage ended");
    }

    private static LivingEntity target(ServerPlayer player, CombatState s) {
        if (s.slamTarget < 0) return null;
        Entity e = player.level().getEntity(s.slamTarget);
        return e instanceof LivingEntity l && l.isAlive() && !l.isRemoved() ? l : null;
    }
}
