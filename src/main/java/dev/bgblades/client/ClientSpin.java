package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.PhotonFx;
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
 * all round at once, made with Photon in black ink: a wide pool of black ink smoke spreading round his feet with
 * spirals of thin brush lines turning in it, black brush strokes slashed across the ground, a wall of black smoke
 * rolling out, a core of black smoke bursting out of him and black smears standing round him; the ground broken,
 * stone thrown; a few thin burning white lines for the cut. A hard shake.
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
            for (int i = 0; i < 60; i++) {
                double ang = r.nextDouble() * Math.PI * 2, d = 0.4 + r.nextDouble() * 1.5;
                Vec3 p = feet.add(Math.cos(ang) * d, 0.15 + r.nextDouble() * 0.4, Math.sin(ang) * d);
                double sp = 0.5 + r.nextDouble() * 0.6;
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.x, p.y, p.z,
                        Math.cos(ang) * sp, 0.15 + r.nextDouble() * 0.35, Math.sin(ang) * sp);
            }
        }
        EffectsManager.groundFractureDark(level, feet, R * 0.75);
        // the darkness (Photon): a pool of black ink smoke spreading round his feet with spirals of brush lines turning
        // in it, black brush strokes slashed across the ground, a wall of black smoke rolling out, stone thrown, a
        // core of black smoke bursting out of him and black smears standing round him
        if (PhotonFx.on()) {
            PhotonFx.voidWhirl(feet, 1.0f);
        } else {
            for (int i = 0; i < 70; i++) {
                Vec3 d = BladeFx.sphere(r, 1.0).normalize();
                if (d.y < -0.2) d = new Vec3(d.x, -d.y * 0.5, d.z);
                BladeFx.add(level, ModParticles.WING_CLOUD.get(), c.add(d.scale(0.8)), d.scale(0.32 + r.nextDouble() * 0.12));
            }
        }
        // a few thin burning white lines: the cut
        for (int i = 0; i < 3; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 tangent = new Vec3(-radial.z, 0, radial.x);
            Vec3 p = feet.add(radial.scale(1.0 + r.nextDouble() * 1.8)).add(0, 0.3 + r.nextDouble() * 0.9, 0);
            SlashFx.line(p, tangent.add(0, (r.nextDouble() - 0.5) * 0.15, 0), radial, 1.6 + r.nextDouble() * 1.6, 0.07, 5f + r.nextFloat() * 2f);
        }
        for (int i = 0; i < 30; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            BladeFx.add(level, ModParticles.DARK_SHARD.get(), c.add(d.scale(0.5)), new Vec3(d.x, Math.abs(d.y) * 0.4, d.z).normalize().scale(0.5 + r.nextDouble() * 0.4));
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
