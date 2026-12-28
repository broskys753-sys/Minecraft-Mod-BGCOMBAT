package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientCharacters;
import dev.bgblades.combat.CharacterType;
import dev.bgblades.combat.GenosRiseSystem;
import dev.bgblades.combat.GenosRushSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.combat.GenosRiseSystem.HIT;
import static dev.bgblades.combat.GenosRiseSystem.LAND;
import static dev.bgblades.combat.GenosRiseSystem.LEN;
import static dev.bgblades.combat.GenosRiseSystem.OFF;

/**
 * 0.226: Genos after the one he has thrown up (combat/GenosRiseSystem) as it is seen: he moves himself on his own client, up
 * under it and down again; the thrusters gathering, the blast he leaves the ground with, the explosion of the kick. Also where
 * he looks meanwhile: up after it as the punch sends it off, at it all through the kick, then as before.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosRiseFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        int t;
        boolean landed;

        Run(int owner, int target, Vec3 origin, Vec3 fwd) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    /** The one the player here has thrown up: who, how long ago, from where. */
    private static int thrown = -1, since;
    private static double ground;
    /** How he looked up or down before (NaN: nothing to go back to). */
    private static float home = Float.NaN;

    private GenosRiseFx() {}

    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    /** GenosRushFx: his last punch is on its way to it (t = the tick of the move), it flies (FIN). */
    static void up(LivingEntity v, int t) {
        if (t == GenosRushSystem.ASK) {
            thrown = v.getId();
            ground = v.getY();
            since = t;
        }
    }

    /** Whether the key means the kick. */
    public static boolean more(LocalPlayer p) {
        if (thrown < 0 || ClientCharacters.of(p) != CharacterType.GENOS || busy(p.getId()) || !(p.level().getEntity(thrown) instanceof LivingEntity v) || !v.isAlive()) return false;
        return since < GenosRushSystem.NEXT || v.getY() - ground >= GenosRushSystem.LOW;
    }

    static void start(ClientLevel level, int owner, int target, float yaw) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        ALL.put(owner, new Run(owner, target, a.position(), Vec3.directionFromRotation(0, yaw).normalize()));
        LocalPlayer me = Minecraft.getInstance().player;
        if (me != null && me.getId() == owner) thrown = -1;
        GenosCam.start(a, target, Vec3.directionFromRotation(0, yaw).normalize(), LEN - 11);
    }

    static void end(int owner) {
        ALL.remove(owner);
        GenosCam.stop(owner);
    }

    static void unred(ClientLevel level) {
        for (Run r : ALL.values()) if (level.getEntity(r.target) instanceof LivingEntity v) v.hurtTime = 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            thrown = -1;
            home = Float.NaN;
            return;
        }
        if (thrown >= 0 && (++since > GenosRushSystem.FIN + 30 || mc.level.getEntity(thrown) == null)) thrown = -1;
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run run = it.next();
            int t = ++run.t;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > LEN + 6) {
                it.remove();
                continue;
            }
            LivingEntity v = mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (a == mc.player) move(mc, run, mc.player, v, t);
            play(mc.level, run, a, v, t);
        }
    }

    private static void move(Minecraft mc, Run c, LocalPlayer a, LivingEntity v, int t) {
        Vec3 by = Vec3.ZERO;
        int n = t + 1;
        if (n > OFF && n <= HIT && v != null) {
            by = c.origin.lerp(v.position().subtract(c.fwd.scale(GenosRiseSystem.NEAR + v.getBbWidth() / 2 - 0.3)), GenosRiseSystem.way(n)).subtract(a.position());
            if (by.length() > 3) by = by.normalize().scale(3);
        } else if (n > HIT + 3 && !a.onGround()) by = c.fwd.scale(0.03).add(0, -Math.min(1.6, 0.12 * (n - HIT - 3)), 0);
        else if (n > HIT + 3) by = new Vec3(0, -0.08, 0);
        a.setDeltaMovement(by);
        a.fallDistance = 0;
        if (mc.getCameraEntity() != a) a.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
    }

    // ================================================================== where he looks
    private static long lastFrame;

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastFrame) / 1e9f, 0f, 0.1f);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused()) return;
        Run run = ALL.get(p.getId());
        int id = GenosCam.active() ? -1 : run != null ? run.t < LAND ? run.target : -1 : thrown >= 0 && since > GenosRushSystem.FIN && since < GenosRushSystem.FIN + 15 ? thrown : -1;
        if (run != null && run.t < LAND) {
            float by = Mth.wrapDegrees((float) (Mth.atan2(run.fwd.z, run.fwd.x) * Mth.RAD_TO_DEG) - 90f - p.getYRot()) * (1f - (float) Math.exp(-22f * dt));
            p.setYRot(p.getYRot() + by);
            p.yRotO += by;
        }
        float want;
        if (id >= 0 && mc.level.getEntity(id) instanceof LivingEntity v) {
            if (Float.isNaN(home)) home = p.getXRot();
            Vec3 d = v.position().add(0, 0.9, 0).subtract(p.getEyePosition());
            want = Mth.clamp((float) -(Mth.atan2(d.y, Math.max(1.2, d.horizontalDistance())) * Mth.RAD_TO_DEG), -46, 38);
        } else if (!Float.isNaN(home)) want = home;
        else return;
        float by = (want - p.getXRot()) * (1f - (float) Math.exp(-(id >= 0 ? 9f : 12f) * dt));
        p.setXRot(p.getXRot() + by);
        p.xRotO += by;
        if (id < 0 && Math.abs(want - p.getXRot()) < 0.6f) home = Float.NaN;
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        Vec3 o = a.position(), f = c.fwd, rt = new Vec3(-f.z, 0, f.x), down = UP.scale(-1);
        float k = GojoFx.near(a);
        Vec3[] elbow = new Vec3[2];
        for (int s = 0; s < 2; s++) elbow[s] = GenosFx.elbow(a, s, o.add(rt.scale(s == 0 ? 0.4 : -0.4)).add(0, 1.0, 0).subtract(f.scale(0.3)));
        if (t == 1) {
            GojoFx.sound(level, o, SoundEvents.PISTON_EXTEND, 0.4f, 1.2f);
            GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.35f, 1.3f);
        }
        if (t < OFF) {
            // he loads himself: light running in to both elbows, the ground blown clean round him
            float u = t / (float) OFF;
            for (int s = 0; s < 2; s++) {
                GenosFx.bit(GenosFire.GLOW, elbow[s], (0.7f + 1.4f * u) * k, 0.5f * k, 0, 2.5f, 0.30f + 0.35f * u);
                for (int i = 0; i < 3; i++) {
                    Vec3 from = GojoFx.sph(r, 1).normalize().scale((0.8 + 0.4 * r.nextDouble()) * k);
                    GenosFx.bit(GenosFire.SPARK, elbow[s].add(from), 0.22f * k, 0.1f, r.nextFloat(), 4, 0.9f).wide(0.045f).vel(from.scale(-0.22), 0, 0);
                }
                GenosFx.sparks(r, elbow[s], down.subtract(f.scale(0.4)), 2 + (int) (4 * u), 0.22, 0.4, 0.10f);
            }
            if (t % 2 == 0) GenosFx.dust(level, r, o, UP, 3 + (int) (4 * u));
            if (t % 3 == 0) GenosFx.bit(GenosFire.RING, o.add(0, 0.07, 0), 2.4f, 0.5f, 0, 5, 0.25f + 0.35f * u).dir(UP);
            EffectsManager.rumble(0.12f + 0.26f * u);
            if (t == 5) GojoFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.45f, 1.7f);
        }
        if (t == OFF) {
            for (int s = 0; s < 2; s++) GenosFx.blast(r, elbow[s], down, 1.6f * k);
            Vec3 g = c.origin.add(0, 0.08, 0);
            GenosFx.bit(GenosFire.BURST, g.add(0, 0.3, 0), 0.9f * k, 2.6f * k, 0, 8, 0.95f);
            GenosFx.bit(GenosFire.GLOW, g, 5.0f, 6.5f, 0, 7, 0.7f).dir(UP);
            GenosFx.bit(GenosFire.RING, g, 0.6f, 6.0f, 0, 9, 0.9f).dir(UP);
            GenosFx.bit(GenosFire.RING, g, 0.4f, 3.6f, 1.5f, 8, 0.7f).dir(UP);
            for (int i = 0; i < 9; i++) GenosFx.smoke(r, g.add(GojoFx.sph(r, 0.6)), new Vec3(r.nextDouble() - 0.5, 0.05, r.nextDouble() - 0.5).scale(0.22), 0.7f * k, r.nextFloat() * 3, 20, 0.5f);
            GenosFx.sparks(r, g.add(0, 0.3, 0), UP.scale(0.4), 26, 0.34, 1.0, 0.14f);
            GenosFx.dust(level, r, c.origin, UP, 20);
            Distortion.add(g, UP, 0.6f, 5.0f, GojoFx.real(), 9, 0.9f);
            EffectsManager.groundFractureDark(level, c.origin, 1.7, false);
            EffectsManager.shakeOnly(c.origin, 0.8f, 7);
            GojoFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.1f, 0.65f);
            GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.4f);
        }
        if (t > OFF && t < HIT) {
            // what he leaves in the air below him
            GenosFx.sparks(r, o.add(0, 0.4, 0), down, 7, 0.30, 0.35, 0.11f);
            GenosFx.smoke(r, o.add(0, 0.2, 0), down.scale(0.05), 0.5f * k, 0, 16, 0.45f);
            if (t < 15) GenosFx.bit(GenosFire.RING, o.add(0, 0.3, 0), 0.4f * k, 2.2f * k, 0, 7, 0.65f).dir(UP);
            if (t == 14 || t == 17) GojoFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, t == 14 ? 0.8f : 0.6f);
        }
        if (t == HIT && v != null && a.distanceTo(v) < 4) kick(level, r, a, v, o, f, rt, k < 1 ? 0.42f : 1);
        if (t > HIT + 3 && !c.landed) {
            if (t % 2 == 0) GenosFx.steam(r, elbow[t / 2 % 2], UP.scale(0.03), 0.2f * k, 0, 14, 0.5f);
            if (a.onGround() || !level.noCollision(a, a.getBoundingBox().move(0, -0.3, 0))) {
                c.landed = true;
                GenosFx.dust(level, r, o, UP, 16);
                GenosFx.bit(GenosFire.RING, o.add(0, 0.08, 0), 0.5f, 3.8f, 0, 8, 0.6f).dir(UP);
                GenosFx.sparks(r, o.add(0, 0.15, 0), UP.scale(0.3), 10, 0.2, 1.0, 0.10f);
                EffectsManager.shakeOnly(o, 0.45f, 5);
                GojoFx.sound(level, o, dev.bgblades.registry.ModSounds.LAND_HEAVY.get(), 0.6f, 1.2f);
            }
        }
    }

    /** The shin through it, out of the turn: the flame goes on the way it is thrown, down and away. */
    private static void kick(ClientLevel level, RandomSource r, LivingEntity a, LivingEntity v, Vec3 o, Vec3 f, Vec3 rt, float k) {
        Vec3 p = GenosFx.foot(a, o.add(f.scale(1.0)).add(0, 0.95, 0)).lerp(v.position().add(0, 0.9, 0), 0.4), way = f.scale(0.7).add(0, -0.65, 0).subtract(rt.scale(0.25));
        // (the fire is behind the one he strikes, a moment later: the leg must be seen)
        Vec3 q = p.add(way.scale(1.35));
        GenosFx.bit(GenosFire.RING, p, 0.6f * k, 5.4f * k, 0, 10, 1).dir(way);
        GenosFx.bit(GenosFire.GLOW, p, 2.6f * k, 1.8f * k, 0, 5, 0.7f);
        GenosFx.sparks(r, p, way, 26, 0.40, 0.7, 0.16f);
        GenosFx.bit(GenosFire.BURST, q, 0.9f * k, 2.5f * k, 0.8f, 11, 1).vel(way.scale(0.13), 0, 0);
        GenosFx.bit(GenosFire.BURST, q.add(way.scale(0.9)), 0.9f * k, 3.0f * k, 1.6f, 11, 0.95f).vel(way.scale(0.18), 0, 0);
        GenosFx.bit(GenosFire.BURST, q.add(way.scale(2.0)), 0.7f * k, 2.4f * k, 2.6f, 10, 0.9f).vel(way.scale(0.20), 0, 0);
        GenosFx.bit(GenosFire.GLOW, q.add(way.scale(0.6)), 6.5f * k, 5.0f * k, 0.8f, 9, 0.9f);
        GenosFx.bit(GenosFire.RING, q, 0.5f * k, 4.0f * k, 1.5f, 9, 0.85f).dir(way);
        for (int i = 0; i < 11; i++) {
            Vec3 out = way.scale(1.3).add(GojoFx.sph(r, 0.9));
            GenosFx.bit(GenosFire.JET, q.add(out.normalize().scale(0.15)), 1.2f * k, (2.2f + 1.2f * r.nextFloat()) * k, 0.8f + r.nextFloat(), 6 + r.nextInt(4), 0.95f).dir(out).wide(0.34f);
        }
        GenosFx.sparks(r, q, way, 40, 0.50, 0.6, 0.20f);
        for (int i = 0; i < 12; i++) GenosFx.smoke(r, q.add(GojoFx.sph(r, 1.0)), way.scale(0.05).add(GojoFx.sph(r, 0.12)), 0.9f * k, 5 + r.nextFloat() * 5, 26, 0.55f);
        GenosFx.shimmer(p, 30);
        Distortion.add(p, way, 1.0f, 6.0f, GojoFx.real(), 11, 1f);
        EffectsManager.shakeOnly(p, 1.2f, 10);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.0f, 0.9f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.3f, 0.5f);
        GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.1f, 0.6f);
        GojoFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.5f, 0.7f);
        GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.22f, 1.1f);
        GenosFx.thrown(v.getId());
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run == null ? "" : " rise t=" + run.t;
    }
}
