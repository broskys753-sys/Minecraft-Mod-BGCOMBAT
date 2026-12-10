package dev.bgblades.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * The shadow slash's final as a film, for the one who cut (and the one cut, if a player): he is through it, and the
 * screen goes to a flat red ground with the body alone on it, in profile, a black figure. A white brush-stroke cut
 * comes at it from the left in slow motion; for an instant it runs at full speed - straight through the body - then
 * the slow motion is back and the body comes apart at the waist: the top half sliding off along the cut, black drops
 * hanging in the air. A white flash, and the world again (where the body has just fallen in two).
 * <p>
 * Everything is drawn over the screen: the body is the real one (its own pose), drawn black. Times in ticks after
 * the cut.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SlashCinema {
    /** The cut comes in slowly until RUSH, runs through until SLOW, comes apart after; the film ends at END. */
    static final float IN = 3f, RUSH = 38f, SLOW = 41f, APART = 43f, END = 64f, OUT = 6f;

    private static int targetId = -1;
    private static long ticks, start = -1, endAt = -1;
    private static boolean rushSound;

    private SlashCinema() {}

    public static boolean active() {
        return start >= 0;
    }

    static void begin(Minecraft mc, Entity target) {
        if (mc.level == null) return;
        targetId = target.getId();
        start = ticks;
        endAt = -1;
        rushSound = false;
        if (mc.player != null) {
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), SoundEvents.BEACON_DEACTIVATE,
                    SoundSource.PLAYERS, 0.8f, 0.5f, false);
        }
    }

    static void stop() {
        if (start >= 0) endAt = ticks;
        start = -1;
        targetId = -1;
    }

    static void tick(Minecraft mc) {
        ticks++;
        if (start < 0) return;
        float age = ticks - start;
        if (!rushSound && age >= RUSH && mc.player != null && mc.level != null) {
            rushSound = true;
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS, 1.2f, 1.6f, false);
            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), SoundEvents.TRIDENT_HIT,
                    SoundSource.PLAYERS, 1.0f, 0.5f, false);
        }
        if (age >= END || mc.player == null || mc.level == null) stop();
    }

    private static float ease(float k) {
        k = Mth.clamp(k, 0f, 1f);
        return k * k * k * (k * (k * 6f - 15f) + 10f);
    }

    /** A little rough noise, the same every frame for the same x. */
    private static float noise(float x, int seed) {
        double a = Math.sin(x * 0.091 + seed * 1.7) * 0.5 + Math.sin(x * 0.23 + seed * 3.1) * 0.3 + Math.sin(x * 0.61 + seed) * 0.2;
        return (float) a;
    }

    // ================================================================== the screen
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (start >= 0) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (start >= 0) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onNameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        if (start >= 0) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGui(RenderGuiEvent.Post event) {
        GuiGraphics g = event.getGuiGraphics();
        float partial = event.getPartialTick();
        int w = g.guiWidth(), h = g.guiHeight();
        Minecraft mc = Minecraft.getInstance();
        if (start >= 0 && mc.level != null) {
            Entity e = mc.level.getEntity(targetId);
            float age = ticks - start + partial;
            film(g, mc, e instanceof LivingEntity le ? le : null, w, h, age, partial);
            // in: a white flash over the red
            float in = 1f - age / IN;
            if (in > 0f) front(g, w, h, ((int) (Mth.clamp(in, 0f, 1f) * 255) << 24) | 0xFFFFFF);
        } else if (endAt >= 0) {
            // out: back to the world through a white flash
            float a = 1f - (ticks - endAt + partial) / OUT;
            if (a <= 0f) endAt = -1;
            else g.fill(0, 0, w, h, ((int) (Mth.clamp(a, 0f, 1f) * 230) << 24) | 0xFFFFFF);
        }
    }

    private static void film(GuiGraphics g, Minecraft mc, LivingEntity t, int w, int h, float age, float partial) {
        // the shudder of the instant it goes through
        float hit = age >= RUSH && age < SLOW + 4f ? 1f - (age - RUSH) / (SLOW + 4f - RUSH) : 0f;
        float shX = (float) Math.sin(age * 9.1) * h * 0.008f * hit, shY = (float) Math.cos(age * 7.3) * h * 0.006f * hit;

        // the red ground: darker at the top and the bottom, a darker floor under the feet
        g.fillGradient(0, 0, w, h / 2, 0xFF2A0003, 0xFFC4101A);
        g.fillGradient(0, h / 2, w, h, 0xFFC4101A, 0xFF4A0006);

        var pose = g.pose();
        pose.pushPose();
        pose.translate(shX, shY, 0);

        float figH = h * 0.56f;
        float bbH = t == null ? 1.8f : Math.max(0.5f, t.getBbHeight());
        float bbW = t == null ? 0.6f : Math.max(0.3f, t.getBbWidth());
        float scale = figH / bbH;
        float cx = w * 0.52f, feet = h * 0.5f + figH * 0.5f;
        float cutY = feet - bbH * 0.48f * scale;
        float front = cx - bbW * 0.5f * scale - figH * 0.03f;

        // the two halves: the top one slides off along the cut (to the right) and sinks a little
        float k = ease((age - APART) / (END - APART + 6f));
        float dx = k * figH * 0.34f, dy = k * k * figH * 0.10f;
        if (t != null) {
            if (age < SLOW) {
                drawBlack(g, mc, t, cx, feet, scale, partial, -1f, -1f, w, h);
            } else {
                // below the cut: where it stood
                drawBlack(g, mc, t, cx, feet, scale, partial, cutY, h + 2f, w, h);
                // above it: moved off
                pose.pushPose();
                pose.translate(dx, dy, 0);
                drawBlack(g, mc, t, cx, feet, scale, partial, -2f, cutY, w, h);
                pose.popPose();
                // the cut faces shining for a moment
                float glow = 1f - Mth.clamp((age - SLOW) / 10f, 0f, 1f);
                if (glow > 0f) {
                    int col = ((int) (glow * 255) << 24) | 0xFFFFFF;
                    float half = bbW * 0.55f * scale;
                    quad(g, cx - half, cutY - 1.2f, cx + half, cutY + 1.2f, col);
                    quad(g, cx - half + dx, cutY - 1.2f + dy, cx + half + dx, cutY + 1.2f + dy, col);
                }
                drops(g, cx + bbW * 0.2f * scale, cutY, figH, age);
            }
        }

        // the cut: a long white brush stroke, its sharp head ahead
        float len = w * 1.15f;
        float slowSpeed = (front - (-w * 0.02f)) / (RUSH - IN);
        float head;
        if (age < RUSH) head = -w * 0.02f + Math.max(0f, age - IN) * slowSpeed;
        else if (age < SLOW) head = front + (w * 1.75f - front) * ((age - RUSH) / (SLOW - RUSH));
        else head = w * 1.75f + (age - SLOW) * slowSpeed;
        float alpha = age < SLOW ? 1f : 1f - 0.6f * Mth.clamp((age - SLOW) / (END - SLOW), 0f, 1f);
        float thick = h * 0.024f * (age >= RUSH && age < SLOW + 1f ? 1.35f : 1f);
        stroke(g, head, len, cutY, thick, alpha);

        pose.popPose();
        // the instant it goes through: white
        if (age >= RUSH + 1.5f && age < SLOW + 2f) {
            float f = 1f - (age - RUSH - 1.5f) / (SLOW + 2f - RUSH - 1.5f);
            front(g, w, h, ((int) (Mth.clamp(f, 0f, 1f) * 150) << 24) | 0xFFFFFF);
        }
    }

    /** A fill over everything, the figure included. */
    private static void front(GuiGraphics g, int w, int h, int col) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        g.fill(0, 0, w, h, col);
        g.pose().popPose();
    }

    /** The white stroke: rough-edged, thick along most of it, tapering to a point at its head. */
    private static void stroke(GuiGraphics g, float head, float len, float y, float thick, float alpha) {
        int col = ((int) (Mth.clamp(alpha, 0f, 1f) * 255) << 24) | 0xFFFFFF;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        int n = 160;
        float px = 0, pt = 0, pb = 0;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n; // 0 at the head, 1 at the tail (z: over the body)
            float x = head - u * len;
            float shape = Mth.clamp(u / 0.32f, 0f, 1f);
            shape = (float) Math.sqrt(shape) * (1f - 0.25f * u);
            float r = thick * shape * (1f + 0.18f * noise(x, 1));
            float c = y + thick * 0.12f * noise(x, 7);
            float top = c - r * 0.5f, bot = c + r * 0.5f;
            if (i > 0) {
                // x is left of px: wound like the fills (left-top, left-bottom, right-bottom, right-top), or culled
                vc.vertex(m, x, top, 400).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255).endVertex();
                vc.vertex(m, x, bot, 400).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255).endVertex();
                vc.vertex(m, px, pb, 400).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255).endVertex();
                vc.vertex(m, px, pt, 400).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255).endVertex();
            }
            px = x;
            pt = top;
            pb = bot;
        }
        g.flush();
    }

    private static void quad(GuiGraphics g, float x0, float y0, float x1, float y1, int col) {
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        vc.vertex(m, x0, y0, 400).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255).endVertex();
        vc.vertex(m, x0, y1, 400).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255).endVertex();
        vc.vertex(m, x1, y1, 400).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255).endVertex();
        vc.vertex(m, x1, y0, 400).color((col >> 16) & 255, (col >> 8) & 255, col & 255, (col >>> 24) & 255).endVertex();
        g.flush();
    }

    /** Black drops thrown out of the cut, hanging in the slow motion. */
    private static void drops(GuiGraphics g, float x, float y, float figH, float age) {
        float st = (age - SLOW) * 0.45f;
        if (st <= 0f) return;
        java.util.Random r = new java.util.Random(targetId * 31L + 7);
        for (int i = 0; i < 18; i++) {
            float vx = (float) (0.4 + r.nextDouble() * 1.4) * figH * 0.012f;
            float vy = -(float) (0.3 + r.nextDouble() * 1.2) * figH * 0.012f;
            float sz = (float) (1.2 + r.nextDouble() * 2.6) * figH * 0.006f;
            float ox = (float) (r.nextDouble() - 0.5) * figH * 0.15f;
            float px = x + ox + vx * st, py = y + vy * st + 0.035f * figH * 0.012f * st * st * 8f;
            quad(g, px - sz, py - sz, px + sz, py + sz, 0xFF000000);
        }
    }

    /**
     * The body in profile (facing left, the way the cut comes from), drawn all black; only what lies between the
     * screen heights clipTop and clipBottom (both -1: no clipping).
     */
    private static void drawBlack(GuiGraphics g, Minecraft mc, LivingEntity e, float x, float feet, float scale, float partial,
                                  float clipTop, float clipBottom, int w, int h) {
        boolean clip = !(clipTop == -1f && clipBottom == -1f);
        if (clip) {
            // the clip box follows the pose's translation (the moved half keeps its own cut edge)
            float ty = g.pose().last().pose().m31();
            g.enableScissor(0, Math.max(0, Math.round(clipTop + ty)), w, Math.min(h, Math.round(clipBottom + ty)));
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, feet, 150);
        pose.mulPoseMatrix(new Matrix4f().scaling(scale, scale, -scale));
        pose.mulPose(new Quaternionf().rotateZ(Mth.PI));
        float yb = e.yBodyRot, ybo = e.yBodyRotO, yr = e.getYRot(), yro = e.yRotO, yh = e.yHeadRot, yho = e.yHeadRotO,
                xr = e.getXRot(), xro = e.xRotO;
        float side = -90f;
        e.yBodyRot = e.yBodyRotO = side;
        e.setYRot(side);
        e.yRotO = side;
        e.yHeadRot = e.yHeadRotO = side;
        e.setXRot(0f);
        e.xRotO = 0f;
        Lighting.setupForEntityInInventory();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        d.setRenderShadow(false);
        MultiBufferSource.BufferSource src = g.bufferSource();
        MultiBufferSource black = type -> new Black(src.getBuffer(type));
        try {
            RenderSystem.runAsFancy(() -> d.render(e, 0, 0, 0, 0f, partial, pose, black, 0xF000F0));
            g.flush();
        } catch (Throwable ex) {
            // a body that cannot be drawn this way: no figure
        } finally {
            d.setRenderShadow(true);
            e.yBodyRot = yb;
            e.yBodyRotO = ybo;
            e.setYRot(yr);
            e.yRotO = yro;
            e.yHeadRot = yh;
            e.yHeadRotO = yho;
            e.setXRot(xr);
            e.xRotO = xro;
            pose.popPose();
            Lighting.setupFor3DItems();
            if (clip) g.disableScissor();
        }
    }

    /** Passes everything through, black: no colour, no hurt tint. */
    private record Black(VertexConsumer in) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            in.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            in.color(0, 0, 0, a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            in.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            in.overlayCoords(OverlayTexture.NO_OVERLAY);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            in.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            in.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            in.endVertex();
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light,
                           float nx, float ny, float nz) {
            in.vertex(x, y, z, 0f, 0f, 0f, a, u, v, OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            in.defaultColor(0, 0, 0, a);
        }

        @Override
        public void unsetDefaultColor() {
            in.unsetDefaultColor();
        }
    }

    /** Test log. */
    public static String debug() {
        return "slashCinema=" + (start >= 0) + " target=" + targetId + " age=" + (start >= 0 ? ticks - start : -1);
    }

    public static void clear() {
        start = -1;
        endAt = -1;
        targetId = -1;
    }
}
