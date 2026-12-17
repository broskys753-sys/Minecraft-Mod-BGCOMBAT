package dev.bgblades.combat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Seiran's M1s (bare hands, after the user's reference video; the clips sr_m1_1..4 in tools/efanim/anims_seiran.py
 * use the same ticks): 1 a coiled straight right punch, 2 the same straight punch with the left arm, 3 a forward flip ending
 * in a heel driven down, 4 a spinning hook, a flurry of six punches and a last straight right (the finisher).
 * <p>
 * Each hit window is a ball of force at (angle round him, distance out, height) in front of him: what is inside it
 * is hit once in that window.
 */
public final class SeiranM1 {
    /** start, end (ticks), angle (degrees, + = right), distance, height, radius, damage share. */
    private record W(int start, int end, double ang, double r, double y, double radius, float share) {}

    private static final W[] M1_1 = {new W(4, 7, 0, 2.0, 1.2, 1.7, 1f)};
    private static final W[] M1_2 = {new W(4, 7, 0, 2.0, 1.2, 1.7, 1f)};
    private static final W[] M1_3 = {new W(7, 11, 0, 1.7, 0.8, 1.6, 1f)};
    private static final W[] M1_4 = {new W(3, 6, 20, 1.6, 1.2, 1.9, 0.5f),
            new W(7, 8, 0, 2.0, 1.3, 1.8, 0.25f), new W(8, 10, 0, 2.0, 1.4, 1.8, 0.25f), new W(10, 11, 0, 2.0, 1.1, 1.8, 0.25f),
            new W(11, 13, 0, 2.0, 1.5, 1.8, 0.25f), new W(13, 14, 0, 2.0, 1.3, 1.8, 0.25f), new W(14, 16, 0, 2.0, 1.2, 1.8, 0.25f),
            new W(17, 19, 0, 2.4, 1.2, 2.1, 1f)};

    private SeiranM1() {}

    public static boolean is(CombatAction a) {
        return a == CombatAction.SR_M1_1 || a == CombatAction.SR_M1_2 || a == CombatAction.SR_M1_3 || a == CombatAction.SR_M1_4;
    }

    private static W[] of(CombatAction a) {
        return switch (a) {
            case SR_M1_1 -> M1_1;
            case SR_M1_2 -> M1_2;
            case SR_M1_3 -> M1_3;
            case SR_M1_4 -> M1_4;
            default -> new W[0];
        };
    }

    /** How long the attack lasts (ticks; the clips). */
    public static int total(CombatAction a) {
        return switch (a) {
            case SR_M1_3 -> 16;
            case SR_M1_4 -> 28;
            default -> 13;
        };
    }

    /** {start, end} of each hit window. */
    public static int[][] windows(CombatAction a) {
        W[] w = of(a);
        int[][] out = new int[w.length][];
        for (int i = 0; i < w.length; i++) out[i] = new int[]{w[i].start, w[i].end};
        return out;
    }

    /** The share of the M1's damage each window deals. */
    public static float share(CombatAction a, int window) {
        W[] w = of(a);
        return window >= 0 && window < w.length ? w[window].share : 1f;
    }

    /** The centre of a window's ball of force, for a body at 'feet' facing yawDeg. */
    public static Vec3 centre(CombatAction a, int window, Vec3 feet, float yawDeg) {
        W w = of(a)[window];
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), rt = new Vec3(-f.z, 0, f.x);
        double a0 = Math.toRadians(w.ang);
        return feet.add(f.scale(Math.cos(a0) * w.r)).add(rt.scale(Math.sin(a0) * w.r)).add(0, w.y, 0);
    }

    /** What window 'window' hits now. */
    public static List<LivingEntity> targets(LivingEntity attacker, CombatAction a, int window) {
        W w = of(a)[window];
        Vec3 c = centre(a, window, attacker.position(), attacker.getYRot());
        AABB box = new AABB(c, c).inflate(w.radius + 1.0);
        return attacker.level().getEntitiesOfClass(LivingEntity.class, box,
                v -> v != attacker && v.isAlive() && !v.isSpectator() && v.getBoundingBox().distanceToSqr(c) <= w.radius * w.radius);
    }
}
