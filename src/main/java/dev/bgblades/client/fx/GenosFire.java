package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** 0.223: the fire, the sparks and the smoke of Genos' thrusters: one shader (shaders/core/ge_fire, its kinds are listed there), one batch. What burns when: GenosFx. */
final class GenosFire {
    static final int GLOW = 0, JET = 2, BURST = 3, SMOKE = 4, SPARK = 5, RING = 6, TRAIL = 7, STEAM = 8, WHITE = 9, BALL = 10, HOOP = 11, ORB = 12, SCAR = 13, STREAM = 14, FLAME = 15, HAZE = 16, RIBBON = 17, BLOOM = 18, ARC = 19, DOME = 20, BOLT = 21, SHAFT = 22, CRACK = 23, VOLT = 24, LAVA = 25, SOOT = 26, MIST = 27, STAR = 29, HALO = 30, TONGUE = 31;
    /** 0.240: the second meaning of a kind (32 more: a quarter of a step in the colour): a spike of plasma on the wall of the beam, amber lightning, a strand round it, fire turning on a wall, a wave of fire running out on it. */
    static final int SPIKE = 32 + 31, AMBER = 32 + 21, STRAND = 32 + 28, WHEEL = 32 + 29, WAVE = 32 + 30;
    /** 0.243, the second of his ultimate: wind winding over the ground; a flat flash (k 0 white and blue, 1 yellow); the great arch of light; a ring of white air; the ground on fire, in rays; its cracks aglow; a glint, blue-white. */
    static final int SWIRL = 32 + 8, BAND = 32 + 17, ARCH = 32 + 19, GUST = 32 + 20, FLOOR = 32 + 23, SEAMS = 32 + 25, GLINT = 32;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** One thing left to itself. s0 -> s1 = its size (JET, SPARK: its length); dir = which way it points (JET), or across what it lies (RING); null = turned to whoever looks. */
    static final class Bit {
        int kind;
        Vec3 pos, vel = Vec3.ZERO, dir;
        float s0, s1, wide = 1, seed, born, life, strength = 1, fall, drag;

        Bit wide(float w) {
            wide = w;
            return this;
        }

        Bit dir(Vec3 d) {
            dir = d.normalize();
            return this;
        }

        Bit vel(Vec3 v, float drag, float fall) {
            vel = v;
            this.drag = drag;
            this.fall = fall;
            return this;
        }

        /** Slowed by the air, pulled down (or, smoke, drawn up). */
        Vec3 at(float age) {
            double run = drag > 0 ? (1 - Math.exp(-drag * age)) / drag : age;
            return pos.add(vel.scale(run)).add(0, -0.5 * fall * age * age, 0);
        }

        Vec3 way(float age) {
            return vel.scale(Math.exp(-drag * age)).add(0, -fall * age, 0);
        }
    }

    private static final List<Bit> BITS = new ArrayList<>();
    private static ShaderInstance shader;
    private static boolean broken;
    private static BufferBuilder out;
    private static Matrix4f m;
    private static Vec3 cam;

    private GenosFire() {}

    static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "ge_fire"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] Genos' fire shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    static Bit add(int kind, Vec3 pos, float s0, float s1, float born, float life, float strength) {
        Bit b = new Bit();
        b.kind = kind;
        b.pos = pos;
        b.s0 = s0;
        b.s1 = s1;
        b.born = born;
        b.life = life;
        b.strength = strength;
        b.seed = (float) Math.random();
        if (BITS.size() < 1300) BITS.add(b);
        return b;
    }

    static boolean idle() {
        return BITS.isEmpty();
    }

    static int count() {
        return BITS.size();
    }

    static void clear() {
        BITS.clear();
    }

    // ================================================================== drawing
    static void begin(Matrix4f pose, Vec3 camera) {
        m = pose;
        cam = camera;
        out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    /** All that was left to itself: the smoke behind, the fire over it. */
    static void bits(float time) {
        BITS.removeIf(b -> time - b.born > b.life || b.born - time > 40);
        for (int pass = 0; pass < 2; pass++) for (Bit b : BITS) {
            float age = time - b.born, k = age / b.life;
            if (age < 0 || (b.kind == SMOKE || b.kind == STEAM || b.kind == CRACK || b.kind == SOOT || b.kind == MIST || b.kind == FLOOR || b.kind == SEAMS) != (pass == 0)) continue;
            Vec3 q = b.at(age);
            float size = b.kind >= BLOOM && b.kind <= DOME ? Mth.lerp(1 - (1 - k) * (1 - k) * (1 - k) * (1 - k), b.s0, b.s1) : Mth.lerp(b.kind == SMOKE || b.kind == STEAM || b.kind == FLAME || b.kind == SOOT || b.kind == MIST ? k : 1 - (1 - k) * (1 - k), b.s0, b.s1);
            switch (b.kind) {
                case SPARK -> {
                    Vec3 w = b.way(age);
                    double fast = w.length();
                    if (fast > 1e-4) along(SPARK, q, w.scale(-(size * (0.35 + 1.6 * fast)) / fast), b.wide, b.seed, k, b.strength, true);
                }
                case FLAME -> { // (with a way: a tongue of it)
                    if (b.dir == null) facing(FLAME, q, size, b.seed * 6.283f + (b.seed - 0.5f) * 0.16f * age, b.seed, k, b.strength);
                    else along(FLAME, q, b.dir.scale(size), b.wide * size, b.seed, k, b.strength, false);
                }
                case JET -> along(JET, q, b.dir.scale(size), b.wide * size, b.seed, k, b.strength * Mth.clamp((1 - k) * 1.6f, 0, 1) * Mth.clamp(k * 6, 0, 1), false);
                case GLOW -> { // (with a way: light lying on the ground)
                    if (b.dir == null) facing(GLOW, q, size, 0, b.seed, k, b.strength * (1 - k));
                    else card(GLOW, q, new Vec3(size / 2, 0, 0), new Vec3(0, 0, size / 2), b.seed, k, b.strength * (1 - k));
                }
                case MIST -> { // (lying on the ground, or, with a way, standing low over it; thin where the eye is in it)
                    float s = b.strength * (float) Mth.clamp((q.distanceTo(cam) - 1.0) / 2.6, 0, 1);
                    double g = b.seed * 6.283;
                    if (b.dir == null) card(MIST, q, new Vec3(Math.cos(g), 0, Math.sin(g)).scale(size / 2), new Vec3(-Math.sin(g), 0, Math.cos(g)).scale(size / 2), b.seed, k, s);
                    else {
                        Vec3 x = q.subtract(cam).multiply(1, 0, 1).cross(UP);
                        if (x.lengthSqr() > 1e-6) card(MIST, q, x.normalize().scale(size / 2), new Vec3(0, size * 0.20, 0), b.seed, k, s);
                    }
                }
                case SHAFT, BOLT, AMBER, VOLT -> along(b.kind, q, b.dir.scale(size), b.wide, b.seed, k, b.strength, false);
                case TONGUE -> along(TONGUE, q, b.dir.scale(size), b.wide * size, b.seed, k, b.strength, false);
                case STAR -> facing(STAR, q, size * (1 - 0.5f * k), 0, b.seed, 0, b.strength * (1 - k));
                case RING, HOOP, ARC, CRACK, HALO, SWIRL, ARCH, GUST, FLOOR, SEAMS -> {
                    Vec3 x = Math.abs(b.dir.y) < 0.95 ? b.dir.cross(UP).normalize() : new Vec3(1, 0, 0), y = b.dir.cross(x).normalize();
                    card(b.kind, q, x.scale(size / 2), y.scale(size / 2), b.seed, k, b.strength);
                }
                default -> facing(b.kind, q, size, b.seed * 6.283f + (b.kind == SMOKE || b.kind == STEAM || b.kind == SOOT ? (b.seed - 0.5f) * 0.05f * age : 0), b.seed, k, b.strength);
            }
        }
    }

    /** Turned to the eye. */
    static void facing(int kind, Vec3 p, float size, float turn, float seed, float k, float strength) {
        Vec3 view = p.subtract(cam).normalize(), x = Math.abs(view.y) < 0.98 ? view.cross(UP).normalize() : new Vec3(1, 0, 0), y = x.cross(view).normalize();
        double c = Math.cos(turn) * size / 2, s = Math.sin(turn) * size / 2;
        card(kind, p, x.scale(c).add(y.scale(s)), y.scale(c).subtract(x.scale(s)), seed, k, strength);
    }

    private static void card(int kind, Vec3 p, Vec3 x, Vec3 y, float seed, float k, float strength) {
        corner(p.subtract(x).subtract(y), 0, 0, kind, seed, k, strength);
        corner(p.add(x).subtract(y), 1, 0, kind, seed, k, strength);
        corner(p.add(x).add(y), 1, 1, kind, seed, k, strength);
        corner(p.subtract(x).add(y), 0, 1, kind, seed, k, strength);
    }

    /** From p along 'way' (u 0 -> 1; back = the other way round), 'wide' across, its flat side to the eye. */
    static void along(int kind, Vec3 p, Vec3 way, float wide, float seed, float k, float strength, boolean back) {
        Vec3 side = way.cross(p.add(way.scale(0.5)).subtract(cam));
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize().scale(wide / 2);
        Vec3 end = p.add(way);
        float u0 = back ? 1 : 0, u1 = 1 - u0;
        corner(p.subtract(side), u0, 0, kind, seed, k, strength);
        corner(end.subtract(side), u1, 0, kind, seed, k, strength);
        corner(end.add(side), u1, 1, kind, seed, k, strength);
        corner(p.add(side), u0, 1, kind, seed, k, strength);
    }

    /** One stretch of the light a limb leaves on its way: from a to b, with their half widths. */
    static void stretch(int kind, Vec3 a, Vec3 wa, float ua, float sa, Vec3 b, Vec3 wb, float ub, float sb, float seed) {
        corner(a.subtract(wa), ua, 0, kind, seed, 0, sa);
        corner(b.subtract(wb), ub, 0, kind, seed, 0, sb);
        corner(b.add(wb), ub, 1, kind, seed, 0, sb);
        corner(a.add(wa), ua, 1, kind, seed, 0, sa);
    }

    /** 0.240: the top of one block in the trail of the beam: how far each corner is burnt; u, v = its place (the pattern goes on from one to the next). */
    static void burnt(Vec3 p, int u, int v, float hot, float[] burnt, float s) {
        for (int i = 0; i < 4; i++) {
            int x = i == 1 || i == 2 ? 1 : 0, z = i > 1 ? 1 : 0;
            corner(p.add(x, 0, z), u + x, v + z, STAR, hot, 1, burnt[i] * s);
        }
    }

    /** 0.240: one stretch of the beam (u in blocks from the mouth), k = how hot. */
    static void span(int kind, Vec3 a, Vec3 wa, float ua, float sa, Vec3 b, Vec3 wb, float ub, float sb, float seed, float k) {
        corner(a.subtract(wa), ua, 0, kind, seed, k, sa);
        corner(b.subtract(wb), ub, 0, kind, seed, k, sb);
        corner(b.add(wb), ub, 1, kind, seed, k, sb);
        corner(a.add(wa), ua, 1, kind, seed, k, sa);
    }

    /** 0.228: a flat piece of its own shape: four corners and where each is in the picture. */
    static void tile(int kind, Vec3[] p, float[] u, float[] v, float seed, float k, float strength) {
        for (int i = 0; i < 4; i++) corner(p[i], u[i], v[i], kind, seed, k, strength);
    }

    private static void corner(Vec3 p, float u, float v, int kind, float seed, float k, float strength) {
        Vec3 q = p.subtract(cam);
        float al = strength * (float) Mth.clamp((q.length() - 0.25) / 0.45, 0, 1); // (gone before it reaches the eye)
        out.vertex(m, (float) q.x, (float) q.y, (float) q.z).uv(u, v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(k, 0f, 1f), (kind < 32 ? kind : kind - 31.75f) / 32f, Mth.clamp(al, 0f, 1f)).endVertex();
    }

    static void end(float time) {
        BufferBuilder.RenderedBuffer done = out.end();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        shader.safeGetUniform("Ult").set(time % 4096f, 0f, 0f, 0f);
        BufferUploader.drawWithShader(done);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
