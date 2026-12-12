package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.LeapSystem;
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
 * Ability 3 - the dark leap, on the client: his own client flies the jump (10 blocks ahead, 10 up at the top, then
 * straight down to the ground if it is lower); on the way darkness is drawn into the two blades from all around - black
 * smoke and night-blue sparks spiralling in, a black trail behind him; where he lands, everything: the ground broken,
 * a black flash, three rings of black smoke rolling out one after the other, columns of darkness erupting out of the
 * cracks round him, black shards and stone thrown up, sparks, smoke hanging and rising for a second, a hard shake.
 */
public final class ClientLeap {
    private static final class State {
        int phase = LeapSystem.CROUCH;
        long since;
        Vec3 dir = new Vec3(0, 0, 1), from;
        boolean hitSent;
        Vec3 landedAt;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientLeap() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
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

    public static void onMessage(NetworkManager.LeapMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            if (m.phase() == LeapSystem.CROUCH) cooldownTotal = Math.max(1, m.cooldown());
            readyAt = ticks + m.cooldown();
        }
        if (m.phase() == LeapSystem.END) {
            STATES.remove(m.ownerId());
            return;
        }
        if (!(owner instanceof LivingEntity a)) return;
        State s = STATES.computeIfAbsent(m.ownerId(), k -> new State());
        s.phase = m.phase();
        s.since = ticks;
        RandomSource r = level.random;
        switch (m.phase()) {
            case LeapSystem.CROUCH -> {
                if (m.v() != null) s.dir = m.v();
                sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.7f, 1.3f);
            }
            case LeapSystem.AIR -> {
                if (m.v() != null) s.dir = m.v();
                s.from = a.position();
                s.hitSent = false;
                Vec3 feet = a.position();
                // the take-off: the ground cracks a little, a ring of black smoke, dust
                dust(level, feet, r, 20, 1.6);
                EffectsManager.groundFractureDark(level, feet, 1.6);
                ring(level, feet.add(0, 0.15, 0), 20, 0.7, 0.32, ModParticles.SHADOW_TRAIL.get());
                sound(level, feet, SoundEvents.GENERIC_EXPLODE, 0.4f, 1.5f);
                sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
                EffectsManager.shake(feet, 0.6f, 6);
            }
            case LeapSystem.SLAM -> {
                Vec3 at = m.v() != null ? m.v() : a.position();
                s.landedAt = at;
                slam(level, a, at.add(s.dir.scale(1.0)), r, mc);
            }
            default -> { }
        }
    }

    // ================================================================== the slam
    private static void slam(ClientLevel level, LivingEntity a, Vec3 c, RandomSource r, Minecraft mc) {
        double R = CombatConfig.get().leapImpactRadius;
        dust(level, c, r, 90, R + 0.5);
        EffectsManager.groundFractureDark(level, c, R + 0.6);
        // the black flash and the shards
        for (int i = 0; i < 6; i++) BladeFx.add(level, ModParticles.DARK_FLASH.get(), c.add(BladeFx.sphere(r, 0.6)).add(0, 0.5, 0), Vec3.ZERO);
        for (int i = 0; i < 70; i++) BladeFx.add(level, ModParticles.DARK_SHARD.get(), c.add(BladeFx.sphere(r, 0.8)).add(0, 0.3, 0),
                BladeFx.sphere(r, 0.45).add(0, 0.35 + r.nextDouble() * 0.4, 0));
        for (int i = 0; i < 40; i++) BladeFx.add(level, ModParticles.VOID_SPARK.get(), c.add(BladeFx.sphere(r, 1.0)).add(0, 0.4, 0),
                BladeFx.sphere(r, 0.5).add(0, 0.3, 0));
        // three rings of black smoke rolling out, one after the other
        ring(level, c.add(0, 0.2, 0), 40, 0.5, 0.55, ModParticles.WING_CLOUD.get());
        EffectsManager.later(3, () -> ring(level, c.add(0, 0.25, 0), 36, 0.6, 0.4, ModParticles.SHADOW_TRAIL.get()));
        EffectsManager.later(6, () -> ring(level, c.add(0, 0.3, 0), 32, 0.8, 0.28, ModParticles.WING_CLOUD.get()));
        // columns of darkness erupting out of the cracks round him, staggered
        for (int k = 0; k < 10; k++) {
            final int kk = k;
            EffectsManager.later(1 + k, () -> {
                double ang = r.nextDouble() * Math.PI * 2, d = 0.8 + r.nextDouble() * (R - 0.5);
                Vec3 p = c.add(Math.cos(ang) * d, 0.1, Math.sin(ang) * d);
                for (int i = 0; i < 9; i++) BladeFx.add(level, ModParticles.WING_CLOUD.get(), p.add(BladeFx.sphere(r, 0.25)),
                        new Vec3(0, 0.18 + 0.05 * i + r.nextDouble() * 0.08, 0).add(BladeFx.sphere(r, 0.02)));
                for (int i = 0; i < 6; i++) BladeFx.add(level, ModParticles.DARK_SHARD.get(), p, BladeFx.sphere(r, 0.2).add(0, 0.5, 0));
                if (kk % 3 == 0) sound(level, p, SoundEvents.WITHER_BREAK_BLOCK, 0.35f, 0.6f + r.nextFloat() * 0.3f);
            });
        }
        // darkness hanging and rising over the place for a second
        for (int k = 4; k <= 24; k += 4) {
            EffectsManager.later(k, () -> {
                for (int i = 0; i < 8; i++) {
                    double ang = r.nextDouble() * Math.PI * 2, d = r.nextDouble() * R;
                    Vec3 p = c.add(Math.cos(ang) * d, 0.2, Math.sin(ang) * d);
                    BladeFx.add(level, ModParticles.POISON_MIST.get(), p, new Vec3(0, 0.04 + r.nextDouble() * 0.04, 0));
                    if (i % 2 == 0) BladeFx.add(level, ModParticles.VOID_SPARK.get(), p, new Vec3(0, 0.08, 0));
                }
            });
        }
        // where the blades went in: blood-black splash and smoke
        BladeFx.spray(level, c.add(0, 0.3, 0), new Vec3(0, 1, 0), 10, 0.3);
        sound(level, c, SoundEvents.GENERIC_EXPLODE, 1.3f, 0.6f);
        sound(level, c, SoundEvents.WARDEN_SONIC_BOOM, 0.8f, 0.7f);
        sound(level, c, SoundEvents.ANVIL_LAND, 0.8f, 0.4f);
        sound(level, c, SoundEvents.TRIDENT_HIT, 1.0f, 0.5f);
        sound(level, c, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.2f, 0.75f);
        EffectsManager.shake(c, 2.2f, 16);
    }

    private static void ring(ClientLevel level, Vec3 c, int n, double r0, double speed, net.minecraft.core.particles.ParticleOptions p) {
        for (int i = 0; i < n; i++) {
            double ang = i * Math.PI * 2 / n;
            Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            BladeFx.add(level, p, c.add(d.scale(r0)), d.scale(speed).add(0, 0.02, 0));
        }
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
                    Math.cos(a) * 0.25, 0.3 + r.nextDouble() * 0.5, Math.sin(a) * 0.25);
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
            // his own client flies the jump along the arc
            if (a == mc.player && a instanceof Player p) {
                if (s.phase == LeapSystem.CROUCH) {
                    p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
                } else if (s.phase == LeapSystem.AIR && !s.hitSent) {
                    int T = cfg.leapAirTicks;
                    boolean down = t > T / 2;
                    if (down && t > 3 && (p.onGround() || p.verticalCollisionBelow)) {
                        s.hitSent = true;
                        p.setDeltaMovement(Vec3.ZERO);
                        NetworkManager.sendToServer(new NetworkManager.LeapHitMsg(p.getX(), p.getY(), p.getZ()));
                    } else if (t < T) {
                        Vec3 want = arc(s, t, cfg).subtract(arc(s, t - 1, cfg));
                        p.setDeltaMovement(want);
                    } else {
                        p.setDeltaMovement(0, -1.4, 0); // past the end of the arc: straight down to the ground
                    }
                    p.fallDistance = 0;
                } else if (s.phase == LeapSystem.SLAM) {
                    p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
                }
            }
            // darkness drawn into the blades while he charges; a black trail behind him
            Vec3 body = a.position().add(0, a.getBbHeight() * 0.6, 0);
            if (s.phase == LeapSystem.CROUCH || s.phase == LeapSystem.AIR) {
                int n = s.phase == LeapSystem.AIR ? 5 : 2;
                for (boolean right : new boolean[]{true, false}) {
                    Vec3 hand = ClientFxJoints.joint(a, right ? "Tool_R" : "Tool_L");
                    if (hand == null) hand = body.add(0, 0.6, 0);
                    for (int i = 0; i < n; i++) {
                        Vec3 off = BladeFx.sphere(r, 1.4);
                        Vec3 swirl = off.cross(new Vec3(0, 1, 0)).scale(0.08);
                        BladeFx.add(level, i % 2 == 0 ? ModParticles.SHADOW_TRAIL.get() : ModParticles.POISON_MIST.get(), hand.add(off),
                                off.scale(-0.16).add(swirl).add(a.getDeltaMovement()));
                    }
                    if (r.nextInt(2) == 0) {
                        Vec3 off = BladeFx.sphere(r, 1.0);
                        BladeFx.add(level, ModParticles.VOID_SPARK.get(), hand.add(off), off.scale(-0.2).add(a.getDeltaMovement()));
                    }
                    if (s.phase == LeapSystem.AIR) BladeFx.add(level, ModParticles.DARK_SHARD.get(), hand.add(BladeFx.sphere(r, 0.2)), BladeFx.sphere(r, 0.03));
                }
                if (s.phase == LeapSystem.AIR) {
                    Vec3 v = a == mc.player ? a.getDeltaMovement() : new Vec3(a.getX() - a.xo, a.getY() - a.yo, a.getZ() - a.zo);
                    for (int i = 0; i < 3; i++)
                        BladeFx.add(level, ModParticles.WING_CLOUD.get(), body.subtract(v.scale(r.nextDouble())).add(BladeFx.sphere(r, 0.3)), BladeFx.sphere(r, 0.015));
                    if (t % 6 == 0) sound(level, body, SoundEvents.WARDEN_HEARTBEAT, 0.6f, 1.4f);
                }
            }
        }
    }

    /** Where the arc puts him t ticks into the jump: d ahead at the end, h up at the middle. */
    private static Vec3 arc(State s, long t, CombatConfig cfg) {
        double u = Mth.clamp(t / (double) cfg.leapAirTicks, 0, 1);
        return s.from.add(s.dir.scale(cfg.leapDistance * u)).add(0, cfg.leapHeight * 4 * u * (1 - u), 0);
    }
}
