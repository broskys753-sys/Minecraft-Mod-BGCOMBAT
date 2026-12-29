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
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * 0.241: the beam of Genos' cannon as a solid body (the user: "sembra troppo 2d"): the shader ge_beam follows every line of sight to its surface. Drawn before all the
 * other fire and with its depth, so that strands, rings, smoke and sparks go behind it and before it. When, how wide, how long: GenosCannonFx. The flat one before it: git tag c-ultimate-genos-raggio-piatto.
 */
final class GenosBeamFx {
    private static ShaderInstance shader;
    private static boolean broken;

    private GenosBeamFx() {}

    static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "ge_beam"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] beam shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    /** p = the mouth, f = which way, t = ticks since it was fired, far = how long, half = half its width at its end, mouth = how wide the mouth is, open = it ends in the air. */
    static void draw(PoseStack.Pose pose, Vec3 cam, Vec3 p, Vec3 f, float t, double far, double half, float pow, float mouth, float flicker, float hot, float seen, boolean open, float seed) {
        if (!ready() || far < 0.2 || seen <= 0.01f) return;
        Vec3 y = new Vec3(0, 1, 0).subtract(f.scale(f.y));
        y = y.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : y.normalize();
        Vec3 x = y.cross(f), off = p.subtract(cam);
        Matrix4f clip = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(pose.pose()).mul(new Matrix4f(
                (float) x.x, (float) x.y, (float) x.z, 0, (float) y.x, (float) y.y, (float) y.z, 0, (float) f.x, (float) f.y, (float) f.z, 0, (float) off.x, (float) off.y, (float) off.z, 1));
        Vector4f e = new Matrix4f(clip).invert().transform(new Vector4f(0, 0, 1, 0));
        if (Math.abs(e.w) < 1e-9) return;

        BufferBuilder out = Tesselator.getInstance().getBuilder();
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Clip").set(clip);
        shader.safeGetUniform("Eye").set(e.x / e.w, e.y / e.w, e.z / e.w, seed);
        shader.safeGetUniform("Ult").set(t, (float) far, pow, mouth);
        shader.safeGetUniform("More").set(hot, seen, open ? 1f : 0f, flicker);
        for (int kind = 0; kind < 2; kind++) {
            RenderSystem.depthMask(kind == 1);
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            box(out, half * (kind == 0 ? 2.0 : 1.4) + 0.1, far + 0.05, kind);
            BufferUploader.drawWithShader(out.end());
        }
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    /** Wound as in GojoColumnFx: the shader draws on the sides turned away from the eye. */
    private static void box(BufferBuilder out, double s, double far, int kind) {
        double[][] p = {{-s, -s, -0.1}, {s, -s, -0.1}, {s, -s, far}, {-s, -s, far}, {-s, s, -0.1}, {s, s, -0.1}, {s, s, far}, {-s, s, far}};
        for (int[] f : new int[][]{{0, 1, 2, 3}, {7, 6, 5, 4}, {4, 5, 1, 0}, {5, 6, 2, 1}, {6, 7, 3, 2}, {7, 4, 0, 3}})
            for (int k : f) out.vertex(p[k][0], p[k][1], p[k][2]).uv(0, 0).color(0f, 0f, Mth.clamp(kind, 0, 1), 1f).endVertex();
    }
}
