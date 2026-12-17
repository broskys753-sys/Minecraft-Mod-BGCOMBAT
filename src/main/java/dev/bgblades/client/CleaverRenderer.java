package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.IceFx;
import dev.bgblades.combat.LimbSystem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Kryos' weapons, drawn from the body in Epic Fight's model space (+Y up, +X the body's right, -Z forward; 1 unit =
 * 1 block), like Malakor's kama:
 * <ul>
 *   <li>an iron chain wound round each forearm, elbow to wrist (always), and from the wrist a loose length of it hanging
 *   free - a real chain simulated in the world (verlet: inertia, gravity, air drag, links that do not stretch, the
 *   ground and his body pushing it away), so it swings, trails and drapes as he moves;</li>
 *   <li>once he transforms, an ice cleaver in each fist: a leather-wound grip, a ring for a pommel, a steel guard with
 *   its ends hooked toward the blade, and a broad blade of clear blue ice, cracked, chipped along the edge, icicles
 *   under it, glowing cold - the loose end of the chain runs into the pommel ring (so it hangs in a sagging loop under
 *   the fist). They freeze out of the chains during the transformation (kr_transform), from the ring to the point, and
 *   shatter when he puts them away.</li>
 * </ul>
 */
public final class CleaverRenderer {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kryos.png");
    private static final ResourceLocation ICE = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kryos_ice.png");
    private static final ResourceLocation GLOW = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kryos_glow.png");
    private static final ResourceLocation CRACKS = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kryos_cracks.png");
    private static final ResourceLocation FLAME = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kryos_flame.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    /** The ice lights itself a little (it glows cold), so it never goes black in the shade. */
    private static final int ICE_LIGHT = 0xD000D0;
    /** kr_transform (= anims_kryos): the hands on the grips behind the shoulders, the cleavers pulled out, done. */
    public static final int T_GRAB = 7, T_DRAWN = 11, T_DONE = 22;
    /** kr_sheathe: the cleavers back on the back at this tick. */
    public static final int T_PUTBACK = 10;
    /** How long the frost takes to run down a blade as it comes out (ticks). */
    private static final float FROST_RUN = 5f;

    // the cleaver (model units)
    private static final double GRIP_BACK = 0.15, GRIP_FRONT = 0.08, RING_R = 0.046, RING_WIRE = 0.013, HANDLE_R = 0.027;
    private static final double GUARD_AT = 0.095, BLADE_AT = 0.11, BLADE_LEN = 0.8, BLADE_W0 = 0.13, BLADE_W1 = 0.3, SPINE_T = 0.034;
    /** Where along it the blade is widest (the belly); from there the edge sweeps round up to the point. */
    private static final double BELLY = 0.62;
    private static final int BLADE_SEGS = 16;
    // the chain: the coil round the forearm and the loose length
    private static final double LINK = 0.058, LINK_HW = 0.025, LINK_WIRE = 0.0105, COIL_R = 0.19, COIL_TURNS = 3.2;
    private static final int LOOSE_LINKS = 16;
    /** Nodes of the simulated loose chain (it is drawn as real links along them, whatever its length). */
    private static final int CHAIN_NODES = 24;
    /** Its length at rest (blocks). */
    private static final double LOOSE_LEN = LOOSE_LINKS * LINK;
    // texture columns (kryos.png)
    private static final float U_LEATHER0 = 0f, U_LEATHER1 = 0.24f, U_STEEL0 = 0.26f, U_STEEL1 = 0.48f, U_IRON0 = 0.51f, U_IRON1 = 0.74f,
            U_FROST0 = 0.77f, U_FROST1 = 0.98f;

    private static final Vec3 UP0 = new Vec3(0, 1, 0);

    /** entity id -> {right tip, left tip, right root, left root, right pommel, left pommel} (world), last drawn. */
    private static final Map<Integer, Vec3[]> POINTS = new HashMap<>();
    /** entity id -> the two loose chains (right, left). */
    private static final Map<Integer, ChainSim[]> CHAINS = new HashMap<>();
    /** entity id -> the M1 being played (the cleavers thrown on their chains) and the game time it started. */
    private static final Map<Integer, Object[]> THROWS = new HashMap<>();
    /** entity id -> the trails of the two thrown cleavers: samples {tip, root, nanos}. */
    private static final Map<Integer, java.util.ArrayDeque<Object[]>[]> TRAILS = new HashMap<>();
    private static final ResourceLocation TRAIL = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/kryos_trail.png");
    private static final java.util.List<Runnable> TRAIL_Q = new java.util.ArrayList<>();

    /** An M1 of Kryos starts (AnimationSystem.playAction): its cleavers fly from now on. */
    public static void onThrow(LivingEntity e, dev.bgblades.combat.CombatAction a) {
        THROWS.put(e.getId(), new Object[]{a, e.level().getGameTime()});
    }

    /** The M1 being thrown and how far into it (ticks), or null. */
    private static Object[] throwing(LivingEntity e, float partial) {
        Object[] th = THROWS.get(e.getId());
        if (th == null) return null;
        dev.bgblades.combat.CombatAction a = (dev.bgblades.combat.CombatAction) th[0];
        double t = e.level().getGameTime() - (Long) th[1] + partial;
        if (t > dev.bgblades.combat.KryosM1.total(a) + 1 || dev.bgblades.client.animation.AnimationSystem.current(e) != a) {
            THROWS.remove(e.getId());
            return null;
        }
        return new Object[]{a, t};
    }

    /** entity id -> the two points of the last tick (to see the cleavers swung). */
    private static final Map<Integer, Vec3[]> LAST_TIPS = new HashMap<>();

    private CleaverRenderer() {}

    public static Vec3 tip(LivingEntity e, boolean right) {
        Vec3[] p = POINTS.get(e.getId());
        return p == null ? null : p[right ? 0 : 1];
    }

    /** A point on a cleaver's blade (world), k 0..1 from the root to the point, or null. */
    public static Vec3 along(LivingEntity e, boolean right, double k) {
        Vec3[] p = POINTS.get(e.getId());
        if (p == null || p[right ? 0 : 1] == null || p[right ? 2 : 3] == null) return null;
        return p[right ? 2 : 3].lerp(p[right ? 0 : 1], k);
    }

    private record Frame(Vec3 g, Vec3 h, Vec3 b, Vec3 n) {}

    // ================================================================== state
    /** In his fists (true) or crossed on his back (false). */
    private static boolean inHands(LivingEntity e, float partial) {
        float age = BladeClient.age(e, partial);
        boolean on = BladeClient.stateOn(e), animated = BladeClient.animated(e);
        if (age < 0) return false;
        if (on) return !animated || age >= T_GRAB;
        return animated && age < T_PUTBACK;
    }

    /** The frost running down the blades as they are pulled out: 0 -> 1 (1 = settled). */
    private static float frost(LivingEntity e, float partial) {
        float age = BladeClient.age(e, partial);
        if (age < 0 || !BladeClient.stateOn(e) || !BladeClient.animated(e)) return 1f;
        return Mth.clamp((age - T_GRAB) / FROST_RUN, 0f, 1f);
    }

    // ================================================================== drawing
    static void draw(LivingEntityPatch<?> patch, LivingEntity e, PoseStack poseStack, MultiBufferSource buffer, int light,
                     OpenMatrix4f[] poses, float partial, Armature armature) {
        boolean held = inHands(e, partial);
        float grow = frost(e, partial);
        float time = e.tickCount + partial;
        Vec3 right0 = BladeRenderer.restRight(armature);
        Vec3 fwd0 = UP0.cross(right0).normalize();
        PoseStack.Pose ps = poseStack.last();
        OpenMatrix4f model = patch.getModelMatrix(partial);
        OpenMatrix4f inv = OpenMatrix4f.invert(model, null);
        Vec3 base = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEX));
        Vec3[] points = POINTS.computeIfAbsent(e.getId(), k -> new Vec3[6]);
        ChainSim[] sims = CHAINS.computeIfAbsent(e.getId(), k -> new ChainSim[]{new ChainSim(), new ChainSim()});
        java.util.List<Runnable> ice = new java.util.ArrayList<>();
        java.util.List<Runnable> glow = new java.util.ArrayList<>();
        CRACK_Q.clear();
        FLAME_Q.clear();
        TRAIL_Q.clear();
        TRAIL_Q.clear();
        Object[] th = held ? throwing(e, partial) : null;
        float yawNow = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        long now = System.nanoTime();
        for (boolean right : new boolean[]{true, false}) {
            if (ClientLimbs.shownCut(e, right ? LimbSystem.ARM_R : LimbSystem.ARM_L, partial) != LimbSystem.INTACT) {
                points[right ? 0 : 1] = null;
                continue;
            }
            OpenMatrix4f em = BladeRenderer.jointMatrix(armature, poses, right ? "Hand_R" : "Hand_L");
            OpenMatrix4f tm = BladeRenderer.jointMatrix(armature, poses, right ? "Tool_R" : "Tool_L");
            OpenMatrix4f ed = BladeRenderer.delta(armature, poses, right ? "Hand_R" : "Hand_L");
            if (em == null || tm == null || ed == null) continue;
            Vec3 elbow = BladeRenderer.pos(em), wrist = BladeRenderer.pos(tm);
            Vec3 axis = wrist.subtract(elbow);
            double fl = axis.length();
            if (fl < 1e-4) continue;
            axis = axis.scale(1 / fl);
            // ---- the coil round the forearm
            Vec3 cx = BladeRenderer.dir(ed, fwd0);
            if (cx == null) cx = fwd0;
            cx = cx.subtract(axis.scale(axis.dot(cx)));
            if (cx.lengthSqr() < 1e-6) cx = right0.subtract(axis.scale(axis.dot(right0)));
            cx = cx.normalize();
            Vec3 cy = axis.cross(cx).normalize();
            Vec3[] coil = coil(elbow, axis, cx, cy, fl * 0.12, fl * 0.95, right ? 1 : -1);
            links(vc, ps, coil, cx, light);
            final Vec3[] coilF = coil;
            ice.add(() -> chainIcicles(ICE_VC, ps, coilF, 4, 1));
            Vec3 anchorM = coil[coil.length - 1];
            // ---- the cleaver: in the fist, on the back, or flying on its chain (an M1)
            Frame f = held ? handFrame(armature, poses, right, fwd0) : backFrame(armature, poses, right, right0, fwd0);
            Vec3 thrownW = null, sheetInW = null;
            if (held && th != null) {
                dev.bgblades.combat.CombatAction act = (dev.bgblades.combat.CombatAction) th[0];
                double tt = (Double) th[1];
                thrownW = dev.bgblades.combat.KryosM1.world(act, right, tt, base, yawNow);
                if (thrownW != null) {
                    Vec3 ahead = dev.bgblades.combat.KryosM1.world(act, right, tt + 0.3, base, yawNow);
                    Vec3 behind = dev.bgblades.combat.KryosM1.world(act, right, tt - 0.3, base, yawNow);
                    Vec3 wristW = BladeRenderer.toWorld(model, base, anchorM);
                    sheetInW = wristW.add(thrownW.subtract(wristW).scale(0.3));
                    Vec3 hW = thrownW.subtract(wristW);
                    if (hW.lengthSqr() < 1e-4) hW = new Vec3(0, -1, 0);
                    hW = hW.normalize();
                    Vec3 vW = (ahead != null ? ahead : thrownW).subtract(behind != null ? behind : thrownW);
                    Vec3 bW = vW.subtract(hW.scale(hW.dot(vW)));
                    if (bW.lengthSqr() < 1e-6) bW = new Vec3(0, -1, 0).subtract(hW.scale(-hW.y));
                    if (bW.lengthSqr() < 1e-6) bW = new Vec3(1, 0, 0);
                    bW = bW.normalize();
                    // the grip there: the blade out along the pull of the chain, its edge leading the swing
                    Vec3 gM = toModel(inv, base, thrownW);
                    // leaving the fist / coming back into it: from the grip in the hand to the flight
                    double blend = dev.bgblades.combat.KryosM1.outness(act, right, tt, 1.0);
                    if (blend < 1) gM = f.g().add(gM.subtract(f.g()).scale(blend * blend * (3 - 2 * blend)));
                    Vec3 hM = toModel(inv, base, thrownW.add(hW)).subtract(gM).normalize();
                    Vec3 bM = toModel(inv, base, thrownW.add(bW)).subtract(gM).normalize();
                    f = new Frame(gM, hM, bM, hM.cross(bM).normalize());
                }
            }
            if (DEBUG && e == net.minecraft.client.Minecraft.getInstance().player && e.tickCount % 20 == 0 && right && e.tickCount != lastLog) {
                lastLog = e.tickCount;
                BGBlades.LOGGER.info("[autotest] kryos draw grow={} held={} frame={} coil={} age={} on={}", grow, held, f != null, coil.length,
                        BladeClient.age(e, partial), BladeClient.stateOn(e));
            }
            Vec3 ringM = null;
            if (f != null) {
                ringM = f.g.subtract(f.h.scale(GRIP_BACK + RING_R * 0.9));
                if (!held) ringM = null; // on the back: the chain hangs free
                Vec3[] pts;
                try {
                    pts = cleaver(vc, ps, f, light, grow, time, held, ice, glow, buffer);
                } catch (Throwable ex) {
                    if (DEBUG) BGBlades.LOGGER.info("[autotest] kryos cleaver failed", ex);
                    throw ex;
                }
                points[right ? 0 : 1] = BladeRenderer.toWorld(model, base, pts[0]);
                points[right ? 2 : 3] = BladeRenderer.toWorld(model, base, pts[1]);
                points[right ? 4 : 5] = ringM != null ? BladeRenderer.toWorld(model, base, ringM) : null;
            } else {
                points[right ? 0 : 1] = null;
                points[right ? 2 : 3] = null;
            }
            // ---- the loose chain, in the world, then back into the model to be drawn
            ChainSim sim = sims[right ? 0 : 1];
            Vec3 anchorW = BladeRenderer.toWorld(model, base, anchorM);
            Vec3 endW = ringM != null ? BladeRenderer.toWorld(model, base, ringM) : null;
            if (thrownW != null && endW != null) {
                double want = endW.distanceTo(anchorW) * 1.02 + 0.05;
                sim.seg = Math.max(LOOSE_LEN, want) / sim.n;
            } else {
                sim.seg = LOOSE_LEN / sim.n;
            }
            sim.step(e, anchorW, endW, now);
            // the trail of a thrown cleaver: a ribbon of cold light along where the blade passed
            java.util.ArrayDeque<Object[]>[] trails = TRAILS.computeIfAbsent(e.getId(), k -> new java.util.ArrayDeque[]{new java.util.ArrayDeque<>(), new java.util.ArrayDeque<>()});
            java.util.ArrayDeque<Object[]> tr = trails[right ? 0 : 1];
            if (thrownW != null && points[right ? 0 : 1] != null && sheetInW != null) {
                Object[] lastS = tr.peekLast();
                if (lastS == null || (Long) lastS[2] < now - 4_000_000L)
                    tr.addLast(new Object[]{points[right ? 0 : 1], sheetInW, now});
            }
            while (!tr.isEmpty() && (Long) tr.peekFirst()[2] < now - TRAIL_NANOS) tr.removeFirst();
            if (tr.size() >= 2) {
                Object[][] smp = tr.toArray(new Object[0][]);
                TRAIL_Q.add(() -> trail(GLOW_VC, ps, inv, base, smp, now));
            }
            Vec3[] loose = new Vec3[sim.n + 1];
            for (int i = 0; i <= sim.n; i++) loose[i] = toModel(inv, base, sim.lerped(i));
            loose[0] = anchorM;
            if (ringM != null) loose[sim.n] = ringM;
            // real links all along it, however far it has paid out
            loose = resample(loose, LINK);
            links(vc, ps, loose, cx, light);
            final Vec3[] looseF = loose;
            ice.add(() -> chainIcicles(ICE_VC, ps, looseF, 3, 2));
        }
        try {
            if (!ice.isEmpty()) {
                ICE_VC = buffer.getBuffer(RenderType.entityCutoutNoCull(ICE));
                for (Runnable r : ice) r.run();
            }
        } catch (Throwable ex) {
            if (DEBUG && e.tickCount % 20 == 0) BGBlades.LOGGER.info("[autotest] kryos ice failed", ex);
        }
        if (!TRAIL_Q.isEmpty()) {
            GLOW_VC = buffer.getBuffer(RenderType.eyes(TRAIL)); // additive: a sheet of light
            for (Runnable r : TRAIL_Q) r.run();
        }
        if (!CRACK_Q.isEmpty()) {
            GLOW_VC = buffer.getBuffer(RenderType.entityTranslucentEmissive(CRACKS));
            for (Runnable r : CRACK_Q) r.run();
        }
        if (!FLAME_Q.isEmpty()) {
            GLOW_VC = buffer.getBuffer(RenderType.entityTranslucentEmissive(FLAME));
            for (Runnable r : FLAME_Q) r.run();
        }
        if (!glow.isEmpty()) {
            GLOW_VC = buffer.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
            for (Runnable r : glow) r.run();
        }
        CRACK_Q.clear();
        FLAME_Q.clear();
        ICE_VC = null;
        GLOW_VC = null;
    }

    private static VertexConsumer ICE_VC, GLOW_VC;
    /** The glowing cracks over the ice, the cold blue fire round the blades (drawn last, emissive). */
    private static final java.util.List<Runnable> CRACK_Q = new java.util.ArrayList<>(), FLAME_Q = new java.util.ArrayList<>();
    private static final boolean DEBUG = Boolean.getBoolean("bgblades.autotest");
    private static int lastLog = -1;

    /** How long a trail lasts (nanoseconds). */
    private static final long TRAIL_NANOS = 300_000_000L;

    /** Points along a polyline 'step' apart (by length along it). */
    private static Vec3[] resample(Vec3[] p, double step) {
        java.util.List<Vec3> out = new java.util.ArrayList<>();
        out.add(p[0]);
        double carry = 0;
        for (int i = 0; i + 1 < p.length; i++) {
            Vec3 a = p[i], b = p[i + 1];
            double len = a.distanceTo(b);
            if (len < 1e-9) continue;
            double d = step - carry;
            while (d <= len) {
                out.add(a.lerp(b, d / len));
                d += step;
            }
            carry = len - (d - step);
        }
        if (out.get(out.size() - 1).distanceToSqr(p[p.length - 1]) > 1e-6) out.add(p[p.length - 1]);
        return out.toArray(new Vec3[0]);
    }

    /**
     * The trail: a ribbon from each sample's blade root to its point, ice-blue, white at the newest, fading out over
     * TRAIL_NANOS (emissive).
     */
    private static void trail(VertexConsumer vc, PoseStack.Pose ps, OpenMatrix4f inv, Vec3 base, Object[][] smp, long now) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        for (int i = 0; i + 1 < smp.length; i++) {
            Vec3 t0 = toModel(inv, base, (Vec3) smp[i][0]), r0 = toModel(inv, base, (Vec3) smp[i][1]);
            Vec3 t1 = toModel(inv, base, (Vec3) smp[i + 1][0]), r1 = toModel(inv, base, (Vec3) smp[i + 1][1]);
            float a0 = 1f - (now - (Long) smp[i][2]) / (float) TRAIL_NANOS, a1 = 1f - (now - (Long) smp[i + 1][2]) / (float) TRAIL_NANOS;
            a0 = Mth.clamp(a0, 0f, 1f);
            a1 = Mth.clamp(a1, 0f, 1f);
            // the ribbon a little wider than the blade, out past its point
            Vec3 o0 = t0.add(t0.subtract(r0).scale(0.12)), o1 = t1.add(t1.subtract(r1).scale(0.12));
            Vec3 i0 = r0, i1 = r1;
            float u0 = i / (float) smp.length, u1 = (i + 1) / (float) smp.length;
            Vec3[] p = {i0, o0, o1, i1};
            float[] u = {u0, u0, u1, u1}, v = {0f, 1f, 1f, 0f}, al = {a0, a0, a1, a1};
            for (int pass = 0; pass < 2; pass++) {
                for (int k = 0; k < 4; k++) {
                    int j = pass == 0 ? k : 3 - k;
                    float w = al[j];
                    vc.vertex(mm, (float) p[j].x, (float) p[j].y, (float) p[j].z).color((0.18f + 0.6f * w * w) * w, (0.55f + 0.35f * w) * w, 1f * w, w)
                            .uv(u[j], v[j]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nm, 0f, 1f, 0f).endVertex();
                }
            }
        }
    }

    /** World -> Epic Fight model space (the inverse of BladeRenderer.toWorld). */
    private static Vec3 toModel(OpenMatrix4f inv, Vec3 base, Vec3 w) {
        Vec3 d = w.subtract(base);
        return OpenMatrix4f.transform(inv, new Vec3(-d.x, d.y, -d.z));
    }

    /** In the fist: gripped like a sword (the handle out of the fist, the edge down with the arm hanging). */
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

    /** On the back: the two crossed in an X, the grips up behind the shoulders, the blades down and out by the hips. */
    private static Frame backFrame(Armature armature, OpenMatrix4f[] poses, boolean right, Vec3 right0, Vec3 fwd0) {
        OpenMatrix4f m = BladeRenderer.jointMatrix(armature, poses, "Chest"), d = BladeRenderer.delta(armature, poses, "Chest");
        if (m == null || d == null) return null;
        Vec3 U = BladeRenderer.dir(d, UP0), F = BladeRenderer.dir(d, fwd0), R = BladeRenderer.dir(d, right0);
        if (U == null || F == null || R == null) return null;
        double sg = right ? 1 : -1;
        // the grip behind the shoulder (where the hand takes it), the blade down across the back to the other hip,
        // its edge out, its flat against the back
        Vec3 g = BladeRenderer.pos(m).add(U.scale(0.3)).subtract(F.scale(0.24)).add(R.scale(0.2 * sg));
        Vec3 h = U.scale(-0.88).add(R.scale(-0.48 * sg)).normalize();
        Vec3 b = R.scale(0.88 * sg).add(U.scale(0.48)).normalize();
        b = b.subtract(h.scale(h.dot(b))).normalize();
        return new Frame(g, h, b, h.cross(b).normalize());
    }

    /** Points of a helix round the forearm (from t0 to t1 along it), one a link apart. */
    private static Vec3[] coil(Vec3 elbow, Vec3 axis, Vec3 cx, Vec3 cy, double t0, double t1, int handed) {
        java.util.List<Vec3> out = new java.util.ArrayList<>();
        int fine = 400;
        Vec3 last = null;
        for (int i = 0; i <= fine; i++) {
            double u = i / (double) fine;
            double a = u * Math.PI * 2 * COIL_TURNS * handed;
            // a little loose and uneven, like a chain wound by hand
            double r = COIL_R * (1 + 0.05 * Math.sin(u * 23.0));
            Vec3 p = elbow.add(axis.scale(t0 + (t1 - t0) * u)).add(cx.scale(Math.cos(a) * r)).add(cy.scale(Math.sin(a) * r));
            if (last == null || p.distanceTo(last) >= LINK || i == fine) {
                if (last == null || p.distanceTo(last) > LINK * 0.5) {
                    out.add(p);
                    last = p;
                }
            }
        }
        return out.toArray(new Vec3[0]);
    }

    /**
     * Chain links along a polyline (one link per segment), each an oval ring of round wire, every other one turned a
     * quarter round its length so they hang through each other. 'ref' starts the turn (carried along the chain).
     */
    private static void links(VertexConsumer vc, PoseStack.Pose ps, Vec3[] p, Vec3 ref, int light) {
        Vec3 side = ref;
        for (int i = 0; i + 1 < p.length; i++) {
            Vec3 a = p[i], b = p[i + 1];
            Vec3 u = b.subtract(a);
            double len = u.length();
            if (len < 1e-5) continue;
            u = u.scale(1 / len);
            // carry the side along without twisting (parallel transport), then a quarter turn every other link
            Vec3 s0 = side.subtract(u.scale(u.dot(side)));
            if (s0.lengthSqr() < 1e-6) s0 = Math.abs(u.y) < 0.9 ? UP0.cross(u) : new Vec3(1, 0, 0).cross(u);
            s0 = s0.normalize();
            side = s0;
            Vec3 sd = i % 2 == 0 ? s0 : u.cross(s0).normalize();
            link(vc, ps, a.add(b).scale(0.5), u, sd, len * 0.5 + LINK_WIRE * 1.6, LINK_HW, light, i);
        }
    }

    /** One link: an oval of wire round c, its length along u, its width along sd. */
    private static void link(VertexConsumer vc, PoseStack.Pose ps, Vec3 c, Vec3 u, Vec3 sd, double hl, double hw, int light, int k) {
        int segs = 8, sides = 4;
        Vec3 w = u.cross(sd).normalize();
        Vec3[] prev = null;
        float shade = 0.78f + 0.18f * ((k * 7) % 5) / 4f;
        for (int i = 0; i <= segs; i++) {
            double th = Math.PI * 2 * i / segs;
            // a stadium-ish oval: flatter along the sides
            double cu = Math.cos(th), su = Math.sin(th);
            Vec3 at = c.add(u.scale(Math.signum(cu) * Math.pow(Math.abs(cu), 0.8) * hl)).add(sd.scale(Math.signum(su) * Math.pow(Math.abs(su), 0.8) * hw));
            Vec3 radial = u.scale(cu / hl).add(sd.scale(su / hw)).normalize();
            Vec3[] ring = new Vec3[sides];
            for (int j = 0; j < sides; j++) {
                double ph = Math.PI * 2 * j / sides + Math.PI / 4;
                ring[j] = at.add(radial.scale(Math.cos(ph) * LINK_WIRE)).add(w.scale(Math.sin(ph) * LINK_WIRE));
            }
            if (prev != null) {
                for (int j = 0; j < sides; j++) {
                    int j2 = (j + 1) % sides;
                    double ph = Math.PI * 2 * (j + 0.5) / sides + Math.PI / 4;
                    Vec3 nn = radial.scale(Math.cos(ph)).add(w.scale(Math.sin(ph)));
                    float ua = U_IRON0 + (U_IRON1 - U_IRON0) * j / sides, ub = U_IRON0 + (U_IRON1 - U_IRON0) * (j + 1) / sides;
                    // frosted steel: cold, the tops of the links whitened by rime
                    float fr = nn.y > 0.3 ? 1.12f : 1f;
                    face(vc, ps, prev[j], prev[j2], ring[j2], ring[j], ua, ub, 0.2f, 0.8f, nn, shade * 0.9f * fr, shade * 0.95f * fr, shade * 1.08f * fr,
                            shade * 0.9f * fr, shade * 0.95f * fr, shade * 1.08f * fr, light);
                }
            }
            prev = ring;
        }
    }

    /**
     * Draws one cleaver, after the user's picture; returns {point, blade root} (model space):
     * <ul>
     *   <li>a long grip wound in dark leather, a ring of frosted steel for a pommel (icicles under it, glowing cold);</li>
     *   <li>a long steel guard across, both ends hooked toward the blade into points, icicles hanging off it;</li>
     *   <li>a broad cleaver blade of clear blue ice: a straight thick spine (a step cut into it by the guard), a fuller
     *   line down the middle, a pale frosted bevel along the edge and round the slanted end, chips out of the edge,
     *   white cracks glowing cyan inside, icicles hanging under it;</li>
     *   <li>round it, cold blue fire licking off the spine, the edge and the point, and splinters of ice floating about
     *   it, turning.</li>
     * </ul>
     * grow 0..1: the frost running down it as it is pulled out (1 = settled).
     */
    private static Vec3[] cleaver(VertexConsumer vc, PoseStack.Pose ps, Frame f, int light, float grow, float time, boolean held,
                                  java.util.List<Runnable> ice, java.util.List<Runnable> glow, MultiBufferSource buffer) {
        Vec3 g = f.g, h = f.h, b = f.b, n = f.n;
        Vec3 down = UP0.scale(-1);
        // ---- the grip: dark leather wound round it, ridges where the strips cross
        Vec3 h0 = g.subtract(h.scale(GRIP_BACK)), h1 = g.add(h.scale(GRIP_FRONT));
        tube(vc, ps, h0, h1, HANDLE_R, h, b, U_LEATHER0, U_LEATHER1, 0.75f, 0.76f, 0.8f, light);
        for (int i = 0; i < 9; i++) {
            Vec3 c = h0.add(h.scale(0.012 + i * (GRIP_BACK + GRIP_FRONT - 0.024) / 8));
            tube(vc, ps, c.subtract(h.scale(0.005)), c.add(h.scale(0.005)), HANDLE_R * 1.14, h, b, U_LEATHER0, U_LEATHER1, 0.55f, 0.56f, 0.6f, light);
        }
        // a steel collar at each end of the grip
        tube(vc, ps, h0.subtract(h.scale(0.014)), h0.add(h.scale(0.006)), HANDLE_R * 1.3, h, b, U_STEEL0, U_STEEL1, 0.8f, 0.86f, 0.95f, light);
        tube(vc, ps, h1.subtract(h.scale(0.006)), h1.add(h.scale(0.012)), HANDLE_R * 1.25, h, b, U_STEEL0, U_STEEL1, 0.8f, 0.86f, 0.95f, light);
        // ---- the pommel: a ring of frosted steel, glowing cold, icicles under it
        Vec3 rc = h0.subtract(h.scale(RING_R + 0.008));
        torus(vc, ps, rc, h, b, RING_R, RING_WIRE, light);
        final Vec3 RC = rc;
        ice.add(() -> {
            for (int k = 0; k < 4; k++) {
                double a = Math.PI * 2 * (k + 0.3) / 4;
                Vec3 at = RC.add(h.scale(Math.cos(a) * RING_R)).add(b.scale(Math.sin(a) * RING_R));
                if (at.y > RC.y + RING_R * 0.3) continue;
                crystal(ICE_VC, ps, at, down, n, 0.025 + 0.012 * (k % 2), 0.006);
            }
        });
        glow.add(() -> {
            for (int k = 0; k < 10; k++) {
                double a0 = Math.PI * 2 * k / 10, a1 = Math.PI * 2 * (k + 1) / 10;
                Vec3 d0 = h.scale(Math.cos(a0)).add(b.scale(Math.sin(a0))), d1 = h.scale(Math.cos(a1)).add(b.scale(Math.sin(a1)));
                double r0 = RING_R - RING_WIRE * 2, r1 = RING_R + RING_WIRE * 2.6;
                glowQuad(GLOW_VC, ps, RC.add(d0.scale(r0)), RC.add(d1.scale(r0)), RC.add(d1.scale(r1)), RC.add(d0.scale(r1)), 0.55f, 0.85f, 1f, 0.5f);
            }
        });
        // ---- the guard: a long steel bar across, both ends hooked toward the blade into points
        Vec3 gc = g.add(h.scale(GUARD_AT));
        int gs = 12;
        Vec3[] gp = new Vec3[gs + 1];
        for (int i = 0; i <= gs; i++) {
            double sg = -1 + 2.0 * i / gs; // -1 = the spine side, +1 = the edge side
            double reach = sg < 0 ? 0.13 : 0.17;
            double hook = Math.pow(Math.abs(sg), 4) * 0.07;
            gp[i] = gc.add(b.scale(sg * reach)).add(h.scale(hook));
        }
        for (int i = 0; i < gs; i++) {
            double t = Math.abs(i + 0.5 - gs / 2.0) / (gs / 2.0);
            box(vc, ps, gp[i], gp[i + 1], b, n, 0.016 - 0.011 * t * t, 0.024 - 0.012 * t * t, light);
        }
        final Vec3[] GP = gp;
        ice.add(() -> {
            for (int i : new int[]{2, 4, 8, 10}) crystal(ICE_VC, ps, GP[i], down, n, 0.03 + 0.012 * (i % 3), 0.007);
            // frost on the guard: a thin white crust along its top
            for (int i = 0; i < gs; i++)
                solid(ICE_VC, ps, GP[i].add(n.scale(0.025)), GP[i + 1].add(n.scale(0.025)), GP[i + 1].add(n.scale(0.025)).subtract(h.scale(0.012)),
                        GP[i].add(n.scale(0.025)).subtract(h.scale(0.012)), 0.9f, 0.98f, 0.1f, 0.3f, n, 0.92f, 0.97f, 1f);
        });
        // ---- the blade
        Vec3 root = g.add(h.scale(BLADE_AT));
        int N = BLADE_SEGS;
        double L = BLADE_LEN;
        // across the blade: 0 = spine, the fuller line, the bevel line, 1 = edge
        final double F0 = 0.36, F1 = 0.43, BV = 0.8;
        Vec3[] sp = new Vec3[N + 1], ed = new Vec3[N + 1];
        double[] ts = new double[N + 1];
        // the shape of General Kai's blades (Kung Fu Panda 3): a broad single-edged dao - narrow at the guard, the edge
        // swelling out into a deep belly toward the end, then sweeping round and up to a sharp point on the line of the
        // back; the back runs nearly straight, curving a little toward the edge at the end; the whole blade sweeps
        // gently back like a sabre
        for (int i = 0; i <= N; i++) {
            double u = i / (double) N;
            double w;
            if (u <= BELLY) w = BLADE_W0 + (BLADE_W1 - BLADE_W0) * Math.pow(u / BELLY, 1.25);
            else {
                double q = (u - BELLY) / (1 - BELLY);
                w = BLADE_W1 * Math.pow(Math.cos(q * Math.PI / 2), 0.75);
            }
            double sweep = 0.05 * u * u;                    // the sabre's sweep back
            double hook = u > 0.8 ? 0.03 * Math.pow((u - 0.8) / 0.2, 2) : 0; // the back curving down to the point
            double chip = (i > 1 && i < N - 1) ? 0.012 * Math.max(0, Math.sin(i * 12.9 + 1.3)) * Math.abs(Math.sin(i * 4.1 + 0.4)) : 0;
            Vec3 along = root.add(h.scale(L * u));
            sp[i] = along.subtract(b.scale(0.04 + sweep - hook));
            ed[i] = along.add(b.scale(Math.max(0.004, w - 0.04 - sweep + hook * 0.4 - chip)));
            if (i == N) ed[i] = sp[i].add(b.scale(0.004));
            ts[i] = SPINE_T * (1 - 0.35 * u) + 0.007;
        }
        final Vec3[] SP = sp, ED = ed;
        final double[] TS = ts;
        final float front = grow;
        ice.add(() -> {
            VertexConsumer ic = ICE_VC;
            for (int i = 0; i < N; i++) {
                float v0 = (float) i / N, v1 = (float) (i + 1) / N;
                for (int side = -1; side <= 1; side += 2) {
                    Vec3[] q0 = section(SP[i], ED[i], n.scale(side), TS[i], F0, F1, BV);
                    Vec3[] q1 = section(SP[i + 1], ED[i + 1], n.scale(side), TS[i + 1], F0, F1, BV);
                    Vec3 ns = n.scale(side);
                    // spine -> fuller, the fuller groove, fuller -> bevel line, the frosted bevel down to the edge
                    solid(ic, ps, q0[0], q1[0], q1[1], q0[1], 0f, 0.36f, v0, v1, ns.add(b.scale(-0.12)).normalize(), 0.7f, 0.86f, 1f);
                    solid(ic, ps, q0[1], q1[1], q1[2], q0[2], 0.36f, 0.43f, v0, v1, ns.add(b.scale(0.3)).normalize(), 0.55f, 0.75f, 0.95f);
                    solid(ic, ps, q0[2], q1[2], q1[3], q0[3], 0.43f, 0.8f, v0, v1, ns, 0.74f, 0.9f, 1f);
                    solid(ic, ps, q0[3], q1[3], q1[4], q0[4], 0.8f, 1f, v0, v1, ns.add(b.scale(0.6)).normalize(), 0.88f, 0.97f, 1f);
                }
                // the spine: a broad flat back, frosted
                solid(ic, ps, SP[i].add(n.scale(TS[i])), SP[i + 1].add(n.scale(TS[i + 1])),
                        SP[i + 1].subtract(n.scale(TS[i + 1])), SP[i].subtract(n.scale(TS[i])), 0.85f, 0.95f, v0, v1, b.scale(-1), 0.82f, 0.92f, 1f);
            }
            // the root against the guard
            Vec3[] r0 = section(SP[0], ED[0], n, TS[0], F0, F1, BV), r1 = section(SP[0], ED[0], n.scale(-1), TS[0], F0, F1, BV);
            for (int k = 0; k < 4; k++)
                solid(ic, ps, r0[k], r0[k + 1], r1[k + 1], r1[k], 0.2f, 0.5f, 0f, 0.1f, h.scale(-1), 0.6f, 0.78f, 0.95f);
            // the slanted end: a frosted bevel all along it, the clear ice inside
            Vec3[] e0 = section(SP[N], ED[N], n, TS[N], F0, F1, BV), e1 = section(SP[N], ED[N], n.scale(-1), TS[N], F0, F1, BV);
            Vec3 nt = h.add(b.scale(-0.35)).normalize();
            float c = front < 1f ? 1f : 0.86f;
            for (int k = 0; k < 4; k++)
                solid(ic, ps, e0[k], e0[k + 1], e1[k + 1], e1[k], 0.85f, 0.98f, 0.9f, 1f, nt, c * 0.88f, c * 0.97f, 1f);
            // icicles hanging off the blade where it faces down (and off the edge and the spine)
            for (int i = 1; i < N; i += 1) {
                Vec3 at = (i % 2 == 0) ? ED[i] : SP[i];
                double len = (0.025 + 0.022 * (((i * 7) % 5) / 4.0)) * (0.5 + 0.5 * front);
                crystal(ic, ps, at, down, n, len, 0.008);
            }
        });
        // the cracks glowing cyan inside the ice (over both faces)
        CRACK_Q.add(() -> {
            for (int i = 0; i < N; i++) {
                float v0 = (float) i / N, v1 = (float) (i + 1) / N;
                for (int side = -1; side <= 1; side += 2) {
                    Vec3[] q0 = section(SP[i], ED[i], n.scale(side * 1.0), TS[i] + 0.0015, F0, F1, BV);
                    Vec3[] q1 = section(SP[i + 1], ED[i + 1], n.scale(side * 1.0), TS[i + 1] + 0.0015, F0, F1, BV);
                    float a = 0.75f + 0.25f * (float) Math.sin(time * 0.15 + i);
                    glowQuadUv(GLOW_VC, ps, q0[0], q1[0], q1[4], q0[4], 0f, 1f, v0, v1, 0.7f, 0.95f, 1f, a);
                }
            }
        });
        // cold blue fire licking off it: tongues rising off the spine, the edge and the end, flickering and running
        float sh = time * 0.06f;
        float fire = (held ? 1f : 0.5f) * (front < 1f ? 1.5f : 1f);
        FLAME_Q.add(() -> {
            for (int layer = 0; layer < 3; layer++) {
                boolean core = layer == 2;
                double R = layer == 0 ? 0.3 : layer == 1 ? 0.19 : 0.09;
                float cr = layer == 0 ? 0.12f : layer == 1 ? 0.3f : 0.75f, cg = layer == 0 ? 0.42f : layer == 1 ? 0.68f : 0.97f;
                float al = (layer == 0 ? 0.45f : layer == 1 ? 0.8f : 0.95f) * fire;
                for (int i = 0; i < N; i++) {
                    double fl0 = flick(time, i), fl1 = flick(time, i + 1);
                    float u0 = (float) i / N * 0.5f + sh + layer * 0.3f, u1 = (float) (i + 1) / N * 0.5f + sh + layer * 0.3f;
                    glowQuadUv(GLOW_VC, ps, SP[i], SP[i + 1], SP[i + 1].subtract(b.scale(R * fl1)).add(h.scale(0.02)), SP[i].subtract(b.scale(R * fl0)).add(h.scale(0.02)),
                            u0, u1, 1f, 0f, cr, cg, 1f, al);
                    glowQuadUv(GLOW_VC, ps, ED[i], ED[i + 1], ED[i + 1].add(b.scale(R * fl1 * 0.8)), ED[i].add(b.scale(R * fl0 * 0.8)),
                            u0 + 0.2f, u1 + 0.2f, 1f, 0f, cr, cg, 1f, al * 0.8f);
                    // and rising off the faces
                    Vec3 c0 = SP[i].lerp(ED[i], 0.5), c1 = SP[i + 1].lerp(ED[i + 1], 0.5);
                    glowQuadUv(GLOW_VC, ps, c0.add(n.scale(TS[i])), c1.add(n.scale(TS[i + 1])), c1.add(n.scale(TS[i + 1] + R * fl1)), c0.add(n.scale(TS[i] + R * fl0)),
                            u0 + 0.4f, u1 + 0.4f, 1f, 0f, cr, cg, 1f, al * 0.6f);
                    glowQuadUv(GLOW_VC, ps, c0.subtract(n.scale(TS[i])), c1.subtract(n.scale(TS[i + 1])), c1.subtract(n.scale(TS[i + 1] + R * fl1)),
                            c0.subtract(n.scale(TS[i] + R * fl0)), u0 + 0.6f, u1 + 0.6f, 1f, 0f, cr, cg, 1f, al * 0.6f);
                }
                Vec3 tp = SP[N].lerp(ED[N], 0.55), w = ED[N].subtract(SP[N]).scale(0.55);
                glowQuadUv(GLOW_VC, ps, tp.subtract(w), tp.add(w), tp.add(w).add(h.scale(R * 1.3 * flick(time, N + 2))),
                        tp.subtract(w).add(h.scale(R * 1.3 * flick(time, N + 5))), sh, sh + 0.5f, 1f, 0f, cr, cg, 1f, al);
            }
        });
        // the frost running down it as it comes out: a bright white band sweeping to the point
        glow.add(() -> {
            VertexConsumer gcv = GLOW_VC;
            for (int i = 0; i < N; i++) {
                Vec3 c0 = SP[i].lerp(ED[i], 0.5), c1 = SP[i + 1].lerp(ED[i + 1], 0.5);
                Vec3 w0 = ED[i].subtract(SP[i]).scale(0.75), w1 = ED[i + 1].subtract(SP[i + 1]).scale(0.75);
                glowQuad(gcv, ps, c0.subtract(w0), c1.subtract(w1), c1.add(w1), c0.add(w0), 0.35f, 0.7f, 1f, 0.16f * fire);
            }
            if (front < 1f) {
                int k = Math.min(N, Math.round(front * N));
                Vec3 c = SP[k].lerp(ED[k], 0.5), w = ED[k].subtract(SP[k]).scale(0.8);
                glowQuad(gcv, ps, c.subtract(w).subtract(h.scale(0.06)), c.subtract(w).add(h.scale(0.06)), c.add(w).add(h.scale(0.06)),
                        c.add(w).subtract(h.scale(0.06)), 0.9f, 0.97f, 1f, 0.95f);
            }
        });
        return new Vec3[]{SP[N].lerp(ED[N], 0.7), root.add(b.scale(0.05))};
    }

    /**
     * The section of the blade at one place, on one side (nside = the side's normal): spine, fuller start, fuller end,
     * bevel line, edge. Thick at the spine, a shallow groove at the fuller, thinning to the bevel and the keen edge.
     */
    private static Vec3[] section(Vec3 sp, Vec3 ed, Vec3 nside, double t, double f0, double f1, double bv) {
        return new Vec3[]{sp.add(nside.scale(t)), sp.lerp(ed, f0).add(nside.scale(t * 0.92)), sp.lerp(ed, f1).add(nside.scale(t * 0.8)),
                sp.lerp(ed, bv).add(nside.scale(t * 0.62)), ed.add(nside.scale(0.0025))};
    }

    /** A splinter of ice: a small long crystal pointed at both ends (an elongated octahedron). */
    private static void shard(VertexConsumer vc, PoseStack.Pose ps, Vec3 c, Vec3 d, Vec3 ref, double r) {
        Vec3 x = ref.subtract(d.scale(d.dot(ref)));
        if (x.lengthSqr() < 1e-8) return;
        x = x.normalize();
        Vec3 y = d.cross(x).normalize();
        Vec3 a = c.add(d.scale(r * 2.2)), z = c.subtract(d.scale(r * 1.6));
        Vec3[] ring = {c.add(x.scale(r)), c.add(y.scale(r * 0.7)), c.subtract(x.scale(r)), c.subtract(y.scale(r * 0.7))};
        for (int k = 0; k < 4; k++) {
            Vec3 p0 = ring[k], p1 = ring[(k + 1) % 4];
            Vec3 nn = p0.add(p1).scale(0.5).subtract(c).normalize();
            solid(vc, ps, p0, a, a, p1, 0.6f, 0.8f, 0.4f, 0.6f, nn.add(d).normalize(), 0.85f, 0.96f, 1f);
            solid(vc, ps, p0, z, z, p1, 0.6f, 0.8f, 0.6f, 0.8f, nn.subtract(d).normalize(), 0.7f, 0.88f, 1f);
        }
    }

    /** Icicles hanging off a chain: one every 'every' links (offset), pointing down. */
    private static void chainIcicles(VertexConsumer vc, PoseStack.Pose ps, Vec3[] p, int every, int off) {
        if (vc == null) return;
        for (int i = off; i + 1 < p.length; i += every) {
            Vec3 mid = p[i].add(p[i + 1]).scale(0.5).subtract(0, LINK_HW * 0.6, 0);
            Vec3 d = p[i + 1].subtract(p[i]);
            Vec3 ref = d.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : d.normalize();
            crystal(vc, ps, mid, UP0.scale(-1), ref.cross(UP0).lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : ref, 0.02 + 0.012 * ((i * 3) % 3), 0.006);
        }
    }

    /** A face of ice (solid, lit by its own cold light), drawn from both sides. */
    private static void solid(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float u0, float u1, float v0, float v1,
                              Vec3 n, float r, float g, float b) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3[] p = {p0, p1, p2, p3};
        float[] u = {u0, u0, u1, u1}, v = {v0, v1, v1, v0};
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                vert(vc, mm, nm, p[i], u[i], v[i], pass == 0 ? n : n.scale(-1), r, g, b, 1f, ICE_LIGHT);
            }
        }
    }

    /** A pointed crystal of ice (a four-sided prism ending in a point) from 'at' along d. */
    private static void crystal(VertexConsumer vc, PoseStack.Pose ps, Vec3 at, Vec3 d, Vec3 ref, double len, double r) {
        Vec3 x = ref.subtract(d.scale(d.dot(ref)));
        if (x.lengthSqr() < 1e-6) x = new Vec3(1, 0, 0).subtract(d.scale(d.x));
        if (x.lengthSqr() < 1e-6) x = new Vec3(0, 0, 1).subtract(d.scale(d.z));
        x = x.normalize();
        Vec3 y = d.cross(x).normalize(), mid = at.add(d.scale(len * 0.6)), tp = at.add(d.scale(len));
        for (int k = 0; k < 4; k++) {
            double a0 = Math.PI * 2 * k / 4 + Math.PI / 4, a1 = Math.PI * 2 * (k + 1) / 4 + Math.PI / 4;
            Vec3 d0 = x.scale(Math.cos(a0)).add(y.scale(Math.sin(a0))), d1 = x.scale(Math.cos(a1)).add(y.scale(Math.sin(a1)));
            Vec3 nn = d0.add(d1).normalize();
            solid(vc, ps, at.add(d0.scale(r)), mid.add(d0.scale(r)), mid.add(d1.scale(r)), at.add(d1.scale(r)), 0.3f, 0.6f, 0.2f, 0.6f, nn, 0.7f, 0.88f, 1f);
            solid(vc, ps, mid.add(d0.scale(r)), tp, tp, mid.add(d1.scale(r)), 0.3f, 0.6f, 0.6f, 0.8f, nn.add(d).normalize(), 0.88f, 0.97f, 1f);
        }
    }

    private static double flick(float time, int i) {
        return 1 + 0.2 * Math.sin(time * 0.7 + i * 1.9) + 0.1 * Math.sin(time * 1.9 + i * 0.7);
    }

    /** A thin pointed cone of ice from 'at' along d. */
    private static void icicle(VertexConsumer vc, PoseStack.Pose ps, Vec3 at, Vec3 d, Vec3 ref, double len, double r) {
        Vec3 x = ref.subtract(d.scale(d.dot(ref)));
        if (x.lengthSqr() < 1e-8) return;
        x = x.normalize();
        Vec3 y = d.cross(x).normalize(), tp = at.add(d.scale(len));
        for (int k = 0; k < 4; k++) {
            double a0 = Math.PI * 2 * k / 4, a1 = Math.PI * 2 * (k + 1) / 4;
            Vec3 d0 = x.scale(Math.cos(a0)).add(y.scale(Math.sin(a0))), d1 = x.scale(Math.cos(a1)).add(y.scale(Math.sin(a1)));
            iceFace(vc, ps, at.add(d0.scale(r)), at.add(d1.scale(r)), tp, tp, 0.5f, 0.7f, 0f, 0.2f, d0.add(d1).normalize(), 0.9f, 0.97f, 1f, 0.85f);
        }
    }

    /** A steel ring (the pommel), in the plane of h and b. */
    private static void torus(VertexConsumer vc, PoseStack.Pose ps, Vec3 c, Vec3 h, Vec3 b, double R, double r, int light) {
        int segs = 12, sides = 5;
        Vec3 w = h.cross(b).normalize();
        Vec3[] prev = null;
        for (int i = 0; i <= segs; i++) {
            double th = Math.PI * 2 * i / segs;
            Vec3 radial = h.scale(Math.cos(th)).add(b.scale(Math.sin(th)));
            Vec3 at = c.add(radial.scale(R));
            Vec3[] ring = new Vec3[sides];
            for (int j = 0; j < sides; j++) {
                double ph = Math.PI * 2 * j / sides;
                ring[j] = at.add(radial.scale(Math.cos(ph) * r)).add(w.scale(Math.sin(ph) * r));
            }
            if (prev != null) {
                for (int j = 0; j < sides; j++) {
                    int j2 = (j + 1) % sides;
                    double ph = Math.PI * 2 * (j + 0.5) / sides;
                    Vec3 nn = radial.scale(Math.cos(ph)).add(w.scale(Math.sin(ph)));
                    face(vc, ps, prev[j], prev[j2], ring[j2], ring[j], U_STEEL0, U_STEEL1, 0.1f, 0.9f, nn, 0.85f, 0.9f, 0.98f, 0.85f, 0.9f, 0.98f, light);
                }
            }
            prev = ring;
        }
    }

    /** A bar of steel from a to b2: half-height hh across (along the other axis), half-depth hd along n. */
    private static void box(VertexConsumer vc, PoseStack.Pose ps, Vec3 a, Vec3 b2, Vec3 bref, Vec3 n, double hh, double hd, int light) {
        Vec3 d = b2.subtract(a);
        if (d.lengthSqr() < 1e-10) return;
        d = d.normalize();
        Vec3 x = n.subtract(d.scale(d.dot(n))).normalize();
        Vec3 y = d.cross(x).normalize();
        Vec3[] o = {x.scale(hd).add(y.scale(hh)), x.scale(-hd).add(y.scale(hh)), x.scale(-hd).add(y.scale(-hh)), x.scale(hd).add(y.scale(-hh))};
        for (int k = 0; k < 4; k++) {
            int k2 = (k + 1) % 4;
            Vec3 nn = o[k].add(o[k2]).normalize();
            face(vc, ps, a.add(o[k]), b2.add(o[k]), b2.add(o[k2]), a.add(o[k2]), U_STEEL0, U_STEEL1, 0.2f, 0.8f, nn,
                    0.8f, 0.84f, 0.92f, 0.8f, 0.84f, 0.92f, light);
        }
    }

    /** An octagonal tube a -> b of radius r. */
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
            float ua = u0 + (u1 - u0) * k / sides, ub = u0 + (u1 - u0) * (k + 1) / sides;
            face(vc, ps, a.add(d0.scale(r)), a.add(d1.scale(r)), b2.add(d1.scale(r)), b2.add(d0.scale(r)), ua, ub, 0f, 1f, d0.add(d1).normalize(),
                    cr, cg, cbl, cr, cg, cbl, light);
        }
        for (int end = 0; end < 2; end++) {
            Vec3 c = end == 0 ? a : b2;
            Vec3 nn = end == 0 ? h.scale(-1) : h;
            for (int k = 0; k < sides; k += 2) {
                double a0 = Math.PI * 2 * k / sides, a1 = Math.PI * 2 * (k + 1) / sides, a2 = Math.PI * 2 * (k + 2) / sides;
                face(vc, ps, c, c.add(x.scale(Math.cos(a0) * r)).add(y.scale(Math.sin(a0) * r)), c.add(x.scale(Math.cos(a1) * r)).add(y.scale(Math.sin(a1) * r)),
                        c.add(x.scale(Math.cos(a2) * r)).add(y.scale(Math.sin(a2) * r)), u0, u1, 0f, 0.2f, nn, cr, cg, cbl, cr, cg, cbl, light);
            }
        }
    }

    private static void face(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float u0, float u1, float v0, float v1,
                             Vec3 n, float r0, float g0, float b0, float r1, float g1, float b1, int light) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        vert(vc, mm, nm, p0, u0, v0, n, r0, g0, b0, 1f, light);
        vert(vc, mm, nm, p1, u0, v1, n, r0, g0, b0, 1f, light);
        vert(vc, mm, nm, p2, u1, v1, n, r1, g1, b1, 1f, light);
        vert(vc, mm, nm, p3, u1, v0, n, r1, g1, b1, 1f, light);
    }

    /** A face of ice: see-through, lit by its own cold light, drawn from both sides. */
    private static void iceFace(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float u0, float u1, float v0, float v1,
                                Vec3 n, float r, float g, float b, float a) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3[] p = {p0, p1, p2, p3};
        float[] u = {u0, u0, u1, u1}, v = {v0, v1, v1, v0};
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                vert(vc, mm, nm, p[i], u[i], v[i], pass == 0 ? n : n.scale(-1), r, g, b, a, FULL_BRIGHT);
            }
        }
    }

    /** An emissive quad with its own uv: p0,p1 at v0, p3,p2 at v1 (u0 at p0/p3, u1 at p1/p2), both sides. */
    private static void glowQuadUv(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float u0, float u1, float v0, float v1,
                                   float r, float g, float b, float a) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3[] p = {p0, p1, p2, p3};
        float[] u = {u0, u1, u1, u0}, v = {v0, v0, v1, v1};
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                vc.vertex(mm, (float) p[i].x, (float) p[i].y, (float) p[i].z).color(r, g, b, Mth.clamp(a, 0f, 1f)).uv(u[i], v[i])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nm, 0f, 1f, 0f).endVertex();
            }
        }
    }

    private static void glowQuad(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a) {
        Matrix4f mm = ps.pose();
        Matrix3f nm = ps.normal();
        Vec3[] p = {p0, p1, p2, p3};
        float[] u = {0f, 0f, 1f, 1f}, v = {0f, 1f, 1f, 0f};
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                int i = pass == 0 ? k : 3 - k;
                vc.vertex(mm, (float) p[i].x, (float) p[i].y, (float) p[i].z).color(r, g, b, Mth.clamp(a, 0f, 1f)).uv(u[i], v[i])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(nm, 0f, 1f, 0f).endVertex();
            }
        }
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f nm, Vec3 p, float u, float v, Vec3 n, float r, float g, float b, float a, int light) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(Math.min(1f, r), Math.min(1f, g), Math.min(1f, b), a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    // ================================================================== the loose chain (world space)
    /**
     * A length of chain hanging from the wrist: LOOSE_LINKS links of LINK each, stepped every frame with a fixed small
     * time step (position verlet): gravity, a little air drag, the links held to their length (no stretch), the ground
     * under it (it lies and slides on blocks with friction) and his body (it does not swing through his legs). Its first
     * node goes with the wrist; with a cleaver in the fist its last node is held in the pommel ring.
     */
    static final class ChainSim {
        final int n = CHAIN_NODES;
        /** The rest length of one segment: the chain pays out and in as the cleaver is thrown and pulled back. */
        double seg = LOOSE_LEN / CHAIN_NODES;
        final double[] x = new double[n + 1], y = new double[n + 1], z = new double[n + 1];
        final double[] px = new double[n + 1], py = new double[n + 1], pz = new double[n + 1];
        /** Positions at the end of the frame before (for drawing between frames nothing is needed: drawn each frame). */
        Vec3 lastA, lastB;
        long lastNanos = -1;
        boolean ready;

        private static final double DT = 1.0 / 120.0, G = 15.0, DRAG = 0.992, NODE_R = 0.018;
        private static final int ITER = 14;

        Vec3 lerped(int i) {
            return new Vec3(x[i], y[i], z[i]);
        }

        void reset(Vec3 a) {
            for (int i = 0; i <= n; i++) {
                x[i] = px[i] = a.x;
                y[i] = py[i] = a.y - i * seg;
                z[i] = pz[i] = a.z;
            }
            ready = true;
        }

        void step(LivingEntity e, Vec3 a, Vec3 b, long now) {
            if (!ready || lastA == null || a.distanceToSqr(lastA) > 9.0 || lastNanos < 0 || now - lastNanos > 500_000_000L) {
                reset(a);
                lastA = a;
                lastB = b;
                lastNanos = now;
                return;
            }
            double dt = (now - lastNanos) / 1e9;
            if (dt < 0.001) return; // drawn twice in one frame
            lastNanos = now;
            dt = Math.min(dt, 0.1);
            int steps = Math.max(1, (int) Math.ceil(dt / DT));
            double h = dt / steps;
            Vec3 a0 = lastA, b0 = lastB != null ? lastB : b;
            for (int s = 1; s <= steps; s++) {
                double k = s / (double) steps;
                Vec3 A = a0.lerp(a, k);
                Vec3 B = b == null ? null : (b0 == null ? b : b0.lerp(b, k));
                integrate(h);
                for (int it = 0; it < ITER; it++) {
                    x[0] = A.x;
                    y[0] = A.y;
                    z[0] = A.z;
                    if (B != null) {
                        x[n] = B.x;
                        y[n] = B.y;
                        z[n] = B.z;
                    }
                    for (int i = 0; i < n; i++) constrain(i, i == 0 ? 0.0 : (B != null && i + 1 == n ? 1.0 : 0.5));
                }
                collide(e);
                x[0] = A.x;
                y[0] = A.y;
                z[0] = A.z;
                if (B != null) {
                    x[n] = B.x;
                    y[n] = B.y;
                    z[n] = B.z;
                }
            }
            lastA = a;
            lastB = b;
        }

        private void integrate(double h) {
            double gy = -G * h * h;
            for (int i = 1; i <= n; i++) {
                double vx = (x[i] - px[i]) * DRAG, vy = (y[i] - py[i]) * DRAG, vz = (z[i] - pz[i]) * DRAG;
                px[i] = x[i];
                py[i] = y[i];
                pz[i] = z[i];
                x[i] += vx;
                y[i] += vy + gy;
                z[i] += vz;
            }
        }

        /** Holds link i (node i to i+1) to its length; w = how much of the correction node i takes (0..1). */
        private void constrain(int i, double w) {
            double dx = x[i + 1] - x[i], dy = y[i + 1] - y[i], dz = z[i + 1] - z[i];
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d < 1e-9) return;
            double diff = (d - seg) / d;
            x[i] += dx * diff * w;
            y[i] += dy * diff * w;
            z[i] += dz * diff * w;
            x[i + 1] -= dx * diff * (1 - w);
            y[i + 1] -= dy * diff * (1 - w);
            z[i + 1] -= dz * diff * (1 - w);
        }

        /** The ground (any block it is in: pushed up on top of it, rubbing) and his body (a column it is pushed out of). */
        private void collide(LivingEntity e) {
            var level = e.level();
            double cx = e.getX(), cz = e.getZ(), y0 = e.getY() + 0.1, y1 = e.getY() + e.getBbHeight() - 0.35;
            double R = 0.2;
            BlockPos.MutableBlockPos bp = new BlockPos.MutableBlockPos();
            for (int i = 1; i <= n; i++) {
                bp.set(Mth.floor(x[i]), Mth.floor(y[i] - NODE_R), Mth.floor(z[i]));
                BlockState st = level.getBlockState(bp);
                if (!st.isAir()) {
                    VoxelShape sh = st.getCollisionShape(level, bp);
                    if (!sh.isEmpty()) {
                        double top = bp.getY() + sh.max(net.minecraft.core.Direction.Axis.Y);
                        if (y[i] - NODE_R < top && y[i] > bp.getY() - 0.5) {
                            y[i] = top + NODE_R;
                            if (py[i] < y[i]) py[i] = y[i] - (y[i] - py[i]) * 0.2;
                            // friction on the ground
                            px[i] = Mth.lerp(0.55, px[i], x[i]);
                            pz[i] = Mth.lerp(0.55, pz[i], z[i]);
                        }
                    }
                }
                if (i >= 2 && y[i] > y0 && y[i] < y1) {
                    double dx = x[i] - cx, dz = z[i] - cz, d = Math.sqrt(dx * dx + dz * dz);
                    if (d < R) {
                        if (d < 1e-6) {
                            dx = 1;
                            dz = 0;
                            d = 1;
                        }
                        x[i] = cx + dx / d * R;
                        z[i] = cz + dz / d * R;
                    }
                }
            }
        }
    }

    // ================================================================== effects (from BladeClient's tick)
    static void tickFx(ClientLevel level, LivingEntity e, boolean on, boolean animated, int t) {
        RandomSource r = level.random;
        Vec3 feet = e.position();
        if (on && animated && t <= T_DONE) {
            if (t == T_GRAB - 2) {
                sound(level, feet.add(0, 1.6, 0), SoundEvents.ARMOR_EQUIP_CHAIN, 1.0f, 0.8f);
                sound(level, feet.add(0, 1.6, 0), SoundEvents.CHAIN_HIT, 0.7f, 1.2f);
            }
            if (t == T_GRAB) {
                // pulled off the back: the ice grinding out, the chains snapping taut into the rings
                sound(level, feet.add(0, 1.6, 0), SoundEvents.GLASS_HIT, 1.0f, 0.6f);
                sound(level, feet.add(0, 1.6, 0), SoundEvents.CHAIN_PLACE, 1.0f, 0.9f);
                sound(level, feet.add(0, 1.6, 0), SoundEvents.AMETHYST_BLOCK_STEP, 1.0f, 0.7f);
            }
            if (t >= T_GRAB && t <= T_DRAWN + 6) {
                // the cold fire catching along each blade as it comes out, from the guard to the point
                float k = Mth.clamp((t - T_GRAB) / FROST_RUN, 0f, 1f);
                for (boolean right : new boolean[]{true, false}) {
                    Vec3 p = along(e, right, r.nextDouble() * Math.max(0.2, k));
                    if (p != null) dev.bgblades.client.fx.PhotonFx.coldFlame(p, 1.0f + 0.3f * r.nextFloat());
                }
                if (t % 2 == 0 && t < T_DRAWN + 2) sound(level, feet.add(0, 1.4, 0), SoundEvents.AMETHYST_BLOCK_STEP, 0.7f, 1.0f + (t - T_GRAB) * 0.12f);
            }
            if (t == T_DRAWN) {
                // out: the cold fire flares up all along both blades
                for (boolean right : new boolean[]{true, false}) {
                    for (int i = 0; i < 4; i++) {
                        Vec3 p = along(e, right, i / 3.0);
                        if (p != null) dev.bgblades.client.fx.PhotonFx.coldFlame(p, 1.4f);
                    }
                }
                sound(level, feet, SoundEvents.SOUL_ESCAPE, 1.2f, 0.7f);
                sound(level, feet, SoundEvents.FIRECHARGE_USE, 0.6f, 0.5f);
                sound(level, feet, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0f, 0.7f);
                sound(level, feet, SoundEvents.PLAYER_HURT_FREEZE, 0.8f, 0.8f);
                EffectsManager.shake(feet, 0.5f, 5);
            }
            if (t == T_DONE - 2) sound(level, feet, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 1.5f);
            return;
        }
        if (on) {
            // thrown on their chains: the cold fire streams off the flying cleavers
            Object[] thr = throwing(e, 0f);
            if (thr != null) {
                dev.bgblades.combat.CombatAction act = (dev.bgblades.combat.CombatAction) thr[0];
                double tt = (Double) thr[1];
                for (boolean right : new boolean[]{true, false}) {
                    Vec3 w = dev.bgblades.combat.KryosM1.world(act, right, tt, e.position(), e.getYRot());
                    if (w != null) {
                        dev.bgblades.client.fx.PhotonFx.coldFlame(w, 1.1f);
                        // the chain burns too, out towards the blade
                        Vec3 sh = e.position().add(0, 1.3, 0);
                        dev.bgblades.client.fx.PhotonFx.coldFlame(sh.add(w.subtract(sh).scale(0.55 + 0.3 * e.getRandom().nextDouble())), 0.7f);
                    }
                    if (dev.bgblades.combat.KryosM1.world(act, right, tt - 1, e.position(), e.getYRot()) == null && w != null)
                        sound(level, w, SoundEvents.CHAIN_HIT, 0.6f, 1.4f);
                }
                // a cleaver crashing into the ground: a burst of cold fire and breaking ice
                for (boolean right : new boolean[]{true, false}) {
                    Vec3 w1 = dev.bgblades.combat.KryosM1.world(act, right, tt, e.position(), e.getYRot());
                    Vec3 w0 = dev.bgblades.combat.KryosM1.world(act, right, tt - 1, e.position(), e.getYRot());
                    if (w1 != null && w0 != null && w1.y - e.getY() < 0.5 && w0.y - e.getY() >= 0.5) {
                        dev.bgblades.client.fx.PhotonFx.coldFlame(w1, 2.2f);
                        sound(level, w1, SoundEvents.GLASS_BREAK, 0.6f, 0.7f);
                        sound(level, w1, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7f, 0.8f);
                    }
                }
            }
            // the cleavers held: the cold fire burning all along them; swung, it streams off them
            Vec3[] last = LAST_TIPS.computeIfAbsent(e.getId(), k -> new Vec3[2]);
            for (boolean right : new boolean[]{true, false}) {
                Vec3 tp = tip(e, right);
                Vec3 prev = last[right ? 0 : 1];
                last[right ? 0 : 1] = tp;
                if (r.nextBoolean()) {
                    Vec3 p = along(e, right, 0.15 + 0.85 * r.nextDouble());
                    if (p != null) dev.bgblades.client.fx.PhotonFx.coldFlame(p, 0.8f + 0.4f * r.nextFloat());
                }
                if (tp != null && prev != null && tp.distanceToSqr(prev) > 0.06 && tp.distanceToSqr(prev) < 9) {
                    for (int i = 0; i < 2; i++) {
                        Vec3 p = along(e, right, 0.4 + 0.6 * r.nextDouble());
                        if (p != null) dev.bgblades.client.fx.PhotonFx.coldFlame(p, 1.0f);
                    }
                }
            }
            if (r.nextInt(50) == 0) sound(level, feet.add(0, 1.0, 0), SoundEvents.SOUL_ESCAPE, 0.25f, 0.6f);
        } else if (animated && t == T_PUTBACK) {
            // back on the back: the fire dies down with a last flicker, the chains clinking
            for (boolean right : new boolean[]{true, false}) {
                Vec3 p = along(e, right, 0.5);
                if (p != null) dev.bgblades.client.fx.PhotonFx.coldFlame(p, 1.2f);
            }
            sound(level, feet.add(0, 1.4, 0), SoundEvents.CHAIN_PLACE, 0.8f, 1.1f);
            sound(level, feet.add(0, 1.4, 0), SoundEvents.FIRE_EXTINGUISH, 0.5f, 1.4f);
        }
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    /** Forgets the chains of bodies not drawn for a while (gone, or out of sight). */
    public static void prune() {
        long now = System.nanoTime();
        Iterator<Map.Entry<Integer, ChainSim[]>> it = CHAINS.entrySet().iterator();
        while (it.hasNext()) {
            ChainSim[] s = it.next().getValue();
            if (s[0].lastNanos > 0 && now - s[0].lastNanos > 10_000_000_000L) it.remove();
        }
    }

    public static void clear() {
        POINTS.clear();
        CHAINS.clear();
        THROWS.clear();
        TRAILS.clear();
        LAST_TIPS.clear();
    }
}
