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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 0.148: the black and red smoke round Igris' greatsword while its blade burns red (the user's picture), made in the shader core/ig_smoke.
 * One sheet lies along the sword and turns to whoever looks (Aura); its outer parts trail behind the swing, and puffs come loose from the blade.
 */
final class IgrisSmoke {
    /** The sword in this frame: fist, from there to the point, and the same a moment ago. */
    private static final class Aura {
        Vec3 fist, way, oldFist, oldWay;
        float time = -99, strength, owed;
    }

    private record Puff(Vec3 pos, Vec3 vel, float size, float seed, float born, float life, boolean red) {}

    private static final Map<Integer, Aura> AURAS = new HashMap<>();
    private static final Aura FIRST = new Aura();
    private static final List<Puff> PUFFS = new ArrayList<>();
    /** Pixels of the sword: the fist, the point; how far the sheet reaches beside it; how slowly its smoke follows (ticks). */
    private static final double FIST = 12.3, POINT = 55, WIDE = 12, BEHIND = 1.3;
    private static ShaderInstance shader;
    private static boolean broken;

    private IgrisSmoke() {}

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "ig_smoke"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] Igris' smoke shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    static boolean idle() {
        return AURAS.isEmpty() && PUFFS.isEmpty();
    }

    static void clear() {
        AURAS.clear();
        PUFFS.clear();
        FIRST.time = -99;
    }

    static int count() {
        return AURAS.size() * 1000 + PUFFS.size();
    }

    private static boolean follow(Aura a, Vec3 fist, Vec3 way, float time, float strength) {
        float dt = time - a.time;
        a.strength = strength;
        if (dt >= 0 && dt < 0.001f) return false; // (drawn twice in one frame)
        if (dt < 0 || dt > 3) {
            a.oldFist = fist;
            a.oldWay = way;
            dt = 0;
        }
        double k = 1 - Math.exp(-dt / BEHIND);
        a.oldFist = a.oldFist.lerp(fist, k);
        a.oldWay = a.oldWay.lerp(way, k);
        a.fist = fist;
        a.way = way;
        a.time = time;
        a.owed += dt * strength * 3.8f;
        return true;
    }

    /** In the world, once a frame. */
    static void at(int id, Vec3 fist, Vec3 way, float time, float strength) {
        if (strength <= 0.01f) {
            AURAS.remove(id);
            return;
        }
        Aura a = AURAS.computeIfAbsent(id, k -> new Aura());
        if (!follow(a, fist, way, time, strength)) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (; a.owed >= 1; a.owed--) {
            if (PUFFS.size() > 160) continue;
            double s = r.nextDouble(0.25, 1.0);
            boolean red = r.nextInt(5) < 2;
            Vec3 p = a.oldFist.add(a.oldWay.scale(s)).lerp(fist.add(way.scale(s)), r.nextDouble()), v = fist.add(way.scale(s)).subtract(a.oldFist.add(a.oldWay.scale(s)));
            PUFFS.add(new Puff(p, v.scale(0.03).add(r.nextGaussian() * 0.012, 0.012 + r.nextDouble() * 0.02, r.nextGaussian() * 0.012), (red ? 0.34f : 0.46f) + 0.22f * r.nextFloat(), r.nextFloat(), time, 9 + r.nextInt(9), red));
        }
    }

    /** Before his own eyes: at once (space of the view). */
    static void first(Vec3 fist, Vec3 way, float time, float strength) {
        if (strength <= 0.01f || !ready()) return;
        follow(FIRST, fist, way, time, strength);
        BufferBuilder out = begin();
        sheet(out, new Matrix4f(), FIRST, Vec3.ZERO, 0.5f, 0.85f, 0.22);
        end(out, time);
    }

    static void draw(Matrix4f m, Vec3 cam, float time) {
        PUFFS.removeIf(p -> time - p.born > p.life || p.born - time > 2);
        AURAS.values().removeIf(a -> Math.abs(time - a.time) > 0.5f); // (not drawn any more)
        if (idle()) return;
        if (!ready()) {
            clear();
            return;
        }
        BufferBuilder out = begin();
        for (Puff p : PUFFS) {
            float age = Math.max(0, time - p.born), k = age / p.life;
            Vec3 q = p.pos.add(p.vel.scale(age)).subtract(cam), view = q.normalize();
            Vec3 x = (Math.abs(view.y) < 0.98 ? view.cross(new Vec3(0, 1, 0)).normalize() : new Vec3(1, 0, 0)), y = x.cross(view).normalize();
            double size = p.size * (0.75 + 0.75 * k), c = Math.cos(p.seed * 40), s = Math.sin(p.seed * 40);
            Vec3 a = x.scale(c * size).add(y.scale(s * size)), b = y.scale(c * size).subtract(x.scale(s * size));
            float kind = p.red ? 0.5f : 1f;
            corner(out, m, q.subtract(a).subtract(b), -1, -1, p.seed, k, kind, 1);
            corner(out, m, q.add(a).subtract(b), 1, -1, p.seed, k, kind, 1);
            corner(out, m, q.add(a).add(b), 1, 1, p.seed, k, kind, 1);
            corner(out, m, q.subtract(a).add(b), -1, 1, p.seed, k, kind, 1);
        }
        AURAS.forEach((id, a) -> sheet(out, m, a, cam, (id * 0.137f) % 1f, 1f, 1.3));
        end(out, time);
    }

    /** The sheet along the sword, turned about it towards the eye; the further from the blade, the more it stays behind. */
    private static void sheet(BufferBuilder out, Matrix4f m, Aura a, Vec3 cam, float seed, float strength, double most) {
        double unit = a.way.length() / (POINT - FIST);
        Vec3 along = a.way.normalize(), mid = a.fist.add(a.way.scale(0.4)).subtract(cam), side = along.cross(mid.normalize());
        double open = side.length();
        if (open < 0.05) return;
        side = side.scale(1 / open);
        float al = a.strength * strength * (float) Mth.clamp((open - 0.05) * 3.5, 0, 1); // (nothing to see from its very end)
        int n = 16, w = 6;
        Vec3[][] p = new Vec3[n + 1][w + 1];
        for (int i = 0; i <= n; i++) {
            double s = Mth.lerp(i / (double) n, -4, 62), k = (s - FIST) / (POINT - FIST);
            Vec3 on = a.fist.add(a.way.scale(k)), lag = a.oldFist.add(a.oldWay.scale(k)).subtract(on);
            if (lag.length() > most) lag = lag.normalize().scale(most);
            for (int j = 0; j <= w; j++) {
                double x = (2.0 * j / w - 1);
                p[i][j] = on.add(side.scale(x * WIDE * unit)).add(lag.scale(Math.abs(x) * 0.8)).subtract(cam);
            }
        }
        for (int i = 0; i < n; i++) {
            float s0 = Mth.lerp(i / (float) n, -4, 62), s1 = Mth.lerp((i + 1) / (float) n, -4, 62);
            for (int j = 0; j < w; j++) {
                float x0 = (float) ((2.0 * j / w - 1) * WIDE), x1 = (float) ((2.0 * (j + 1) / w - 1) * WIDE);
                corner(out, m, p[i][j], s0, x0, seed, 0, 0, al * near(p[i][j]));
                corner(out, m, p[i + 1][j], s1, x0, seed, 0, 0, al * near(p[i + 1][j]));
                corner(out, m, p[i + 1][j + 1], s1, x1, seed, 0, 0, al * near(p[i + 1][j + 1]));
                corner(out, m, p[i][j + 1], s0, x1, seed, 0, 0, al * near(p[i][j + 1]));
            }
        }
    }

    /** Fades before it reaches the eye (it would be cut off in a straight line). */
    private static float near(Vec3 p) {
        return (float) Mth.clamp((p.length() - 0.35) / 0.45, 0, 1);
    }

    private static void corner(BufferBuilder out, Matrix4f m, Vec3 p, float u, float v, float seed, float k, float kind, float al) {
        out.vertex(m, (float) p.x, (float) p.y, (float) p.z).uv(u, v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(k, 0f, 1f), kind, Mth.clamp(al, 0f, 1f)).endVertex();
    }

    private static BufferBuilder begin() {
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        return out;
    }

    private static void end(BufferBuilder out, float time) {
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
    }
}
