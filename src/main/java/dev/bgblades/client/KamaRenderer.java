package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.MalakorFx;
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
 * moment he grabs them (mk_transform t17); spun round in the hands while the poison runs over them from the
 * grip to the point; glowing toxic green from then on, the cutting edge left bare and bright.
 * <p>
 * A kama: a wrapped wooden handle, a metal collar, and a curved blade set across the top of the handle whose
 * point hooks back toward the hand, the cutting edge on the inside of the curve.
 */
public final class KamaRenderer {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kama.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    /** mk_transform: the hands close on the handles at T_GRAB, the poison is all over at T_COATED, it ends at T_DONE. */
    public static final int T_GRAB = 17, T_COATED = 42, T_DONE = 48;
    /** mk_sheathe: the kama go back on the back at this tick. */
    public static final int T_PUTBACK = 12;
    /** Turns the kama spin through during phase 2 (fast at first, slowing to the grip). */
    private static final float SPIN_TURNS = 5f;

    // the shape (model units)
    private static final double GRIP_BACK = 0.10, HANDLE_TOP = 0.40, HANDLE_R = 0.026;
    private static final double BLADE_AT = 0.37, BLADE_LEN = 0.52, BLADE_HOOK = 0.17, BLADE_W = 0.12, BLADE_T = 0.017;
    private static final int BLADE_SEGS = 10;

    private static final Vec3 UP0 = new Vec3(0, 1, 0);

    /** entity id -> {right tip, left tip, right root, left root} (world), last drawn: for the effects. */
    private static final Map<Integer, Vec3[]> POINTS = new HashMap<>();

    private KamaRenderer() {}

    /** Where the point of a kama is (world), from the last frame, or null. */
    public static Vec3 tip(LivingEntity e, boolean right) {
        Vec3[] p = POINTS.get(e.getId());
        return p == null ? null : p[right ? 0 : 1];
    }

    private record Frame(Vec3 g, Vec3 h, Vec3 b, Vec3 n) {}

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
        Vec3 right0 = BladeRenderer.restRight(armature);
        Vec3 fwd0 = UP0.cross(right0).normalize();
        PoseStack.Pose ps = poseStack.last();
        OpenMatrix4f model = patch.getModelMatrix(partial);
        Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX));
        Vec3[] points = POINTS.computeIfAbsent(e.getId(), k -> new Vec3[4]);
        for (boolean right : new boolean[]{true, false}) {
            if (inHands && ClientLimbs.shownCut(e, right ? LimbSystem.ARM_R : LimbSystem.ARM_L, partial) != LimbSystem.INTACT) {
                points[right ? 0 : 1] = null;
                continue; // the hand that held it is gone
            }
            Frame f = inHands ? handFrame(armature, poses, right, fwd0) : backFrame(armature, poses, right, right0, fwd0);
            if (f == null) continue;
            if (spin != 0f) f = spun(f, right ? spin : -spin);
            Vec3[] tipRoot = kama(vc, ps, f, light, coat);
            Vec3 tipW = BladeRenderer.toWorld(model, base, tipRoot[0]), rootW = BladeRenderer.toWorld(model, base, tipRoot[1]);
            points[right ? 0 : 1] = tipW;
            points[right ? 2 : 3] = rootW;
            if (inHands) SlashFx.sample(e, right, rootW, tipW, partial);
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
        Vec3 g = BladeRenderer.pos(m).add(U.scale(0.27)).subtract(F.scale(0.19)).add(R.scale(0.17 * s));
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

    /** Draws one kama; returns {point, blade root} (model space). coat 0..1: how far the poison has run. */
    private static Vec3[] kama(VertexConsumer vc, PoseStack.Pose ps, Frame f, int light, float coat) {
        Vec3 g = f.g, h = f.h, b = f.b, n = f.n;
        // handle (wrapped wood), the pommel and the collar (dark metal)
        Vec3 h0 = g.subtract(h.scale(GRIP_BACK)), h1 = g.add(h.scale(HANDLE_TOP));
        tube(vc, ps, h0, h1, HANDLE_R, h, b, 0f, 0.24f, 0.24f, 0.14f, 0.09f, light);
        tube(vc, ps, h0.subtract(h.scale(0.035)), h0, HANDLE_R * 1.5, h, b, 0.3f, 0.7f, 0.33f, 0.33f, 0.36f, light);
        tube(vc, ps, g.add(h.scale(BLADE_AT - 0.03)), g.add(h.scale(HANDLE_TOP + 0.03)), HANDLE_R * 1.45, h, b, 0.3f, 0.7f, 0.30f, 0.30f, 0.34f, light);
        // poison soaking the handle from the grip outward
        float ch = Mth.clamp(coat / 0.35f, 0f, 1f);
        if (ch > 0f) {
            Vec3 c0 = g.subtract(h.scale(GRIP_BACK * ch)), c1 = g.add(h.scale(HANDLE_TOP * ch));
            tube(vc, ps, c0, c1, HANDLE_R * 1.22, h, b, 0.76f, 0.98f, 0.30f, 1.0f, 0.10f, FULL_BRIGHT);
        }
        // the blade
        Vec3 root = g.add(h.scale(BLADE_AT));
        Vec3[] c = new Vec3[BLADE_SEGS + 1], m = new Vec3[BLADE_SEGS + 1];
        double[] w = new double[BLADE_SEGS + 1], t = new double[BLADE_SEGS + 1];
        for (int i = 0; i <= BLADE_SEGS; i++) {
            double u = i / (double) BLADE_SEGS;
            c[i] = root.add(b.scale(BLADE_LEN * u)).subtract(h.scale(BLADE_HOOK * u * u));
            Vec3 tan = b.scale(BLADE_LEN).subtract(h.scale(2 * BLADE_HOOK * u)).normalize();
            Vec3 sp = h.subtract(tan.scale(tan.dot(h)));
            m[i] = sp.lengthSqr() < 1e-8 ? h : sp.normalize(); // toward the spine (the outside of the curve)
            w[i] = BLADE_W * Math.pow(1 - u, 0.65) + 0.004;
            t[i] = BLADE_T * (1 - 0.7 * u) + 0.002;
        }
        float cb = Mth.clamp((coat - 0.35f) / 0.65f, 0f, 1f);
        int coated = Math.round(cb * BLADE_SEGS);
        for (int i = 0; i < BLADE_SEGS; i++) {
            float v0 = (float) i / BLADE_SEGS, v1 = (float) (i + 1) / BLADE_SEGS;
            Vec3 s0 = c[i].add(m[i].scale(w[i] * 0.35)), e0 = c[i].subtract(m[i].scale(w[i] * 0.65));
            Vec3 s1 = c[i + 1].add(m[i + 1].scale(w[i + 1] * 0.35)), e1 = c[i + 1].subtract(m[i + 1].scale(w[i + 1] * 0.65));
            Vec3 n0 = n.scale(t[i]), n1 = n.scale(t[i + 1]);
            // the two faces (spine thick -> edge sharp) and the spine
            face(vc, ps, s0.add(n0), s1.add(n1), e1, e0, 0.27f, 0.73f, v0, v1, n, 0.56f, 0.58f, 0.62f, 0.93f, 0.95f, 0.98f, light);
            face(vc, ps, s0.subtract(n0), s1.subtract(n1), e1, e0, 0.27f, 0.73f, v0, v1, n.scale(-1), 0.56f, 0.58f, 0.62f, 0.93f, 0.95f, 0.98f, light);
            face(vc, ps, s0.add(n0), s1.add(n1), s1.subtract(n1), s0.subtract(n0), 0.27f, 0.73f, v0, v1, m[i], 0.42f, 0.43f, 0.47f, 0.42f, 0.43f, 0.47f, light);
            if (i < coated) {
                // the poison over the flats, from the spine to near the edge (the edge itself stays bare)
                Vec3 p0 = c[i].subtract(m[i].scale(w[i] * 0.36)), p1 = c[i + 1].subtract(m[i + 1].scale(w[i + 1] * 0.36));
                Vec3 q0 = s0.add(m[i].scale(0.004)), q1 = s1.add(m[i + 1].scale(0.004));
                double k0 = t[i] + 0.006, k1 = t[i + 1] + 0.006;
                for (int sd = -1; sd <= 1; sd += 2) {
                    Vec3 o0 = n.scale(k0 * sd), o1 = n.scale(k1 * sd);
                    face(vc, ps, q0.add(o0), q1.add(o1), p1.add(o1.scale(0.55)), p0.add(o0.scale(0.55)), 0.76f, 0.98f, v0, v1, n.scale(sd),
                            0.30f, 1.0f, 0.10f, 0.22f, 0.85f, 0.06f, FULL_BRIGHT);
                }
                face(vc, ps, q0.add(n.scale(k0)), q1.add(n.scale(k1)), q1.subtract(n.scale(k1)), q0.subtract(n.scale(k0)), 0.76f, 0.98f, v0, v1, m[i],
                        0.28f, 0.95f, 0.10f, 0.28f, 0.95f, 0.10f, FULL_BRIGHT);
            }
        }
        return new Vec3[]{c[BLADE_SEGS], root};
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
    /** The transformation's poison and spin, and later the drops and the glints on the points. */
    static void tickFx(ClientLevel level, LivingEntity e, boolean on, boolean animated, int t) {
        var r = level.random;
        if (on && animated && t <= T_DONE) {
            if (t == T_GRAB) {
                level.playLocalSound(e.getX(), e.getY() + 1.4, e.getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1.0f, 0.8f, false);
            }
            if (t >= T_GRAB && t < T_DONE) {
                // the poison pouring out of the hands over the kama, the kama whirring round
                for (boolean right : new boolean[]{true, false}) {
                    Vec3 hand = ClientFxJoints.joint(e, right ? "Tool_R" : "Tool_L");
                    if (hand != null) MalakorFx.poisonSplash(level, hand, BladeFxDir.random(r), t < T_COATED ? 2 : 1);
                    Vec3 tip = tip(e, right);
                    if (tip != null && t % 2 == 0) MalakorFx.drip(level, tip);
                }
                if ((t - T_GRAB) % 3 == 0) {
                    float pitch = 0.8f + (t - T_GRAB) / (float) (T_DONE - T_GRAB) * 0.6f;
                    level.playLocalSound(e.getX(), e.getY() + 1.2, e.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.35f, pitch, false);
                }
                if (t == T_GRAB + 2) level.playLocalSound(e.getX(), e.getY() + 1.2, e.getZ(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.0f, 0.7f, false);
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
            }
        } else if (animated && t == T_PUTBACK) {
            level.playLocalSound(e.getX(), e.getY() + 1.4, e.getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 0.9f, 1.1f, false);
        }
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
