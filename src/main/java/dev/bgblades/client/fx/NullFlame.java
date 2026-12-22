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

import java.util.ArrayList;
import java.util.List;

/**
 * 0.87: Null's own fire: light blue flames over his hands and the licks that come loose from them, made in the shader
 * core/null_flame (nothing of Seiran's). hand() = for this frame only; lick() = lives by itself.
 */
final class NullFlame {
    private record Lick(Vec3 pos, Vec3 vel, float size, float seed, float born, float life, boolean red) {}

    /** Relative to the eye; ax = to the right on the screen, up = the way it burns. */
    private record Hand(Vec3 q, Vec3 ax, Vec3 up, float size, float seed, float strength, boolean red) {}

    private static final List<Lick> LICKS = new ArrayList<>();
    private static final List<Hand> HANDS = new ArrayList<>(), BALLS = new ArrayList<>();
    private static ShaderInstance shader;
    private static boolean broken;

    private NullFlame() {}

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "null_flame"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] Null's flame shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    static boolean idle() {
        return LICKS.isEmpty() && HANDS.isEmpty() && BALLS.isEmpty();
    }

    static void clear() {
        LICKS.clear();
        HANDS.clear();
        BALLS.clear();
    }

    static void hand(Vec3 q, Vec3 ax, Vec3 up, float size, float seed, float strength) {
        HANDS.add(new Hand(q, ax, up, size, seed, strength, false));
    }

    /** For this frame: a ball of it, x and y across the screen. */
    static void ball(Vec3 q, Vec3 ax, Vec3 ay, float size, float seed) {
        BALLS.add(new Hand(q, ax, ay, size, seed, 1f, false));
    }

    /** 0.98: the same in red (his third ability). */
    static void redBall(Vec3 q, Vec3 ax, Vec3 ay, float size, float seed, float strength) {
        BALLS.add(new Hand(q, ax, ay, size, seed, strength, true));
    }

    static void lick(Vec3 p, Vec3 vel, float size, float seed, float life) {
        if (LICKS.size() < 200) LICKS.add(new Lick(p, vel, size, seed, NullFx.now(), life, false));
    }

    static void redLick(Vec3 p, Vec3 vel, float size, float seed, float life) {
        if (LICKS.size() < 200) LICKS.add(new Lick(p, vel, size, seed, NullFx.now(), life, true));
    }

    static void draw(PoseStack.Pose ps, Vec3 cam, float time) {
        LICKS.removeIf(x -> time - x.born > x.life || time - x.born < -5);
        if (idle()) return;
        if (!ready()) {
            clear();
            return;
        }
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Hand h : HANDS) quad(out, ps, h.q.add(h.up.scale(h.size * 0.26)), h.ax.scale(h.size * 0.5), h.up.scale(h.size * 0.72), h.seed, 0f, 0f, h.strength);
        for (Lick x : LICKS) {
            float age = Math.max(0, time - x.born), k = age / x.life, size = x.size * (0.8f + 0.5f * k);
            Vec3 q = x.pos.add(x.vel.scale(age)).subtract(cam), view = q.normalize();
            q = q.subtract(view.scale(0.25));
            Vec3 ax = Math.abs(view.y) < 0.98 ? view.cross(new Vec3(0, 1, 0)).normalize() : new Vec3(1, 0, 0), up = ax.cross(view).normalize();
            quad(out, ps, q, ax.scale(size * 0.5), up.scale(size * 0.75), x.seed, k, x.red ? 0.8f : 1f, 1f);
        }
        for (Hand h : BALLS) quad(out, ps, h.q, h.ax.scale(h.size * 0.5), h.up.scale(h.size * 0.5), h.seed, 0f, h.red ? 0.4f : 0.3f, h.strength);
        HANDS.clear();
        BALLS.clear();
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

    /** colour = (seed, how far burnt, 0 the fire of a hand / 0.3 a ball / 1 a lick; 0.4 / 0.8 the red ones, strength); v 0 = its foot. */
    private static void quad(BufferBuilder out, PoseStack.Pose ps, Vec3 q, Vec3 x, Vec3 y, float seed, float k, float kind, float al) {
        Vec3[] c = {q.subtract(x).subtract(y), q.add(x).subtract(y), q.add(x).add(y), q.subtract(x).add(y)};
        for (int i = 0; i < 4; i++)
            out.vertex(ps.pose(), (float) c[i].x, (float) c[i].y, (float) c[i].z).uv(i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0)
                    .color(Mth.clamp(seed, 0f, 1f), Mth.clamp(k, 0f, 1f), kind, Mth.clamp(al, 0f, 1f)).endVertex();
    }
}
