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
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.75: Seiran's blue fire, after the user's three pictures: crescents of flame that stream, tear and burn away, flames come
 * loose from them, jets, the star of a blow, rings of fire. It draws the pieces of SrComboFx (so every move has it); the fire
 * itself is made in the shader core/sr_flame. All of it goes out in one batch.
 */
final class SrFlame {
    static final int STROKE = 0, THREAD = 1, VEIL = 2, TUFT = 3, JET = 4, STAR = 5, HOOP = 6, SPARK = 7;
    /** 0.76 (SrAirFx). */
    static final int ORB = 8, WAKE = 9, RING = 10, COLUMN = 11, SHELL = 12, DROP = 13, AURA = 14, GALE = 15;
    /** Ticks a stroke goes on burning after its life. */
    static final float EMBER = 6.5f;

    private static ShaderInstance shader;
    private static boolean broken;
    private static BufferBuilder out;
    private static PoseStack.Pose pose;

    /** A flame come loose: it rises and drifts on, pointing where it goes. */
    private record Tuft(Vec3 pos, Vec3 vel, float size, float seed, float born, float life, boolean hot, boolean red) {}

    /** 0.77: while the ultimate of the one it belongs to runs his fire has a red outline. 'hot' = for the pieces made now (each
     *  keeps it), 'lit' = for the one drawn now. */
    static boolean hot, lit;
    /** 0.79: the same two for fire that is red all through (the spheres of the ultimate). */
    static boolean red, redLit;

    private static final List<Tuft> TUFTS = new ArrayList<>();

    private SrFlame() {}

    /** The shader, loaded the first time it is needed; without it the old pictures are drawn. */
    static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_flame"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] flame shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    static boolean idle() {
        return TUFTS.isEmpty();
    }

    static void clear() {
        TUFTS.clear();
    }

    static void tuft(Vec3 p, Vec3 vel, float size, float delay, float life, RandomSource r) {
        if (TUFTS.size() < 400) TUFTS.add(new Tuft(p, vel, size, r.nextFloat(), SrComboFx.now() + delay, life, hot, red));
    }

    /** n flames thrown from p along dir. */
    static void tufts(RandomSource r, Vec3 p, Vec3 dir, int n, float size) {
        for (int i = 0; i < n; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).scale(0.6).add(dir.normalize().scale(0.7));
            d = d.normalize();
            tuft(p.add(d.scale(size * (0.3 + 0.6 * r.nextDouble()))), d.scale(0.06 + 0.14 * r.nextDouble()), size * (0.35f + 0.5f * r.nextFloat()), 0.6f + 2f * r.nextFloat(), 6 + r.nextInt(7), r);
        }
    }

    /** The flames a stroke leaves along its way. */
    static void shed(SrComboFx.Arc a, RandomSource r) {
        boolean was = hot;
        hot = a.hot();
        int n = Mth.clamp((int) (Math.abs(a.sweep()) * a.r0() * 1.9f), 4, 14);
        for (int i = 0; i < n; i++) {
            float s = 0.15f + 0.85f * r.nextFloat();
            double th = a.a0() + a.sweep() * s;
            Vec3 o = a.x().scale(Math.cos(th)).add(a.y().scale(Math.sin(th))), run = a.y().scale(Math.cos(th)).subtract(a.x().scale(Math.sin(th))).scale(Math.signum(a.sweep()));
            Vec3 p = a.c().add(o.scale(a.r0() + a.width() * (r.nextFloat() - 0.35f)));
            tuft(p, run.scale(0.05 + 0.08 * r.nextDouble()).add(o.scale(0.05 * r.nextDouble())).add(0, 0.03, 0), (0.28f + 0.42f * r.nextFloat()) * (0.6f + 0.5f * a.width()),
                    (a.born() - SrComboFx.now()) + 1.5f * s + 2.2f * r.nextFloat(), 6 + r.nextInt(7), r);
        }
        hot = was;
    }

    // ================================================================== drawing
    static void begin(PoseStack.Pose ps) {
        pose = ps;
        lit = redLit = false;
        out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    static void end(float time) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        shader.safeGetUniform("Ult").set(time % 4096f, 0f, 0f, 0f);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        out = null;
    }

    private static void v(Vec3 p, float u, float v, int n, float seed, float k, int kind, float al) {
        out.vertex(pose.pose(), (float) p.x, (float) p.y, (float) p.z).uv(u, v + 0.5f + 2 * n).color(seed, Mth.clamp(k, 0f, 1f), (kind + (redLit ? 0.65f : lit ? 0.5f : 0f)) / 16f, Mth.clamp(al, 0f, 1f)).endVertex();
    }

    private static void quad(Vec3 a0, Vec3 b0, Vec3 a1, Vec3 b1, float u0, float u1, int n, float seed, float k, int kind, float al) {
        v(a0, u0, 0f, n, seed, k, kind, al);
        v(b0, u0, 1f, n, seed, k, kind, al);
        v(b1, u1, 1f, n, seed, k, kind, al);
        v(a1, u1, 0f, n, seed, k, kind, al);
    }

    static float seed(Vec3 p) {
        return (p.hashCode() >>> 3 & 255) / 255f;
    }

    /** A stroke of SrComboFx: head = how far it has run. Its width is turned part of the way to the eye, so that no part is seen on edge. */
    static void arc(Vec3 cam, SrComboFx.Arc a, float k, float grow, float head, float widen, float in, int kind, float al) {
        if (al <= 0.01f || head <= 0.01f) return;
        Vec3 n = a.x().cross(a.y()).normalize();
        if (n.y < 0) n = n.scale(-1);
        float rad = a.r0() + (a.r1() - a.r0()) * Math.min(1.5f, grow) - in, half = a.width() * widen * 0.5f;
        double cl = Math.cos(a.lean()), sl = Math.sin(a.lean());
        int seg = 44, len = Math.max(8, (int) (Math.abs(a.sweep()) * head * rad / (half * 2) * 8));
        float seed = (Float.floatToIntBits(a.a0() + a.born() * 0.37f + rad) >>> 5 & 255) / 255f;
        Vec3 pi = null, po = null, was = null;
        for (int i = 0; i <= seg; i++) {
            float s = head * i / seg;
            double th = a.a0() + a.sweep() * s;
            Vec3 o = a.x().scale(Math.cos(th)).add(a.y().scale(Math.sin(th))), run = a.y().scale(Math.cos(th)).subtract(a.x().scale(Math.sin(th)));
            Vec3 mid = a.c().add(o.scale(rad)).subtract(cam), w = o.scale(cl).add(n.scale(sl)), f = run.cross(mid.normalize());
            if (f.dot(was == null || f.lengthSqr() < 0.03 ? w : was) < 0) f = f.scale(-1);
            was = f;
            w = w.add(f.scale(0.9));
            w = w.lengthSqr() < 0.05 ? o.scale(half) : w.normalize().scale(half);
            Vec3 a1 = mid.subtract(w), b1 = mid.add(w);
            if (pi != null) quad(pi, po, a1, b1, (i - 1f) / seg, (float) i / seg, len, seed, k, kind, al);
            pi = a1;
            po = b1;
        }
    }

    /** A piece facing the eye; rot in radians. */
    static void sprite(Vec3 cam, Vec3 pos, float size, float rot, float k, int kind, float al, float near) {
        Vec3 q = pos.subtract(cam), view = q.normalize();
        Vec3 ax = Math.abs(view.y) < 0.95 ? view.cross(new Vec3(0, 1, 0)).normalize() : view.cross(new Vec3(1, 0, 0)).normalize(), ay = ax.cross(view).normalize();
        double cs = Math.cos(rot) * size * 0.5, sn = Math.sin(rot) * size * 0.5;
        flat(q.subtract(view.scale(Math.min(near, q.length() * 0.3))), ax.scale(cs).add(ay.scale(sn)), ay.scale(cs).subtract(ax.scale(sn)), seed(pos), k, kind, al);
    }

    /** A sphere flying along f: turned so that its eye is on the side it goes to, as far off its middle as it is seen to be. */
    static void ball(Vec3 cam, Vec3 pos, Vec3 f, float size, float seed, float al) {
        Vec3 q = pos.subtract(cam), view = q.normalize(), x = f.subtract(view.scale(f.dot(view)));
        double ahead = x.length();
        x = ahead < 0.02 ? view.cross(new Vec3(0.1, 1, 0.1)).normalize() : x.normalize();
        Vec3 ux = x.scale(size * 0.5), uy = view.cross(x).normalize().scale(size * 0.5);
        quad(q.subtract(ux).subtract(uy), q.subtract(ux).add(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), 0f, 1f, (int) Math.round(Math.min(1, ahead) * 8), seed, 0f, ORB, al);
    }

    /** A piece in a plane of its own (half sides ux, uy), already relative to the eye. */
    static void flat(Vec3 q, Vec3 ux, Vec3 uy, float seed, float k, int kind, float al) {
        quad(q.subtract(ux).subtract(uy), q.subtract(ux).add(uy), q.add(ux).subtract(uy), q.add(ux).add(uy), 0f, 1f, 0, seed, k, kind, al);
    }

    /** Along a..b, turned to the eye; u runs from a to b. */
    static void beam(Vec3 cam, Vec3 a, Vec3 b, float width, float k, int kind, float seed, float al) {
        Vec3 p = a.subtract(cam), q = b.subtract(cam), side = b.subtract(a).cross(p.add(q));
        if (side.lengthSqr() < 1e-6) return;
        side = side.normalize().scale(width * 0.5);
        quad(p.subtract(side), p.add(side), q.subtract(side), q.add(side), 0f, 1f, Math.max(8, (int) (b.distanceTo(a) / width * 8)), seed, k, kind, al);
    }

    /** Standing on 'root' along dir, turned to the eye. */
    static void jet(Vec3 cam, Vec3 root, Vec3 dir, float len, float width, float k, int kind, float seed, float al) {
        Vec3 q = root.subtract(cam), side = dir.cross(q.normalize());
        if (side.lengthSqr() < 0.02) side = dir.cross(new Vec3(0, 1, 0.1));
        flat(q.add(dir.scale(len * 0.5)), side.normalize().scale(width * 0.5), dir.scale(len * 0.5), seed, k, kind, al);
    }

    static void loose(Vec3 cam, float time) {
        TUFTS.removeIf(x -> time - x.born > x.life || x.born - time > 40);
        for (Tuft x : TUFTS) {
            float age = time - x.born;
            if (age < 0) continue;
            lit = x.hot;
            redLit = x.red;
            float k = age / x.life, run = age * (1f - 0.4f * k), size = x.size * (0.7f + 0.6f * Math.min(1f, k * 3f));
            Vec3 p = x.pos.add(x.vel.scale(run)).add(0, 0.006 * age * age * 0.5, 0), d = x.vel.add(0, 0.05, 0);
            d = d.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : d.normalize();
            jet(cam, p.subtract(d.scale(size * 0.5)), d, size * 1.35f, size, k, TUFT, x.seed, 1f);
        }
        redLit = false;
    }
}
