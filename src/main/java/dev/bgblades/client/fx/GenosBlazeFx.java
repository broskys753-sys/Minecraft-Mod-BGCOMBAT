package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.GenosBlazeSystem;
import dev.bgblades.combat.GenosBlazeSystem.Track;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.combat.GenosBlazeSystem.DOWN;
import static dev.bgblades.combat.GenosBlazeSystem.FIRE;
import static dev.bgblades.combat.GenosBlazeSystem.KICK;
import static dev.bgblades.combat.GenosBlazeSystem.LAST;
import static dev.bgblades.combat.GenosBlazeSystem.LEN;
import static dev.bgblades.combat.GenosBlazeSystem.PUSH;
import static dev.bgblades.combat.GenosBlazeSystem.SPIN0;
import static dev.bgblades.combat.GenosBlazeSystem.SPIN1;
import static dev.bgblades.combat.GenosBlazeSystem.STOP;

/**
 * 0.229: the end of Genos' first ability as it is seen (combat/GenosBlazeSystem): both are where the server's track has them; the
 * light he winds round himself on the half moon (the user's video: rings, a long ribbon behind him, a reddish haze, flecks, wind on
 * the ground), the kick, the push of the thrusters, the flame out of both open hands (the user's picture: a cone, yellow-white,
 * its edge orange, tongues at the far end) and the ground it burns.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosBlazeFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** The flame: how far it reaches (blocks), how much wider it gets with every block (radius), how fast it runs. */
    private static final double REACH = 14.5, SPREAD = 0.29, FAST = 1.55;
    /** The clip's turns (anims_genos_m1.ge_s1_blaze): from this tick to that one, from this many degrees to that many. */
    private static final float TURN0 = SPIN0 + 1.2f, TURN1 = SPIN1 - 1, FROM = 40, TO = 1900;

    private static final class Run {
        final int owner, target;
        final Track track;
        int t;
        /** How far the flame gets; whether that is a wall. */
        double reach = REACH;

        Run(int owner, int target, Track track) {
            this.owner = owner;
            this.target = target;
            this.track = track;
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private GenosBlazeFx() {}

    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    /** How far both his hands are open (0.228: the right one alone: GenosShotFx.open). */
    public static float open(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null) return 0;
        float t = c.t + partial, k = Mth.clamp(Math.min((t - STOP + 2) / 3.5f, (LAST + 11 - t) / 5f), 0, 1);
        return k * k * (3 - 2 * k);
    }

    static void start(ClientLevel level, int owner, int target, Track track) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Run run = new Run(owner, target, track);
        ALL.put(owner, run);
        LivingEntity v = level.getEntity(target) instanceof LivingEntity le ? le : null;
        if (mc.player == a || mc.player == v) AkazaFx.unlook();
        Vec3 f = Vec3.directionFromRotation(0, track.hisYaw(0)), way = track.his(SPIN1).add(track.his(SPIN0)).scale(0.5).subtract(track.his((SPIN0 + SPIN1) / 2f));
        // (from the other side than the one he goes round on: he would run into the camera)
        GenosCam.start(a, target, f, LEN - 12, way.dot(new Vec3(-f.z, 0, f.x)) > 0 ? 1 : -1, 1.6);
        place(mc, run, a, v, 0);
        if (v != null) GenosRushFx.blow(level, a, v, a.position(), f, v.position().subtract(a.position()).horizontalDistance(), GojoFx.near(a), level.random);
    }

    static void end(int owner) {
        GenosCam.stop(owner);
        ALL.remove(owner);
    }

    static void unred(ClientLevel level) {
        for (Run r : ALL.values()) if (level.getEntity(r.target) instanceof LivingEntity v) v.hurtTime = 0;
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            return;
        }
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run run = it.next();
            int t = ++run.t;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > LEN + 6) {
                it.remove();
                continue;
            }
            LivingEntity v = mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            place(mc, run, a, v, t);
            play(mc.level, run, a, v, t);
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (t <= LEN) {
            Vec3 to = c.track.his(t);
            a.setPos(to.x, to.y, to.z);
            a.setDeltaMovement(Vec3.ZERO);
            a.fallDistance = 0;
            if (a == mc.player) {
                a.setOnGround(true);
                if (t > 0) tell(mc);
            } else face(a, c.track.hisYaw(Math.max(0, t - 1)), c.track.hisYaw(t));
        }
        if (v == null || !v.isAlive() && t < DOWN) return;
        Vec3 to = c.track.its(t);
        if (v == mc.player) {
            if (t > DOWN) return;
            v.hurtTime = 0;
            v.setPos(to.x, to.y, to.z);
            v.setDeltaMovement(Vec3.ZERO);
            v.setOnGround(true);
            v.fallDistance = 0;
            if (t > 0) tell(mc);
        } else if (t <= DOWN + 4) { // (a few ticks more: what the server last said of it is behind)
            v.hurtTime = 0;
            v.setPos(to.x, to.y, to.z);
            face(v, c.track.itsYaw(Math.max(0, t - 1)), c.track.itsYaw(t));
        }
    }

    private static void face(LivingEntity e, float before, float now) {
        float by = now - before;
        now = Mth.wrapDegrees(now);
        e.setYRot(now);
        e.setYBodyRot(now);
        e.setYHeadRot(now);
        e.yRotO = e.yBodyRotO = e.yHeadRotO = now - by;
    }

    /** While the camera is not the player the game does not send where he is. */
    private static void tell(Minecraft mc) {
        var p = mc.player;
        if (mc.getCameraEntity() != p) p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
    }

    /** Whoever plays one of the two is turned as the track says; up and down he looks where he likes. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) return;
        for (Run c : ALL.values()) {
            boolean mine = c.owner == p.getId();
            if (!mine && c.target != p.getId() || c.t >= (mine ? LEN - 4 : DOWN)) continue;
            float t = Math.max(0, c.t - 1 + event.renderTickTime), want = mine ? c.track.hisYaw(t) : c.track.itsYaw(t);
            p.setYRot(p.getYRot() + Mth.wrapDegrees(want - p.getYRot()));
            p.yRotO = p.getYRot();
            p.setYBodyRot(p.getYRot());
            p.setYHeadRot(p.getYRot());
            p.yBodyRotO = p.yHeadRotO = p.getYRot();
        }
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position(), f = Vec3.directionFromRotation(0, c.track.hisYaw(t)), rt = new Vec3(-f.z, 0, f.x), way = c.track.way();
        float k = GojoFx.near(a);
        if (t == SPIN0 - 3) GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.35f, 1.3f);
        if (t == SPIN0) {
            GenosFx.blast(r, o.add(0, 0.7, 0), f.scale(-1), 1.0f * k);
            GenosFx.bit(GenosFire.RING, o.add(0, 0.08, 0), 0.5f, 4.2f, 0, 8, 0.7f).dir(UP);
            GenosFx.dust(level, r, o, f.scale(-1), 14);
            EffectsManager.shakeOnly(o, 0.35f, 4);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8f, 0.9f);
        }
        if (t > SPIN0 && t <= SPIN1) spin(level, c, r, o, k, t);
        if (t == KICK - 4) GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.7f, 0.8f);
        if (t == KICK - 2) GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
        if (t == KICK && v != null) kick(level, r, a, v, o, way, new Vec3(-way.z, 0, way.x), k < 1 ? 0.42f : 1);
        if (v != null && t > KICK + 8 && t < KICK + 14) GenosFx.dust(level, r, v.position(), way, 3); // (it slides)
        if (v != null && t > 6 && t < 12) GenosFx.dust(level, r, v.position(), c.track.its(3).subtract(c.track.its(0)).normalize(), 3);
        if (t > PUSH - 6 && t < PUSH) {
            // it gathers in both arms, behind him
            float u = (t - PUSH + 6) / 6f;
            for (int s = 0; s < 2; s++) {
                Vec3 e = GenosFx.elbow(a, s, o.add(0, 1, 0));
                GenosFx.bit(GenosFire.GLOW, e, (0.7f + 1.2f * u) * k, 0.5f * k, 0, 2.5f, 0.3f + 0.35f * u);
                GenosFx.sparks(r, e, way.scale(-1), 2 + (int) (4 * u), 0.22, 0.4, 0.10f);
            }
            if (t % 2 == 0) GenosFx.dust(level, r, o, way.scale(-1), 3);
            if (t == PUSH - 4) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.4f, 1.6f);
        }
        if (t == PUSH) {
            for (int s = 0; s < 2; s++) {
                Vec3 e = GenosFx.elbow(a, s, o.add(0, 1, 0));
                GenosFx.blast(r, e, way.scale(-1), 1.5f * k);
                GenosFx.bit(GenosFire.RING, e, 0.3f * k, 2.4f * k, 0, 7, 0.8f).dir(way);
            }
            GenosFx.bit(GenosFire.RING, o.add(0, 0.08, 0), 0.5f, 5.0f, 0, 8, 0.8f).dir(UP);
            GenosFx.dust(level, r, o, way.scale(-1), 20);
            Distortion.add(o.add(0, 0.9, 0).subtract(way.scale(0.5)), way, 0.5f * k, 3.6f * k, GojoFx.real(), 8, 0.8f);
            EffectsManager.groundFractureDark(level, o, 1.5, false);
            EffectsManager.shakeOnly(o, 0.7f, 6);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.1f, 0.7f);
            GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 0.4f, 1.5f);
        }
        if (t > PUSH && t < STOP) {
            for (int i = 0; i < 6; i++) GenosFx.bit(GenosFire.SPARK, o.add(rt.scale((r.nextDouble() - 0.5) * 1.4)).add(0, 0.3 + 1.3 * r.nextDouble(), 0).subtract(way.scale(0.3 + r.nextDouble())), 0.65f, 0.2f, r.nextFloat(), 6, 0.9f).wide(0.05f).vel(way.scale(-0.35), 0.1f, 0);
            GenosFx.steam(r, o.add(0, 0.9, 0), way.scale(-0.05), 0.3f * k, 0, 12, 0.5f);
            GenosFx.dust(level, r, o, way.scale(-1), 5);
        }
        if (t >= STOP && t < STOP + 3) GenosFx.dust(level, r, o.add(way.scale(0.3)), way, 7);
        if (t == STOP) GojoFx.sound(level, o, SoundEvents.PISTON_CONTRACT, 0.4f, 1.2f);
        if (t > STOP && t < FIRE) {
            // the light of it between the palms already
            Vec3 h = hands(a, o, way);
            float u = (t - STOP) / (float) (FIRE - STOP);
            GenosFx.bit(GenosFire.GLOW, h, (0.5f + 1.6f * u) * k, 0.4f * k, 0, 2.5f, 0.5f);
            for (int i = 0; i < 5; i++) {
                Vec3 from = GojoFx.sph(r, 1).normalize().scale((0.8 + 0.5 * r.nextDouble()) * k);
                GenosFx.bit(GenosFire.SPARK, h.add(from), 0.24f * k, 0.1f, r.nextFloat(), 4, 0.95f).wide(0.05f).vel(from.scale(-0.23), 0, 0);
            }
            if (t == STOP + 2) GojoFx.sound(level, h, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.6f, 1.7f);
        }
        if (t >= FIRE && t <= LAST) flame(level, c, r, a, o, way, k, t);
        if (t == FIRE + 7) burnt(level, c, o, way);
        if (t == DOWN && v != null) GenosFx.thrown(v.getId());
        if (t > LAST && t < LAST + 14) for (int s = 0; s < 2; s++) if ((t + s) % 2 == 0) GenosFx.steam(r, GenosFx.fist(a, s, o.add(0, 1, 0)), UP.scale(0.05), 0.3f * k, 0, 18, 0.7f);
    }

    /** Between the two palms. */
    private static Vec3 hands(LivingEntity a, Vec3 o, Vec3 way) {
        Vec3 or = o.add(way.scale(0.95)).add(0, 1.15, 0);
        return GenosFx.fist(a, 0, or).lerp(GenosFx.fist(a, 1, or), 0.5).add(way.scale(0.18));
    }

    // ------------------------------------------------------------------ round it
    /** What he throws off on the way; the rings and the ribbon: draw(). */
    private static void spin(ClientLevel level, Run c, RandomSource r, Vec3 o, float k, int t) {
        Vec3 go = c.track.his(t).subtract(c.track.his(t - 1)), mid = o.add(0, 0.55, 0);
        for (int i = 0; i < (go.length() > 0.35 ? 2 : 1); i++) GenosFx.bit(GenosFire.HAZE, mid.add(GojoFx.sph(r, 0.35)).subtract(go.scale(r.nextDouble())), 2.0f * k, 3.2f * k, r.nextFloat(), 13, 0.38f);
        for (int i = 0; i < 9; i++) {
            double g = r.nextDouble() * Math.PI * 2;
            Vec3 out = new Vec3(Math.cos(g), 0.1 + 0.3 * r.nextDouble(), Math.sin(g));
            GenosFx.bit(GenosFire.SPARK, mid.add(out.scale(0.9)), 0.16f + 0.14f * r.nextFloat(), 0.08f, r.nextFloat(), 8 + r.nextInt(7), 1).wide(0.06f).vel(out.scale(0.22).add(new Vec3(out.z, 0, -out.x).scale(0.20)), 0.10f, 0.014f);
        }
        if (t % 2 == 0) {
            GenosFx.bit(GenosFire.RING, o.add(0, 0.07, 0), 1.2f, 4.0f, 0, 8, 0.32f).dir(UP);
            GenosFx.dust(level, r, o, go.normalize().scale(-0.6), 5);
        }
        GenosFx.bit(GenosFire.GLOW, o.add(0, 0.05, 0), 3.6f, 3.0f, 0, 4, 0.35f).dir(UP);
        if (t % 2 == 1) GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.9f + 0.03f * (t - SPIN0));
        if (t % 6 == 1) GojoFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.35f, 1.2f);
    }

    /** Which way his head points then (world, flat), the turns of the clip on top of the way he goes. */
    private static Vec3 head(Run c, float t) {
        float u = Mth.clamp((t - TURN0) / (TURN1 - TURN0), 0, 1);
        return Vec3.directionFromRotation(0, c.track.hisYaw(t) - Mth.lerp(u, FROM, TO));
    }

    /** One light on its way round him: r = how far out (ahead of his head; below 0 = at his feet), 'last' ticks of it. */
    private static void ring(Run c, Vec3 cam, float now, double out, double high, float wide, float last, int kind, float seed, float strength, double tilt) {
        float from = Math.max(TURN0 - 0.5f, now - last), to = Math.min(now, TURN1 + 0.4f);
        if (to - from < 0.3f) return;
        int n = (int) Math.ceil((to - from) / 0.16f);
        Vec3[] p = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = Mth.lerp(i / (float) n, from, to);
            Vec3 h = head(c, t);
            p[i] = c.track.his(t).add(h.scale(out)).add(0, high + tilt * h.x, 0);
        }
        strip(p, cam, now, from, to, last, wide, kind, seed, strength);
    }

    private static void strip(Vec3[] p, Vec3 cam, float now, float from, float to, float last, float wide, int kind, float seed, float strength) {
        Vec3 before = null;
        int n = p.length - 1;
        for (int i = 0; i <= n; i++) {
            Vec3 way = p[Math.min(i + 1, n)].subtract(p[Math.max(i - 1, 0)]), side = way.cross(p[i].subtract(cam)), half = side.lengthSqr() < 1e-8 ? before == null ? UP.scale(wide) : before : side.normalize().scale(wide);
            if (i > 0) {
                if (before.dot(half) < 0) half = half.scale(-1);
                float t0 = Mth.lerp((i - 1) / (float) n, from, to), t1 = Mth.lerp(i / (float) n, from, to);
                GenosFire.stretch(kind, p[i - 1], before, 1 - (now - t0) / last, strength, p[i], half, 1 - (now - t1) / last, strength, seed);
            }
            before = half;
        }
    }

    /** Inside GenosFire's batch (GenosFx.onRender). */
    static void draw(float partial, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            float t = c.t - 1 + partial;
            if (t > FIRE - 1 && t < LAST + 1 && mc.level != null && mc.level.getEntity(c.owner) instanceof LivingEntity a) {
                // where it comes out: narrow, white, between the palms and the rest of it
                Vec3 way = c.track.way(), h = hands(a, a.getPosition(partial), way);
                float k = GojoFx.near(a), s = Mth.clamp(Math.min((t - FIRE + 1) / 1.2f, (LAST + 1 - t) / 3), 0, 1), l = 3.4f + 0.3f * Mth.sin(t * 5.1f);
                for (int i = 0; i < 2; i++) GenosFire.along(GenosFire.JET, h.subtract(way.scale(0.1)), way.scale(l * (1 - 0.25f * i)), (1.5f - 0.6f * i) * k, 0.2f + 0.3f * i, 0, s, false);
                for (int i = 0; i < 4; i++) GenosFire.facing(GenosFire.FLAME, h.add(way.scale(0.1 + 0.45 * i)), (0.55f + 0.32f * i) * k, t * 0.2f + i, (0.13f * i + 0.31f * Mth.floor(t * 0.7f)) % 1f, 0.12f, s);
                GenosFire.facing(GenosFire.GLOW, h, 2.6f * k, 0, 0, 0, 0.8f * s);
            }
            if (t <= TURN0 || t > SPIN1 + 14) continue;
            boolean first = mc.player != null && c.owner == mc.player.getId() && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson();
            if (!first) {
                ring(c, cam, t, -1.15, 0.62, 0.085f, 3.4f, GenosFire.RIBBON, 0.1f, 1, 0.10);
                ring(c, cam, t, 1.25, 0.72, 0.075f, 3.4f, GenosFire.RIBBON, 0.3f, 1, -0.12);
                ring(c, cam, t - 0.5f, -1.45, 0.42, 0.05f, 2.8f, GenosFire.RIBBON, 0.5f, 0.85f, -0.16);
                ring(c, cam, t - 0.3f, 1.55, 0.95, 0.045f, 2.6f, GenosFire.RIBBON, 0.7f, 0.8f, 0.2);
                ring(c, cam, t, -1.05, 0.60, 0.26f, 2.4f, GenosFire.TRAIL, 0.2f, 0.8f, 0.10);
            }
            // the wind he drives round over the ground
            ring(c, cam, t - 0.8f, 2.2, 0.14, 0.05f, 2.4f, GenosFire.WHITE, 0.4f, 0.55f, 0);
            ring(c, cam, t - 0.2f, -2.7, 0.10, 0.045f, 2.0f, GenosFire.WHITE, 0.6f, 0.45f, 0);
            // the long ribbon, winding, all along the way he has come
            float last = 15, from = Math.max(SPIN0, t - last), to = Math.min(t, SPIN1);
            if (to - from < 0.5f) continue;
            for (int j = 0; j < 2; j++) {
                int n = (int) Math.ceil((to - from) / 0.3f);
                Vec3[] p = new Vec3[n + 1];
                for (int i = 0; i <= n; i++) {
                    float q = Mth.lerp(i / (float) n, from, to);
                    Vec3 go = c.track.his(q + 0.5f).subtract(c.track.his(q - 0.5f)).multiply(1, 0, 1), side = go.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : new Vec3(-go.z, 0, go.x).normalize();
                    double w = q * 0.62 + j * 2.4;
                    p[i] = c.track.his(q).add(side.scale(0.42 * Math.sin(w))).add(0, 0.62 + 0.30 * Math.cos(w * 1.3), 0);
                }
                strip(p, cam, t, from, to, last, j == 0 ? 0.13f : 0.06f, GenosFire.RIBBON, 0.15f + 0.4f * j, j == 0 ? 1 : 0.8f);
            }
        }
    }

    // ------------------------------------------------------------------ the kick
    /** The shin in its back, out of the turn. (the fire is behind the one he strikes: the leg must be seen) */
    private static void kick(ClientLevel level, RandomSource r, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, Vec3 rt, float k) {
        Vec3 p = GenosFx.foot(a, o.add(f.scale(1.0)).add(0, 0.95, 0)).lerp(v.position().add(0, 1.0, 0), 0.4), way = f.scale(0.95).add(0, 0.1, 0).subtract(rt.scale(0.25)), q = p.add(way.scale(1.3));
        GenosFx.bit(GenosFire.RING, p, 0.6f * k, 5.4f * k, 0, 10, 1).dir(way);
        GenosFx.bit(GenosFire.GLOW, p, 2.6f * k, 1.8f * k, 0, 5, 0.7f);
        GenosFx.sparks(r, p, way, 26, 0.40, 0.7, 0.16f);
        GenosFx.bit(GenosFire.BURST, q, 0.9f * k, 2.4f * k, 0.8f, 11, 1).vel(way.scale(0.13), 0, 0);
        GenosFx.bit(GenosFire.BURST, q.add(way.scale(0.9)), 0.9f * k, 2.9f * k, 1.6f, 11, 0.95f).vel(way.scale(0.18), 0, 0);
        GenosFx.bit(GenosFire.GLOW, q.add(way.scale(0.6)), 6.0f * k, 4.5f * k, 0.8f, 9, 0.9f);
        GenosFx.bit(GenosFire.RING, q, 0.5f * k, 4.0f * k, 1.5f, 9, 0.85f).dir(way);
        for (int i = 0; i < 9; i++) {
            Vec3 out = way.scale(1.3).add(GojoFx.sph(r, 0.9));
            GenosFx.bit(GenosFire.JET, q.add(out.normalize().scale(0.15)), 1.2f * k, (2.0f + 1.2f * r.nextFloat()) * k, 0.8f + r.nextFloat(), 6 + r.nextInt(4), 0.95f).dir(out).wide(0.34f);
        }
        GenosFx.sparks(r, q, way, 34, 0.50, 0.6, 0.20f);
        for (int i = 0; i < 9; i++) GenosFx.smoke(r, q.add(GojoFx.sph(r, 0.9)), way.scale(0.05).add(GojoFx.sph(r, 0.12)), 0.9f * k, 5 + r.nextFloat() * 5, 24, 0.5f);
        GenosFx.shimmer(p, 24);
        GenosFx.dust(level, r, o.add(f.scale(0.6)), f, 14);
        Distortion.add(p, way, 0.9f, 5.5f, GojoFx.real(), 10, 1f);
        EffectsManager.shakeOnly(p, 1.1f, 9);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.0f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.3f, 0.5f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.1f, 0.6f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.2f, 1.1f);
    }

    // ------------------------------------------------------------------ the flame
    private static void flame(ClientLevel level, Run c, RandomSource r, LivingEntity a, Vec3 o, Vec3 way, float k, int t) {
        Vec3 h = hands(a, o, way), rt = new Vec3(-way.z, 0, way.x);
        boolean near = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(h.add(way.scale(5))) < 28;
        if (t == FIRE) {
            BlockHitResult hit = level.clip(new ClipContext(h, h.add(way.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
            c.reach = hit.getType() == HitResult.Type.MISS ? REACH : Math.max(1.5, hit.getLocation().distanceTo(h));
            if (hit.getType() != HitResult.Type.MISS) GenosShotFx.scar(level, hit.getLocation(), Vec3.atLowerCornerOf(hit.getDirection().getNormal()), Mth.clamp(c.reach * SPREAD * 1.3, 1.2, 3.2), 6);
            GenosFx.bit(GenosFire.BURST, h.add(way.scale(0.5)), 0.8f * k, 2.8f * k, 0, 9, 1).vel(way.scale(0.2), 0, 0);
            GenosFx.bit(GenosFire.GLOW, h.add(way.scale(0.8)), 9f * k, 6f * k, 0, 9, 1);
            for (int i = 0; i < 3; i++) GenosFx.bit(GenosFire.RING, h.add(way.scale(0.5 + 2.2 * i)), (0.5f + 0.4f * i) * k, (3.4f + 2.0f * i) * k, 1.3f * i, 9, 0.9f - 0.15f * i).dir(way);
            GenosFx.bit(GenosFire.RING, o.add(0, 0.08, 0), 0.6f, 7f, 0, 10, 0.8f).dir(UP);
            Distortion.add(h.add(way), way, 1.0f, 7.0f, GojoFx.real(), 12, 1f);
            EffectsManager.groundFractureDark(level, o, 1.8, false);
            EffectsManager.shakeOnly(h, 1.3f, 10);
            GenosFx.dust(level, r, o, way.scale(-1), 22);
            GojoFx.sound(level, h, SoundEvents.GENERIC_EXPLODE, 1.2f, 0.7f);
            GojoFx.sound(level, h, SoundEvents.BLAZE_SHOOT, 1.0f, 0.55f);
            GojoFx.sound(level, h, SoundEvents.FIRECHARGE_USE, 1.2f, 0.6f);
            GojoFx.sound(level, h, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.6f, 1.2f);
        }
        // it opens at once and dies from his hands on
        float full = Mth.clamp((LAST + 1 - t) / 5f, 0.25f, 1);
        int n = Math.round(13 * full);
        for (int i = 0; i < n; i++) {
            double g = r.nextDouble() * Math.PI * 2, out = Math.sqrt(r.nextDouble()) * SPREAD * 0.62, fast = FAST * (0.80 + 0.40 * r.nextDouble());
            Vec3 v = way.add(rt.scale(Math.cos(g) * out)).add(0, Math.sin(g) * out + 0.02, 0).scale(fast);
            float life = (float) (c.reach / fast * (0.72 + 0.34 * r.nextDouble()));
            GenosFx.bit(GenosFire.FLAME, h.add(way.scale(0.1)), 0.34f, (float) (0.5 + life * fast * SPREAD * (1.15 + 0.5 * r.nextDouble())), i / (float) n, life, 1).vel(v, 0, -0.004f);
        }
        // tongues along it, longer than the rest
        for (int i = 0; i < 3; i++) {
            Vec3 out = way.add(rt.scale((r.nextDouble() - 0.5) * SPREAD * 1.7)).add(0, (r.nextDouble() - 0.42) * SPREAD * 1.7, 0).normalize();
            float from = (float) (c.reach * (0.40 + 0.35 * r.nextDouble())), len = (float) Math.min(c.reach + 1.5 - from, 3 + 3.5 * r.nextDouble());
            if (len > 1) GenosFx.bit(GenosFire.FLAME, h.add(out.scale(from)), len * 0.7f, len * 1.25f, r.nextFloat(), 6 + r.nextInt(3), 0.9f * full).dir(out).wide(0.30f + 0.015f * from).vel(out.scale(0.5), 0, 0);
        }
        // sparks carried off with it, tall thin lights round him, the light on the ground, what it tears up
        for (int i = 0; i < 10; i++) {
            double d = r.nextDouble() * c.reach, g = r.nextDouble() * Math.PI * 2, out = d * SPREAD * (0.7 + 0.5 * r.nextDouble()) + 0.2;
            GenosFx.bit(GenosFire.SPARK, h.add(way.scale(d)).add(rt.scale(Math.cos(g) * out)).add(0, Math.sin(g) * out, 0), 0.26f, 0.12f, r.nextFloat(), 8 + r.nextInt(8), 1).wide(0.07f).vel(way.scale(0.35 + 0.4 * r.nextDouble()).add(rt.scale(0.12 * Math.cos(g))).add(0, 0.10 + 0.1 * Math.sin(g), 0), 0.08f, 0.006f);
        }
        for (int i = 0; i < 3; i++) {
            double g = r.nextDouble() * Math.PI * 2, d = 0.9 + 1.5 * r.nextDouble();
            GenosFx.bit(GenosFire.SPARK, o.add(Math.cos(g) * d, 0.1 + 0.6 * r.nextDouble(), Math.sin(g) * d), 2.6f, 1.6f, r.nextFloat(), 7, 0.8f).wide(0.05f).vel(new Vec3(0, 0.24, 0), 0.05f, 0);
        }
        for (int i = 0; i < 3; i++) {
            double d = c.reach * (i + r.nextDouble()) / 3;
            GenosFx.bit(GenosFire.GLOW, ground(level, h.add(way.scale(d)), o.y).add(0, 0.06, 0), (float) (3 + d * 0.6), (float) (3 + d * 0.55), r.nextFloat(), 4, 0.55f * full).dir(UP);
        }
        if (t % 2 == 0) {
            double d = 1.5 + (c.reach - 2) * r.nextDouble();
            Vec3 g = ground(level, h.add(way.scale(d)).add(rt.scale((r.nextDouble() - 0.5) * d * SPREAD * 2)), o.y);
            GojoFx.stones(level, g, 9, 0.24);
            GenosFx.smoke(r, g.add(0, 0.4, 0), way.scale(0.12).add(0, 0.06, 0), 1.1f, 2, 26, 0.45f);
        }
        if (t % 3 == 0) GenosFx.dust(level, r, o, way.scale(-1), 4);
        if (t % 4 == 2) GenosFx.bit(GenosFire.RING, h.add(way.scale(0.4)), 0.5f * k, 2.6f * k, 0, 6, 0.6f).dir(way);
        if (t % 5 == 0) Distortion.add(h.add(way.scale(c.reach * 0.5)), way, 1.5f, 5.0f, GojoFx.real(), 9, 0.6f);
        if (near) EffectsManager.rumble(0.55f * full);
        if (t % 3 == 1) GojoFx.sound(level, h.add(way.scale(3)), SoundEvents.BLAZE_SHOOT, 0.55f, 0.6f + 0.25f * r.nextFloat());
        if (t % 4 == 0) GojoFx.sound(level, h.add(way.scale(5)), SoundEvents.FIRE_AMBIENT, 1.6f, 0.6f);
    }

    /** The ground below there. */
    private static Vec3 ground(ClientLevel level, Vec3 p, double or) {
        BlockHitResult hit = level.clip(new ClipContext(p.add(0, 0.6, 0), p.add(0, -7, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, Minecraft.getInstance().player));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? new Vec3(p.x, or, p.z) : hit.getLocation();
    }

    /** What it leaves: soot along the whole of it, wider and wider. */
    private static void burnt(ClientLevel level, Run c, Vec3 o, Vec3 way) {
        double d = 1.3;
        for (int i = 0; d < c.reach - 0.6 && i < 9; i++) {
            double wide = 0.95 + d * SPREAD * 0.85;
            Vec3 p = o.add(way.scale(d)).add(0, 1.2, 0), g = ground(level, p, -1e6);
            if (g.y > -1e5) GenosShotFx.scar(level, g, UP, wide, i * 0.8f);
            d += wide * 0.85;
        }
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run == null ? "" : " blaze t=" + run.t + GenosCam.debug();
    }
}
