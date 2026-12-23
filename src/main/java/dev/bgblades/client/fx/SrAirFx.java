package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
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
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrAirSystem.*;

/**
 * Seiran's ability 4 (G, 0.76) on the client, after the user's videos "Video Project 15" and "16": the spheres (their places
 * come from the server, SrOrbMsg; here they are carried on between two messages), the bubble and the drop of energy the heavy
 * ones leave him in, the fire his body burns with in the air, the stars on his fists, the white the air is torn into, the
 * walls of blue fire where a sphere meets the ground. Everything is drawn by SrFlame's shader (kinds 8-15).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrAirFx {
    private static final float[] LIGHT = {0.05f, 0.30f, 1f};
    private static final float[] LIGHT_RED = {1f, 0.06f, 0.05f};
    /** 0.79: how much bigger the red ones are. */
    private static final float ULT = 1.65f;
    /** 0.113: the snow crystal under him, from its middle to its tips. */
    private static final double FLAKE = 7.5;
    private static final Vec3 UP_ = new Vec3(0, 1, 0);

    private static final class Run {
        final int owner;
        final boolean air, ult;
        final Vec3 from;
        int t, landed = -1;

        Run(int owner, boolean air, boolean ult, Vec3 from) {
            this.owner = owner;
            this.air = air;
            this.ult = ult;
            this.from = from;
        }
    }

    private static final class Ball {
        final boolean big, hot, red;
        final float seed;
        final Vec3 start;
        Vec3 was, pos, vel;
        int age, quiet;

        Ball(boolean big, boolean red, float seed, Vec3 pos, Vec3 vel) {
            this.big = big;
            this.red = red;
            this.seed = seed;
            this.hot = SrFlame.hot;
            this.start = this.was = this.pos = pos;
            this.vel = vel;
        }

        float grow() {
            return red ? ULT : 1f;
        }
    }

    /** A piece of SrFlame with a life of its own. dir: where it stands / points / (WAKE) ends; owner >= 0: it goes with him. */
    record Piece(int kind, Vec3 pos, Vec3 dir, float s0, float s1, float seed, float born, float life, float alpha, int owner, boolean hot, boolean red) {}

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static final Map<Integer, Ball> BALLS = new HashMap<>();
    static final List<Piece> PIECES = new ArrayList<>();
    /** The strokes of white. */
    private static final List<Arc> GALES = new ArrayList<>();

    /** Whom a sphere has just struck: not red for it (ticks left). */
    private static final Map<Integer, Integer> HIT = new HashMap<>();

    private SrAirFx() {}

    static boolean busy(int id) {
        return RUNS.containsKey(id);
    }

    /** He is throwing: the view goes over his shoulder (ShoulderCam). */
    public static boolean aiming(Entity e) {
        Run c = RUNS.get(e.getId());
        return c != null && (c.air ? c.landed < 0 : c.t < last(c) + 10);
    }

    /** When the last one from the ground leaves. */
    private static int last(Run c) {
        int[] b = shots(false, c.ult);
        return b[b.length - 1];
    }

    static boolean ult(int owner) {
        Run c = RUNS.get(owner);
        return c != null && c.ult;
    }

    static void start(ClientLevel level, int owner, boolean air, boolean ult) {
        if (level.getEntity(owner) instanceof LivingEntity a) {
            RUNS.put(owner, new Run(owner, air, ult, a.position()));
            SrFlakeFx.open(owner, air ? under(level, a) : a.position(), SeiranFx.fwd(a), FLAKE, SrFlakeFx.REAL);
        }
    }

    /** 0.113: the crystal opens on the ground he jumped off (where he is, when there is none near). */
    private static Vec3 under(ClientLevel level, LivingEntity a) {
        var hit = level.clip(new ClipContext(a.position().add(0, 0.2, 0), a.position().add(0, -8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        return hit.getType() == HitResult.Type.MISS ? a.position() : hit.getLocation();
    }

    static void end(int owner) {
        if (RUNS.remove(owner) != null) SrFlakeFx.close(owner, 12);
    }

    static void landed(int owner) {
        Run c = RUNS.get(owner);
        Minecraft mc = Minecraft.getInstance();
        if (c == null || c.landed >= 0 || mc.level == null || !(mc.level.getEntity(owner) instanceof LivingEntity a)) return;
        c.landed = c.t;
        SeiranFx.heat(owner);
        ClientLevel level = mc.level;
        RandomSource r = level.random;
        ground(level, a.position(), UP_, 18);
        DustFx.step(level, a, SeiranFx.fwd(a), 9);
        piece(SrFlame.HOOP, a.position().add(0, 0.06, 0), UP_, 1.2f, 4.2f, r, 0, 7, 0.9f, -1);
        SrFlame.tufts(r, a.position().add(0, 0.4, 0), UP_, 6, 0.6f);
        EffectsManager.shakeOnly(a.position(), 0.5f, 6);
        SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8f, 0.7f);
    }

    // ================================================================== the spheres (SrOrbMsg)
    public static void onOrb(int owner, int id, int what, Vec3 pos, Vec3 dir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        SeiranFx.heat(owner);
        Ball b = BALLS.get(id);
        // (0.79: everything a red one throws about is red)
        SrFlame.red = b != null ? b.red : what >= 64 && what < 256;
        orb(mc, owner, id, what, pos, dir);
        SrFlame.red = false;
    }

    private static void orb(Minecraft mc, int owner, int id, int what, Vec3 pos, Vec3 dir) {
        RandomSource r = mc.level.random;
        if (what >= 0 && what < 256) {
            boolean red = what >= 64, big = (what & 63) < 32;
            BALLS.put(id, new Ball(big, red, r.nextFloat(), pos, dir));
            if (mc.level.getEntity(owner) instanceof LivingEntity e) leave(mc.level, e, big, what & 31, pos, dir.normalize());
            return;
        }
        Ball b = BALLS.get(id);
        if (b == null) return;
        b.quiet = 0;
        if (what == -1) {
            // the messages come a little early or late: drawn in, not jumped to
            Vec3 off = pos.subtract(b.pos);
            b.pos = off.lengthSqr() > 9 ? pos : b.pos.add(off.scale(0.35));
            b.vel = dir;
            return;
        }
        BALLS.remove(id);
        Vec3 fly = b.vel.lengthSqr() < 1e-6 ? UP_ : b.vel.normalize();
        if (what == -3) {
            // the end of its reach: it comes apart in the air
            SrFlame.tufts(r, b.pos, fly, b.big ? 9 : 5, (b.big ? 0.8f : 0.5f) * b.grow());
            piece(SrFlame.HOOP, b.pos, null, 0.6f, (b.big ? 2.4f : 1.5f) * b.grow(), r, 0, 6, 0.8f, -1);
        } else if (what == -2) burst(mc.level, b, pos, dir);
        else struck(mc.level, b, pos, fly, mc.level.getEntity(what - 256));
    }

    /** A fist: the star on it, splashes of fire round the way it goes, the air torn. */
    private static void leave(ClientLevel level, LivingEntity a, boolean big, int i, Vec3 p, Vec3 f) {
        RandomSource r = level.random;
        Vec3 side = f.cross(Math.abs(f.y) > 0.95 ? new Vec3(1, 0, 0) : UP_).normalize(), up = side.cross(f).normalize();
        Vec3 heart = a.position().add(0, 1.05, 0);
        boolean own = own(a);
        if (big) {
            // the tongue of fire that comes through from behind him, the bubble left round him
            if (!own) {
                for (int n = 0; n < 4; n++) {
                    Vec3 o = side.scale(r.nextGaussian() * 0.28).add(up.scale(0.1 + r.nextGaussian() * 0.30));
                    Vec3 tail = heart.add(o).subtract(f.scale(2.6 + r.nextDouble() * 0.9));
                    piece(SrFlame.WAKE, tail, heart.add(o.scale(0.4)).add(f.scale(0.5)), 0.95f, 1.15f, r, 0.2f * n, 4.2f, 0.95f, -1);
                }
                // (the bubble is his own fire, not theirs)
                boolean was = SrFlame.red;
                SrFlame.red = false;
                piece(SrFlame.SHELL, heart, null, 2.5f, 3.3f, r, 0.6f, 8.5f, 0.95f, a.getId());
                piece(SrFlame.SHELL, heart, null, 1.9f, 2.9f, r, 1.2f, 7f, 0.8f, a.getId());
                SrFlame.red = was;
            }
            gale(p.add(f.scale(0.9)), side, up, 1.05f, 1.5f, r, 2.1f, 0.22f, 0.4f, 9);
            gale(p.add(f.scale(1.7)), up, side, 1.35f, 2.1f, r, 1.8f, 0.20f, 1.2f, 10);
            card(p.add(f.scale(0.2)), 2.4f, 3.4f, GLOW, 0f, 5f, 0.55f, light(), 0, 0, true);
            Vec3 behind = new Vec3(-f.x, 0.3, -f.z);
            ground(level, a.position(), behind, 14);
            DustFx.burst(level, a.position().add(0, 0.1, 0), behind, SeiranFx.groundAt(level, a.position()), 5);
            EffectsManager.shakeOnly(a.position(), i == shots(false, SrFlame.red).length - 1 ? 0.95f : 0.6f, 6);
            SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.9f, 0.8f);
            SeiranFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 0.7f, 1.2f);
            SeiranFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_1, 0.45f, 1.35f);
            return;
        }
        star(p, 0.75f, 1.35f, STAR, 2.8f, r);
        card(p, 1.6f, 2.4f, GLOW, 0f, 3.5f, 0.6f, light(), 0, 0, true);
        // a ring of splashes, thrown outwards and on
        int n = own ? 4 : 7;
        for (int q = 0; q < n; q++) {
            double g = Math.PI * 2 * (q + r.nextDouble() * 0.7) / n;
            Vec3 o = side.scale(Math.cos(g)).add(up.scale(Math.sin(g)));
            piece(SrFlame.JET, p.add(o.scale(0.22)), o.add(f.scale(0.25 + 0.5 * r.nextDouble())).normalize(), 0.75f, 1.05f + 0.4f * r.nextFloat(), r, 0.2f, 4.2f, 1f, -1);
        }
        darts(r, p, f, 4, 1.4);
        if (i % 2 == 0) gale(p.add(f.scale(0.5)), side, up, 0.75f, 1.25f, r, 2.3f, 0.2f, 0.3f, 7);
        EffectsManager.shakeOnly(a.position(), 0.35f, 4);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.7f, 1.15f + 0.1f * r.nextFloat());
        SeiranFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 0.45f, 1.5f + 0.2f * r.nextFloat());
    }

    /** On a body: the blinding star with its spikes, the air behind it thrown off grey, white rings. */
    private static void struck(ClientLevel level, Ball b, Vec3 p, Vec3 f, Entity v) {
        RandomSource r = level.random;
        float k = (b.big ? 1.35f : 0.85f) * (b.red ? 1.35f : 1f);
        star(p, 1.0f * k, 1.55f * k, b.big ? NOVA : STAR, 4.2f, r);
        card(p, 2.6f * k, 3.6f * k, GLOW, 0f, 6f, 0.6f, light(), 0, 0, true);
        SrFlame.tufts(r, p, f, b.big ? 4 : 2, 0.6f);
        if (v != null) HIT.put(v.getId(), 14);
        Vec3 side = f.cross(Math.abs(f.y) > 0.95 ? new Vec3(1, 0, 0) : UP_).normalize(), up = side.cross(f).normalize();
        int n = b.big ? 5 : 3;
        for (int i = 0; i < n; i++) {
            double g = Math.PI * 2 * (i + r.nextDouble()) / n;
            Vec3 o = side.scale(Math.cos(g)).add(up.scale(Math.sin(g)));
            piece(SrFlame.JET, p, o.add(f.scale(0.55)).normalize(), 0.8f * k, 1.25f * k, r, 0.2f, 3.6f, 1f, -1);
        }
        darts(r, p, f, b.big ? 16 : 7, 1.5);
        if (b.big) {
            gale(p.add(f.scale(0.2)), side, up, 1.0f, 1.8f, r, 2.6f, 0.24f, 1.5f, 10);
            gale(p.add(f.scale(0.7)), up, f, 1.2f, 1.9f, r, -2.2f, 0.22f, 2.0f, 11);
            DustFx.burst(level, p.add(f.scale(0.5)), f, SeiranFx.groundAt(level, v == null ? p : v.position()), 4);
        }
        EffectsManager.shake(p, b.big ? 0.85f : 0.45f, b.big ? 7 : 4);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, b.big ? 0.85f : 1.2f);
        SeiranFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, b.big ? 0.6f : 0.3f, b.big ? 1.3f : 1.7f);
        SeiranFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.6f, 1.2f);
    }

    /** On the ground or on a wall: a flash, then a wall of blue fire that stands there and burns down, black earth at its foot. */
    private static void burst(ClientLevel level, Ball b, Vec3 p, Vec3 n) {
        RandomSource r = level.random;
        float k = (b.big ? 1.3f : 1f) * (b.red ? 1.4f : 1f);
        Vec3 c = p.add(n.scale(0.35)), foot = p.add(n.scale(0.02));
        star(c, 1.0f * k, 1.9f * k, STAR_B, 3.6f, r);
        card(c, 3.0f * k, 4.2f * k, GLOW, 0f, 7f, 0.65f, b.red ? LIGHT_RED : new float[]{0.04f, 0.35f, 0.8f}, 0, 0, true);
        if (n.y > 0.5) {
            // the fire of the sphere before, if it is still there, makes room
            PIECES.removeIf(x -> x.kind == SrFlame.COLUMN && x.pos.distanceToSqr(foot) < 0.55 && now() - x.born > 2);
            piece(SrFlame.COLUMN, foot, UP_, 2.3f * k, 2.3f * k, r, 0.2f, 17 + r.nextInt(4), 1f, -1);
            piece(SrFlame.HOOP, foot.add(0, 0.05, 0), UP_, 1.0f, 2.8f * k, r, 0.2f, 6, 0.8f, -1);
        }
        for (int i = 0; i < 5; i++) {
            Vec3 o = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).scale(0.55);
            o = o.subtract(n.scale(Math.min(0, o.dot(n)) * 1.6)).add(n.scale(0.7)).normalize();
            piece(SrFlame.JET, foot, o, 1.0f * k, 1.7f * k, r, 0.3f + 0.3f * i, 5.5f, 1f, -1);
        }
        SrFlame.tufts(r, c, n, b.big ? 9 : 5, 0.6f * k);
        darts(r, c, n, 7, 1.3);
        ground(level, foot, n, b.big ? 26 : 14);
        EffectsManager.shake(p, b.big ? 0.7f : 0.45f, 5);
        SeiranFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, b.big ? 0.7f : 0.45f, 1.25f + 0.2f * r.nextFloat());
        SeiranFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 0.6f, 0.9f);
    }

    private static float[] light() {
        return SrFlame.red ? LIGHT_RED : LIGHT;
    }

    /** The star of a blow (a Card is always blue). */
    private static void star(Vec3 p, float s0, float s1, net.minecraft.resources.ResourceLocation tex, float life, RandomSource r) {
        if (SrFlame.red) piece(SrFlame.STAR, p, null, s0 * 1.75f, s1 * 1.75f, r, 0, life, 1f, -1);
        else card(p, s0, s1, tex, 0f, life, 1f, PLAIN, r.nextFloat() * 360, 0, false);
    }

    // ================================================================== every tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            RUNS.clear();
            BALLS.clear();
            PIECES.clear();
            GALES.clear();
            return;
        }
        RandomSource r = mc.level.random;
        HIT.replaceAll((id, n) -> n - 1);
        HIT.values().removeIf(n -> n <= 0);
        for (Iterator<Ball> it = BALLS.values().iterator(); it.hasNext(); ) {
            Ball b = it.next();
            SrFlame.hot = b.hot;
            SrFlame.red = b.red;
            float g = b.grow();
            b.was = b.pos;
            b.pos = b.pos.add(b.vel);
            b.age++;
            // (nothing heard of it for a while: the one who threw it is out of sight)
            if (++b.quiet > 12 || b.age > 40) {
                SrFlame.red = false;
                it.remove();
                continue;
            }
            Vec3 f = b.vel.normalize();
            if (b.age > 1 && (b.age + (int) (b.seed * 7)) % (b.big ? 2 : 3) == 0)
                piece(SrFlame.RING, b.was.add(SeiranFx.sph(r, 0.12)), null, (b.big ? 1.1f : 0.75f) * g, (b.big ? 1.9f : 1.25f) * g, r, 0, 8 + r.nextInt(4), 1f, -1);
            for (int i = 0; i < (b.big ? 3 : 2); i++) SeiranFx.fleck(r, b.was.subtract(f.scale(0.6 * r.nextDouble())).add(SeiranFx.sph(r, (b.big ? 0.55 : 0.35) * g)));
            if (b.age % 2 == 0) SrFlame.tuft(b.was.subtract(f.scale(0.4)), f.scale(0.12), (b.big ? 0.65f : 0.42f) * g, 0, 6, r);
            SrFlame.red = false;
        }
        for (Iterator<Run> it = RUNS.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            int t = ++c.t;
            SeiranFx.heat(c.owner);
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive() || t > AIR_MAX + LATER + 20) {
                it.remove();
                SrFlakeFx.close(c.owner, 12);
                continue;
            }
            if (a == mc.player) hold(c, a, t);
            if (c.air) inAir(mc.level, c, a, t, r);
            else onGround(mc.level, c, a, t, r);
        }
    }

    /** His feet held: on the ground where they are, up there on nothing. */
    private static void hold(Run c, LivingEntity a, int t) {
        Vec3 v = a.getDeltaMovement();
        if (!c.air) a.setDeltaMovement(0, Math.min(0, v.y), 0);
        else if (c.landed < 0 && t <= drop(c.ult)) a.setDeltaMovement(0, 0, 0);
        else if (t == drop(c.ult) + 1) a.setDeltaMovement(0, -0.95, 0);
        else a.setDeltaMovement(0, v.y, 0);
        a.fallDistance = 0;
        // while the camera is not the player vanilla no longer sends his position
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
    }

    /** Every frame: his body is turned where he looks. */
    static void face(ClientLevel level) {
        for (int id : HIT.keySet()) if (level.getEntity(id) instanceof LivingEntity v) v.hurtTime = 0;
        for (Run c : RUNS.values()) if (level.getEntity(c.owner) instanceof LivingEntity a) {
            if (a == Minecraft.getInstance().player) {
                a.setYHeadRot(a.getYRot());
                a.yHeadRotO = a.yRotO;
            }
            a.setYBodyRot(a.getYHeadRot());
            a.yBodyRotO = a.yHeadRotO;
        }
    }

    private static void onGround(ClientLevel level, Run c, LivingEntity a, int t, RandomSource r) {
        Vec3 p = a.position(), f = SeiranFx.fwd(a), side = new Vec3(-f.z, 0, f.x), heart = p.add(0, 1.05, 0);
        if (t == 1) {
            // it bursts round him: fire turning about him, white strokes everywhere, light on the ground
            for (int i = 0; i < 3; i++) {
                Vec3 x = side.scale(i == 1 ? -1 : 1).add(0, 0.25 * (i - 1), 0);
ARCS.add(new Arc(p.add(0, 0.7 + 0.35 * i, 0), x.normalize(), f.add(0, 0.2 - 0.2 * i, 0).normalize(), 1.25f + 0.2f * i, 1.75f + 0.3f * i, 2.2f * i, i == 1 ? -4.6f : 4.6f, 0.62f,
                        0.7f, i % 2 == 0 ? SLASH : SLASH_B, PLAIN, 1f, now() + 0.35f * i, 6f, false));
            }
            for (int i = 0; i < 9; i++) {
                double g = r.nextDouble() * Math.PI * 2;
                Vec3 x = new Vec3(Math.cos(g), 0.5 * r.nextGaussian(), Math.sin(g)).normalize(), y = x.cross(new Vec3(r.nextGaussian() * 0.5, 0.35, r.nextGaussian() * 0.5));
                gale(heart.add(x.scale(0.35)).add(0, 0.2 * r.nextGaussian(), 0), x, y, 1.2f + 0.9f * r.nextFloat(), 1.9f + 1.1f * r.nextFloat(), r,
                        (r.nextBoolean() ? 1 : -1) * (1.5f + r.nextFloat()), 0.26f, 0.4f + 0.28f * i, 8);
            }
            piece(SrFlame.HOOP, p.add(0, 0.05, 0), UP_, 1.5f, 5.0f, r, 0, 9, 1f, -1);
            card(heart, 4.0f, 6.0f, GLOW, 0f, 9f, 0.6f, LIGHT, 0, 0, true);
            card(p.add(0, 0.2, 0), 3.0f, 5.0f, GLOW, 0f, 12f, 0.5f, new float[]{0.15f, 0.5f, 0.8f}, 0, 0, true);
            darts(r, heart, UP_, 22, 2.6);
            SrFlame.tufts(r, heart, UP_, 6, 0.8f);
            ground(level, p, UP_, 26);
            blow(level, a, 0.7f, 0.8f, true);
            SeiranFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 0.9f, 0.7f);
        }
        // light streaming up off the ground while he gathers
        if (t >= 3 && t <= 8) {
            for (int i = 0; i < 2; i++) {
                double g = r.nextDouble() * Math.PI * 2, q = 0.35 + 0.5 * r.nextDouble();
                SrFlame.tuft(p.add(Math.cos(g) * q, 0.3 + r.nextDouble() * 0.8, Math.sin(g) * q), new Vec3(0, 0.16 + 0.1 * r.nextDouble(), 0), 0.45f, 0, 9, r);
            }
            for (int i = 0; i < 4; i++) SeiranFx.fleck(r, p.add(SeiranFx.sph(r, 1.3)).add(0, 1.0, 0));
        }
        // sparks at his fists, all along
        if (t >= 5 && t <= last(c) + 12 && !own(a)) for (int i = 1; i <= 3; i += 2) {
            Vec3 h = SeiranFx.limb(a, i, 1f);
            SrFlame.red = c.ult; // (what he is about to throw)
            SeiranFx.fleck(r, h.add(SeiranFx.sph(r, 0.22)));
            if (t % (c.ult ? 2 : 3) == 0) SrFlame.tuft(h, new Vec3(0, 0.03, 0), c.ult ? 0.5f : 0.3f, 0, 5, r);
            SrFlame.red = false;
        }
        if (t > 6 && t < last(c) + 8 && t % 2 == 0) DustFx.step(level, a, f.scale(-1), 2);
    }

    private static void inAir(ClientLevel level, Run c, LivingEntity a, int t, RandomSource r) {
        Vec3 p = a.position(), f = SeiranFx.fwd(a), heart = p.add(0, 1.0, 0);
        if (t == 1) {
            card(heart, 1.4f, 2.6f, STAR, 0f, 4f, 1f, PLAIN, 20, 0, false);
            card(heart, 3.5f, 5.5f, GLOW, 0f, 7f, 0.6f, LIGHT, 0, 0, true);
            piece(SrFlame.HOOP, heart, null, 1.0f, 3.4f, r, 0.5f, 7, 1f, -1);
            darts(r, heart, UP_, 18, 2.6);
            blow(level, a, 0.5f, 1.2f, false);
        }
        if (t == UP + 1) {
            // gone: what he burnt with is left behind, and a streak of it up to where he is
            Vec3 from = c.from.add(0, 0.9, 0), d = heart.subtract(from);
            SrFlame.tufts(r, from, UP_, 14, 1.0f);
            for (int i = 0; i < 12; i++)
                SrFlame.tuft(from.add(d.scale(r.nextDouble())).add(SeiranFx.sph(r, 0.35)), new Vec3(0, 0.05, 0), 0.55f + 0.5f * r.nextFloat(), 0.5f * r.nextFloat(), 8 + r.nextInt(9), r);
            piece(SrFlame.WAKE, from, heart.add(0, -0.2, 0), 0.9f, 0.4f, r, 0, 6f, 1f, -1);
            piece(SrFlame.HOOP, c.from.add(0, 0.06, 0), UP_, 0.9f, 3.2f, r, 0, 8, 0.9f, -1);
            piece(SrFlame.HOOP, heart, null, 0.8f, 2.6f, r, 0, 6, 0.9f, -1);
            for (int i = 0; i < 4; i++) gale(heart, new Vec3(r.nextGaussian(), 0.4, r.nextGaussian()), new Vec3(r.nextGaussian(), 0.6, r.nextGaussian()), 1.0f, 1.7f, r, 1.9f, 0.2f, 0.3f * i, 7);
            ground(level, c.from, UP_, 14);
            SeiranFx.sound(level, heart, SoundEvents.ENDERMAN_TELEPORT, 0.5f, 1.5f);
            SeiranFx.sound(level, heart, SoundEvents.TRIDENT_RIPTIDE_1, 0.6f, 1.4f);
        }
        // puffs of it left hanging under him
        if (t > UP && c.landed < 0 && t % 2 == 0) SrFlame.tuft(p.add(SeiranFx.sph(r, 0.35)).add(0, 0.1, 0), new Vec3(0, -0.02, 0).subtract(f.scale(0.02)), 0.45f, 0, 8, r);
        if (t > drop(c.ult) && c.landed < 0) for (int i = 0; i < 2; i++) SrFlame.tuft(p.add(SeiranFx.sph(r, 0.4)).add(0, 1.2, 0), new Vec3(0, 0.1, 0), 0.5f, 0, 6, r);
    }

    // ================================================================== the pieces
    private static boolean own(Entity a) {
        Minecraft mc = Minecraft.getInstance();
        return a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson();
    }

    static void piece(int kind, Vec3 p, Vec3 dir, float s0, float s1, RandomSource r, float delay, float life, float alpha, int owner) {
        if (PIECES.size() < 320) PIECES.add(new Piece(kind, p, dir, s0, s1, r.nextFloat(), now() + delay, life, alpha, owner, SrFlame.hot, SrFlame.red));
    }

    private static void gale(Vec3 c, Vec3 x, Vec3 y, float r0, float r1, RandomSource r, float sweep, float width, float delay, float life) {
        Vec3 ax = x.normalize(), ay = y.subtract(ax.scale(y.dot(ax)));
        ay = ay.lengthSqr() < 1e-4 ? ax.cross(new Vec3(0.1, 1, 0.2)).normalize() : ay.normalize();
        GALES.add(new Arc(c, ax, ay, r0, r1, r.nextFloat() * 6.28f, sweep, width, 0.3f, GUST, GREY, 1f, now() + delay, life, false));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (RUNS.isEmpty() && BALLS.isEmpty() && PIECES.isEmpty() && GALES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || SrPunishFx.owns() || !SrFlame.ready()) return;
        float partial = event.getPartialTick(), time = now() + partial;
        Vec3 cam = event.getCamera().getPosition();
        PIECES.removeIf(x -> time - x.born > x.life || x.born - time > 40);
        GALES.removeIf(a -> time - a.born() > a.life() || a.born() - time > 40);
        resync();
        SrFlame.begin(event.getPoseStack().last());
        // the walls of fire first, the farthest before the nearest
        PIECES.sort(java.util.Comparator.comparingDouble(x -> (x.kind == SrFlame.COLUMN ? -1e6 : 0) - x.pos.distanceToSqr(cam)));
        for (Piece x : PIECES) if (x.kind != SrFlame.SHELL) draw(mc, cam, x, time, partial);
        SrFlame.lit = SrFlame.redLit = false;
        for (Arc a : GALES) {
            float age = time - a.born(), k = age / a.life();
            if (age < 0) continue;
            float head = Mth.clamp(age / 2f, 0f, 1f);
            SrFlame.arc(cam, a, k, k, 1f - (1f - head) * (1f - head), 1f, 0f, SrFlame.GALE, 0.85f);
        }
        for (Run c : RUNS.values()) if (c.air && mc.level.getEntity(c.owner) instanceof LivingEntity a && !own(a)) aura(cam, a, c, partial);
        for (Ball b : BALLS.values()) ball(cam, b, partial);
        SrFlame.redLit = false;
        for (Piece x : PIECES) if (x.kind == SrFlame.SHELL) draw(mc, cam, x, time, partial);
        SrFlame.end(time);
        resync();
    }

    private static void draw(Minecraft mc, Vec3 cam, Piece x, float time, float partial) {
        float age = time - x.born, k = age / x.life;
        if (age < 0) return;
        float g = 1f - (1f - Math.min(1f, k * 1.8f)) * (1f - Math.min(1f, k * 1.8f)), size = x.s0 + (x.s1 - x.s0) * g;
        // nothing that covers the eye
        float al = x.alpha * (float) Mth.clamp((x.pos.distanceTo(cam) - size * 0.4) / 1.2, 0, 1);
        if (al < 0.02f) return;
        SrFlame.lit = x.hot;
        SrFlame.redLit = x.red;
        switch (x.kind) {
            case SrFlame.COLUMN -> {
                // two sheets, one behind the other: it has some depth, and stands upright whoever looks
                Vec3 q = x.pos.subtract(cam), side = new Vec3(-q.z, 0, q.x);
                side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
                Vec3 back = side.cross(UP_).normalize().scale(0.28);
                if (back.dot(q) < 0) back = back.scale(-1);
                SrFlame.flat(q.add(back).add(0, size * 0.46, 0), side.scale(size * 0.40), UP_.scale(size * 0.46), (x.seed + 0.37f) % 1f, k, x.kind, al);
                SrFlame.flat(q.add(0, size * 0.40, 0), side.scale(size * 0.5), UP_.scale(size * 0.40), x.seed, k, x.kind, al);
            }
            case SrFlame.JET -> SrFlame.jet(cam, x.pos.add(x.dir.scale(size * 0.3 * Math.max(0, k - 0.3))), x.dir, size, size * 0.75f, k, x.kind, x.seed, al);
            case SrFlame.WAKE -> {
                // a stroke from pos to dir, its tail drawn after it
                Vec3 d = x.dir.subtract(x.pos);
                SrFlame.beam(cam, x.pos.add(d.scale(0.75 * k * k)), x.dir, size * (1f - 0.5f * k), 0.2f, x.kind, x.seed, al * (1f - k * k));
            }
            case SrFlame.SHELL -> {
                Vec3 p = mc.level.getEntity(x.owner) instanceof LivingEntity a ? a.getPosition(partial).add(0, 1.05, 0) : x.pos;
                SrFlame.sprite(cam, p, size, x.seed * 6.28f, k, x.kind, al, 1.6f);
            }
            default -> {
                if (x.dir != null) {
                    Vec3 ux = new Vec3(Math.cos(x.seed * 6.28), 0, Math.sin(x.seed * 6.28)).scale(size * 0.5);
                    SrFlame.flat(x.pos.subtract(cam), ux, new Vec3(-ux.z, 0, ux.x), x.seed, k, x.kind, al);
                } else SrFlame.sprite(cam, x.pos, size, x.seed * 6.28f, k, x.kind, al, 0.1f);
            }
        }
    }

    /** A sphere: its wake, (a heavy one) the drop of glass it is wrapped in, itself with its eye in front. */
    private static void ball(Vec3 cam, Ball b, float partial) {
        Vec3 p = b.was.lerp(b.pos, partial), f = b.vel.normalize(), q = p.subtract(cam), view = q.normalize();
        float age = b.age + partial, g = b.grow(), size = (b.big ? 1.75f : 1.5f) * g * Mth.clamp(0.55f + age * 0.25f, 0f, 1f);
        float al = (float) Mth.clamp((q.length() - 0.8 * g) / 1.4, 0, 1);
        if (al < 0.02f) return;
        SrFlame.lit = b.hot;
        SrFlame.redLit = b.red;
        // seen along its way a stroke has no length: it fades into the ball
        float along = (float) Math.abs(view.dot(f)), side = Mth.clamp((1f - along) * 6f, 0f, 1f);
        double run = Math.min(p.distanceTo(b.start) + 0.3, (b.big ? 2.6 : 1.45) * g);
        SrFlame.beam(cam, p.subtract(f.scale(run)), p.add(f.scale(size * 0.12)), size * 0.95f, 0.1f, SrFlame.WAKE, b.seed, al * side);
        if (b.big) {
            double back = Math.min(p.distanceTo(b.start) + 1.1, 2.9 * g);
            SrFlame.beam(cam, p.subtract(f.scale(back)), p.add(f.scale(0.85 * g)), 1.9f * g, 0f, SrFlame.DROP, b.seed, al * side * 0.92f);
        }
        SrFlame.ball(cam, p, f, size, b.seed, al);
    }

    /** Fire on every limb and on the trunk: most of it behind him, a thinner veil in front. */
    private static void aura(Vec3 cam, LivingEntity a, Run c, float partial) {
        float on = Mth.clamp((c.t + partial) / 2f, 0f, 1f) * (c.landed < 0 ? 1f : Mth.clamp(1f - (c.t - c.landed + partial) / 12f, 0f, 1f));
        if (on <= 0) return;
        SrFlame.lit = SeiranFx.hot(a.getId());
        Vec3[] j = new Vec3[10];
        for (int i = 0; i < 10; i++) j[i] = SeiranFx.limb(a, i, partial);
        Vec3 hip = a.getPosition(partial).add(0, 0.75, 0), neck = j[8].add(j[9]).scale(0.5);
        Vec3[][] parts = {{hip, neck}, {neck, neck.add(0, 0.5, 0)}, {j[8], j[0]}, {j[0], j[1]}, {j[9], j[2]}, {j[2], j[3]}, {hip, j[4]}, {j[4], j[5]}, {hip, j[6]}, {j[6], j[7]}};
        for (int i = 0; i < parts.length; i++) {
            Vec3 m = parts[i][0].add(parts[i][1]).scale(0.5);
            if (m.distanceToSqr(hip) > 9) continue;
            Vec3 view = m.subtract(cam).normalize(), right = view.cross(UP_).normalize(), up = right.cross(view).normalize();
            double w = i < 2 ? 0.72 : 0.50, h = w * 1.15 + Math.abs(parts[i][0].y - parts[i][1].y) * 0.5;
            float seed = (0.13f + 0.089f * i) % 1f;
            Vec3 q = m.subtract(cam).add(0, 0.14, 0);
            SrFlame.flat(q.add(view.scale(0.30)), right.scale(w), up.scale(h), seed, 0f, SrFlame.AURA, 0.95f * on);
            SrFlame.flat(q.subtract(view.scale(0.32)), right.scale(w * 0.8), up.scale(h * 0.85), (seed + 0.5f) % 1f, 0.22f, SrFlame.AURA, 0.42f * on);
        }
    }
}
