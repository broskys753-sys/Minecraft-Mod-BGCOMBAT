package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Drops of blood that reach the ground leave a stain there: it stays a few seconds, darkens as it dries, then
 * fades away. Drops landing close to a stain make it spread instead of piling up new ones. Client-side only.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class BloodStains {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/blood_stain.png");
    private static final int MAX = 500;
    /** How long a stain lasts (ticks, + up to 40 random) and how long it takes to fade out at the end. */
    private static final float LIFE = 120f, FADE = 30f;

    private static final class Stain {
        final double x, y, z;
        double size;
        final float rot, life;
        final int variant, light;
        final float born;

        Stain(double x, double y, double z, double size, float rot, int variant, int light, float born, float life) {
            this.x = x; this.y = y; this.z = z; this.size = size; this.rot = rot; this.variant = variant;
            this.light = light; this.born = born; this.life = life;
        }
    }

    private static final List<Stain> STAINS = new ArrayList<>();

    private BloodStains() {}

    private static float now(float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0f : (level.getGameTime() % 100000L) + partial;
    }

    /** A drop of blood landed at (x, y, z) - y is the top of the ground it landed on. */
    public static void drop(ClientLevel level, double x, double y, double z) {
        float t = now(0f);
        for (Stain s : STAINS) {
            if (Math.abs(s.y - y) < 0.05 && (s.x - x) * (s.x - x) + (s.z - z) * (s.z - z) < s.size * s.size * 0.12) {
                s.size = Math.min(0.75, s.size + 0.03); // the pool spreads
                return;
            }
        }
        if (STAINS.size() >= MAX) STAINS.remove(0);
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(x, y + 0.2, z));
        float life = LIFE + level.random.nextFloat() * 40f;
        STAINS.add(new Stain(x, y + 0.008 + (STAINS.size() % 9) * 0.0006, z, 0.14 + level.random.nextDouble() * 0.16,
                level.random.nextFloat() * Mth.TWO_PI, level.random.nextInt(4), light, t, life));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            STAINS.clear();
            return;
        }
        if (STAINS.isEmpty()) return;
        float time = now(event.getPartialTick());
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucent(TEX);
        VertexConsumer vc = buffers.getBuffer(type);
        Iterator<Stain> it = STAINS.iterator();
        while (it.hasNext()) {
            Stain s = it.next();
            float age = time - s.born;
            if (age > s.life || age < -5f) {
                it.remove();
                continue;
            }
            if ((s.x - cam.x) * (s.x - cam.x) + (s.z - cam.z) * (s.z - cam.z) > 64 * 64) continue;
            float alpha = age > s.life - FADE ? (s.life - age) / FADE : 1f;
            float dry = Mth.clamp(age / s.life, 0f, 1f);       // wet red -> dark dried blood
            float shade = 1f - 0.45f * dry;
            // spreads out a little in the first second
            double size = s.size * (0.6 + 0.4 * Math.min(1f, age / 8f));
            double c = Math.cos(s.rot) * size * 0.5, sn = Math.sin(s.rot) * size * 0.5;
            float x = (float) (s.x - cam.x), y = (float) (s.y - cam.y), z = (float) (s.z - cam.z);
            float u0 = s.variant * 0.25f, u1 = u0 + 0.25f;
            v(vc, m, n, x - (float) (c - sn), y, z - (float) (sn + c), u0, 0f, shade, alpha, s.light);
            v(vc, m, n, x - (float) (c + sn), y, z - (float) (sn - c), u0, 1f, shade, alpha, s.light);
            v(vc, m, n, x + (float) (c - sn), y, z + (float) (sn + c), u1, 1f, shade, alpha, s.light);
            v(vc, m, n, x + (float) (c + sn), y, z + (float) (sn - c), u1, 0f, shade, alpha, s.light);
        }
        buffers.endBatch(type);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float vv, float shade, float a, int light) {
        vc.vertex(m, x, y, z).color(shade, shade, shade, Mth.clamp(a, 0f, 1f)).uv(u, vv)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0f, 1f, 0f).endVertex();
    }

    public static void clear() {
        STAINS.clear();
    }
}
