package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.NullShotSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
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
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.combat.NullShotSystem.AIM;
import static dev.bgblades.combat.NullShotSystem.BOOM;
import static dev.bgblades.combat.NullShotSystem.CROSS;
import static dev.bgblades.combat.NullShotSystem.LAND;
import static dev.bgblades.combat.NullShotSystem.LEN;
import static dev.bgblades.combat.NullShotSystem.MISS_LEN;
import static dev.bgblades.combat.NullShotSystem.OPEN;
import static dev.bgblades.combat.NullShotSystem.P1;
import static dev.bgblades.combat.NullShotSystem.P2;
import static dev.bgblades.combat.NullShotSystem.P3;
import static dev.bgblades.combat.NullShotSystem.P4;
import static dev.bgblades.combat.NullShotSystem.RETURN;
import static dev.bgblades.combat.NullShotSystem.SHOOT;

/**
 * 0.98: Null's third ability on the client (NullShotSystem). For the one who does it: the camera of phase one of his first
 * ability (square to the two of them, from his right), which keeps the middle between them in the middle of the picture all
 * through and draws off as they part; then slowly and evenly back to the view it was taken from. The rest see it all in the world.
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class NullShotFx {
    private static final float[] WHITE = NullFx.WHITE, RED = {1f, 0.10f, 0.08f}, HOT = {1f, 0.45f, 0.35f}, SOOT = {0.30f, 0.07f, 0.07f};
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double FOV = 54;

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0;
        final float yaw0;
        final CameraType view;
        final NullShotSystem.Way way;
        /** Where the sphere left the hand; where it burst. */
        Vec3 from, burst;
        int t;

        Run(int owner, int target, Vec3 origin, Vec3 fwd, double d0, float yaw0, CameraType view, double baseY) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
            this.yaw0 = yaw0;
            this.view = view;
            this.way = new NullShotSystem.Way(origin, fwd, baseY);
        }

        Vec3 dir(double x, double y, double z) {
            return new Vec3(-fwd.z * x + fwd.x * z, y, fwd.x * x + fwd.z * z);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private NullShotFx() {}

    // ================================================================== who, where
    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    public static boolean playing(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run != null && run.target >= 0;
    }

    /** His own run while the camera is in the film. */
    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        return run != null && run.target >= 0 && CamLock.filming() ? run : null;
    }

    static void start(ClientLevel level, int owner, int target) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Entity v = target < 0 ? null : level.getEntity(target);
        Vec3 fwd = SeiranFx.fwd(a);
        double d0 = 1.3;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        Run run = new Run(owner, target, a.position(), fwd, d0, a.getYRot(), CamLock.typeBefore(mc), v != null ? v.getY() : a.getY());
        ALL.put(owner, run);
        if (target >= 0 && a == mc.player && CombatConfig.get().cinematicCamera) CamLock.film(mc, partial -> camera(mc, run, a, partial), LEN + 2);
    }

    static void end(int owner) {
        Run run = ALL.remove(owner);
        Minecraft mc = Minecraft.getInstance();
        if (run == null || mc.player == null || mc.player.getId() != owner) return;
        mc.player.setMaxUpStep(0.6f);
        if (run.target >= 0) CamLock.stop(mc);
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (c.target >= 0 && level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    // ================================================================== the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    /** How much of it is his own view: all of it as it begins, and evenly back to it at the end. */
    private static float own(float t) {
        float in = mix(0, 4.5f, t);
        return in < 1f ? 1f - in : Mth.clamp((t - RETURN) / (LEN - 1 - RETURN), 0f, 1f);
    }

    private static Vec3 clear(Minecraft mc, Vec3 from, Vec3 at) {
        if (mc.level == null || mc.player == null || at.distanceToSqr(from) < 0.01) return at;
        HitResult hit = mc.level.clip(new ClipContext(from, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return at;
        Vec3 d = at.subtract(from);
        double l = d.length(), k = hit.getLocation().subtract(from).length() - 0.2;
        return from.add(d.scale(Math.max(0.1, k / l)));
    }

    private static Vec3 jolt(float q, double k) {
        double e = k * Math.exp(-0.55 * q);
        return new Vec3(e * 0.4 * Math.sin(q * 7.7), e * Math.sin(q * 5.3 + 1), e * Math.sin(q * 6.1 + 2));
    }

    /** Where the camera stands and what it looks at, in the pair's frame: d = how far apart they are, high = how much higher the target is. */
    private static Vec3[] shot(float t, double d, double high) {
        Vec3 by = Vec3.ZERO;
        for (int b : new int[]{P1, P2, P3, P4, BOOM}) if (t >= b && t < b + 9) by = jolt(t - b, b == BOOM ? 0.10 : b == P4 ? 0.08 : 0.05);
        // phase one of the first ability: from his right, square to the two of them, whole; as far off as it takes to have both in the picture
        double z = 0.5 * d, off = 3.5 + 0.55 * mix(P1, P1 + 20, t), room = (z + 1.1 + 1.3 * Mth.clamp((d - 3.4) / 5, 0, 1)) / 0.82, tall = (Math.abs(high) + 2.6) / 1.02;
        off = Math.max(off, Math.max(room, tall));
        return new Vec3[]{new Vec3(off, 1.25 + 0.5 * high, z).add(by), new Vec3(0, 1.0 + 0.5 * high, z).add(by)};
    }

    /** The film, every frame: in from his own view, the shot, and back to that view (an angle, how far it stands from his eyes along it, what is left
     *  over: each goes from one to the other evenly, so the camera comes round him and never through him). */
    private static Vec3[] camera(Minecraft mc, Run run, LivingEntity a, float partial) {
        float t = run.t + partial;
        Vec3 feet = a.getPosition(partial), eye = a.getEyePosition(partial);
        // where the target really is (a wall may have stopped it)
        double[] pl = NullShotSystem.plan(run.d0, Math.max(0, t - 1));
        double d = pl[1], high = pl[2];
        if (mc.level != null && mc.level.getEntity(run.target) instanceof LivingEntity v) {
            Vec3 o = v.getPosition(partial).subtract(feet);
            if (Math.abs(o.dot(run.fwd)) < 24) {
                d = o.dot(run.fwd);
                high = Mth.clamp(o.y, -8, 8);
            }
        }
        Vec3[] s = shot(t, d, high);
        Vec3 at = feet.add(run.dir(s[0].x, s[0].y, s[0].z)), look = feet.add(run.dir(s[1].x, s[1].y, s[1].z));
        float own = own(t);
        if (own <= 0f) return new Vec3[]{clear(mc, look, at), look};
        Vec3 w = look.subtract(at).normalize();
        float yaw = (float) (Mth.atan2(-w.x, w.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(w.y, Math.sqrt(w.x * w.x + w.z * w.z)) * Mth.RAD_TO_DEG);
        if (t >= RETURN) at = clear(mc, look, at);
        double r = eye.subtract(at).dot(w);
        Vec3 left = at.subtract(eye.subtract(w.scale(r)));
        float[] home = CamLock.home(mc, run.view, partial);
        float y = yaw + Mth.wrapDegrees(home[0] - yaw) * own, p = Mth.lerp(own, pitch, home[1]);
        Vec3 dir = Vec3.directionFromRotation(p, y);
        Vec3 pos = clear(mc, eye, eye.subtract(dir.scale(Mth.lerp(own, r, home[2]))).add(left.scale(1 - own)));
        return new Vec3[]{pos, pos.add(dir.scale(4))};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run run = filming();
        if (run == null || !event.usedConfiguredFov()) return;
        event.setFOV(Mth.lerp(own((float) (run.t + event.getPartialTick())), FOV, event.getFOV()));
    }

    /** He is not in the picture when the camera is in his own eyes. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        Run run = filming();
        Minecraft mc = Minecraft.getInstance();
        if (run != null && event.getEntity() == mc.player && run.view.isFirstPerson()
                && mc.gameRenderer.getMainCamera().getPosition().distanceTo(mc.player.getEyePosition(event.getPartialTick())) < 0.8) event.setCanceled(true);
    }

    /** No HUD in the film. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run run = filming();
        if (run != null && run.t + event.getPartialTick() < RETURN + 8) event.setCanceled(true);
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            return;
        }
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            boolean miss = run.target < 0;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN) + 4) {
                it.remove();
                if (mc.player != null && mc.player.getId() == run.owner) {
                    mc.player.setMaxUpStep(0.6f);
                    if (!miss) CamLock.stop(mc);
                }
                continue;
            }
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (!miss) place(mc, run, a, v, t);
            play(mc.level, run, a, v, t, miss);
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        double along = a.position().subtract(c.origin).dot(c.fwd);
        if (a == mc.player) {
            a.setMaxUpStep(1.05f);
            double[] next = NullShotSystem.plan(c.d0, t + 1);
            double step = Mth.clamp(next[0] - along, -0.5, 1.2);
            // the target held back by a wall: he does not walk into it
            if (v != null && step > 0) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - Math.min(next[1], 1.3) + 0.45, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            // the way he looked before it began, by the time the camera is back
            if (t >= RETURN) {
                float to = (float) (Mth.atan2(c.fwd.z, c.fwd.x) * Mth.RAD_TO_DEG) - 90f;
                SeiranFx.lockYaw = to + Mth.wrapDegrees(c.yaw0 - to) * Mth.clamp((t - RETURN) / (float) (LEN - 2 - RETURN), 0f, 1f);
            }
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > LAND) return;
        v.hurtTime = 0;
        double[] now = NullShotSystem.plan(c.d0, t);
        Vec3 to = c.way.next(v, along + now[1], now[2]);
        if (to.distanceToSqr(v.position()) < 16) v.setPos(to.x, to.y, to.z);
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(c.dir(x, y, z));
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, boolean miss) {
        RandomSource r = level.random;
        double d = miss ? 1.3 : v != null ? v.position().subtract(a.position()).dot(c.fwd) : NullShotSystem.plan(c.d0, t)[1];
        if (t == 1) NullFx.ring(a.position().add(0, 0.07, 0), UP, 0.5f, 2.2f, 0, 7, 0.55f, WHITE);
        for (int b : miss ? new int[]{P1} : new int[]{P1, P2, P3, P4}) {
            boolean big = b == P4;
            double s = b == P2 ? 1 : -1; // (his side: right, left)
            if (t == b - 1) {
                NullFx.sweep(at(c, a, 0.14 * s, 1.36, d * 0.42), c.dir(s, 0.1, 0), c.dir(0, 0, 1), UP, 0.45f, big ? 0.80f : 0.62f, 0.1f, 1.45f, big ? 0.30f : 0.20f, 0.2f, 0.9f, big ? 5f : 3.5f, 0.65f);
                NullFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, big ? 0.9f : 0.6f, big ? 0.8f : 1.2f + 0.2f * r.nextFloat());
            }
            if (t != b) continue;
            Vec3 p = at(c, a, 0, 1.50, d - 0.28), way = c.dir(-0.2 * s, 0.08, 1).normalize();
            if (miss) {
                NullFx.ring(at(c, a, 0, 1.45, 0.95), c.fwd, 0.2f, 1.2f, 0, 6, 0.6f, WHITE);
                return;
            }
            NullFx.punch(level, a, p, way, big ? 1.35f : 0.8f);
            NullFx.stones(level, a.position(), big ? 14 : 5, big ? 0.16 : 0.10);
            if (big) {
                NullFx.ring(at(c, a, 0, 1.45, d + 0.4), c.fwd, 0.4f, 3.0f, 0.5f, 8, 0.8f, WHITE);
                for (int i = 0; i < 8; i++) {
                    Vec3 o = c.dir(r.nextGaussian() * 0.3, r.nextGaussian() * 0.3, 1);
                    NullFx.dart(p.add(o.scale(0.5)), o, NullFx.STREAK, 0.5f, 1.6f, 0.06f, 0.2f, 5, 0.8f).vel = o.scale(0.12);
                }
                EffectsManager.shakeOnly(p, 0.7f, 6);
                NullFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.5f);
            }
        }
        if (miss) return;
        // it skids off on its heels
        if (t > P4 && t < P4 + 7 && v != null) for (int i = 0; i < 2; i++) NullFx.puff(r, v.position().add(c.dir((i - 0.5) * 0.4, 0.08, 0)), c.dir(0, 0.015, -0.03), 0.45f, 9, 0.45f);
        if (t == CROSS - 1) NullFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.4f, 1.4f);
        if (t >= OPEN && t < SHOOT) charge(level, a, t, r);
        if (t == SHOOT) fire(level, c, a, r);
        if (t > SHOOT && t <= BOOM && c.from != null) {
            // what it leaves behind it
            Vec3 p = sphere(c, a, d, t);
            for (int i = 0; i < 5; i++) {
                Vec3 q = p.lerp(c.from, 0.18 * i).add(NullFx.sph(r, 0.12));
                NullFlame.redLick(q, NullFx.sph(r, 0.05), 0.20f + 0.12f * r.nextFloat(), r.nextFloat(), 5);
            }
        }
        if (t == BOOM) blast(level, c, a, d, r);
        if (t > BOOM && t < LAND && v != null) {
            Vec3 p = v.position().add(0, 0.9, 0), way = v.position().subtract(v.xo, v.yo, v.zo);
            if (t % 2 == 0) soot(r, p.add(NullFx.sph(r, 0.4)), Vec3.ZERO, 0.8f, 12, 0.4f);
            NullFlame.redLick(p.add(NullFx.sph(r, 0.5)), new Vec3(0, 0.02, 0), 0.30f * (1 - 0.6f * (t - BOOM) / (LAND - BOOM)) + 0.1f, r.nextFloat(), 6);
            if (t % 3 == 0 && way.lengthSqr() > 0.01) NullFx.dart(p.add(NullFx.sph(r, 0.7)), way, NullFx.STREAK, 0.6f, 1.6f, 0.06f, 0, 5, 0.6f).col = HOT;
        }
        if (t == LAND && v != null) NullFx.crash(level, v);
    }

    private static void soot(RandomSource r, Vec3 p, Vec3 vel, float size, float life, float alpha) {
        NullFx.Piece q = NullFx.add(p, NullFx.PUFF, size * 0.5f, size * 1.6f, r.nextFloat(), life, alpha, SOOT);
        q.vel = vel;
        q.turn = (float) (r.nextGaussian() * 0.03);
        q.hold = 0.2f;
    }

    /** In the palm of the right hand. */
    private static Vec3 palm(LivingEntity a, float partial) {
        Vec3 e = SeiranFx.limb(a, 0, partial), h = SeiranFx.limb(a, 1, partial);
        if (h == null) return a.getPosition(partial).add(SeiranFx.fwd(a).scale(0.8)).add(0, 1.35, 0);
        Vec3 d = e == null ? Vec3.ZERO : h.subtract(e);
        return d.lengthSqr() < 1e-4 ? h : h.add(d.normalize().scale(0.16));
    }

    /** Red motes drawn into the hand from all round, a light in it that grows. */
    private static void charge(ClientLevel level, LivingEntity a, int t, RandomSource r) {
        Vec3 p = palm(a, 1f);
        float k = Mth.clamp((t - OPEN) / (float) (AIM - OPEN), 0f, 1f);
        if (t == OPEN) {
            NullFx.sound(level, p, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.5f, 1.5f);
            NullFx.sound(level, p, SoundEvents.WARDEN_SONIC_CHARGE, 0.35f, 1.8f);
        }
        if (t < AIM) for (int i = 0; i < 2; i++) {
            Vec3 o = NullFx.sph(r, 1).normalize();
            double far = 0.45 + 0.35 * r.nextDouble();
            NullFx.Piece q = NullFx.dart(p.add(o.scale(far)), o, NullFx.STREAK, 0.22f, 0.08f, 0.16f, 0, 6, 0.9f);
            q.col = r.nextInt(3) == 0 ? HOT : RED;
            q.vel = o.scale(-far / 4.2);
            q.hold = 0.6f;
        }
        if (t % 2 == 0) NullFlame.redLick(p.add(NullFx.sph(r, 0.14)), new Vec3(0, 0.03, 0), 0.10f + 0.14f * k, r.nextFloat(), 5);
        if (t == AIM) {
            // full
            NullFx.ring(p, SeiranFx.fwd(a), 0.9f, 0.25f, 0, 4, 0.8f, HOT);
            NullFx.sound(level, p, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 1.7f);
        }
    }

    /** The shot: a flash at the hand, a ring of air, sparks thrown forward. */
    private static void fire(ClientLevel level, Run c, LivingEntity a, RandomSource r) {
        Vec3 p = c.from = palm(a, 1f);
        NullFx.add(p, NullFx.STAR, 0.5f, 1.2f, 0, 3.5f, 1f, HOT);
        NullFx.add(p, NullFx.GLOW, 1.4f, 2.4f, 0, 4, 0.8f, RED).light = true;
        NullFx.ring(p, c.fwd, 0.2f, 1.6f, 0, 6, 0.9f, HOT);
        NullFx.ring(p.subtract(c.fwd.scale(0.15)), c.fwd, 0.15f, 1.0f, 0.6f, 6, 0.7f, WHITE);
        Distortion.add(p, c.fwd, 0.3f, 1.8f, NullFx.real(), 6, 0.6f);
        for (int i = 0; i < 9; i++) {
            Vec3 o = c.dir(r.nextGaussian() * 0.35, r.nextGaussian() * 0.35, 1).normalize();
            NullFx.Piece q = NullFx.dart(p.add(o.scale(0.2)), o, NullFx.STREAK, 0.2f, 0.7f, 0.08f, 0, 4, 0.9f);
            q.col = i % 2 == 0 ? RED : HOT;
            q.vel = o.scale(0.12);
        }
        EffectsManager.shakeOnly(p, 0.35f, 4);
        NullFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 0.9f, 1.4f);
        NullFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.35f, 1.9f);
    }

    /** The red blast in its face. */
    private static void blast(ClientLevel level, Run c, LivingEntity a, double d, RandomSource r) {
        Vec3 p = c.burst = at(c, a, 0, 1.55, d - 0.30);
        NullFx.add(p, NullFx.GLOW, 4.5f, 6.5f, 0, 7, 0.75f, RED).light = true;
        NullFx.add(p, NullFx.STAR, 1.8f, 4.0f, 0, 5, 1f, RED);
        NullFx.add(p, NullFx.STAR, 1.0f, 2.4f, 0, 3.5f, 1f, WHITE);
        NullFx.ring(p, c.fwd, 0.5f, 5.0f, 0, 9, 0.95f, HOT);
        NullFx.ring(p, c.fwd, 0.4f, 3.4f, 1.2f, 9, 0.8f, RED);
        NullFx.ring(at(c, a, 0, 0.07, d), UP, 0.8f, 5.6f, 0.4f, 10, 0.8f, HOT);
        Distortion.add(p, c.fwd, 0.8f, 5.5f, NullFx.real(), 10, 1f);
        for (int i = 0; i < 16; i++) {
            double g = (i + 0.7 * r.nextDouble()) * Math.PI / 8;
            Vec3 o = c.dir(0.35 * r.nextGaussian(), Math.sin(g), Math.cos(g)).normalize();
            float len = 0.7f + 0.9f * r.nextFloat();
            NullFx.Piece q = NullFx.dart(p.add(o.scale(0.7)), o, NullFx.SHARD, len * 0.7f, len * 1.4f, 0.36f, 0.6f * r.nextFloat(), 5 + r.nextInt(3), 1f);
            q.col = i % 3 == 0 ? HOT : RED;
            q.vel = o.scale(0.24);
        }
        for (int i = 0; i < 34; i++) {
            Vec3 o = NullFx.sph(r, 1).normalize();
            NullFlame.redLick(p.add(o.scale(0.25 + 0.5 * r.nextDouble())), o.scale(0.05 + 0.10 * r.nextDouble()).add(0, 0.03, 0), 0.5f + 0.75f * r.nextFloat(), r.nextFloat(), 7 + r.nextInt(7));
        }
        for (int i = 0; i < 12; i++) {
            Vec3 o = NullFx.sph(r, 1).normalize();
            soot(r, p.add(o.scale(0.5)), o.scale(0.09).add(0, 0.03, 0), 1.2f, 16 + r.nextInt(8), 0.5f);
        }
        NullFx.crumbs(r, p, c.dir(0, 0.3, 1), 18, 0.2, 0.06f);
        NullFx.stones(level, at(c, a, 0, 0, d), 16, 0.2);
        EffectsManager.shakeOnly(p, 1.1f, 10);
        NullFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.0f, 1.05f);
        NullFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 0.55f);
        NullFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 0.7f, 0.7f);
    }

    /** The sphere on its way, from the hand to the face. */
    private static Vec3 sphere(Run c, LivingEntity a, double d, float t) {
        return c.from.lerp(at(c, a, 0, 1.55, d - 0.30), Mth.clamp((t - SHOOT) / (BOOM - SHOOT), 0f, 1f));
    }

    static boolean lit() {
        for (Run c : ALL.values()) if (c.target >= 0 && c.t >= OPEN - 1 && c.t < BOOM + 6) return true;
        return false;
    }

    /** Every frame: the sphere in the hand, on its way, and the ball of fire it ends in. */
    static void draw(Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            float t = c.t + partial;
            if (c.target < 0 || t < OPEN || t > BOOM + 6 || mc.level == null || !(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            Vec3 p;
            float size, al = 1f;
            if (c.burst != null) {
                float k = (t - BOOM) / 6f;
                p = c.burst;
                size = 1.3f + 3.4f * (1 - (1 - k) * (1 - k));
                al = Mth.clamp(1.25f * (1 - k), 0f, 1f);
            } else if (c.from != null) {
                p = sphere(c, a, NullShotSystem.plan(c.d0, BOOM)[1], t);
                size = 0.85f;
            } else {
                p = palm(a, partial);
                size = (0.12f + 0.60f * mix(OPEN, AIM - 2, t)) * (1 + 0.05f * Mth.sin(t * 1.3f));
            }
            Vec3 q = p.subtract(cam), to = q.normalize(), ax = Math.abs(to.y) < 0.98 ? to.cross(UP).normalize() : new Vec3(1, 0, 0);
            NullFlame.redBall(q.subtract(to.scale(c.burst != null ? 0.4 : 0.14)), ax, ax.cross(to).normalize(), size, 0.6f, al);
        }
    }
}
