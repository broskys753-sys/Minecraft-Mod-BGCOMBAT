package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Akaza's M1s (0.67, after the user's second reference video; the clips sr_m1_1..4 and their targets' sr_m1_v1..4 in
 * tools/efanim/anims_akaza_m1.py use the same ticks): 1 a level right out of a horse stance (3), 2 a dive with two low
 * blows (3, 6), 3 a flip in the air with the heel brought down (8), 4 the right into the belly (3), three long blows from
 * afar (10, 12, 14) and the last straight right (17).
 * <p>
 * Each hit window is a ball of force at (angle round him, distance out, height) in front of him: what is inside it
 * is hit once in that window. The first one hit is also kept, to the end of that M1, at the distance the video shows
 * (DIST), while he comes forward (ADVANCE): the server puts it there, the client (client/fx/SrM1Fx) walks the player and
 * draws the target by the same tables.
 * <p>
 * 0.84: Gojo's M1s run by the same rules (gojo_m1_1..4 in tools/efanim/anims_gojo.py): right hook (3), left hook (3), right
 * uppercut (4), the turning kick of the user's video (7), whose target stays folded over the shin for three ticks and is
 * then thrown away (FLING), about four blocks, a little off the ground, and crashes down.
 * <p>
 * 0.147: Igris' too, with the greatsword (ig_m1_1..4 in tools/efanim/anims_igris_m1.py): down from the right (5), level from the
 * left (4), up from under (5: the target is driven back), down with both hands (9: into the ground). The blade is long: he strikes from about two blocks.
 * <p>
 * 0.173: Muichiro's, with the katana (mu_m1_1..4 in tools/efanim/anims_muichiro_m1.py, after the user's "Video Project 30.mp4"): down across from the scabbard (5),
 * level from left to right (4; the user's own, for the kick of the video), three cuts (3, 6, 11), the great turn of the blade (7), whose target is thrown to the ground (0.174).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class AkazaM1 {
    /** start, end (ticks), angle (degrees, + = right), distance, height, radius, damage share. */
    private record W(int start, int end, double ang, double r, double y, double radius, float share) {}

    private static final W[] M1_1 = {new W(3, 5, 0, 1.5, 1.2, 1.5, 1f)};
    private static final W[] M1_2 = {new W(3, 5, 0, 1.5, 0.8, 1.5, 0.5f), new W(6, 7, 0, 1.6, 0.8, 1.6, 0.5f)};
    private static final W[] M1_3 = {new W(8, 10, 0, 1.5, 1.0, 1.6, 1f)};
    private static final W[] M1_4 = {new W(3, 5, 0, 1.4, 1.0, 1.6, 0.6f),
            new W(10, 11, 0, 1.8, 1.2, 1.8, 0.35f), new W(12, 13, 0, 1.9, 1.2, 1.9, 0.35f), new W(14, 15, 0, 2.0, 1.2, 1.9, 0.35f),
            new W(17, 19, 0, 2.1, 1.1, 2.1, 1.35f)};

    /** {tick, blocks} from his centre to the target's, measured on the video (never under 0.95: two block bodies would
     *  stand one inside the other). */
    private static final float[][][] DIST = {
            {{3, 1.0f}, {6, 1.05f}, {9, 1.28f}},
            {{3, 1.1f}, {5, 1.0f}, {6, 1.1f}, {8, 1.25f}},
            {{8, 1.1f}, {10, 1.25f}, {12, 1.1f}},
            {{3, 0.95f}, {5, 1.0f}, {7, 1.2f}, {9, 1.3f}, {10, 1.5f}, {12, 1.8f}, {14, 2.05f}, {17, 1.9f}, {19, 2.1f}, {21, 2.6f}, {24, 3.05f}, {27, 3.2f}}};
    /** {tick, blocks}: how far he comes forward by himself (after the step in). */
    private static final float[][][] ADVANCE = {
            {{0, 0}, {3, 0.15f}},
            {{0, 0}, {3, 0.3f}, {5, 0.6f}, {7, 1.1f}},
            {{0, 0}, {2, 0.1f}, {8, 0.6f}},
            {{0, 0}, {3, 0.25f}, {9, 0.3f}, {14, 0.65f}, {16, 0.65f}, {17, 1.05f}}};
    // ---- Gojo (0.84)
    private static final W[] N_1 = {new W(3, 5, 0, 1.4, 1.3, 1.5, 1f)}, N_2 = {new W(3, 5, 0, 1.4, 1.3, 1.5, 1f)},
            N_3 = {new W(4, 5, 0, 1.3, 1.4, 1.5, 1f)}, N_4 = {new W(7, 9, 0, 1.5, 1.0, 1.8, 1.6f)};
    private static final float[][][] N_DIST = {
            {{3, 1.15f}, {8, 1.25f}}, {{3, 1.15f}, {8, 1.2f}}, {{4, 1.05f}, {8, 1.2f}}, {{7, 1.25f}, {10, 1.3f}}};
    private static final float[][][] N_ADVANCE = {
            {{0, 0}, {3, 0.15f}}, {{0, 0}, {3, 0.2f}}, {{0, 0}, {4, 0.15f}}, {{0, 0}, {5, 0.2f}, {7, 0.35f}}};
    /** 0.87: his fourth off the ground: the heel comes down at 8, from about a block above the target's feet. */
    private static final W[] N_AIR = {new W(8, 10, 0, 1.1, 0.3, 1.8, 1.6f)};
    private static final float[][] N_AIR_DIST = {{8, 0.95f}, {10, 0.95f}}, N_AIR_ADVANCE = {{0, 0}, {8, 0.5f}};
    public static final int HEEL = 8;
    /** How long the one under the heel is down (its clip gojo_m1_v5). */
    static final int HEEL_DOWN = 47;
    /** The tick of the kick at which the target leaves the shin; how fast (0.85: shot away flat, about 4 blocks, down 5 ticks later). */
    public static final int FLING = 8;
    /** 0.140 (the user's request): the same for Akaza's fourth, a tick after its last straight (17). */
    public static final int SR_FLING = 18;
    private static final double FLING_OUT = 0.86, FLING_UP = 0.16;

    // ---- Igris (0.147)
    private static final W[] I_1 = {new W(5, 7, 0, 1.9, 1.1, 1.7, 1f)}, I_2 = {new W(4, 6, 0, 1.7, 1.1, 1.9, 1f)},
            I_3 = {new W(5, 7, 0, 1.9, 1.2, 1.7, 1f)}, I_4 = {new W(9, 11, 0, 2.0, 0.8, 1.8, 1.6f)};
    private static final float[][][] I_DIST = {
            {{5, 1.9f}, {8, 2.0f}}, {{4, 1.9f}, {7, 2.05f}}, {{5, 1.85f}, {7, 2.35f}, {11, 2.9f}}, {{9, 1.95f}}};
    private static final float[][][] I_ADVANCE = {
            {{0, 0}, {2, 0}, {5, 0.35f}}, {{0, 0}, {4, 0.15f}}, {{0, 0}, {2, 0}, {5, 0.25f}}, {{0, 0}, {5, 0}, {9, 0.4f}}};
    /** How long the one beaten into the ground is down (its clip ig_m1_v4). */
    static final int DOWN = 47;

    // ---- Muichiro (0.173)
    private static final W[] U_1 = {new W(5, 7, 0, 1.8, 1.1, 1.8, 1f)}, U_2 = {new W(4, 6, 0, 1.7, 1.1, 2.0, 1f)},
            U_3 = {new W(3, 5, 0, 1.7, 1.2, 1.9, 0.4f), new W(6, 8, 0, 1.8, 1.0, 1.7, 0.4f), new W(11, 13, 0, 1.8, 1.0, 1.8, 0.5f)}, U_4 = {new W(7, 9, 0, 1.8, 1.0, 1.9, 1.6f)};
    private static final float[][][] U_DIST = {
            {{5, 1.5f}, {8, 1.6f}}, {{4, 1.55f}, {7, 1.7f}}, {{3, 1.5f}, {6, 1.5f}, {10, 1.6f}, {13, 1.95f}, {16, 2.3f}}, {{7, 1.6f}, {10, 1.65f}}};
    private static final float[][][] U_ADVANCE = {
            {{0, 0}, {2, 0}, {5, 0.35f}}, {{0, 0}, {4, 0.25f}}, {{0, 0}, {3, 0.15f}, {6, 0.35f}, {9, 0.35f}, {11, 0.6f}}, {{0, 0}, {4, 0}, {7, 0.55f}}};

    /** 0.174 (the user's request): the one struck by his fourth is thrown away and falls, this many ticks into it. */
    public static final int U_FLING = 8;
    /** 0.176 (the user's request: the blow and the target's reaction at the same moment): Muichiro's blows are judged here this many ticks before his blade gets there, so that the word of it is with
     *  every client in time; each of them shows it when the blade it draws touches the target (MuichiroFx.await). */
    public static final int LEAD = 3;

    // ---- Genos (0.223): a straight right, a straight left, the right loaded with the thrusters, the turning kick
    private static final W[] G_1 = {new W(3, 5, 0, 1.4, 1.3, 1.5, 1f)}, G_2 = {new W(3, 5, 0, 1.4, 1.3, 1.5, 1f)},
            G_3 = {new W(8, 10, 0, 1.6, 1.2, 1.7, 2.4f)}, G_4 = {new W(9, 11, 0, 1.5, 1.0, 1.8, 1.6f)};
    private static final float[][][] G_DIST = {
            {{3, 1.32f}, {8, 1.45f}}, {{3, 1.34f}, {8, 1.55f}}, {{8, 1.5f}, {9.5f, 1.6f}, {13, 2.3f}}, {{9, 1.2f}, {11, 1.25f}}};
    private static final float[][][] G_ADVANCE = {
            {{0, 0}, {1, 0}, {3, 0.3f}}, {{0, 0}, {1, 0}, {3, 0.45f}}, {{0, 0}, {6, 0}, {8, 0.9f}}, {{0, 0}, {3, 0}, {9, 0.6f}}};
    /** The tick of his kick at which the target leaves the shin. */
    public static final int G_FLING = 10;

    /** How far in front of him a target is looked for. */
    private static final double REACH = 3.2, SWORD_REACH = 4.2;
    /** How long the target of the last blow is out of it (ticks). */
    static final int LAST_STUN = 24;

    private AkazaM1() {}

    public static boolean is(CombatAction a) {
        return a == CombatAction.SR_M1_1 || a == CombatAction.SR_M1_2 || a == CombatAction.SR_M1_3 || a == CombatAction.SR_M1_4 || a != null && (a.isGojoM1() || a.isIgrisM1() || a.isMuichiroM1() || a.isGenosM1());
    }

    private static W[] of(CombatAction a) {
        return switch (a) {
            case SR_M1_1 -> M1_1;
            case SR_M1_2 -> M1_2;
            case SR_M1_3 -> M1_3;
            case SR_M1_4 -> M1_4;
            case GOJO_M1_1 -> N_1;
            case GOJO_M1_2 -> N_2;
            case GOJO_M1_3 -> N_3;
            case GOJO_M1_4 -> N_4;
            case GOJO_M1_4_AIR -> N_AIR;
            case IGRIS_M1_1 -> I_1;
            case IGRIS_M1_2 -> I_2;
            case IGRIS_M1_3 -> I_3;
            case IGRIS_M1_4 -> I_4;
            case MUICHIRO_M1_1 -> U_1;
            case MUICHIRO_M1_2 -> U_2;
            case MUICHIRO_M1_3 -> U_3;
            case MUICHIRO_M1_4 -> U_4;
            case GENOS_M1_1 -> G_1;
            case GENOS_M1_2 -> G_2;
            case GENOS_M1_3 -> G_3;
            case GENOS_M1_4 -> G_4;
            default -> new W[0];
        };
    }

    /** How long the attack lasts (ticks; the clips). */
    public static int total(CombatAction a) {
        return switch (a) {
            case SR_M1_1 -> 14;
            case SR_M1_2 -> 12;
            case SR_M1_3 -> 15;
            case GOJO_M1_1, GOJO_M1_2 -> 10;
            case GOJO_M1_3 -> 8; // (0.86: his again as soon as the kick may follow; the clip runs on to 12 if he does nothing)
            case GOJO_M1_4 -> 20; // (his clip runs on to 27, inside the endlag)
            case GOJO_M1_4_AIR -> 18; // (the clip: 26)
            case IGRIS_M1_1, IGRIS_M1_3 -> 13; // (his clips run on, back to how he stands, if he does nothing)
            case IGRIS_M1_2 -> 12;
            case IGRIS_M1_4, MUICHIRO_M1_4 -> 24;
            case MUICHIRO_M1_1 -> 11; // (his clips run on, the katana back into its scabbard)
            case MUICHIRO_M1_2 -> 10;
            case MUICHIRO_M1_3 -> 17;
            case GENOS_M1_1, GENOS_M1_2 -> 10; // (his clips run on, back to how he stands)
            case GENOS_M1_3 -> 15;
            case GENOS_M1_4 -> 22;
            default -> 31;
        };
    }

    /** {start, end} of each hit window. */
    public static int[][] windows(CombatAction a) {
        W[] w = of(a);
        int[][] out = new int[w.length][];
        for (int i = 0; i < w.length; i++) out[i] = new int[]{a.isMuichiroM1() ? Math.max(1, w[i].start - LEAD) : w[i].start, w[i].end};
        return out;
    }

    /** The tick of the first blow. */
    public static int firstHit(CombatAction a) {
        return of(a)[0].start;
    }

    public static boolean isLast(CombatAction a, int window) {
        return a == CombatAction.SR_M1_4 && window == M1_4.length - 1 || a == CombatAction.GOJO_M1_4 || a == CombatAction.GOJO_M1_4_AIR || a == CombatAction.IGRIS_M1_4 || a == CombatAction.MUICHIRO_M1_4 || a == CombatAction.GENOS_M1_4;
    }

    /** The share of the M1's damage each window deals. */
    public static float share(CombatAction a, int window) {
        W[] w = of(a);
        return window >= 0 && window < w.length ? w[window].share : 1f;
    }

    // ================================================================== where the two stand
    private static double at(float[][] k, float t) {
        if (t <= k[0][0]) return k[0][1];
        for (int i = 1; i < k.length; i++)
            if (t <= k[i][0]) return Mth.lerp((t - k[i - 1][0]) / (k[i][0] - k[i - 1][0]), k[i - 1][1], k[i][1]);
        return k[k.length - 1][1];
    }

    /** The distance between their centres at tick t of an M1 (wide: how much wider than a man the target is). */
    public static double distance(CombatAction a, float t, LivingEntity target) {
        return at(a == CombatAction.GOJO_M1_4_AIR ? N_AIR_DIST : (a.isMuichiroM1() ? U_DIST : a.isIgrisM1() ? I_DIST : a.isGojoM1() ? N_DIST : a.isGenosM1() ? G_DIST : DIST)[a.comboIndex()], t) + wide(target);
    }

    private static double wide(LivingEntity target) {
        return target == null ? 0 : Math.max(0, target.getBbWidth() * 0.5 - 0.3);
    }

    /** How far he has come at tick t: the step in, from d0 to the distance of the first blow, and the M1's own advance. */
    public static double advance(CombatAction a, double d0, float t, LivingEntity target) {
        float from = a == CombatAction.GENOS_M1_3 ? 5.5f : 0; // (he stands while he loads it, then the thrusters throw him in)
        float u = Mth.clamp((t - from) / (firstHit(a) - from), 0f, 1f);
        double in = u * u * (3 - 2 * u);
        return Math.max(0, d0 - distance(a, firstHit(a), target)) * in + at(a == CombatAction.GOJO_M1_4_AIR ? N_AIR_ADVANCE : (a.isMuichiroM1() ? U_ADVANCE : a.isIgrisM1() ? I_ADVANCE : a.isGojoM1() ? N_ADVANCE : a.isGenosM1() ? G_ADVANCE : ADVANCE)[a.comboIndex()], t);
    }

    /** The nearest living thing in front of him within reach (a 60 degree cone each side). */
    public static LivingEntity find(LivingEntity a, Vec3 fwd, CombatAction action) {
        double REACH = action.isIgrisM1() || action.isMuichiroM1() ? SWORD_REACH : AkazaM1.REACH;
        LivingEntity best = null;
        double bestD = 1e9;
        for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(REACH + 1),
                v -> v != a && v.isAlive() && !v.isSpectator() && v.isAttackable() && !(v instanceof net.minecraft.world.entity.decoration.ArmorStand)
                        && !(v instanceof net.minecraft.world.entity.player.Player p && p.isCreative()))) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            double dist = d.length();
            if (dist > REACH + wide(v) || Math.abs(v.getY() - a.getY()) > 1.6) continue;
            if (dist > 0.3 && d.normalize().dot(fwd) < 0.5) continue;
            if (dist < bestD) {
                bestD = dist;
                best = v;
            }
        }
        return best;
    }

    private record Held(LivingEntity target, CombatAction action, Vec3 fwd) {}

    /** Server: attacker -> whom his current M1 has hold of. */
    private static final Map<LivingEntity, Held> HELD = new WeakHashMap<>();

    static boolean holds(LivingEntity attacker, LivingEntity target, CombatAction a) {
        Held h = HELD.get(attacker);
        return h != null && h.action == a && h.target == target;
    }

    /** A blow of this M1 landed: the first one hit is kept at the video's distance from now on. False: somebody else. */
    static boolean take(LivingEntity attacker, LivingEntity target, CombatAction a) {
        Held h = HELD.get(attacker);
        if (h != null && h.action == a && h.target.isAlive()) return h.target == target;
        if (target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) > 0.9) return false;
        Vec3 d = target.position().subtract(attacker.position()).multiply(1, 0, 1);
        Vec3 fwd = d.length() > 0.3 ? d.normalize() : Vec3.directionFromRotation(0, attacker.getYRot());
        HELD.put(attacker, new Held(target, a, fwd));
        if (target instanceof Mob) {
            float yaw = (float) (Mth.atan2(-fwd.z, -fwd.x) * Mth.RAD_TO_DEG) - 90f;
            target.setYRot(yaw);
            target.setYBodyRot(yaw);
            target.setYHeadRot(yaw);
        }
        return true;
    }

    /** Every tick of an M1: the target he has hold of is where the video has it. */
    static void hold(LivingEntity attacker, CombatAction a, int t) {
        Held h = HELD.get(attacker);
        if (h == null) return;
        LivingEntity v = h.target;
        if (h.action != a || !v.isAlive() || v.isRemoved() || v.level() != attacker.level()
                || !CombatStates.get(v).is(CombatStateType.HITSTUN) || v.distanceToSqr(attacker) > 36) {
            HELD.remove(attacker);
            return;
        }
        if (a.isMuichiroM1() && t < firstHit(a)) {
            // (0.176: struck, but the blade is still on its way: it waits where it is)
            v.setDeltaMovement(0, Math.min(0, v.getDeltaMovement().y), 0);
            PINNED.put(v, v.position());
            return;
        }
        Vec3 to = attacker.position().add(h.fwd.scale(distance(a, t, v)));
        to = new Vec3(to.x, v.getY(), to.z);
        if (!v.level().noCollision(v, v.getBoundingBox().move(to.subtract(v.position())).deflate(1e-3))) to = v.position();
        if (v instanceof ServerPlayer sp) sp.connection.teleport(to.x, to.y, to.z, sp.getYRot(), sp.getXRot());
        else {
            if (v instanceof Mob m) MobControl.hold(m);
            v.setPos(to.x, to.y, to.z);
        }
        v.setDeltaMovement(0, Math.min(0, v.getDeltaMovement().y), 0);
        v.fallDistance = 0;
        PINNED.put(v, v.position());
    }

    /** Where the last M1 left whoever it hit: it stays there while stunned (its clip's own motion would carry it off). */
    private static final Map<LivingEntity, Vec3> PINNED = new WeakHashMap<>();

    /** It stays where it is as long as it is stunned. */
    static void pin(LivingEntity target) {
        PINNED.put(target, target.position());
    }

    /** Something else moves it from now on. */
    static void release(LivingEntity target) {
        PINNED.remove(target);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity v = event.getEntity();
        if (PINNED.isEmpty() || v.level().isClientSide) return;
        Vec3 pin = PINNED.get(v);
        if (pin == null) return;
        if (!v.isAlive() || !CombatStates.get(v).is(CombatStateType.HITSTUN) || v.position().subtract(pin).horizontalDistanceSqr() > 4) {
            PINNED.remove(v);
            return;
        }
        if (v.position().subtract(pin).horizontalDistanceSqr() < 1e-4) return;
        if (v instanceof ServerPlayer sp) sp.connection.teleport(pin.x, v.getY(), pin.z, sp.getYRot(), sp.getXRot());
        else v.setPos(pin.x, v.getY(), pin.z);
    }

    static CombatAction reaction(CombatAction a) {
        return switch (a) {
            case SR_M1_1 -> CombatAction.SR_M1_V1;
            case SR_M1_2 -> CombatAction.SR_M1_V2;
            case SR_M1_3 -> CombatAction.SR_M1_V3;
            case GOJO_M1_1 -> CombatAction.GOJO_M1_V1;
            case GOJO_M1_2 -> CombatAction.GOJO_M1_V2;
            case GOJO_M1_3 -> CombatAction.GOJO_M1_V3;
            case GOJO_M1_4 -> CombatAction.GOJO_M1_V4;
            case GOJO_M1_4_AIR -> CombatAction.GOJO_M1_V5;
            case IGRIS_M1_1 -> CombatAction.IGRIS_M1_V1;
            case IGRIS_M1_2 -> CombatAction.IGRIS_M1_V2;
            case IGRIS_M1_3 -> CombatAction.IGRIS_M1_V3;
            case IGRIS_M1_4 -> CombatAction.IGRIS_M1_V4;
            case MUICHIRO_M1_1 -> CombatAction.MUICHIRO_M1_V1;
            case MUICHIRO_M1_2 -> CombatAction.MUICHIRO_M1_V2;
            case MUICHIRO_M1_3 -> CombatAction.MUICHIRO_M1_V3;
            case MUICHIRO_M1_4 -> CombatAction.MUICHIRO_M1_V4;
            case GENOS_M1_1 -> CombatAction.GENOS_M1_V1;
            case GENOS_M1_2 -> CombatAction.GENOS_M1_V2;
            case GENOS_M1_3 -> CombatAction.GENOS_M1_V3;
            case GENOS_M1_4 -> CombatAction.GENOS_M1_V4;
            default -> CombatAction.SR_M1_V4;
        };
    }

    /** 0.87: under the heel: driven into the ground right there, where it lies till its clip has it up again. */
    static void smash(LivingEntity target, int ticks) {
        release(target);
        SrCompassSystem.flatten(target, ticks);
        CombatSystem.setVelocity(target, new Vec3(0, -1.2, 0));
    }

    /** Gojo's kick, Akaza's last straight: whoever it caught, till they are thrown. */
    private static final Map<LivingEntity, List<LivingEntity>> CAUGHT = new WeakHashMap<>();

    static void caught(LivingEntity attacker, LivingEntity target) {
        CAUGHT.computeIfAbsent(attacker, k -> new ArrayList<>()).add(target);
    }

    /** The leg goes through: they are thrown away from him, a little off the ground, and crash down where they land. */
    static void fling(LivingEntity attacker) {
        List<LivingEntity> all = CAUGHT.remove(attacker);
        if (all == null) return;
        Held h = HELD.remove(attacker);
        for (LivingEntity v : all) {
            if (!v.isAlive() || v.isRemoved() || v.level() != attacker.level() || !CombatStates.get(v).is(CombatStateType.HITSTUN)
                    || v.distanceToSqr(attacker) > 36 || LimbSystem.isDowned(v)) continue;
            Vec3 d = v.position().subtract(attacker.position()).multiply(1, 0, 1);
            Vec3 out = h != null && h.target == v ? h.fwd : d.length() > 0.3 ? d.normalize() : Vec3.directionFromRotation(0, attacker.getYRot());
            double k = 1.0 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
            if (k < 0.1) continue;
            SrRushSystem.falling(v);
            CombatStates.get(v).quietLanding = h == null || h.action.isGojoM1() || h.action.isGenosM1(); // (GojoFx, GenosFx show the crash)
            // (a player loses nearly half of it to the ground he stands on at the first step, a mob under MobControl does not)
            double speed = FLING_OUT * (v instanceof ServerPlayer && v.onGround() ? 1.55 : 1.0) * k;
            CombatSystem.setVelocity(v, new Vec3(out.x * speed, FLING_UP * k, out.z * speed));
        }
    }

    /** The centre of a window's ball of force, for a body at 'feet' facing yawDeg. */
    public static Vec3 centre(CombatAction a, int window, Vec3 feet, float yawDeg) {
        W w = of(a)[window];
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), rt = new Vec3(-f.z, 0, f.x);
        double a0 = Math.toRadians(w.ang);
        return feet.add(f.scale(Math.cos(a0) * w.r)).add(rt.scale(Math.sin(a0) * w.r)).add(0, w.y, 0);
    }

    /** What window 'window' hits now (always the one he has hold of, wherever he looks). */
    public static List<LivingEntity> targets(LivingEntity attacker, CombatAction a, int window) {
        W w = of(a)[window];
        Vec3 c = centre(a, window, attacker.position(), attacker.getYRot());
        AABB box = new AABB(c, c).inflate(w.radius + 1.0);
        List<LivingEntity> out = new ArrayList<>(attacker.level().getEntitiesOfClass(LivingEntity.class, box,
                v -> v != attacker && v.isAlive() && !v.isSpectator() && v.getBoundingBox().distanceToSqr(c) <= w.radius * w.radius));
        // the nearest first: that is the one he keeps hold of
        out.sort(java.util.Comparator.comparingDouble(v -> v.distanceToSqr(attacker)));
        Held h = HELD.get(attacker);
        if (h != null && h.action == a && h.target.isAlive() && !out.contains(h.target)) out.add(0, h.target);
        return out;
    }
}
