package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.GenosDropSystem;
import dev.bgblades.combat.GenosDropSystem.Frame;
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

import static dev.bgblades.combat.GenosDropSystem.AIM;
import static dev.bgblades.combat.GenosDropSystem.DIVE;
import static dev.bgblades.combat.GenosDropSystem.LEN;
import static dev.bgblades.combat.GenosDropSystem.OFF;
import static dev.bgblades.combat.GenosDropSystem.SLAM;
import static dev.bgblades.combat.GenosDropSystem.TOP;

/**
 * 0.230: Genos' fourth ability as it is seen (combat/GenosDropSystem), after the user's video: rays of fire fanning up from where he takes off, a hot disc left on the ground; him hanging in the air,
 * the ground far below (0.231: he turns once round himself on the way up and drifts back; up there the view is free, a ring lies where he would come down); the foot catching fire; the slanting dive with its tail; the column of light, the flash, blue lightning, torn-up ground, glowing cracks; a last small burst at his feet.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosDropFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static final class Run {
        final int owner;
        Frame frame;
        float yaw;
        int t;
        /** 0.231, his own client: what he looked at as he took off (the view stays on it while he goes up); how he looked then; that view a frame ago (null = not begun); how far off what he sees is. */
        Vec3 mark;
        float yaw0, pitch0, far = 16;
        float[] was;
        /** Where he would come down, looking as he does now. */
        Vec3 land;

        Run(int owner, Frame frame) {
            this.owner = owner;
            this.frame = frame;
            this.yaw = frame.yaw();
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private GenosDropFx() {}

    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    /** It begins; or, with frame.dive(), where he comes down is known. */
    static void onDrop(ClientLevel level, int owner, Frame frame) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run c = ALL.get(owner);
        if (frame.dive()) {
            if (c != null) c.frame = frame;
            return;
        }
        c = new Run(owner, frame);
        ALL.put(owner, c);
        if (a == Minecraft.getInstance().player) mark(c, a);
        film(c, a);
        GojoFx.sound(level, a.position(), SoundEvents.PISTON_CONTRACT, 0.4f, 0.8f);
    }

    static void end(int owner) {
        GenosFilm.stop(owner);
        Run c = ALL.remove(owner);
        // (stopped before he was off the ground)
        if (c != null && c.t <= OFF + 1 && Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(owner) instanceof LivingEntity a
                && dev.bgblades.client.animation.AnimationSystem.current(a) == dev.bgblades.combat.CombatAction.GENOS_S4) dev.bgblades.client.animation.AnimationSystem.stopAction(a);
    }

    /** Against the way he comes down: where the fire of his thrusters goes. */
    static Vec3 against(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c == null ? UP : c.frame.peak().subtract(c.frame.to()).normalize();
    }

    /** Who or what he looks at from the ground. */
    private static void mark(Run c, LivingEntity a) {
        Vec3 eye = a.getEyePosition(), look = a.getLookAngle(), flat = ahead(c);
        c.yaw0 = a.getYRot();
        c.pitch0 = a.getXRot();
        var hit = level(a, eye, eye.add(look.scale(18)));
        c.mark = hit.getType() == HitResult.Type.MISS ? eye.add(flat.scale(8)).add(0, -a.getEyeHeight(), 0) : hit.getLocation();
        double best = 15;
        for (LivingEntity q : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(14, 5, 14), q -> q != a && q.isAlive() && !q.isSpectator())) {
            Vec3 d = q.position().subtract(a.position());
            double on = d.dot(flat), off = Math.abs(d.x * flat.z - d.z * flat.x);
            if (on < 0.5 || on > best || off > 0.8 + 0.12 * on) continue;
            if (level(a, eye, q.getEyePosition()).getType() != HitResult.Type.MISS) continue;
            best = on;
            c.mark = q.position().add(0, 0.4, 0);
        }
    }

    private static BlockHitResult level(LivingEntity a, Vec3 from, Vec3 to) {
        return a.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
    }

    // ================================================================== the film
    private static void film(Run c, LivingEntity a) {
        if (!GenosFilm.mine(a)) return;
        // (the side with more room, down here)
        double r = GenosFilm.room(low(c, 1, 4), rise(c, 1, OFF + 5)), l = GenosFilm.room(low(c, -1, 4), rise(c, -1, OFF + 5));
        int q = l > r + 0.1 ? -1 : 1;
        GenosFilm.start(a, SLAM + 13, new GenosFilm.Cut(0, 6, t -> low(c, q, t)), new GenosFilm.Cut(OFF, 4, t -> rise(c, q, t)), new GenosFilm.Cut(TOP - 4, 6, t -> top(c, q, t)),
                new GenosFilm.Cut(DIVE - 0.6f, 0, t -> dive(c, q, t)), new GenosFilm.Cut(SLAM - 0.8f, 0, t -> ground(c, q, t)));
    }

    private static Vec3 right(Vec3 w) {
        return new Vec3(-w.z, 0, w.x);
    }

    private static Vec3 ahead(Run c) {
        return Vec3.directionFromRotation(0, c.yaw);
    }

    /** Low in front of him as he crouches. */
    private static Vec3[] low(Run c, int side, float t) {
        Vec3 o = c.frame.from(), f = ahead(c);
        float u = Mth.clamp(t / OFF, 0, 1);
        return new Vec3[]{o.add(f.scale(2.3 - 0.3 * u)).add(right(f).scale(side * (1.9 - 0.2 * u))).add(0, 0.40, 0), o.add(0, 1.0 - 0.15 * u, 0)};
    }

    /** From below: he shoots up out of the picture and it goes after him. */
    private static Vec3[] rise(Run c, int side, float t) {
        Vec3 o = c.frame.from(), f = ahead(c), his = c.frame.his(t), late = c.frame.his(t - 2.2f);
        return new Vec3[]{late.add(f.scale(1.9)).add(right(f).scale(side * 3.2)).add(0, 0.5 - 0.06 * (late.y - o.y), 0), his.add(0, 0.9, 0)};
    }

    /** Up there, over his shoulder: how far below the ground is. 0.231: it turns with his view; in the middle of the picture is what he looks at. */
    private static Vec3[] top(Run c, int side, float t) {
        LocalPlayer p = Minecraft.getInstance().player;
        float part = t - (int) t;
        Vec3 eye = c.frame.his(t).add(0, p.getEyeHeight(), 0), look = p.getViewVector(part), r = right(Vec3.directionFromRotation(0, p.getViewYRot(part)));
        float u = Mth.clamp((t - TOP + 4) / (DIVE - TOP + 4), 0, 1);
        Vec3 from = eye.subtract(look.scale(4.0 - 0.8 * u)).add(r.scale(side * 1.5)).add(r.cross(look).scale(0.9));
        // (what it looks at beside him, not down at the ground: that is what the camera is drawn in to before a wall)
        return new Vec3[]{from, from.add(eye.add(look.scale(c.far)).subtract(from).normalize().scale(4.5))};
    }

    /** Down after him. */
    private static Vec3[] dive(Run c, int side, float t) {
        Frame k = c.frame;
        Vec3 w = k.way(), late = k.his(Math.max(DIVE, t - 2.0f)), back = k.peak().subtract(k.to()).normalize();
        return new Vec3[]{late.add(back.scale(0.9)).add(right(w).scale(side * 3.7)).add(w.scale(-0.4)).add(0, 0.7, 0), k.his(Math.min(SLAM, t - 1.0f)).add(back.scale(0.9)).add(0, 0.3, 0)};
    }

    /** 0.231: from this side, from the other if there is a wall, from behind and above between two. */
    private static Vec3[] ground(Run c, int side, float t) {
        if (GenosFilm.room(slam(c, side, SLAM + 3)) > 0.65) return slam(c, side, t);
        if (GenosFilm.room(slam(c, -side, SLAM + 3)) > 0.65) return slam(c, -side, t);
        Vec3 w = c.frame.way(), o = c.frame.to();
        double u = 1 - Math.exp(-0.14 * Math.max(0, t - SLAM));
        return new Vec3[]{o.subtract(w.scale(5.6 + 2.0 * u)).add(0, 3.6 + 1.2 * u, 0), o.add(w.scale(0.5)).add(0, 1.2, 0)};
    }

    /** From the side, low: he comes into it from above; thrown back by the blow. */
    private static Vec3[] slam(Run c, int side, float t) {
        Frame k = c.frame;
        Vec3 w = k.way(), o = k.to();
        double u = 1 - Math.exp(-0.14 * Math.max(0, t - SLAM));
        return new Vec3[]{o.add(right(w).scale(side * (5.4 + 3.2 * u))).add(w.scale(1.6 - 2.2 * u)).add(0, 1.9 + 1.7 * u, 0), o.add(w.scale(0.5)).add(0, 1.3 + 0.2 * u, 0)};
    }

    // ================================================================== where he is
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            return;
        }
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            int t = ++c.t;
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive() || t > LEN + 6) {
                it.remove();
                continue;
            }
            c.yaw += Mth.wrapDegrees(c.frame.yaw() - c.yaw) * 0.5f;
            if (a == mc.player && t > OFF && t < DIVE) {
                if (!c.frame.dive()) c.land = GenosDropSystem.landing(a, c.frame, a.getLookAngle());
                // (till the server's word is here)
                if (t == AIM && !c.frame.dive()) c.frame = c.frame.down(c.land, a.getYRot());
                c.far += (Mth.clamp((float) (c.frame.dive() ? c.frame.to() : c.land).distanceTo(a.getEyePosition()), 6, 24) - c.far) * 0.3f;
            }
            place(mc, c, a, t);
            play(mc.level, c, a, t);
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, int t) {
        if (t < SLAM + 7) {
            Vec3 to = c.frame.his(t);
            a.setPos(to.x, to.y, to.z);
            a.setDeltaMovement(Vec3.ZERO);
            a.fallDistance = 0;
        }
        else if (t <= LEN && a == mc.player) {
            // (getting up: he does not walk yet)
            Vec3 to = c.frame.to();
            a.setPos(to.x, a.getY(), to.z);
            a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        }
        if (a == mc.player) {
            LocalPlayer p = mc.player;
            if (t < SLAM + 7) p.setOnGround(true);
            // (while the camera is not the player the game does not send where he is)
            if (t < SLAM + 7 && mc.getCameraEntity() != p) p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
        } else if (t < SLAM + 7 && c.frame.dive()) {
            a.setYRot(c.yaw);
            a.setYBodyRot(c.yaw);
            a.setYHeadRot(c.yaw);
        }
    }

    /** 0.231: on the way up his view stays on what he looked at from the ground, whatever the mouse does is added to it; up there it is his alone; as he dives he is turned the way he goes; then he looks up again as before. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) return;
        Run c = ALL.get(p.getId());
        if (c == null || c.t > SLAM + 8) return;
        float t = c.t + event.renderTickTime;
        if (c.t < DIVE - 2) {
            if (t < OFF || c.mark == null) return;
            Vec3 d = c.mark.subtract(c.frame.his(t).add(0, p.getEyeHeight(), 0));
            float w = GenosFilm.smooth((t - OFF) / (TOP - 1 - OFF));
            // (what is right under him has no direction: only down)
            float to = d.horizontalDistanceSqr() < 0.3 ? c.yaw0 : (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            float[] now = {c.yaw0 + Mth.wrapDegrees(to - c.yaw0) * w, Mth.lerp(w, c.pitch0, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG))};
            if (c.was != null && c.t <= TOP) look(p, Mth.wrapDegrees(now[0] - c.was[0]), now[1] - c.was[1]);
            c.was = now;
        } else {
            float k = 1 - (float) Math.exp(-0.45 * mc.getDeltaFrameTime());
            look(p, c.t > SLAM + 2 ? 0 : Mth.wrapDegrees(c.frame.yaw() - p.getYRot()) * k, c.t < SLAM ? 0 : (c.pitch0 - p.getXRot()) * k);
        }
        p.setYBodyRot(p.getYRot());
        p.setYHeadRot(p.getYRot());
        p.yBodyRotO = p.yHeadRotO = p.getYRot();
    }

    private static void look(LocalPlayer p, float yaw, float pitch) {
        p.setYRot(p.getYRot() + yaw);
        p.yRotO += yaw;
        float to = Mth.clamp(p.getXRot() + pitch, -90, 90);
        p.xRotO = Mth.clamp(p.xRotO + to - p.getXRot(), -90, 90);
        p.setXRot(to);
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position();
        float k = GojoFx.near(a);
        if (t < OFF) {
            // it gathers in both arms; the dust runs away from under him
            float u = t / (float) OFF;
            for (int s = 0; s < 2; s++) {
                Vec3 e = GenosFx.elbow(a, s, o.add(0, 0.8, 0));
                GenosFx.bit(GenosFire.GLOW, e, (0.5f + 1.2f * u) * k, 0.4f * k, 0, 2.5f, 0.25f + 0.4f * u);
                GenosFx.sparks(r, e, new Vec3(0, -1, 0), 2 + (int) (4 * u), 0.20, 0.5, 0.10f);
            }
            if (t % 2 == 0) for (int i = 0; i < 6; i++) {
                double g = r.nextDouble() * Math.PI * 2;
                GojoFx.puff(r, o.add(Math.cos(g) * 0.6, 0.1, Math.sin(g) * 0.6), new Vec3(Math.cos(g) * 0.12, 0.01, Math.sin(g) * 0.12), 0.5f, 10, 0.45f);
            }
            if (t == 4) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.5f, 0.6f);
        }
        if (t == OFF) off(level, r, o, k);
        if (t > OFF && t <= TOP + 1) {
            // what he leaves on his way up
            Vec3 was = c.frame.his(t - 1), by = o.subtract(was);
            float u = (t - OFF) / (float) (TOP + 1 - OFF);
            for (int i = 0; i < (u < 0.5f ? 5 : 2); i++) {
                Vec3 p = was.add(by.scale(r.nextDouble())).add(GojoFx.sph(r, 0.18));
                GenosFx.bit(GenosFire.BLOOM, p, 0.5f * k, (1.5f - 0.6f * u) * k, 0, 9 + r.nextInt(6), 0.9f).vel(new Vec3(0, -0.10, 0).add(GojoFx.sph(r, 0.03)), 0.1f, 0);
            }
            GenosFx.sparks(r, was, new Vec3(0, -0.8, 0), 5, 0.3, 0.35, 0.12f);
            if (t % 2 == 0) GenosFx.smoke(r, was, new Vec3(0, -0.03, 0), 0.6f * k, 6, 22, 0.35f);
        }
        if (c.land != null && t >= TOP - 2 && t < DIVE + 2) {
            // where he comes down, for him alone
            Vec3 at = (c.frame.dive() ? c.frame.to() : c.land).add(0, 0.12, 0);
            GenosFx.bit(GenosFire.ARC, at, 2.6f, 2.6f, 0, 3, 1).dir(UP);
            GenosFx.bit(GenosFire.GLOW, at, 3.4f, 3.4f, 0, 3, 0.6f).dir(UP);
        }
        if (t == TOP) GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.5f, 0.7f);
        if (t > TOP && t < DIVE - 1 && t % 2 == 0) for (int s = 0; s < 2; s++) GenosFx.steam(r, GenosFx.elbow(a, s, o.add(0, 1, 0)), new Vec3(0, -0.06, 0), 0.25f * k, 0, 12, 0.45f);
        if (t >= DIVE - 4 && t < DIVE) {
            // the foot catches fire
            float u = (t - DIVE + 5) / 5f;
            Vec3 foot = GenosFx.foot(a, o.add(0, 0.6, 0));
            GenosFx.bit(GenosFire.GLOW, foot, (0.8f + 1.8f * u) * k, 0.6f * k, 0, 2.5f, 0.4f + 0.5f * u);
            for (int i = 0; i < 3; i++) GenosFx.bit(GenosFire.BLOOM, foot, 0.25f * k, (0.5f + 0.6f * u) * k, 0, 6, 0.9f).vel(GojoFx.sph(r, 0.05).add(0, 0.05, 0), 0.1f, 0);
            GenosFx.sparks(r, foot, UP.scale(0.4), 6, 0.18, 0.6, 0.10f);
            if (t == DIVE - 4) GojoFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 1.0f, 0.7f);
        }
        if (t == DIVE) {
            Vec3 back = against(a), p = o.add(0, 0.8, 0).add(back.scale(0.6));
            for (int i = 0; i < 16; i++) GenosFx.bit(GenosFire.BLOOM, p, 0.5f * k, (1.4f + r.nextFloat()) * k, r.nextFloat(), 11 + r.nextInt(7), 1).vel(back.scale(0.28 * r.nextDouble()).add(GojoFx.sph(r, 0.16)), 0.18f, 0);
            GenosFx.bit(GenosFire.RING, p, 0.8f, 6.0f, 0, 10, 1).dir(back);
            GenosFx.bit(GenosFire.DOME, p, 1.0f, 6.0f, 0, 9, 0.8f);
            GenosFx.bit(GenosFire.GLOW, p, 8f * k, 5f * k, 0, 8, 1);
            GenosFx.sparks(r, p, back.scale(0.8), 40, 0.45, 0.6, 0.16f);
            Distortion.add(p, back, 0.6f, 5.0f, GojoFx.real(), 9, 0.9f);
            EffectsManager.shakeOnly(p, 0.8f, 6);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.0f, 1.2f);
            GojoFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.4f, 0.6f);
        }
        if (t > DIVE && t <= SLAM) {
            Vec3 was = c.frame.his(t - 1), by = o.subtract(was), back = against(a);
            for (int i = 0; i < 9; i++) {
                Vec3 p = was.add(by.scale((i + r.nextDouble()) / 9)).add(0, 0.3, 0).add(GojoFx.sph(r, 0.22));
                GenosFx.bit(GenosFire.BLOOM, p, 0.7f * k, (1.4f + 0.7f * r.nextFloat()) * k, 0.3f, 8 + r.nextInt(7), 1).vel(back.scale(0.12).add(GojoFx.sph(r, 0.04)), 0.12f, 0);
            }
            for (int i = 0; i < 4; i++) GenosFx.bit(GenosFire.SPARK, o.add(GojoFx.sph(r, 1.3)).add(0, 0.9, 0), 2.0f, 0.8f, r.nextFloat(), 6, 0.9f).wide(0.05f).vel(back.scale(0.7), 0.05f, 0);
        }
        if (t == SLAM) slam(level, r, c.frame, k);
        if (t > SLAM && t < SLAM + 26) after(level, r, c.frame, t - SLAM);
    }

    /** He takes off. */
    private static void off(ClientLevel level, RandomSource r, Vec3 o, float k) {
        Vec3 p = o.add(0, 0.3, 0);
        double turn = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 5; i++) {
            // rays in a fan, up; then lying open on the ground
            double g = turn + i * Math.PI * 0.4, out = 0.25 + 0.30 * r.nextDouble();
            Vec3 side = new Vec3(Math.cos(g), 0, Math.sin(g));
            GenosFx.bit(GenosFire.SHAFT, o.add(side.scale(0.15)), 2.5f, 4.5f + 2.5f * r.nextFloat(), r.nextFloat(), 9, 1).dir(UP.add(side.scale(out))).wide(0.8f * k + 0.3f);
            GenosFx.bit(GenosFire.JET, p, 1.5f, 3.6f + r.nextFloat(), 1 + r.nextFloat(), 11, 1).dir(side.add(0, 0.12, 0)).wide(0.22f).vel(side.scale(0.10), 0.1f, 0);
        }
        for (int i = 0; i < 26; i++) {
            double g = r.nextDouble() * Math.PI * 2, q = 0.10 + 0.40 * r.nextDouble();
            GenosFx.bit(GenosFire.BLOOM, p, 0.6f, 1.3f + 1.3f * r.nextFloat(), r.nextFloat(), 13 + r.nextInt(10), 1).vel(new Vec3(Math.cos(g) * q, 0.04 + 0.22 * r.nextDouble(), Math.sin(g) * q), 0.20f, -0.002f);
        }
        GenosFx.bit(GenosFire.ARC, o.add(0, 0.08, 0), 1.0f, 6.5f, 0, 24, 1).dir(UP);
        GenosFx.bit(GenosFire.GLOW, o.add(0, 0.09, 0), 5f, 5f, 0, 60, 0.9f).dir(UP);
        GenosFx.bit(GenosFire.DOME, p, 1.0f, 7.0f, 0, 10, 0.9f);
        GenosFx.bit(GenosFire.GLOW, p, 9f * k, 6f * k, 0, 9, 1);
        GenosFx.sparks(r, p, UP.scale(0.6), 50, 0.45, 0.8, 0.16f);
        for (int i = 0; i < 12; i++) {
            double g = i * Math.PI / 6;
            GenosFx.smoke(r, o.add(Math.cos(g), 0.3, Math.sin(g)), new Vec3(Math.cos(g) * 0.14, 0.03, Math.sin(g) * 0.14), 1.0f, 3 + r.nextFloat() * 4, 28, 0.5f);
        }
        GenosShotFx.scar(level, GenosBlazeFx.ground(level, o, o.y), UP, 2.2, 2);
        GojoFx.stones(level, o, 50, 0.32);
        GenosFx.shimmer(p, 36);
        Distortion.add(p, UP, 0.8f, 6.5f, GojoFx.real(), 11, 1f);
        EffectsManager.groundFractureDark(level, o, 2.6, false);
        EffectsManager.shakeOnly(p, 1.2f, 9);
        GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 1.4f, 0.8f);
        GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.4f, 0.5f);
        GojoFx.sound(level, o, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.6f, 1.2f);
    }

    /** He is down. */
    private static void slam(ClientLevel level, RandomSource r, Frame f, float k) {
        Vec3 w = f.way(), o = GenosBlazeFx.ground(level, f.to().add(w.scale(0.6)), f.toY()), p = o.add(0, 0.5, 0);
        // (seen by eyes in the middle of it, his or of whoever is struck, it is all ahead of them, or there is only white)
        Minecraft mc = Minecraft.getInstance();
        boolean own = mc.player != null && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson() && mc.player.position().distanceTo(o) < 3.5;
        Vec3 far = own ? o.add(mc.player.getLookAngle().multiply(1, 0, 1).normalize().scale(5)) : o;
        GenosFx.bit(GenosFire.SHAFT, far, 15f, 17f, 0, 13, 1).dir(UP).wide(own ? 1.8f : 4.2f);
        if (!own) GenosFx.bit(GenosFire.SHAFT, o, 9f, 11f, 1, 10, 1).dir(UP.add(w.scale(-0.12))).wide(2.4f);
        GenosFx.bit(GenosFire.GLOW, own ? far : p, own ? 4f : 22f, own ? 2f : 13f, 0, own ? 6 : 10, own ? 0.6f : 1);
        GenosFx.bit(GenosFire.ARC, o.add(0, 0.10, 0), 2f, 12f, 0, 17, 0.9f).dir(UP);
        GenosFx.bit(GenosFire.ARC, o.add(0, 0.14, 0), 1f, 8f, 1.5f, 20, 0.9f).dir(UP);
        for (int i = 0; i < 2; i++) GenosFx.bit(GenosFire.DOME, p, 2f, 11f + 4f * i, 1.5f * i, 10 + i, 0.95f - 0.25f * i);
        GenosFx.bit(GenosFire.CRACK, o.add(0, 0.05, 0), 6.5f, 8.5f, 0, 130, 1).dir(UP);
        GenosFx.bit(GenosFire.GLOW, o.add(0, 0.12, 0), 9f, 8f, 0, 90, 0.8f).dir(UP);
        for (int i = 0; i < 52; i++) {
            double g = r.nextDouble() * Math.PI * 2, q = 0.12 + 0.75 * Math.sqrt(r.nextDouble());
            if (own && i % 2 == 0) continue;
            Vec3 b = own ? p.add(Math.cos(g) * 2.4, -0.3, Math.sin(g) * 2.4) : p;
            GenosFx.bit(GenosFire.BLOOM, b, 0.8f, (1.6f + 1.9f * r.nextFloat()) * (own ? 0.6f : 1), r.nextFloat() * 1.5f, 14 + r.nextInt(12), 1).vel(new Vec3(Math.cos(g) * q, 0.03 + 0.42 * r.nextDouble() * (1.1 - q), Math.sin(g) * q), 0.26f, -0.003f);
        }
        // lightning over the ground
        double turn = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 9; i++) {
            double g = turn + i * Math.PI * 2 / 9 + 0.4 * r.nextDouble();
            Vec3 out = new Vec3(Math.cos(g), 0.10 + 0.45 * r.nextDouble(), Math.sin(g));
            GenosFx.bit(GenosFire.BOLT, o.add(out.scale(0.6)).add(0, 0.15, 0), 2.6f, 3.6f + 2.4f * r.nextFloat(), 1 + 6 * r.nextFloat(), 6 + r.nextInt(5), 1).dir(out).wide(1.0f);
        }
        GenosFx.sparks(r, p, UP.scale(1.0), 80, 0.7, 0.9, 0.20f);
        for (int i = 0; i < 18; i++) {
            double g = i * Math.PI / 9;
            Vec3 out = new Vec3(Math.cos(g), 0, Math.sin(g));
            GenosFx.smoke(r, o.add(out.scale(1.4)).add(0, 0.4, 0), out.scale(0.24).add(0, 0.05, 0), 1.6f, 4 + r.nextFloat() * 4, 36, 0.55f);
            if (i % 3 == 0) GojoFx.stones(level, GenosBlazeFx.ground(level, o.add(out.scale(1.8)).add(0, 1, 0), o.y), 22, 0.45);
        }
        GojoFx.stones(level, o, 70, 0.55);
        GenosShotFx.scar(level, o, UP, 3.4, 2);
        GenosFx.shimmer(p, 44);
        Distortion.add(p, UP, 1.0f, 10.0f, GojoFx.real(), 14, 1f);
        EffectsManager.groundFractureDark(level, o, 4.5, false);
        EffectsManager.shakeOnly(p, 2.2f, 16);
        GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 2.0f, 0.5f);
        GojoFx.sound(level, o, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.2f, 0.6f);
        GojoFx.sound(level, o, SoundEvents.DRAGON_FIREBALL_EXPLODE, 1.2f, 0.6f);
        GojoFx.sound(level, o, SoundEvents.ANVIL_LAND, 0.3f, 0.5f);
    }

    /** The ground still glows, the lightning dies away, a last burst. */
    private static void after(ClientLevel level, RandomSource r, Frame f, int past) {
        Vec3 o = GenosBlazeFx.ground(level, f.to().add(f.way().scale(0.6)), f.toY());
        if (past < 11 && past % 2 == 0) for (int i = 0; i < 2; i++) {
            double g = r.nextDouble() * Math.PI * 2, d = 0.8 + 2 * r.nextDouble();
            Vec3 out = new Vec3(Math.cos(g), 0.1 + 0.3 * r.nextDouble(), Math.sin(g));
            GenosFx.bit(GenosFire.BOLT, o.add(out.x * d, 0.15, out.z * d), 1.5f, 2.6f, 0, 5, 0.9f).dir(out).wide(0.7f);
        }
        if (past < 10) EffectsManager.rumble(0.45f * (1 - past / 10f));
        if (past == 11) {
            for (int i = 0; i < 12; i++) GenosFx.bit(GenosFire.BLOOM, o.add(0, 0.3, 0), 0.4f, 1.0f + 0.7f * r.nextFloat(), r.nextFloat(), 11 + r.nextInt(7), 1).vel(GojoFx.sph(r, 0.22).multiply(1, 0.6, 1).add(0, 0.08, 0), 0.2f, 0);
            GenosFx.bit(GenosFire.RING, o.add(0, 0.12, 0), 0.6f, 5.0f, 0, 9, 0.8f).dir(UP);
            GenosFx.sparks(r, o.add(0, 0.3, 0), UP.scale(0.7), 24, 0.35, 0.8, 0.13f);
            GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.4f);
        }
        for (int i = 0; i < (past < 14 ? 3 : 1); i++) {
            double g = r.nextDouble() * Math.PI * 2, d = 3.6 * Math.sqrt(r.nextDouble());
            GenosFx.bit(GenosFire.SPARK, o.add(Math.cos(g) * d, 0.15, Math.sin(g) * d), 0.20f, 0.08f, r.nextFloat(), 16 + r.nextInt(12), 1).wide(0.06f).vel(new Vec3((r.nextDouble() - 0.5) * 0.06, 0.07 + 0.08 * r.nextDouble(), (r.nextDouble() - 0.5) * 0.06), 0.03f, 0);
        }
        if (past % 3 == 0) GenosFx.smoke(r, o.add(GojoFx.sph(r, 1.6).multiply(1, 0, 1)).add(0, 0.3, 0), new Vec3(0, 0.05, 0), 1.1f, 0, 30, 0.35f);
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c == null ? "" : "drop t=" + c.t + " top=" + c.frame.top() + " pitch=" + (int) e.getXRot() + (c.land == null ? "" : String.format(java.util.Locale.ROOT, " land=%.1f,%.1f,%.1f", c.land.x - c.frame.x(), c.land.y - c.frame.y(), c.land.z - c.frame.z())) + " bits=" + GenosFire.count() + GenosFilm.debug();
    }
}
