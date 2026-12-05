package dev.bgcombat.combat;

import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.config.CombatConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-side hit detection, independent from vanilla reach: an ORIENTED box (rotated with the attacker's
 * yaw, raised/lowered with the pitch) in front of the chest; separating-axis test against the target box
 * (current or rewound for lag compensation) plus a line-of-sight check so walls block hits.
 */
public final class HitboxSystem {
    private HitboxSystem() {}

    public record OrientedBox(Vec3 center, Vec3 forward, Vec3 right, double halfDepth, double halfWidth, double halfHeight) {
        public AABB broadPhase() {
            double r = halfDepth + halfWidth + 0.5;
            return new AABB(center.x - r, center.y - halfHeight - 0.5, center.z - r,
                    center.x + r, center.y + halfHeight + 0.5, center.z + r);
        }

        public boolean intersects(AABB b) {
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
        float yaw = attacker instanceof Player ? attacker.getYRot() : attacker.getYHeadRot();
        float pitch = Mth.clamp(attacker.getXRot(), -60f, 60f);
        double scale = def.hitboxScale();
        double d = cfg.hitboxDepth * scale, w = cfg.hitboxWidth * scale, h = cfg.hitboxHeight * scale;
        float rad = yaw * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        Vec3 right = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
        double verticalOffset = -Mth.sin(pitch * Mth.DEG_TO_RAD) * d * 0.45;
        if (def.action() == CombatAction.M1_4_AIR_KICK) verticalOffset -= 0.45; // kicks forward and down
        Vec3 chest = attacker.position().add(0, attacker.getBbHeight() * 0.55, 0);
        Vec3 center = chest.add(forward.scale(d * 0.5)).add(0, verticalOffset, 0);
        return new OrientedBox(center, forward, right, d * 0.5, w * 0.5, h * 0.5);
    }

    public static List<LivingEntity> findTargets(LivingEntity attacker, AttackDefinition def) {
        OrientedBox obb = build(attacker, def);
        Level level = attacker.level();
        List<LivingEntity> result = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, obb.broadPhase(),
                t -> t != attacker && isValidTarget(attacker, t))) {
            AABB current = target.getBoundingBox();
            boolean overlap = obb.intersects(current);
            if (!overlap && attacker instanceof ServerPlayer sa && target instanceof ServerPlayer st) {
                AABB past = LagCompensation.rewoundBox(sa, st);
                overlap = past != null && obb.intersects(past);
            }
            if (overlap && hasLineOfSight(attacker, current)) result.add(target);
        }
        return result;
    }

    private static boolean isValidTarget(LivingEntity attacker, LivingEntity t) {
        if (!t.isAlive() || t.isSpectator() || !t.isAttackable()) return false;
        if (t instanceof ArmorStand stand && stand.isMarker()) return false;
        if (t.hasPassenger(attacker) || attacker.hasPassenger(t)) return false;
        if (attacker instanceof Player pa && t instanceof Player pt) {
            return !pt.isCreative() && pa.canHarmPlayer(pt);
        }
        return true;
    }

    private static boolean hasLineOfSight(LivingEntity attacker, AABB target) {
        Vec3 eye = attacker.getEyePosition();
        Vec3 center = target.getCenter();
        Vec3 closest = new Vec3(Mth.clamp(eye.x, target.minX, target.maxX),
                Mth.clamp(eye.y, target.minY, target.maxY), Mth.clamp(eye.z, target.minZ, target.maxZ));
        Vec3 top = new Vec3(center.x, target.maxY - 0.1, center.z);
        for (Vec3 p : new Vec3[]{closest, center, top}) {
            HitResult hit = attacker.level().clip(new ClipContext(eye, p, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker));
            if (hit.getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }
}
