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
import static dev.bgblades.combat.GenosBlazeSystem.LAST;
import static dev.bgblades.combat.GenosBlazeSystem.PUSH;
import static dev.bgblades.combat.GenosBlazeSystem.STOP;

/**
 * 0.229: the end of Genos' first ability as it is seen (combat/GenosBlazeSystem): both are where the server's track has them; the push of the thrusters (0.232: straight after the last punch), the blast out of
 * both open hands (a cone, yellow, its edge orange) and the ground it burns. 0.232: the arm that goes after it then (combat/GenosHurl): the same runs, what is seen of it: GenosHurlFx.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosBlazeFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** The flame: how far it reaches (blocks), how much wider it gets with every block (radius), how fast it runs. */
    private static final double REACH = 14.5, SPREAD = 0.29;
    static final class Run {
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

    static final Map<Integer, Run> ALL = new HashMap<>();

    private GenosBlazeFx() {}

    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    /** 0.232: the key of his second would send the arm after it now: from the blast on. */
    public static boolean canHurl(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c != null && !c.track.hurl() && c.t > FIRE && c.t < GenosBlazeSystem.ARM_TILL && Minecraft.getInstance().level.getEntity(c.target) instanceof LivingEntity v && v.isAlive();
    }

    /** How far both his hands are open (0.228: the right one alone: GenosShotFx.open). */
    public static float open(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || c.track.hurl()) return GenosFlyFx.open(e, partial); // (0.233)
        float t = c.t + partial, k = Mth.clamp(Math.min((t - STOP + 2) / 3.5f, (LAST + 14 - t) / 5f), 0, 1);
        return k * k * (3 - 2 * k);
    }

    static void start(ClientLevel level, int owner, int target, Track track) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Run run = new Run(owner, target, track);
        ALL.put(owner, run);
        LivingEntity v = level.getEntity(target) instanceof LivingEntity le ? le : null;
        if (mc.player == a || mc.player == v) AkazaFx.unlook();
        Vec3 f = track.way();
        if (track.hurl()) GenosHurlFx.film(run, a);
        else film(run, a);
        place(mc, run, a, v, 0);
        if (v != null && !track.hurl()) GenosRushFx.blow(level, a, v, a.position(), f, v.position().subtract(a.position()).horizontalDistance(), GojoFx.near(a), level.random);
    }

    static void end(int owner) {
        GenosFilm.stop(owner);
        GenosCam.stop(owner);
        ALL.remove(owner);
    }

    /** 0.230: the film (0.232): from beside the two of them as it flies; behind him as he gathers and is off; close on his hands; behind him again for the blast. */
    private static void film(Run c, LivingEntity a) {
        if (!GenosFilm.mine(a)) return;
        Track k = c.track;
        Vec3 w = k.way();
        final int q = GenosFilm.room(wide(k, w, 1, 12), close(k, w, 1, STOP + 2)) + 0.12 >= GenosFilm.room(wide(k, w, -1, 12), close(k, w, -1, STOP + 2)) ? 1 : -1;
        // (no room for the wide one: over his shoulder)
        boolean open = GenosFilm.room(wide(k, w, q, 4), wide(k, w, q, 14)) > 0.6;
        GenosFilm.start(a, FIRE + 23, new GenosFilm.Cut(0, 7, t -> open ? wide(k, w, q, t) : over(k, w, q, t)),
                new GenosFilm.Cut(PUSH - 11, 0, t -> behind(k, w, q, t)), new GenosFilm.Cut(STOP + 1, 0, t -> close(k, w, q, t)), new GenosFilm.Cut(FIRE - 0.7f, 0, t -> fire(k, w, q, t)));
    }

    static Vec3 right(Vec3 w) {
        return new Vec3(-w.z, 0, w.x);
    }

    static Vec3[] wide(Track k, Vec3 w, int side, float t) {
        Vec3 his = k.his(t), its = k.its(t), mid = his.lerp(its, 0.55).add(0, 1.0, 0);
        double apart = its.subtract(his).horizontalDistance();
        return new Vec3[]{his.add(w.scale(apart * 0.22)).add(right(w).scale(side * (3.0 + apart * 0.45))).add(0, 1.2 + apart * 0.07, 0), mid};
    }

    static Vec3[] over(Track k, Vec3 w, int side, float t) {
        return new Vec3[]{k.his(t).subtract(w.scale(3.2)).add(right(w).scale(side * 1.3)).add(0, 1.9, 0), k.his(t).lerp(k.its(t), 0.6).add(0, 1.0, 0)};
    }

    private static Vec3[] behind(Track k, Vec3 w, int side, float t) {
        Vec3 late = k.his(t < PUSH ? t : Math.max(PUSH, t - 1.6f));
        float u = Mth.clamp((t - PUSH + 11) / 11, 0, 1);
        return new Vec3[]{late.subtract(w.scale(3.4 - 0.7 * u)).add(right(w).scale(side * 1.35)).add(0, 1.0 - 0.3 * u, 0), k.his(t).add(w.scale(5)).add(0, 1.15, 0)};
    }

    private static Vec3[] close(Track k, Vec3 w, int side, float t) {
        float u = Mth.clamp((t - STOP) / (FIRE - STOP), 0, 1);
        return new Vec3[]{k.his(t).add(w.scale(1.55 - 0.2 * u)).add(right(w).scale(side * (2.5 - 0.6 * u))).add(0, 0.95, 0), k.his(t).add(w.scale(0.45)).add(0, 1.22, 0)};
    }

    private static Vec3[] fire(Track k, Vec3 w, int side, float t) {
        double u = 1 - Math.exp(-0.16 * Math.max(0, t - FIRE + 0.7));
        Vec3 o = k.his(FIRE);
        return new Vec3[]{o.subtract(w.scale(2.4 + 2.0 * u)).add(right(w).scale(side * (1.5 + 0.9 * u))).add(0, 1.35 + 0.9 * u, 0), o.add(w.scale(5.0)).add(0, 1.25, 0)};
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
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > run.track.len() + 6) {
                it.remove();
                continue;
            }
            LivingEntity v = mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            place(mc, run, a, v, t);
            if (run.track.hurl()) GenosHurlFx.play(mc.level, run, a, v, t);
            else play(mc.level, run, a, v, t);
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        int down = c.track.down();
        if (t <= c.track.len()) {
            Vec3 to = c.track.his(t);
            a.setPos(to.x, to.y, to.z);
            a.setDeltaMovement(Vec3.ZERO);
            a.fallDistance = 0;
            if (a == mc.player) {
                a.setOnGround(true);
                if (t > 0) tell(mc);
            } else face(a, c.track.hisYaw(Math.max(0, t - 1)), c.track.hisYaw(t));
        }
        if (v == null || !v.isAlive() && t < down) return;
        Vec3 to = c.track.its(t);
        if (v == mc.player) {
            if (t > down) return;
            v.hurtTime = 0;
            v.setPos(to.x, to.y, to.z);
            v.setDeltaMovement(Vec3.ZERO);
            v.setOnGround(true);
            v.fallDistance = 0;
            if (t > 0) tell(mc);
        } else if (t <= down + 4) { // (a few ticks more: what the server last said of it is behind)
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
            if (!mine && c.target != p.getId() || c.t >= (mine ? c.track.len() - 4 : c.track.down())) continue;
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
        Vec3 o = a.position(), way = c.track.way(), rt = right(way);
        float k = GojoFx.near(a);
        if (v != null && t > 7 && t < 14) GenosFx.dust(level, r, v.position(), way, 3);
        if (t > PUSH - 12 && t < PUSH) {
            // it gathers in both arms, behind him
            float u = (t - PUSH + 12) / 12f;
            for (int s = 0; s < 2; s++) {
                Vec3 e = GenosFx.elbow(a, s, o.add(0, 1, 0));
                GenosFx.bit(GenosFire.GLOW, e, (0.7f + 1.2f * u) * k, 0.5f * k, 0, 2.5f, 0.3f + 0.35f * u);
                GenosFx.sparks(r, e, way.scale(-1), 2 + (int) (4 * u), 0.22, 0.4, 0.10f);
            }
            if (t % 2 == 0) GenosFx.dust(level, r, o, way.scale(-1), 3);
            if (t == PUSH - 11) GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.4f, 1.2f);
            if (t == PUSH - 8) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.4f, 1.6f);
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
        if (t == FIRE) c.reach = blast(level, r, a, o, hands(a, o, way), way, k, false);
        if (t > FIRE + 1 && t < FIRE + 30) after(level, c, r, o, way, t - FIRE);
        if (t == FIRE + 3) burnt(level, c, o, way);
        if (t == DOWN && v != null) GenosFx.thrown(v.getId());
        if (t > FIRE + 6 && t < LAST + 16) for (int s = 0; s < 2; s++) if ((t + s) % 2 == 0) GenosFx.steam(r, GenosFx.fist(a, s, o.add(0, 1, 0)), UP.scale(0.05), 0.3f * k, 0, 18, 0.7f);
    }

    /** Between the two palms. */
    private static Vec3 hands(LivingEntity a, Vec3 o, Vec3 way) {
        Vec3 or = o.add(way.scale(0.95)).add(0, 1.15, 0);
        return GenosFx.fist(a, 0, or).lerp(GenosFx.fist(a, 1, or), 0.5).add(way.scale(0.18));
    }

    /** A band of light through these places, passed from tick 'from' to tick 'to'; it lasts 'last' ticks. */
    static void strip(Vec3[] p, Vec3 cam, float now, float from, float to, float last, float wide, int kind, float seed, float strength) {
        strip(p, cam, now, from, to, last, wide, kind, seed, strength, false);
    }

    /** pointed = it runs out into a point at both ends. */
    static void strip(Vec3[] p, Vec3 cam, float now, float from, float to, float last, float wide, int kind, float seed, float strength, boolean pointed) {
        Vec3 before = null;
        int n = p.length - 1;
        for (int i = 0; i <= n; i++) {
            Vec3 way = p[Math.min(i + 1, n)].subtract(p[Math.max(i - 1, 0)]), side = way.cross(p[i].subtract(cam)), half = side.lengthSqr() < 1e-8 ? before == null ? UP.scale(wide) : before : side.normalize().scale(wide);
            if (pointed) half = half.normalize().scale(wide * Math.sqrt(Math.max(1e-4, Math.sin(Math.PI * i / n))));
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
            if (c.track.hurl()) {
                if (mc.level != null && mc.level.getEntity(c.owner) instanceof LivingEntity a) GenosHurlFx.draw(c, a, cam, t, partial);
                continue;
            }
            if (t > FIRE - 0.6f && t < FIRE + 5 && mc.level != null && mc.level.getEntity(c.owner) instanceof LivingEntity a) {
                // where it comes out, for an instant
                Vec3 way = c.track.way(), h = hands(a, a.getPosition(partial), way);
                float k = GojoFx.near(a), s = Mth.clamp(Math.min((t - FIRE + 0.6f) / 0.6f, (FIRE + 5 - t) / 4), 0, 1);
                muzzle(h, way, k, s);
            }
        }
    }

    static void muzzle(Vec3 h, Vec3 way, float k, float s) {
        for (int i = 0; i < 2; i++) GenosFire.along(GenosFire.JET, h.subtract(way.scale(0.1)), way.scale(5.5 * (1 - 0.25f * i)), (2.4f - 0.9f * i) * k, 0.2f + 0.3f * i, 0, s, false);
        GenosFire.facing(GenosFire.GLOW, h, 4.0f * k, 0, 0, 0, s);
    }

    // ------------------------------------------------------------------ the blast
    /** 0.230 (the user's video): one blow, not a flame that lasts: a flash, rings of white-hot gas standing up and lying round him, the air driven off in shells, the whole cone at once, which burns out where it hangs: yellow, orange, red, black smoke. */
    /** Out of h (between his palms), any way; air = he is up there (0.233: GenosFlyFx): nothing of the ground round him. How far it gets. */
    static double blast(ClientLevel level, RandomSource r, LivingEntity a, Vec3 o, Vec3 h, Vec3 way, float k, boolean air) {
        Vec3 rt = new Vec3(-way.z, 0, way.x);
        rt = rt.lengthSqr() < 1e-5 ? new Vec3(1, 0, 0) : rt.normalize();
        Vec3 up = rt.cross(way);
        BlockHitResult hit = level.clip(new ClipContext(h, h.add(way.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        double reach = hit.getType() == HitResult.Type.MISS ? REACH : Math.max(1.5, hit.getLocation().distanceTo(h));
        if (!air && hit.getType() != HitResult.Type.MISS) GenosShotFx.scar(level, hit.getLocation(), Vec3.atLowerCornerOf(hit.getDirection().getNormal()), Mth.clamp(reach * SPREAD * 1.3, 1.2, 3.2), 3);
        double full = reach / REACH;
        GenosFx.bit(GenosFire.GLOW, h.add(way.scale(1.5)), 17f * k, 11f * k, 0, 9, 1);
        GenosFx.bit(GenosFire.GLOW, h.add(way.scale(reach * 0.55)), (float) (20 * full), (float) (15 * full), 1, 16, 0.8f);
        for (int i = 0; i < 3; i++) GenosFx.bit(GenosFire.DOME, h.add(way.scale(1.0 + 0.6 * i)), 1.5f, 8f + 3.5f * i, 1.4f * i, 9 + i, 0.9f - 0.2f * i);
        for (int i = 0; i < 3; i++) if (1.0 + 3.6 * i < reach) GenosFx.bit(GenosFire.ARC, air ? h.add(way.scale(1.0 + 3.6 * i)) : o.add(way.scale(1.0 + 3.6 * i)).add(0, 0.5, 0), 1.5f, 6.0f + 2.4f * i, 0.8f * i, 15 - i, 1 - 0.15f * i).dir(way);
        if (!air) GenosFx.bit(GenosFire.ARC, ground(level, o.add(way.scale(Math.min(3.2, reach * 0.5))), o.y).add(0, 0.09, 0), 3f, 13f, 0, 20, 0.95f).dir(UP);
        for (int i = 0; i < 78; i++) {
            // evenly through the cone: it gets there at once and stops
            double d = reach * Math.pow((i + r.nextDouble()) / 78, 0.62), g = r.nextDouble() * Math.PI * 2, out = Math.sqrt(r.nextDouble()) * SPREAD * 0.75, drag = 0.42;
            Vec3 v = way.add(rt.scale(Math.cos(g) * out)).add(up.scale(Math.sin(g) * out + 0.03)).scale(d * drag);
            GenosFx.bit(GenosFire.BLOOM, h, 0.6f, (float) (1.0 + d * SPREAD * (1.0 + 0.55 * r.nextDouble())), r.nextFloat() * 0.8f, 15 + r.nextInt(11) + (float) (3 * d / REACH), 1).vel(v, (float) drag, -0.0035f);
        }
        for (int i = 0; i < 10; i++) {
            Vec3 out = way.add(rt.scale((r.nextDouble() - 0.5) * SPREAD * 1.8)).add(up.scale((r.nextDouble() - 0.40) * SPREAD * 1.8)).normalize();
            GenosFx.bit(GenosFire.FLAME, h.add(out.scale(reach * 0.25)), (float) (reach * 0.45), (float) (reach * 0.70), 0.5f + r.nextFloat() * 2, 6 + r.nextInt(3), 0.9f).dir(out).wide(0.24f).vel(out.scale(0.5), 0.1f, 0);
        }
        GenosFx.sparks(r, h, way.scale(1.5), 70, 0.85, 0.45, 0.22f);
        if (!air) for (int i = 0; i < 16; i++) {
            double g = r.nextDouble() * Math.PI * 2, d = 0.9 + 2.5 * r.nextDouble();
            GenosFx.bit(GenosFire.SPARK, o.add(Math.cos(g) * d, 0.1 + 0.6 * r.nextDouble(), Math.sin(g) * d), 3.2f, 1.8f, r.nextFloat() * 2, 9, 0.9f).wide(0.06f).vel(new Vec3(0, 0.30, 0), 0.05f, 0);
        }
        // the ground torn up along both sides of it
        if (!air) for (int i = 0; i < 12; i++) {
            double d = 1.2 + (reach - 1.5) * i / 12;
            Vec3 g = ground(level, h.add(way.scale(d)).add(rt.scale((i % 2 == 0 ? 1 : -1) * (0.5 + d * SPREAD * 0.9))), o.y);
            GojoFx.stones(level, g, 10, 0.32);
            GenosFx.smoke(r, g.add(0, 0.4, 0), way.scale(0.10).add(0, 0.05, 0), 1.2f, 3 + i * 0.5f, 30, 0.5f);
        }
        if (!air) GenosFx.dust(level, r, o, way.scale(-1), 26);
        GenosFx.shimmer(h.add(way.scale(reach * 0.5)), 40);
        Distortion.add(h.add(way), way, 1.0f, 9.0f, GojoFx.real(), 12, 1f);
        Distortion.add(h.add(way.scale(reach * 0.5)), way, 1.5f, 8.0f, GojoFx.real(), 16, 0.8f);
        if (!air) EffectsManager.groundFractureDark(level, o.add(way.scale(1.2)), 2.4, false);
        EffectsManager.shakeOnly(h, 2.0f, 16);
        GojoFx.sound(level, h, SoundEvents.GENERIC_EXPLODE, 1.6f, 0.5f);
        GojoFx.sound(level, h.add(way.scale(5)), SoundEvents.GENERIC_EXPLODE, 1.3f, 0.75f);
        GojoFx.sound(level, h, SoundEvents.DRAGON_FIREBALL_EXPLODE, 1.0f, 0.8f);
        GojoFx.sound(level, h, SoundEvents.FIRECHARGE_USE, 1.4f, 0.5f);
        GojoFx.sound(level, h, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.7f, 0.7f);
        return reach;
    }

    /** What still glows and smokes over the burnt ground. */
    private static void after(ClientLevel level, Run c, RandomSource r, Vec3 o, Vec3 way, int past) {
        Vec3 rt = new Vec3(-way.z, 0, way.x);
        float full = 1 - past / 30f;
        for (int i = 0; i < (past < 14 ? 4 : 2); i++) {
            double d = 1.2 + (c.reach - 1.5) * r.nextDouble();
            Vec3 g = ground(level, o.add(way.scale(d)).add(rt.scale((r.nextDouble() - 0.5) * d * SPREAD * 1.8)).add(0, 1, 0), o.y);
            GenosFx.bit(GenosFire.SPARK, g.add(0, 0.1, 0), 0.20f, 0.08f, r.nextFloat(), 16 + r.nextInt(12), 1).wide(0.06f).vel(new Vec3((r.nextDouble() - 0.5) * 0.06, 0.07 + 0.07 * r.nextDouble(), (r.nextDouble() - 0.5) * 0.06), 0.03f, 0);
            if (i == 0 && past % 2 == 0) GenosFx.smoke(r, g.add(0, 0.3, 0), new Vec3(0, 0.05, 0), 1.1f, 0, 30, 0.45f * full + 0.1f);
        }
        if (past < 12) EffectsManager.rumble(0.35f * (1 - past / 12f));
        if (past % 6 == 2) GojoFx.sound(level, o.add(way.scale(5)), SoundEvents.FIRE_AMBIENT, 1.2f * full, 0.7f);
    }

    /** The ground below there. */
    static Vec3 ground(ClientLevel level, Vec3 p, double or) {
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
        return run == null ? "" : " blaze t=" + run.t + GenosCam.debug() + GenosFilm.debug();
    }
}
