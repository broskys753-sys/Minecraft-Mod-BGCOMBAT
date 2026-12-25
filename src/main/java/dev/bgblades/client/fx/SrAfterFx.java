package dev.bgblades.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.SrAfterSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrAfterSystem.*;

/**
 * 0.142: what comes after Seiran's first ability (SrAfterSystem) on the client, after the user's "Video Project 29": where the
 * two stand every tick, the shots (for the one who does the move: close on him while the fire grows, low at their side on the
 * fist, then wide as the target flies and he comes over), the white of the blow, the energy
 * (SrSurgeFx), the pale dome where the target comes down.
 * Positions are in the pair's frame: x = his right, y = up, z = forward.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrAfterFx {
    /** The cut from his face to their side. */
    private static final float CUT = 11.7f;

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0, baseY;
        /** The camera is his: the target is before him from the first shot on, as in the video. */
        boolean film;
        /** A wall in the way of the target: it never gets farther than this. */
        double wall = 1e9;
        int t;

        Run(int owner, int target, Vec3 origin, Vec3 fwd, double d0, double baseY) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
            this.baseY = baseY;
        }

        /** From where he stands as the fist lands. */
        Vec3 at(double x, double y, double z) {
            return origin.add(dir(x, y, z + in(d0)));
        }

        Vec3 dir(double x, double y, double z) {
            return new Vec3(-fwd.z * x + fwd.x * z, y, fwd.x * x + fwd.z * z);
        }
    }

    private record Dome(Vec3 at, int born) {}

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static final List<Dome> DOMES = new ArrayList<>();
    private static final int DOME_LIFE = 9;
    private static int clock;

    private SrAfterFx() {}

    static boolean busy(int id) {
        return RUNS.containsKey(id);
    }

    static void start(ClientLevel level, int owner, int target) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Entity v = level.getEntity(target);
        Vec3 fwd = SeiranFx.fwd(a);
        double d0 = NEAR;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        Run run = new Run(owner, target, a.position(), fwd, d0, v == null ? a.getY() : v.getY());
        RUNS.put(owner, run);
        Minecraft mc = Minecraft.getInstance();
        if (a != mc.player) return;
        CamLock.stopOrbit(mc);
        if (v == null || !CombatConfig.get().cinematicCamera || CamLock.active() || mc.getCameraEntity() != a) return;
        boolean first = mc.options.getCameraType().isFirstPerson();
        CamLock.film(mc, partial -> shot(mc, run, a, partial), first ? 52 : LEN - 1);
        run.film = true;
        // (nothing left of the brush of the Z in the close up)
        SrPunchFx.clear();
    }

    static void end(int owner) {
        Run run = RUNS.remove(owner);
        Minecraft mc = Minecraft.getInstance();
        if (run != null && run.film && run.t < LEN - 3 && CamLock.filming()) CamLock.stop(mc);
    }

    // ================================================================== the shots
    /** {tick, where the camera stands (x, y, z), what it looks at}: from his feet, till the cut. */
    private static final double[][] FACE = {{0, 1.85, 1.20, 1.75, 0.10, 1.05, 0.10}, {3, 1.60, 1.15, 1.55, 0.10, 1.10, 0.10}, {6, 1.00, 1.22, 1.30, 0.02, 1.20, 0.20}, {9.5, 0.70, 1.25, 1.18, 0.0, 1.22, 0.35},
            {CUT, 0.58, 1.18, 1.38, 0.0, 1.16, 0.45}},
    /** From where he stands as the fist lands: at their side, a little behind him; then back and up, both of them in it. */
            SIDE = {{CUT, 2.45, 0.85, -0.70, 0.05, 1.10, 1.00}, {14, 2.45, 0.85, -0.70, 0.05, 1.25, 1.20}, {25, 2.40, 0.85, -0.85, 0.05, 1.25, 1.15}, {28, 2.60, 0.80, -2.10, 0.10, 1.75, 1.50},
                    {31.5, 2.40, 1.10, -4.20, 0.30, 2.00, 2.60}, {36, 1.90, 1.60, -6.80, 0.45, 1.55, 2.60}, {41, 1.35, 1.90, -7.60, 0.35, 1.05, 1.00}, {50, 0.90, 1.95, -7.30, 0.25, 1.05, 1.00}};

    private static Vec3[] shot(Minecraft mc, Run run, LivingEntity a, float partial) {
        float t = run.t + partial;
        Vec3 from, look, still;
        if (t < CUT) {
            double[] k = key(FACE, t);
            Vec3 feet = a.getPosition(partial);
            from = feet.add(run.dir(k[1], k[2], k[3]));
            look = feet.add(run.dir(k[4], k[5], k[6]));
            still = look;
        } else {
            double[] k = key(SIDE, t);
            from = run.at(k[1], k[2], k[3]);
            look = run.at(k[4], k[5], k[6]);
            still = run.at(0, 1.4, Math.min(k[6], 0.4));
        }
        // back to how the game looks at him
        CameraType type = CamLock.typeBefore(mc);
        if (t > 50 && !type.isFirstPerson()) {
            float[] h = CamLock.home(mc, type, partial);
            Vec3 way = Vec3.directionFromRotation(h[1], h[0]), eye = a.getEyePosition(partial);
            double u = Mth.clamp((t - 50) / (LEN - 1.5f - 50), 0, 1);
            u = u * u * (3 - 2 * u);
            from = from.lerp(eye.subtract(way.scale(h[2])), u);
            look = look.lerp(eye.add(way.scale(4)), u);
        }
        // never behind a wall
        HitResult hit = mc.level.clip(new ClipContext(still, from, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, a));
        if (hit.getType() != HitResult.Type.MISS) from = still.add(hit.getLocation().subtract(still).scale(0.9));
        return new Vec3[]{from, look};
    }

    private static double[] key(double[][] k, float t) {
        for (int i = 1; i < k.length; i++) if (t < k[i][0]) {
            double u = Mth.clamp((t - k[i - 1][0]) / (k[i][0] - k[i - 1][0]), 0, 1);
            double[] q = new double[k[i].length];
            for (int j = 1; j < q.length; j++) q[j] = spline(k, i, j, u);
            return q;
        }
        return k[k.length - 1];
    }

    /** Smooth through the keys (Hermite, with the time between them). */
    private static double spline(double[][] k, int i, int j, double u) {
        double span = k[i][0] - k[i - 1][0], a = k[i - 1][j], b = k[i][j];
        double ma = i < 2 ? 0 : (b - k[i - 2][j]) / (k[i][0] - k[i - 2][0]) * span, mb = i + 1 >= k.length ? 0 : (k[i + 1][j] - a) / (k[i + 1][0] - k[i - 1][0]) * span;
        double u2 = u * u, u3 = u2 * u;
        return (2 * u3 - 3 * u2 + 1) * a + (u3 - 2 * u2 + u) * ma + (3 * u2 - 2 * u3) * b + (u3 - u2) * mb;
    }

    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : RUNS.get(mc.player.getId());
        return run != null && run.film && CamLock.filming() ? run : null;
    }

    /** Close on his face the target is not in the picture. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        Run run = filming();
        if (run != null && event.getEntity().getId() == run.target && run.t >= 6 && run.t + event.getPartialTick() < CUT) event.setCanceled(true);
    }

    /** Over the world, under the HUD: the white of the blow, going slowly. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run run = filming();
        if (run == null) return;
        float t = run.t + event.getPartialTick(), k;
        if (t < HIT - 0.5f || t > 18) return;
        if (t < HIT + 0.2f) k = (t - HIT + 0.5f) / 0.7f;
        else if (t < 15) k = Mth.lerp((t - HIT - 0.2f) / (14.8f - HIT), 1f, 0.35f);
        else k = 0.35f * (1 - (t - 15) / 3f);
        int al = (int) (240 * Mth.clamp(k, 0f, 1f));
        if (al > 3) event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(), al << 24 | 0xF4FAFF);
    }

    // ================================================================== who, where
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        clock++;
        SrSurgeFx.tick();
        DOMES.removeIf(q -> clock - q.born > DOME_LIFE);
        if (mc.level == null) {
            RUNS.clear();
            DOMES.clear();
            SrSurgeFx.clear();
            return;
        }
        Iterator<Run> it = RUNS.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            SeiranFx.heat(run.owner);
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > LEN) {
                it.remove();
                continue;
            }
            LivingEntity v = mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            place(mc, run, a, v, t);
            play(mc, mc.level, run, a, v, t);
        }
    }

    /** Every frame: nobody is red while the move beats it. */
    static void unred(ClientLevel level) {
        for (Run c : RUNS.values()) if (c.t < LAND && level.getEntity(c.target) instanceof LivingEntity v) v.hurtTime = 0;
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (a == mc.player) {
            double along = a.position().subtract(c.origin).dot(c.fwd);
            Vec3 d = c.fwd.scale(Mth.clamp(SrAfterSystem.plan(c.d0, t + 1)[0] - along, -0.6, 1.5));
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            // while the camera is not the player vanilla no longer sends his position
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > LAND + 5) return;
        v.hurtTime = 0;
        double[] now = SrAfterSystem.plan(c.d0, t);
        Vec3 to = c.origin.add(c.fwd.scale(Math.min(now[1], c.wall)));
        if (t > THROW && t <= LAND && blocked(mc, v, to, 0) && blocked(mc, v, to, 1)) {
            c.wall = Math.min(c.wall, v.position().subtract(c.origin).dot(c.fwd));
            to = c.origin.add(c.fwd.scale(c.wall));
        }
        // (in the close up the way between them is not seen: it is there already)
        if (c.film && t < HIT - 1) {
            double him = a.position().subtract(c.origin).dot(c.fwd);
            to = c.origin.add(c.fwd.scale(Math.min(now[1], him + 1.5)));
        }
        double y = t > HIT && t <= LAND && Math.abs(c.baseY + now[2] - v.getY()) < 5 ? c.baseY + now[2] : v.getY();
        // down: held there until what the server sends has caught up
        if (t > LAND) y = Math.min(y, c.baseY);
        Vec3 by = new Vec3(to.x - v.getX(), y - v.getY(), to.z - v.getZ());
        if (by.lengthSqr() < (t > LAND ? 4 : 25) && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) {
            v.setPos(to.x, y, to.z);
            if (c.film && t == 1) {
                v.xo = v.xOld = to.x;
                v.zo = v.zOld = to.z;
            }
        }
    }

    private static boolean blocked(Minecraft mc, LivingEntity v, Vec3 to, double up) {
        return !mc.level.noCollision(v, v.getBoundingBox().move(to.x - v.getX(), up, to.z - v.getZ()).deflate(1e-3));
    }

    // ================================================================== what is seen
    private static void play(Minecraft mc, ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        double z = SrAfterSystem.plan(c.d0, t)[1] - in(c.d0);
        // flakes of light off the fist, then in the air round the two (the rest of the energy: onRender)
        Vec3 fist = SeiranFx.limb(a, 1, 1f);
        if (fist != null && t < CUT) SrSurgeFx.flecks(r, fist, 0.35, 0.035, 5);
        if (t == HIT) SrSurgeFx.flecks(r, c.at(0, 1.4, z + 0.9), 0.35, 0.16, 70);
        if (t > HIT && t < THROW + 8) SrSurgeFx.flecks(r, c.at(0, 1.9, z + 2.2), 1.0, 0.02, 9);
        switch (t) {
            case 1 -> {
                SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.8f, 1.7f);
                SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.6f);
            }
            case 5 -> SeiranFx.sound(level, a.position(), SoundEvents.BLAZE_SHOOT, 0.6f, 0.6f);
            case DASH + 1 -> {
                DustFx.step(level, a, c.fwd.scale(-1), 14);
                ground(level, a.position(), c.fwd.scale(-1), 14);
                SeiranFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_2, 0.7f, 1.2f);
            }
            case HIT - 1 -> SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
            case HIT -> {
                Vec3 p = c.at(0, 1.1, z + 0.3);
                ground(level, c.at(0, 0, 0.4), new Vec3(0, 1, 0), 30);
                DustFx.burst(level, c.at(0, 0.3, z + 0.8), c.fwd, SeiranFx.groundAt(level, a.position()), 10);
                blow(level, a, 1.7f, 0.6f, true);
                Distortion.add(p, c.fwd, 1.6f, 7f, now(), 18, 1f);
                SeiranFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.4f);
                SeiranFx.sound(level, p, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5f, 1.1f);
            }
            case HIT + 5 -> Distortion.add(c.at(0, 1.5, z + 1.2), c.fwd, 2.5f, 6f, now(), 14, 0.7f);
            case THROW -> {
                blow(level, a, 0.9f, 0.9f, true);
                SeiranFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_3, 0.6f, 1.1f);
            }
            case 30 -> {
                SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.1f);
                DustFx.step(level, a, c.fwd, 10);
            }
            case LAND -> {
                if (v != null) {
                    Vec3 p = v.position().add(0, 0.5, 0);
                    p = level.clip(new ClipContext(p, p.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, v)).getLocation();
                    DOMES.add(new Dome(p, clock));
                    ground(level, p, new Vec3(0, 1, 0), 34);
                    DustFx.burst(level, p.add(0, 0.3, 0), new Vec3(0, 1, 0), SeiranFx.groundAt(level, p), 12);
                    EffectsManager.shakeOnly(p, 0.8f, 7);
                    SeiranFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.2f);
                }
            }
            case DOWN -> {
                DustFx.step(level, a, c.fwd, 12);
                ground(level, a.position(), new Vec3(0, 1, 0), 10);
                SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_BIG_FALL, 0.6f, 1.0f);
            }
            default -> {}
        }
    }

    // ================================================================== the energy, and the pale dome where it comes down
    private static void surge(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        BufferBuilder out = mc.level == null ? null : SrSurgeFx.begin();
        if (out == null) return;
        PoseStack.Pose ps = event.getPoseStack().last();
        float partial = event.getPartialTick();
        for (Run c : RUNS.values()) {
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            float t = c.t + partial;
            double z = SrAfterSystem.plan(c.d0, HIT + 2)[1] - in(c.d0);
            SrSurgeFx.behind(out, ps, event.getCamera().getPosition(), c.at(0, 1.05, z), c.fwd, t, (c.owner * 53 & 255) / 255f);
            boolean own = a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson();
            SrSurgeFx.arm(out, ps, event.getCamera(), a, t, partial, own ? 0.45f : 1f);
        }
        SrSurgeFx.flecks(out, ps, event.getCamera(), partial);
        SrSurgeFx.flush(out, clock + partial);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (!RUNS.isEmpty() || SrSurgeFx.any()) surge(event);
        if (DOMES.isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack ps = event.getPoseStack();
        SrComboFx.resync();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        for (Dome q : DOMES) {
            float u = (clock - q.born + event.getPartialTick()) / DOME_LIFE;
            if (u >= 1) continue;
            double r = 0.6 + 2.6 * (1 - Math.pow(1 - u, 3));
            float al = (1 - u) * Math.min(1f, u * 8);
            ps.pushPose();
            ps.translate(q.at.x - cam.x, q.at.y - cam.y, q.at.z - cam.z);
            Vec3 eye = cam.subtract(q.at);
            int rows = 8, cols = 28;
            for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) {
                dome(out, ps.last(), eye, r, i, j, rows, cols, al);
                dome(out, ps.last(), eye, r, i, j + 1, rows, cols, al);
                dome(out, ps.last(), eye, r, i + 1, j + 1, rows, cols, al);
                dome(out, ps.last(), eye, r, i + 1, j, rows, cols, al);
            }
            ps.popPose();
        }
        buffers.endBatch(RenderType.lightning());
    }

    /** A point of it: brightest at the rim, where it is seen edge on. */
    private static void dome(VertexConsumer out, PoseStack.Pose ps, Vec3 eye, double r, int i, int j, int rows, int cols, float al) {
        double e = Math.PI / 2 * i / rows, b = Math.PI * 2 * j / cols;
        Vec3 n = new Vec3(Math.cos(e) * Math.cos(b), Math.sin(e), Math.cos(e) * Math.sin(b)), p = n.scale(r);
        double edge = 1 - Math.abs(n.dot(eye.subtract(p).normalize()));
        float k = al * (float) (0.10 + 0.75 * edge * edge);
        out.vertex(ps.pose(), (float) p.x, (float) p.y, (float) p.z).color(0.86f, 0.94f, 1f, k).endVertex();
    }
}
