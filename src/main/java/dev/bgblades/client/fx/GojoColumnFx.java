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
import dev.bgblades.combat.GojoHonoredSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * 0.235: the column of Gojo's ultimate as the user described it: a solid upright cylinder of energy, white in its heart and azure to a thin bright
 * edge, with a whirl, specks and light on the ground round it. No pictures and no particles: the shader gojo_column cuts every line of sight with the
 * cylinder. When it comes, closes and what it does to the world: GojoHonoredFx. The column before this one: git tag colonna-0.234.
 */
final class GojoColumnFx {
    private static final double R = GojoHonoredSystem.RADIUS;
    /** Shells of the whirl, specks, ticks from pulse to pulse, how long its ring on the ground runs (the first two also in the shader). */
    private static final int SHELLS = 9, SPECKS = 80, PULSE = 34, RING = 20;
    private static ShaderInstance shader;
    private static boolean broken;
    private static BufferBuilder out;

    private GojoColumnFx() {}

    static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "gojo_column"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] column shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    /** foot = where it stands, age = ticks since it struck, wide = how wide it is (1 = whole), low = its lower end while it comes down (0: it stands), top = its upper end. */
    static void draw(PoseStack.Pose pose, Vec3 cam, Vec3 foot, float age, float wide, double low, double top) {
        if (!ready() || wide <= 0.01f) return;
        Vec3 off = foot.subtract(cam);
        Matrix4f clip = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(pose.pose()).translate((float) off.x, (float) off.y, (float) off.z);
        // (the eye taken from the whole matrix: it sways with his steps and with every shake)
        Vector4f e = new Matrix4f(clip).invert().transform(new Vector4f(0, 0, 1, 0));
        Vec3 eye = Math.abs(e.w) < 1e-9 ? off.scale(-1) : new Vec3(e.x / e.w, e.y / e.w, e.z / e.w);
        double away = eye.horizontalDistance() / (R * wide);
        float outside = eye.y > top ? 1 : Mth.clamp((float) (away - 1.0) / 0.22f, 0f, 1f);

        out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float stands = low <= 0 ? Mth.clamp((age - 1.4f) / 3f, 0f, 1f) * Math.min(1, wide * 1.6f) : 0;
        if (stands > 0) {
            float run = age - 2 < 0 ? 0 : (age - 2) % PULSE / RING;
            double s = R * 3;
            for (int[] k : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) vertex(k[0] * s, 0.07, k[1] * s, k[0] * 3, k[1] * 3, 4, 0, Math.min(1, run), stands);
            for (int i = SHELLS - 1; i >= 0; i--) shell(i, 2, stands, top);
            specks(eye, age, top, stands, false);
        }
        double w = R * 1.9 * Math.max(wide, 0.1);
        box(w, Math.min(low, 0) - 3, top + 0.5, 0, 0, 1);
        if (stands > 0) {
            specks(eye, age, top, stands, true);
            for (int i = 0; i < SHELLS; i++) shell(i, 1, stands, top);
        }

        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Clip").set(clip);
        shader.safeGetUniform("Eye").set((float) eye.x, (float) eye.y, (float) eye.z, wide);
        shader.safeGetUniform("Ult").set(age, low > 0 ? (float) low : -3f, (float) top, outside);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    private static void vertex(double x, double y, double z, double u, double v, int kind, float seed, float l, float force) {
        out.vertex(x, y, z).uv((float) u, (float) v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(l, 0f, 1f), kind / 16f, Mth.clamp(force, 0f, 1f)).endVertex();
    }

    private static void shell(int i, int kind, float force, double top) {
        box(R * (1.09 + 1.28 * Math.pow(i / (SHELLS - 1.0), 1.35)), -1, top, kind, i / 16f, force);
    }

    /** Its six sides, wound so that those towards the eye are the front ones (the shader draws on the others: there is one for every pixel, from within too). */
    private static void box(double s, double low, double top, int kind, float seed, float force) {
        double[][] p = {{-s, low, -s}, {s, low, -s}, {s, low, s}, {-s, low, s}, {-s, top, -s}, {s, top, -s}, {s, top, s}, {-s, top, s}};
        for (int[] f : new int[][]{{0, 1, 2, 3}, {7, 6, 5, 4}, {4, 5, 1, 0}, {5, 6, 2, 1}, {6, 7, 3, 2}, {7, 4, 0, 3}})
            for (int k : f) vertex(p[k][0], p[k][1], p[k][2], 0, 0, kind, seed, 0, force);
    }

    /** Small lights that float round it and rise; near = those on this side of its axis. */
    private static void specks(Vec3 eye, float age, double top, float force, boolean near) {
        var c = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 left = new Vec3(c.getLeftVector()), up = new Vec3(c.getUpVector());
        for (int i = 0; i < SPECKS; i++) {
            double a = part(i, 1), b = part(i, 2), d = part(i, 3), e = part(i, 4);
            double high = (b + age * (0.0025 + 0.004 * d)) % 1, g = a * Math.PI * 2 - age * (0.02 + 0.03 * e), r = R * (1.12 + 1.15 * d * d) + 0.4 * Math.sin(age * 0.11 + i);
            Vec3 p = new Vec3(Math.cos(g) * r, 0.4 + high * (top - 7), Math.sin(g) * r);
            if (p.x * eye.x + p.z * eye.z > 0 != near) continue;
            double size = (0.16 + 0.26 * e) * Mth.clamp((p.distanceTo(eye) - 1.5) / 3, 0, 1);
            float k = force * (float) (Math.min(1, high * 9) * Math.min(1, (1 - high) * 6) * (0.65 + 0.35 * Math.sin(age * 0.35 + i * 2.3)));
            for (int[] q : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
                Vec3 v = p.add(left.scale(q[0] * size)).add(up.scale(q[1] * size));
                vertex(v.x, v.y, v.z, q[0], q[1], 3, 0, 0, k);
            }
        }
    }

    private static double part(int i, int k) {
        double h = Math.sin(i * 127.1 + k * 311.7) * 43758.5453;
        return h - Math.floor(h);
    }
}
