package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientCharacters;
import dev.bgblades.client.GenosHand;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.AkazaM1;
import dev.bgblades.combat.CharacterType;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.GenosDropSystem;
import dev.bgblades.combat.GenosHurl;
import dev.bgblades.combat.GenosGrabSystem;
import dev.bgblades.combat.GenosRushSystem;
import dev.bgblades.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.BiFunction;

import static dev.bgblades.combat.GenosBlazeSystem.FIRE;
import static dev.bgblades.combat.GenosBlazeSystem.LAST;
import static dev.bgblades.combat.GenosBlazeSystem.PUSH;
import static dev.bgblades.combat.GenosBlazeSystem.STOP;
import static dev.bgblades.combat.GenosGrabSystem.P1;
import static dev.bgblades.combat.GenosGrabSystem.P2;
import static dev.bgblades.combat.GenosGrabSystem.SHOT;
import static dev.bgblades.combat.GenosRushSystem.BLOWS;
import static dev.bgblades.combat.GenosRushSystem.FIN;

/**
 * 0.223: Genos' M1s, all of them thrown by his thrusters (the user's description): with the first blow the lines of his arms light up (the arms only, never the chest;
 * no flames along them, only small white smoke: the user's wishes), the plates of the arm that is getting ready open, jets push the fist (or the right leg) on its way, and where it lands sparks, a wave,
 * after the heavy ones an explosion and shimmering heat. They glow on for STAY ticks after the last blow, then cool down slowly, smoking.
 * The pieces of fire: GenosFire; what glows and opens on his body: FighterSkin (heat, open).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosFx {
    /** How long the arms burn on after an M1 (five seconds: the user's wish), how long they take to go out, how long they smoke after that. */
    private static final int STAY = 100, COOL = 70, SMOKING = 24;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** Points of his body at rest: the joint they follow (FighterSkin.JOINTS), then pixels (x = his right, -z = ahead). The right arm; the left one = the same, mirrored (+ARM). */
    private static final float[][] REST = {
            {3, 6.1f, 11.9f, 0}, {3, 5.9f, 14.5f, 0}, {3, 5.9f, 16.6f, 0}, // the fist, the forearm
            {3, 5.75f, 17.9f, 1.8f}, {3, 5.9f, 20.6f, 4.0f}, {3, 7.6f, 18.1f, 0}, {3, 9.3f, 20.9f, 1.1f}, // the nozzles behind and outside the elbow, and where each blows to
            {2, 5.8f, 20.5f, 0}, {2, 6.6f, 24.0f, 0}}; // the upper arm, the shoulder
    private static final int ARM = 9, FIST = 0, REAR = 3, OUTER = 5, UPPER = 7, SHOULDER = 8, CALF = 18, HEEL = 19, FOOT = 20, PALM = 21;
    private static final float[][] LEG = {{7, 1.9f, 4.9f, 1.8f}, {7, 1.9f, 1.8f, 2.0f}, {7, 1.9f, 1.4f, -1.0f}, {3, 5.8f, 11.9f, -0.2f}}; // (the last: the palm of the open right hand)

    /** Where a limb was a moment ago, and how bright its trail was there. */
    private record Mark(float time, Vec3 at, float bright) {}

    private static final class Heat {
        float from, lit, until, posed = -99, eased = -99;
        final float[] open = new float[2];
        Vec3[] at;
        Vec3 stood;
        boolean hissed;
        /** Ticks since the punch out of the dash (-1 = none). */
        int dash = -1;
        @SuppressWarnings("unchecked")
        final ArrayDeque<Mark>[] trails = new ArrayDeque[]{new ArrayDeque<Mark>(), new ArrayDeque<Mark>(), new ArrayDeque<Mark>()};
    }

    private static final Map<Integer, Heat> HEATS = new HashMap<>();
    /** Thrown away by the kick: entity id -> ticks since. */
    private static final Map<Integer, Integer> THROWN = new HashMap<>();
    /** Where the air still shimmers: place -> ticks left. */
    private static final Map<Vec3, Integer> SHIMMER = new HashMap<>();
    /** The time of all this (the level's is put right by the server now and then, and jumps). */
    private static int clock;

    private GenosFx() {}

    // ================================================================== what his body shows (FighterSkin)
    private static float heat(Heat h, float time) {
        if (time < h.until) return Mth.clamp(h.from + (time - h.lit) / 2.5f, 0, 1);
        float k = Mth.clamp((time - h.until) / COOL, 0, 1);
        return (1 - k * k * (3 - 2 * k)) * (1 - 0.22f * (float) Math.pow(Math.sin(time * 0.9 + 2 * Math.sin(time * 0.37)), 2) * Math.min(1, k * 5));
    }

    /** How much his arms glow, 0..1. */
    public static float heat(LivingEntity e, float partial) {
        Heat h = HEATS.get(e.getId());
        return h == null ? 0 : heat(h, clock + partial);
    }

    /** How far the plates of his right and left arm stand open, 0..1: while a blow gets ready, and to let the heat out as they cool. */
    public static float[] open(LivingEntity e, float partial) {
        Heat h = HEATS.get(e.getId());
        if (h == null) return null;
        float time = clock + partial, dt = Mth.clamp(time - h.eased, 0, 3), t = AnimationSystem.age(e) + partial;
        h.eased = time;
        CombatAction a = AnimationSystem.current(e);
        float vent = Math.max(0.35f * GenosUltFx.aura(e, partial), 0.7f * bump(time - h.until, 0, 6, COOL * 0.7f, COOL));
        for (int i = 0; i < 2; i++) {
            float want = a == null || !a.isGenosBlow() ? 0 : switch (a) {
                case GENOS_M1_1 -> i == 0 ? bump(t, 0, 1, 4, 7) : 0;
                case GENOS_M1_2 -> i == 1 ? bump(t, 0, 1, 4, 7) : 0;
                case GENOS_M1_3 -> i == 0 ? bump(t, 0.5f, 3, 9.5f, 13) : 0;
                case GENOS_S1 -> i == 0 ? Math.max(bump(t, 1, 4, FIN - 12, FIN - 9), bump(t, FIN - 10, FIN - 5, FIN + 3, FIN + 10)) : bump(t, 1, 4, FIN - 12, FIN - 8);
                case GENOS_DASH_PUNCH -> i == 0 ? bump(t, -1, 0.5f, 6, 11) : 0;
                case GENOS_S3_CHARGE -> i == 0 ? bump(t, 2, 6, 90, 99) : 0;
                case GENOS_S3_HOLD -> i == 0 ? 1 : 0;
                case GENOS_S3 -> i == 0 ? bump(t, -2, -1, 9, 17) : 0;
                case GENOS_S4 -> Math.max(bump(t, 2, 5, GenosDropSystem.TOP, GenosDropSystem.TOP + 5), bump(t, GenosDropSystem.DIVE - 4, GenosDropSystem.DIVE - 1, GenosDropSystem.SLAM + 8, GenosDropSystem.SLAM + 18));
                case GENOS_FLY_OFF, GENOS_FLY, GENOS_FLY_IDLE -> 0.6f;
                case GENOS_FLY_DART -> 0.9f; // (0.233)
                case GENOS_FLY_BLAST -> bump(t, -2, 3, 22, 34);
                case GENOS_FLY_LAND -> 0;
                case GENOS_ULT -> GenosUltFx.plates(t);
                case GENOS_U2 -> Math.max(bump(t, 2, 5, 12, 15), Math.max(bump(t, 40, 41, 46, 50), bump(t, 55, 57, 74, 86))); // (0.243)
                case GENOS_U2_MISS -> bump(t, 2, 5, 34, 42); // (0.244: all the way)
                case GENOS_U2_DOWN -> bump(t, -3, -1, 4, 12);
                case GENOS_U4 -> Math.max(bump(t, 17, 20, 27, 29), bump(t, 74, 76, 205, 216)); // (0.242)
                case GENOS_U3 -> i == 1 ? bump(t, 7, 10, 96, 106) : 0.8f * bump(t, 14, 19, 86, 98); // (0.240)
                case GENOS_S1_BLAZE -> Math.max(i == 0 ? bump(t, -3, -1, 3, 9) : 0, Math.max(bump(t, PUSH - 7, PUSH - 3, STOP - 1, STOP + 2), bump(t, FIRE - 4, FIRE - 1, LAST + 4, LAST + 14)));
                case GENOS_S1_HURL -> i == 0 ? bump(t, 0, 3, GenosHurl.HURL + 6, GenosHurl.HURL + 18) : bump(t, GenosHurl.OFF - 5, GenosHurl.OFF - 2, GenosHurl.HURL, GenosHurl.HURL + 8);
                case GENOS_S2 -> i == 0 ? Math.max(bump(t, 1, 3, P1, P1 + 4), bump(t, P2 + 2, P2 + 6, SHOT + 3, SHOT + 10)) : bump(t, P1 + 1, P1 + 4, P2, P2 + 5);
                case GENOS_S2_PULL -> i == 0 ? bump(t, -1, 0, GenosGrabSystem.SLAM + 4, GenosGrabSystem.SLAM + 14) : bump(t, GenosGrabSystem.LIGHT, GenosGrabSystem.LIGHT + 3, GenosGrabSystem.SLAM, GenosGrabSystem.SLAM + 8);
                default -> bump(t, 1, 4, 10, 16);
            };
            h.open[i] += (Math.max(want, vent) - h.open[i]) * (1 - (float) Math.exp(-dt * 1.5));
        }
        return h.open;
    }

    /** As he is drawn in this frame: to = a point at rest (joint, pixels / 16) -> the world. */
    public static void posed(LivingEntity e, float partial, BiFunction<Integer, Vec3, Vec3> to) {
        Heat h = HEATS.get(e.getId());
        if (h == null || Minecraft.getInstance().screen != null) return; // (the one in the inventory stands elsewhere)
        Vec3[] at = new Vec3[PALM + 1];
        for (int i = 0; i < at.length; i++) {
            float[] r = i < ARM ? REST[i] : i < 2 * ARM ? REST[i - ARM] : LEG[i - 2 * ARM];
            boolean left = i >= ARM && i < 2 * ARM;
            at[i] = to.apply((int) r[0] + (left ? 2 : 0), new Vec3((left ? -r[1] : r[1]) / 16, r[2] / 16, r[3] / 16));
            if (at[i] == null) return;
        }
        place(h, e, at, clock + partial, partial);
        GenosGrabFx.posed(e, to);
        GenosFlyFx.posed(e, to);
        GenosShotFx.posed(e, to);
        GenosUltFx.posed(e, to);
        GenosCannonFx.posed(e, to);
        GenosFurnaceFx.posed(e, to);
        GenosRushFx.trace(e, clock + partial, AnimationSystem.age(e) + partial, to);
    }

    private static void place(Heat h, LivingEntity e, Vec3[] at, float time, float partial) {
        if (time - h.posed < 0.001f && time >= h.posed) return;
        // 0.227: the right arm is somewhere else: its fire and smoke go with it
        if (GenosGrabFx.apart(e, partial)) for (int i = 0; i < ARM; i++) {
            Vec3 p = GenosGrabFx.onArm(e, partial, REST[i][1], REST[i][2], REST[i][3]);
            if (p != null) at[i] = p;
        }
        h.at = at;
        h.posed = time;
        h.stood = e.getPosition(partial);
        float t = AnimationSystem.age(e) + partial;
        for (int i = 0; i < 3; i++) {
            Vec3 p = at[i == 0 ? FIST : i == 1 ? ARM + FIST : FOOT];
            ArrayDeque<Mark> l = h.trails[i];
            if (!l.isEmpty() && (l.peekLast().at.distanceToSqr(p) > 9 || l.peekLast().time > time)) l.clear();
            l.add(new Mark(time, p, trail(AnimationSystem.current(e), i, t)));
            while (time - l.peekFirst().time > (i == 2 ? 12 : 5)) l.removeFirst(); // (0.230: the leg in slow motion)
        }
    }

    /** 0.227: his arm is seen while he himself is outside the picture, and not drawn: it burns on (the rest of him goes along with him). */
    static void flying(LivingEntity e, float partial) {
        Heat h = HEATS.get(e.getId());
        if (h == null || h.at == null || h.stood == null || clock + partial - h.posed < 0.001f && clock + partial >= h.posed) return;
        Vec3[] at = h.at.clone();
        Vec3 by = e.getPosition(partial).subtract(h.stood);
        for (int i = 0; i < at.length; i++) at[i] = at[i].add(by);
        place(h, e, at, clock + partial, partial);
    }

    /** Before his own eyes his body is not drawn: where he sees his arms and his leg (GenosHand). */
    private static void guess(Heat h, net.minecraft.client.player.LocalPlayer e, float partial) {
        Vec3[] at = new Vec3[PALM + 1], see = GenosHand.world(e, partial);
        for (int s = 0; s < 2; s++) {
            Vec3 fist = see[s * 2], arm = see[s * 2 + 1], up = new Vec3(0, 0.12, 0), elbow = fist.lerp(arm, 0.5), back = arm.subtract(fist).scale(0.3);
            Vec3[] p = {fist, fist.lerp(arm, 0.2), fist.lerp(arm, 0.38), elbow, elbow.add(back), elbow, elbow.add(back).add(up), fist.lerp(arm, 0.7), arm};
            System.arraycopy(p, 0, at, s * ARM, ARM);
        }
        at[CALF] = see[4].lerp(see[5], 0.35);
        at[HEEL] = at[FOOT] = see[4];
        at[PALM] = see[0];
        place(h, e, at, clock + partial, partial);
    }

    /** 0 before a, up to 1 at b, there till c, 0 again at d. */
    private static float bump(float t, float a, float b, float c, float d) {
        return Mth.clamp(Math.min((t - a) / (b - a), (d - t) / (d - c)), 0, 1);
    }

    /** How bright the trail of the right fist, the left fist, the right foot is. */
    public static float trail(CombatAction a, int limb, float t) {
        if (a == CombatAction.GENOS_S1) {
            // (0.224: left and right in turn, then the right alone)
            float most = limb == 0 ? bump(t, FIN - 1.9f, FIN - 1.1f, FIN + 0.6f, FIN + 2.2f) : 0;
            for (int i = limb == 0 ? 1 : 0; limb < 2 && i < BLOWS.length; i += 2) most = Math.max(most, bump(t, BLOWS[i] - 1.7f, BLOWS[i] - 1.1f, BLOWS[i] + 0.4f, BLOWS[i] + 1.5f));
            return most;
        }
        if (a == CombatAction.GENOS_S1_BLAZE) return limb == 2 ? 0 : Math.max(limb == 0 ? bump(t, -1, -0.1f, 0.6f, 2.2f) : 0, 0.7f * bump(t, PUSH + 0.2f, PUSH + 1.2f, STOP - 1, STOP + 1));
        if (a == CombatAction.GENOS_S1_HURL) return limb == 0 ? Math.max(0.9f * bump(t, GenosHurl.SHOT - 1, GenosHurl.SHOT, GenosHurl.MEET - 1, GenosHurl.MEET), bump(t, GenosHurl.SPIN + 6, GenosHurl.SPIN + 12, GenosHurl.HURL + 1, GenosHurl.HURL + 3)) : limb == 1 ? bump(t, GenosHurl.SPIN + 3, GenosHurl.SPIN + 9, GenosHurl.HURL, GenosHurl.HURL + 3) : 0;
        if (a == CombatAction.GENOS_S2) return limb == 0 ? Math.max(bump(t, P1 - 2.2f, P1 - 1.4f, P1 + 1.4f, P1 + 3), bump(t, SHOT - 1.6f, SHOT - 0.8f, SHOT + 0.6f, SHOT + 2)) : limb == 1 ? bump(t, P2 - 1.8f, P2 - 1, P2 + 1, P2 + 2.6f) : 0;
        if (a == CombatAction.GENOS_S2_PULL) return limb != 0 ? 0 : t < GenosGrabSystem.MEET ? 0.9f : bump(t, GenosGrabSystem.DIVE + 0.5f, GenosGrabSystem.DIVE + 2, GenosGrabSystem.SLAM, GenosGrabSystem.SLAM + 2);
        if (a == CombatAction.GENOS_U2_MISS) return limb == 2 ? bump(t, 20, 22, 33, 35) : 0;
        if (a == CombatAction.GENOS_U2) return limb == 2 ? Math.max(bump(t, 7, 8, 11, 14), 0.8f * bump(t, 30.5f, 31.5f, 35, 37)) : a == CombatAction.GENOS_U2 ? 0.9f * bump(t, 57, 58.5f, 62, 64) : 0; // (0.243)
        if (a == CombatAction.GENOS_S4) return limb == 2 ? bump(t, GenosDropSystem.DIVE - 1, GenosDropSystem.DIVE + 0.6f, GenosDropSystem.SLAM, GenosDropSystem.SLAM + 5) : bump(t, GenosDropSystem.OFF, GenosDropSystem.OFF + 1, GenosDropSystem.TOP - 1, GenosDropSystem.TOP + 2);
        if (a == CombatAction.GENOS_FLY_BLAST) return (limb == 2 ? 1 : 0.6f) * bump(t, dev.bgblades.combat.GenosFlySystem.FIRE + 1.5f, dev.bgblades.combat.GenosFlySystem.FIRE + 3.5f, dev.bgblades.combat.GenosFlySystem.FIRE + 12, dev.bgblades.combat.GenosFlySystem.FIRE + 16); // (0.233: over backwards)
        if (a == CombatAction.GENOS_DASH_PUNCH) return limb == 0 ? bump(t, 2.5f, 3.2f, 5, 7) : 0;
        if (a == CombatAction.GENOS_M1_1) return limb == 0 ? 0.55f * bump(t, 1.9f, 2.5f, 3.2f, 4) : 0;
        if (a == CombatAction.GENOS_M1_2) return limb == 1 ? bump(t, 1.7f, 2.3f, 3.4f, 4.6f) : 0;
        if (a == CombatAction.GENOS_M1_3) return limb == 0 ? bump(t, 6, 6.8f, 8.6f, 10) : 0;
        return a == CombatAction.GENOS_M1_4 && limb == 2 ? bump(t, 4.5f, 6.5f, 11.5f, 13) : 0;
    }

    /** How hard the thrusters of the right arm, the left arm, the right leg push: the length of their jets (blocks). */
    private static float push(CombatAction a, int limb, float t) {
        if (a == CombatAction.GENOS_S1) {
            if (limb > 1) return 0;
            float most = Math.max((0.25f + 0.07f * Math.max(0, t - 5)) * bump(t, 4.2f, 5.2f, 9.4f, 10.2f), 1.55f * bump(t, 9.6f, 10.4f, 12.4f, 14));
            for (int i = limb == 0 ? 1 : 0; i < BLOWS.length; i += 2) most = Math.max(most, 0.95f * bump(t, BLOWS[i] - 2.2f, BLOWS[i] - 1.2f, BLOWS[i] + 0.4f, BLOWS[i] + 1.6f));
            most = Math.max(most, 0.60f * bump(t, 12.5f, 13.5f, GenosRushSystem.RUSH1 + 0.5f, GenosRushSystem.RUSH1 + 2)); // (0.225: both burn on all through the flurry)
            // all of it on the right: it grows and grows, then lets go
            return limb == 1 ? most : Math.max(most, Math.max((0.35f + 0.10f * Math.max(0, t - FIN + 9)) * bump(t, FIN - 10, FIN - 8.5f, FIN - 2.2f, FIN - 1.4f), 2.6f * bump(t, FIN - 2.2f, FIN - 1.4f, FIN + 0.8f, FIN + 5)));
        }
        // (0.229: what is left of the punch; small on the way round; the leg; gathering, off; holding him against the flame)
        if (a == CombatAction.GENOS_S1_BLAZE) return limb == 2 ? 0
                : Math.max(limb == 0 ? 2.6f * bump(t, -1, -0.5f, 0.8f, 5) : 0, Math.max((0.25f + 0.06f * Math.max(0, t - PUSH + 13)) * bump(t, PUSH - 13, PUSH - 11, PUSH - 1.2f, PUSH - 0.4f),
                Math.max(2.5f * bump(t, PUSH - 0.6f, PUSH + 0.2f, STOP - 2, STOP + 0.5f), 2.4f * bump(t, FIRE - 0.6f, FIRE + 0.3f, FIRE + 2, FIRE + 7))));
        // (0.232: loaded, out; on its own way; the left one behind him; driving him round, both of them)
        if (a == CombatAction.GENOS_S1_HURL) return limb == 2 ? 0 : limb == 0 ? Math.max((0.35f + 0.12f * t) * bump(t, 0.5f, 1.5f, GenosHurl.SHOT - 2, GenosHurl.SHOT - 1.2f), Math.max(2.0f * bump(t, GenosHurl.SHOT - 1.6f, GenosHurl.SHOT - 0.6f, GenosHurl.OFF - 2, GenosHurl.MEET - 2), 1.0f * bump(t, GenosHurl.SPIN + 4, GenosHurl.SPIN + 14, GenosHurl.HURL + 1, GenosHurl.HURL + 6)))
                : Math.max(2.6f * bump(t, GenosHurl.OFF - 0.8f, GenosHurl.OFF + 0.2f, GenosHurl.MEET - 2, GenosHurl.MEET), 1.7f * bump(t, GenosHurl.SPIN - 1, GenosHurl.SPIN + 6, GenosHurl.HURL, GenosHurl.HURL + 4));
        // (0.227: up, across, everything on the right; then the arm on its own way out and back, both down with it)
        if (a == CombatAction.GENOS_S2) return limb == 0 ? Math.max(1.0f * bump(t, P1 - 2.6f, P1 - 1.6f, P1 + 0.6f, P1 + 3), Math.max((0.35f + 0.09f * Math.max(0, t - SHOT + 10)) * bump(t, SHOT - 10, SHOT - 8.5f, SHOT - 2, SHOT - 1.2f), 2.4f * bump(t, SHOT - 2, SHOT - 1.2f, SHOT + 0.8f, SHOT + 5)))
                : limb == 1 ? 1.0f * bump(t, P2 - 2.6f, P2 - 1.6f, P2 + 0.6f, P2 + 3) : 0;
        if (a == CombatAction.GENOS_S2_PULL) return limb > 1 ? 0 : limb == 0 && t < GenosGrabSystem.MEET ? t < GenosGrabSystem.OFF ? 1.9f - 0.07f * t : 1.5f * bump(t, GenosGrabSystem.OFF, GenosGrabSystem.OFF + 2, GenosGrabSystem.MEET - 3, GenosGrabSystem.MEET + 1)
                : Math.max(limb == 1 ? 1.2f * bump(t, GenosGrabSystem.OFF - 1, GenosGrabSystem.OFF + 1, GenosGrabSystem.MEET - 3, GenosGrabSystem.MEET) : 0, 1.6f * bump(t, GenosGrabSystem.DIVE, GenosGrabSystem.DIVE + 1.5f, GenosGrabSystem.SLAM - 0.5f, GenosGrabSystem.SLAM + 1.5f));
        // (0.230: gathering; up, all of it; just enough to hang there; the leg, and both arms behind it)
        if (a == CombatAction.GENOS_S4) return limb == 2 ? 2.2f * bump(t, GenosDropSystem.DIVE - 3, GenosDropSystem.DIVE, GenosDropSystem.SLAM - 0.5f, GenosDropSystem.SLAM + 1)
                : Math.max(Math.max((0.25f + 0.09f * t) * bump(t, 1, 3, GenosDropSystem.OFF - 1.4f, GenosDropSystem.OFF - 0.5f), 3.0f * bump(t, GenosDropSystem.OFF - 0.6f, GenosDropSystem.OFF + 0.2f, GenosDropSystem.TOP - 6, GenosDropSystem.TOP + 1)),
                Math.max(0.55f * bump(t, GenosDropSystem.TOP - 4, GenosDropSystem.TOP, GenosDropSystem.DIVE - 2, GenosDropSystem.DIVE), 2.0f * bump(t, GenosDropSystem.DIVE - 0.5f, GenosDropSystem.DIVE + 0.5f, GenosDropSystem.SLAM - 1, GenosDropSystem.SLAM + 1)));
        // (0.228: the third: the thrusters hold the arm against the shot)
        // (0.240: the right one behind him holds him against the beam)
        // (0.243: gathering, off; the leg driven on; up; down)
        if (a == CombatAction.GENOS_U2 || a == CombatAction.GENOS_U2_MISS) {
            float go = limb == 2 ? 1.8f * bump(t, 7, 7.6f, 10, 12) : Math.max((0.25f + 0.08f * t) * bump(t, 1, 2.5f, 5.6f, 6.4f), 3.0f * bump(t, 6.4f, 7.2f, 10, 12));
            if (a == CombatAction.GENOS_U2_MISS) return Math.max(go, limb == 2 ? 1.6f * bump(t, 18, 20, 33, 35.5f) : 1.3f * bump(t, 10, 12, 33, 35.5f));
            return Math.max(go, limb == 2 ? 1.3f * bump(t, 30, 31.5f, 34, 36.5f) : Math.max(0.35f * bump(t, 12, 14, 28, 31), Math.max(2.4f * bump(t, 41.5f, 42.5f, 45, 48), 1.8f * bump(t, 55.5f, 56.5f, 62, 63.5f))));
        }
        if (a == CombatAction.GENOS_U4) return 0; // (the furnace has the fire)
        if (a == CombatAction.GENOS_U3) return limb == 0 ? Math.max(1.1f * bump(t, 20, 21.5f, 84, 97), Math.max(2.2f * bump(t, 20.5f, 21.5f, 24, 30), 2.0f * bump(t, 50.5f, 51.5f, 54, 60))) : 0;
        if (a == CombatAction.GENOS_DASH_PUNCH) return limb == 0 ? Math.max(0.6f * bump(t, -1, 0, 2, 3), 1.9f * bump(t, 1.8f, 2.8f, 5, 8.5f)) : 0;
        if (a == CombatAction.GENOS_S3) return limb == 0 ? 1.7f * bump(t, 1.2f, 2.2f, 4.5f, 9) : 0;
        if (a == CombatAction.GENOS_M1_1) return limb == 0 ? 0.75f * bump(t, 0.9f, 1.8f, 3.2f, 5) : 0;
        if (a == CombatAction.GENOS_M1_2) return limb == 1 ? 0.95f * bump(t, 0.7f, 1.6f, 3.2f, 5) : 0;
        if (a == CombatAction.GENOS_M1_3) return limb == 0 ? Math.max(0.42f * bump(t, 2.4f, 4.5f, 6, 7), 1.7f * bump(t, 5.6f, 6.5f, 8.6f, 12)) : 0;
        if (a == CombatAction.GENOS_M1_4) return limb == 2 ? 1.45f * bump(t, 3.8f, 6, 9.6f, 12.5f) : 0.55f * bump(t, 1, 2.2f, 5, 7.5f);
        return 0;
    }

    // ================================================================== what starts them
    public static void onAction(LivingEntity e, CombatAction a) {
        if (!(e.level() instanceof ClientLevel level)) return;
        Heat h = HEATS.computeIfAbsent(e.getId(), k -> new Heat());
        h.from = h.until > 0 ? heat(h, clock) : 0;
        h.lit = clock;
        h.until = clock + (a == CombatAction.GENOS_U2 ? dev.bgblades.combat.GenosKickSystem.LEN : a == CombatAction.GENOS_U2_MISS ? 50 : a == CombatAction.GENOS_U2_DOWN ? dev.bgblades.combat.GenosKickSystem.STAND : a == CombatAction.GENOS_U4 ? dev.bgblades.combat.GenosFurnaceSystem.LEN : a == CombatAction.GENOS_U3 ? dev.bgblades.combat.GenosCannonSystem.LEN : a == CombatAction.GENOS_S1 ? GenosRushSystem.LEN : a == CombatAction.GENOS_S1_BLAZE ? dev.bgblades.combat.GenosBlazeSystem.LEN : a == CombatAction.GENOS_S1_HURL ? GenosHurl.LEN : a == CombatAction.GENOS_S2 ? GenosGrabSystem.LEN1 : a == CombatAction.GENOS_S2_PULL ? GenosGrabSystem.LEN2 : a == CombatAction.GENOS_DASH_PUNCH ? 16 : a.isGenosShot() || a.isGenosFlight() ? 24 : a == CombatAction.GENOS_S4 ? GenosDropSystem.LEN : a == CombatAction.GENOS_ULT ? dev.bgblades.combat.GenosUltSystem.LEN : AkazaM1.total(a)) + STAY;
        h.hissed = false;
        h.dash = a == CombatAction.GENOS_DASH_PUNCH ? 0 : -1;
        if (h.from < 0.3f) GojoFx.sound(level, e.position(), SoundEvents.FIRECHARGE_USE, 0.35f, 1.35f); // (they light up)
        if (a.isGenosM1()) SrM1Fx.start(level, e, a); // (walks him up to the target; the effects come back to m1())
    }

    static void landed(ClientLevel level, Entity attacker, Entity target, Vec3 at, CombatAction a) {
        SrM1Fx.landed(attacker, target, a);
        if (a == CombatAction.GENOS_DASH_PUNCH && attacker instanceof LivingEntity e) burst(level, at, AkazaFx.fwd(e), GojoFx.near(e));
        if (a == CombatAction.GENOS_M1_4 && target != null) THROWN.put(target.getId(), 0);
    }

    /** 0.228: the punch out of the dash, till it lands (burst): the thrusters of the right arm (2). */
    private static void dash(ClientLevel level, LivingEntity a, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position(), f = AkazaFx.fwd(a), back = f.scale(-1), elbow = point(a, REAR, o.add(0, 1.2, 0).add(back.scale(0.4)));
        float k = GojoFx.near(a);
        if (t == 1) GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.25f, 1.7f);
        if (t == 2) {
            blast(r, elbow, back, 1.1f * k);
            bit(GenosFire.RING, elbow, 0.3f * k, 1.8f * k, 0, 7, 0.7f).dir(back);
            dust(level, r, o, back, 9);
            GojoFx.sound(level, elbow, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.7f, 1.1f);
            GojoFx.sound(level, elbow, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.85f);
        }
    }

    private static void burst(ClientLevel level, Vec3 p, Vec3 f, float k) {
        RandomSource r = level.random;
        bit(GenosFire.BURST, p, 0.9f * k, 2.1f * k, 0, 9, 1).vel(f.scale(0.03), 0, 0);
        bit(GenosFire.GLOW, p, 3.4f * k, 2.4f * k, 0, 6, 0.9f);
        bit(GenosFire.RING, p, 0.5f * k, 3.0f * k, 0, 8, 1).dir(f);
        sparks(r, p, f.scale(0.4).add(0, 0.3, 0), 24, 0.28, 0.8, 0.15f);
        for (int i = 0; i < 5; i++) smoke(r, p.add(GojoFx.sph(r, 0.4)), f.scale(0.03).add(GojoFx.sph(r, 0.07)).add(0, 0.035, 0), 0.5f * k, 3 + r.nextFloat() * 3, 18, 0.5f);
        shimmer(p, 18);
        Distortion.add(p, f, 0.5f, 3.0f, GojoFx.real(), 8, 0.9f);
        EffectsManager.shakeOnly(p, 0.65f, 6);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.45f, 1.4f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.1f, 0.75f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.16f, 1.4f);
    }

    /** 0.228: it burns on as long as he holds the fire in his hand. */
    static void keep(LivingEntity e) {
        Heat h = HEATS.get(e.getId());
        if (h != null) h.until = Math.max(h.until, clock + STAY);
    }

    /** 0.234: alight from now, if he is not already; it burns on. */
    static void light(LivingEntity e) {
        HEATS.computeIfAbsent(e.getId(), k -> {
            Heat h = new Heat();
            h.lit = clock;
            h.until = clock + 1;
            return h;
        });
        keep(e);
    }

    /** 0.234: a place on an arm as it is drawn (0 right, 1 left; u = 0 the fist, 1 the shoulder); null = not known. */
    static Vec3 along(LivingEntity e, int side, float u) {
        Heat h = HEATS.get(e.getId());
        return h == null || h.at == null || clock - h.posed > 2.5f ? null : on(h, side, u);
    }

    /** The middle of his open palm. */
    static Vec3 palm(LivingEntity a, Vec3 or) {
        return point(a, PALM, or);
    }

    static float now() {
        return clock;
    }

    static GenosFire.Bit bit(int kind, Vec3 at, float s0, float s1, float after, float life, float strength) {
        return GenosFire.add(kind, at, s0, s1, clock + after, life, strength);
    }

    static void sparks(RandomSource r, Vec3 p, Vec3 way, int n, double speed, double spread, float size) {
        for (int i = 0; i < n; i++) {
            Vec3 v = way.scale(speed * (0.3 + r.nextDouble())).add(GojoFx.sph(r, speed * spread * 2));
            bit(GenosFire.SPARK, p.add(GojoFx.sph(r, 0.12)), size * (0.7f + 0.8f * r.nextFloat()), size * 0.4f, r.nextFloat() * 0.8f, 6 + r.nextInt(9), 1).wide(0.045f + 0.03f * r.nextFloat()).vel(v, 0.10f, 0.018f);
        }
    }

    static void smoke(RandomSource r, Vec3 p, Vec3 vel, float size, float after, float life, float strength) {
        bit(GenosFire.SMOKE, p, size * 0.6f, size * 1.7f, after, life * (0.8f + 0.4f * r.nextFloat()), strength).vel(vel.add(GojoFx.sph(r, 0.02)), 0.08f, -0.0008f);
    }

    /** White, off his arms. */
    static void steam(RandomSource r, Vec3 p, Vec3 vel, float size, float after, float life, float strength) {
        bit(GenosFire.STEAM, p.add(GojoFx.sph(r, 0.16)), size * 0.6f, size * 1.7f, after, life * (0.8f + 0.4f * r.nextFloat()), strength).vel(vel.add(GojoFx.sph(r, 0.015)), 0.08f, -0.0008f);
    }

    /** The blast of a thruster into the open, blowing towards 'way'. */
    static void blast(RandomSource r, Vec3 p, Vec3 way, float size) {
        bit(GenosFire.BURST, p, size * 0.5f, size, 0, 5, 0.95f).vel(way.scale(0.05), 0, 0);
        bit(GenosFire.GLOW, p, size * 1.8f, size * 1.4f, 0, 4, 0.7f);
        sparks(r, p, way, 6, 0.22, 0.35, 0.10f);
        smoke(r, p.add(way.scale(0.25)), way.scale(0.07), size * 0.6f, 1.5f, 13, 0.45f);
    }

    /** The nozzle behind an elbow (0 right, 1 left), a fist; 'or' = if he is not drawn. */
    static Vec3 elbow(LivingEntity a, int side, Vec3 or) {
        return point(a, side * ARM + REAR, or);
    }

    static Vec3 fist(LivingEntity a, int side, Vec3 or) {
        return point(a, side * ARM + FIST, or);
    }

    static Vec3 foot(LivingEntity a, Vec3 or) {
        return point(a, FOOT, or);
    }

    /** The air there is hot for so many ticks; that one has been flung away (it smokes, it crashes). */
    static void shimmer(Vec3 p, int ticks) {
        SHIMMER.put(p, ticks);
    }

    static void thrown(int id) {
        THROWN.put(id, 0);
    }

    private static Vec3 point(LivingEntity a, int i, Vec3 or) {
        Heat h = HEATS.get(a.getId());
        return h != null && h.at != null && h.at[i] != null && clock - h.posed < 2.5f ? h.at[i] : or;
    }

    // ================================================================== the M1s (SrM1Fx: tick by tick)
    /** f = towards the target, d = how far it is, v = it (null: nobody there). */
    static void m1(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 f, double d, CombatAction action, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position(), rt = new Vec3(-f.z, 0, f.x);
        float k = GojoFx.near(a);
        switch (action) {
            case GENOS_M1_1, GENOS_M1_2 -> {
                boolean first = action == CombatAction.GENOS_M1_1;
                int arm = first ? 0 : ARM, s = first ? 1 : -1;
                if (t == 1) {
                    GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.16f, 2f); // (the plates)
                    GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.55f, first ? 1.3f : 1.5f);
                }
                if (t == 2) {
                    Vec3 elbow = point(a, arm + REAR, o.add(rt.scale(0.35 * s)).add(0, 1.2, 0).subtract(f.scale(0.2)));
                    blast(r, elbow, f.scale(-1).add(0, -0.15, 0).normalize(), (first ? 0.6f : 0.75f) * k);
                    GojoFx.sound(level, elbow, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.35f, first ? 1.6f : 1.8f);
                    if (!first) dust(level, r, o, f.scale(-1), 5);
                }
                if (t == 3 && v != null) {
                    Vec3 p = o.add(f.scale(d - 0.27)).add(rt.scale(0.08 * s)).add(0, first ? 1.50 : 1.42, 0);
                    bit(GenosFire.BURST, p, 0.55f * k, (first ? 1.15f : 1.05f) * k, 0, 6, 1).vel(f.scale(0.02), 0, 0);
                    bit(GenosFire.GLOW, p, 1.9f * k, 1.4f * k, 0, 5, 0.8f);
                    bit(GenosFire.RING, p, 0.3f * k, 1.9f * k, 0.2f, 6, 0.85f).dir(f);
                    sparks(r, p, first ? f.scale(-0.35).add(0, 0.25, 0) : f.scale(0.2).add(rt.scale(0.5)).add(0, 0.25, 0), first ? 16 : 13, 0.24, 0.75, 0.13f);
                    Distortion.add(p, f, 0.3f * k, 2.0f * k, GojoFx.real(), 6, 0.6f);
                    EffectsManager.shakeOnly(p, 0.35f, 4);
                    GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.9f, first ? 0.95f : 1.05f);
                    GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.12f, first ? 1.8f : 2f); // (metal)
                }
            }
            case GENOS_M1_3 -> loaded(level, a, v, o, f, rt, d, t, k, r);
            default -> kick(level, a, v, o, f, rt, d, t, k < 1 ? 0.42f : 1, r);
        }
    }

    /** The right loaded with the thrusters: the plates open (1), they light (3-6), he is thrown in (6), the explosion (8). */
    private static void loaded(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, Vec3 rt, double d, int t, float k, RandomSource r) {
        Vec3 elbow = point(a, REAR, o.add(rt.scale(0.45)).add(0, 1.2, 0).subtract(f.scale(0.4))), back = f.scale(-1);
        if (t == 1) GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.28f, 1.6f);
        if (t == 2) for (int i = 0; i < 4; i++) smoke(r, elbow.add(GojoFx.sph(r, 0.15)), back.scale(0.05).add(0, 0.03, 0), 0.32f * k, r.nextFloat(), 11, 0.4f);
        if (t == 3) GojoFx.sound(level, elbow, SoundEvents.BLAZE_SHOOT, 0.28f, 1.7f);
        if (t >= 3 && t <= 6) {
            // it gathers on the fist
            Vec3 fist = point(a, FIST, elbow);
            bit(GenosFire.GLOW, fist, (0.5f + 0.22f * t) * k, 0.4f * k, 0, 2.5f, 0.45f);
            sparks(r, elbow, back.add(0, -0.1, 0), 3, 0.16, 0.4, 0.08f);
        }
        if (t == 6) {
            blast(r, elbow, back, 1.35f * k);
            bit(GenosFire.RING, elbow, 0.3f * k, 2.0f * k, 0, 7, 0.7f).dir(back);
            Distortion.add(elbow, back, 0.3f * k, 2.2f * k, GojoFx.real(), 7, 0.6f);
            dust(level, r, o, back, 12);
            GojoFx.sound(level, elbow, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 0.9f);
            GojoFx.sound(level, elbow, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.75f);
        }
        if (t != 8 || v == null) return;
        Vec3 p = o.add(f.scale(d - 0.25)).add(rt.scale(0.05)).add(0, 1.25, 0);
        bit(GenosFire.BURST, p, 1.1f * k, 2.5f * k, 0, 10, 1).vel(f.scale(0.03), 0, 0);
        bit(GenosFire.BURST, p.add(f.scale(0.25)).add(0, 0.12, 0), 0.6f * k, 1.7f * k, 1.2f, 9, 0.95f).vel(f.scale(0.05).add(0, 0.02, 0), 0, 0);
        bit(GenosFire.GLOW, p, 4.2f * k, 3.0f * k, 0, 7, 0.9f);
        bit(GenosFire.RING, p, 0.6f * k, 3.4f * k, 0, 8, 1).dir(f);
        for (int i = 0; i < 5; i++) { // tongues forced out between fist and body
            double g = (i + 0.6 * r.nextDouble()) * Math.PI * 2 / 5;
            Vec3 out = rt.scale(Math.cos(g)).add(0, Math.sin(g), 0).add(f.scale(0.25));
            bit(GenosFire.JET, p.add(out.scale(0.1)), 0.7f * k, (1.0f + 0.5f * r.nextFloat()) * k, 0.3f, 5, 0.9f).dir(out).wide(0.42f);
        }
        sparks(r, p, f.scale(0.4).add(0, 0.35, 0), 30, 0.30, 0.8, 0.16f);
        for (int i = 0; i < 7; i++) smoke(r, p.add(GojoFx.sph(r, 0.5)), f.scale(0.03).add(GojoFx.sph(r, 0.08)).add(0, 0.035, 0), 0.6f * k, 3 + r.nextFloat() * 4, 20, 0.55f);
        SHIMMER.put(p, 24);
        Distortion.add(p, f, 0.6f, 3.6f, GojoFx.real(), 9, 1f);
        EffectsManager.shakeOnly(p, 0.8f, 7);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.55f, 1.35f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.1f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.18f, 1.3f);
    }

    /** The turning kick: the arms' thrusters start the turn (1-5), the leg's take it round (4-10), the flame on the blow (9). */
    private static void kick(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, Vec3 rt, double d, int t, float k, RandomSource r) {
        if (t == 1) {
            GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.28f, 1.5f);
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f, 0.9f);
        }
        if (t == 2) dust(level, r, o, UP, 8);
        if (t == 5) {
            Vec3 calf = point(a, CALF, o.add(0, 0.7, 0));
            blast(r, calf, f.scale(-0.5).add(0, -0.6, 0).normalize(), 0.95f * k);
            bit(GenosFire.RING, o.add(0, 0.08, 0), 0.5f, 3.0f, 0, 8, 0.6f).dir(UP);
            GojoFx.sound(level, calf, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 0.8f);
        }
        if (t == 7) GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.65f);
        if (t >= 5 && t <= 10) sparks(r, point(a, HEEL, o.add(0, 0.9, 0)), GojoFx.sph(r, 0.6), 4, 0.12, 0.5, 0.10f);
        if (t == 9 && v != null) {
            Vec3 p = o.add(f.scale(d - 0.25)).add(rt.scale(0.05)).add(0, 1.15, 0), way = f.scale(0.8).subtract(rt.scale(0.6)); // (the leg comes from his right)
            bit(GenosFire.BURST, p, 1.4f * k, 3.3f * k, 0, 11, 1).vel(way.scale(0.04), 0, 0);
            bit(GenosFire.BURST, p.add(way.scale(0.5)), 0.8f * k, 2.4f * k, 1.0f, 10, 0.95f).vel(way.scale(0.09), 0, 0);
            bit(GenosFire.GLOW, p, 5.5f * k, 4.0f * k, 0, 8, 0.95f);
            bit(GenosFire.RING, p, 0.8f * k, 4.6f * k, 0, 9, 1).dir(way);
            // the flame goes through and out on the other side
            for (int i = 0; i < 8; i++) {
                Vec3 out = way.add(GojoFx.sph(r, 0.9));
                bit(GenosFire.JET, p.add(out.scale(0.1)), 1.2f * k, (1.9f + 0.9f * r.nextFloat()) * k, r.nextFloat(), 6 + r.nextInt(3), 0.95f).dir(out).wide(0.36f);
            }
            sparks(r, p, way.scale(0.8).add(0, 0.3, 0), 44, 0.40, 0.6, 0.18f);
            for (int i = 0; i < 10; i++) smoke(r, p.add(GojoFx.sph(r, 0.8)), way.scale(0.05).add(GojoFx.sph(r, 0.10)).add(0, 0.035, 0), 0.8f * k, 3 + r.nextFloat() * 5, 24, 0.55f);
            bit(GenosFire.RING, o.add(f.scale(0.6)).add(0, 0.07, 0), 0.8f, 5.0f, 0.5f, 9, 0.6f).dir(UP);
            SHIMMER.put(p, 30);
            Distortion.add(p, f, 0.8f, 5.0f, GojoFx.real(), 10, 1f);
            dust(level, r, o.add(f.scale(0.8)), UP, 14);
            EffectsManager.shakeOnly(p, 1.0f, 9);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.8f, 1.1f);
            GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.2f, 0.55f);
            GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
            GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.45f, 0.8f);
        }
        if (t == 15) dust(level, r, o, UP, 6); // (the foot is down again)
    }

    static void dust(ClientLevel level, RandomSource r, Vec3 feet, Vec3 way, int n) {
        for (int i = 0; i < n; i++) GojoFx.puff(r, feet.add(GojoFx.sph(r, 0.5)).add(0, 0.1, 0), new Vec3(way.x * 0.10, 0.012, way.z * 0.10).add(GojoFx.sph(r, 0.10)), 0.5f, 9 + r.nextInt(5), 0.45f);
        GojoFx.stones(level, feet, n, 0.12);
    }

    /** Whoever the kick threw away hits the ground, smoking. */
    private static void crash(ClientLevel level, LivingEntity v) {
        RandomSource r = level.random;
        Vec3 c = v.position();
        for (int i = 0; i < 18; i++) {
            double g = (i + r.nextDouble()) * Math.PI / 9;
            Vec3 o = new Vec3(Math.cos(g), 0, Math.sin(g));
            GojoFx.puff(r, c.add(o.scale(0.5)).add(0, 0.15, 0), o.scale(0.13 + 0.05 * r.nextDouble()).add(0, 0.025, 0), 0.9f, 12 + r.nextInt(6), 0.55f);
        }
        sparks(r, c.add(0, 0.3, 0), UP.scale(0.6), 16, 0.22, 0.7, 0.12f);
        for (int i = 0; i < 6; i++) smoke(r, c.add(GojoFx.sph(r, 0.8)).add(0, 0.35, 0), UP.scale(0.04), 0.5f, r.nextFloat() * 10, 26, 0.5f);
        Distortion.add(c.add(0, 0.3, 0), UP, 0.8f, 4.5f, GojoFx.real(), 9, 0.7f);
        GojoFx.stones(level, c, 22, 0.22);
        EffectsManager.groundFractureDark(level, c, 2.0, false);
        EffectsManager.shakeOnly(c, 0.7f, 7);
        GojoFx.sound(level, c, ModSounds.LAND_HEAVY.get(), 1.0f, 0.8f);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        clock++;
        // (read before the first blow, which would stop the picture)
        for (var p : level.players()) if (ClientCharacters.of(p) == CharacterType.GENOS && GenosFire.ready()) break;
        for (Iterator<Map.Entry<Integer, Integer>> it = THROWN.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Integer> en = it.next();
            int t = en.getValue() + 1;
            en.setValue(t);
            if (!(level.getEntity(en.getKey()) instanceof LivingEntity v) || t > 60) {
                it.remove();
                continue;
            }
            if (t > 2 && t < 14) smoke(level.random, v.position().add(0, 0.7, 0).add(GojoFx.sph(level.random, 0.4)), Vec3.ZERO, 0.42f, 0, 16, 0.5f);
            if (t > 5 && !level.noCollision(v, v.getBoundingBox().move(0, -0.15, 0))) {
                crash(level, v);
                it.remove();
            }
        }
        SHIMMER.replaceAll((p, left) -> left - 1);
        SHIMMER.keySet().removeIf(p -> SHIMMER.get(p) < 0);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        SHIMMER.forEach((p, left) -> {
            // the air above the blow, still hot
            if (left % 3 == 0) Distortion.add(p.add(GojoFx.sph(level.random, 0.5)).add(0, 0.9 - left * 0.03, 0), eye.subtract(p), 0.5f, 1.5f, GojoFx.real(), 13, 0.10f + 0.012f * left);
        });
        for (Iterator<Map.Entry<Integer, Heat>> it = HEATS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Heat> en = it.next();
            Heat h = en.getValue();
            float past = clock - h.until;
            if (!(level.getEntity(en.getKey()) instanceof LivingEntity e) || !e.isAlive() || past > COOL + SMOKING || ClientCharacters.of(e) != CharacterType.GENOS) {
                it.remove();
                continue;
            }
            if (h.dash >= 0 && h.dash < 3) dash(level, e, ++h.dash);
            if (h.at == null || clock - h.posed > 2.5f) continue;
            RandomSource r = level.random;
            float k = GojoFx.near(e);
            if (past < 0) {
                // hot: small breaths of white smoke, a few more while he strikes
                CombatAction now = AnimationSystem.current(e);
                for (int s = 0; s < 2; s++) if (r.nextFloat() < (now != null && now.isGenosBlow() && past < -STAY ? 0.55f : 0.32f)) steam(r, on(h, s, r.nextFloat()), new Vec3(0, 0.03, 0), (0.15f + 0.09f * r.nextFloat()) * k, r.nextFloat(), 15, 0.50f);
                continue;
            }
            if (!h.hissed) {
                h.hissed = true;
                GojoFx.sound(level, e.position(), SoundEvents.FIRE_EXTINGUISH, 0.30f, 0.7f);
                GojoFx.sound(level, e.position(), SoundEvents.PISTON_CONTRACT, 0.15f, 1.8f);
            }
            // cooling down: smoke out of the open plates, thick at first, thinner and thinner
            float thick = past < COOL ? 1 : 1 - (past - COOL) / SMOKING;
            for (int s = 0; s < 2; s++) {
                if (r.nextFloat() < 0.65f * thick) steam(r, on(h, s, r.nextFloat()), new Vec3(0, 0.035, 0), (0.16f + 0.09f * r.nextFloat()) * k, r.nextFloat(), 24, 0.62f * thick);
                if (past % 14 < 3 && past < COOL) { // breaths of steam from the elbows
                    Vec3 n = h.at[s * ARM + REAR], w = h.at[s * ARM + REAR + 1].subtract(n).normalize();
                    steam(r, n, w.scale(0.10), 0.15f * k, r.nextFloat(), 12, 0.6f * thick);
                }
            }
        }
    }

    /** A place on an arm (0 right, 1 left): u = 0 the fist, 1 the shoulder. */
    private static Vec3 on(Heat h, int side, float u) {
        int b = side * ARM;
        int[] way = {FIST, 1, 2, UPPER, SHOULDER};
        float x = Mth.clamp(u, 0, 0.999f) * 4;
        int i = (int) x;
        return h.at[b + way[i]].lerp(h.at[b + way[i + 1]], x - i);
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        if (HEATS.isEmpty() && GenosFire.idle() && GenosShotFx.idle() && GenosCannonFx.idle() && GenosFurnaceFx.idle() || !GenosFire.ready()) return;
        float partial = event.getPartialTick(), time = clock + partial;
        GenosRushFx.arms(event.getPoseStack(), event.getCamera().getPosition(), time);
        GenosGrabFx.arms(event.getPoseStack(), event.getCamera().getPosition(), partial);
        GenosHurlFx.arms(event.getPoseStack(), event.getCamera().getPosition(), partial);
        GenosCannonFx.solid(event.getPoseStack().last(), event.getCamera().getPosition(), partial);
        if (!GenosFurnaceFx.idle()) { // (what lies on the ground first: the fire goes over it)
            GenosFire.begin(event.getPoseStack().last().pose(), event.getCamera().getPosition());
            GenosShotFx.draw(time, partial);
            GenosCannonFx.ground(partial);
            GenosFire.end(time);
        }
        GenosFurnaceFx.solid(event.getPoseStack().last(), event.getCamera().getPosition(), partial);
        GenosFire.begin(event.getPoseStack().last().pose(), event.getCamera().getPosition());
        HEATS.forEach((id, h) -> {
            if (!(mc.level.getEntity(id) instanceof LivingEntity e)) return;
            boolean first = e == mc.player && mc.getCameraEntity() == e && mc.options.getCameraType().isFirstPerson();
            if (first) guess(h, mc.player, partial);
            if (h.at == null || time - h.posed > 1.5f || e.isInvisible()) return;
            burning(h, e, time, partial, event.getCamera().getPosition(), first);
        });
        if (GenosFurnaceFx.idle()) GenosShotFx.draw(time, partial);
        GenosRushFx.streaks(time);
        GenosGrabFx.jets(time, partial);
        GenosBlazeFx.draw(partial, event.getCamera().getPosition());
        GenosFlyFx.draw(time, partial);
        if (GenosFurnaceFx.idle()) GenosCannonFx.ground(partial);
        GenosFire.bits(time);
        GenosCannonFx.draw(time, partial, event.getCamera().getPosition());
        GenosFurnaceFx.draw(partial, event.getCamera().getPosition());
        GenosKickFx.draw(time, partial, event.getCamera().getPosition());
        GenosUltFx.draw(time, partial, event.getCamera().getPosition()); // (over the black smoke behind him)
        GenosFire.end(time);
        GenosRushFx.ghosts(event.getPoseStack().last().pose(), event.getCamera().getPosition(), time);
    }

    /** The fire on him in this frame: the trails, the jets, the flames along both arms. */
    private static void burning(Heat h, LivingEntity e, float time, float partial, Vec3 cam, boolean first) {
        CombatAction a = AnimationSystem.current(e);
        float t = AnimationSystem.age(e) + partial, heat = heat(h, time), k = first ? 0.55f : 1;
        for (int i = 0; i < 3; i++) if (!first || a != CombatAction.GENOS_S2_PULL || t < GenosGrabSystem.MEET) ribbon(h.trails[i], time, cam, (i == 2 ? 0.50f : i == 1 ? 0.24f : 0.22f) * k, i == 2 ? a == CombatAction.GENOS_S4 ? 9 : 3.6f : 2.4f, (e.getId() * 0.37f + i * 0.21f) % 1f, GenosFire.TRAIL, Vec3.ZERO);
        // 0.224: white ones beside the orange, in the flurry
        if (a == CombatAction.GENOS_S1) for (int i = 0; i < 2; i++) for (int j = -1; j < 2; j += 2)
            ribbon(h.trails[i], time, cam, 0.085f * k, 4.2f, (0.17f + 0.31f * i + 0.13f * j + 1) % 1f, GenosFire.WHITE, new Vec3(0, 0.17 * j * k, 0));
        for (int i = 0; i < 2; i++) {
            float len = (a != null && a.isGenosFlight() ? GenosFlyFx.elbows(e, partial) : push(a, i, t)) * k;
            if (len < 0.05f || first && a == CombatAction.GENOS_S2_PULL && t >= GenosGrabSystem.MEET) continue; // (up past his own eyes)
            // backwards: out behind him while he punches, along the forearm while he turns
            Vec3 fore = h.at[i * ARM + 2].subtract(h.at[i * ARM + FIST]).normalize().scale(0.45), back = a == CombatAction.GENOS_M1_4 || a == CombatAction.GENOS_S1_HURL && t > GenosHurl.MEET ? Vec3.ZERO : AkazaFx.fwd(e).scale(-0.9);
            if (a == CombatAction.GENOS_S2 && t < P2 + 4) back = i == 0 ? UP.scale(-1.3).add(AkazaFx.fwd(e).scale(-0.4)) : AkazaFx.fwd(e).scale(-0.5).add(new Vec3(AkazaFx.fwd(e).z, 0, -AkazaFx.fwd(e).x));
            if (a != null && a.isGenosFlight()) { // (0.233: backwards and down; against the flame)
                fore = Vec3.ZERO;
                back = a == CombatAction.GENOS_FLY_BLAST ? e.getViewVector(partial).scale(-1.4) : UP.scale(-1).add(AkazaFx.fwd(e).scale(a == CombatAction.GENOS_FLY_DART ? -2.4 : a == CombatAction.GENOS_FLY ? -1.2 : -0.3));
            }
            if (a == CombatAction.GENOS_U2 && t > 40) { // (0.243: up with it; over, and down)
                fore = Vec3.ZERO;
                back = t < dev.bgblades.combat.GenosKickSystem.TOP + 2 ? UP.scale(-1.5) : UP.scale(1.6);
            }
            if (a == CombatAction.GENOS_S4) {
                fore = Vec3.ZERO;
                back = t < GenosDropSystem.DIVE ? UP.scale(-1.6) : GenosDropFx.against(e).scale(1.6);
            }
            if (a == CombatAction.GENOS_S2_PULL && t > GenosGrabSystem.OFF) {
                // the arm is on its way back: it blows the other way; then down with it
                if (t >= GenosGrabSystem.MEET) back = UP.scale(1.6);
                else if (i == 0) {
                    fore = fore.scale(-1);
                    back = AkazaFx.fwd(e).scale(0.9);
                }
            }
            if (a == CombatAction.GENOS_S1_HURL && t > GenosHurl.SPIN) {
                // it drives him round: against the way the arm goes (never across his chest)
                Vec3 out = h.at[i * ARM + 2].subtract(e.getPosition(partial));
                fore = Vec3.ZERO;
                back = new Vec3(-out.z, 0, out.x).normalize().scale(1.6);
            }
            for (int j = REAR; j <= OUTER; j += 2) {
                Vec3 n = h.at[i * ARM + j], w = h.at[i * ARM + j + 1].subtract(n).normalize().scale(0.3).add(fore).add(back).normalize();
                float l = len * (j == REAR ? 1 : 0.62f) * (0.92f + 0.16f * (float) Math.sin(time * 5.1 + j));
                GenosFire.along(GenosFire.JET, n, w.scale(l), 0.16f * k + l * 0.24f, 0.31f * j % 1f, 0, Math.min(1, 0.4f + len), false);
                GenosFire.facing(GenosFire.GLOW, n, 0.5f * k + 0.5f * l, 0, 0, 0, 0.55f);
            }
        }
        float len = push(a, 2, t) * k;
        if (len > 0.05f && h.trails[2].size() > 1) {
            // against the way the leg goes
            Mark old = null, now = h.trails[2].peekLast();
            for (Mark m : h.trails[2]) if (now.time - m.time < 0.9f) {
                old = m;
                break;
            }
            Vec3 go = old == null ? Vec3.ZERO : now.at.subtract(old.at);
            Vec3 w = go.lengthSqr() < 0.004 ? h.at[HEEL].subtract(h.at[CALF]).normalize() : go.normalize().scale(-1);
            for (int j = CALF; j <= HEEL; j++) {
                float l = len * (j == HEEL ? 1 : 0.75f) * (0.92f + 0.16f * (float) Math.sin(time * 5.3 + j));
                GenosFire.along(GenosFire.JET, h.at[j], w.scale(l), 0.18f * k + l * 0.26f, 0.29f * j % 1f, 0, Math.min(1, 0.4f + len), false);
                GenosFire.facing(GenosFire.GLOW, h.at[j], 0.6f * k + 0.5f * l, 0, 0, 0, 0.6f);
            }
        }
        if (heat < 0.03f) return;
        // (0.223, the user's wish: no flames along the arms, only the light of their lines and small white smoke: onTick)
        for (int s = 0; s < 2; s++)
            for (int i = 0; i < 3; i++) GenosFire.facing(GenosFire.GLOW, on(h, s, 0.1f + 0.38f * i), 0.75f * k, 0, 0, 0, 0.26f * heat);
    }

    private static void ribbon(ArrayDeque<Mark> l, float time, Vec3 cam, float wide, float last, float seed, int kind, Vec3 off) {
        Mark[] p = l.stream().filter(x -> time - x.time < last).toArray(Mark[]::new);
        if (p.length < 3) return;
        float top = 0;
        for (Mark x : p) top = Math.max(top, x.bright);
        if (top < 0.02f) return;
        Vec3 before = null, half = null;
        for (int i = 0; i < p.length; i++) {
            Vec3 way = p[Math.min(i + 1, p.length - 1)].at.subtract(p[Math.max(i - 1, 0)].at), side = way.cross(p[i].at.subtract(cam));
            half = side.lengthSqr() < 1e-8 ? before == null ? UP.scale(wide) : before : side.normalize().scale(wide);
            if (i > 0) {
                float u0 = 1 - (time - p[i - 1].time) / last, u1 = 1 - (time - p[i].time) / last;
                if (before.dot(half) < 0) half = half.scale(-1);
                GenosFire.stretch(kind, p[i - 1].at.add(off), before, u0, p[i - 1].bright, p[i].at.add(off), half, u1, p[i].bright, seed);
            }
            before = half;
        }
    }

    public static void clear() {
        HEATS.clear();
        THROWN.clear();
        SHIMMER.clear();
        GenosFire.clear();
        GenosShotFx.clear();
        GenosCannonFx.clear();
        GenosFurnaceFx.clear();
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Heat h = HEATS.get(e.getId());
        return h == null ? "cold bits=" + GenosFire.count() : String.format(java.util.Locale.ROOT, "heat=%.2f open=%.2f/%.2f left=%.0f bits=%d", heat(h, clock), h.open[0], h.open[1], h.until - clock, GenosFire.count());
    }
}
