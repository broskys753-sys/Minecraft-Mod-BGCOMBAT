package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The dark wings (ability 4), drawn from the chest in Epic Fight's model space: two big black demon wings out of the
 * upper back - a jointed arm (shoulder, elbow, wrist with a claw) and four long fingers spreading from the wrist, the
 * black leather stretched between them in scalloped panels down to the waist. They unfurl, beat, sweep back and
 * fold as {@link ClientWings#pose} says. Darkness hangs on them: a smoky black rim along the trailing edges and a
 * faint dark violet glow, and (ClientWings) black mist and violet sparks falling off the edges.
 */
public final class WingsRenderer {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/wings.png");
    private static final ResourceLocation AURA_TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kama_aura.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final Vec3 UP0 = new Vec3(0, 1, 0);
    private static final float U_MEM0 = 0.02f, U_MEM1 = 0.44f, U_WHITE = 30.5f / 64f, U_BONE0 = 0.53f, U_BONE1 = 0.97f;

    /** The wing in its own plane (x out from the back, y up), spread, in blocks: shoulder, elbow, wrist, 4 finger
     *  tips (top to bottom), the foot of the membrane at the waist. */
    private static final double[][] P = {
            {0.0, 0.0}, {0.62, 0.42}, {1.12, 0.62},
            {2.35, 1.05}, {2.25, 0.28}, {1.85, -0.48}, {1.20, -1.02},
            {0.18, -0.78}};
    private static final int S = 0, E = 1, W = 2, T1 = 3, T2 = 4, T3 = 5, T4 = 6, B = 7;

    /** Entity id -> points on the wings' trailing edges (world), last drawn: where the darkness falls off. */
    private static final Map<Integer, List<Vec3>> EDGES = new HashMap<>();

    private WingsRenderer() {}

    /** A random point on a trailing edge of e's wings (world), or null. */
    public static Vec3 edge(LivingEntity e, RandomSource r) {
        List<Vec3> l = EDGES.get(e.getId());
        return l == null || l.isEmpty() ? null : l.get(r.nextInt(l.size()));
    }

    private record Glow(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a, boolean emissive) {}

    static void draw(LivingEntityPatch<?> patch, LivingEntity e, PoseStack poseStack, MultiBufferSource buffer, int light,
                     OpenMatrix4f[] poses, float partial, Armature armature) {
        ClientWings.WingPose wp = ClientWings.pose(e, partial);
        if (wp == null || wp.scale() < 0.02f) {
            EDGES.remove(e.getId());
            return;
        }
        Joint j = armature.searchJointByName("Chest");
        OpenMatrix4f m = BladeRenderer.jointMatrix(armature, poses, "Chest"), d = BladeRenderer.delta(armature, poses, "Chest");
        if (j == null || m == null || d == null) return;
        Vec3 right0 = BladeRenderer.restRight(armature);
        Vec3 fwd0 = UP0.cross(right0).normalize();
        Vec3 U = BladeRenderer.dir(d, UP0), F = BladeRenderer.dir(d, fwd0), R = BladeRenderer.dir(d, right0);
        if (U == null || F == null || R == null) return;
        PoseStack.Pose ps = poseStack.last();
        OpenMatrix4f model = patch.getModelMatrix(partial);
        Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX));
        List<Glow> glow = new ArrayList<>();
        List<Vec3> edges = new ArrayList<>();
        float time = e.tickCount + partial;
        for (int side = 0; side < 2; side++) {
            double sg = side == 0 ? 1 : -1;
            Vec3 out = R.scale(sg);
            Vec3 root = BladeRenderer.pos(m).add(U.scale(0.28)).subtract(F.scale(0.17)).add(out.scale(0.1));
            Vec3[] q = new Vec3[P.length];
            for (int i = 0; i < P.length; i++) q[i] = place(P[i], i, root, out, U, F, wp);
            // the membrane: fan panels from the wrist between the fingers, scalloped trailing edges, and the inner
            // panel from the arm down to the waist
            int[][] fan = {{T1, T2}, {T2, T3}, {T3, T4}};
            for (int[] f : fan) {
                Vec3 a = q[f[0]], b = q[f[1]], mid = a.add(b).scale(0.5);
                Vec3 sc = mid.add(q[W].subtract(mid).scale(0.22)); // scallop: the edge pulled in between the fingers
                tri(vc, ps, q[W], a, sc, light, 0.0f, 0.7f);
                tri(vc, ps, q[W], sc, b, light, 0.3f, 1.0f);
                edgeGlow(glow, edges, a, sc, q[W], out, wp, time, model, base);
                edgeGlow(glow, edges, sc, b, q[W], out, wp, time, model, base);
            }
            Vec3 sc4 = q[T4].add(q[B]).scale(0.5).add(q[E].subtract(q[T4].add(q[B]).scale(0.5)).scale(0.2));
            tri(vc, ps, q[W], q[T4], q[E], light, 0.2f, 0.6f);
            tri(vc, ps, q[E], q[T4], sc4, light, 0.4f, 0.8f);
            tri(vc, ps, q[E], sc4, q[B], light, 0.5f, 0.9f);
            tri(vc, ps, q[S], q[E], q[B], light, 0.6f, 1.0f);
            edgeGlow(glow, edges, q[T4], sc4, q[E], out, wp, time, model, base);
            edgeGlow(glow, edges, sc4, q[B], q[E], out, wp, time, model, base);
            // the bones: arm, fingers, a claw at the wrist and at each tip
            double k = wp.scale();
            bone(vc, ps, q[S], q[E], 0.07 * k, 0.055 * k, U, light);
            bone(vc, ps, q[E], q[W], 0.055 * k, 0.045 * k, U, light);
            for (int t : new int[]{T1, T2, T3, T4}) bone(vc, ps, q[W], q[t], 0.035 * k, 0.008 * k, U, light);
            Vec3 clawDir = q[W].subtract(q[E]).normalize().add(U.scale(0.6)).normalize();
            bone(vc, ps, q[W], q[W].add(clawDir.scale(0.22 * k)).add(F.scale(0.04 * k)), 0.03 * k, 0.002, U, light);
            bone(vc, ps, q[B].add(U.scale(0.02)), q[B].subtract(U.scale(0.12 * k)).subtract(F.scale(0.05 * k)), 0.02 * k, 0.002, U, light);
            // the dark violet glow along the arm (the leading edge)
            Vec3 lead0 = q[S], lead1 = q[W];
            Vec3 upN = U.scale(0.09 * k * flick(time, side));
            glow.add(new Glow(lead0.subtract(upN), lead1.subtract(upN), lead1.add(upN), lead0.add(upN), 0.30f, 0.04f, 0.46f, 0.28f, true));
        }
        EDGES.put(e.getId(), edges);
        if (!glow.isEmpty()) {
            VertexConsumer gd = buffer.getBuffer(RenderType.entityTranslucent(AURA_TEX));
            for (Glow g : glow) if (!g.emissive) glowQuad(gd, ps, g);
            VertexConsumer ge = buffer.getBuffer(RenderType.entityTranslucentEmissive(AURA_TEX));
            for (Glow g : glow) if (g.emissive) glowQuad(ge, ps, g);
        }
    }

    /** A point of the wing placed in the body: folded (spread), beaten (flap), swept back, a little cupped. */
    private static Vec3 place(double[] p, int i, Vec3 root, Vec3 out, Vec3 U, Vec3 F, ClientWings.WingPose wp) {
        double s = wp.spread(), k = wp.scale();
        double x = p[0] * (0.32 + 0.68 * s), y = p[1] * (0.75 + 0.25 * s);
        double r = Math.hypot(x, y);
        // folded wings hang down along the back; the beat turns the whole wing about the shoulder, the far end more
        double ang = Math.toRadians(wp.flap() * (1 + 0.25 * Math.min(1, r / 2.2)) - (1 - s) * 62);
        double cx = x * Math.cos(ang) - y * Math.sin(ang), cy = x * Math.sin(ang) + y * Math.cos(ang);
        double sw = Math.toRadians(wp.sweep() + 14);
        Vec3 o2 = out.scale(Math.cos(sw)).subtract(F.scale(Math.sin(sw)));
        double cup = -0.10 * r * r / 2.2 - (1 - s) * 0.18 * r;
        return root.add(o2.scale(cx * k)).add(U.scale(cy * k)).add(F.scale(cup * k));
    }

    private static double flick(float time, int i) {
        return 1 + 0.2 * Math.sin(time * 0.8 + i * 1.9) + 0.1 * Math.sin(time * 2.1 + i);
    }

    /** The smoky black rim of a trailing edge a-b (out from the wing, away from c), and the edge recorded for the mist. */
    private static void edgeGlow(List<Glow> glow, List<Vec3> edges, Vec3 a, Vec3 b, Vec3 c, Vec3 out, ClientWings.WingPose wp,
                                 float time, OpenMatrix4f model, Vec3 base) {
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 away = mid.subtract(c);
        if (away.lengthSqr() < 1e-6) return;
        away = away.normalize();
        double w = 0.22 * wp.scale() * flick(time, (int) (mid.x * 7 + mid.y * 5));
        Vec3 in = away.scale(-0.05);
        glow.add(new Glow(a.add(in), b.add(in), b.add(away.scale(w)), a.add(away.scale(w)), 0.01f, 0.0f, 0.02f, 0.85f, false));
        glow.add(new Glow(a.add(in), b.add(in), b.add(away.scale(w * 0.45)), a.add(away.scale(w * 0.45)), 0.22f, 0.03f, 0.34f, 0.22f, true));
        edges.add(BladeRenderer.toWorld(model, base, a.lerp(b, 0.25)));
        edges.add(BladeRenderer.toWorld(model, base, a.lerp(b, 0.75)));
    }

    private static void tri(VertexConsumer vc, PoseStack.Pose ps, Vec3 a, Vec3 b, Vec3 c, int light, float v0, float v1) {
        Vec3 n = b.subtract(a).cross(c.subtract(a));
        n = n.lengthSqr() < 1e-10 ? UP0 : n.normalize();
        vert(vc, ps, a, U_MEM0, v0, n, 0.9f, light);
        vert(vc, ps, b, U_MEM1, v0, n, 1f, light);
        vert(vc, ps, c, U_MEM1, v1, n, 1f, light);
        vert(vc, ps, c, U_MEM1, v1, n, 1f, light);
    }

    /** A tapering hexagonal bone a -> b. */
    private static void bone(VertexConsumer vc, PoseStack.Pose ps, Vec3 a, Vec3 b, double ra, double rb, Vec3 ref, int light) {
        Vec3 ax = b.subtract(a);
        if (ax.lengthSqr() < 1e-8) return;
        ax = ax.normalize();
        Vec3 x = ref.subtract(ax.scale(ax.dot(ref)));
        if (x.lengthSqr() < 1e-6) x = ax.cross(new Vec3(0, 0, 1));
        x = x.normalize();
        Vec3 y = ax.cross(x).normalize();
        int sides = 6;
        for (int k = 0; k < sides; k++) {
            double a0 = Math.PI * 2 * k / sides, a1 = Math.PI * 2 * (k + 1) / sides;
            Vec3 d0 = x.scale(Math.cos(a0)).add(y.scale(Math.sin(a0))), d1 = x.scale(Math.cos(a1)).add(y.scale(Math.sin(a1)));
            float u0 = U_BONE0 + (U_BONE1 - U_BONE0) * k / sides, u1 = U_BONE0 + (U_BONE1 - U_BONE0) * (k + 1) / sides;
            Vec3 n = d0.add(d1).normalize();
            vert(vc, ps, a.add(d0.scale(ra)), u0, 0.1f, n, 1f, light);
            vert(vc, ps, a.add(d1.scale(ra)), u1, 0.1f, n, 1f, light);
            vert(vc, ps, b.add(d1.scale(rb)), u1, 0.9f, n, 1f, light);
            vert(vc, ps, b.add(d0.scale(rb)), u0, 0.9f, n, 1f, light);
        }
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose ps, Vec3 p, float u, float v, Vec3 n, float c, int light) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        vc.vertex(mm, (float) p.x, (float) p.y, (float) p.z).color(c, c, c, 1f).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    private static void glowQuad(VertexConsumer vc, PoseStack.Pose ps, Glow q) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3[] p = {q.p0, q.p1, q.p2, q.p3};
        float[] u = {0.1f, 0.6f, 0.6f, 0.1f}, v = {0.5f, 0.5f, 0f, 0f};
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                vc.vertex(mm, (float) p[i].x, (float) p[i].y, (float) p[i].z).color(q.r, q.g, q.b, q.a).uv(u[i], v[i])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nm, 0f, 1f, 0f).endVertex();
            }
        }
    }
}
