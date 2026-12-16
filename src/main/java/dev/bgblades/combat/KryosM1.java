package dev.bgblades.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Kryos' M1s (after the user's video): the cleavers leave his fists and fly on their chains - lashed out in front and
 * swung round (1: the right one, from the left across to the right; 2: the left one, the other way), whirled up over
 * him and brought down far ahead into the ground (3), flung out wide to both sides, raised into a V and brought down
 * crossing into an X (4, the finisher) - and are yanked back into the fists.
 * <p>
 * Where each cleaver is at each moment is a path of keys in the body's frame (angle round him from straight ahead,
 * + to his right; distance out; height above the feet), the same on the server (the hits: whatever the cleaver
 * passes through) and on the clients (the cleaver drawn there, its chain, the trails).
 */
public final class KryosM1 {
    /** A key: tick, angle (degrees, 0 = ahead, + = right), distance out (blocks), height (blocks). */
    private record Key(double t, double ang, double r, double y) {}

    private static final Key[] M1_1_R = {
            new Key(3, -20, 0.6, 1.3), new Key(4.5, -35, 3.0, 1.45), new Key(5.5, -30, 5.0, 1.3), new Key(7, 25, 5.2, 1.2),
            new Key(8.5, 80, 4.8, 1.1), new Key(10, 60, 2.5, 1.2), new Key(11.5, 40, 0.6, 1.15)};
    private static final Key[] M1_3_R = {
            new Key(3, 30, 0.6, 1.5), new Key(4.5, 20, 1.2, 3.6), new Key(5.5, 10, 2.8, 4.6), new Key(6.5, 6, 4.4, 3.2),
            new Key(7.5, 4, 5.0, 0.35), new Key(9, 4, 4.6, 0.3), new Key(10.5, 12, 2.0, 1.0), new Key(12, 30, 0.6, 1.2)};
    private static final Key[] M1_4_R = {
            new Key(3, 40, 0.6, 1.2), new Key(5, 95, 4.2, 1.1), new Key(6.5, 72, 4.6, 2.8), new Key(8, 35, 4.2, 4.6),
            new Key(9.5, -12, 4.8, 0.4), new Key(11, -15, 4.6, 0.3), new Key(13, 10, 2.0, 1.1), new Key(14.5, 40, 0.6, 1.2)};

    private KryosM1() {}

    public static boolean is(CombatAction a) {
        return a == CombatAction.KR_M1_1 || a == CombatAction.KR_M1_2 || a == CombatAction.KR_M1_3 || a == CombatAction.KR_M1_4;
    }

    /** How long the attack lasts (ticks). */
    public static int total(CombatAction a) {
        return switch (a) {
            case KR_M1_3 -> 15;
            case KR_M1_4 -> 18;
            default -> 14;
        };
    }

    /** The hit windows {start, end} (ticks). */
    public static int[][] windows(CombatAction a) {
        return switch (a) {
            case KR_M1_3 -> new int[][]{{5, 10}};
            case KR_M1_4 -> new int[][]{{5, 9}, {9, 12}};
            default -> new int[][]{{4, 10}};
        };
    }

    private static Key[] path(CombatAction a, boolean right) {
        return switch (a) {
            case KR_M1_1 -> right ? M1_1_R : null;
            case KR_M1_2 -> right ? null : mirror(M1_1_R);
            case KR_M1_3 -> right ? M1_3_R : null;
            case KR_M1_4 -> right ? M1_4_R : mirror(M1_4_R);
            default -> null;
        };
    }

    private static Key[] mirror(Key[] k) {
        Key[] m = new Key[k.length];
        for (int i = 0; i < k.length; i++) m[i] = new Key(k[i].t, -k[i].ang, k[i].r, k[i].y);
        return m;
    }

    /** Is that cleaver out of the fist at t (ticks into the attack)? */
    public static boolean out(CombatAction a, boolean right, double t) {
        Key[] p = path(a, right);
        return p != null && t > p[0].t && t < p[p.length - 1].t;
    }

    /**
     * Where that cleaver is at t, in the world (its grip), for a body at 'feet' facing yawDeg; null while it is in
     * the fist.
     */
    public static Vec3 world(CombatAction a, boolean right, double t, Vec3 feet, float yawDeg) {
        Key[] p = path(a, right);
        if (p == null || t <= p[0].t || t >= p[p.length - 1].t) return null;
        int i = 0;
        while (i < p.length - 2 && t > p[i + 1].t) i++;
        Key k0 = p[Math.max(0, i - 1)], k1 = p[i], k2 = p[i + 1], k3 = p[Math.min(p.length - 1, i + 2)];
        double u = (t - k1.t) / (k2.t - k1.t);
        double ang = cr(k0.ang, k1.ang, k2.ang, k3.ang, u), r = Math.max(0.3, cr(k0.r, k1.r, k2.r, k3.r, u)), y = cr(k0.y, k1.y, k2.y, k3.y, u);
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), rt = new Vec3(-f.z, 0, f.x);
        double a0 = Math.toRadians(ang);
        return feet.add(f.scale(Math.cos(a0) * r)).add(rt.scale(Math.sin(a0) * r)).add(0, y, 0);
    }

    /** Catmull-Rom between b and c. */
    private static double cr(double a, double b, double c, double d, double u) {
        double u2 = u * u, u3 = u2 * u;
        return 0.5 * (2 * b + (-a + c) * u + (2 * a - 5 * b + 4 * c - d) * u2 + (-a + 3 * b - 3 * c + d) * u3);
    }

    /** What the cleavers pass through between tick t-1 and t (server: the hits). */
    public static List<LivingEntity> targets(LivingEntity attacker, CombatAction a, int t) {
        List<LivingEntity> out = new ArrayList<>();
        Vec3 feet = attacker.position();
        float yaw = attacker.getYRot();
        for (boolean right : new boolean[]{true, false}) {
            Vec3 p0 = world(a, right, t - 1, feet, yaw), p1 = world(a, right, t, feet, yaw);
            if (p0 == null && p1 == null) continue;
            if (p0 == null) p0 = p1;
            if (p1 == null) p1 = p0;
            // sampled along the swing (it can cover several blocks in a tick)
            Vec3 pm = world(a, right, t - 0.5, feet, yaw);
            AABB box = new AABB(p0, p1).minmax(pm != null ? new AABB(pm, pm) : new AABB(p0, p0)).minmax(new AABB(feet, feet.add(0, 1.3, 0))).inflate(1.3);
            for (LivingEntity v : attacker.level().getEntitiesOfClass(LivingEntity.class, box,
                    v -> v != attacker && v.isAlive() && v.isAttackable() && !v.isSpectator() && !(v instanceof Player pl && pl.isCreative()))) {
                if (out.contains(v)) continue;
                Vec3 c = v.position().add(0, v.getBbHeight() * 0.5, 0);
                double reach = 0.9 + v.getBbWidth() * 0.5;
                double hy = v.getBbHeight() * 0.5 + 0.4;
                if (near(c, p0, pm != null ? pm : p1, reach, hy) || near(c, pm != null ? pm : p0, p1, reach, hy)) {
                    out.add(v);
                    continue;
                }
                // the taut chain sweeps too: what is between him and the blade is caught by it (as in the video)
                Vec3 sh = feet.add(0, 1.3, 0);
                for (int k = 0; k <= 6; k++) {
                    Vec3 bp = world(a, right, t - 1 + k / 6.0, feet, yaw);
                    if (bp == null) continue;
                    Vec3 from = sh.add(bp.subtract(sh).scale(0.3));
                    if (near3(v, from, bp, 0.5)) {
                        out.add(v);
                        break;
                    }
                }
            }
        }
        return out;
    }

    /** Does the segment a-b pass within 'pad' of v's box (in 3D: an overhead slam comes down through it)? */
    private static boolean near3(LivingEntity v, Vec3 a, Vec3 b, double pad) {
        AABB box = v.getBoundingBox().inflate(pad);
        if (box.contains(a) || box.contains(b)) return true;
        return box.clip(a, b).isPresent();
    }

    /** Is c within 'reach' (sideways) and 'hy' (up and down) of the segment a-b? */
    private static boolean near(Vec3 c, Vec3 a, Vec3 b, double reach, double hy) {
        Vec3 ab = b.subtract(a);
        double l2 = ab.lengthSqr();
        double k = l2 < 1e-9 ? 0 : Mth.clamp(c.subtract(a).dot(ab) / l2, 0, 1);
        Vec3 q = a.add(ab.scale(k));
        double dx = c.x - q.x, dz = c.z - q.z;
        return dx * dx + dz * dz <= reach * reach && Math.abs(c.y - q.y) <= hy;
    }
}
