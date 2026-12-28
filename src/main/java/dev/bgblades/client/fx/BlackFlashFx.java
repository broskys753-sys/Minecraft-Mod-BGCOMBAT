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
 * with red that shoot out of one point, his fist, any way by chance, never the same twice; as long as the blue blast (LIFE).
 * 0.217 (after a picture of the user's): drawn as with ink: now bent, now broken off at an angle, thick here and thin there, each edge for itself;
 * out of a bolt come strands that go back into it further on (a hole is left between them) and others that run out; loose bits beside it.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
final class BlackFlashFx {
    /** Ticks it lasts (the rings of the blue one last as long); how many bolts; ticks a bolt takes to reach out, to keep one shape. */
    private static final float LIFE = 11, REACH = 1.7f, SHAPE = 2f;
    private static final int BOLTS = 17;
    /** Steps between two of the points a line is led through. */
    private static final int FINE = 4;

    private record Flash(Vec3 at, double ground, float born, long seed) {}

    /** pts = where it goes (from the eye), left/right = how far the black reaches to either side; it is drawn while the bolt grows from 'from' to 'to' (0..1);
     *  ends = how many of its ends hang in the air (0 = it goes back into the bolt). */
    private record Path(List<Vec3> pts, double[] left, double[] right, float from, float to, int ends) {}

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
            for (Path p : bolt(f, cam, r, new Random(f.seed + i * 104729L + (long) (age / SHAPE) * 15485863L))) {
                float grown = Mth.clamp((age / REACH - p.from) / Math.max(0.08f, p.to - p.from), 0, 1);
                if (grown > 0) ribbon(out, pose, p, grown, thin, black);
            }
        }
        // the black over all of the red: where they cross there is one edge round them
        for (Vec3[] q : black) quad(out, pose, q, 5, 0, 3, 255, 255);
        BufferUploader.drawWithShader(out.end());
    }

    /** A bolt and all that belongs to it. r = what stays the same as long as it lives, w = its shape of the moment. */
    private static List<Path> bolt(Flash f, Vec3 cam, Random r, Random w) {
        List<Path> all = new ArrayList<>();
        Vec3 eye = f.at.subtract(cam).normalize(), dir = any(r);
        // (any way, but seldom straight at the eye or away from it: seen from the end it would be a knot)
        dir = dir.subtract(eye.scale(dir.dot(eye) * 0.5));
        dir = new Vec3(dir.x, dir.y < 0 ? dir.y * 0.7 : dir.y, dir.z).normalize();
        double len = 2.0 + 2.8 * r.nextDouble(), wide = 0.026 + 0.040 * r.nextDouble() * r.nextDouble() + 0.010 * r.nextDouble();
        List<Vec3> main = line(f, f.at, f.at.add(dir.scale(len)), 10 + r.nextInt(4), 0.80, eye, r, w);
        int n = main.size() - 1;
        double[] bulge = new double[n + 1];
        // strands that leave it and come back to it further on
        int loops = 3 + r.nextInt(3);
        for (int k = 0; k < loops; k++) {
            int a = 1 + r.nextInt(Math.max(1, (int) (n * 0.72))), b = Math.min(n - 2, a + 5 + r.nextInt(Math.max(1, n / 4)));
            if (b - a < 4) continue;
            Vec3 p = main.get(a), q = main.get(b);
            double gap = p.distanceTo(q), out = (r.nextBoolean() ? 1 : -1) * (0.28 + 0.34 * r.nextDouble()) * Math.min(gap, 0.8);
            Vec3 side = q.subtract(p).cross(eye);
            side = side.lengthSqr() < 1e-6 ? any(r) : side.normalize().add(any(r).scale(0.35));
            List<Vec3> lead = new ArrayList<>(List.of(p));
            int m = 3 + r.nextInt(2);
            for (int j = 1; j <= m; j++) {
                double u = j / (m + 1.0);
                lead.add(p.lerp(q, u + 0.10 * (r.nextDouble() - 0.5)).add(side.scale(out * Math.sin(Math.PI * u) * (0.6 + 0.8 * r.nextDouble()))).add(any(w).scale(gap * 0.06)));
            }
            lead.add(q);
            List<Vec3> pts = bend(f, lead, r, 0.65);
            double thick = wide * (0.35 + 0.5 * r.nextDouble());
            all.add(path(cam, pts, thick, a / (float) n, b / (float) n, null, r, w, 0));
            swell(bulge, a, 0.8);
            swell(bulge, b, 0.8);
        }
        // others that run out
        int forks = 2 + r.nextInt(3);
        for (int k = 0; k < forks; k++) {
            int a = 2 + r.nextInt(n - 4);
            Vec3 way = main.get(a + 1).subtract(main.get(a - 1)).normalize().add(any(r).scale(1.1)).normalize();
            double far = len * (0.12 + 0.30 * r.nextDouble());
            List<Vec3> pts = line(f, main.get(a), main.get(a).add(way.scale(far)), 5 + r.nextInt(3), 0.8, eye, r, w);
            float from = a / (float) n;
            all.add(path(cam, pts, wide * (0.35 + 0.35 * r.nextDouble()), from, Math.min(1.25f, from + 0.45f), null, r, w, 1));
            swell(bulge, a, 0.6);
            if (r.nextFloat() < 0.5f && pts.size() > 8) {
                int c = 3 + r.nextInt(pts.size() - 6);
                Vec3 on = pts.get(c + 1).subtract(pts.get(c)).normalize().add(any(r)).normalize();
                all.add(path(cam, line(f, pts.get(c), pts.get(c).add(on.scale(far * 0.45)), 4, 0.75, eye, r, w), wide * 0.3, from + 0.25f, from + 0.55f, null, r, w, 1));
            }
        }
        // loose bits beside it
        for (int k = r.nextInt(3); k > 0; k--) {
            int a = n / 3 + r.nextInt(n * 2 / 3);
            Vec3 p = main.get(a).add(any(r).scale(0.25 + 0.35 * r.nextDouble()));
            all.add(path(cam, line(f, p, p.add(any(r).add(dir).normalize().scale(0.18 + 0.35 * r.nextDouble())), 4, 0.75, eye, r, w), wide * 0.32, a / (float) n, a / (float) n + 0.2f, null, r, w, 2));
        }
        all.add(path(cam, main, wide, 0, 1, bulge, r, w, 1));
        return all;
    }

    /** Thicker round step 'at': where something leaves it, as ink runs together there. */
    private static void swell(double[] bulge, int at, double most) {
        for (int j = Math.max(0, at - 4); j <= Math.min(bulge.length - 1, at + 4); j++) bulge[j] = Math.max(bulge[j], most * Math.exp(-(j - at) * (j - at) / 4.0));
    }

    /** From a to b over n points thrown to all sides, some hardly, some far. */
    private static List<Vec3> line(Flash f, Vec3 a, Vec3 b, int n, double wild, Vec3 eye, Random r, Random w) {
        Vec3 all = b.subtract(a), dir = all.normalize();
        double step = all.length() / n;
        List<Vec3> lead = new ArrayList<>(List.of(a));
        for (int j = 1; j <= n; j++) {
            Vec3 o = any(r).add(any(w).scale(0.35));
            o = o.subtract(dir.scale(o.dot(dir))).subtract(eye.scale(o.dot(eye) * 0.4));
            double u = j == n ? 1 : (j + 0.55 * (r.nextDouble() - 0.5)) / n, k = j == n ? 0.25 : 0.25 + 1.15 * r.nextDouble();
            lead.add(a.add(all.scale(u)).add(o.scale(step * wild * k)));
        }
        return bend(f, lead, r, 0.45);
    }

    /** Through all the points: round where it may be (as often as 'round' says), at the others with a corner. */
    private static List<Vec3> bend(Flash f, List<Vec3> lead, Random r, double round) {
        int n = lead.size() - 1;
        Vec3[] m = new Vec3[n + 1];
        for (int j = 0; j <= n; j++) {
            double k = r.nextDouble() < round ? 0.8 + 0.7 * r.nextDouble() : 0.05;
            m[j] = lead.get(Math.min(n, j + 1)).subtract(lead.get(Math.max(0, j - 1))).scale(0.5 * k);
        }
        List<Vec3> q = new ArrayList<>();
        for (int j = 0; j < n; j++) for (int i = 0; i < (j == n - 1 ? FINE + 1 : FINE); i++) {
            double u = i / (double) FINE, uu = u * u, u3 = uu * u;
            Vec3 at = lead.get(j).scale(2 * u3 - 3 * uu + 1).add(m[j].scale(u3 - 2 * uu + u)).add(lead.get(j + 1).scale(3 * uu - 2 * u3)).add(m[j + 1].scale(u3 - uu));
            // (it runs along the ground, not into it)
            q.add(at.y < f.ground + 0.04 ? new Vec3(at.x, f.ground + 0.04, at.z) : at);
        }
        return q;
    }

    /** How thick it is all along: each side for itself, thick and thin by chance. An end in the air is a point. */
    private static Path path(Vec3 cam, List<Vec3> at, double wide, float from, float to, double[] bulge, Random r, Random w, int ends) {
        int n = at.size();
        List<Vec3> pts = new ArrayList<>(n);
        double[][] side = new double[2][n];
        for (Vec3 p : at) pts.add(p.subtract(cam));
        for (int s = 0; s < 2; s++) {
            double a = rough(r, w), b = rough(r, w);
            for (int j = 0; j < n; j++) {
                if (j > 0 && j % 3 == 0) {
                    a = b;
                    b = rough(r, w);
                }
                double u = j / (n - 1.0), k = Mth.lerp(j % 3 / 3.0, a, b);
                k *= ends == 0 ? 0.75 + 0.9 * (Math.exp(-j / 1.6) + Math.exp(-(n - 1 - j) / 1.6)) : 1 - Math.pow(u, 1.3) + (bulge == null ? 0.9 * Math.exp(-j / 1.6) : 0);
                if (bulge != null) k += bulge[j] * (1 - 0.6 * u);
                k *= tip(j, n, ends);
                // (near the eye no wall of black)
                side[s][j] = wide * k * Math.min(1, pts.get(j).length() / 3.4);
            }
        }
        return new Path(pts, side[0], side[1], from, to, ends);
    }

    /** 0 at an end that hangs in the air, 1 a little way in. */
    private static double tip(int j, int n, int ends) {
        double k = ends > 0 ? Math.min(1, (n - 1 - j) / 4.0) : 1;
        return ends > 1 ? Math.min(k, j / 3.0) : k;
    }

    private static double rough(Random r, Random w) {
        double k = r.nextDouble();
        return 0.35 + 1.25 * k * k + 0.25 * w.nextDouble();
    }

    private static Vec3 any(Random r) {
        double y = r.nextDouble() * 2 - 1, g = r.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - y * y);
        return new Vec3(Math.cos(g) * s, y, Math.sin(g) * s);
    }

    /** Turned to the eye: a red glow, a red edge; the black one is kept for later. */
    private static void ribbon(BufferBuilder out, PoseStack.Pose pose, Path p, float grown, float thin, List<Vec3[]> black) {
        double all = (p.pts.size() - 1) * grown;
        List<Vec3> q = new ArrayList<>();
        for (int j = 0; j < p.pts.size() && j <= all; j++) q.add(p.pts.get(j));
        int last = (int) all;
        if (all - last > 0.02 && last + 1 < p.pts.size()) q.add(p.pts.get(last).lerp(p.pts.get(last + 1), all - last));
        int n = q.size();
        if (n < 2) return;
        Vec3[] side = new Vec3[n];
        double[] l = new double[n], r = new double[n], shine = new double[n];
        for (int j = 0; j < n; j++) {
            Vec3 a = j > 0 ? across(q.get(j - 1), q.get(j)) : null, b = j < n - 1 ? across(q.get(j), q.get(j + 1)) : null;
            Vec3 s = a == null ? b : b == null ? a : a.add(b);
            if (s.lengthSqr() < 0.05) s = b;
            side[j] = s.normalize();
            // (while it grows it has a point too)
            double tip = grown < 1 ? tip(j, n, 1) : 1;
            shine[j] = (0.4 + 0.6 * thin) * Math.sqrt(Math.min(tip, tip(j, p.pts.size(), p.ends)));
            l[j] = p.left[j] * thin * tip;
            r[j] = p.right[j] * thin * tip;
        }
        for (int j = 0; j < n - 1; j++) {
            Vec3 a = q.get(j), b = q.get(j + 1);
            for (int s = 1; s >= -1; s -= 2) {
                Vec3 sa = side[j].scale(s), sb = side[j + 1].scale(s);
                double wa = s > 0 ? l[j] : r[j], wb = s > 0 ? l[j + 1] : r[j + 1], ga = glow(wa) * shine[j], gb = glow(wb) * shine[j + 1];
                // (nothing at its rim, strong at the black)
                quad(out, pose, new Vec3[]{a.add(sa.scale(wa + ga)), b.add(sb.scale(wb + gb)), b.add(sb.scale(wb + gb * 0.4)), a.add(sa.scale(wa + ga * 0.4))}, 255, 12, 34, 0, 75);
                quad(out, pose, new Vec3[]{a.add(sa.scale(wa + ga * 0.4)), b.add(sb.scale(wb + gb * 0.4)), b, a}, 255, 12, 34, 75, 235);
                quad(out, pose, new Vec3[]{a.add(sa.scale(wa * 1.12 + 0.008 * shine[j])), b.add(sb.scale(wb * 1.12 + 0.008 * shine[j + 1])), b, a}, 255, 16, 36, 255, 255);
            }
            black.add(new Vec3[]{a.add(side[j].scale(l[j])), b.add(side[j + 1].scale(l[j + 1])), b.subtract(side[j + 1].scale(r[j + 1])), a.subtract(side[j].scale(r[j]))});
        }
    }

    /** How far the red shines beyond 'w' of black. */
    private static double glow(double w) {
        return w * 0.9 + 0.085;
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
