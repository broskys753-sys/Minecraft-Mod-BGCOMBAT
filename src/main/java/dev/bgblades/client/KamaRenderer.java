package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.MalakorFx;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.LimbSystem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.HashMap;
import java.util.Map;

/**
 * Malakor's two kama, drawn from the body in Epic Fight's model space (+Y up, +X the body's right, -Z forward;
 * 1 unit = 1 block): crossed on his back (handles up by the shoulders) until he transforms; in his hands from the
 * moment he grabs them (mk_transform T_GRAB); spun round in the hands (the right one clockwise, the left one
 * anticlockwise seen from behind him, at the same speed) while black filaments crawl over them from the grip to the
 * point and the red aura flares up; from then on wrapped in black and burning red.
 * <p>
 * A demon kama: a short sinewy handle wound with glossy black filaments and fleshy lumps, a big bulb of flesh at the
 * head, and a crescent blade of crimson flesh set across the top whose point hooks back toward the hand - lumpy along
 * the spine, a glowing red cutting edge with barbs on the inside of the curve, a spike out of the back of the head.
 * A marked red aura burns all round it (ribbons that flicker, and wisps rising off it).
 */
public final class KamaRenderer {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kama_demon.png");
    private static final ResourceLocation AURA_TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kama_aura.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    /**
     * How marked the red aura is. The original aura (up to v0.25.1, commit a265241 on the blades branch) is
     * AURA_ALPHA = 1.0, AURA_SIZE = 1.0, AURA_WISPS = 1.5 (one wisp a tick per kama, plus a second half the time):
     * put those back to have it exactly as it was.
     */
    private static final float AURA_ALPHA = 0.55f, AURA_SIZE = 0.7f, AURA_WISPS = 0.5f;
    /** mk_transform: the hands close on the handles at T_GRAB, the filaments cover it all at T_COATED, it ends at T_DONE. */
    public static final int T_GRAB = 7, T_COATED = 32, T_DONE = 38;
    /** mk_sheathe: the kama go back on the back at this tick. */
    public static final int T_PUTBACK = 12;
    /** Turns the kama spin through during phase 2 (fast at first, slowing to the grip). */
    private static final float SPIN_TURNS = 5f;

    // the shape (model units): the handle as short as before, the blade a little bigger
    private static final double GRIP_BACK = 0.12, HANDLE_TOP = 0.52, HANDLE_R = 0.032;
    private static final double BLADE_AT = 0.49, BLADE_LEN = 0.90, BLADE_HOOK = 0.40, BLADE_W = 0.19, BLADE_T = 0.024;
    private static final int BLADE_SEGS = 16;
    // texture columns (kama_demon.png)
    private static final float U_CORE0 = 0f, U_CORE1 = 0.24f, U_WHITE = 16.5f / 64f, U_FLESH0 = 0.27f, U_FLESH1 = 0.73f,
            U_FIL0 = 0.76f, U_FIL1 = 0.98f;

    private static final Vec3 UP0 = new Vec3(0, 1, 0);

    /** entity id -> {right tip, left tip, right root, left root, 3 x right blade, 3 x left blade} (world), last drawn. */
    private static final Map<Integer, Vec3[]> POINTS = new HashMap<>();

    private KamaRenderer() {}

    /** Where the point of a kama is (world), from the last frame, or null. */
    public static Vec3 tip(LivingEntity e, boolean right) {
        Vec3[] p = POINTS.get(e.getId());
        return p == null ? null : p[right ? 0 : 1];
    }

    /** A point somewhere on a kama (world), from the last frame, or null: k 0..4 = root, along the blade, tip. */
    public static Vec3 along(LivingEntity e, boolean right, int k) {
        Vec3[] p = POINTS.get(e.getId());
        if (p == null) return null;
        return switch (k) {
            case 0 -> p[right ? 2 : 3];
            case 4 -> p[right ? 0 : 1];
            default -> p[(right ? 4 : 7) + k - 1];
        };
    }

    private record Frame(Vec3 g, Vec3 h, Vec3 b, Vec3 n) {}

    /** Held short: how far the kama slides through the fist toward its blade (the hand up by the blade). */
    private static final double GRIP_SHORT = 0.38;

    /**
     * How short the kama are held now (0 = by the end of the handle, 1 = up by the blade): short in the 3rd and 4th
     * M1, in the gouge (until he rolls off it) and in the final; it slides into the short grip over the first 2 ticks
     * and back over the last 4.
     */
    private static double shortGrip(LivingEntity e, float partial) {
        CombatAction a = AnimationSystem.current(e);
        if (a == null) return 0;
        float age = AnimationSystem.age(e) + partial;
        return switch (a) {
            case MK_M1_3 -> window(age, 12);
            case MK_M1_4 -> window(age, 19);
            case MK_S1_FINAL -> window(age, 18);
            case MK_S1_MOUNT -> Mth.clamp(age / 2f, 0f, 1f);
            case MK_S1_FALL -> Mth.clamp((15f - age) / 3f, 0f, 1f);
            default -> 0;
        };
    }

    private static double window(float age, float len) {
        double k = Math.min(Mth.clamp(age / 2f, 0f, 1f), Mth.clamp((len - age) / 4f, 0f, 1f));
        return k * k * (3 - 2 * k);
    }

    /** One aura quad: p0,p1 at v0 (alpha a0), p2,p3 at v1 (alpha a1). */
    private record Glow(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float u0, float u1, float v0, float v1,
                        float r, float g, float b, float a0, float a1) {}

    // ================================================================== drawing
    static void draw(LivingEntityPatch<?> patch, LivingEntity e, PoseStack poseStack, MultiBufferSource buffer, int light,
                     OpenMatrix4f[] poses, float partial, Armature armature) {
        float age = BladeClient.age(e, partial);
        boolean on = BladeClient.stateOn(e), animated = BladeClient.animated(e);
        boolean inHands;
        float coat, spin = 0f;
        if (age < 0) {
            inHands = false;
            coat = 0f;
        } else if (on) {
            inHands = !animated || age >= T_GRAB;
            coat = !animated ? 1f : Mth.clamp((age - T_GRAB) / (float) (T_COATED - T_GRAB), 0f, 1f);
            if (animated && age >= T_GRAB && age < T_DONE) {
                float u = (age - T_GRAB) / (float) (T_DONE - T_GRAB);
                spin = (float) (Math.PI * 2 * SPIN_TURNS * (1 - (1 - u) * (1 - u)));
            }
        } else {
            inHands = animated && age < T_PUTBACK;
            coat = inHands ? 1f : 0f;
        }
        float time = e.tickCount + partial;
        Vec3 right0 = BladeRenderer.restRight(armature);
        Vec3 fwd0 = UP0.cross(right0).normalize();
        PoseStack.Pose ps = poseStack.last();
        OpenMatrix4f model = patch.getModelMatrix(partial);
        Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX));
        Vec3[] points = POINTS.computeIfAbsent(e.getId(), k -> new Vec3[10]);
        java.util.List<Glow> glow = new java.util.ArrayList<>();
        // the aura: faint while they sleep on his back, flaring up as the filaments cover them
        float aura = 0.3f + 0.7f * coat;
        for (boolean right : new boolean[]{true, false}) {
            if (inHands && ClientLimbs.shownCut(e, right ? LimbSystem.ARM_R : LimbSystem.ARM_L, partial) != LimbSystem.INTACT) {
                points[right ? 0 : 1] = null;
                continue; // the hand that held it is gone
            }
            Frame f = inHands ? handFrame(armature, poses, right, fwd0) : backFrame(armature, poses, right, right0, fwd0);
            if (f == null) continue;
            double shortK = inHands ? shortGrip(e, partial) : 0;
            if (shortK > 0) f = new Frame(f.g().subtract(f.h().scale(GRIP_SHORT * shortK)), f.h(), f.b(), f.n());
            // the same turn in both (mirrored) hands: the two spin mirror-wise, the right clockwise and the left
            // anticlockwise seen from behind, at the same speed
            if (spin != 0f) f = spun(f, spin);
            Vec3[] pts = kama(vc, ps, f, light, coat, time + (right ? 0f : 37f), aura, glow);
            Vec3 tipW = BladeRenderer.toWorld(model, base, pts[0]), rootW = BladeRenderer.toWorld(model, base, pts[1]);
            points[right ? 0 : 1] = tipW;
            points[right ? 2 : 3] = rootW;
            for (int k = 0; k < 3; k++) points[(right ? 4 : 7) + k] = BladeRenderer.toWorld(model, base, pts[2 + k]);
            if (inHands) SlashFx.sample(e, right, rootW, tipW, partial);
        }
        if (!glow.isEmpty()) {
            VertexConsumer gc = buffer.getBuffer(RenderType.entityTranslucentEmissive(AURA_TEX));
            for (Glow q : glow) glowQuad(gc, ps, q);
        }
    }

    /** In the hand: gripped like a sword (the handle out of the fist), the blade across the top. */
    private static Frame handFrame(Armature armature, OpenMatrix4f[] poses, boolean right, Vec3 fwd0) {
        String tool = right ? "Tool_R" : "Tool_L";
        OpenMatrix4f m = BladeRenderer.jointMatrix(armature, poses, tool), d = BladeRenderer.delta(armature, poses, tool);
        if (m == null || d == null) return null;
        Vec3 h = BladeRenderer.dir(d, fwd0), b0 = BladeRenderer.dir(d, UP0.scale(-1));
        if (h == null || b0 == null) return null;
        Vec3 b = b0.subtract(h.scale(h.dot(b0)));
        if (b.lengthSqr() < 1e-6) return null;
        b = b.normalize();
        return new Frame(BladeRenderer.pos(m), h, b, h.cross(b).normalize());
    }

    /** On the back: the two crossed in an X, the handle ends up behind the shoulders, the blades low and out. */
    private static Frame backFrame(Armature armature, OpenMatrix4f[] poses, boolean right, Vec3 right0, Vec3 fwd0) {
        Joint j = armature.searchJointByName("Chest");
        OpenMatrix4f m = BladeRenderer.jointMatrix(armature, poses, "Chest"), d = BladeRenderer.delta(armature, poses, "Chest");
        if (j == null || m == null || d == null) return null;
        Vec3 U = BladeRenderer.dir(d, UP0), F = BladeRenderer.dir(d, fwd0), R = BladeRenderer.dir(d, right0);
        if (U == null || F == null || R == null) return null;
        double s = right ? 1 : -1;
        // the end of the handle (where the hand takes it) just behind the shoulder, the blade down by the other hip
        Vec3 g = BladeRenderer.pos(m).add(U.scale(0.27)).subtract(F.scale(0.21)).add(R.scale(0.17 * s));
        Vec3 h = U.scale(-0.85).add(R.scale(-0.55 * s)).normalize();
        Vec3 b = R.scale(0.85 * s).add(U.scale(-0.55)).normalize();
        // the end of the handle is the grip: shift so the hand-end sits there, not the middle
        g = g.subtract(h.scale(-GRIP_BACK));
        return new Frame(g, h, b, h.cross(b).normalize());
    }

    /** Spun about the axis through the grip square to the blade's plane. */
    private static Frame spun(Frame f, float angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        Vec3 h = f.h.scale(c).add(f.b.scale(s));
        Vec3 b = f.b.scale(c).subtract(f.h.scale(s));
        return new Frame(f.g, h, b, f.n);
    }

    /**
     * Draws one kama; returns {point, blade root, 3 points along the blade} (model space). coat 0..1: how far the
     * black filaments have crawled; aura 0..1 how strong the red aura burns (its quads go into 'glow').
     */
    private static Vec3[] kama(VertexConsumer vc, PoseStack.Pose ps, Frame f, int light, float coat, float time, float aura,
                               java.util.List<Glow> glow) {
        Vec3 g = f.g, h = f.h, b = f.b, n = f.n;
        // ---- the handle: a sinewy core, a spike for a pommel, lumps of flesh, the black filaments wound round it
        Vec3 h0 = g.subtract(h.scale(GRIP_BACK)), h1 = g.add(h.scale(HANDLE_TOP));
        tube(vc, ps, h0, h1, HANDLE_R, h, b, U_CORE0, U_CORE1, 1f, 1f, 1f, light);
        spike(vc, ps, h0, h.scale(-1), b, 0.09, HANDLE_R * 1.1, 0.55f, 0.12f, 0.14f, light);
        bulb(vc, ps, g.add(h.scale(0.06)).add(b.scale(HANDLE_R * 0.7)), 0.034, h, b, 0.85f, 0.32f, 0.34f, light);
        bulb(vc, ps, g.add(h.scale(0.22)).subtract(n.scale(HANDLE_R * 0.8)), 0.03, h, b, 0.85f, 0.32f, 0.34f, light);
        bulb(vc, ps, g.add(h.scale(0.37)).subtract(b.scale(HANDLE_R * 0.7)), 0.036, h, b, 0.85f, 0.32f, 0.34f, light);
        for (int strand = 0; strand < 2; strand++) {
            Vec3[] pts = new Vec3[26];
            double[] rad = new double[pts.length];
            for (int i = 0; i < pts.length; i++) {
                double u = i / (double) (pts.length - 1);
                double a = u * Math.PI * 2 * 2.6 + strand * Math.PI;
                Vec3 ax = h0.add(h.scale((GRIP_BACK + BLADE_AT + 0.02) * u));
                pts[i] = ax.add(b.scale(Math.cos(a) * HANDLE_R * 1.45)).add(n.scale(Math.sin(a) * HANDLE_R * 1.45));
                rad[i] = 0.012;
            }
            chain(vc, ps, pts, rad, light);
        }
        // ---- the blade: a crimson crescent of flesh
        Vec3 root = g.add(h.scale(BLADE_AT));
        int N = BLADE_SEGS;
        Vec3[] c = new Vec3[N + 1], m = new Vec3[N + 1], tan = new Vec3[N + 1], sp = new Vec3[N + 1], ed = new Vec3[N + 1];
        double[] w = new double[N + 1], t = new double[N + 1];
        for (int i = 0; i <= N; i++) {
            double u = i / (double) N;
            c[i] = root.add(b.scale(BLADE_LEN * u * (1 - 0.1 * u))).add(h.scale(0.05 * u * (1 - u) * 4)).subtract(h.scale(BLADE_HOOK * u * u));
            Vec3 dt = b.scale(BLADE_LEN * (1 - 0.2 * u)).add(h.scale(0.2 * (1 - 2 * u))).subtract(h.scale(2 * BLADE_HOOK * u)).normalize();
            tan[i] = dt;
            Vec3 s0 = h.subtract(dt.scale(dt.dot(h)));
            m[i] = s0.lengthSqr() < 1e-8 ? h : s0.normalize(); // toward the spine (the outside of the curve)
            w[i] = BLADE_W * Math.pow(1 - u, 0.6) * (u < 0.08 ? 0.75 + 0.25 * u / 0.08 : 1) + 0.004;
            t[i] = BLADE_T * (1 - 0.7 * u) + 0.002;
            double lump = 1 + 0.16 * Math.max(0, Math.sin(u * 26)) * (1 - u);
            sp[i] = c[i].add(m[i].scale(w[i] * 0.38 * lump));
            ed[i] = c[i].subtract(m[i].scale(w[i] * 0.62));
        }
        for (int i = 0; i < N; i++) {
            float v0 = (float) i / N, v1 = (float) (i + 1) / N;
            Vec3 n0 = n.scale(t[i]), n1 = n.scale(t[i + 1]);
            // the two faces (the thick spine -> the sharp edge, paler toward it) and the spine
            face(vc, ps, sp[i].add(n0), sp[i + 1].add(n1), ed[i + 1], ed[i], U_FLESH0, U_FLESH1, v0, v1, n,
                    0.78f, 0.62f, 0.66f, 1.0f, 0.82f, 0.88f, light);
            face(vc, ps, sp[i].subtract(n0), sp[i + 1].subtract(n1), ed[i + 1], ed[i], U_FLESH0, U_FLESH1, v0, v1, n.scale(-1),
                    0.78f, 0.62f, 0.66f, 1.0f, 0.82f, 0.88f, light);
            face(vc, ps, sp[i].add(n0), sp[i + 1].add(n1), sp[i + 1].subtract(n1), sp[i].subtract(n0), U_FLESH0, U_FLESH1, v0, v1, m[i],
                    0.62f, 0.45f, 0.48f, 0.62f, 0.45f, 0.48f, light);
            // the glowing red cutting edge: a thin bright fin just past the edge
            Vec3 f0 = ed[i].subtract(m[i].scale(0.014)), f1 = ed[i + 1].subtract(m[i + 1].scale(0.014));
            face(vc, ps, ed[i], ed[i + 1], f1, f0, U_WHITE, U_WHITE, v0, v1, n, 1.0f, 0.30f, 0.32f, 1.0f, 0.62f, 0.66f, FULL_BRIGHT);
        }
        // barbs on the inside of the curve, pointing on toward the point
        for (int i : new int[]{3, 6, 9}) {
            Vec3 apex = ed[i].subtract(m[i].scale(0.055 + 0.01 * (9 - i) / 3)).add(tan[i].scale(0.05));
            barb(vc, ps, ed[i - 1], ed[i + 1], apex, n, 0.012, light);
        }
        // the spike out of the back of the head, a smaller one on the spine
        barb(vc, ps, root.add(h.scale(0.06)), root.subtract(h.scale(0.04)), root.subtract(b.scale(0.26)).add(h.scale(0.05)), n, 0.016, light);
        barb(vc, ps, sp[2], sp[4], sp[3].add(m[3].scale(0.07)).subtract(tan[3].scale(0.03)), n, 0.012, light);
        // the bulb of flesh at the head, lumps along the spine
        bulb(vc, ps, root.add(h.scale(0.02)), 0.07, h, b, 0.9f, 0.36f, 0.38f, light);
        for (int i : new int[]{2, 5, 8}) bulb(vc, ps, sp[i].add(n.scale(t[i] * 0.4)), 0.03 - i * 0.0015, h, b, 0.9f, 0.4f, 0.42f, light);
        // ---- the black filaments crawling over the blade (with the transformation), loose ends whipping off the head
        if (coat > 0f) {
            int reach = Math.round(N * 0.72f * coat);
            for (int strand = 0; strand < 2 && reach > 1; strand++) {
                Vec3[] pts = new Vec3[reach + 1];
                double[] rad = new double[reach + 1];
                for (int i = 0; i <= reach; i++) {
                    double a = i / (double) N * Math.PI * 2 * 3.2 + strand * Math.PI + 0.8;
                    pts[i] = c[i].add(m[i].scale(-w[i] * 0.12 + Math.cos(a) * (w[i] * 0.5 + 0.01)))
                            .add(n.scale(Math.sin(a) * (t[i] + 0.02)));
                    rad[i] = 0.011 * (1 - 0.5 * i / (double) Math.max(1, reach)) + 0.002;
                }
                chain(vc, ps, pts, rad, light);
            }
            double len = 0.3 * coat;
            Vec3[] dirs = {h.scale(0.85).subtract(b.scale(0.5)), h.scale(0.6).add(n.scale(0.75)), h.scale(0.5).subtract(n.scale(0.8)).subtract(b.scale(0.3))};
            for (int k = 0; k < dirs.length; k++) {
                Vec3 d = dirs[k].normalize();
                Vec3 side = d.cross(n).lengthSqr() < 1e-4 ? b : d.cross(n).normalize();
                Vec3 side2 = d.cross(side).normalize();
                Vec3[] pts = new Vec3[12];
                double[] rad = new double[pts.length];
                Vec3 st = root.add(h.scale(0.03)).add(d.scale(0.05));
                for (int i = 0; i < pts.length; i++) {
                    double u = i / (double) (pts.length - 1);
                    double ph = time * 0.22 + k * 2.1;
                    double curl = u * u * 0.09;
                    pts[i] = st.add(d.scale(len * u)).add(side.scale(Math.sin(u * 7 + ph) * curl)).add(side2.scale(Math.cos(u * 6 + ph * 0.8) * curl));
                    rad[i] = 0.011 * (1 - u) + 0.0015;
                }
                chain(vc, ps, pts, rad, light);
            }
        }
        // ---- the red aura: flickering ribbons round the blade's outline, across it, and along the handle
        if (aura > 0.01f) {
            double R = 0.2 * aura * AURA_SIZE;
            for (int layer = 0; layer < 2; layer++) {
                boolean hot = layer == 1;
                double rr = hot ? R * 0.42 : R;
                float cr = 1.0f, cg = hot ? 0.34f : 0.04f, cb = hot ? 0.28f : 0.03f, al = (hot ? 0.6f : 0.9f) * aura * AURA_ALPHA;
                for (int i = 0; i < N; i++) {
                    double fl0 = flick(time, i), fl1 = flick(time, i + 1);
                    float u0 = (float) i / N, u1 = (float) (i + 1) / N;
                    // out from the spine, out from the edge (in the blade's plane)
                    glow.add(new Glow(sp[i].subtract(m[i].scale(0.03)), sp[i + 1].subtract(m[i + 1].scale(0.03)),
                            sp[i + 1].add(m[i + 1].scale(rr * fl1)), sp[i].add(m[i].scale(rr * fl0)), u0, u1, 0.5f, 0f, cr, cg, cb, al, al));
                    glow.add(new Glow(ed[i].add(m[i].scale(0.03)), ed[i + 1].add(m[i + 1].scale(0.03)),
                            ed[i + 1].subtract(m[i + 1].scale(rr * fl1)), ed[i].subtract(m[i].scale(rr * fl0)), u0, u1, 0.5f, 0f, cr, cg, cb, al, al));
                    // across the blade (seen edge-on)
                    double k0 = (w[i] * 0.4 + rr) * fl0, k1 = (w[i + 1] * 0.4 + rr) * fl1;
                    glow.add(new Glow(c[i].subtract(n.scale(k0)), c[i + 1].subtract(n.scale(k1)), c[i + 1].add(n.scale(k1)), c[i].add(n.scale(k0)),
                            u0, u1, 0f, 1f, cr, cg, cb, al * 0.8f, al * 0.8f));
                }
                // past the point
                Vec3 tp = c[N], tp2 = tp.add(tan[N].scale(rr * 1.2 * flick(time, N + 3)));
                glow.add(new Glow(tp.subtract(m[N].scale(rr * 0.5)), tp.add(m[N].scale(rr * 0.5)), tp2.add(m[N].scale(rr * 0.15)), tp2.subtract(m[N].scale(rr * 0.15)),
                        0.2f, 0.4f, 0.5f, 0.5f, cr, cg, cb, al, 0f));
                // along the handle, two crossed ribbons
                double hw = (hot ? 0.045 : 0.11) * aura * AURA_SIZE;
                for (int sd = 0; sd < 2; sd++) {
                    Vec3 x = sd == 0 ? b : n;
                    for (int i = 0; i < 4; i++) {
                        double s0 = i / 4.0, s1 = (i + 1) / 4.0;
                        Vec3 a0 = h0.subtract(h.scale(0.04)).add(h.scale((GRIP_BACK + BLADE_AT + 0.04) * s0));
                        Vec3 a1 = h0.subtract(h.scale(0.04)).add(h.scale((GRIP_BACK + BLADE_AT + 0.04) * s1));
                        double q0 = hw * flick(time, 40 + i + sd * 7), q1 = hw * flick(time, 41 + i + sd * 7);
                        glow.add(new Glow(a0.subtract(x.scale(q0)), a1.subtract(x.scale(q1)), a1.add(x.scale(q1)), a0.add(x.scale(q0)),
                                (float) s0 * 0.5f, (float) s1 * 0.5f, 0f, 1f, cr, cg, cb, al * 0.85f, al * 0.85f));
                    }
                }
            }
        }
        return new Vec3[]{c[N], root, c[N / 4], c[N / 2], c[3 * N / 4]};
    }

    /** The aura's flicker at a place on the kama: around 1, wavering. */
    private static double flick(float time, int i) {
        return 1 + 0.18 * Math.sin(time * 0.9 + i * 1.7) + 0.1 * Math.sin(time * 2.3 + i * 0.6);
    }

    /** A flat barb (a thin triangle with some thickness): base a-b, point at apex, in the plane across n. */
    private static void barb(VertexConsumer vc, PoseStack.Pose ps, Vec3 a, Vec3 b2, Vec3 apex, Vec3 n, double thick, int light) {
        Vec3 mid = a.add(b2).scale(0.5);
        Vec3 up = n.scale(thick), dn = n.scale(-thick);
        face(vc, ps, a, mid.add(up), apex, apex, U_FLESH0, U_FLESH1, 0.2f, 0.5f, n, 0.62f, 0.35f, 0.38f, 1.0f, 0.75f, 0.8f, light);
        face(vc, ps, mid.add(up), b2, apex, apex, U_FLESH0, U_FLESH1, 0.5f, 0.8f, n, 0.62f, 0.35f, 0.38f, 1.0f, 0.75f, 0.8f, light);
        face(vc, ps, a, mid.add(dn), apex, apex, U_FLESH0, U_FLESH1, 0.2f, 0.5f, n.scale(-1), 0.62f, 0.35f, 0.38f, 1.0f, 0.75f, 0.8f, light);
        face(vc, ps, mid.add(dn), b2, apex, apex, U_FLESH0, U_FLESH1, 0.5f, 0.8f, n.scale(-1), 0.62f, 0.35f, 0.38f, 1.0f, 0.75f, 0.8f, light);
        // the glowing red rim along the barb's two sides
        Vec3 out = apex.subtract(mid).normalize().scale(0.006);
        face(vc, ps, a, apex, apex.add(out), a.add(out), U_WHITE, U_WHITE, 0f, 1f, n, 1.0f, 0.3f, 0.32f, 1.0f, 0.6f, 0.62f, FULL_BRIGHT);
        face(vc, ps, b2, apex, apex.add(out), b2.add(out), U_WHITE, U_WHITE, 0f, 1f, n, 1.0f, 0.3f, 0.32f, 1.0f, 0.6f, 0.62f, FULL_BRIGHT);
    }

    /** A pointed spike from 'at' along dir, base radius r. */
    private static void spike(VertexConsumer vc, PoseStack.Pose ps, Vec3 at, Vec3 dir, Vec3 ref, double len, double r,
                              float cr, float cg, float cb, int light) {
        Vec3 x = ref.subtract(dir.scale(dir.dot(ref)));
        if (x.lengthSqr() < 1e-8) return;
        x = x.normalize();
        Vec3 y = dir.cross(x).normalize(), tipP = at.add(dir.scale(len));
        int sides = 6;
        for (int k = 0; k < sides; k++) {
            double a0 = Math.PI * 2 * k / sides, a1 = Math.PI * 2 * (k + 1) / sides;
            Vec3 d0 = x.scale(Math.cos(a0)).add(y.scale(Math.sin(a0))), d1 = x.scale(Math.cos(a1)).add(y.scale(Math.sin(a1)));
            face(vc, ps, at.add(d0.scale(r)), at.add(d1.scale(r)), tipP, tipP, U_FLESH0, U_FLESH1, 0f, 0.3f, d0.add(d1).normalize(),
                    cr, cg, cb, cr * 0.5f, cg * 0.5f, cb * 0.5f, light);
        }
    }

    /** A lump of flesh: a small faceted ball. */
    private static void bulb(VertexConsumer vc, PoseStack.Pose ps, Vec3 c, double r, Vec3 h, Vec3 ref, float cr, float cg, float cb, int light) {
        Vec3 x = ref.subtract(h.scale(h.dot(ref)));
        if (x.lengthSqr() < 1e-8) return;
        x = x.normalize();
        Vec3 y = h.cross(x).normalize();
        int lon = 8, lat = 5;
        for (int j = 0; j < lat; j++) {
            double t0 = Math.PI * j / lat - Math.PI / 2, t1 = Math.PI * (j + 1) / lat - Math.PI / 2;
            for (int k = 0; k < lon; k++) {
                double p0 = Math.PI * 2 * k / lon, p1 = Math.PI * 2 * (k + 1) / lon;
                Vec3 q00 = sph(x, y, h, t0, p0), q01 = sph(x, y, h, t0, p1), q11 = sph(x, y, h, t1, p1), q10 = sph(x, y, h, t1, p0);
                Vec3 nn = q00.add(q01).add(q11).add(q10).normalize();
                float sh = 0.8f + 0.2f * (float) Math.sin(t1);
                face(vc, ps, c.add(q00.scale(r)), c.add(q01.scale(r)), c.add(q11.scale(r)), c.add(q10.scale(r)),
                        U_FLESH0 + 0.1f * k / lon, U_FLESH0 + 0.1f * (k + 1) / lon, 0.1f * j, 0.1f * (j + 1), nn,
                        cr * sh, cg * sh, cb * sh, cr * sh, cg * sh, cb * sh, light);
            }
        }
    }

    private static Vec3 sph(Vec3 x, Vec3 y, Vec3 z, double lat, double lon) {
        return x.scale(Math.cos(lat) * Math.cos(lon)).add(y.scale(Math.cos(lat) * Math.sin(lon))).add(z.scale(Math.sin(lat)));
    }

    /** A glossy black filament along the points, radius per point (a hexagonal tube). */
    private static void chain(VertexConsumer vc, PoseStack.Pose ps, Vec3[] p, double[] r, int light) {
        int sides = 6;
        Vec3 prevX = null;
        Vec3[] prevRing = null;
        for (int i = 0; i < p.length; i++) {
            Vec3 tg = (i < p.length - 1 ? p[i + 1].subtract(p[i]) : p[i].subtract(p[i - 1]));
            if (tg.lengthSqr() < 1e-10) tg = new Vec3(0, 1, 0);
            tg = tg.normalize();
            Vec3 ref = prevX != null ? prevX : (Math.abs(tg.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0));
            Vec3 x = ref.subtract(tg.scale(tg.dot(ref)));
            if (x.lengthSqr() < 1e-8) x = tg.cross(new Vec3(0, 0, 1));
            x = x.normalize();
            Vec3 y = tg.cross(x).normalize();
            Vec3[] ring = new Vec3[sides];
            for (int k = 0; k < sides; k++) {
                double a = Math.PI * 2 * k / sides;
                ring[k] = x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
            }
            if (prevRing != null) {
                for (int k = 0; k < sides; k++) {
                    int k2 = (k + 1) % sides;
                    float ua = U_FIL0 + (U_FIL1 - U_FIL0) * k / sides, ub = U_FIL0 + (U_FIL1 - U_FIL0) * (k + 1) / sides;
                    face(vc, ps, p[i - 1].add(prevRing[k].scale(r[i - 1])), p[i - 1].add(prevRing[k2].scale(r[i - 1])),
                            p[i].add(ring[k2].scale(r[i])), p[i].add(ring[k].scale(r[i])), ua, ub, 0.1f, 0.9f,
                            ring[k].add(ring[k2]).normalize(), 1f, 1f, 1f, 1f, 1f, 1f, light);
                }
            }
            prevRing = ring;
            prevX = x;
        }
    }

    private static void glowQuad(VertexConsumer vc, PoseStack.Pose ps, Glow q) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3[] p = {q.p0, q.p1, q.p2, q.p3};
        float[] u = {q.u0, q.u1, q.u1, q.u0}, v = {q.v0, q.v0, q.v1, q.v1}, a = {q.a0, q.a0, q.a1, q.a1};
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k; // both windings: seen from either side
                vc.vertex(mm, (float) p[i].x, (float) p[i].y, (float) p[i].z).color(q.r, q.g, q.b, Mth.clamp(a[i], 0f, 1f)).uv(u[i], v[i])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nm, 0f, 1f, 0f).endVertex();
            }
        }
    }

    /** An octagonal tube a -> b of radius r, tinted (rgb), texture columns u0..u1. */
    private static void tube(VertexConsumer vc, PoseStack.Pose ps, Vec3 a, Vec3 b2, double r, Vec3 h, Vec3 ref,
                             float u0, float u1, float cr, float cg, float cbl, int light) {
        Vec3 x = ref.subtract(h.scale(h.dot(ref)));
        if (x.lengthSqr() < 1e-8) return;
        x = x.normalize();
        Vec3 y = h.cross(x).normalize();
        int sides = 8;
        for (int k = 0; k < sides; k++) {
            double a0 = Math.PI * 2 * k / sides, a1 = Math.PI * 2 * (k + 1) / sides;
            Vec3 d0 = x.scale(Math.cos(a0)).add(y.scale(Math.sin(a0))), d1 = x.scale(Math.cos(a1)).add(y.scale(Math.sin(a1)));
            Vec3 nn = d0.add(d1).normalize();
            float ua = u0 + (u1 - u0) * k / sides, ub = u0 + (u1 - u0) * (k + 1) / sides;
            face(vc, ps, a.add(d0.scale(r)), a.add(d1.scale(r)), b2.add(d1.scale(r)), b2.add(d0.scale(r)), ua, ub, 0f, 1f, nn,
                    cr, cg, cbl, cr, cg, cbl, light);
        }
        // the end caps
        for (int end = 0; end < 2; end++) {
            Vec3 c = end == 0 ? a : b2;
            Vec3 nn = end == 0 ? h.scale(-1) : h;
            for (int k = 0; k < sides; k += 2) {
                double a0 = Math.PI * 2 * k / sides, a1 = Math.PI * 2 * (k + 1) / sides, a2 = Math.PI * 2 * (k + 2) / sides;
                Vec3 p0 = c.add(x.scale(Math.cos(a0) * r)).add(y.scale(Math.sin(a0) * r));
                Vec3 p1 = c.add(x.scale(Math.cos(a1) * r)).add(y.scale(Math.sin(a1) * r));
                Vec3 p2 = c.add(x.scale(Math.cos(a2) * r)).add(y.scale(Math.sin(a2) * r));
                face(vc, ps, c, p0, p1, p2, u0, u1, 0f, 0.2f, nn, cr, cg, cbl, cr, cg, cbl, light);
            }
        }
    }

    /** A quad: p0,p1 tinted (r0,g0,b0), p2,p3 tinted (r1,g1,b1). */
    private static void face(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float u0, float u1, float v0, float v1,
                             Vec3 n, float r0, float g0, float b0, float r1, float g1, float b1, int light) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        vert(vc, mm, nm, p0, u0, v0, n, r0, g0, b0, light);
        vert(vc, mm, nm, p1, u0, v1, n, r0, g0, b0, light);
        vert(vc, mm, nm, p2, u1, v1, n, r1, g1, b1, light);
        vert(vc, mm, nm, p3, u1, v0, n, r1, g1, b1, light);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f nm, Vec3 p, float u, float v, Vec3 n, float r, float g, float b, int light) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, 1f).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    // ================================================================== effects (from BladeClient's tick)
    /** The transformation's black ooze and spin, and later the black drops, the glints and the red aura's wisps. */
    static void tickFx(ClientLevel level, LivingEntity e, boolean on, boolean animated, int t) {
        var r = level.random;
        if (on && animated && t <= T_DONE) {
            if (t == T_GRAB) {
                level.playLocalSound(e.getX(), e.getY() + 1.4, e.getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1.0f, 0.8f, false);
            }
            if (t >= T_GRAB && t < T_DONE) {
                // black ooze pouring out of the hands over the kama, the kama whirring round, the aura catching
                float k = Mth.clamp((t - T_GRAB) / (float) (T_COATED - T_GRAB), 0f, 1f);
                for (boolean right : new boolean[]{true, false}) {
                    Vec3 hand = ClientFxJoints.joint(e, right ? "Tool_R" : "Tool_L");
                    if (hand != null) MalakorFx.poisonSplash(level, hand, BladeFxDir.random(r), t < T_COATED ? 2 : 1);
                    Vec3 tip = tip(e, right);
                    if (tip != null && t % 2 == 0) MalakorFx.drip(level, tip);
                    if (r.nextFloat() < k) auraWisp(level, e, right, r);
                }
                if ((t - T_GRAB) % 3 == 0) {
                    float pitch = 0.8f + (t - T_GRAB) / (float) (T_DONE - T_GRAB) * 0.6f;
                    level.playLocalSound(e.getX(), e.getY() + 1.2, e.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.35f, pitch, false);
                }
                if (t == T_GRAB + 2) level.playLocalSound(e.getX(), e.getY() + 1.2, e.getZ(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.0f, 0.7f, false);
                if (t == T_COATED) level.playLocalSound(e.getX(), e.getY() + 1.2, e.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.6f, 0.6f, false);
            }
            if (t == T_DONE - 2) {
                for (boolean right : new boolean[]{true, false}) {
                    Vec3 tip = tip(e, right);
                    if (tip != null) MalakorFx.glint(level, tip);
                }
                level.playLocalSound(e.getX(), e.getY() + 1.2, e.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.4f, false);
            }
            return;
        }
        if (on) {
            for (boolean right : new boolean[]{true, false}) {
                Vec3 tip = tip(e, right);
                if (tip == null) continue;
                if (r.nextInt(14) == 0) MalakorFx.drip(level, tip);
                if (r.nextInt(22) == 0) MalakorFx.glint(level, tip);
                // wisps rising off it: AURA_WISPS a tick on average
                float w = AURA_WISPS;
                while (w >= 1f) { auraWisp(level, e, right, r); w -= 1f; }
                if (r.nextFloat() < w) auraWisp(level, e, right, r);
            }
        } else if (animated && t == T_PUTBACK) {
            level.playLocalSound(e.getX(), e.getY() + 1.4, e.getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 0.9f, 1.1f, false);
        }
    }

    /** A wisp of the red aura rising off a kama, somewhere between its head and its point. */
    private static void auraWisp(ClientLevel level, LivingEntity e, boolean right, net.minecraft.util.RandomSource r) {
        int k = r.nextInt(5);
        Vec3 a = along(e, right, k), b2 = along(e, right, Math.min(4, k + 1));
        if (a == null || b2 == null) return;
        Vec3 at = a.lerp(b2, r.nextDouble()).add(dev.bgblades.client.fx.BladeFx.sphere(r, 0.05));
        Vec3 v = dev.bgblades.client.fx.BladeFx.sphere(r, 0.006).add(0, 0.02 + r.nextDouble() * 0.015, 0);
        dev.bgblades.client.fx.BladeFx.add(level, dev.bgblades.registry.ModParticles.DEMON_AURA.get(), at, v);
    }

    /** A random direction (for the splashes). */
    private static final class BladeFxDir {
        static Vec3 random(net.minecraft.util.RandomSource r) {
            return dev.bgblades.client.fx.BladeFx.sphere(r, 1.0).normalize();
        }
    }

    public static void clear() {
        POINTS.clear();
    }
}
