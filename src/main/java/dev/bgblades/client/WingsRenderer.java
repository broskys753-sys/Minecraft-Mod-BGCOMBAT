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
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The dark wings (ability 4): two huge crow wings out of the upper back, a deep night black with the blue-violet
 * sheen of a crow's feathers. Each wing is a jointed arm - shoulder, elbow, wrist, hand - carrying the feathers as a
 * crow's: ten long primaries fanned from the hand, twelve secondaries along the forearm, tertials and scapulars by the
 * body, two rows of coverts over the bases. They beat like a bird's (ClientWings gives the beat's phase): stretched
 * out on the downstroke, half folded on the upstroke with the primaries parted like fingers; the far joints lag
 * behind the near ones, so each beat runs out along the wing as a wave; the feathers bend under the air and flutter.
 * In the dive they are swept back along the body. The darkness: a smoky black rim on the trailing edge, a faint
 * night-blue shimmer on the leading edge, and (ClientWings) feathers, black mist and blue sparks falling off them.
 */
public final class WingsRenderer {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/wings.png");
    private static final ResourceLocation AURA_TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kama_aura.png");
    private static final ResourceLocation FIRE_TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/wing_flame.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final Vec3 UP0 = new Vec3(0, 1, 0);
    // texture columns
    private static final float PRI0 = 0.005f, PRI1 = 0.245f, SEC0 = 0.255f, SEC1 = 0.495f, COV0 = 0.505f, COV1 = 0.745f, SKIN0 = 0.76f, SKIN1 = 0.99f;
    // the arm (blocks, at full size)
    private static final double L_HUM = 0.62, L_FORE = 0.92, L_HAND = 0.86;

    private static final Map<Integer, List<Vec3>> EDGES = new HashMap<>();
    private static final Map<Integer, List<Vec3>> TIPS = new HashMap<>();
    private static final Map<Integer, List<Vec3>> LEAD = new HashMap<>();
    private static final Map<Integer, List<Vec3>> SURF = new HashMap<>();

    private WingsRenderer() {}

    /** A random point on the trailing edge of e's wings (world), or null. */
    public static Vec3 edge(LivingEntity e, RandomSource r) {
        List<Vec3> l = EDGES.get(e.getId());
        return l == null || l.isEmpty() ? null : l.get(r.nextInt(l.size()));
    }

    /** A random point on the leading (top) edge of e's wings (world), or null. */
    public static Vec3 lead(LivingEntity e, RandomSource r) {
        List<Vec3> l = LEAD.get(e.getId());
        return l == null || l.isEmpty() ? null : l.get(r.nextInt(l.size()));
    }

    /** A random point on the upper face of e's wings, over the feathers (world), or null. */
    public static Vec3 surface(LivingEntity e, RandomSource r) {
        List<Vec3> l = SURF.get(e.getId());
        return l == null || l.isEmpty() ? null : l.get(r.nextInt(l.size()));
    }

    /** The two wingtips of e (world), last drawn (empty if none). */
    public static List<Vec3> tips(LivingEntity e) {
        List<Vec3> l = TIPS.get(e.getId());
        return l == null ? List.of() : l;
    }

    /** Where a feather can carry on into a black flame: near its tip (model space), its direction there, the wing's
     *  normal, the feather's length and width, and an id for its own flicker. */
    private record Tip(Vec3 base, Vec3 dir, Vec3 n, double len, double w, int id) {}

    private record Glow(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a, boolean emissive) {}

    static void draw(LivingEntityPatch<?> patch, LivingEntity e, PoseStack poseStack, MultiBufferSource buffer, int light,
                     OpenMatrix4f[] poses, float partial, Armature armature) {
        ClientWings.WingPose wp = ClientWings.pose(e, partial);
        if (wp == null || wp.scale() < 0.02f) {
            EDGES.remove(e.getId());
            TIPS.remove(e.getId());
            LEAD.remove(e.getId());
            SURF.remove(e.getId());
            return;
        }
        OpenMatrix4f m = BladeRenderer.jointMatrix(armature, poses, "Chest"), d = BladeRenderer.delta(armature, poses, "Chest");
        if (m == null || d == null) return;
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
        List<Vec3> tips = new ArrayList<>();
        List<Vec3> lead = new ArrayList<>(), surf = new ArrayList<>();
        List<Tip> fires = new ArrayList<>();
        float time = e.tickCount + partial;
        for (int side = 0; side < 2; side++) {
            Vec3 out = R.scale(side == 0 ? 1 : -1);
            // about the beat axis (forward) the two wings turn opposite ways, so both rise together
            Vec3 axis = side == 0 ? F.scale(-1) : F;
            Vec3 root = BladeRenderer.pos(m).add(U.scale(0.3)).subtract(F.scale(0.18)).add(out.scale(0.12));
            Vec3 tip = wing(vc, ps, glow, edges, lead, surf, fires, root, out, axis, U, F, wp, time, side, light, model, base);
            tips.add(BladeRenderer.toWorld(model, base, tip));
        }
        EDGES.put(e.getId(), edges);
        TIPS.put(e.getId(), tips);
        LEAD.put(e.getId(), lead);
        SURF.put(e.getId(), surf);
        if (!glow.isEmpty()) {
            VertexConsumer gd = buffer.getBuffer(RenderType.entityTranslucent(AURA_TEX));
            for (Glow g : glow) if (!g.emissive) glowQuad(gd, ps, g);
            VertexConsumer ge = buffer.getBuffer(RenderType.entityTranslucentEmissive(AURA_TEX));
            for (Glow g : glow) if (g.emissive) glowQuad(ge, ps, g);
        }
        if (!fires.isEmpty()) drawFlames(buffer.getBuffer(RenderType.entityTranslucent(FIRE_TEX)), ps, fires, time);
    }

    /**
     * The black flames on the wings: most of the primaries and secondaries carry on past their tips into a tongue of
     * black fire, the same way the feather points - its prolongation - lying in the wing's plane. Each tongue waves
     * on its own beat, lengthens and shortens, now and then throws a smaller lick to one side; a violet-black glow
     * round it and a very dark violet core low down.
     */
    private static void drawFlames(VertexConsumer vc, PoseStack.Pose ps, List<Tip> tips, float time) {
        for (Tip t : tips) {
            double h0 = hash(t.id);
            if (h0 < 0.15) continue;                                   // not every feather burns
            double L = t.len * (0.38 + 0.24 * hash(t.id * 3 + 1)) * (0.88 + 0.12 * Math.sin(time * 0.5 + t.id));
            double W = t.w * 0.5 * (0.55 + 0.25 * hash(t.id * 5 + 2));
            double ph = time * 0.35 + h0 * Math.PI * 2;
            double curl = (hash(t.id * 7 + 3) < 0.5 ? -1 : 1) * (0.3 + 0.7 * hash(t.id * 11 + 4));
            Vec3 side = t.n.cross(t.dir);
            if (side.lengthSqr() < 1e-8) continue;
            side = side.normalize();
            tongue(vc, ps, t.base, t.dir, side, t.n, L * 1.12, W * 1.5, ph, curl, 1, 1f);   // glow
            tongue(vc, ps, t.base, t.dir, side, t.n, L, W, ph, curl, 0, 1f);                // body
            if (hash(t.id * 13 + 5) < 0.45) {                                                  // a side lick
                double ang = (hash(t.id * 17 + 6) < 0.5 ? -1 : 1) * Math.toRadians(12 + 13 * hash(t.id * 19 + 7));
                Vec3 d2 = t.dir.scale(Math.cos(ang)).add(side.scale(Math.sin(ang))).normalize();
                Vec3 s2 = t.n.cross(d2).normalize();
                tongue(vc, ps, t.base, d2, s2, t.n, L * 0.55, W * 0.6, ph + 1.3, -curl, 0, 0.95f);
            }
            tongue(vc, ps, t.base, t.dir, side, t.n, L * 0.55, W * 0.45, ph, curl * 0.6, 2, 1f);  // core
        }
    }

    /** One wavy tongue as a strip: from base along d, swaying across (side) in the wing's plane; row 0 body, 1 glow, 2 core. */
    private static void tongue(VertexConsumer vc, PoseStack.Pose ps, Vec3 base, Vec3 d, Vec3 side, Vec3 n, double L, double W,
                               double ph, double curl, int row, float alpha) {
        int segs = 8;
        float v0 = row / 3f + 0.004f, v1 = (row + 1) / 3f - 0.004f;
        Vec3 pl = null, pr = null;
        float pu = 0;
        Vec3 lift = n.scale(0.004 * (row == 1 ? -1 : row == 2 ? 2 : 1));   // glow just under, core just over the body
        for (int i = 0; i <= segs; i++) {
            double s = i / (double) segs;
            double off = W * 0.9 * Math.sin(2.04 * s + ph) * s + curl * L * 0.22 * Math.pow(s, 2.2);
            Vec3 c = base.add(d.scale(L * s)).add(side.scale(off)).add(lift);
            double hw = W * Math.pow(1 - s, 0.85) * Math.min(1, 0.55 + s * 2.5) + 1e-4;
            Vec3 l = c.subtract(side.scale(hw)), r = c.add(side.scale(hw));
            float u = (float) s;
            if (pl != null) {
                flameVert(vc, ps, pl, pu, v0, alpha, n);
                flameVert(vc, ps, pr, pu, v1, alpha, n);
                flameVert(vc, ps, r, u, v1, alpha, n);
                flameVert(vc, ps, l, u, v0, alpha, n);
            }
            pl = l; pr = r; pu = u;
        }
    }

    private static double hash(int i) {
        long x = i * 0x9E3779B97F4A7C15L;
        x ^= x >>> 29; x *= 0xBF58476D1CE4E5B9L; x ^= x >>> 32;
        return (x >>> 11) * 0x1.0p-53;
    }

    private static void flameVert(VertexConsumer vc, PoseStack.Pose ps, Vec3 p, float u, float v, float a, Vec3 n) {
        vc.vertex(ps.pose(), (float) p.x, (float) p.y, (float) p.z).color(1f, 1f, 1f, a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(ps.normal(), (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    /** Rodrigues: v turned about the unit axis a by deg degrees. */
    private static Vec3 rot(Vec3 v, Vec3 a, double deg) {
        double t = Math.toRadians(deg), c = Math.cos(t), s = Math.sin(t);
        return v.scale(c).add(a.cross(v).scale(s)).add(a.scale(a.dot(v) * (1 - c)));
    }

    private static Vec3 wing(VertexConsumer vc, PoseStack.Pose ps, List<Glow> glow, List<Vec3> edges, List<Vec3> leadPts, List<Vec3> surf, List<Tip> fires, Vec3 root, Vec3 out, Vec3 axis,
                             Vec3 U, Vec3 F, ClientWings.WingPose wp, float time, int side, int light, OpenMatrix4f model, Vec3 base) {
        double k = wp.scale();
        double phi = wp.phi(), amp = wp.amp();
        double sg = side == 0 ? 1 : -1;
        // the upstroke (the wing rising) folds it a little and parts the primaries; the downstroke loads it
        double up = amp > 1 ? Math.max(0, -Math.sin(phi)) * Math.min(1, amp / 45) : 0;
        double down = amp > 1 ? Math.max(0, Math.sin(phi)) * Math.min(1, amp / 45) : 0;
        double fold = Mth.clamp(wp.fold() + 0.42 * up, 0, 1);
        // three segments: humerus, forearm, hand; each beats a little behind the one before (the wave)
        double[] sweep = {35 * fold, 82 * fold, 112 * fold};
        Vec3[] dir = new Vec3[3], trail = new Vec3[3], nrm = new Vec3[3];
        for (int i = 0; i < 3; i++) {
            double flap = wp.bias() + (side == 0 ? -wp.roll() : wp.roll()) + amp * Math.cos(phi - 0.42 * i) * (1 + 0.15 * i) - 22 * fold * (i == 0 ? 0.6 : 1);
            Vec3 dd = rot(out, axis, flap);
            dd = rot(dd, U, sg * -(wp.sweep() + 10 + sweep[i]));
            dir[i] = dd.normalize();
            Vec3 back = F.scale(-1);
            Vec3 tr = back.subtract(dir[i].scale(dir[i].dot(back)));
            trail[i] = tr.lengthSqr() < 1e-6 ? U.scale(-1) : tr.normalize();
            Vec3 n = dir[i].cross(trail[i]).normalize();
            if (n.dot(rot(U, axis, flap)) < 0) n = n.scale(-1);
            nrm[i] = n;
        }
        Vec3 S = root, E = S.add(dir[0].scale(L_HUM * k)), W = E.add(dir[1].scale(L_FORE * k)), H = W.add(dir[2].scale(L_HAND * k));
        // where the flames burn: along the leading edge, and over the feathers (a little above the upper face)
        Vec3[] arm = {S, E, W, H};
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 5; j++)
            {
                Vec3 lp = arm[i].lerp(arm[i + 1], (j + 0.5) / 5).add(nrm[i].scale(0.06 * k));
                leadPts.add(BladeRenderer.toWorld(model, base, lp));
            }
        // the arm under the feathers
        bone(vc, ps, S, E, 0.075 * k, 0.06 * k, nrm[0], light);
        bone(vc, ps, E, W, 0.06 * k, 0.045 * k, nrm[1], light);
        bone(vc, ps, W, H, 0.045 * k, 0.02 * k, nrm[2], light);
        // the feathers bend up under the downstroke, a little back on the upstroke; each one flutters
        double bend = 0.05 + 0.13 * down - 0.04 * up;
        List<Vec3> trailEdge = new ArrayList<>();
        // scapulars over the shoulder, tertials by the body
        for (int j = 0; j < 4; j++) {
            Vec3 p = S.add(dir[0].scale(L_HUM * k * (0.05 + 0.2 * j)));
            Vec3 dd = trail[0].add(dir[0].scale(-0.25)).normalize();
            feather(vc, ps, p.add(nrm[0].scale(0.03 * k)), dd, nrm[0], 0.5 * k, 0.2 * k, COV0, COV1, bend, flut(time, j, side), light);
        }
        for (int j = 0; j < 5; j++) {
            Vec3 p = S.add(dir[0].scale(L_HUM * k * (0.3 + 0.175 * j)));
            Vec3 dd = trail[0].add(dir[0].scale(-0.15 + 0.05 * j)).normalize();
            feather(vc, ps, p.add(nrm[0].scale(0.004 * j * k)), dd, nrm[0], (0.72 + 0.04 * j) * k, 0.24 * k, SEC0, SEC1, bend, flut(time, 10 + j, side), light);
        }
        // secondaries along the forearm
        for (int j = 0; j < 12; j++) {
            double f = j / 11.0;
            Vec3 p = E.add(dir[1].scale(L_FORE * k * f));
            Vec3 dd = trail[1].add(dir[1].scale(0.08 + 0.2 * f)).normalize();
            double len = (0.9 + 0.1 * Math.sin(f * Math.PI)) * k;
            feather(vc, ps, p.add(nrm[1].scale(0.003 * j * k)), dd, nrm[1], len, 0.28 * k, SEC0, SEC1, bend, flut(time, 20 + j, side), light);
            fires.add(tip(p.add(nrm[1].scale(0.003 * j * k)), dd, nrm[1], len, 0.28 * k, bend, flut(time, 20 + j, side), side * 1000 + 100 + j));
            trailEdge.add(p.add(dd.scale(len)));
            for (double uu : new double[]{0.3, 0.55, 0.8}) {
                Vec3 sp = p.add(dd.scale(len * uu)).add(nrm[1].scale(0.04 * k));
                surf.add(BladeRenderer.toWorld(model, base, sp));
            }
        }
        // primaries fanned from the hand: the inner ones trailing, the outer ones along the hand; parted a little on the
        // upstroke. Sixteen on top, and a second layer of fifteen underneath, set between them: a full, dense tip
        int np = 16;
        for (int j = 0; j < np; j++) {
            double f = j / (double) (np - 1);
            Vec3 p = W.add(dir[2].scale(L_HAND * k * (0.08 + 0.92 * f)));
            double ang = Math.toRadians((12 + 66 * f + 8 * up * f) * (1 - 0.55 * fold));
            Vec3 dd = trail[2].scale(Math.cos(ang)).add(dir[2].scale(Math.sin(ang))).normalize();
            double len = (1.05 + 0.66 * f - (j == np - 1 ? 0.2 : 0)) * k;
            feather(vc, ps, p.add(nrm[2].scale(0.003 * (np - j) * k)), dd, nrm[2], len, 0.24 * k, PRI0, PRI1, bend * 1.4, flut(time, 40 + j, side) * (1 + up), light);
            fires.add(tip(p.add(nrm[2].scale(0.003 * (np - j) * k)), dd, nrm[2], len, 0.24 * k, bend * 1.4, flut(time, 40 + j, side) * (1 + up), side * 1000 + 300 + j));
            trailEdge.add(p.add(dd.scale(len)));
            if (j % 2 == 0)
                for (double uu : new double[]{0.3, 0.6}) {
                    Vec3 sp = p.add(dd.scale(len * uu)).add(nrm[2].scale(0.04 * k));
                    surf.add(BladeRenderer.toWorld(model, base, sp));
                }
            if (j < np - 1) {
                double f2 = (j + 0.5) / (np - 1);
                Vec3 p2 = W.add(dir[2].scale(L_HAND * k * (0.08 + 0.92 * f2)));
                double ang2 = Math.toRadians((12 + 66 * f2 + 8 * up * f2) * (1 - 0.55 * fold));
                Vec3 d2 = trail[2].scale(Math.cos(ang2)).add(dir[2].scale(Math.sin(ang2))).normalize();
                feather(vc, ps, p2.subtract(nrm[2].scale(0.012 * k)), d2, nrm[2], (0.98 + 0.6 * f2) * k, 0.24 * k, PRI0, PRI1, bend * 1.3,
                        flut(time, 80 + j, side) * (1 + up), light);
            }
        }
        // the coverts over the bases (two rows), on the upper face
        for (int seg = 0; seg < 3; seg++) {
            Vec3 a = seg == 0 ? S : seg == 1 ? E : W, b = seg == 0 ? E : seg == 1 ? W : H;
            int n = seg == 0 ? 4 : seg == 1 ? 9 : 11;
            for (int j = 0; j < n; j++) {
                double f = (j + 0.5) / n;
                Vec3 p = a.lerp(b, f);
                Vec3 dd = trail[seg].add(dir[seg].scale(0.35)).normalize();
                feather(vc, ps, p.add(nrm[seg].scale(0.035 * k)), dd, nrm[seg], 0.46 * k, 0.21 * k, COV0, COV1, bend * 0.5, flut(time, 60 + seg * 10 + j, side) * 0.5, light);
                feather(vc, ps, p.subtract(dir[seg].scale(0.04 * k)).add(nrm[seg].scale(0.06 * k)), dd, nrm[seg], 0.27 * k, 0.19 * k, COV0, COV1, bend * 0.3, 0, light);
            }
        }
        // the darkness on the edges: a smoky black rim behind the trailing edge, a night-blue shimmer on the leading edge
        for (int i = 0; i + 1 < trailEdge.size(); i++) {
            Vec3 a = trailEdge.get(i), b = trailEdge.get(i + 1);
            if (a.distanceToSqr(b) > 0.3 * k * k) continue; // folded: the edge points are not neighbours any more
            Vec3 o = (i < 12 ? trail[1] : trail[2]).scale(0.3 * k * flick(time, i + side * 31));
            glow.add(new Glow(a.subtract(o.scale(0.25)), b.subtract(o.scale(0.25)), b.add(o), a.add(o), 0.0f, 0.0f, 0.01f, 0.8f, false));
            edges.add(BladeRenderer.toWorld(model, base, a.lerp(b, 0.5)));
        }
        Vec3[] lead = {S, E, W, H};
        for (int i = 0; i < 3; i++) {
            Vec3 o = nrm[i].scale(0.1 * k * flick(time, 70 + i + side * 5));
            glow.add(new Glow(lead[i].subtract(o), lead[i + 1].subtract(o), lead[i + 1].add(o), lead[i].add(o), 0.10f, 0.16f, 0.55f, 0.22f, true));
        }
        return trailEdge.isEmpty() ? H : trailEdge.get(trailEdge.size() - 1);
    }

    private static double flut(float time, int j, int side) {
        return 0.035 * Math.sin(time * 0.9 + j * 1.7 + side * 2.3) + 0.02 * Math.sin(time * 2.3 + j * 0.7);
    }

    private static double flick(float time, int i) {
        return 1 + 0.2 * Math.sin(time * 0.8 + i * 1.9) + 0.1 * Math.sin(time * 2.1 + i);
    }

    /** Where feather (p, d, n, len, bend, flutter - as feather() draws it) carries on into a flame: 74% along it. */
    private static Tip tip(Vec3 p, Vec3 d, Vec3 n, double len, double w, double bend, double flutter, int id) {
        Vec3 dd = d.add(n.scale(flutter)).normalize();
        double t = 0.74;
        Vec3 c = p.add(dd.scale(len * t)).add(n.scale(bend * len * t * t));
        Vec3 dir = dd.scale(len).add(n.scale(2 * bend * len * t)).normalize();
        return new Tip(c, dir, n, len, w, id);
    }

    /** One feather: from its base p along d (length len, width w) in the wing's plane (normal n), bending toward n. */
    private static void feather(VertexConsumer vc, PoseStack.Pose ps, Vec3 p, Vec3 d, Vec3 n, double len, double w, float u0, float u1,
                                double bend, double flutter, int light) {
        Vec3 side = n.cross(d);
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize().scale(w * 0.5);
        Vec3 dd = d.add(n.scale(flutter)).normalize();
        Vec3 prevL = null, prevR = null;
        float prevV = 1f;
        for (int i = 0; i <= 3; i++) {
            double t = i / 3.0;
            Vec3 c = p.add(dd.scale(len * t)).add(n.scale(bend * len * t * t));
            Vec3 l = c.subtract(side), r = c.add(side);
            float v = (float) (1 - t * 0.99);
            if (prevL != null) {
                vert(vc, ps, prevL, u0, prevV, n, light);
                vert(vc, ps, prevR, u1, prevV, n, light);
                vert(vc, ps, r, u1, v, n, light);
                vert(vc, ps, l, u0, v, n, light);
            }
            prevL = l;
            prevR = r;
            prevV = v;
        }
    }

    /** A tapering hexagonal limb a -> b (the wing's arm, black skin). */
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
            float u0 = SKIN0 + (SKIN1 - SKIN0) * k / sides, u1 = SKIN0 + (SKIN1 - SKIN0) * (k + 1) / sides;
            Vec3 n = d0.add(d1).normalize();
            vert(vc, ps, a.add(d0.scale(ra)), u0, 0.1f, n, light);
            vert(vc, ps, a.add(d1.scale(ra)), u1, 0.1f, n, light);
            vert(vc, ps, b.add(d1.scale(rb)), u1, 0.9f, n, light);
            vert(vc, ps, b.add(d0.scale(rb)), u0, 0.9f, n, light);
        }
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose ps, Vec3 p, float u, float v, Vec3 n, int light) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        vc.vertex(mm, (float) p.x, (float) p.y, (float) p.z).color(1f, 1f, 1f, 1f).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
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
