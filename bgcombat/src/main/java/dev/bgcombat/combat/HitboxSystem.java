package dev.bgcombat.combat;

import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.config.CombatConfig;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-side hit detection, independent from vanilla reach.
 * <p>
 * The hitbox is an ORIENTED box (rotated with the attacker's yaw) placed in front of the chest:
 * width × height × depth from the config, scaled for finishers, raised/lowered with the look pitch.
 * A target is hit when its bounding box (current, or rewound for lag compensation) overlaps the hitbox
 * (separating axis test) AND there is a clear line from the attacker's eyes to the target (walls block hits).
 */
public final class HitboxSystem {
    private HitboxSystem() {}

    /** Geometry of one evaluated hitbox (also handy for debugging/rendering). */
    public record OrientedBox(Vec3d center, Vec3d forward, Vec3d right, double halfDepth, double halfWidth, double halfHeight) {
        public Box broadPhase() {
            double r = halfDepth + halfWidth + 0.5;
            return new Box(center.x - r, center.y - halfHeight - 0.5, center.z - r,
                    center.x + r, center.y + halfHeight + 0.5, center.z + r);
        }

        /** Separating axis test between this box (rotated around Y only) and an axis-aligned box. */
        public boolean intersects(Box b) {
            double cy = (b.minY + b.maxY) * 0.5, ey = (b.maxY - b.minY) * 0.5;
            if (Math.abs(cy - center.y) > halfHeight + ey) return false;
            double cx = (b.minX + b.maxX) * 0.5, ex = (b.maxX - b.minX) * 0.5;
            double cz = (b.minZ + b.maxZ) * 0.5, ez = (b.maxZ - b.minZ) * 0.5;
            double dx = cx - center.x, dz = cz - center.z;
            double[][] axes = {{1, 0}, {0, 1}, {forward.x, forward.z}, {right.x, right.z}};
            for (double[] a : axes) {
                double dist = Math.abs(dx * a[0] + dz * a[1]);
                double rObb = halfDepth * Math.abs(forward.x * a[0] + forward.z * a[1])
                        + halfWidth * Math.abs(right.x * a[0] + right.z * a[1]);
                double rAabb = ex * Math.abs(a[0]) + ez * Math.abs(a[1]);
                if (dist > rObb + rAabb) return false;
            }
            return true;
        }
    }

    public static OrientedBox build(LivingEntity attacker, AttackDefinition def) {
        CombatConfig cfg = CombatConfig.get();
        float yaw = attacker instanceof PlayerEntity ? attacker.getYaw() : attacker.getHeadYaw();
        float pitch = MathHelper.clamp(attacker.getPitch(), -60f, 60f);
        double scale = def.hitboxScale();
        double d = cfg.hitboxDepth * scale, w = cfg.hitboxWidth * scale, h = cfg.hitboxHeight * scale;

        float rad = yaw * MathHelper.RADIANS_PER_DEGREE;
        Vec3d forward = new Vec3d(-MathHelper.sin(rad), 0, MathHelper.cos(rad));
        Vec3d right = new Vec3d(-MathHelper.cos(rad), 0, -MathHelper.sin(rad));

        // Looking down/up moves the box down/up so aerial and grounded targets can both be reached.
        double verticalOffset = -MathHelper.sin(pitch * MathHelper.RADIANS_PER_DEGREE) * d * 0.45;
        // Downslam reaches below the attacker.
        if (def.action() == CombatAction.AIR_M1_4) verticalOffset -= 0.6;

        Vec3d chest = attacker.getPos().add(0, attacker.getHeight() * 0.55, 0);
        Vec3d center = chest.add(forward.multiply(d * 0.5)).add(0, verticalOffset, 0);
        return new OrientedBox(center, forward, right, d * 0.5, w * 0.5, h * 0.5);
    }

    /** All valid targets currently inside the attacker's hitbox. */
    public static List<LivingEntity> findTargets(LivingEntity attacker, AttackDefinition def) {
        OrientedBox obb = build(attacker, def);
        World world = attacker.getWorld();
        List<LivingEntity> result = new ArrayList<>();
        List<LivingEntity> candidates = world.getEntitiesByClass(LivingEntity.class, obb.broadPhase(),
                t -> t != attacker && isValidTarget(attacker, t));
        for (LivingEntity target : candidates) {
            Box current = target.getBoundingBox();
            boolean overlap = obb.intersects(current);
            if (!overlap && attacker instanceof ServerPlayerEntity sa && target instanceof ServerPlayerEntity st) {
                Box past = LagCompensation.rewoundBox(sa, st);
                overlap = past != null && obb.intersects(past);
            }
            if (overlap && hasLineOfSight(attacker, current)) {
                result.add(target);
            }
        }
        return result;
    }

    private static boolean isValidTarget(LivingEntity attacker, LivingEntity t) {
        if (!t.isAlive() || t.isSpectator() || !t.isAttackable()) return false;
        if (t instanceof ArmorStandEntity stand && stand.isMarker()) return false;
        if (t.hasPassenger(attacker) || attacker.hasPassenger(t)) return false;
        if (attacker instanceof PlayerEntity pa && t instanceof PlayerEntity pt) {
            if (pt.isCreative() || !pa.shouldDamagePlayer(pt)) return false;
        }
        return true;
    }

    /** True if at least one of a few points of the target is visible from the attacker's eyes. */
    private static boolean hasLineOfSight(LivingEntity attacker, Box target) {
        Vec3d eye = attacker.getEyePos();
        Vec3d center = target.getCenter();
        Vec3d closest = new Vec3d(
                MathHelper.clamp(eye.x, target.minX, target.maxX),
                MathHelper.clamp(eye.y, target.minY, target.maxY),
                MathHelper.clamp(eye.z, target.minZ, target.maxZ));
        Vec3d top = new Vec3d(center.x, target.maxY - 0.1, center.z);
        for (Vec3d p : new Vec3d[]{closest, center, top}) {
            HitResult hit = attacker.getWorld().raycast(new RaycastContext(eye, p,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, attacker));
            if (hit.getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }
}
