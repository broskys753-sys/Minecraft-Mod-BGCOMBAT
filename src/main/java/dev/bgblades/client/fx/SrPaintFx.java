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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * 0.102: the painted effects of Seiran's Z (SrComboFx.play), copied from the user's video drawing by drawing: every piece is a sheet of drawings
 * (tools/srpaintgen.py) turned over at the speed of the video, one and a half a tick. Flat on purpose: strokes along an arc, bursts turned to the
 * eye, feathers standing on a point, beams.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
final class SrPaintFx {
    /** A sheet: cols x rows drawings, 'count' of them used. layer = what lies over what. */
    record Sheet(ResourceLocation tex, int cols, int rows, int count, int layer) {}

    static final Sheet STROKE_A = sheet("stroke_a", 1, 10, 10, 2), STROKE_B = sheet("stroke_b", 1, 10, 10, 2), STROKE_C = sheet("stroke_c", 1, 10, 10, 2),
            STAR = sheet("star", 3, 2, 6, 5), STAR_B = sheet("star_b", 3, 2, 6, 5), NOVA = sheet("nova", 3, 2, 6, 5), NOVA_B = sheet("nova_b", 3, 2, 6, 5),
            FAN = sheet("fan", 4, 2, 8, 4), SPRAY = sheet("spray", 4, 2, 8, 4), RUSH = sheet("rush", 1, 5, 5, 3), RUSH_B = sheet("rush_b", 1, 5, 5, 3),
            TONGUE = sheet("tongue", 1, 6, 6, 3), DUST = sheet("dust", 1, 6, 6, 1), WIND = sheet("wind", 1, 6, 6, 1), GLOW = sheet("glow", 1, 1, 1, 0);

    private enum Shape {ARC, FACE, UP, BEAM}

    /** ARC: round p in the plane (x, y), a..b radians, a = its radius, w = width. FACE: turned to the eye, w across, a = turn. UP: standing on p along x, a high, w wide.
     *  BEAM: from p to x, w wide. first = the drawing it starts from, pace = drawings a tick. */
    private record Piece(Shape shape, Sheet sheet, Vec3 p, Vec3 x, Vec3 y, float r, float a, float b, float w, float born, int first, float pace, float alpha, double floor) {
        Piece(Shape shape, Sheet sheet, Vec3 p, Vec3 x, Vec3 y, float r, float a, float b, float w, float born, int first, float pace, float alpha) {
            this(shape, sheet, p, x, y, r, a, b, w, born, first, pace, alpha, SrPaintFx.floor);
        }
    }

    private static final List<Piece> PIECES = new ArrayList<>();
    private static final float PACE = 1.5f;
    /** The height of the ground under the two (SrComboFx.paint): the paint runs along it, never into it. */
    static double floor = -1e9;
    private static ShaderInstance shader;
    private static boolean broken;

    private SrPaintFx() {}

    private static Sheet sheet(String name, int cols, int rows, int count, int layer) {
        return new Sheet(new ResourceLocation(BGBlades.MOD_ID, "textures/entity/sr_p_" + name + ".png"), cols, rows, count, layer);
    }

    static void clear() {
        PIECES.clear();
    }

    /** A stroke from angle a to a + sweep (degrees) round c; width = that of its head. */
    static void stroke(Sheet s, Vec3 c, Vec3 x, Vec3 y, double r, double a, double sweep, double width, float delay) {
        PIECES.add(new Piece(Shape.ARC, s, c, x, y, (float) r, (float) Math.toRadians(a), (float) Math.toRadians(sweep), (float) (width / 0.58), now() + delay, 0, PACE, 1f));
    }

    /** The same slower or from a later drawing (only its haze: from 6 on). */
    static void stroke(Sheet s, Vec3 c, Vec3 x, Vec3 y, double r, double a, double sweep, double width, float delay, int first, float pace, float alpha) {
        PIECES.add(new Piece(Shape.ARC, s, c, x, y, (float) r, (float) Math.toRadians(a), (float) Math.toRadians(sweep), (float) (width / 0.58), now() + delay, first, pace, alpha));
    }

    static void burst(Sheet s, Vec3 p, double size, double turn, float delay) {
        PIECES.add(new Piece(Shape.FACE, s, p, Vec3.ZERO, Vec3.ZERO, 0, (float) Math.toRadians(turn), 0, (float) size, now() + delay, 0, PACE, 1f));
    }

    /** The violet light a blow throws on what is round it. */
    static void light(Vec3 p, double size, float delay, float ticks) {
        PIECES.add(new Piece(Shape.FACE, GLOW, p, Vec3.ZERO, Vec3.ZERO, 0, 0, 0, (float) size, now() + delay, 0, 1f / ticks, 0.8f));
    }

    static void up(Sheet s, Vec3 root, Vec3 dir, double high, double wide, float delay) {
        PIECES.add(new Piece(Shape.UP, s, root, dir.normalize(), Vec3.ZERO, 0, (float) high, 0, (float) wide, now() + delay, 0, PACE, 1f));
    }

    static void beam(Sheet s, Vec3 from, Vec3 to, double wide, float delay) {
        PIECES.add(new Piece(Shape.BEAM, s, from, to, Vec3.ZERO, 0, 0, 0, (float) wide, now() + delay, 0, PACE, 1f));
    }

    private static float now() {
        return SrComboFx.now();
    }

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_paint"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] paint shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    // ================================================================== drawing
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || PIECES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        if (!ready()) return;
        float time = now() + event.getPartialTick();
        PIECES.removeIf(q -> drawing(q, time) >= q.sheet.count || q.born - time > 40);
        if (PIECES.isEmpty()) return;
        PIECES.sort(java.util.Comparator.comparingInt(q -> q.sheet.layer));
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        for (int i = 0; i < PIECES.size(); ) {
            Sheet s = PIECES.get(i).sheet;
            mc.getTextureManager().getTexture(s.tex).setFilter(true, false);
            RenderSystem.setShaderTexture(0, s.tex);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            BufferBuilder out = Tesselator.getInstance().getBuilder();
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (; i < PIECES.size() && PIECES.get(i).sheet == s; i++) if (time >= PIECES.get(i).born) draw(out, ps, cam, PIECES.get(i), time);
            BufferUploader.drawWithShader(out.end());
        }
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    private static float drawing(Piece q, float time) {
        return q.first + (time - q.born) * q.pace;
    }

    private static void draw(BufferBuilder out, PoseStack.Pose ps, Vec3 cam, Piece q, float time) {
        float at = drawing(q, time), al = q.alpha;
        int n = Mth.clamp((int) at, 0, q.sheet.count - 1);
        if (q.sheet == GLOW) al *= 1f - at;
        float u0 = (float) (n % q.sheet.cols) / q.sheet.cols, v0 = (float) (n / q.sheet.cols) / q.sheet.rows, du = 1f / q.sheet.cols, dv = 1f / q.sheet.rows;
        switch (q.shape) {
            case ARC -> {
                // thrown round in half a tick
                float head = q.first > 0 ? 1f : Mth.clamp(0.45f + (time - q.born) * 1.1f, 0f, 1f);
                Vec3 pn = q.x.cross(q.y).normalize(), pi = null, po = null, was = null;
                int seg = 128;
                for (int i = 0; i <= seg; i++) {
                    float s = (float) i / seg;
                    double th = q.a + q.b * s * head, cs = Math.cos(th), sn = Math.sin(th);
                    Vec3 o = q.x.scale(cs).add(q.y.scale(sn)), run = q.y.scale(cs).subtract(q.x.scale(sn)), mid = q.p.add(o.scale(q.r)).subtract(cam);
                    // its width across the line of sight, its inside always on the inside
                    Vec3 w = run.cross(mid).normalize();
                    if (was == null ? w.dot(o) < 0 : w.dot(was) < 0) w = w.scale(-1);
                    was = w;
                    w = w.add(pn.scale(0.15 * Math.signum(w.dot(pn)))).normalize().scale(q.w * 0.5);
                    Vec3 a = above(mid.subtract(w), q, cam, 0.03), b = above(mid.add(w), q, cam, 0.05);
                    if (pi != null) quad(out, ps, pi, po, b, a, u0 + du * (i - 1f) / seg, u0 + du * s, v0, v0 + dv, al);
                    pi = a;
                    po = b;
                }
            }
            case FACE -> {
                Vec3 m = q.p.subtract(cam), view = m.normalize(), ax = view.cross(new Vec3(0, 1, 0.001)).normalize(), ay = ax.cross(view).normalize();
                double cs = Math.cos(q.a) * q.w * 0.5, sn = Math.sin(q.a) * q.w * 0.5;
                Vec3 x = ax.scale(cs).add(ay.scale(sn)), y = ay.scale(cs).subtract(ax.scale(sn));
                // nearer to the eye and smaller by as much: the same picture, but before the bodies and the ground it lands on
                double low = q.p.y - 0.36 * q.w, near = 1 - Math.min(0.6 / m.length(), 0.3);
                if (low < q.floor && cam.y > q.floor + 0.1) near = Math.min(near, Math.max(0.5, (cam.y - q.floor) / (cam.y - low)));
                m = m.scale(near);
                x = x.scale(near);
                y = y.scale(near);
                quad(out, ps, m.subtract(x).add(y), m.subtract(x).subtract(y), m.add(x).subtract(y), m.add(x).add(y), u0, u0 + du, v0, v0 + dv, al);
            }
            case UP -> {
                Vec3 m = q.p.subtract(cam), side = q.x.cross(m);
                side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize().scale(q.w * 0.5);
                Vec3 top = m.add(q.x.scale(q.a));
                quad(out, ps, top.subtract(side), m.subtract(side), m.add(side), top.add(side), u0, u0 + du, v0, v0 + dv, al);
            }
            case BEAM -> {
                Vec3 a = q.p.subtract(cam), b = q.x.subtract(cam), side = b.subtract(a).cross(a.add(b));
                if (side.lengthSqr() < 1e-6) return;
                side = side.normalize().scale(q.w * 0.5);
                quad(out, ps, a.subtract(side), a.add(side), b.add(side), b.subtract(side), u0, u0 + du, v0, v0 + dv, al);
            }
        }
    }

    private static Vec3 above(Vec3 p, Piece q, Vec3 cam, double by) {
        // (flattened little by little as it comes down, or the stroke would bend at a corner)
        double y = q.floor + by - cam.y, h = p.y - y, k = 0.25;
        return h < k && h > -1.5 ? new Vec3(p.x, y + k * Math.exp(h / k - 1), p.z) : p;
    }

    /** a (u0, v0), b (u0, v1), c (u1, v1), d (u1, v0). */
    private static void quad(BufferBuilder out, PoseStack.Pose ps, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float v0, float v1, float al) {
        v(out, ps, a, u0, v0, al);
        v(out, ps, b, u0, v1, al);
        v(out, ps, c, u1, v1, al);
        v(out, ps, d, u1, v0, al);
    }

    private static void v(BufferBuilder out, PoseStack.Pose ps, Vec3 p, float u, float v, float al) {
        out.vertex(ps.pose(), (float) p.x, (float) p.y, (float) p.z).uv(u, v).color(1f, 1f, 1f, Mth.clamp(al, 0f, 1f)).endVertex();
    }
}
