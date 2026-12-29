package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bgblades.combat.GenosBlazeSystem.Track;
import dev.bgblades.combat.GenosHurl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static dev.bgblades.combat.GenosHurl.*;

/**
 * 0.232: Genos' arm sent after the one his blast has thrown, as it is seen (combat/GenosHurl; the runs are GenosBlazeFx's, which moves the two of them): the arm on its own (his own out of his model: GenosGrabFx.fly),
 * the fire he leaves behind him on his way there, the rings of it round his feet while he turns and the burst as he lets go (the user's video).
 */
final class GenosHurlFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** The throat of the one it has, out of its clip (anims_genos_hurl.py prints it): {tick, towards him, up, to his right}. */
    private static final float[][] THROAT = {{GRIP, -.60f, .74f, 0}, {GRIP + 1, -.50f, 1.01f, 0}, {GRIP + 2, -.31f, 1.31f, 0}, {GRIP + 3, -.15f, 1.39f, 0}, {GRIP + 4, -.07f, 1.40f, 0}, {MEET - 2, -.07f, 1.39f, 0}, {MEET, .25f, 1.48f, .26f}};

    private GenosHurlFx() {}

    private static GenosBlazeFx.Run of(LivingEntity e) {
        GenosBlazeFx.Run c = GenosBlazeFx.ALL.isEmpty() ? null : GenosBlazeFx.ALL.get(e.getId());
        return c != null && c.track.hurl() ? c : null;
    }

    // ================================================================== the arm
    /** His right arm is not on him. */
    static boolean apart(LivingEntity e, float partial) {
        GenosBlazeFx.Run c = of(e);
        return c != null && c.t - 1 + partial >= SHOT && c.t - 1 + partial < MEET;
    }

    private static Vec3 drawn(LivingEntity e, float partial) {
        return new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
    }

    private static Vec3 throat(Track k, LivingEntity v, float t, float partial) {
        Vec3 f = k.way();
        double wide = k.its(MEET).subtract(k.his(MEET)).horizontalDistance() - HOLD; // (whoever is wider than a man)
        int i = 0;
        while (i < THROAT.length - 2 && t > THROAT[i + 1][0]) i++;
        float[] a = THROAT[i], b = THROAT[i + 1];
        float u = Mth.clamp((t - a[0]) / (b[0] - a[0]), 0, 1), tall = Mth.clamp(v.getBbHeight() / 1.87f, 0.4f, 1.8f);
        return drawn(v, partial).subtract(f.scale(Mth.lerp(u, a[1], b[1]) + wide)).add(GenosBlazeFx.right(f).scale(Mth.lerp(u, a[3], b[3]))).add(0, Mth.lerp(u, a[2], b[2]) * (tall > 0.9f && tall < 1.1f ? 1 : tall), 0);
    }

    private static Matrix4f arm(LivingEntity a, float partial) {
        GenosBlazeFx.Run c = of(a);
        ClientLevel level = Minecraft.getInstance().level;
        if (c == null || level == null || !apart(a, partial) || !(level.getEntity(c.target) instanceof LivingEntity v)) return null;
        float t = c.t - 1 + partial;
        Vec3 f = c.track.way(), rt = GenosBlazeFx.right(f), p = throat(c.track, v, t, partial), me = drawn(a, partial), way = f;
        if (t < GRIP) {
            // on its way there
            float u = (t - SHOT) / (GRIP - SHOT);
            Vec3 from = c.track.his(SHOT).add(f.scale(1.24)).add(0, 1.30, 0);
            way = p.subtract(from).normalize();
            p = from.lerp(p, u);
        }
        // the fingers round its neck from in front
        float grip = 0.2f * Mth.clamp(Math.min((t - SHOT) / 3f, (MEET - t) / 2.5f), 0, 1), back = Mth.clamp((t - OFF) / 4, 0, 1);
        Vec3 home = p.subtract(me.add(0, 1.27, 0).add(f.scale(0.32)).add(rt.scale(0.27)));
        if (back > 0 && home.lengthSqr() > 0.04) way = way.scale(1 - back).add(home.normalize().scale(back)).normalize();
        return GenosGrabFx.lay(p.subtract(way.scale(grip)), way, c.track.his(0), (float) Mth.atan2(-f.x, f.z), 0.05f * Mth.sin(t * 5.3f) + 0.04f * Mth.sin(t * 8.7f));
    }

    static Vec3 onArm(LivingEntity e, float partial, float x, float y, float z) {
        Matrix4f m = arm(e, partial);
        return m == null ? null : of(e).track.his(0).add(new Vec3(m.transformPosition(new Vector3f(x / 16, y / 16, z / 16))));
    }

    static void arms(PoseStack ps, Vec3 cam, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (GenosBlazeFx.Run c : GenosBlazeFx.ALL.values()) {
            if (!c.track.hurl() || !(level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            Matrix4f m = arm(a, partial);
            if (m != null) GenosGrabFx.fly(ps, a, m, c.track.his(0), cam, partial);
        }
    }

    // ================================================================== the film
    /** Over his shoulder as the arm goes; beside the one it takes, pulled up off the ground, till he is there; about the two of them while he turns; from behind him as it flies. */
    static void film(GenosBlazeFx.Run c, LivingEntity a) {
        if (!GenosFilm.mine(a)) return;
        Track k = c.track;
        Vec3 w = k.way();
        final int q = room(k, w, 1) + 0.12 >= room(k, w, -1) ? 1 : -1;
        boolean beside = GenosFilm.room(seize(k, w, q, GRIP), seize(k, w, q, MEET)) > 0.6, about = room(k, w, q) > 0.6;
        GenosFilm.start(a, HURL + 20, new GenosFilm.Cut(0, 5, t -> send(k, w, q, t)), new GenosFilm.Cut(GRIP - 2, 0, t -> beside ? seize(k, w, q, t) : send(k, w, q, t)),
                new GenosFilm.Cut(MEET + 2, 8, t -> about ? round(k, w, q, t) : GenosBlazeFx.over(k, w, q, t)), new GenosFilm.Cut(HURL - 1, 5, t -> gone(k, w, q, t)));
    }

    private static double room(Track k, Vec3 w, int q) {
        return GenosFilm.room(round(k, w, q, MEET + 4), round(k, w, q, (SPIN + HURL) / 2f), round(k, w, q, HURL));
    }

    private static Vec3[] send(Track k, Vec3 w, int side, float t) {
        float u = GenosFilm.smooth(Mth.clamp(t / GRIP, 0, 1));
        Vec3 o = k.his(t);
        return new Vec3[]{o.subtract(w.scale(2.7 - 0.5 * u)).add(GenosBlazeFx.right(w).scale(side * 1.25)).add(0, 1.75, 0), o.add(w.scale(5)).lerp(k.its(t), 0.35).add(0, 0.95, 0)};
    }

    private static Vec3[] seize(Track k, Vec3 w, int side, float t) {
        float u = Mth.clamp((t - GRIP + 2) / (MEET - GRIP + 2), 0, 1);
        Vec3 o = k.its(t), look = o.subtract(w.scale(0.5)).add(0, 0.75 + 0.3 * u, 0);
        return new Vec3[]{look.add(GenosBlazeFx.right(w).scale(side * (3.3 + 0.2 * u))).add(w.scale(1.5 - 1.2 * u)).add(0, 0.25, 0), look};
    }

    private static Vec3[] round(Track k, Vec3 w, int side, float t) {
        float u = Mth.clamp((t - MEET) / (HURL - MEET), 0, 1), g = Mth.lerp(GenosFilm.smooth(u), 96, 142) * Mth.DEG_TO_RAD;
        double wide = 0.6 * GenosFilm.smooth(Mth.clamp((MEET + 8 - t) / 8, 0, 1)) , far = Mth.lerp(GenosFilm.smooth(Mth.clamp((t - SPIN) / 12, 0, 1)), 3.5, 5.0);
        Vec3 mid = k.his(t).add(w.scale(0.45 * (1 - u) + wide * 0.3)).add(0, 1.0, 0);
        return new Vec3[]{mid.add(w.scale(Math.cos(g) * far)).add(GenosBlazeFx.right(w).scale(side * Math.sin(g) * far)).add(0, 0.35 + 1.0 * u, 0), mid};
    }

    private static Vec3[] gone(Track k, Vec3 w, int side, float t) {
        double u = 1 - Math.exp(-0.14 * Math.max(0, t - HURL + 1));
        Vec3 o = k.his(t);
        return new Vec3[]{o.subtract(w.scale(3.6 + 1.2 * u)).add(GenosBlazeFx.right(w).scale(side * 2.4)).add(0, 1.9 + 0.5 * u, 0), o.lerp(k.its(t), 0.5).add(0, 1.0, 0)};
    }

    // ================================================================== what is seen
    static void play(ClientLevel level, GenosBlazeFx.Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position(), f = c.track.way(), back = f.scale(-1), rt = GenosBlazeFx.right(f);
        float k = GojoFx.near(a);
        if (t == 1) GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.5f, 1.3f);
        if (t == 3) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.5f, 1.4f);
        if (t == SHOT) {
            Vec3 p = o.add(f.scale(0.9)).add(0, 1.25, 0);
            GenosFx.bit(GenosFire.RING, p, 0.4f * k, 3.0f * k, 0, 8, 1).dir(f);
            GenosFx.blast(r, p, back, 0.9f * k);
            for (int i = 0; i < 6; i++) GenosFx.smoke(r, p.add(GojoFx.sph(r, 0.3)), back.scale(0.05), 0.5f * k, r.nextFloat() * 2, 18, 0.5f);
            GenosFx.dust(level, r, o, back, 12);
            Distortion.add(p, f, 0.5f * k, 3.0f * k, GojoFx.real(), 8, 0.8f);
            EffectsManager.shakeOnly(p, 0.6f, 5);
            GojoFx.sound(level, p, SoundEvents.PISTON_CONTRACT, 0.7f, 1.6f);
            GojoFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2f, 0.7f);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.4f, 1.6f);
        }
        if (t > SHOT && t < MEET) {
            Vec3 end = onArm(a, 1, 6, 25, 0);
            if (end != null) {
                GenosFx.sparks(r, end, back, 5, 0.24, 0.4, 0.10f);
                if (t % 2 == 0) GenosFx.smoke(r, end, back.scale(0.04), 0.42f, 0, 18, 0.45f);
                if (t % 3 == 0) GenosFx.bit(GenosFire.RING, end, 0.3f, 1.9f, 0, 7, 0.55f).dir(f);
            }
            if (t % 3 == 0 && t < OFF) GenosFx.steam(r, o.add(rt.scale(0.32)).add(0, 1.2, 0), new Vec3(0, 0.03, 0), 0.18f * k, 0, 14, 0.5f);
            if (t > GRIP && v != null) GenosFx.dust(level, r, v.position(), back, 4);
        }
        if (t == GRIP && v != null) {
            Vec3 p = throat(c.track, v, GRIP, 1);
            GenosFx.bit(GenosFire.RING, p, 0.4f, 2.8f, 0, 8, 1).dir(f);
            GenosFx.bit(GenosFire.GLOW, p, 2.4f, 1.6f, 0, 6, 0.8f);
            GenosFx.sparks(r, p, f, 24, 0.32, 0.8, 0.14f);
            Distortion.add(p, f, 0.5f, 3.0f, GojoFx.real(), 8, 0.8f);
            EffectsManager.shakeOnly(p, 0.6f, 5);
            GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
            GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.25f, 1.4f);
        }
        if (t == OFF) {
            Vec3 e = GenosFx.elbow(a, 1, o.add(0, 1, 0));
            GenosFx.blast(r, e, back, 1.5f * k);
            GenosFx.bit(GenosFire.RING, e, 0.3f * k, 2.4f * k, 0, 7, 0.8f).dir(f);
            GenosFx.bit(GenosFire.RING, o.add(0, 0.08, 0), 0.5f, 5.0f, 0, 8, 0.8f).dir(UP);
            for (int i = 0; i < 10; i++) GenosFx.bit(GenosFire.BLOOM, o.add(0, 0.5, 0), 0.4f, 1.3f + r.nextFloat(), r.nextFloat(), 9 + r.nextInt(5), 1).vel(back.scale(0.30 * r.nextDouble()).add(GojoFx.sph(r, 0.14)), 0.2f, 0);
            GenosFx.dust(level, r, o, back, 20);
            Distortion.add(o.add(0, 0.9, 0), f, 0.5f * k, 3.6f * k, GojoFx.real(), 8, 0.8f);
            EffectsManager.groundFractureDark(level, o, 1.5, false);
            EffectsManager.shakeOnly(o, 0.7f, 6);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.1f, 0.6f);
            GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 0.45f, 1.5f);
        }
        if (t > OFF && t < MEET) {
            for (int i = 0; i < 6; i++) GenosFx.bit(GenosFire.SPARK, o.add(rt.scale((r.nextDouble() - 0.5) * 1.4)).add(0, 0.3 + 1.3 * r.nextDouble(), 0).subtract(f.scale(0.3 + r.nextDouble())), 0.65f, 0.2f, r.nextFloat(), 6, 0.9f).wide(0.05f).vel(f.scale(-0.35), 0.1f, 0);
            Vec3 was = c.track.his(t - 1);
            for (int i = 0; i < 7; i++) GenosFx.bit(GenosFire.BLOOM, was.lerp(o, i / 7.0).add(GojoFx.sph(r, 0.25)).add(0, 0.7, 0).subtract(f.scale(0.6)), 0.5f, 0.9f + 0.6f * r.nextFloat(), r.nextFloat(), 8 + r.nextInt(5), 0.95f).vel(back.scale(0.05).add(0, 0.02, 0), 0.1f, 0);
            GenosFx.dust(level, r, o, back, 6);
        }
        if (t == MEET) {
            // on again: metal on metal
            Vec3 s = o.add(f.scale(0.45)).add(rt.scale(0.25)).add(0, 1.25, 0);
            GenosFx.bit(GenosFire.RING, s, 0.4f * k, 3.4f * k, 0, 8, 1).dir(f);
            GenosFx.bit(GenosFire.GLOW, s, 2.2f * k, 1.4f * k, 0, 6, 0.8f);
            GenosFx.sparks(r, s, UP.scale(0.4).add(rt.scale(0.6)), 26, 0.30, 1.0, 0.14f);
            for (int i = 0; i < 4; i++) GenosFx.steam(r, s, GojoFx.sph(r, 0.10), 0.3f * k, r.nextFloat() * 2, 16, 0.6f);
            GenosFx.dust(level, r, o, f, 14);
            Distortion.add(s, f, 0.4f * k, 3.2f * k, GojoFx.real(), 8, 0.8f);
            EffectsManager.shakeOnly(s, 0.7f, 6);
            GojoFx.sound(level, s, SoundEvents.ANVIL_LAND, 0.45f, 1.5f);
            GojoFx.sound(level, s, SoundEvents.PISTON_CONTRACT, 0.8f, 1.3f);
        }
        if (t == SPIN - 3) GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.5f, 0.8f);
        if (t > SPIN && t <= HURL) spin(level, c, r, o, t);
        if (t == HURL) let(level, r, o, f, k);
        if (t > HURL && t < HURL + 12 && v != null) {
            // it smokes as it flies
            Vec3 p = v.position().add(0, 0.9, 0);
            GenosFx.smoke(r, p, UP.scale(0.02), 0.8f, 0, 24, 0.55f);
            GenosFx.sparks(r, p, back, 4, 0.12, 0.8, 0.10f);
        }
        if (t == DOWN && v != null) GenosFx.thrown(v.getId());
        if (t > HURL + 6 && t < HURL + 26) for (int s = 0; s < 2; s++) if ((t + s) % 2 == 0) GenosFx.steam(r, GenosFx.fist(a, s, o.add(0, 1, 0)), UP.scale(0.05), 0.3f * k, 0, 18, 0.7f);
    }

    /** How hard he turns, 0..1. */
    private static float fast(float t) {
        return Mth.clamp((t - SPIN) / (HURL - SPIN) * 1.5f, 0, 1);
    }

    /** What he throws off while he turns; the rings of fire: draw(). */
    private static void spin(ClientLevel level, GenosBlazeFx.Run c, RandomSource r, Vec3 o, int t) {
        float u = fast(t);
        for (int i = 0; i < 3 + 7 * u; i++) {
            double g = r.nextDouble() * Math.PI * 2;
            Vec3 out = new Vec3(Math.cos(g), 0.08 + 0.3 * r.nextDouble(), Math.sin(g));
            GenosFx.bit(GenosFire.SPARK, o.add(out.scale(1.2)).add(0, 0.1, 0), 0.18f + 0.16f * r.nextFloat(), 0.08f, r.nextFloat(), 9 + r.nextInt(7), 1).wide(0.06f).vel(out.scale(0.14 + 0.14 * u).add(new Vec3(out.z, 0, -out.x).scale(0.22 * u)), 0.10f, 0.012f);
        }
        // flames licking up round his feet, laid over by the turn
        for (int i = 0; i < 1 + 3 * u; i++) {
            double g = r.nextDouble() * Math.PI * 2, d = 0.9 + 1.3 * r.nextDouble();
            Vec3 out = new Vec3(Math.cos(g), 0, Math.sin(g)), go = new Vec3(out.z, 0.22, -out.x).normalize();
            GenosFx.bit(GenosFire.FLAME, o.add(out.scale(d)).add(0, 0.12, 0), 0.7f, 1.5f + 0.9f * u, r.nextFloat() * 0.5f, 5 + r.nextInt(3), 0.85f).dir(go).wide(0.24f).vel(go.scale(0.16 + 0.12 * u), 0.05f, 0);
        }
        if (t % 2 == 0) {
            GenosFx.bit(GenosFire.RING, o.add(0, 0.07, 0), 1.0f, 3.2f + 2.2f * u, 0, 8, 0.3f + 0.3f * u).dir(UP);
            GenosFx.dust(level, r, o, dir(c, t), 3 + (int) (4 * u));
            GenosFx.bit(GenosFire.HAZE, o.add(0, 0.4, 0).add(GojoFx.sph(r, 0.4)), 2.2f, 3.6f, r.nextFloat(), 13, 0.42f * u);
        }
        GenosFx.bit(GenosFire.GLOW, o.add(0, 0.06, 0), 4.0f + 2 * u, 3.4f, 0, 4, 0.25f + 0.4f * u).dir(UP);
        // (once a turn)
        if ((int) (turned(t) / 360) != (int) (turned(t - 1) / 360)) {
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f + 0.4f * u);
            GojoFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.6f, 0.8f + 0.3f * u);
        }
        if (t == SPIN + 1) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.7f, 0.7f);
        EffectsManager.rumble(0.22f * u);
    }

    /** Let go: the fire he has wound up goes with it (the user's video: a burst that fills the picture). */
    private static void let(ClientLevel level, RandomSource r, Vec3 o, Vec3 f, float k) {
        // (never through a wall right in front of him)
        Vec3 up = o.add(0, 1.1, 0);
        double free = 7 * GenosFilm.room(new Vec3[]{up.add(f.scale(7)), up}), go = Mth.clamp((free - 0.8) / 6, 0.05, 1);
        Vec3 p = up.add(f.scale(Math.min(1.9, Math.max(0.2, free - 0.9))));
        GenosFx.bit(GenosFire.GLOW, p, 11f * k, 8f * k, 0, 8, 1);
        for (int i = 0; i < 2; i++) GenosFx.bit(GenosFire.DOME, p, 1.2f, 6f + 3 * i, 1.4f * i, 9 + i, 0.8f - 0.2f * i);
        for (int i = 0; i < 2; i++) GenosFx.bit(GenosFire.ARC, p.add(f.scale(2.2 * i * go)), 1.2f, 5.0f + 2 * i, 0.8f * i, 13 - i, 1 - 0.15f * i).dir(f);
        GenosFx.bit(GenosFire.ARC, o.add(f).add(0, 0.09, 0), 2f, 9f, 0, 16, 0.9f).dir(UP);
        for (int i = 0; i < 34; i++) {
            Vec3 out = GojoFx.sph(r, 0.30).add(f.scale(0.75 * go * Math.pow(r.nextDouble(), 0.7))).add(0, 0.12 * r.nextDouble(), 0);
            GenosFx.bit(GenosFire.BLOOM, p.subtract(f.scale(0.4)), 0.6f, 1.5f + 1.4f * r.nextFloat(), r.nextFloat() * 0.8f, 13 + r.nextInt(9), 1).vel(out, 0.24f, -0.003f);
        }
        GenosFx.sparks(r, p, f.scale(1.4).add(0, 0.3, 0), 50, 0.7, 0.6, 0.2f);
        for (int i = 0; i < 8; i++) GenosFx.smoke(r, p.add(GojoFx.sph(r, 0.9)), f.scale(0.08).add(0, 0.04, 0), 1.2f, 4 + r.nextFloat() * 5, 28, 0.5f);
        GojoFx.stones(level, o.add(f), 16, 0.3);
        GenosFx.dust(level, r, o, f, 24);
        Distortion.add(p, f, 0.8f, 6.5f, GojoFx.real(), 11, 1f);
        EffectsManager.groundFractureDark(level, o.add(f.scale(0.4)), 2.2, false);
        EffectsManager.shakeOnly(p, 1.6f, 12);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.4f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.5f);
        GojoFx.sound(level, p, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.8f, 1.0f);
        GojoFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 1.2f, 0.6f);
    }

    /** Which way the one he swings is then (world, flat). */
    private static Vec3 dir(GenosBlazeFx.Run c, float t) {
        return Vec3.directionFromRotation(0, c.track.hisYaw(0) - turned(t));
    }

    /** One band of fire on its way round him, 'behind' ticks after the one he swings, 'out' from him; the last 'last' ticks of it. */
    private static void ring(GenosBlazeFx.Run c, Vec3 cam, float now, double turn, double out, double high, float wide, float last, int kind, float seed, float strength, double tilt) {
        float from = Math.max(SPIN, now - last), to = Math.min(now, HURL + 0.4f);
        if (to - from < 0.3f) return;
        int n = (int) Math.ceil((to - from) / 0.16f);
        Vec3[] p = new Vec3[n + 1];
        double cs = Math.cos(turn), sn = Math.sin(turn);
        for (int i = 0; i <= n; i++) {
            float t = Mth.lerp(i / (float) n, from, to);
            Vec3 h = dir(c, t);
            h = new Vec3(h.x * cs - h.z * sn, 0, h.x * sn + h.z * cs);
            p[i] = c.track.his(t).add(h.scale(out)).add(0, high + tilt * h.x, 0);
        }
        GenosBlazeFx.strip(p, cam, now, from, to, last, wide, kind, seed, strength);
    }

    /** Inside GenosFire's batch (GenosBlazeFx.draw). */
    static void draw(GenosBlazeFx.Run c, LivingEntity a, Vec3 cam, float t, float partial) {
        // the fire behind him on his way there
        if (t > OFF + 0.3f && t < MEET + 7) {
            float to = Math.min(t, MEET);
            Vec3 rt = GenosBlazeFx.right(c.track.way());
            for (int s = -1; s <= 1; s++) {
                Vec3[] p = new Vec3[25];
                for (int i = 0; i < p.length; i++) p[i] = c.track.his(Mth.lerp(i / 24f, OFF, to)).add(rt.scale(0.42 * s)).add(0, s == 0 ? 0.5 : 0.95, 0).add(0, 0.10 * Math.sin(i * 0.9 + s * 2 + t * 0.8), 0).subtract(c.track.way().scale(0.3));
                GenosBlazeFx.strip(p, cam, t, OFF, to, 6.5f, s == 0 ? 0.42f : 0.22f, GenosFire.TRAIL, 0.3f + 0.2f * s, 0.9f, true);
            }
        }
        if (t <= SPIN || t > HURL + 6) return;
        float u = fast(t), s = (0.35f + 0.65f * u) * Mth.clamp((HURL + 5 - t) / 5, 0, 1);
        // the rings round his feet, wider and wider, and the light the one he swings draws after it
        for (int i = 0; i < 4; i++) {
            double out = 1.15 + 0.42 * i + 0.35 * u, turn = i * 1.9;
            ring(c, cam, t - 0.2f * i, turn, out, 0.14 + 0.13 * i, 0.16f + 0.07f * u, 4.2f, GenosFire.TRAIL, 0.15f + 0.2f * i, s, 0.05 * (i % 2 == 0 ? 1 : -1));
            ring(c, cam, t - 0.1f * i, turn + 0.9, out + 0.15, 0.12 + 0.16 * i, 0.055f, 3.6f, GenosFire.RIBBON, 0.1f + 0.2f * i, s, 0.08 * (i % 2 == 0 ? -1 : 1));
        }
        ring(c, cam, t - 0.4f, 0, 2.3, 1.15, 0.05f, 2.2f, GenosFire.WHITE, 0.4f, 0.6f * s, 0);
        ring(c, cam, t - 0.4f, 0, 2.0, 0.85, 0.16f, 2.4f, GenosFire.TRAIL, 0.6f, 0.6f * s, 0);
    }
}
