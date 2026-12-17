package dev.bgblades.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 0.57: heat-haze waves. Whatever is behind an energy wave is seen bent through it: the screen is copied as it is,
 * then each wave is drawn as a disc that shows that copy pushed about by a refraction map (shader sr_distort).
 */
public final class Distortion {
    private static final ResourceLocation MAP = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/sr_distort.png");
    private static ShaderInstance shader;
    private static RenderTarget copy;
    private static boolean broken;

    private record Wave(Vec3 c, Vec3 n, float s0, float s1, float born, float life, float strength, float spin) {}

    private static final List<Wave> WAVES = new ArrayList<>();

    private Distortion() {}

    @Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(), new ResourceLocation(BGBlades.MOD_ID, "sr_distort"),
                        DefaultVertexFormat.POSITION_TEX_COLOR), s -> shader = s);
            } catch (Exception ex) {
                BGBlades.LOGGER.warn("[bgblades] distortion shader not loaded: {}", ex.toString());
            }
        }
    }

    /** A wave at c facing n, growing from s0 to s1 blocks across over 'life' ticks from 'born'. */
    public static void add(Vec3 c, Vec3 n, float s0, float s1, float born, float life, float strength) {
        if (WAVES.size() < 64) WAVES.add(new Wave(c, n.normalize(), s0, s1, born, life, strength, (float) (Math.random() * Math.PI * 2)));
    }

    public static boolean isEmpty() {
        return WAVES.isEmpty();
    }

    public static void clear() {
        WAVES.clear();
    }

    /** Draws the waves; pose = the level's pose matrix, cam = the camera, time = SeiranFx's clock. */
    public static void render(Matrix4f pose, Vec3 cam, float time) {
        Iterator<Wave> it = WAVES.iterator();
        while (it.hasNext()) {
            Wave w = it.next();
            if (time - w.born > w.life || time - w.born < -40) it.remove();
        }
        if (WAVES.isEmpty() || shader == null || broken) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        try {
            if (copy == null || copy.width != main.width || copy.height != main.height) {
                if (copy != null) copy.destroyBuffers();
                copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            }
            // the screen as it is now
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
            main.bindWrite(false);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, copy.getColorTextureId());
            RenderSystem.setShaderTexture(1, MAP);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Wave w : WAVES) {
                float age = time - w.born;
                if (age < 0) continue;
                float k = Math.min(1f, age / w.life);
                float grow = 1f - (1f - k) * (1f - k);
                float size = w.s0 + (w.s1 - w.s0) * grow;
                float a = w.strength * (k < 0.3f ? 1f : 1f - (k - 0.3f) / 0.7f);
                Vec3 n = w.n;
                Vec3 ax = Math.abs(n.y) < 0.95 ? n.cross(new Vec3(0, 1, 0)).normalize() : n.cross(new Vec3(1, 0, 0)).normalize();
                Vec3 ay = n.cross(ax).normalize();
                double ang = w.spin + 0.12 * age, c = Math.cos(ang), s = Math.sin(ang);
                Vec3 ux = ax.scale(c).add(ay.scale(s)).scale(size * 0.5), uy = ay.scale(c).subtract(ax.scale(s)).scale(size * 0.5);
                Vec3 q = w.c.subtract(cam);
                v(b, pose, q.subtract(ux).subtract(uy), 0, 0, a);
                v(b, pose, q.add(ux).subtract(uy), 1, 0, a);
                v(b, pose, q.add(ux).add(uy), 1, 1, a);
                v(b, pose, q.subtract(ux).add(uy), 0, 1, a);
            }
            BufferUploader.drawWithShader(b.end());
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] distortion disabled: {}", ex.toString());
            main.bindWrite(false);
        }
    }

    private static void v(BufferBuilder b, Matrix4f pose, Vec3 p, float u, float v, float a) {
        b.vertex(pose, (float) p.x, (float) p.y, (float) p.z).uv(u, v).color(1f, 1f, 1f, Math.max(0f, Math.min(1f, a))).endVertex();
    }
}
