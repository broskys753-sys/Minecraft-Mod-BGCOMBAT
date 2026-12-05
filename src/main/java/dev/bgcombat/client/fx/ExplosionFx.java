package dev.bgcombat.client.fx;

import dev.bgcombat.registry.ModParticles;
import dev.bgcombat.registry.ModSounds;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The explosions of the character (purely visual: nothing is broken, the push on the target is done by the
 * server). Built in layers, like a real blast:
 * <ol>
 *   <li>flash: a white-hot core with rays, 3-6 ticks</li>
 *   <li>shock ring: a flat ring expanding around the fist (and on the ground for the big ones)</li>
 *   <li>fireball: puffs that are white when born and cool to orange, red and dark ember, thrown outwards and
 *       along the punch</li>
 *   <li>smoke: dark billows that appear behind the fire, rise slowly and linger</li>
 *   <li>embers: sparks with gravity that fly further and flicker</li>
 * </ol>
 * plus sound and, for the big ones, a camera shake.
 */
public final class ExplosionFx {
    private ExplosionFx() {}

    /** The small explosion of every punch, at the fist; dir = direction of the punch (unit). */
    public static void small(ClientLevel level, Vec3 p, Vec3 dir) {
        RandomSource r = level.random;
        add(level, ModParticles.BLAST_FLASH.get(), p.add(dir.scale(0.1)), Vec3.ZERO);
        add(level, ModParticles.BLAST_RING.get(), p.add(dir.scale(0.15)), dir.scale(0.95));
        for (int i = 0; i < 10; i++) {
            Vec3 v = dir.scale(0.06 + r.nextDouble() * 0.10).add(sphere(r, 0.05 + r.nextDouble() * 0.09));
            add(level, ModParticles.BLAST_FIRE.get(), p.add(sphere(r, 0.12)), v);
        }
        for (int i = 0; i < 4; i++) {
            Vec3 v = dir.scale(0.03).add(sphere(r, 0.025)).add(0, 0.015, 0);
            add(level, ModParticles.BLAST_SMOKE.get(), p.add(sphere(r, 0.18)), v);
        }
        for (int i = 0; i < 12; i++) {
            Vec3 v = dir.scale(0.12 + r.nextDouble() * 0.18).add(sphere(r, 0.16 + r.nextDouble() * 0.12)).add(0, 0.08, 0);
            add(level, ModParticles.BLAST_EMBER.get(), p, v);
        }
        sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.32f, 1.75f + r.nextFloat() * 0.2f);
        sound(level, p, SoundEvents.FIRECHARGE_USE, 0.35f, 1.35f + r.nextFloat() * 0.2f);
        EffectsManager.shake(p, 0.18f, 4);
    }

    /** The big explosion of the 4th M1: a fireball bursting out of the fist and a jet along the punch. */
    public static void big(ClientLevel level, Vec3 p, Vec3 dir) {
        RandomSource r = level.random;
        Vec3 center = p.add(dir.scale(0.5));
        add(level, ModParticles.BIG_FLASH.get(), center, Vec3.ZERO);
        add(level, ModParticles.BIG_FLASH.get(), p.add(dir.scale(1.4)), Vec3.ZERO);
        add(level, ModParticles.BLAST_RING.get(), p.add(dir.scale(0.2)), dir.scale(2.2));
        add(level, ModParticles.BLAST_RING.get(), p.add(dir.scale(1.2)), dir.scale(3.0));
        Vec3 ground = groundBelow(level, center, 3.0);
        if (ground != null) add(level, ModParticles.BLAST_RING.get(), ground.add(0, 0.06, 0), new Vec3(0, 3.4, 0));
        // fireball
        for (int i = 0; i < 28; i++) {
            Vec3 v = sphere(r, 0.06 + r.nextDouble() * 0.20).add(dir.scale(0.08 + r.nextDouble() * 0.10));
            add(level, ModParticles.BIG_FIRE.get(), center.add(sphere(r, 0.35)), v);
        }
        // jet of fire along the punch
        for (int i = 0; i < 22; i++) {
            Vec3 v = dir.scale(0.35 + r.nextDouble() * 0.55).add(sphere(r, 0.08));
            add(level, ModParticles.BLAST_FIRE.get(), p.add(sphere(r, 0.15)), v);
        }
        for (int i = 0; i < 18; i++) {
            Vec3 v = sphere(r, 0.05).add(dir.scale(0.06)).add(0, 0.03 + r.nextDouble() * 0.03, 0);
            add(level, ModParticles.BLAST_SMOKE.get(), center.add(sphere(r, 0.7)), v);
        }
        for (int i = 0; i < 55; i++) {
            Vec3 v = sphere(r, 0.30 + r.nextDouble() * 0.45).add(dir.scale(0.25)).add(0, 0.18, 0);
            add(level, ModParticles.BLAST_EMBER.get(), center, v);
        }
        sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.3f, 0.95f + r.nextFloat() * 0.1f);
        sound(level, p, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.7f, 1.25f);
        sound(level, p, ModSounds.HIT_FINISHER.get(), 0.9f, 0.8f);
        EffectsManager.shake(p, 1.0f, 12);
        // the blast keeps rolling forward for a moment
        EffectsManager.later(2, () -> {
            for (int i = 0; i < 12; i++) {
                Vec3 v = sphere(r, 0.05 + r.nextDouble() * 0.12).add(dir.scale(0.12));
                add(level, ModParticles.BIG_FIRE.get(), p.add(dir.scale(1.6)).add(sphere(r, 0.4)), v);
            }
            for (int i = 0; i < 10; i++) {
                add(level, ModParticles.BLAST_SMOKE.get(), p.add(dir.scale(1.4)).add(sphere(r, 0.8)),
                        sphere(r, 0.04).add(0, 0.04, 0));
            }
        });
    }

    /** Explosion on the ground (the heel drop of jump + 4th M1): a flat blast with dirt thrown up. */
    public static void ground(ClientLevel level, Vec3 p) {
        RandomSource r = level.random;
        Vec3 g = groundBelow(level, p, 3.0);
        Vec3 at = g != null ? g.add(0, 0.08, 0) : p;
        add(level, ModParticles.BLAST_FLASH.get(), at.add(0, 0.35, 0), Vec3.ZERO);
        add(level, ModParticles.BLAST_FLASH.get(), at.add(0, 0.6, 0), Vec3.ZERO);
        add(level, ModParticles.BLAST_RING.get(), at, new Vec3(0, 2.8, 0));
        add(level, ModParticles.BLAST_RING.get(), at.add(0, 0.25, 0), new Vec3(0, 1.6, 0));
        for (int i = 0; i < 18; i++) {
            double a = r.nextDouble() * Math.PI * 2, s = 0.16 + r.nextDouble() * 0.2;
            add(level, ModParticles.BLAST_FIRE.get(), at.add(0, 0.2, 0), new Vec3(Math.cos(a) * s, 0.04 + r.nextDouble() * 0.1, Math.sin(a) * s));
        }
        for (int i = 0; i < 8; i++) {
            add(level, ModParticles.BIG_FIRE.get(), at.add(sphere(r, 0.3)).add(0, 0.3, 0), sphere(r, 0.05).add(0, 0.06, 0));
        }
        for (int i = 0; i < 5; i++) { // light smoke: the cracked ground (Epic Fight fracture) must stay visible
            add(level, ModParticles.BLAST_SMOKE.get(), at.add(sphere(r, 0.8)).add(0, 0.5, 0), sphere(r, 0.03).add(0, 0.05, 0));
        }
        for (int i = 0; i < 30; i++) {
            add(level, ModParticles.BLAST_EMBER.get(), at.add(0, 0.2, 0), sphere(r, 0.3 + r.nextDouble() * 0.3).add(0, 0.3, 0));
        }
        if (g != null) {
            BlockState state = level.getBlockState(BlockPos.containing(g.x, g.y - 0.5, g.z));
            if (!state.isAir()) {
                BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, state);
                for (int i = 0; i < 24; i++) {
                    double a = r.nextDouble() * Math.PI * 2, s = 0.1 + r.nextDouble() * 0.25;
                    level.addParticle(dirt, at.x, at.y + 0.1, at.z, Math.cos(a) * s, 0.25 + r.nextDouble() * 0.3, Math.sin(a) * s);
                }
            }
        }
        sound(level, at, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.2f + r.nextFloat() * 0.1f);
        sound(level, at, ModSounds.LAND_HEAVY.get(), 0.9f, 0.8f);
        EffectsManager.shake(at, 0.6f, 8);
    }

    /** The fist charging before the 4th M1: fire licking the fist, embers sucked into it. */
    public static void charge(ClientLevel level, Vec3 fist, int tick) {
        RandomSource r = level.random;
        add(level, ModParticles.BLAST_FIRE.get(), fist.add(sphere(r, 0.06)), sphere(r, 0.01).add(0, 0.025, 0));
        if (tick % 2 == 0) add(level, ModParticles.BLAST_FIRE.get(), fist.add(sphere(r, 0.1)), new Vec3(0, 0.03, 0));
        for (int i = 0; i < 3; i++) {
            Vec3 from = fist.add(sphere(r, 0.55 + r.nextDouble() * 0.25));
            add(level, ModParticles.BLAST_EMBER.get(), from, fist.subtract(from).scale(0.22).add(0, -0.03, 0));
        }
        if (tick % 2 == 1) add(level, ModParticles.BLAST_EMBER.get(), fist, sphere(r, 0.04).add(0, 0.05, 0));
        if (tick == 1) {
            sound(level, fist, SoundEvents.FIRECHARGE_USE, 0.5f, 0.6f);
            sound(level, fist, SoundEvents.BLAZE_SHOOT, 0.25f, 0.6f);
        }
    }

    // ------------------------------------------------------------------ helpers
    private static void add(ClientLevel level, ParticleOptions type, Vec3 p, Vec3 v) {
        level.addParticle(type, true, p.x, p.y, p.z, v.x, v.y, v.z);
    }

    /** Random vector inside a ball of the given radius. */
    static Vec3 sphere(RandomSource r, double radius) {
        double x, y, z;
        do {
            x = r.nextDouble() * 2 - 1;
            y = r.nextDouble() * 2 - 1;
            z = r.nextDouble() * 2 - 1;
        } while (x * x + y * y + z * z > 1);
        return new Vec3(x * radius, y * radius, z * radius);
    }

    private static Vec3 groundBelow(ClientLevel level, Vec3 p, double maxDown) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (double d = 0; d <= maxDown; d += 0.25) {
            m.set(p.x, p.y - d, p.z);
            BlockState s = level.getBlockState(m);
            if (!s.getCollisionShape(level, m).isEmpty()) {
                double top = m.getY() + s.getCollisionShape(level, m).max(net.minecraft.core.Direction.Axis.Y);
                if (top <= p.y + 0.01) return new Vec3(p.x, top, p.z);
            }
        }
        return null;
    }

    private static void sound(ClientLevel level, Vec3 p, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(p.x, p.y, p.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }
}
