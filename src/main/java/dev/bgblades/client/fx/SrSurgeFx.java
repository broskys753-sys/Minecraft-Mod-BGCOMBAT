package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static dev.bgblades.combat.SrAfterSystem.*;

/**
 * 0.143: the energy of what comes after Seiran's Z (SrAfterFx), after the user's "Video Project 29": the blue that charges on
 * his right fist, the flame left along his forearm, and behind the target a thin straight line of light with a torn sheet like
 * water beside it. Everything is worked out in the shader sr_surge for the moment of the frame, and hangs on the drawn arm.
 */
final class SrSurgeFx {
    private static final int CHARGE = 0, SLEEVE = 1, LINE = 2, SHEET = 3, FLECK = 4, LIGHT = 5, CURTAIN = 6;
    /** From the fist in his belly to behind his back. */
    private static final double BACK = 0.75;
    /** How long the line and the sheet behind the target are there, from the blow on. */
    private static final float LINE_LIFE = 14f, SHEET_LIFE = 13f;
    /** {tick, half the size of the charge}: grows till it fills the picture, small again as the arm comes round. */
    private static final float[][] SIZE = {{0, 0.12f}, {2, 0.42f}, {5, 0.72f}, {8, 0.92f}, {10.5f, 1.25f}, {11.6f, 1.30f}, {11.8f, 0.55f}, {13, 0.60f}, {13.5f, 0.55f}, {15, 0.24f}, {22, 0.17f}, {26, 0.10f}};

    /** Beside the line: {how far below it, how far along, length, how much it opens, ticks after the blow, how long}. */
    private static final float[][] RAYS = {{-0.30f, 0.02f, 0.75f, -0.55f, 0, 8}, {0.32f, 0.02f, 0.95f, 0.75f, 0.5f, 9}, {-0.15f, 0.10f, 1.05f, -1.25f, 1, 8}, {0.55f, 0.05f, 0.80f, 1.55f, 1.5f, 8},
            {0.18f, 0.15f, 1.10f, 0.35f, 3, 9}, {-0.42f, 0.12f, 0.90f, -0.35f, 4, 8}, {0.70f, 0.10f, 0.95f, 1.10f, 5, 8}};

    private static final class Fleck {
        Vec3 at, was, vel;
        final float seed, size;
        final int life;
        int age;

        Fleck(Vec3 at, Vec3 vel, float seed, float size, int life) {
            this.at = was = at;
            this.vel = vel;
            this.seed = seed;
            this.size = size;
            this.life = life;
        }
    }

    private static final List<Fleck> FLECKS = new ArrayList<>();
    private static ShaderInstance shader;
    private static boolean broken;

    private SrSurgeFx() {}

    static void clear() {
        FLECKS.clear();
    }

    static boolean any() {
        return !FLECKS.isEmpty();
    }

    static void tick() {
        FLECKS.removeIf(q -> ++q.age >= q.life);
        for (Fleck q : FLECKS) {
            q.was = q.at;
            q.at = q.at.add(q.vel);
            q.vel = q.vel.scale(0.90).add(0, 0.002, 0);
        }
    }

    /** Small pale flakes, from p outward. */
    static void flecks(RandomSource r, Vec3 p, double wide, double speed, int n) {
        for (int i = 0; i < n; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.8 + 0.2, r.nextGaussian());
            FLECKS.add(new Fleck(p.add(d.scale(wide)), d.scale(speed), r.nextFloat(), 0.008f + 0.015f * r.nextFloat(), 8 + r.nextInt(12)));
        }
    }

    // ================================================================== drawing
    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_surge"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] surge shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    static BufferBuilder begin() {
        if (!ready()) return null;
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        return out;
    }

    static void flush(BufferBuilder out, float time) {
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Ult").set(time % 4096f, 0f, 0f, 0f);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    /** What is behind the target: belly = where the fist is in, fwd = the way he struck. t = tick of the move. */
    static void behind(BufferBuilder out, PoseStack.Pose ps, Vec3 cam, Vec3 belly, Vec3 fwd, float t, float seed) {
        float l = (t - HIT) / LINE_LIFE, s = (t - HIT) / SHEET_LIFE;
        if (l < 0 || l >= 1) return;
        // straight, from his back outward and up (the user: straight, and only behind the target)
        Vec3 a = belly.add(fwd.scale(BACK)).add(0, 0.25, 0).subtract(cam), b = belly.add(fwd.scale(BACK + 4.0)).add(0, 3.25, 0).subtract(cam), way = b.subtract(a);
        Vec3 q = way.cross(a);
        // (turned to the eye, always towards the ground side of it)
        q = q.lengthSqr() < 1e-6 ? new Vec3(0, -1, 0) : q.normalize();
        if (q.y > 0) q = q.scale(-1);
        // one who has it before his eyes sees through it
        double far = a.add(way.scale(Mth.clamp(-a.dot(way) / way.lengthSqr(), 0, 1))).length();
        float clear = (float) Mth.clamp((far - 0.6) / 2.2, 0.12, 1);
        int n = 24;
        Vec3[] p = new Vec3[n + 1], out_ = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            p[i] = a.add(way.scale(i / (double) n));
            out_[i] = q;
        }
        if (s < 1) {
            // light standing up behind the back like a curtain, two of them one behind the other
            for (int i = 0; i < 2; i++) {
                Vec3 m = belly.add(fwd.scale(BACK + 1.3 + 1.7 * i)).add(0, -0.75, 0).subtract(cam), x = new Vec3(m.z, 0, -m.x);
                x = (x.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : x.normalize()).scale(1.9 + 0.8 * i);
                Vec3 top = new Vec3(0, 6.2 + 1.2 * i, 0).add(fwd.scale(1.6));
                quad(out, ps, m.subtract(x), m.subtract(x.scale(1.25)).add(top), m.add(x.scale(1.25)).add(top), m.add(x), 0, 1, (seed + 0.37f * i) % 1f, Mth.clamp(s * 1.05f - 0.06f * i, 0f, 1f), CURTAIN, clear * (0.95f - 0.25f * i));
            }
            // a wide one farther out, then the sheet hangs from the line; a second one, paler, stands above
            Vec3[] o = new Vec3[n + 1];
            for (int i = 0; i <= n; i++) o[i] = p[i].add(way.scale(0.10 + 0.45 * i / n)).add(0, -0.35 - 0.9 * i / n, 0);
            strip(out, ps, o, out_, 0, n, 0, 4.6, (seed + 0.53f) % 1f, Mth.clamp(s * 0.95f, 0f, 1f), SHEET, 0.75f * clear);
            strip(out, ps, p, out_, 0, n, 0, 4.2, seed, s, SHEET, clear);
            strip(out, ps, p, out_, 3, n, 0.05, -3.0, seed * 0.6f + 0.2f, Math.min(1, s * 1.1f), SHEET, 0.45f * clear);
        }
        // thin straight rays beside the line, one after the other, all from behind the back
        for (int i = 0; i < RAYS.length; i++) {
            float[] y = RAYS[i];
            float k = (t - HIT - y[4]) / y[5];
            if (k <= 0 || k >= 1) continue;
            Vec3 from = a.add(q.scale(y[0])).add(way.scale(y[1])), to = from.add(way.scale(y[2])).add(q.scale(y[3])), w = to.subtract(from).cross(from);
            if (w.lengthSqr() < 1e-8) continue;
            w = w.normalize().scale(0.13);
            quad(out, ps, from.subtract(w), from.add(w), to.add(w), to.subtract(w), 0, 1, (seed + 0.17f * i) % 1f, k, LINE, 0.9f * clear);
        }
        strip(out, ps, p, out_, 0, n, -0.40, 0.40, seed, l, LINE, clear);
    }

    /** Along the points from i0 to i1, from 'lo' to 'hi' blocks to the side of them. */
    private static void strip(BufferBuilder out, PoseStack.Pose ps, Vec3[] p, Vec3[] side, int i0, int i1, double lo, double hi, float seed, float l, int kind, float force) {
        for (int i = i0; i < i1; i++) {
            float u0 = (i - i0) / (float) (i1 - i0), u1 = (i + 1 - i0) / (float) (i1 - i0);
            quad(out, ps, p[i].add(side[i].scale(lo)), p[i].add(side[i].scale(hi)), p[i + 1].add(side[i + 1].scale(hi)), p[i + 1].add(side[i + 1].scale(lo)), u0, u1, seed, l, kind, force);
        }
    }

    /** What is on his arm. k = smaller for his own eyes. */
    static void arm(BufferBuilder out, PoseStack.Pose ps, Camera camera, LivingEntity a, float t, float partial, float k) {
        if (t >= THROW) return;
        Vec3 cam = camera.getPosition(), fist = SeiranFx.limb(a, 1, partial), elbow = SeiranFx.limb(a, 0, partial);
        if (fist == null || elbow == null) return;
        Vec3 along = fist.subtract(elbow);
        if (along.lengthSqr() < 1e-4) return;
        along = along.normalize();
        float seed = (a.getId() * 37 & 255) / 255f, size = size(t) * k;
        Vec3 m = fist.add(along.scale(0.10)).subtract(cam);
        // its light on the arm, the face and the ground near it
        card(out, ps, camera, near(m, 0.45), size * 2.3f, seed, 0, LIGHT, t < HIT ? 0.85f : 0.5f);
        float grip = Mth.clamp((t - 2) / 5f, 0f, 1f), l = t < HIT ? 0.25f : 0.85f * (t - HIT) / (THROW - HIT);
        if (grip > 0) {
            double over = t < HIT ? 0.22 : 0.05;
            Vec3 from = near(elbow.subtract(along.scale(0.05 + 0.15 * grip)).subtract(cam), over), to = near(fist.add(along.scale(0.22)).subtract(cam), over);
            Vec3 w = to.subtract(from).cross(to);
            if (w.lengthSqr() > 1e-8) {
                w = w.normalize().scale((t < HIT ? 0.50 : 0.34) * k);
                quad(out, ps, from.subtract(w), from.add(w), to.add(w), to.subtract(w), 0, 1, seed, l, SLEEVE, grip);
            }
        }
        // (a little towards the eye: the hand itself is lost in the white)
        card(out, ps, camera, near(m, 0.30), size, seed, 0, CHARGE, Math.min(1f, t < HIT ? 0.3f + t : (THROW - t) / 4f));
    }

    static void flecks(BufferBuilder out, PoseStack.Pose ps, Camera camera, float partial) {
        for (Fleck q : FLECKS) card(out, ps, camera, q.was.lerp(q.at, partial).subtract(camera.getPosition()), q.size, q.seed, (q.age + partial) / q.life, FLECK, 1f);
    }

    /** The same place in the picture, 'by' blocks closer to the eye (sizes are not made up for: it is little). */
    private static Vec3 near(Vec3 p, double by) {
        double d = p.length();
        return d < 1e-3 ? p : p.scale(Math.max(d - by, d * 0.6) / d);
    }

    private static float size(float t) {
        for (int i = 1; i < SIZE.length; i++) if (t < SIZE[i][0]) {
            float u = Mth.clamp((t - SIZE[i - 1][0]) / (SIZE[i][0] - SIZE[i - 1][0]), 0f, 1f);
            return Mth.lerp(u * u * (3 - 2 * u), SIZE[i - 1][1], SIZE[i][1]);
        }
        return SIZE[SIZE.length - 1][1];
    }

    private static void card(BufferBuilder out, PoseStack.Pose ps, Camera camera, Vec3 m, float half, float seed, float l, int kind, float force) {
        Vec3 x = new Vec3(camera.getLeftVector()).scale(-half), y = new Vec3(camera.getUpVector()).scale(half);
        quad(out, ps, m.subtract(x).subtract(y), m.subtract(x).add(y), m.add(x).add(y), m.add(x).subtract(y), 0, 1, seed, l, kind, force);
    }

    /** a (u0, v 0), b (u0, v 1), c (u1, v 1), d (u1, v 0). */
    private static void quad(BufferBuilder out, PoseStack.Pose ps, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float seed, float l, int kind, float force) {
        vertex(out, ps, a, u0, 0, seed, l, kind, force);
        vertex(out, ps, b, u0, 1, seed, l, kind, force);
        vertex(out, ps, c, u1, 1, seed, l, kind, force);
        vertex(out, ps, d, u1, 0, seed, l, kind, force);
    }

    private static void vertex(BufferBuilder out, PoseStack.Pose ps, Vec3 p, float u, float v, float seed, float l, int kind, float force) {
        out.vertex(ps.pose(), (float) p.x, (float) p.y, (float) p.z).uv(u, v)
                .color(seed, Mth.clamp(l, 0f, 1f), kind / 16f, Mth.clamp(force, 0f, 1f)).endVertex();
    }
}
