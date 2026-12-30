package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.GenosFlySystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import static dev.bgblades.combat.GenosFlySystem.FIRE;
import static dev.bgblades.combat.GenosFlySystem.FLY;
import static dev.bgblades.combat.GenosFlySystem.LET;
import static dev.bgblades.combat.GenosFlySystem.UP;

/**
 * 0.233: Genos about in the air (combat/GenosFlySystem) as it is seen: the jets of his back, his legs and his elbows, what they blow off the ground below; the light between his palms; the blast of his first
 * ability (GenosBlazeFx.blast) the way he looks, and what it leaves wherever it meets a block. The player who does it moves himself (steer); his view is his own all the time, over his shoulder (ShoulderCam).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosFlyFx {
    private static final Vec3 UPWARD = new Vec3(0, 1, 0);
    private static final double SPREAD = 0.29;

    private static final class Run {
        final int owner;
        int t, gather = -1;
        boolean asked;
        /** The way of the blast, when it is there. */
        Vec3 dir;
        Vec3 v = Vec3.ZERO;
        float bank, bankBefore, yaw, lean, leanBefore, sweep, sweepBefore;
        /** 0.246: he sprints (till the key forwards comes up); when that key came up last, whether it is down; he goes as fast as he can. */
        boolean sprint, ahead, dart;
        int up = -99;
        /** The nozzles as he was last drawn. */
        Vec3[] nozzles;
        int seen;
        /** Where the cone met blocks: where, which way they face, how far out. */
        final List<Vec3[]> burnt = new ArrayList<>();

        Run(int owner) {
            this.owner = owner;
        }

        int since() {
            return gather < 0 ? -1 : t - gather;
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private GenosFlyFx() {}

    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    // ================================================================== from the server (AkazaFx)
    static void start(ClientLevel level, int owner) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run c = new Run(owner);
        c.v = a.getDeltaMovement();
        c.yaw = a.getYRot();
        ALL.put(owner, c);
        off(level, a);
    }

    static void gather(ClientLevel level, int owner) {
        Run c = ALL.get(owner);
        if (c == null) return;
        c.gather = c.t;
        if (level.getEntity(owner) instanceof LivingEntity a) {
            GojoFx.sound(level, a.position(), SoundEvents.PISTON_EXTEND, 0.4f, 1.2f);
            GojoFx.sound(level, a.position(), SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.6f, 1.7f);
        }
    }

    static void end(ClientLevel level, int owner) {
        Run c = ALL.remove(owner);
        if (c == null || !(level.getEntity(owner) instanceof LivingEntity a)) return;
        CombatAction now = AnimationSystem.current(a);
        if (now != null && now.isGenosFlight() && now != CombatAction.GENOS_FLY_LAND) AnimationSystem.stopAction(a);
        if (c.dir != null) {
            Vec3 o = GenosBlazeFx.ground(level, a.position(), a.getY());
            GenosFx.dust(level, level.random, o, UPWARD, 18);
            GojoFx.stones(level, o, 8, 0.2);
            EffectsManager.shakeOnly(o, 0.45f, 5);
            GojoFx.sound(level, o, SoundEvents.ANVIL_LAND, 0.12f, 1.2f);
            GenosFx.bit(GenosFire.RING, o.add(0, 0.08, 0), 0.5f, 3.6f, 0, 8, 0.6f).dir(UPWARD);
            GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7f, 0.7f);
        }
    }

    /** The blast (ShotMsg). */
    public static void fire(int owner, Vec3 dir) {
        ClientLevel level = Minecraft.getInstance().level;
        Run c = ALL.get(owner);
        if (level == null || c == null || !(level.getEntity(owner) instanceof LivingEntity a)) return;
        if (c.gather < 0) c.gather = c.t - FIRE;
        c.gather = Math.min(c.gather, c.t - FIRE);
        c.dir = dir.normalize();
        c.v = GenosFlySystem.steer(a, c.v, c.dir, c.t, FIRE, c.dir, Vec3.ZERO);
        Vec3 h = hands(a, a.position(), c.dir), rt = side(c.dir), up = rt.cross(c.dir);
        GenosBlazeFx.blast(level, level.random, a, a.position(), h, c.dir, GojoFx.near(a), true);
        // where it meets blocks: through the middle, half way out, along its edge
        double wide = SPREAD * 0.85;
        for (int i = 0; i < 17; i++) {
            double q = i == 0 ? 0 : i < 7 ? 0.5 : 1, g = i < 7 ? i * Math.PI / 3 : i * Math.PI / 5;
            Vec3 way = c.dir.add(rt.scale(Math.cos(g) * q * wide)).add(up.scale(Math.sin(g) * q * wide));
            BlockHitResult hit = level.clip(new ClipContext(h, h.add(way.scale(GenosFlySystem.REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
            if (hit.getType() != HitResult.Type.MISS) c.burnt.add(new Vec3[]{hit.getLocation(), Vec3.atLowerCornerOf(hit.getDirection().getNormal()), way.normalize()});
        }
    }

    // ================================================================== who, when
    /** The key of his second again: the blast (once). */
    public static boolean again(LivingEntity e) {
        Run c = ALL.get(e.getId());
        if (c == null || c.gather >= 0 || c.asked) return false;
        c.asked = true;
        return true;
    }

    /** How many ticks he can still fly (0 = he does not): the square of the key (CombatHud). */
    public static int left(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c == null || c.gather >= 0 ? 0 : Math.max(1, UP + FLY - c.t);
    }

    /** The view goes over his shoulder. */
    public static boolean aiming(Entity e) {
        Run c = ALL.get(e.getId());
        return c != null && c.since() < LET + 4;
    }

    /** How far he leans into the turn (degrees). */
    public static float bank(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        return c == null ? 0 : Mth.lerp(partial, c.bankBefore, c.bank);
    }

    /** 0.246: how far his arms are swept back, 0..1 (GenosHand). */
    public static float swept(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() || e == null ? null : ALL.get(e.getId());
        if (c == null) return 0;
        float k = Mth.lerp(partial, c.sweepBefore, c.sweep);
        return k * k * (3 - 2 * k);
    }

    /** 0.246: how far he is laid forward while he hangs there (less than 0: back). */
    public static float lean(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        return c == null ? 0 : Mth.lerp(partial, c.leanBefore, c.lean);
    }

    /** How far both his hands are open. */
    static float open(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null || c.gather < 0) return 0;
        float t = c.since() + partial, k = Mth.clamp(Math.min((t - 2) / 3.5f, (LET + 6 - t) / 5f), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** How much the thrusters on his back glow. */
    static float back(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        return c == null ? 0 : Mth.clamp((c.t + partial) / 2, 0, 1);
    }

    /** How hard they push (blocks of flame): his back and legs; limb = the elbows. */
    private static float thrust(Run c, float partial, boolean elbows) {
        float t = c.t + partial, s = c.gather < 0 ? -1 : c.since() + partial;
        float fly = Mth.lerp(Mth.clamp((t - UP + 2) / 4, 0, 1), 2.2f, 0.75f + 0.9f * (float) Math.min(1.9, c.v.horizontalDistance() / GenosFlySystem.SPEED)) * Mth.clamp(t, 0, 1);
        if (elbows) fly *= 0.55f;
        if (s < 0) return fly;
        if (s < FIRE) return Mth.lerp(Mth.clamp(s / 4, 0, 1), fly, elbows ? 0.35f : 0.8f);
        // (against the flame; then only what is left of it, round with him)
        return s < LET ? Math.max(elbows ? 0 : 0.7f, 2.3f * Mth.clamp((FIRE + 4 - s) / 3, 0, 1)) : elbows ? 0 : 0.5f;
    }

    static float elbows(LivingEntity e, float partial) {
        Run c = ALL.get(e.getId());
        return c == null ? 0 : thrust(c, partial, true);
    }

    static void posed(LivingEntity e, BiFunction<Integer, Vec3, Vec3> to) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (c == null) return;
        Vec3[] n = GenosGrabFx.nozzles(to);
        if (n == null) return;
        // 0.246: the faster he goes the more those of his back blow along him: laid flat they stood up from him like wings
        double fast = Mth.clamp((c.v.horizontalDistance() - 0.4) / 0.9, 0, 1);
        Vec3 along = n[9].subtract(n[8]).normalize();
        for (int i = 0; i < 2; i++) {
            Vec3 w = n[2 * i + 1].subtract(n[2 * i]);
            n[2 * i + 1] = n[2 * i].add(w.normalize().add(along.scale(2.4 * fast)).normalize().scale(w.length()));
        }
        c.nozzles = n;
        c.seen = c.t;
    }

    /** Every frame: he is turned where he looks. */
    static void face(ClientLevel level) {
        for (Run c : ALL.values()) if (level.getEntity(c.owner) instanceof LivingEntity a) {
            if (a == Minecraft.getInstance().player) {
                a.setYHeadRot(a.getYRot());
                a.yHeadRotO = a.yRotO;
            }
            a.setYBodyRot(a.getYHeadRot());
            a.yBodyRotO = a.yHeadRotO;
        }
    }

    // ================================================================== where he goes
    /** Once a tick (ClientCombatController): how fast the player himself goes in the next one; null = he does not fly. */
    public static Vec3 steer(LocalPlayer p) {
        Run c = ALL.isEmpty() ? null : ALL.get(p.getId());
        if (c == null) return null;
        // (what a wall has stopped is gone)
        if (p.horizontalCollision) c.v = new Vec3(c.v.x * 0.4, c.v.y, c.v.z * 0.4);
        if (p.verticalCollision && c.since() < LET) c.v = new Vec3(c.v.x, 0, c.v.z);
        c.v = GenosFlySystem.steer(p, c.v, p.getLookAngle(), c.t, c.dir == null && c.gather >= 0 ? Math.min(FIRE - 1, c.since()) : c.since(), c.dir, wish(p, c));
        return c.v;
    }

    /** 0.246: where his keys want him to go: forwards, faster with the sprint key (or forwards twice, or already running as he took off), sideways, back; none: he stays where he is. */
    private static Vec3 wish(LocalPlayer p, Run c) {
        var mc = Minecraft.getInstance();
        var o = mc.options;
        boolean on = mc.screen == null;
        int f = on ? (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0) : 0, s = on ? (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0) : 0;
        if (f > 0) c.sprint |= o.keySprint.isDown() || p.isSprinting() || !c.ahead && c.t - c.up < 7;
        else {
            if (c.ahead) c.up = c.t;
            c.sprint = false;
        }
        c.ahead = f > 0;
        if (f == 0 && s == 0) return Vec3.ZERO;
        Vec3 fwd = Vec3.directionFromRotation(0, p.getYRot()), rt = new Vec3(-fwd.z, 0, fwd.x);
        if (f <= 0) return fwd.scale(f).add(rt.scale(s)).normalize().scale(GenosFlySystem.ASIDE);
        return fwd.add(rt.scale(0.45 * s)).normalize().scale(c.sprint ? GenosFlySystem.DART : GenosFlySystem.SPEED);
    }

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
            ++c.t;
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive() || c.t > UP + FLY + 60 + GenosFlySystem.FALL) {
                it.remove();
                continue;
            }
            if (a != mc.player) c.v = a.position().subtract(a.xOld, a.yOld, a.zOld);
            a.fallDistance = 0;
            float turn = Mth.wrapDegrees(a.getYRot() - c.yaw);
            c.yaw = a.getYRot();
            c.bankBefore = c.bank;
            c.bank += (Mth.clamp(turn * 5.5f, -38, 38) * (c.gather < 0 ? 1 : 0) - c.bank) * 0.22f;
            // 0.246: hanging there: laid over the way he drifts
            Vec3 fwd = Vec3.directionFromRotation(0, a.getYRot());
            c.leanBefore = c.lean;
            c.sweepBefore = c.sweep;
            c.sweep = Mth.clamp(c.sweep + (AnimationSystem.current(a) == CombatAction.GENOS_FLY_DART ? 0.14f : -0.14f), 0, 1);
            c.lean += ((c.gather < 0 ? Mth.clamp((float) (c.v.x * fwd.x + c.v.z * fwd.z) * 42, -22, 30) : 0) - c.lean) * 0.25f;
            if (AnimationSystem.current(a) == CombatAction.GENOS_FLY_IDLE) c.bank += Mth.clamp((float) (c.v.x * -fwd.z + c.v.z * fwd.x) * 42, -22, 22) * 0.22f;
            play(mc.level, c, a);
        }
    }

    // ================================================================== what is seen
    private static Vec3 side(Vec3 way) {
        Vec3 r = new Vec3(-way.z, 0, way.x);
        return r.lengthSqr() < 1e-5 ? new Vec3(1, 0, 0) : r.normalize();
    }

    /** Between the two palms. */
    private static Vec3 hands(LivingEntity a, Vec3 o, Vec3 way) {
        Vec3 or = o.add(0, 1.25, 0).add(way.scale(0.85));
        return GenosFx.fist(a, 0, or).lerp(GenosFx.fist(a, 1, or), 0.5).add(way.scale(0.18));
    }

    /** He is thrown up. */
    private static void off(ClientLevel level, LivingEntity a) {
        RandomSource r = level.random;
        Vec3 o = a.position(), p = o.add(0, 0.2, 0), g = GenosBlazeFx.ground(level, o, o.y);
        float k = GojoFx.near(a);
        for (int i = 0; i < 14; i++) GenosFx.bit(GenosFire.BLOOM, p, 0.4f * k, (0.9f + 0.8f * r.nextFloat()) * k, r.nextFloat(), 9 + r.nextInt(7), 0.95f).vel(new Vec3(0, -0.12, 0).add(GojoFx.sph(r, 0.16)), 0.16f, 0);
        GenosFx.bit(GenosFire.GLOW, p, 4.5f * k, 3f * k, 0, 7, 0.9f);
        GenosFx.bit(GenosFire.ARC, g.add(0, 0.09, 0), 0.8f, 4.6f, 0, 14, 0.9f).dir(UPWARD);
        GenosFx.sparks(r, p, UPWARD.scale(-0.6), 24, 0.35, 0.7, 0.13f);
        GenosFx.dust(level, r, g, UPWARD, 18);
        Distortion.add(p, UPWARD, 0.5f * k, 3.6f * k, GojoFx.real(), 9, 0.8f);
        EffectsManager.shakeOnly(p, 0.7f, 6);
        GojoFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2f, 0.6f);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.4f);
        GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.6f, 0.6f);
    }

    private static void play(ClientLevel level, Run c, LivingEntity a) {
        RandomSource r = level.random;
        Vec3 o = a.position();
        float k = GojoFx.near(a);
        int s = c.since(), t = c.t;
        boolean own = k < 1;
        GenosFx.keep(a);
        // what the jets leave behind
        if (c.nozzles != null && t - c.seen < 2 && !own) for (int i = 0; i < c.nozzles.length / 2; i++) {
            if ((t + i) % 2 != 0) continue;
            Vec3 n = c.nozzles[2 * i], w = c.nozzles[2 * i + 1].subtract(n).normalize();
            double far = thrust(c, 0, false) * 0.8;
            if (i < 2) GenosFx.smoke(r, n.add(w.scale(far + 0.3)), w.scale(0.05), 0.32f, 1, 15, 0.30f);
            GenosFx.sparks(r, n.add(w.scale(0.4)), w, 1, 0.25, 0.3, 0.08f);
        }
        if (t % 2 == 0 && s < LET + 60) blown(level, r, o);
        dart(level, c, a, o, k);
        if (s < LET && t % 6 == 1) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.16f, 0.5f + 0.1f * r.nextFloat());
        if (s < LET && t % 9 == 4) GojoFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.14f, 0.55f);
        // the wind of it, for himself
        if (s < 0 && t > UP && c.v.horizontalDistanceSqr() > 0.1) for (int i = 0; i < (own ? 2 : 3); i++) {
            Vec3 w = c.v.normalize(), p = o.add(0, 1, 0).add(w.scale(own ? 4 : 1.5)).add(GojoFx.sph(r, own ? 2.4 : 1.4));
            GenosFx.bit(GenosFire.SPARK, p, 0.9f, 0.4f, r.nextFloat(), 6, own ? 0.35f : 0.5f).wide(0.03f).vel(w.scale(-0.35), 0, 0);
        }
        // the last second: they stutter
        if (s < 0 && t > UP + FLY - 20 && t % 4 == 0) for (int i = 0; i < 2; i++) GenosFx.steam(r, GenosFx.elbow(a, i, o.add(0, 1, 0)), new Vec3(0, -0.05, 0), 0.3f * k, 0, 13, 0.6f);
        if (s > 1 && s < FIRE) {
            Vec3 look = a.getLookAngle(), h = hands(a, o, look);
            float u = s / (float) FIRE;
            GenosFx.bit(GenosFire.GLOW, h, (0.5f + 1.6f * u) * k, 0.4f * k, 0, 2.5f, 0.5f);
            for (int i = 0; i < 5; i++) {
                Vec3 from = GojoFx.sph(r, 1).normalize().scale((0.8 + 0.5 * r.nextDouble()) * k);
                GenosFx.bit(GenosFire.SPARK, h.add(from), 0.24f * k, 0.1f, r.nextFloat(), 4, 0.95f).wide(0.05f).vel(from.scale(-0.23), 0, 0);
            }
        }
        if (c.dir == null) return;
        int past = s - FIRE;
        if (past == 3 || past == 9) GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, past == 3 ? 0.9f : 0.6f, past == 3 ? 0.75f : 0.95f);
        if (past == 1) splash(level, r, c);
        if (past == 3) {
            // soot wherever it met a block (not twice at the same place)
            List<Vec3> done = new ArrayList<>();
            for (Vec3[] q : c.burnt) {
                double d = q[0].distanceTo(o.add(0, 1.2, 0)), wide = Mth.clamp(0.7 + d * SPREAD * 0.62, 1.0, 3.2);
                if (done.stream().anyMatch(x -> x.distanceTo(q[0]) < wide * 0.62)) continue;
                done.add(q[0]);
                GenosShotFx.scar(level, q[0], q[1], wide, done.size() * 0.5f);
            }
        }
        if (past > 1 && past < 30 && !c.burnt.isEmpty()) for (int i = 0; i < (past < 14 ? 4 : 2); i++) {
            Vec3[] q = c.burnt.get(r.nextInt(c.burnt.size()));
            Vec3 p = q[0].add(q[1].scale(0.12)).add(GojoFx.sph(r, 0.8).multiply(1 - Math.abs(q[1].x), 1 - Math.abs(q[1].y), 1 - Math.abs(q[1].z)));
            GenosFx.bit(GenosFire.SPARK, p, 0.20f, 0.08f, r.nextFloat(), 16 + r.nextInt(12), 1).wide(0.06f).vel(new Vec3((r.nextDouble() - 0.5) * 0.06, 0.07 + 0.07 * r.nextDouble(), (r.nextDouble() - 0.5) * 0.06), 0.03f, 0);
            if (i == 0 && past % 2 == 0) GenosFx.smoke(r, p, new Vec3(0, 0.05, 0), 1.1f, 0, 30, 0.45f * (1 - past / 30f) + 0.1f);
        }
        if (past > 0 && past < 12 && a == Minecraft.getInstance().player) EffectsManager.rumble(0.35f * (1 - past / 12f));
        if (past > 6 && past < 34) for (int i = 0; i < 2; i++) if ((t + i) % 2 == 0) GenosFx.steam(r, GenosFx.fist(a, i, o.add(0, 1, 0)), UPWARD.scale(0.05), 0.3f * k, 0, 18, 0.7f);
    }

    /** The ground under him feels his thrusters (GenosShotFx too). */
    static void blown(ClientLevel level, RandomSource r, Vec3 o) {
        Vec3 g = GenosBlazeFx.ground(level, o, -1e6);
        if (g.y <= -1e5) return;
        float near = Mth.clamp(1 - (float) (o.y - g.y - 1) / 8f, 0.12f, 1);
        for (int i = 0; i < 3; i++) {
            double q = r.nextDouble() * Math.PI * 2;
            GojoFx.puff(r, g.add(Math.cos(q) * 0.7, 0.1, Math.sin(q) * 0.7), new Vec3(Math.cos(q) * 0.13, 0.01, Math.sin(q) * 0.13), 0.45f, 10, 0.55f * near);
        }
    }

    /** 0.246: as fast as he can: the thrusters burst as he begins, a ring stays behind him; then more fire and wind after him than otherwise. */
    private static void dart(ClientLevel level, Run c, LivingEntity a, Vec3 o, float k) {
        boolean now = AnimationSystem.current(a) == CombatAction.GENOS_FLY_DART && c.gather < 0;
        RandomSource r = level.random;
        if (now && c.v.lengthSqr() > 0.1) {
            Vec3 w = c.v.normalize(), p = o.add(0, 1, 0);
            if (!c.dart) {
                GenosFx.bit(GenosFire.RING, p.subtract(w.scale(0.8)), 0.6f * k, 4.2f * k, 0, 10, 0.9f).dir(w);
                GenosFx.bit(GenosFire.RING, p.subtract(w.scale(1.6)), 0.4f * k, 2.8f * k, 1.5f, 9, 0.7f).dir(w);
                Distortion.add(p, w, 0.5f * k, 3.4f * k, GojoFx.real(), 9, 0.7f);
                for (int i = 0; i < 8; i++) GenosFx.bit(GenosFire.BLOOM, p.subtract(w.scale(0.9)), 0.3f * k, (0.7f + 0.6f * r.nextFloat()) * k, r.nextFloat(), 8 + r.nextInt(5), 0.9f).vel(w.scale(-0.15).add(GojoFx.sph(r, 0.12)), 0.14f, 0);
                EffectsManager.shakeOnly(p, 0.4f, 5);
                GojoFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9f, 0.75f);
                GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.4f, 0.8f);
            }
            GenosFx.sparks(r, p.subtract(w.scale(0.9)), w.scale(-1), k < 1 ? 1 : 3, 0.3, 0.35, 0.10f);
            for (int i = 0; i < (k < 1 ? 1 : 3); i++) {
                Vec3 q = p.add(w.scale(k < 1 ? 5 : 1.8)).add(GojoFx.sph(r, k < 1 ? 2.6 : 1.5));
                GenosFx.bit(GenosFire.SPARK, q, 1.5f, 0.6f, r.nextFloat(), 6, 0.45f).wide(0.03f).vel(w.scale(-0.45), 0, 0);
            }
        }
        c.dart = now;
    }

    /** It runs on along whatever it has struck. */
    private static void splash(ClientLevel level, RandomSource r, Run c) {
        for (Vec3[] q : c.burnt) {
            Vec3 n = q[1], on = q[2].subtract(n.scale(q[2].dot(n)));
            for (int i = 0; i < 2; i++) {
                Vec3 out = GojoFx.sph(r, 0.26);
                out = out.subtract(n.scale(out.dot(n))).add(on.scale(0.22)).add(n.scale(0.02 + 0.09 * r.nextDouble()));
                GenosFx.bit(GenosFire.BLOOM, q[0].add(n.scale(0.4)), 0.8f, 1.7f + 1.3f * r.nextFloat(), r.nextFloat() * 1.5f, 13 + r.nextInt(10), 1).vel(out, 0.16f, 0);
            }
            GenosFx.smoke(r, q[0].add(n.scale(0.6)), n.scale(0.06).add(0, 0.04, 0), 1.3f, 4 + r.nextFloat() * 4, 32, 0.5f);
            if (n.y > 0.5) GojoFx.stones(level, q[0], 8, 0.34);
        }
        if (c.burnt.isEmpty()) return;
        Vec3[] m = c.burnt.get(0);
        GenosFx.bit(GenosFire.ARC, m[0].add(m[1].scale(0.12)), 1.5f, 8.0f, 0, 16, 0.95f).dir(m[1]);
        GenosFx.bit(GenosFire.DOME, m[0], 1.5f, 7.5f, 0, 9, 0.7f);
        GenosFx.shimmer(m[0].add(m[1].scale(0.6)), 34);
        if (m[1].y > 0.5) EffectsManager.groundFractureDark(level, m[0], 3.0, false);
    }

    /** Inside GenosFire's batch (GenosFx.onRender). */
    static void draw(float time, float partial) {
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            if (mc.level == null || !(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            boolean own = a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson();
            if (c.nozzles != null && c.t - c.seen < 2 && !own) GenosGrabFx.jet(c.nozzles, thrust(c, partial, false), time);
            float s = c.dir == null ? -99 : c.since() - 1 + partial - FIRE;
            if (s > -1.1f && s < 5) {
                float k = GojoFx.near(a);
                GenosBlazeFx.muzzle(hands(a, a.getPosition(partial), c.dir), c.dir, k, Mth.clamp(Math.min((s + 1.1f) / 0.6f, (5 - s) / 4), 0, 1));
            }
        }
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c == null ? "" : String.format(java.util.Locale.ROOT, "fly t=%d since=%d lean=%.0f sprint=%b v=%.2f,%.2f,%.2f bank=%.0f left=%d burnt=%d bits=%d", c.t, c.since(), c.lean, c.sprint, c.v.x, c.v.y, c.v.z, c.bank, left(e), c.burnt.size(), GenosFire.count());
    }
}
