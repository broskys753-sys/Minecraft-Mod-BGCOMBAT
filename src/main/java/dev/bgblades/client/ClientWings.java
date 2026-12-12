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
        double launchDone;
        /** The beat: its phase (radians; 0 = wings at the top, pi = at the bottom) and speed (radians/tick). */
        double phi, omega;
        int beats;
        /** In flight the wings follow how he moves, smoothly: beat size, middle angle, swept back, folded, banked
         *  (deg, + = the right wing lower), beat speed. */
        double fAmp = 46, fBias = 10, fSweep = 3, fFold = 0, fRoll = 0, fOmega = 0.36;
    }

    /** How the wings stand: size 0..1, folded 0..1 (1 = swept back along the body), the beat (phase in radians,
     *  amplitude and middle angle in degrees, + = raised; angle = bias + amp cos phi), swept back (deg). */
    public record WingPose(float scale, float fold, float phi, float amp, float bias, float sweep, float roll) {}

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
                for (int i = 0; i < 24; i++) {
                    double ang = i * Math.PI * 2 / 24;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    BladeFx.add(level, ModParticles.SHADOW_TRAIL.get(), feet.add(d.scale(0.4)).add(0, 0.15, 0), d.scale(0.35));
                }
                dust(level, feet, r, 26, 2.4);
                for (int i = 0; i < 26; i++) {
                    Vec3 p = feet.add(BladeFx.sphere(r, 1.2)).add(0, 0.2, 0);
                    Vec3 v = new Vec3(p.x - feet.x, 0, p.z - feet.z).scale(0.25).add(0, 0.02, 0);
                    BladeFx.add(level, ModParticles.WING_CLOUD.get(), p, v);
                }
                sound(level, feet, SoundEvents.ENDER_DRAGON_FLAP, 1.4f, 0.7f);
                featherBurst(level, feet.add(0, 1.4, 0), r, 30, 1.4);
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
        featherBurst(level, bk, r, 45, 0.6);
        BladeFx.spray(level, bk, back(a).add(0, 0.4, 0), 10, 0.25);
        sound(level, bk, SoundEvents.ENDER_DRAGON_FLAP, 1.2f, 0.9f);
        sound(level, bk, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 1.0f, 0.5f);
        sound(level, bk, SoundEvents.WITHER_SHOOT, 0.4f, 0.5f);
        EffectsManager.shake(bk, 0.5f, 6);
    }

    /** The ground breaks where he lands. */
    private static void impact(ClientLevel level, Vec3 at, RandomSource r, Minecraft mc) {
        double R = CombatConfig.get().wingsImpactRadius;
        dust(level, at, r, 80, R);
        EffectsManager.groundFractureDark(level, at, R);
        // no light: a black flash and rings of black smoke rolling out
        for (int i = 0; i < 5; i++) BladeFx.add(level, ModParticles.DARK_FLASH.get(), at.add(BladeFx.sphere(r, 0.6)).add(0, 0.5, 0), Vec3.ZERO);
        for (int k = 0; k < 3; k++) {
            final int kk = k;
            EffectsManager.later(k * 3, () -> {
                for (int i = 0; i < 36; i++) {
                    double ang = i * Math.PI * 2 / 36;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    BladeFx.add(level, kk == 1 ? ModParticles.SHADOW_TRAIL.get() : ModParticles.WING_CLOUD.get(), at.add(d.scale(0.5)).add(0, 0.2, 0),
                            d.scale(0.55 - 0.12 * kk).add(0, 0.02, 0));
                }
            });
        }
        for (int i = 0; i < 50; i++) {
            Vec3 p = at.add((r.nextDouble() - 0.5) * 2 * R * 0.6, 0.2 + r.nextDouble() * 0.6, (r.nextDouble() - 0.5) * 2 * R * 0.6);
            Vec3 v = new Vec3(p.x - at.x, 0, p.z - at.z).scale(0.12).add(0, 0.03 + r.nextDouble() * 0.06, 0);
            BladeFx.add(level, ModParticles.WING_CLOUD.get(), p, v);
        }
        featherBurst(level, at.add(0, 1.0, 0), r, 40, 1.2);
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
        // the broken ground of an earlier blow (Epic Fight's fracture) has no particle texture: dirt instead
        if (!"minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(ground.getBlock()).getNamespace()))
            ground = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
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
        float phi = (float) (s.phi + s.omega * partial);
        switch (s.phase) {
            case WingsSystem.SPROUT -> {
                // they tear out folded, swell, and open
                float k = Mth.clamp((t - 6f) / 9f, 0f, 1f);
                k = k * k * (3f - 2f * k);
                if (k <= 0f) return null;
                return new WingPose(k, 1f - 0.9f * k, phi, 14f * k, 22f, 8f * (1 - k), 0f);
            }
            case WingsSystem.POSE -> {
                float k = Mth.clamp(t / cfg.wingsPoseTicks, 0f, 1f);
                return new WingPose(1f, 0.12f + 0.1f * k, 0f, 0f, 30f + 32f * k, -4f * k, 0f);
            }
            case WingsSystem.LAUNCH -> {
                // one huge beat: down hard in 3 ticks, then up again
                float p = t < 3f ? (float) Math.PI * t / 3f : (float) Math.PI * (1f + Mth.clamp((t - 3f) / 7f, 0f, 1f));
                return new WingPose(1f, 0f, p, 66f, 2f, 0f, 0f);
            }
            case WingsSystem.FLY -> {
                return new WingPose(1f, (float) s.fFold, phi, (float) s.fAmp, (float) s.fBias, (float) s.fSweep, (float) s.fRoll);
            }
            case WingsSystem.DIVE -> {
                return new WingPose(1f, 1f, phi, 3f, -12f, 6f, 0f);
            }
            case WingsSystem.IMPACT -> {
                if (t < 4f) return new WingPose(1f, 0f, 0f, 0f, Mth.lerp(t / 4f, -15f, -42f), -6f, 0f);
                float k = Mth.clamp((t - 5f) / 10f, 0f, 1f);
                return new WingPose(1f - k, k, 0f, 0f, -42f + 50f * k, 8f * k, 0f);
            }
            default -> {
                return null;
            }
        }
    }

    /** The beat's speed (radians/tick) for how he moves. */
    private static double omega(State s) {
        return switch (s.phase) {
            case WingsSystem.SPROUT -> 0.4;
            case WingsSystem.FLY -> s.fOmega;
            case WingsSystem.DIVE -> 1.9;
            default -> 0;
        };
    }

    /** A downstroke starts: a gust pushed down off the wings, black feathers shaken loose, the whoosh. */
    private static void beat(ClientLevel level, LivingEntity a, RandomSource r, boolean local) {
        sound(level, a.position().add(0, 1.2, 0), SoundEvents.ENDER_DRAGON_FLAP, local ? 0.55f : 0.8f, 1.15f + r.nextFloat() * 0.15f);
        for (int i = 0; i < 3; i++) {
            Vec3 p = WingsRenderer.edge(a, r);
            if (p != null) BladeFx.add(level, ModParticles.CROW_FEATHER.get(), p, BladeFx.sphere(r, 0.05).add(0, -0.03, 0));
        }
        for (int i = 0; i < 6; i++) {
            Vec3 p = WingsRenderer.edge(a, r);
            if (p != null) BladeFx.add(level, ModParticles.WING_CLOUD.get(), p, new Vec3(0, -0.12 - r.nextDouble() * 0.08, 0).add(BladeFx.sphere(r, 0.03)));
        }
        // the downstroke's gust: a ring of black smoke pushed out under him
        Vec3 c = a.position().add(0, -0.2, 0);
        for (int i = 0; i < 14; i++) {
            double ang = i * Math.PI * 2 / 14;
            Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            BladeFx.add(level, ModParticles.SHADOW_TRAIL.get(), c.add(d.scale(0.5)), d.scale(0.22).add(0, -0.08, 0));
        }
    }

    /** A burst of black feathers (and blue sparks) around a point. */
    private static void featherBurst(ClientLevel level, Vec3 at, RandomSource r, int n, double spread) {
        for (int i = 0; i < n; i++) {
            BladeFx.add(level, ModParticles.CROW_FEATHER.get(), at.add(BladeFx.sphere(r, spread)), BladeFx.sphere(r, 0.22).add(0, 0.08, 0));
            if (i % 3 == 0) BladeFx.add(level, ModParticles.VOID_SPARK.get(), at.add(BladeFx.sphere(r, spread)), BladeFx.sphere(r, 0.2));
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
            // in flight the wings follow how he moves (smoothly): gliding when fast or sinking, beating hard to climb,
            // swept back with speed, banked into a sideways turn
            if (s.phase == WingsSystem.FLY) {
                float yaw = a.getYRot() * Mth.DEG_TO_RAD;
                Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), rt = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
                double sf = Mth.clamp(vel.dot(fwd) / 0.6, 0, 1), sb = Mth.clamp(-vel.dot(fwd) / 0.4, 0, 1);
                double side = Mth.clamp(vel.dot(rt) / 0.45, -1, 1);
                double climb = Mth.clamp(vel.y / 0.3, 0, 1), sink = Mth.clamp(-vel.y / 0.3, 0, 1);
                double kS = 0.14;
                s.fAmp += (46 - 16 * sf + 14 * climb - 24 * sink + 4 * sb - s.fAmp) * kS;
                s.fBias += (10 - 6 * sf + 14 * sink - s.fBias) * kS;
                s.fSweep += (3 + 26 * sf - 12 * sb - s.fSweep) * kS;
                s.fFold += (0.04 + 0.16 * sf - s.fFold) * kS;
                s.fRoll += (22 * side - s.fRoll) * kS;
                s.fOmega += (Math.max(0.2, 0.34 + 0.05 * sf + 0.1 * climb - 0.12 * sink) - s.fOmega) * kS;
            }
            // the beat runs on; each downstroke a gust and loose feathers
            double om = omega(s);
            s.omega = om;
            if (s.phase == WingsSystem.LAUNCH) s.phi = 0;
            s.phi += om;
            int beats = (int) Math.floor(s.phi / (Math.PI * 2));
            if (beats != s.beats) {
                s.beats = beats;
                if (s.phase == WingsSystem.FLY) beat(level, a, r, local);
            }
            WingPose wp = pose(a, 0f);
            // a feather drifting off now and then
            if (wp != null && wp.scale() > 0.5f && r.nextInt(s.phase == WingsSystem.DIVE ? 1 : 3) == 0) {
                Vec3 p = WingsRenderer.edge(a, r);
                if (p != null) BladeFx.add(level, ModParticles.CROW_FEATHER.get(), p, BladeFx.sphere(r, 0.04));
            }
            // darkness off the wings
            if (wp != null && wp.scale() > 0.3f) {
                for (int i = 0; i < 2; i++) {
                    Vec3 tip = WingsRenderer.edge(a, r);
                    if (tip == null) break;
                    BladeFx.add(level, ModParticles.POISON_MIST.get(), tip, BladeFx.sphere(r, 0.02).add(0, -0.01, 0));
                    if (r.nextInt(3) == 0) BladeFx.add(level, ModParticles.VOID_SPARK.get(), tip, BladeFx.sphere(r, 0.04));
                }
            }
            // small black flames licking along the wings and off the wingtips
            if (wp != null && wp.scale() > 0.3f) {
                Vec3 drift = new Vec3(vel.x, Math.min(vel.y, 0.08), vel.z).scale(0.7);
                if (drift.length() > 0.6) drift = drift.normalize().scale(0.6);  // they keep up with him, so they stay on the wings
                // big smoky black fire licking up off the top edge of the wings
                for (int i = 0; i < 6; i++) {
                    Vec3 p = WingsRenderer.lead(a, r);
                    if (p == null) break;
                    BladeFx.add(level, ModParticles.BLACK_FIRE.get(), p.add(BladeFx.sphere(r, 0.06)).add(0, 0.18, 0), drift.add(BladeFx.sphere(r, 0.006)).add(0, 0.02, 0));
                }
                // smaller flames all over the feathers, in the middle of the wings
                for (int i = 0; i < 9; i++) {
                    Vec3 p = WingsRenderer.surface(a, r);
                    if (p == null) break;
                    BladeFx.add(level, ModParticles.BLACK_FLAME.get(), p.add(BladeFx.sphere(r, 0.05)), drift.add(BladeFx.sphere(r, 0.005)).add(0, 0.012, 0));
                }
                // and a few off the trailing edge
                for (int i = 0; i < 3; i++) {
                    Vec3 p = WingsRenderer.edge(a, r);
                    if (p == null) break;
                    BladeFx.add(level, ModParticles.BLACK_FLAME.get(), p.add(BladeFx.sphere(r, 0.04)), drift.add(BladeFx.sphere(r, 0.006)).add(0, 0.015, 0));
                }
                for (Vec3 tip : WingsRenderer.tips(a))
                    BladeFx.add(level, ModParticles.BLACK_FLAME.get(), tip, drift.add(BladeFx.sphere(r, 0.006)).add(0, 0.015, 0));
            }
            // black streams off the wingtips while he moves, and darkness rising off his shoulders
            if (wp != null && wp.scale() > 0.5f) {
                if (vel.length() > 0.12 || s.phase == WingsSystem.DIVE) {
                    for (Vec3 tip : WingsRenderer.tips(a)) {
                        BladeFx.add(level, ModParticles.POISON_MIST.get(), tip, Vec3.ZERO);
                        if (r.nextInt(4) == 0) BladeFx.add(level, ModParticles.VOID_SPARK.get(), tip, BladeFx.sphere(r, 0.02));
                    }
                }
                if (r.nextInt(2) == 0) {
                    Vec3 sh = a.position().add(0, a.getBbHeight() * 0.8, 0).add(BladeFx.sphere(r, 0.35));
                    BladeFx.add(level, ModParticles.SHADOW_TRAIL.get(), sh, new Vec3(0, 0.03, 0));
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
