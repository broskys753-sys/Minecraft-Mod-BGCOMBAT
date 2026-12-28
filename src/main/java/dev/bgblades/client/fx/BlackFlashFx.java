package dev.bgblades.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 0.216 (the user's wish): the lightning the X of Gojo ends in now and then (combat/BlackFlash) instead of the blue blast: black bolts edged
 * with red that shoot out of one point, his fist, any way by chance, crooked, forked, never the same twice; as long as the blue blast (LIFE).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
final class BlackFlashFx {
    /** Ticks it lasts (the rings of the blue one last as long); how many bolts; ticks a bolt takes to reach out, to keep one shape. */
    private static final float LIFE = 11, REACH = 1.5f, SHAPE = 1.6f;
    private static final int BOLTS = 30;

    private record Flash(Vec3 at, double ground, float born, long seed) {}

    /** pts = where it goes; from = the part of its own time after which it sets out (a fork: once the bolt has got there). */
    private record Path(List<Vec3> pts, double wide, float from) {}

    private static final List<Flash> ALL = new ArrayList<>();

    private BlackFlashFx() {}

    static void add(Vec3 at, double ground, long seed) {
        ALL.add(new Flash(at, ground, GojoFx.now(), seed));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (ALL.isEmpty() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (Minecraft.getInstance().level == null) {
            ALL.clear();
            return;
        }
        float time = GojoFx.paced(event.getPartialTick());
        ALL.removeIf(f -> time - f.born > LIFE || time - f.born < -5);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose pose = event.getPoseStack().last();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        for (Flash f : ALL) if (!GojoVoidFx.parted(f.at)) draw(f, Math.max(0, time - f.born), cam, pose);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static void draw(Flash f, float t, Vec3 cam, PoseStack.Pose pose) {
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        List<Vec3[]> black = new ArrayList<>();
        for (int i = 0; i < BOLTS; i++) {
            Random r = new Random(f.seed * 31 + i * 7919L);
            // half of them at once, the others while it lasts; none outlives it
            float from = i < BOLTS / 2 ? r.nextFloat() * 1.2f : 1.2f + r.nextFloat() * (LIFE - 5.2f), life = Math.min(LIFE - from, 3.4f + 2.6f * r.nextFloat()), age = t - from;
            if (age <= 0 || age >= life) continue;
            float thin = Mth.clamp((life - age) / 1.6f, 0, 1);
            for (Path p : bolt(f, r, new Random(f.seed + i * 104729L + (long) (age / SHAPE) * 15485863L))) {
                float grown = Mth.clamp((age / REACH - p.from) / Math.max(0.15f, 1 - p.from), 0, 1);
                if (grown > 0) ribbon(out, pose, cam, p, grown, thin, black);
            }
        }
        // the black over all of the red: where they cross there is one edge round them
        for (Vec3[] q : black) quad(out, pose, q, 5, 0, 3, 255, 255);
        BufferUploader.drawWithShader(out.end());
    }

    /** A bolt and its forks. r = what stays the same as long as it lives, w = its shape of the moment. */
    private static List<Path> bolt(Flash f, Random r, Random w) {
        List<Path> all = new ArrayList<>();
        double up = r.nextDouble() * 1.75 - 0.75, g = r.nextDouble() * Math.PI * 2, flat = Math.sqrt(Math.max(0, 1 - up * up));
        Vec3 dir = new Vec3(Math.cos(g) * flat, up, Math.sin(g) * flat);
        double len = 1.7 + 2.9 * r.nextDouble(), wide = 0.022 + 0.036 * r.nextDouble();
        List<Vec3> main = crooked(f, f.at, dir, len, 11, w);
        all.add(new Path(main, wide, 0));
        for (int j = 2; j < 10; j++) {
            if (r.nextDouble() > 0.42) continue;
            Vec3 way = main.get(j + 1).subtract(main.get(j)).normalize().add(any(r).scale(0.95)).normalize();
            all.add(new Path(crooked(f, main.get(j), way, len * (1 - j / 11.0) * (0.45 + 0.45 * r.nextDouble()) + 0.25, 5, w), wide * 0.62 * (1 - j / 14.0), j / 11f * 0.8f));
        }
        return all;
    }

    /** From p on along 'dir', thrown to one side and the other. */
    private static List<Vec3> crooked(Flash f, Vec3 p, Vec3 dir, double len, int n, Random w) {
        List<Vec3> q = new ArrayList<>();
        q.add(p);
        for (int j = 1; j <= n; j++) {
            Vec3 o = any(w);
            o = o.subtract(dir.scale(o.dot(dir)));
            Vec3 at = p.add(dir.scale(len * (j + (j < n ? 0.5 * (w.nextDouble() - 0.5) : 0)) / n)).add(o.scale(j == n ? len * 0.05 : len / n * 0.75));
            // (it runs along the ground, not into it)
            q.add(at.y < f.ground + 0.04 ? new Vec3(at.x, f.ground + 0.04, at.z) : at);
        }
        return q;
    }

    private static Vec3 any(Random r) {
        double y = r.nextDouble() * 2 - 1, g = r.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - y * y);
        return new Vec3(Math.cos(g) * s, y, Math.sin(g) * s);
    }

    /** Turned to the eye: a red haze, a red edge; the black one is kept for later. */
    private static void ribbon(BufferBuilder out, PoseStack.Pose pose, Vec3 cam, Path p, float grown, float thin, List<Vec3[]> black) {
        double all = (p.pts.size() - 1) * grown;
        List<Vec3> q = new ArrayList<>();
        for (int j = 0; j < p.pts.size() && j <= all; j++) q.add(p.pts.get(j).subtract(cam));
        int last = (int) all;
        if (all - last > 0.02 && last + 1 < p.pts.size()) q.add(p.pts.get(last).lerp(p.pts.get(last + 1), all - last).subtract(cam));
        int n = q.size();
        if (n < 2) return;
        Vec3[] side = new Vec3[n];
        double[] w = new double[n];
        for (int j = 0; j < n; j++) {
            Vec3 a = j > 0 ? across(q.get(j - 1), q.get(j)) : null, b = j < n - 1 ? across(q.get(j), q.get(j + 1)) : null;
            Vec3 s = a == null ? b : b == null ? a : a.add(b);
            if (s.lengthSqr() < 1e-4) s = b;
            s = s.normalize();
            double turn = a == null || b == null ? 1 : Mth.clamp(1 / Math.max(0.3, s.dot(b)), 1, 1.7);
            side[j] = s.scale(turn);
            // to a point at its end; right before the eye no wall of black
            w[j] = p.wide * thin * (1 - 0.92 * j / (n - 1.0)) * Math.min(1, q.get(j).length() / 1.6);
        }
        for (int j = 0; j < n - 1; j++) {
            Vec3 a = q.get(j), b = q.get(j + 1), sa = side[j], sb = side[j + 1];
            double ra = edge(w[j]), rb = edge(w[j + 1]), ha = ra * 2.6 + 0.02, hb = rb * 2.6 + 0.02;
            // (the haze: nothing at its rim)
            quad(out, pose, new Vec3[]{a.add(sa.scale(ha)), b.add(sb.scale(hb)), b.add(sb.scale(rb * 0.8)), a.add(sa.scale(ra * 0.8))}, 255, 20, 30, 0, 120);
            quad(out, pose, new Vec3[]{a.subtract(sa.scale(ha)), b.subtract(sb.scale(hb)), b.subtract(sb.scale(rb * 0.8)), a.subtract(sa.scale(ra * 0.8))}, 255, 20, 30, 0, 120);
            quad(out, pose, strip(a, b, sa, sb, ra, rb), 255, 22, 34, 255, 255);
            black.add(strip(a, b, sa, sb, w[j], w[j + 1]));
        }
    }

    /** How far the red reaches from the middle of a bolt with 'w' of black. */
    private static double edge(double w) {
        return w * 1.5 + 0.007;
    }

    private static Vec3[] strip(Vec3 a, Vec3 b, Vec3 sa, Vec3 sb, double wa, double wb) {
        return new Vec3[]{a.add(sa.scale(wa)), b.add(sb.scale(wb)), b.subtract(sb.scale(wb)), a.subtract(sa.scale(wa))};
    }

    private static Vec3 across(Vec3 a, Vec3 b) {
        Vec3 s = b.subtract(a).cross(a.add(b));
        return s.lengthSqr() < 1e-10 ? new Vec3(0, 1, 0) : s.normalize();
    }

    /** al0 = at its first two corners, al1 = at the others. */
    private static void quad(BufferBuilder out, PoseStack.Pose pose, Vec3[] q, int r, int g, int b, int al0, int al1) {
        for (int i = 0; i < 4; i++) out.vertex(pose.pose(), (float) q[i].x, (float) q[i].y, (float) q[i].z).color(r, g, b, i < 2 ? al0 : al1).endVertex();
    }
}
