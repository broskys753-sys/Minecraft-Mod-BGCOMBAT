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
import dev.bgblades.client.FighterSkin;
import dev.bgblades.combat.GenosRushSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import static dev.bgblades.combat.GenosRushSystem.BLOWS;
import static dev.bgblades.combat.GenosRushSystem.DASH;
import static dev.bgblades.combat.GenosRushSystem.FIN;
import static dev.bgblades.combat.GenosRushSystem.LEN;
import static dev.bgblades.combat.GenosRushSystem.RUSH0;
import static dev.bgblades.combat.GenosRushSystem.RUSH1;

/**
 * 0.224: Genos' first ability as it is seen (combat/GenosRushSystem; the user's description): where the two of them stand, tick by tick; sparks, a small
 * explosion and small rings at each punch, a big one at the last; 0.225 (the user's video) arms beyond number in the flurry (Arm): whole ones, alight,
 * shooting past and into the target, an orange streak behind each, a ball at its end that opens into a hoop; behind the last punch its after-images (ghosts). Trails, jets and the light of his arms: GenosFx.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosRushFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static final class Run {
        final int owner;
        int t, target = -1;
        /** He is on his way (from there, that way). */
        boolean off;
        Vec3 origin, fwd;
        double d0;

        Run(int owner) {
            this.owner = owner;
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private GenosRushFx() {}

    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    // ================================================================== from the server (AkazaFx.onBarrage)
    static void start(int owner) {
        ALL.put(owner, new Run(owner));
    }

    /** Off he goes at it; or (target -1) nobody is there, or no longer. */
    static void go(ClientLevel level, int owner, int target, float yaw) {
        Run run = ALL.computeIfAbsent(owner, Run::new);
        run.target = target;
        if (run.off || !(level.getEntity(owner) instanceof LivingEntity a)) return;
        run.off = true;
        run.t = Math.max(run.t, DASH - 1);
        run.origin = a.position();
        run.fwd = Vec3.directionFromRotation(0, yaw).normalize();
        Entity v = target < 0 ? null : level.getEntity(target);
        run.d0 = v == null ? GenosRushSystem.empty() : v.position().subtract(a.position()).multiply(1, 0, 1).length();
    }

    static void end(int owner) {
        Minecraft mc = Minecraft.getInstance();
        if (ALL.remove(owner) != null && mc.player != null && mc.player.getId() == owner) mc.player.setMaxUpStep(0.6f);
    }

    static void unred(ClientLevel level) {
        for (Run r : ALL.values()) if (r.target >= 0 && level.getEntity(r.target) instanceof LivingEntity v) v.hurtTime = 0;
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            GHOSTS.clear();
            ARMS.clear();
            return;
        }
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run run = it.next();
            int t = ++run.t;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > LEN + 6) {
                it.remove();
                if (mc.player != null && mc.player.getId() == run.owner) mc.player.setMaxUpStep(0.6f);
                continue;
            }
            LivingEntity v = run.target >= 0 && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            place(mc, run, a, v, t);
            play(mc.level, run, a, v, t);
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (a == mc.player) {
            double step = 0;
            if (c.off) {
                a.setMaxUpStep(1.05f);
                double[] next = GenosRushSystem.plan(c.d0, t + 1, v);
                step = Mth.clamp(next[0] - a.position().subtract(c.origin).dot(c.fwd), -0.4, 2.2);
                // (the target held back by a wall: he does not walk into it)
                if (v != null && step > 0) {
                    double gap = v.position().subtract(a.position()).dot(c.fwd);
                    step = Mth.clamp(t < FIN - 2 ? gap - next[1] + (t < BLOWS[0] ? 0.02 : 0.45) : gap - 1.05, 0, step);
                }
            }
            Vec3 d = c.off ? c.fwd.scale(step) : Vec3.ZERO;
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        // (from the first punch to the last it is where his fists need it; after that it flies where the server says)
        if (!c.off || v == null || v == mc.player || !v.isAlive() || t < BLOWS[0] || t > FIN) return;
        Vec3 to = a.position().add(c.fwd.scale(GenosRushSystem.plan(c.d0, t, v)[1]));
        Vec3 by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, v.getY(), to.z);
    }

    private static long lastFrame;

    /** From the moment he is off he is turned, quickly but not at once, the way he goes; up and down he looks where he likes. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastFrame) / 1e9f, 0f, 0.1f);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        Run run = ALL.get(mc.player.getId());
        if (run == null || !run.off || run.t > FIN + 6) return;
        float want = (float) (Mth.atan2(run.fwd.z, run.fwd.x) * Mth.RAD_TO_DEG) - 90f, by = Mth.wrapDegrees(want - mc.player.getYRot()) * (1f - (float) Math.exp(-22f * dt));
        mc.player.setYRot(mc.player.getYRot() + by);
        mc.player.yRotO += by;
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position(), f = c.off ? c.fwd : AkazaFx.fwd(a), rt = new Vec3(-f.z, 0, f.x), back = f.scale(-1);
        float k = GojoFx.near(a);
        if (t == 1) {
            GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.30f, 1.5f); // (the plates of both arms)
            GenosFx.dust(level, r, o, UP, 4);
        }
        if (t == 5) for (int s = 0; s < 2; s++) {
            // the thrusters light
            Vec3 n = GenosFx.elbow(a, s, o.add(rt.scale(s == 0 ? 0.35 : -0.35)).add(0, 1.0, 0).subtract(f.scale(0.35)));
            GenosFx.blast(r, n, back.add(0, -0.12, 0).normalize(), 0.45f * k);
            GojoFx.sound(level, n, SoundEvents.BLAZE_SHOOT, 0.22f, 1.7f);
        }
        if (t > 5 && t < DASH) for (int s = 0; s < 2; s++)
            GenosFx.sparks(r, GenosFx.elbow(a, s, o.add(0, 1, 0)), back.add(0, -0.1, 0), 3, 0.18, 0.35, 0.09f);
        if (!c.off) return;
        if (t == DASH) {
            for (int s = 0; s < 2; s++) GenosFx.blast(r, GenosFx.elbow(a, s, o.add(0, 1, 0)), back, 1.0f * k);
            GenosFx.bit(GenosFire.RING, o.add(0, 0.9, 0).subtract(f.scale(0.5)), 0.5f * k, 2.8f * k, 0, 7, 0.75f).dir(f);
            GenosFx.bit(GenosFire.RING, o.add(0, 0.08, 0), 0.4f, 2.6f, 0, 7, 0.5f).dir(UP);
            Distortion.add(o.add(0, 0.9, 0).subtract(f.scale(0.4)), f, 0.4f * k, 2.6f * k, GojoFx.real(), 7, 0.6f);
            GenosFx.dust(level, r, o, back, 14);
            EffectsManager.shakeOnly(o, 0.35f, 4);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 1.0f);
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.7f);
        }
        if (t > DASH && t < BLOWS[0]) {
            // what the run leaves in the air: long sparks, a little white smoke, dust
            for (int i = 0; i < 5; i++) {
                Vec3 p = o.add(rt.scale((r.nextDouble() - 0.5) * 1.3)).add(0, 0.4 + 1.2 * r.nextDouble(), 0).subtract(f.scale(0.3 + r.nextDouble()));
                GenosFx.bit(GenosFire.SPARK, p, 0.55f, 0.2f, r.nextFloat(), 5, 0.9f).wide(0.05f).vel(back.scale(0.30), 0.1f, 0);
            }
            GenosFx.steam(r, o.add(0, 0.9, 0), back.scale(0.05), 0.24f * k, 0, 12, 0.5f);
            GenosFx.dust(level, r, o, back, 4);
        }
        double d = v == null ? 1.4 : GenosRushSystem.plan(c.d0, t, v)[1];
        for (int i = 0; i < BLOWS.length; i++) {
            if (t == BLOWS[i] - 1) GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.24f, 1.6f + 0.05f * i);
            if (t == BLOWS[i]) punch(level, r, a, o, f, rt, d, i, v != null, k);
        }
        if (t >= RUSH0 && t <= RUSH1) flurry(level, r, a, o, f, rt, d, t, v != null, k);
        if (t > RUSH1 && t <= FIN + 4) last(level, c, a, v, o, f, rt, d, t, k, r);
    }

    /** 0.246: where his four blows land (the poses e_l1, e_r1, e_l2, e_r2). */
    private static final double[] HEIGHTS = {1.22, 1.29, 1.12, 1.38};

    /** One of his own two fists: sparks, a small explosion, small rings. */
    private static void punch(ClientLevel level, RandomSource r, LivingEntity a, Vec3 o, Vec3 f, Vec3 rt, double d, int i, boolean hits, float k) {
        int s = i % 2 == 0 ? -1 : 1;
        Vec3 p = o.add(f.scale(d - 0.26)).add(rt.scale(0.07 * s)).add(0, HEIGHTS[i % 4], 0);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.4f, 1.5f);
        GenosFx.bit(GenosFire.RING, p, 0.2f * k, (hits ? 1.7f : 1.2f) * k, 0, 5, hits ? 0.9f : 0.45f).dir(f);
        if (!hits) {
            GenosFx.sparks(r, p, f, 4, 0.2, 0.3, 0.10f);
            return;
        }
        GenosFx.bit(GenosFire.RING, p.add(f.scale(0.22)), 0.15f * k, 1.15f * k, 1.2f, 5, 0.65f).dir(f.add(rt.scale(0.35 * s)));
        GenosFx.bit(GenosFire.BURST, p, 0.4f * k, 1.0f * k, 0, 5, 1).vel(f.scale(0.03), 0, 0);
        GenosFx.bit(GenosFire.GLOW, p, 1.8f * k, 1.3f * k, 0, 4, 0.7f);
        GenosFx.sparks(r, p, f.scale(0.25).add(rt.scale(-0.55 * s)).add(0, 0.3, 0), 11, 0.27, 0.75, 0.14f);
        GenosFx.smoke(r, p.add(0, 0.15, 0), f.scale(0.03).add(0, 0.03, 0), 0.38f * k, 2, 12, 0.4f);
        Distortion.add(p, f, 0.25f * k, 1.7f * k, GojoFx.real(), 5, 0.5f);
        EffectsManager.shakeOnly(p, 0.28f + 0.02f * i, 3);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.85f, 0.95f + 0.05f * i);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.10f, 1.8f + 0.04f * i); // (metal)
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.14f, 1.9f);
    }

    // ================================================================== the arms of the flurry
    /** One arm shot out: from his shoulder to where its fist stops (world; the pair moves on along 'go' meanwhile). */
    private record Arm(boolean right, float born, Vec3 from, Vec3 to, Vec3 go, float roll, float seed, boolean white) {
        Vec3 way() {
            return to.subtract(from).normalize();
        }

        /** How far the fist is out, 0..1. */
        float out(float age) {
            float u = Mth.clamp(age / FLIGHT, 0, 1);
            return 1 - (1 - u) * (1 - u);
        }

        Vec3 fist(float age) {
            double all = to.distanceTo(from), at = Mth.lerp(out(age), Math.min(0.45, all), all);
            return from.add(way().scale(at)).add(go.scale(age));
        }
    }

    private static final List<Arm> ARMS = new ArrayList<>();
    /** Ticks: on its way, there, gone. */
    private static final float FLIGHT = 1.05f, STAYS = 3.2f, GONE = 4.0f;

    /** One tick of it: two arms, half a tick apart, left and right, high and low, into the target and past it on both sides. */
    private static void flurry(ClientLevel level, RandomSource r, LivingEntity a, Vec3 o, Vec3 f, Vec3 rt, double d, int t, boolean hits, float k) {
        Vec3 go = f.scale(1.5 / (RUSH1 - RUSH0));
        for (int j = 0; j < (t % 2 == 0 ? 2 : 1); j++) { // (0.230: three in two ticks)
            boolean right = (t + j) % 2 == 0;
            int s = right ? 1 : -1, n = (t - RUSH0) * 2 + j;
            // (spread evenly over the target from the belly to the face, never two in a row at one end of it; 0.246: nearer together, and each on the side of its own shoulder: before, they crossed each other every way)
            double x = 0.05 * s + s * 0.42 * (n * 0.618 % 1.0) + (r.nextDouble() - 0.5) * 0.08, y = 0.80 + 0.90 * ((n * 0.382 + 0.3 * (n % 3)) % 1.0);
            boolean into = Math.abs(x) < 0.27;
            Vec3 from = o.add(f.scale(0.34)).add(rt.scale(0.36 * s)).add(0, 1.18 + 0.14 * r.nextDouble(), 0);
            Vec3 to = o.add(f.scale(into ? d - 0.22 : d + 0.18 + 0.45 * r.nextDouble())).add(rt.scale(x)).add(0, y, 0);
            Arm arm = new Arm(right, GenosFx.now() + 0.5f * j, from, to, go, r.nextFloat() * 1.2f - 0.6f, r.nextFloat(), n % 3 == 0);
            ARMS.add(arm);
            Vec3 end = to.add(arm.way().scale(into ? 0.02 : 0.20)).add(go);
            float at = 0.5f * j + 0.55f;
            GenosFx.bit(GenosFire.BALL, end, 0.26f * k, 0.58f * k, at, 1.9f, 1);
            GenosFx.bit(GenosFire.HOOP, end.add(arm.way().scale(0.08)), 0.44f * k, 0.98f * k, at + 1.4f, 4.4f, 0.95f).dir(arm.way());
            if (hits && into) {
                GenosFx.bit(GenosFire.GLOW, to, 1.3f * k, 0.9f * k, at, 3, 0.55f);
                GenosFx.sparks(r, to, f.scale(-0.2).add(rt.scale(0.4 * s)).add(0, 0.3, 0), 5, 0.22, 0.8, 0.11f);
            }
        }
        if (!hits) {
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.22f, 1.5f + 0.4f * r.nextFloat());
            return;
        }
        // the light of it on the ground, on the target
        Vec3 mid = o.add(f.scale(d * 0.75));
        GenosFx.bit(GenosFire.GLOW, mid.add(0, 0.05, 0), 5.0f, 5.6f, r.nextFloat() * 0.5f, 3.5f, 0.22f + 0.16f * r.nextFloat()).dir(UP);
        GenosFx.sparks(r, o.add(f.scale(d - 0.2)).add(0, 1.2, 0), UP.scale(0.4), 3, 0.18, 0.9, 0.09f);
        if (t % 4 == 0) GenosFx.dust(level, r, mid, f, 2);
        EffectsManager.rumble(0.14f);
        GojoFx.sound(level, mid.add(0, 1.2, 0), SoundEvents.PLAYER_ATTACK_STRONG, 0.42f, 1.15f + 0.35f * r.nextFloat());
        if (t % 2 == 0) GojoFx.sound(level, mid.add(0, 1.2, 0), SoundEvents.ANVIL_LAND, 0.06f, 1.75f + 0.2f * r.nextFloat());
    }

    /** The arms themselves: his own, straight, their lines alight. */
    static void arms(PoseStack ps, Vec3 cam, float time) {
        ARMS.removeIf(g -> time - g.born > GONE + 1.5f || g.born > time + 3);
        Minecraft mc = Minecraft.getInstance();
        if (ARMS.isEmpty() || mc.level == null) return;
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        for (Arm g : ARMS) {
            float age = time - g.born, seen = 1 - Mth.clamp((age - STAYS) / (GONE - STAYS), 0, 1);
            if (age < 0.05f || seen <= 0.02f) continue;
            Vec3 way = g.way(), p = g.fist(age), mid = p.subtract(way.scale(0.4));
            double near = Math.min(p.distanceTo(cam), Math.min(mid.distanceTo(cam), p.subtract(way.scale(0.75)).distanceTo(cam)));
            if (near < 0.70) continue; // (it would fill the picture)
            ps.pushPose();
            ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            ps.mulPose(new Quaternionf().rotationTo(0, -1, 0, (float) way.x, (float) way.y, (float) way.z));
            ps.mulPose(new Quaternionf().rotationY(g.roll));
            ps.scale(0.94f, 0.94f, 0.94f);
            ps.translate((g.right ? -6.0f : 6.0f) / 16, -11.9f / 16, 0);
            FighterSkin.limb(ps.last(), buffer, j -> FighterSkin.ofArm(j, g.right), 1, 0, LevelRenderer.getLightColor(mc.level, BlockPos.containing(mid)), seen);
            ps.popPose();
        }
        buffer.endBatch();
    }

    /** What each leaves behind it: orange from the shoulder to the wrist, white beside some. (between GenosFire.begin and end) */
    static void streaks(float time) {
        for (Arm g : ARMS) {
            float age = time - g.born;
            if (age < 0.1f) continue;
            float s = Mth.clamp((GONE + 0.6f - age) / 1.6f, 0, 1);
            if (s <= 0.02f) continue;
            Vec3 way = g.way(), tail = g.from.add(g.go.scale(age)).add(way.scale(0.35 * Mth.clamp(age - FLIGHT, 0, 2))), run = g.fist(age).subtract(way.scale(0.10)).subtract(tail);
            if (run.lengthSqr() < 0.04) continue;
            GenosFire.along(GenosFire.TRAIL, tail, run, 0.66f, g.seed, 0, s, false);
            if (g.white) GenosFire.along(GenosFire.WHITE, tail.add(0, 0.17, 0), run, 0.15f, g.seed, 0, 0.8f * s, false);
        }
    }

    /** All the thrust on the right arm (33-40), he is thrown in behind it (40), the explosion (42). */
    private static void last(ClientLevel level, Run c, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, Vec3 rt, double d, int t, float k, RandomSource r) {
        Vec3 back = f.scale(-1), elbow = GenosFx.elbow(a, 0, o.add(rt.scale(0.45)).add(0, 1.2, 0).subtract(f.scale(0.4)));
        if (t == FIN - 9) {
            GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.35f, 1.2f);
            GojoFx.sound(level, elbow, SoundEvents.BLAZE_SHOOT, 0.35f, 1.4f);
        }
        if (t >= FIN - 9 && t < FIN - 2) {
            // it gathers: light running in to the fist from all round, the nozzles howling
            Vec3 fist = GenosFx.fist(a, 0, elbow);
            float u = (t - FIN + 10) / 8f;
            GenosFx.bit(GenosFire.GLOW, fist, (0.7f + 1.5f * u) * k, 0.5f * k, 0, 2.5f, 0.35f + 0.35f * u);
            for (int i = 0; i < 3; i++) {
                Vec3 from = GojoFx.sph(r, 1).normalize().scale((0.75 + 0.35 * r.nextDouble()) * k);
                GenosFx.bit(GenosFire.SPARK, fist.add(from), 0.22f * k, 0.1f, r.nextFloat(), 4, 0.9f).wide(0.045f).vel(from.scale(-0.22), 0, 0);
            }
            GenosFx.sparks(r, elbow, back.add(0, -0.1, 0), 3 + (int) (4 * u), 0.22, 0.35, 0.10f);
            if (t % 2 == 0) GenosFx.dust(level, r, o, back, 2);
            EffectsManager.rumble(0.12f + 0.22f * u);
            if (t == FIN - 6) GojoFx.sound(level, elbow, SoundEvents.BLAZE_SHOOT, 0.40f, 1.75f);
        }
        if (t == FIN - 2) {
            GenosFx.blast(r, elbow, back, 1.9f * k);
            GenosFx.bit(GenosFire.RING, elbow, 0.4f * k, 3.0f * k, 0, 7, 0.9f).dir(back);
            Distortion.add(elbow, back, 0.4f * k, 3.0f * k, GojoFx.real(), 7, 0.8f);
            GenosFx.dust(level, r, o, back, 18);
            GojoFx.sound(level, elbow, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.0f, 0.7f);
            GojoFx.sound(level, elbow, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.55f);
        }
        if (t == FIN && v == null) blow(level, a, null, o, f, d, k, r); // (somebody there: when the server says so, GenosBlazeFx.start)
    }

    /** It lands. */
    static void blow(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, double d, float k, RandomSource r) {
        Vec3 p = o.add(f.scale(d - 0.26)).add(0, 1.28, 0), h = f;
        if (v == null) {
            GenosFx.bit(GenosFire.RING, p, 0.5f * k, 3.4f * k, 0, 7, 0.8f).dir(f);
            GenosFx.bit(GenosFire.JET, p, 1.0f * k, 2.2f * k, 0, 6, 0.9f).dir(f).wide(0.4f);
            GenosFx.sparks(r, p, f, 18, 0.35, 0.35, 0.14f);
            Distortion.add(p, f, 0.5f * k, 3.2f * k, GojoFx.real(), 8, 0.8f);
            EffectsManager.shakeOnly(p, 0.5f, 5);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.5f);
            return;
        }
        k = k < 1 ? 0.45f : 1;
        GenosFx.bit(GenosFire.BURST, p, 1.6f * k, 4.0f * k, 0, 12, 1).vel(f.scale(0.05), 0, 0);
        GenosFx.bit(GenosFire.BURST, p.add(f.scale(0.7)).add(0, 0.1, 0), 1.0f * k, 3.1f * k, 1.0f, 11, 0.95f).vel(f.scale(0.12), 0, 0);
        GenosFx.bit(GenosFire.BURST, p.add(f.scale(1.5)).add(0, 0.2, 0), 0.7f * k, 2.4f * k, 2.0f, 10, 0.9f).vel(f.scale(0.14), 0, 0);
        GenosFx.bit(GenosFire.GLOW, p, 7.5f * k, 5.0f * k, 0, 9, 1);
        GenosFx.bit(GenosFire.RING, p, 0.9f * k, 5.8f * k, 0, 10, 1).dir(f);
        GenosFx.bit(GenosFire.RING, p.add(f.scale(0.9)), 0.5f * k, 3.8f * k, 1.5f, 9, 0.85f).dir(f);
        GenosFx.bit(GenosFire.RING, o.add(h.scale(0.8)).add(0, 0.07, 0), 0.8f, 6.5f, 0.5f, 10, 0.7f).dir(UP);
        for (int i = 0; i < 12; i++) { // tongues after the one that flies, some all round
            Vec3 out = f.scale(i < 7 ? 1.3 : 0.1).add(GojoFx.sph(r, i < 7 ? 0.8 : 1.6));
            GenosFx.bit(GenosFire.JET, p.add(out.normalize().scale(0.15)), 1.3f * k, (2.2f + 1.2f * r.nextFloat()) * k, r.nextFloat(), 6 + r.nextInt(4), 0.95f).dir(out).wide(0.34f);
        }
        GenosFx.sparks(r, p, f.scale(0.9).add(0, 0.3, 0), 60, 0.50, 0.6, 0.20f);
        for (int i = 0; i < 13; i++) GenosFx.smoke(r, p.add(GojoFx.sph(r, 1.0)), f.scale(0.06).add(GojoFx.sph(r, 0.12)).add(0, 0.035, 0), 0.9f * k, 4 + r.nextFloat() * 5, 26, 0.55f);
        GenosFx.shimmer(p, 34);
        Distortion.add(p, f, 1.0f, 6.0f, GojoFx.real(), 11, 1f);
        GenosFx.dust(level, r, o.add(h.scale(0.8)), h, 18);
        EffectsManager.groundFractureDark(level, o.add(h.scale(0.4)), 1.8, false);
        EffectsManager.shakeOnly(p, 1.15f, 10);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.0f, 0.95f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.3f, 0.5f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.1f, 0.6f);
        GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.5f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.22f, 1.1f);
        GenosFx.thrown(v.getId());
    }

    // ================================================================== the after-images of the arms
    /** An arm as it was drawn at that time: its sides, four corners each (x, y, z, u, v). */
    private record Ghost(int owner, float born, Vec3 at, float[] arm, boolean strong) {}

    private static final List<Ghost> GHOSTS = new ArrayList<>();
    private static final float LIFE = 5.5f;

    /** Every frame he is drawn in (GenosFx.posed): time = GenosFx's clock, t = the tick of the clip. */
    static void trace(LivingEntity e, float time, float t, BiFunction<Integer, Vec3, Vec3> to) {
        if (!busy(e.getId()) || t < RUSH1 + 2) return;
        for (int s = 0; s < 2; s++) {
            float bright = GenosFx.trail(dev.bgblades.combat.CombatAction.GENOS_S1, s, t);
            if (bright < 0.3f) continue;
            Ghost last = null;
            for (Ghost g : GHOSTS) if (g.owner == e.getId() * 2 + s) last = g;
            if (last != null && time >= last.born && time - last.born < 0.85f || GHOSTS.size() > 40) continue;
            Vec3 at = e.position();
            GHOSTS.add(new Ghost(e.getId() * 2 + s, time, at, FighterSkin.arm(s == 0, to, at), t > FIN - 3));
        }
    }

    static void ghosts(Matrix4f pose, Vec3 cam, float time) {
        GHOSTS.removeIf(g -> time - g.born > LIFE || g.born > time + 1);
        if (GHOSTS.isEmpty()) return;
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        for (Ghost g : GHOSTS) {
            float age = time - g.born;
            if (age < 0.45f) continue; // (it would lie over the arm itself)
            float k = 1 - age / LIFE;
            // first how deep it is, so that only its near sides show; then the metal, thin; then the heat on it
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(false, false, false, false);
            ghost(pose, cam, g, 1, 1, 1, 1);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            ghost(pose, cam, g, 0.95f, 0.74f, 0.60f, 0.80f * (float) Math.sqrt(k));
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            float h = 0.05f + k * k * (g.strong ? 0.40f : 0.25f);
            ghost(pose, cam, g, 1f, 0.22f + 0.30f * k, 0.03f + 0.12f * k, -h);
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** alpha below 0 = one flat colour. */
    private static void ghost(Matrix4f pose, Vec3 cam, Ghost g, float red, float green, float blue, float alpha) {
        boolean flat = alpha < 0;
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, flat ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR);
        float x = (float) (g.at.x - cam.x), y = (float) (g.at.y - cam.y), z = (float) (g.at.z - cam.z);
        for (int i = 0; i < g.arm.length; i += 5) {
            var q = b.vertex(pose, g.arm[i] + x, g.arm[i + 1] + y, g.arm[i + 2] + z);
            if (!flat) q.uv(g.arm[i + 3], g.arm[i + 4]);
            q.color(red, green, blue, Math.abs(alpha)).endVertex();
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        if (flat) RenderSystem.setShader(GameRenderer::getPositionColorShader);
        else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, FighterSkin.genosParts());
        }
        BufferUploader.drawWithShader(b.end());
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return (run == null ? "no run" : "run t=" + run.t + " off=" + run.off + " target=" + run.target) + " ghosts=" + GHOSTS.size() + " arms=" + ARMS.size() + GenosBlazeFx.debug(e);
    }
}
