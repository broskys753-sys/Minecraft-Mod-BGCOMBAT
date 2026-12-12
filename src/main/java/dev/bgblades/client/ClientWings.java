package dev.bgblades.client;

import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.PhotonFx;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.WingsSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Ability 4 - the dark wings, on the client: how the wings stand (unfurling out of his back, raised for the beat,
 * beating in flight, folded back in the dive, slammed out on the landing and folded away), the flight clip that fits
 * how he moves (hovering, forward, back, banking left / right), his own rise and dive (his client moves him), and the
 * darkness: black mist and violet sparks off the wings, the black cloud trail behind him in the air, the ground
 * broken where he lands. Also the cooldown for the HUD, and who must not be moved by the keys.
 */
public final class ClientWings {
    private static final class State {
        int phase = WingsSystem.SPROUT;
        long since;
        Vec3 dive = new Vec3(0, -1, 0);
        boolean hitSent;
        CombatAction clip = CombatAction.WINGS_SPROUT, want;
        int wantFor;
        float lastBeat;
        double launchDone;
    }

    /** How the wings stand: size 0..1, spread 0 (folded) .. 1, beat angle (deg, + = raised), swept back (deg). */
    public record WingPose(float scale, float spread, float flap, float sweep) {}

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientWings() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    /** In free flight (G again dives). */
    public static boolean isFlying(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s != null && s.phase == WingsSystem.FLY;
    }

    /** Sprouting, rising, diving, landing: the keys do not move him. */
    public static boolean isLocked(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s != null && s.phase != WingsSystem.FLY;
    }

    public static int phaseOf(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s == null ? -1 : s.phase;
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

    public static void clear() {
        STATES.clear();
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    private static Vec3 back(Entity e) {
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(Mth.sin(yaw), 0, -Mth.cos(yaw));
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.WingsMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            if (m.phase() == WingsSystem.END) {
                cooldownTotal = Math.max(1, m.cooldown());
                readyAt = ticks + m.cooldown();
            }
        }
        if (m.phase() == WingsSystem.END) {
            STATES.remove(m.ownerId());
            return;
        }
        if (!(owner instanceof LivingEntity a)) return;
        State s = STATES.computeIfAbsent(m.ownerId(), k -> new State());
        s.phase = m.phase();
        s.since = ticks;
        RandomSource r = level.random;
        Vec3 chest = a.position().add(0, a.getBbHeight() * 0.65, 0);
        switch (m.phase()) {
            case WingsSystem.SPROUT -> {
                s.clip = CombatAction.WINGS_SPROUT;
                sound(level, chest, SoundEvents.WARDEN_HEARTBEAT, 1.0f, 0.7f);
                EffectsManager.later(9, () -> sprouted(level, a));
            }
            case WingsSystem.LAUNCH -> {
                s.clip = CombatAction.WINGS_LAUNCH;
                s.launchDone = 0;
                Vec3 feet = a.position();
                PhotonFx.shockwave(feet.add(0, 0.1, 0), new Vec3(0, 1, 0), 3.5);
                dust(level, feet, r, 26, 2.4);
                for (int i = 0; i < 26; i++) {
                    Vec3 p = feet.add(BladeFx.sphere(r, 1.2)).add(0, 0.2, 0);
                    Vec3 v = new Vec3(p.x - feet.x, 0, p.z - feet.z).scale(0.25).add(0, 0.02, 0);
                    BladeFx.add(level, ModParticles.WING_CLOUD.get(), p, v);
                }
                sound(level, feet, SoundEvents.ENDER_DRAGON_FLAP, 1.4f, 0.7f);
                sound(level, feet, SoundEvents.GENERIC_EXPLODE, 0.35f, 1.4f);
                EffectsManager.shake(feet, 0.8f, 8);
            }
            case WingsSystem.FLY -> s.clip = CombatAction.WINGS_HOVER;
            case WingsSystem.DIVE -> {
                s.clip = CombatAction.WINGS_DIVE;
                s.hitSent = false;
                if (m.v() != null) s.dive = m.v();
                sound(level, chest, SoundEvents.PHANTOM_SWOOP, 1.2f, 0.6f);
                sound(level, chest, SoundEvents.ENDER_DRAGON_FLAP, 1.0f, 1.2f);
                PhotonFx.dark(chest, 1.2f);
            }
            case WingsSystem.IMPACT -> {
                s.clip = CombatAction.WINGS_LAND;
                Vec3 at = m.v() != null ? m.v() : a.position();
                impact(level, at, r, mc);
            }
            default -> { }
        }
    }

    /** The wings tear out of his back: black mist and violet sparks burst out of it. */
    private static void sprouted(ClientLevel level, LivingEntity a) {
        if (a.isRemoved()) return;
        RandomSource r = level.random;
        Vec3 bk = a.position().add(0, a.getBbHeight() * 0.72, 0).add(back(a).scale(0.3));
        for (int i = 0; i < 30; i++) {
            Vec3 v = BladeFx.sphere(r, 0.18).add(back(a).scale(0.12));
            BladeFx.add(level, ModParticles.POISON_MIST.get(), bk.add(BladeFx.sphere(r, 0.3)), v);
        }
        for (int i = 0; i < 18; i++) BladeFx.add(level, ModParticles.VOID_SPARK.get(), bk.add(BladeFx.sphere(r, 0.4)), BladeFx.sphere(r, 0.25));
        BladeFx.spray(level, bk, back(a).add(0, 0.4, 0), 10, 0.25);
        PhotonFx.dark(bk, 1.4f);
        sound(level, bk, SoundEvents.ENDER_DRAGON_FLAP, 1.2f, 0.9f);
        sound(level, bk, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 1.0f, 0.5f);
        sound(level, bk, SoundEvents.WITHER_SHOOT, 0.4f, 0.5f);
        EffectsManager.shake(bk, 0.5f, 6);
    }

    /** The ground breaks where he lands. */
    private static void impact(ClientLevel level, Vec3 at, RandomSource r, Minecraft mc) {
        double R = CombatConfig.get().wingsImpactRadius;
        EffectsManager.groundFractureAt(level, at, R);
        PhotonFx.impact(at, R);
        PhotonFx.shockwave(at.add(0, 0.15, 0), new Vec3(0, 1, 0), R * 1.5);
        PhotonFx.flash(at.add(0, 0.6, 0), 1.6f);
        PhotonFx.dark(at.add(0, 0.5, 0), 2.0f);
        dust(level, at, r, 80, R);
        for (int i = 0; i < 50; i++) {
            Vec3 p = at.add((r.nextDouble() - 0.5) * 2 * R * 0.6, 0.2 + r.nextDouble() * 0.6, (r.nextDouble() - 0.5) * 2 * R * 0.6);
            Vec3 v = new Vec3(p.x - at.x, 0, p.z - at.z).scale(0.12).add(0, 0.03 + r.nextDouble() * 0.06, 0);
            BladeFx.add(level, ModParticles.WING_CLOUD.get(), p, v);
        }
        for (int i = 0; i < 24; i++) BladeFx.add(level, ModParticles.VOID_SPARK.get(), at.add(BladeFx.sphere(r, 0.8)).add(0, 0.4, 0), BladeFx.sphere(r, 0.5).add(0, 0.25, 0));
        sound(level, at, SoundEvents.GENERIC_EXPLODE, 1.2f, 0.7f);
        sound(level, at, SoundEvents.ANVIL_LAND, 0.7f, 0.45f);
        sound(level, at, SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 0.8f);
        sound(level, at, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.2f, 0.7f);
        EffectsManager.shake(at, 2.0f, 14);
    }

    private static void dust(ClientLevel level, Vec3 at, RandomSource r, int n, double radius) {
        BlockState ground = level.getBlockState(BlockPos.containing(at.x, at.y - 0.3, at.z));
        if (ground.isAir()) ground = level.getBlockState(BlockPos.containing(at.x, at.y - 1.2, at.z));
        if (ground.isAir()) return;
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = r.nextDouble() * radius;
            Vec3 p = at.add(Math.cos(a) * d, 0.15, Math.sin(a) * d);
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.x, p.y, p.z,
                    Math.cos(a) * 0.25, 0.25 + r.nextDouble() * 0.45, Math.sin(a) * 0.25);
        }
    }

    // ================================================================== the wings' pose
    /** How the wings of e stand now, or null (no wings). */
    public static WingPose pose(Entity e, float partial) {
        State s = e == null ? null : STATES.get(e.getId());
        if (s == null) return null;
        CombatConfig cfg = CombatConfig.get();
        float t = (ticks - s.since) + partial;
        float time = ticks + partial;
        switch (s.phase) {
            case WingsSystem.SPROUT -> {
                float k = Mth.clamp((t - 6f) / 8f, 0f, 1f);
                k = k * k * (3f - 2f * k);
                if (k <= 0f) return null;
                return new WingPose(k, 0.25f + 0.75f * k, 25f + 15f * Mth.sin(time * 0.6f) * k, 20f * (1 - k));
            }
            case WingsSystem.POSE -> {
                float k = Mth.clamp(t / cfg.wingsPoseTicks, 0f, 1f);
                return new WingPose(1f, 1f, 30f + 45f * k, -5f * k);
            }
            case WingsSystem.LAUNCH -> {
                // one huge beat down, then up again
                float f = t < 2.5f ? Mth.lerp(t / 2.5f, 75f, -60f) : Mth.lerp(Mth.clamp((t - 2.5f) / 7f, 0f, 1f), -60f, 25f);
                return new WingPose(1f, 1f, f, 0f);
            }
            case WingsSystem.FLY -> {
                float w = switch (s.clip) {
                    case WINGS_FLY_FWD -> 0.58f;
                    case WINGS_HOVER -> 0.42f;
                    default -> 0.5f;
                };
                float amp = s.clip == CombatAction.WINGS_FLY_FWD ? 34f : 42f;
                float sweep = s.clip == CombatAction.WINGS_FLY_FWD ? 22f : s.clip == CombatAction.WINGS_FLY_BACK ? -10f : 4f;
                return new WingPose(1f, s.clip == CombatAction.WINGS_FLY_FWD ? 0.85f : 1f, 12f + amp * Mth.sin(time * w + e.getId()), sweep);
            }
            case WingsSystem.DIVE -> {
                return new WingPose(1f, 0.32f, -12f + 3f * Mth.sin(time * 2.1f), 42f);
            }
            case WingsSystem.IMPACT -> {
                if (t < 4f) return new WingPose(1f, 1f, Mth.lerp(t / 4f, -20f, -45f), -6f);
                float k = Mth.clamp((t - 5f) / 10f, 0f, 1f);
                return new WingPose(1f - k, 1f - 0.7f * k, -45f + 70f * k, 20f * k);
            }
            default -> {
                return null;
            }
        }
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) return;
        CombatConfig cfg = CombatConfig.get();
        RandomSource r = level.random;
        for (Map.Entry<Integer, State> en : STATES.entrySet()) {
            Entity e = level.getEntity(en.getKey());
            if (!(e instanceof LivingEntity a)) continue;
            State s = en.getValue();
            long t = ticks - s.since;
            boolean local = a == mc.player;
            Vec3 vel = local ? a.getDeltaMovement() : new Vec3(a.getX() - a.xo, a.getY() - a.yo, a.getZ() - a.zo);
            // his own client moves him: the rise, the dive
            if (local && a instanceof Player p) {
                if (s.phase == WingsSystem.LAUNCH && t < cfg.wingsLaunchTicks) {
                    double k1 = (t + 1) / (double) cfg.wingsLaunchTicks;
                    double want = cfg.wingsRise * (1 - (1 - k1) * (1 - k1));
                    p.setDeltaMovement(0, want - s.launchDone, 0);
                    s.launchDone = want;
                } else if (s.phase == WingsSystem.LAUNCH) {
                    p.setDeltaMovement(0, 0, 0);
                } else if (s.phase == WingsSystem.FLY) {
                    if (!p.getAbilities().flying) p.getAbilities().flying = true;
                } else if (s.phase == WingsSystem.DIVE && !s.hitSent) {
                    if (t > 1 && (p.onGround() || p.horizontalCollision || p.verticalCollision)) {
                        s.hitSent = true;
                        p.setDeltaMovement(Vec3.ZERO);
                        NetworkManager.sendToServer(new NetworkManager.WingsHitMsg(p.getX(), p.getY(), p.getZ()));
                    } else {
                        p.setDeltaMovement(s.dive.scale(cfg.wingsDiveSpeed));
                    }
                    p.fallDistance = 0;
                } else if (s.phase == WingsSystem.DIVE || s.phase == WingsSystem.IMPACT) {
                    p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
                }
            }
            // in flight: the clip that fits how he moves
            if (s.phase == WingsSystem.FLY) flightClip(a, s, vel);
            // the beats: a whoosh on each downstroke
            WingPose wp = pose(a, 0f);
            if (wp != null) {
                float beat = wp.flap();
                if (s.phase == WingsSystem.FLY && s.lastBeat > 30f && beat <= 30f && beat < s.lastBeat)
                    sound(level, a.position().add(0, 1.2, 0), SoundEvents.ENDER_DRAGON_FLAP, local ? 0.55f : 0.8f, 1.25f + r.nextFloat() * 0.1f);
                s.lastBeat = beat;
            }
            // darkness off the wings
            if (wp != null && wp.scale() > 0.3f) {
                Vec3 tip = WingsRenderer.edge(a, r);
                if (tip != null) {
                    BladeFx.add(level, ModParticles.POISON_MIST.get(), tip, BladeFx.sphere(r, 0.02).add(0, -0.01, 0));
                    if (r.nextInt(3) == 0) BladeFx.add(level, ModParticles.VOID_SPARK.get(), tip, BladeFx.sphere(r, 0.04));
                }
            }
            // the black cloud trail behind him, flying and diving
            double speed = vel.length();
            Vec3 body = a.position().add(0, a.getBbHeight() * 0.5, 0);
            if (s.phase == WingsSystem.DIVE) {
                Vec3 step = s.dive.scale(-cfg.wingsDiveSpeed);
                for (int i = 0; i < 7; i++) {
                    Vec3 p = body.add(step.scale(r.nextDouble())).add(BladeFx.sphere(r, 0.35));
                    BladeFx.add(level, ModParticles.WING_CLOUD.get(), p, BladeFx.sphere(r, 0.03));
                }
                if (t % 3 == 0) PhotonFx.dark(body.add(step.scale(0.5)), 0.8f);
            } else if ((s.phase == WingsSystem.FLY || s.phase == WingsSystem.LAUNCH) && speed > 0.1) {
                Vec3 behind = vel.normalize().scale(-0.8);
                int n = speed > 0.5 ? 4 : 2;
                for (int i = 0; i < n; i++) {
                    Vec3 p = body.add(behind).subtract(vel.scale(r.nextDouble())).add(BladeFx.sphere(r, 0.3));
                    BladeFx.add(level, ModParticles.WING_CLOUD.get(), p, BladeFx.sphere(r, 0.015));
                }
            }
        }
    }

    /** Hovering, forward, back, banking left / right: from how he moves relative to where he faces (a little patience
     *  before switching, so the clips do not flicker). */
    private static void flightClip(LivingEntity a, State s, Vec3 vel) {
        float yaw = a.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        double f = vel.dot(fwd), rr = vel.dot(right);
        CombatAction want;
        if (Math.hypot(f, rr) < 0.05) want = CombatAction.WINGS_HOVER;
        else if (Math.abs(f) >= Math.abs(rr)) want = f > 0 ? CombatAction.WINGS_FLY_FWD : CombatAction.WINGS_FLY_BACK;
        else want = rr > 0 ? CombatAction.WINGS_FLY_RIGHT : CombatAction.WINGS_FLY_LEFT;
        if (want == s.clip) {
            s.want = null;
            return;
        }
        if (want != s.want) {
            s.want = want;
            s.wantFor = 0;
        }
        if (++s.wantFor >= 3) {
            s.clip = want;
            s.want = null;
            AnimationSystem.playAction(a, want);
        }
    }
}
