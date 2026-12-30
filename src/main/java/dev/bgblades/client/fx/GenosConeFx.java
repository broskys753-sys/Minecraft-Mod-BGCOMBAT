package dev.bgblades.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.combat.GenosFurnaceSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.util.Random;

/** 0.242: the cone of fire of Genos' fourth ultimate (shader ge_cone), painted over the finished picture with its depth in hand. When, how strong: GenosFurnaceFx. */
final class GenosConeFx {
    /** So many ways across the cone it is asked how far the fire gets. */
    static final int WAYS = 32;

    private static ShaderInstance shader;
    private static boolean broken;
    private static RenderTarget copy;
    private static DynamicTexture noise;

    private GenosConeFx() {}

    static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "ge_cone"), DefaultVertexFormat.POSITION_TEX_COLOR);
            // (green = red moved by (37, 17): the next layer; one look at it gives a point between two layers)
            Random r = new Random(242);
            int[] v = new int[256 * 256];
            for (int i = 0; i < v.length; i++) v[i] = r.nextInt(256);
            NativeImage img = new NativeImage(256, 256, false);
            for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) img.setPixelRGBA(x, y, 0xFF000000 | v[(y + 17 & 255) * 256 + (x + 37 & 255)] << 8 | v[y * 256 + x]);
            noise = new DynamicTexture(img);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] cone shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    /** How far the fire gets each way (0..1 of its length), as a picture. */
    static DynamicTexture map() {
        DynamicTexture t = new DynamicTexture(WAYS, WAYS, false);
        t.getPixels().fillRect(0, 0, WAYS, WAYS, 0xFFFFFFFF);
        t.upload();
        return t;
    }

    private static void smooth(DynamicTexture t, int wrap) {
        RenderSystem.bindTexture(t.getId());
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, wrap);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, wrap);
    }

    /** p = its mouth, f = which way (level), t = ticks since it broke out, front = how far it has got, pow = how strong, foot = how bright where it leaves him, torn = in shreds, rays = on the ground, wall = its red skin. */
    static void draw(PoseStack.Pose pose, Vec3 cam, Vec3 p, Vec3 f, float t, float front, float pow, float foot, float torn, float rays, float wall, DynamicTexture map, float seed, float warm, float round) {
        if (!ready() || pow <= 0.003f && rays <= 0.003f && warm <= 0.003f && round <= 0.003f) return;
        Vec3 y = new Vec3(0, 1, 0), x = y.cross(f), off = p.subtract(cam);
        Matrix4f inv = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(pose.pose()).mul(new Matrix4f(
                (float) x.x, (float) x.y, (float) x.z, 0, 0, 1, 0, 0, (float) f.x, (float) f.y, (float) f.z, 0, (float) off.x, (float) off.y, (float) off.z, 1)).invert();
        Vector4f e = inv.transform(new Vector4f(0, 0, 1, 0));
        if (Math.abs(e.w) < 1e-9) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        try {
            if (copy == null || copy.width != main.width || copy.height != main.height) {
                if (copy != null) copy.destroyBuffers();
                copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                if (main.isStencilEnabled()) copy.enableStencil();
            }
            copy.copyDepthFrom(main);
            main.bindWrite(false);
            SrComboFx.resync();
            smooth(noise, GL11.GL_REPEAT);
            smooth(map, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.setShaderTexture(0, copy.getDepthTextureId());
            RenderSystem.setShaderTexture(1, noise.getId());
            RenderSystem.setShaderTexture(2, map.getId());
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            shader.safeGetUniform("Inv").set(inv);
            shader.safeGetUniform("Eye").set(e.x / e.w, e.y / e.w, e.z / e.w, seed);
            shader.safeGetUniform("Ult").set(t, front, pow, foot);
            shader.safeGetUniform("More").set(torn, rays, wall, (float) GenosFurnaceSystem.WIDE);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int[] q : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) b.vertex(q[0], q[1], 0).uv((q[0] + 1) / 2f, (q[1] + 1) / 2f).color(warm, round, 0f, 1f).endVertex();
            BufferUploader.drawWithShader(b.end());
        } catch (Throwable ex) {
            broken = true;
            shader = null;
            BGBlades.LOGGER.warn("[bgblades] cone disabled: {}", ex.toString());
            main.bindWrite(false);
        }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }
}
