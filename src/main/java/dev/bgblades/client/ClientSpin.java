package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.SpinSystem;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Ability 2 - the black whirl, on the client. While he winds up and turns, darkness is dragged round him. The blow,
 * all round at once, black only with a few burning white cut lines: a dome of darkness swelling out of him, burning
 * white circles cut through the air round him and widening, long white cut lines across the dome, black slashes
 * standing round it, a band of black at his feet rolling out; the ground broken, stone and black shards blown out,
 * rings of black smoke rolling away one after the other; then a scar of black smoke hanging round him, darkness
 * rising out of it. A hard shake.
 */
public final class ClientSpin {
    private static final Map<Integer, Long> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientSpin() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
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

    public static void onMessage(NetworkManager.SpinMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            if (m.phase() == SpinSystem.START) cooldownTotal = Math.max(1, m.cooldown());
            readyAt = ticks + m.cooldown();
        }
        if (m.phase() == SpinSystem.END) {
            STATES.remove(m.ownerId());
            return;
        }
        if (!(owner instanceof LivingEntity a)) return;
        if (m.phase() == SpinSystem.START) {
            STATES.put(m.ownerId(), ticks);
            SlashFx.arm(a, CombatAction.BLADE_SPIN);
            sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.6f, 1.6f);
            EffectsManager.later(3, () -> sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.55f));
        } else if (m.phase() == SpinSystem.HIT) {
            blow(level, a, m.v() != null ? m.v() : a.position(), mc);
        }
    }

    // ================================================================== the blow
    private static void blow(ClientLevel level, LivingEntity a, Vec3 feet, Minecraft mc) {
        RandomSource r = level.random;
        double R = CombatConfig.get().spinRadius;
        Vec3 c = feet.add(0, 1.0, 0), up = new Vec3(0, 1, 0);
        // the ground: read before it is broken (the broken ground has no particle texture)
        BlockState ground = level.getBlockState(BlockPos.containing(feet.x, feet.y - 0.3, feet.z));
        if (ground.isAir()) ground = level.getBlockState(BlockPos.containing(feet.x, feet.y - 1.2, feet.z));
        if (!"minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(ground.getBlock()).getNamespace()))
            ground = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        // stone blown out all round, low and fast
        if (!ground.isAir()) {
            for (int i = 0; i < 120; i++) {
                double ang = r.nextDouble() * Math.PI * 2, d = 0.4 + r.nextDouble() * 1.5;
                Vec3 p = feet.add(Math.cos(ang) * d, 0.15 + r.nextDouble() * 0.4, Math.sin(ang) * d);
                double sp = 0.5 + r.nextDouble() * 0.6;
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.x, p.y, p.z,
                        Math.cos(ang) * sp, 0.15 + r.nextDouble() * 0.35, Math.sin(ang) * sp);
            }
        }
        EffectsManager.groundFractureDark(level, feet, R * 0.85);
        // the dome of darkness swelling out of him
        for (int i = 0; i < 70; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0).normalize();
            if (d.y < -0.2) d = new Vec3(d.x, -d.y * 0.5, d.z);
            BladeFx.add(level, i % 3 == 0 ? ModParticles.DARK_FLASH.get() : ModParticles.WING_CLOUD.get(), c.add(d.scale(0.8)), d.scale(0.32 + r.nextDouble() * 0.12));
        }
        for (int i = 0; i < 4; i++) BladeFx.add(level, ModParticles.DARK_FLASH.get(), c.add(BladeFx.sphere(r, 0.4)), Vec3.ZERO);
        // burning white circles cut round him, widening; a black band rolling out at his feet
        SlashFx.ring(c, up, 0.8, R + 1.5, 0.22, 7f, true);
        SlashFx.ring(c.add(0, -0.4, 0), new Vec3(0.2, 1, 0.1), 0.6, R + 0.5, 0.16, 6f, true);
        SlashFx.ring(feet.add(0, 0.25, 0), up, 0.5, R + 0.8, 0.6, 11f, false);
        EffectsManager.later(2, () -> SlashFx.ring(c.add(0, 0.3, 0), new Vec3(-0.15, 1, 0.2), 1.0, R + 2.0, 0.14, 6f, true));
        EffectsManager.later(3, () -> SlashFx.ring(feet.add(0, 0.4, 0), up, 1.0, R + 2.5, 0.45, 10f, false));
        // long white cut lines across the dome, at every angle round him
        for (int i = 0; i < 9; i++) {
            double ang = i * Math.PI * 2 / 9 + r.nextDouble() * 0.4;
            Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 tangent = new Vec3(-radial.z, 0, radial.x);
            Vec3 p = c.add(radial.scale(1.2 + r.nextDouble() * 2.2)).add(0, (r.nextDouble() - 0.4) * 1.2, 0);
            Vec3 dir = tangent.add(0, (r.nextDouble() - 0.5) * 0.5, 0);
            SlashFx.line(p, dir, radial, 2.6 + r.nextDouble() * 2.2, 0.16, 5f + r.nextFloat() * 3f);
        }
        // black slashes standing round him
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI * 2 / 8 + 0.3;
            Vec3 p = c.add(Math.cos(ang) * 2.2, (r.nextDouble() - 0.5) * 0.8, Math.sin(ang) * 2.2);
            SlashFx.mark(a, p, (r.nextDouble() - 0.5) * 50, 3.2, 0.22, true, 10f, false, 0.0);
        }
        // black shards, sparks of night
        for (int i = 0; i < 90; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            BladeFx.add(level, ModParticles.DARK_SHARD.get(), c.add(d.scale(0.5)), new Vec3(d.x, Math.abs(d.y) * 0.5, d.z).normalize().scale(0.6 + r.nextDouble() * 0.4));
        }
        for (int i = 0; i < 24; i++) BladeFx.add(level, ModParticles.VOID_SPARK.get(), c.add(BladeFx.sphere(r, 1.0)), BladeFx.sphere(r, 0.5));
        // rings of black smoke rolling away, one after the other
        for (int k = 0; k < 3; k++) {
            final int kk = k;
            EffectsManager.later(k * 3, () -> {
                int n = 44;
                for (int i = 0; i < n; i++) {
                    double ang = i * Math.PI * 2 / n;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    BladeFx.add(level, kk == 1 ? ModParticles.SHADOW_TRAIL.get() : ModParticles.WING_CLOUD.get(),
                            feet.add(d.scale(0.8 + kk * 0.6)).add(0, 0.25 + 0.2 * kk, 0), d.scale(0.62 - 0.14 * kk).add(0, 0.015, 0));
                }
            });
        }
        // afterwards: a scar of black smoke round him, darkness rising out of it
        for (int k = 6; k <= 30; k += 4) {
            EffectsManager.later(k, () -> {
                for (int i = 0; i < 10; i++) {
                    double ang = r.nextDouble() * Math.PI * 2, d = R * (0.55 + r.nextDouble() * 0.35);
                    Vec3 p = feet.add(Math.cos(ang) * d, 0.15, Math.sin(ang) * d);
                    BladeFx.add(level, ModParticles.POISON_MIST.get(), p, new Vec3(0, 0.03 + r.nextDouble() * 0.03, 0));
                    if (i % 3 == 0) BladeFx.add(level, ModParticles.SHADOW_TRAIL.get(), p, new Vec3(0, 0.07, 0));
                }
            });
        }
        sound(level, c, SoundEvents.GENERIC_EXPLODE, 1.2f, 0.75f);
        sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4f, 0.5f);
        sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.3f);
        sound(level, c, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.1f);
        sound(level, c, SoundEvents.TRIDENT_RIPTIDE_3, 0.8f, 0.7f);
        sound(level, c, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.1f, 0.9f);
        EffectsManager.shake(c, 1.8f, 12);
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) return;
        RandomSource r = level.random;
        CombatConfig cfg = CombatConfig.get();
        for (Map.Entry<Integer, Long> en : STATES.entrySet()) {
            Entity e = level.getEntity(en.getKey());
            if (!(e instanceof LivingEntity a)) continue;
            long t = ticks - en.getValue();
            if (a == mc.player) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            // darkness dragged round him while he winds up and turns
            if (t <= cfg.spinHitTick + 2) {
                Vec3 c = a.position().add(0, 1.0, 0);
                double spin = t * 1.3;
                for (int i = 0; i < 6; i++) {
                    double ang = spin + i * Math.PI / 3, d = 1.2 + r.nextDouble() * 0.6;
                    Vec3 p = c.add(Math.cos(ang) * d, (r.nextDouble() - 0.5) * 0.8, Math.sin(ang) * d);
                    Vec3 v = new Vec3(-Math.sin(ang), 0, Math.cos(ang)).scale(0.25);
                    BladeFx.add(level, i % 2 == 0 ? ModParticles.SHADOW_TRAIL.get() : ModParticles.POISON_MIST.get(), p, v);
                }
            }
        }
    }
}
