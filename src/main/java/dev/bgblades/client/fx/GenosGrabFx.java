package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bgblades.BGBlades;
import dev.bgblades.client.FighterSkin;
import dev.bgblades.combat.GenosGrabSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.BiFunction;

import static dev.bgblades.combat.GenosGrabSystem.*;

/**
 * 0.227: Genos' second ability (combat/GenosGrabSystem) as it is seen: the three punches; the arm that flies without him, his own
 * out of his model, its fist at the throat of the one it has (his body is drawn without it meanwhile: apart); the thrusters of
 * his back and legs (the user's wish, in this ability only: everywhere else the back stays dark); the arm on again; the ground.
 * The player who does it, and the one it is done to, move themselves on their own clients.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosGrabFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** How large Epic Fight draws a player; his fist at rest (pixels). */
    private static final float SIZE = 0.94f, FIST_X = 6f, FIST_Y = 11.4f;
    /** The throat of the one he has, out of its clip: {tick, towards him, up}. */
    private static final float[][] THROAT = {{0, .14f, 1.35f}, {1, .02f, 1.41f}, {3, -.07f, 1.38f}, {OFF, -.07f, 1.37f}, {OFF + 3, .30f, 1.27f}, {MEET, .31f, 1.27f}};
    /** The nozzles, at rest: joint (FighterSkin.JOINTS), pixels, and where each blows to: the two on his back, the calves, the soles. */
    private static final float[][] NOZZLES = {{11, 2.5f, 21.8f, 2.9f, 3.4f, 17.5f, 7.5f}, {11, -2.5f, 21.8f, 2.9f, -3.4f, 17.5f, 7.5f}, {7, 1.9f, 5.0f, 2.0f, 1.9f, .5f, 4.5f}, {9, -1.9f, 5.0f, 2.0f, -1.9f, .5f, 4.5f},
            {7, 1.9f, 0f, .3f, 1.9f, -5f, .6f}, {9, -1.9f, 0f, .3f, -1.9f, -5f, .6f}};

    private static final class Run {
        final int owner;
        int target;
        int t;
        final Vec3 origin, fwd;
        double d0;
        /** null till the arm goes off; t counts from there again. */
        Frame f;
        /** The nozzles as he was last drawn: {where, where to}. */
        Vec3[] nozzles;
        int seen;

        Run(int owner, int target, Vec3 origin, Vec3 fwd) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    /** How he looked up or down before (NaN: nothing to go back to). */
    private static float home = Float.NaN;

    private GenosGrabFx() {}

    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    // ================================================================== from the server (AkazaFx)
    static void start(ClientLevel level, int owner, int target, float yaw) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run run = new Run(owner, target, a.position(), Vec3.directionFromRotation(0, yaw).normalize());
        run.d0 = target >= 0 && level.getEntity(target) != null ? level.getEntity(target).position().subtract(a.position()).multiply(1, 0, 1).length() : GenosGrabSystem.empty();
        ALL.put(owner, run);
        GenosCam.start(a, target, run.fwd, SHOT + 4);
    }

    static void lost(int owner) {
        Run run = ALL.get(owner);
        if (run != null) run.target = -1;
        if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.getId() == owner) GenosCam.back(Minecraft.getInstance().player, 0);
    }

    static void grab(ClientLevel level, int owner, int target, Frame f) {
        Run run = new Run(owner, target, new Vec3(f.x(), f.y(), f.z()), f.fwd());
        run.f = f;
        ALL.put(owner, run);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        LivingEntity v = level.getEntity(target) instanceof LivingEntity le ? le : null;
        GenosCam.back(a, LEN2 - 11);
        place(Minecraft.getInstance(), run, a, v, 0);
        off(level, run, a, v);
    }

    static void end(int owner) {
        LocalPlayer me = Minecraft.getInstance().player;
        GenosCam.stop(owner);
        if (ALL.remove(owner) != null && me != null && me.getId() == owner) me.setMaxUpStep(0.6f);
    }

    static void unred(ClientLevel level) {
        for (Run r : ALL.values()) if (r.target >= 0 && level.getEntity(r.target) instanceof LivingEntity v) v.hurtTime = 0;
    }

    // ================================================================== his body (FighterSkin, GenosHand, GenosFx)
    /** His right arm is not on him. */
    public static boolean apart(LivingEntity e, float partial) {
        Run c = ALL.get(e.getId());
        return c != null && c.f != null && c.t + partial >= 0.9f && c.t + partial < MEET || GenosHurlFx.apart(e, partial);
    }

    /** How the thrusters on his back glow, 0..1. */
    public static float back(LivingEntity e, float partial) {
        Run c = ALL.get(e.getId());
        return c == null || c.f == null ? Math.max(GenosFlyFx.back(e, partial), GenosShotFx.aloft(e, partial)) : Mth.clamp(Math.min((c.t + partial - LIGHT) / 2.5f, (SLAM + 9 - c.t - partial) / 8f), 0, 1);
    }

    /** How hard they push (blocks of flame). */
    private static float thrust(float t) {
        if (t < LIGHT) return 0;
        if (t < OFF) return 0.30f + 0.10f * (t - LIGHT);
        if (t < MEET - 2) return 2.1f;
        if (t < DIVE) return Mth.lerp(Mth.clamp((t - MEET + 2) / 3, 0, 1), 2.1f, 0.55f);
        return t < SLAM ? 1.7f : 1.7f * Mth.clamp(1 - (t - SLAM) / 2.5f, 0, 1);
    }

    static void posed(LivingEntity e, BiFunction<Integer, Vec3, Vec3> to) {
        Run c = ALL.get(e.getId());
        if (c == null || c.f == null) return;
        Vec3[] n = nozzles(to);
        if (n == null) return;
        c.nozzles = n;
        c.seen = c.t;
    }

    /** Where they are as he is drawn, and where they point; null = not to be had. */
    static Vec3[] nozzles(BiFunction<Integer, Vec3, Vec3> to) {
        Vec3[] n = new Vec3[NOZZLES.length * 2];
        for (int i = 0; i < NOZZLES.length; i++) {
            float[] r = NOZZLES[i];
            n[2 * i] = to.apply((int) r[0], new Vec3(r[1] / 16, r[2] / 16, r[3] / 16));
            n[2 * i + 1] = to.apply((int) r[0], new Vec3(r[4] / 16, r[5] / 16, r[6] / 16));
            if (n[2 * i] == null || n[2 * i + 1] == null) return null;
        }
        return n;
    }

    private static Vec3 drawn(LivingEntity e, float partial) {
        return new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
    }

    /** Where its throat is: the middle of the fist. */
    private static Vec3 throat(Run c, LivingEntity v, float partial) {
        float t = c.t + partial;
        int i = 0;
        while (i < THROAT.length - 2 && t > THROAT[i + 1][0]) i++;
        float u = Mth.clamp((t - THROAT[i][0]) / (THROAT[i + 1][0] - THROAT[i][0]), 0, 1), tall = Mth.clamp(v.getBbHeight() / 1.87f, 0.4f, 1.8f);
        return drawn(v, partial).subtract(c.fwd.scale(Mth.lerp(u, THROAT[i][1], THROAT[i + 1][1]) + c.f.wide())).add(0, Mth.lerp(u, THROAT[i][2], THROAT[i + 1][2]) * (tall > 0.9f && tall < 1.1f ? 1 : tall), 0);
    }

    /** From the arm at rest in his model (blocks) to the world; null = nobody there to hold. */
    private static Matrix4f arm(Run c, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(c.owner) instanceof LivingEntity a) || !(level.getEntity(c.target) instanceof LivingEntity v)) return null;
        float t = c.t + partial;
        Vec3 p = throat(c, v, partial), rt = new Vec3(-c.fwd.z, 0, c.fwd.x);
        // (the fingers round its neck from in front, not the fist in the middle of it: so much more of the arm is seen)
        float grip = 0.2f * Mth.clamp(Math.min(t - 1, MEET - t) / 2.5f, 0, 1);
        // level on the way out; on the way back its shoulder end first, towards him
        Vec3 home = p.subtract(drawn(a, partial).add(0, 1.2, 0).add(c.fwd.scale(0.45)).add(rt.scale(0.16)));
        float u = Mth.clamp((t - OFF) / 5, 0, 1);
        Vec3 way = home.lengthSqr() < 0.04 ? c.fwd : c.fwd.scale(1 - u).add(home.normalize().scale(u)).normalize();
        p = p.subtract(way.scale(grip));
        float yaw = (float) Mth.atan2(-c.fwd.x, c.fwd.z);
        // (it shakes in the grip of its thrusters)
        float roll = 0.05f * Mth.sin(t * 5.3f) + 0.04f * Mth.sin(t * 8.7f);
        return lay(p, way, c.origin, yaw, roll);
    }

    /** The arm at rest -> its fist there, its shoulder end the other way than 'way' (blocks from origin). */
    static Matrix4f lay(Vec3 p, Vec3 way, Vec3 origin, float yaw, float roll) {
        return new Matrix4f().translation((float) (p.x - origin.x), (float) (p.y - origin.y), (float) (p.z - origin.z))
                .rotate(new Quaternionf().rotationTo(new Vector3f(0, -1, 0), way.toVector3f())).rotateY(Mth.PI - yaw + roll).scale(SIZE).translate(-FIST_X / 16, -FIST_Y / 16, 0);
    }

    /** A point of the arm at rest (pixels) on the one that flies. */
    static Vec3 onArm(LivingEntity e, float partial, float x, float y, float z) {
        Run c = ALL.get(e.getId());
        Matrix4f m = c == null || c.f == null ? null : arm(c, partial);
        if (m == null) return GenosHurlFx.onArm(e, partial, x, y, z);
        return m == null ? null : c.origin.add(new Vec3(m.transformPosition(new Vector3f(x / 16, y / 16, z / 16))));
    }

    /** The arms that fly. (with GenosRushFx.arms) */
    static void arms(PoseStack ps, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (ALL.isEmpty() || mc.level == null) return;
        for (Run c : ALL.values()) {
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !apart(a, partial)) continue;
            Matrix4f m = arm(c, partial);
            if (m != null) fly(ps, a, m, c.origin, cam, partial);
        }
    }

    /** The arm itself, there. */
    static void fly(PoseStack ps, LivingEntity a, Matrix4f m, Vec3 origin, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        GenosFx.flying(a, partial);
        Vec3 mid = origin.add(new Vec3(m.transformPosition(new Vector3f(FIST_X / 16, 18 / 16f, 0))));
        if (mid.distanceTo(cam) < 0.6) return; // (it would fill the picture)
        float[] open = GenosFx.open(a, partial);
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        ps.pushPose();
        ps.translate(origin.x - cam.x, origin.y - cam.y, origin.z - cam.z);
        ps.mulPoseMatrix(m);
        ps.last().normal().mul(new org.joml.Matrix3f(m).scale(1 / SIZE));
        FighterSkin.limb(ps.last(), buffer, FighterSkin::right, 1, open == null ? 0 : open[0], LevelRenderer.getLightColor(mc.level, BlockPos.containing(mid)), 1);
        ps.popPose();
        buffer.endBatch();
    }

    /** The jets of his back and legs. (between GenosFire.begin and end) */
    static void jets(float time, float partial) {
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            float t = c.t + partial, len = c.f == null ? 0 : thrust(t);
            if (len < 0.05f || c.nozzles == null || c.t - c.seen > 1 || mc.player != null && c.owner == mc.player.getId() && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            jet(c.nozzles, len, time);
        }
    }

    static void jet(Vec3[] at, float len, float time) {
        for (int i = 0; i < NOZZLES.length; i++) {
            Vec3 n = at[2 * i], w = at[2 * i + 1].subtract(n).normalize();
            float l = len * (i < 2 ? 1 : i < 4 ? 0.45f : 0.75f) * (0.90f + 0.18f * (float) Math.sin(time * 5.2 + 2.1 * i));
            GenosFire.along(GenosFire.JET, n, w.scale(l), 0.18f + l * 0.24f, 0.27f * i % 1f, 0, Math.min(1, 0.5f + len), false);
            GenosFire.facing(GenosFire.GLOW, n, 0.45f + 0.45f * l, 0, 0, 0, 0.55f);
        }
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            home = Float.NaN;
            return;
        }
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run run = it.next();
            int t = ++run.t;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (run.f == null ? LEN1 : LEN2) + 6) {
                it.remove();
                if (mc.player != null && mc.player.getId() == run.owner) mc.player.setMaxUpStep(0.6f);
                continue;
            }
            LivingEntity v = run.target >= 0 && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (run.f == null) {
                step(mc, run, a, v, t);
                punches(mc.level, run, a, v, t);
            } else {
                place(mc, run, a, v, t);
                play(mc.level, run, a, v, t);
            }
        }
    }

    /** The first part: as in his first ability (GenosRushFx.place). */
    private static void step(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (a == mc.player) {
            a.setMaxUpStep(1.05f);
            double[] next = GenosGrabSystem.plan(c.d0, t + 1, v);
            double by = Mth.clamp(next[0] - a.position().subtract(c.origin).dot(c.fwd), -0.4, 2.2);
            if (v != null && by > 0) by = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - (t < P1 ? next[1] - 0.02 : 1.0), 0, by);
            a.setDeltaMovement(c.fwd.x * by, Math.min(0, a.getDeltaMovement().y), c.fwd.z * by);
            tell(mc);
        }
        if (v == null || v == mc.player || !v.isAlive() || t < P1) return;
        Vec3 to = a.position().add(c.fwd.scale(GenosGrabSystem.plan(c.d0, t, v)[1])), by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, v.getY(), to.z);
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (t <= SLAM + 1) {
            Vec3 to = c.f.his(t);
            a.setPos(to.x, to.y, to.z);
            a.fallDistance = 0;
            a.setDeltaMovement(Vec3.ZERO);
            if (a == mc.player) a.setOnGround(t < OFF || t >= SLAM);
            else face(a, c.f.yaw());
        } else if (a == mc.player) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (a == mc.player && t > 0) tell(mc);
        if (v == null || !v.isAlive() && t < SLAM) return;
        Vec3 to = c.f.its(t);
        if (v == mc.player) {
            if (t <= SLAM) {
                if (t == SLAM || mc.level.noCollision(v, v.getBoundingBox().move(to.subtract(v.position())).deflate(1e-3))) v.setPos(to.x, to.y, to.z);
                v.setDeltaMovement(Vec3.ZERO);
                v.setOnGround(t >= SLAM);
                v.fallDistance = 0;
                if (t > 0) tell(mc);
            }
        } else if (t <= SLAM + 6) { // (a few ticks more: what the server last said of it is behind)
            v.hurtTime = 0;
            v.setPos(to.x, to.y, to.z);
            face(v, c.f.yaw() + 180);
        }
    }

    private static void face(LivingEntity e, float yaw) {
        yaw = Mth.wrapDegrees(yaw);
        e.setYRot(yaw);
        e.setYBodyRot(yaw);
        e.setYHeadRot(yaw);
        e.yRotO = e.yBodyRotO = e.yHeadRotO = yaw;
    }

    /** While the camera is not the player the game does not send where he is. */
    private static void tell(Minecraft mc) {
        var p = mc.player;
        if (mc.getCameraEntity() != p) p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
    }

    // ================================================================== where he looks
    private static long lastFrame;

    /** He is turned the way it goes; from the throat to the ground his eyes follow the one he has, then he looks as before. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastFrame) / 1e9f, 0f, 0.1f);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) return;
        Run c = ALL.get(p.getId());
        boolean second = c != null && c.f != null, follow = second && c.t < SLAM + 5 && !GenosCam.active();
        if (c != null && (second ? c.t < SLAM + 6 : c.t < SHOT + 4)) {
            float by = Mth.wrapDegrees((float) (Mth.atan2(c.fwd.z, c.fwd.x) * Mth.RAD_TO_DEG) - 90f - p.getYRot()) * (1f - (float) Math.exp(-22f * dt));
            p.setYRot(p.getYRot() + by);
            p.yRotO += by;
        }
        float want;
        if (follow && mc.level.getEntity(c.target) instanceof LivingEntity v) {
            if (Float.isNaN(home)) home = p.getXRot();
            Vec3 d = v.position().add(0, 1.0, 0).subtract(p.getEyePosition());
            want = Mth.clamp((float) -(Mth.atan2(d.y, Math.max(1.4, d.horizontalDistance())) * Mth.RAD_TO_DEG), -30, c.t > DIVE ? 48 : 34);
        } else if (!Float.isNaN(home)) want = home;
        else return;
        float by = (want - p.getXRot()) * (1f - (float) Math.exp(-(follow ? 8f : 11f) * dt));
        p.setXRot(p.getXRot() + by);
        p.xRotO += by;
        if (!follow && Math.abs(want - p.getXRot()) < 0.6f) home = Float.NaN;
    }

    // ================================================================== what is seen: the three punches
    private static void punches(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position(), f = c.fwd, rt = new Vec3(-f.z, 0, f.x), back = f.scale(-1);
        float k = GojoFx.near(a);
        double d = v == null ? 1.3 : GenosGrabSystem.plan(c.d0, t, v)[1];
        Vec3 right = GenosFx.elbow(a, 0, o.add(rt.scale(0.4)).add(0, 1.0, 0).subtract(f.scale(0.3))), left = GenosFx.elbow(a, 1, o.add(rt.scale(-0.4)).add(0, 1.1, 0).subtract(f.scale(0.2)));
        if (t == 1) {
            GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.30f, 1.5f);
            GenosFx.dust(level, r, o, back, 6);
        }
        if (t == P1 - 2) {
            // up from below: the thruster blows at the ground
            GenosFx.blast(r, right, UP.scale(-1).add(back.scale(0.4)).normalize(), 0.8f * k);
            GojoFx.sound(level, right, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.45f, 1.4f);
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.0f);
        }
        if (t == P1 && v != null) hit(level, r, o.add(f.scale(d - 0.25)).add(0, 1.42, 0), UP.add(f.scale(0.35)).normalize(), k, 0.95f);
        if (t == P2 - 2) {
            GenosFx.blast(r, left, rt.scale(-0.8).add(back.scale(0.5)).normalize(), 0.8f * k);
            GojoFx.sound(level, left, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.45f, 1.6f);
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.2f);
        }
        if (t == P2 && v != null) hit(level, r, o.add(f.scale(d - 0.22)).add(rt.scale(-0.1)).add(0, 1.48, 0), rt.add(f.scale(0.35)).normalize(), k, 1.05f);
        if (t == SHOT - 10) {
            GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.4f, 1.1f);
            GojoFx.sound(level, right, SoundEvents.BLAZE_SHOOT, 0.35f, 1.4f);
        }
        if (t >= SHOT - 10 && t < SHOT - 1) {
            // it gathers: light running in to the fist, the nozzles howling, the ground swept clean behind him
            float u = (t - SHOT + 11) / 10f;
            Vec3 fist = GenosFx.fist(a, 0, right);
            GenosFx.bit(GenosFire.GLOW, fist, (0.7f + 1.4f * u) * k, 0.5f * k, 0, 2.5f, 0.32f + 0.35f * u);
            for (int i = 0; i < 3; i++) {
                Vec3 from = GojoFx.sph(r, 1).normalize().scale((0.8 + 0.4 * r.nextDouble()) * k);
                GenosFx.bit(GenosFire.SPARK, fist.add(from), 0.22f * k, 0.1f, r.nextFloat(), 4, 0.9f).wide(0.045f).vel(from.scale(-0.22), 0, 0);
            }
            GenosFx.sparks(r, right, back.add(0, -0.2, 0), 2 + (int) (4 * u), 0.22, 0.4, 0.10f);
            if (t % 2 == 0) GenosFx.dust(level, r, o, back, 2 + (int) (3 * u));
            EffectsManager.rumble(0.08f + 0.20f * u);
        }
        if (t == SHOT - 1) {
            GenosFx.blast(r, right, back, 1.5f * k);
            GenosFx.bit(GenosFire.RING, right, 0.3f * k, 2.6f * k, 0, 7, 0.8f).dir(back);
            GenosFx.dust(level, r, o, back, 14);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9f, 0.8f);
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.65f);
        }
        if (t == SHOT && v == null) {
            Vec3 p = o.add(f.scale(1.5)).add(0, 1.3, 0);
            GenosFx.bit(GenosFire.RING, p, 0.4f * k, 2.6f * k, 0, 7, 0.6f).dir(f);
            Distortion.add(p, f, 0.4f * k, 2.6f * k, GojoFx.real(), 7, 0.6f);
            GenosFx.sparks(r, p, f, 12, 0.3, 0.5, 0.12f);
        }
    }

    private static void hit(ClientLevel level, RandomSource r, Vec3 p, Vec3 way, float k, float pitch) {
        GenosFx.bit(GenosFire.BURST, p.add(way.scale(0.15)), 0.6f * k, 1.35f * k, 0, 7, 1).vel(way.scale(0.04), 0, 0);
        GenosFx.bit(GenosFire.GLOW, p, 2.2f * k, 1.6f * k, 0, 5, 0.8f);
        GenosFx.bit(GenosFire.RING, p, 0.3f * k, 2.3f * k, 0.2f, 7, 0.9f).dir(way);
        GenosFx.sparks(r, p, way.scale(0.7), 20, 0.28, 0.7, 0.14f);
        for (int i = 0; i < 3; i++) GenosFx.smoke(r, p.add(GojoFx.sph(r, 0.25)), way.scale(0.04), 0.4f * k, 2 + r.nextFloat() * 3, 14, 0.45f);
        Distortion.add(p, way, 0.3f * k, 2.3f * k, GojoFx.real(), 7, 0.7f);
        EffectsManager.shakeOnly(p, 0.5f, 5);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, pitch);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.25f, 1.7f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.13f, 1.8f);
    }

    // ================================================================== the arm off, after it, on again, down
    /** The fist closes on the throat; the shoulder lets go. */
    private static void off(ClientLevel level, Run c, LivingEntity a, LivingEntity v) {
        RandomSource r = level.random;
        Vec3 f = c.fwd, p = c.origin.add(f.scale(1.25)).add(0, 1.28, 0), s = c.origin.add(f.scale(0.6)).add(0, 1.2, 0);
        float k = GojoFx.near(a);
        GenosFx.bit(GenosFire.RING, p, 0.5f * k, 3.4f * k, 0, 8, 1).dir(f);
        GenosFx.bit(GenosFire.GLOW, p, 2.8f * k, 2.0f * k, 0, 6, 0.8f);
        GenosFx.sparks(r, p, f, 26, 0.34, 0.8, 0.15f);
        GenosFx.bit(GenosFire.BURST, s.subtract(f.scale(0.2)), 0.5f * k, 1.5f * k, 0.8f, 8, 0.9f);
        for (int i = 0; i < 6; i++) GenosFx.smoke(r, s.add(GojoFx.sph(r, 0.3)), f.scale(-0.05), 0.5f * k, 1 + r.nextFloat() * 2, 18, 0.5f);
        Distortion.add(p, f, 0.5f * k, 3.2f * k, GojoFx.real(), 8, 0.9f);
        EffectsManager.shakeOnly(p, 0.8f, 7);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.25f, 1.4f);
        GojoFx.sound(level, s, SoundEvents.PISTON_CONTRACT, 0.7f, 1.6f); // (the coupling)
        GojoFx.sound(level, s, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.1f, 0.6f);
        GojoFx.sound(level, s, SoundEvents.GENERIC_EXPLODE, 0.45f, 1.5f);
    }

    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position(), f = c.fwd, rt = new Vec3(-f.z, 0, f.x), down = UP.scale(-1), back = f.scale(-1);
        float k = GojoFx.near(a);
        if (t < MEET && v != null) {
            // what the arm leaves in the air behind it, and at the shoulder it has left
            boolean out = t <= OFF;
            Vec3 end = onArm(a, 0, FIST_X, 25, 0), way = out ? back : f;
            if (end != null) {
                if (t % 2 == 0) GenosFx.smoke(r, end, way.scale(0.04), 0.42f, 0, 18, 0.45f);
                GenosFx.sparks(r, end, way, out ? 5 : 3, 0.24, 0.4, 0.10f);
                if (t % 4 == 2 && t < LIGHT || t % 4 == 0 && t > OFF + 2) GenosFx.bit(GenosFire.RING, end, 0.3f, 1.9f, 0, 7, 0.55f).dir(f);
                if (t % 3 == 0) GojoFx.sound(level, end, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.35f, out ? 1.1f : 1.4f);
            }
            // its heels over the ground
            if (out && t > 1) GenosFx.dust(level, r, v.position().subtract(0, c.f.over() * 0.8, 0), back, 3);
            Vec3 stump = o.add(rt.scale(0.32)).add(0, 1.2, 0);
            if (t < OFF && r.nextInt(3) > 0) GenosFx.sparks(r, stump, rt.add(0, 0.3, 0), 2, 0.12, 0.7, 0.07f);
            if (t < OFF && t % 3 == 0) GenosFx.steam(r, stump, new Vec3(0, 0.03, 0), 0.18f * k, 0, 14, 0.5f);
        }
        Vec3[] n = c.nozzles;
        if (t == LIGHT) {
            GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.5f, 0.9f);
            GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.5f, 1.2f);
            if (n != null) for (int i = 0; i < NOZZLES.length; i++) GenosFx.blast(r, n[2 * i], n[2 * i + 1].subtract(n[2 * i]).normalize(), 0.5f * k);
        }
        if (t >= LIGHT && t < OFF) {
            float u = (t - LIGHT) / (float) (OFF - LIGHT);
            GenosFx.dust(level, r, o, back, 3 + (int) (4 * u));
            GenosFx.bit(GenosFire.GLOW, o.add(0, 0.1, 0), 1.6f + 2 * u, 1.4f, 0, 2.5f, 0.35f + 0.3f * u).dir(UP);
            EffectsManager.rumble(0.12f + 0.26f * u);
        }
        if (t == OFF) {
            Vec3 g = c.origin.add(0, 0.08, 0), way = back.add(0, -0.4, 0).normalize();
            GenosFx.bit(GenosFire.BURST, g.add(0, 0.3, 0), 0.9f * k, 2.6f * k, 0, 8, 0.95f).vel(way.scale(0.05), 0, 0);
            GenosFx.bit(GenosFire.GLOW, g, 5.0f, 6.5f, 0, 7, 0.7f).dir(UP);
            GenosFx.bit(GenosFire.RING, g, 0.6f, 6.0f, 0, 9, 0.9f).dir(UP);
            GenosFx.bit(GenosFire.RING, o.add(0, 1, 0), 0.5f * k, 3.8f * k, 0.5f, 8, 0.8f).dir(f.add(0, 0.6, 0).normalize());
            for (int i = 0; i < 10; i++) GenosFx.smoke(r, g.add(GojoFx.sph(r, 0.6)), back.scale(0.10).add(GojoFx.sph(r, 0.12)).add(0, 0.03, 0), 0.8f * k, r.nextFloat() * 3, 22, 0.5f);
            GenosFx.sparks(r, g.add(0, 0.3, 0), back.add(0, 0.4, 0), 28, 0.36, 0.8, 0.14f);
            GenosFx.dust(level, r, c.origin, back, 20);
            Distortion.add(g, UP, 0.6f, 5.0f, GojoFx.real(), 9, 0.9f);
            EffectsManager.groundFractureDark(level, c.origin, 1.7, false);
            EffectsManager.shakeOnly(c.origin, 0.8f, 7);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2f, 0.55f);
            GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 0.55f, 1.3f);
        }
        if (t > OFF && t < MEET) {
            Vec3 to = back.add(0, -0.6, 0).normalize();
            GenosFx.sparks(r, o.add(0, 0.4, 0), to, 7, 0.30, 0.35, 0.11f);
            GenosFx.smoke(r, o.add(0, 0.4, 0).add(to.scale(0.6)), to.scale(0.05), 0.55f * k, 0, 18, 0.45f);
            if (t < MEET - 1 && t % 2 == 0) GenosFx.bit(GenosFire.RING, o.add(0, 0.7, 0), 0.4f * k, 2.4f * k, 0, 7, 0.6f).dir(to);
            if (t % 4 == 0) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.3f, 0.8f);
        }
        if (t == MEET) {
            // on again: metal on metal
            Vec3 s = o.add(f.scale(0.45)).add(rt.scale(0.16)).add(0, 1.2, 0);
            GenosFx.bit(GenosFire.RING, s, 0.4f * k, 3.4f * k, 0, 8, 1).dir(f);
            GenosFx.bit(GenosFire.GLOW, s, 2.4f * k, 1.6f * k, 0, 6, 0.8f);
            GenosFx.sparks(r, s, UP.scale(0.4).add(rt.scale(0.6)), 26, 0.30, 1.0, 0.14f);
            for (int i = 0; i < 4; i++) GenosFx.steam(r, s, GojoFx.sph(r, 0.10), 0.3f * k, r.nextFloat() * 2, 16, 0.6f);
            Distortion.add(s, f, 0.4f * k, 3.2f * k, GojoFx.real(), 8, 0.8f);
            EffectsManager.shakeOnly(s, 0.7f, 6);
            GojoFx.sound(level, s, SoundEvents.ANVIL_LAND, 0.45f, 1.5f);
            GojoFx.sound(level, s, SoundEvents.PISTON_CONTRACT, 0.8f, 1.3f);
            GojoFx.sound(level, s, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8f, 0.9f);
        }
        if (t == DIVE + 1) {
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2f, 0.5f);
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.1f, 0.5f);
            GenosFx.bit(GenosFire.RING, o.add(0, 1.4, 0), 0.5f * k, 4.0f * k, 0, 8, 0.8f).dir(UP);
            GenosFx.bit(GenosFire.BURST, o.add(0, 2.5, 0), 0.4f * k, 1.2f * k, 0, 7, 0.8f);
        }
        if (t > DIVE && t < SLAM) {
            GenosFx.sparks(r, o.add(0, 1.6, 0), UP, 8, 0.30, 0.4, 0.12f);
            GenosFx.smoke(r, o.add(0, 1.6, 0), UP.scale(0.05), 0.5f * k, 0, 16, 0.45f);
        }
        if (t == SLAM) slam(level, r, c, f, k < 1 ? 0.5f : 1);
        if (t > SLAM && t < SLAM + 16 && v != null) GenosFx.smoke(r, c.f.its(SLAM).add(GojoFx.sph(r, 1.0)).add(0, 0.3, 0), UP.scale(0.04), 0.5f, 0, 22, 0.4f);
    }

    /** Into the ground with it. */
    private static void slam(ClientLevel level, RandomSource r, Run c, Vec3 f, float k) {
        // (its chest, under his fist; the fire goes out flat on all sides: the two of them must be seen)
        Vec3 p = c.f.its(SLAM).add(f.scale(0.45)).add(0, 0.12, 0);
        GenosFx.bit(GenosFire.GLOW, p, 6.5f, 8.0f, 0, 9, 0.8f).dir(UP);
        for (float[] g : new float[][]{{0, 1.0f, 8.5f, 11}, {1.5f, 0.6f, 5.5f, 10}, {3.5f, 0.6f, 9.5f, 12}}) GenosFx.bit(GenosFire.RING, p, g[1], g[2], g[0], g[3], 0.95f).dir(UP);
        for (int i = 0; i < 14; i++) {
            double q = (i + 0.7 * r.nextDouble()) * Math.PI / 7;
            Vec3 out = new Vec3(Math.cos(q), 0.28 + 0.25 * r.nextDouble(), Math.sin(q));
            GenosFx.bit(GenosFire.JET, p.add(out.scale(0.7)), 1.2f, 1.9f + 1.2f * r.nextFloat(), r.nextFloat(), 7 + r.nextInt(4), 0.95f).dir(out).wide(0.36f);
            if (i % 2 == 0) GenosFx.bit(GenosFire.BURST, p.add(out.x * 1.6, 0.3, out.z * 1.6), 0.7f * k, 2.0f * k, 0.5f + r.nextFloat(), 10, 0.9f).vel(new Vec3(out.x, 0.25, out.z).scale(0.10), 0, 0);
            GenosFx.smoke(r, p.add(out.scale(0.9)), new Vec3(out.x, 0.18, out.z).scale(0.16), 1.0f, 2 + r.nextFloat() * 4, 28, 0.55f);
            GojoFx.puff(r, p.add(out.scale(0.8)), new Vec3(out.x, 0.12, out.z).scale(0.20 + 0.06 * r.nextDouble()), 1.1f, 16 + r.nextInt(8), 0.6f);
        }
        GenosFx.sparks(r, p.add(0, 0.2, 0), UP.scale(0.8), 60, 0.55, 0.9, 0.20f);
        GenosFx.shimmer(p.add(0, 0.8, 0), 30);
        GojoFx.stones(level, p, 40, 0.34);
        EffectsManager.groundFractureDark(level, p, 3.4, false);
        Distortion.add(p, UP, 1.0f, 8.0f, GojoFx.real(), 12, 1f);
        EffectsManager.shakeOnly(p, 1.5f, 13);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.3f, 0.75f);
        GojoFx.sound(level, p, dev.bgblades.registry.ModSounds.LAND_HEAVY.get(), 1.3f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.3f, 0.5f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.25f, 0.9f);
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c == null ? "" : " grab" + (c.f == null ? "1" : String.format(java.util.Locale.ROOT, "2 far=%.2f over=%.2f mid=%.2f rise=%.2f own=%.2f floor=%.2f", c.f.far(), c.f.over(), c.f.mid(), c.f.rise(), c.f.own(), c.f.floor())) + " t=" + c.t + GenosCam.debug();
    }
}
