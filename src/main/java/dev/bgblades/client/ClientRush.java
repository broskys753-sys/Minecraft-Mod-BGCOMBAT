package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.BloodStains;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.RushSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 3 - impale rush, on the clients: the stance, the rush along the look (the local player's movement, with
 * vanilla physics), the black trail behind the runner, the catch and the blood, the body held on the blade (its
 * impaled animation), and the throw. The local client also reports the catch: its blade meeting a body.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientRush {
    private static final class State {
        int phase = RushSystem.START;
        int targetId = -1;
        /** The local runner has reported a body this rush (once: the server answers, or ignores it). */
        boolean reported;
        long since;
        Vec3 fwd = new Vec3(0, 0, 1);
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientRush() {}

    /** Any part of the rush is on (the stance, the run, the catch, the throw). */
    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    /** The body held on the blade: nothing moves it but the blade. */
    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && (s.phase == RushSystem.CATCH || s.phase == RushSystem.SHAKE)) return true;
        return false;
    }

    /** The local player is running (before and after the catch): the rush drives the movement. */
    public static boolean isRunning(Entity e) {
        if (e == null) return false;
        State s = STATES.get(e.getId());
        return s != null && (s.phase == RushSystem.RUN || s.phase == RushSystem.CATCH);
    }

    public static void resetCooldown() {
        readyAt = 0;
    }

    public static int cooldownLeft() {
        return (int) Math.max(0, readyAt - ticks);
    }

    public static float cooldownFraction() {
        return Mth.clamp(cooldownLeft() / (float) Math.max(1, cooldownTotal), 0f, 1f);
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    /** The way the body faces, flat. */
    private static Vec3 facing(float yawDeg) {
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 chest(Entity t) {
        return t.position().add(0, t.getBbHeight() * 0.6, 0);
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.RushMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (attacker == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == RushSystem.START) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == RushSystem.END) {
            STATES.remove(m.attackerId());
            // the goring sprint off (cut short: stunned, or the rush ended without the shake)
            if (attacker instanceof LivingEntity a && AnimationSystem.current(a) == CombatAction.RUSH_RUN) AnimationSystem.stopAction(a);
            return;
        }
        State s = STATES.computeIfAbsent(m.attackerId(), k -> new State());
        s.phase = m.phase();
        s.since = ticks;
        if (m.phase() == RushSystem.START) {
            s.fwd = new Vec3(m.dx(), m.dy(), m.dz());
            s.targetId = -1;
            s.reported = false;
        }
        if (target != null) s.targetId = target.getId();
        if (!(attacker instanceof LivingEntity a)) return;
        switch (m.phase()) {
            case RushSystem.START -> {
                sound(level, a.position(), SoundEvents.ARMOR_EQUIP_IRON, 0.8f, 0.6f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.8f, 0.6f);
            }
            case RushSystem.RUN -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.5f);
                if (a instanceof Player) AnimationSystem.playAction(a, CombatAction.RUSH_RUN);
            }
            case RushSystem.CATCH -> {
                if (target instanceof LivingEntity t) {
                    Vec3 c = chest(t);
                    BladeFx.spray(level, c, s.fwd.add(0, 0.2, 0).normalize(), 18, 0.28);
                    BladeFx.bleed(level, c, 6);
                    sound(level, c, SoundEvents.TRIDENT_HIT, 1.0f, 0.7f);
                    sound(level, c, SoundEvents.SLIME_SQUISH, 0.8f, 0.6f);
                    if (t instanceof Player) AnimationSystem.playAction(t, CombatAction.RUSH_IMPALED);
                    if (t == mc.player) BloodScreen.splash(0.5f);
                }
            }
            case RushSystem.SHAKE -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.9f, 0.7f);
                // the feet dug in: the run stops in a short skid instead of sliding on
                if (a == mc.player) a.setDeltaMovement(a.getDeltaMovement().multiply(0.25, 1, 0.25));
            }
            case RushSystem.THROW -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.55f);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.7f);
                if (target instanceof LivingEntity t && t == mc.player) EffectsManager.shakeHard(0.6f, 6);
            }
            default -> {
            }
        }
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        ticks++;
        CombatConfig cfg = CombatConfig.get();
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ae = level.getEntity(en.getKey());
            if (!(ae instanceof LivingEntity a) || ticks - s.since > 20L * (cfg.rushRunTicks + cfg.rushShakeTicks + 40)) {
                it.remove();
                continue;
            }
            if (s.phase == RushSystem.RUN || s.phase == RushSystem.CATCH) {
                trail(level, a);
                if (a == mc.player) drive(mc, a, s, cfg);
            }
            Entity te = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            if (te instanceof LivingEntity t && (s.phase == RushSystem.CATCH || s.phase == RushSystem.SHAKE)) {
                if ((ticks - s.since) % 3 == 0) BladeFx.bleed(level, chest(t), 1);
                if (t != mc.player) place(a, t, s, cfg);
            }
        }
    }

    private static final net.minecraft.core.particles.DustParticleOptions INK =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.02f, 0.02f, 0.025f), 1.6f);
    private static final net.minecraft.core.particles.DustParticleOptions INK_BIG =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.0f, 0.0f, 0.0f), 2.6f);

    /**
     * The black trail: a continuous streak of black dust filling the stretch the runner covered this tick, the height
     * of his body (thicker at the trunk), with a little dark smoke rising from it.
     */
    private static void trail(ClientLevel level, LivingEntity a) {
        Vec3 now = a.position(), was = new Vec3(a.xo, a.yo, a.zo);
        double len = now.distanceTo(was);
        int steps = Mth.clamp((int) Math.ceil(len / 0.18), 1, 8);
        double h = a.getBbHeight();
        for (int i = 0; i < steps; i++) {
            Vec3 p = was.lerp(now, (i + level.random.nextDouble()) / steps);
            double y = h * (0.15 + 0.7 * level.random.nextDouble());
            double jx = (level.random.nextDouble() - 0.5) * 0.35, jz = (level.random.nextDouble() - 0.5) * 0.35;
            level.addParticle(INK, p.x + jx, p.y + y, p.z + jz, 0, 0, 0);
            level.addParticle(INK_BIG, p.x - jx * 0.5, p.y + h * (0.4 + 0.25 * level.random.nextDouble()), p.z - jz * 0.5, 0, 0, 0);
        }
        if (level.random.nextInt(3) == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, was.x, was.y + h * 0.5, was.z, 0, 0.02, 0);
    }

    /**
     * Head yaw (degrees, + = left) of rush_shake by tick: the body on the blade is swung with the head, and leaves it
     * at the throw (t5).
     */
    private static final float[] SHAKE_YAW = {0f, 20f, 38f, -2f, -42f, -24f};

    private static float shakeYaw(float t) {
        if (t <= 0) return 0f;
        if (t >= SHAKE_YAW.length - 1) return SHAKE_YAW[SHAKE_YAW.length - 1];
        int i = (int) t;
        return Mth.lerp(t - i, SHAKE_YAW[i], SHAKE_YAW[i + 1]);
    }

    /** Where the blade holds the body, for the runner at (x, z) facing yaw, tick t of the phase. */
    private static Vec3 holdSpot(double x, double y, double z, float yaw, float shakeT, boolean shaking, CombatConfig cfg) {
        Vec3 f = facing(yaw);
        if (shaking) {
            float hy = shakeYaw(shakeT) * Mth.DEG_TO_RAD;
            Vec3 left = new Vec3(f.z, 0, -f.x); // facing (-sin, cos) -> left (cos, sin)
            f = f.scale(Mth.cos(hy)).add(left.scale(Mth.sin(hy)));
        }
        return new Vec3(x, y, z).add(f.scale(cfg.rushHoldForward)).add(0, cfg.rushHoldLift, 0);
    }

    /**
     * The body on the blade, placed on this client from the runner's own positions (this tick and the last, so it is
     * drawn interpolated with him): the server's hold lags the runner by the ping, which would leave it behind the head.
     */
    private static void place(LivingEntity a, LivingEntity t, State s, CombatConfig cfg) {
        boolean shaking = s.phase == RushSystem.SHAKE;
        float st = ticks - s.since;
        Vec3 now = holdSpot(a.getX(), a.getY(), a.getZ(), a.getYRot(), st, shaking, cfg);
        Vec3 then = holdSpot(a.xo, a.yo, a.zo, a.yRotO, st - 1, shaking, cfg);
        t.setPos(now.x, now.y, now.z);
        t.xo = t.xOld = then.x;
        t.yo = t.yOld = then.y;
        t.zo = t.zOld = then.z;
        t.setDeltaMovement(Vec3.ZERO);
        // facing the runner
        float yaw = (float) (Mth.atan2(a.getZ() - now.z, a.getX() - now.x) * Mth.RAD_TO_DEG) - 90f;
        t.setYRot(yaw);
        t.yRotO = yaw;
        t.yBodyRot = t.yBodyRotO = yaw;
        t.yHeadRot = t.yHeadRotO = yaw;
    }

    /** The local runner: full speed along the look until the rush ends; the blade reports what it runs into. */
    private static void drive(Minecraft mc, LivingEntity a, State s, CombatConfig cfg) {
        LocalPlayer p = mc.player;
        Vec3 f = facing(p.getYRot());
        p.setDeltaMovement(f.x * cfg.rushSpeed, p.getDeltaMovement().y, f.z * cfg.rushSpeed);
        // a block in the way: hop it instead of grinding to a stop against it
        if (p.horizontalCollision && p.onGround()) p.jumpFromGround();
        if (s.reported) return;
        // a body within reach ahead, in a strip as wide as the blade's edge reaches: measured on the ground plane
        // from the runner's feet (a body already overlapping him counts)
        Vec3 from = a.position();
        LivingEntity best = null;
        double bestAlong = Double.MAX_VALUE;
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(cfg.rushReach + 1.0),
                e -> e != a && e.isAlive() && e.isAttackable() && !e.isSpectator())) {
            Vec3 d = e.position().subtract(from);
            double along = d.x * f.x + d.z * f.z;
            double across = Math.abs(d.x * f.z - d.z * f.x);
            double halfWidth = e.getBbWidth() * 0.5 + 0.5;
            if (along < -halfWidth || along > cfg.rushReach + e.getBbWidth() * 0.5 || across > halfWidth) continue;
            if (along < bestAlong) {
                bestAlong = along;
                best = e;
            }
        }
        if (best != null) {
            s.reported = true;
            NetworkManager.sendToServer(new NetworkManager.RushHitMsg(best.getId(), 0));
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
