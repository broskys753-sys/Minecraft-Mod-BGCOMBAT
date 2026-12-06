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
import net.minecraft.world.level.block.Blocks;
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

    /** The dash punch: the small punch blast, a bit fuller (second ring, a burst of fire forward, a thump). */
    public static void dashPunch(ClientLevel level, Vec3 p, Vec3 dir) {
        RandomSource r = level.random;
        small(level, p, dir);
        add(level, ModParticles.BLAST_RING.get(), p.add(dir.scale(0.35)), dir.scale(1.3));
        add(level, ModParticles.WIND_RING.get(), p.add(dir.scale(0.2)), dir.scale(1.6));
        for (int i = 0; i < 8; i++) {
            add(level, ModParticles.BLAST_FIRE.get(), p.add(sphere(r, 0.15)), dir.scale(0.22 + r.nextDouble() * 0.15).add(sphere(r, 0.06)));
        }
        sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.55f, 1.4f);
        EffectsManager.shake(p, 0.45f, 7);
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

    /**
     * The Explosive Punch: the big blast at the fist, then the blast travels forward (4-5 blocks: fireballs,
     * flashes and rings one after the other, a jet of fire), and the ground in front of the player breaks in a
     * strip 3 blocks wide and 5 long (Epic Fight's fracture, client-side only: no block is really broken).
     */
    public static void mega(ClientLevel level, Vec3 fist, Vec3 dir, Vec3 feet) {
        RandomSource r = level.random;
        big(level, fist, dir);
        sound(level, fist, SoundEvents.GENERIC_EXPLODE, 2.0f, 0.55f);
        sound(level, fist, SoundEvents.DRAGON_FIREBALL_EXPLODE, 1.2f, 0.8f);
        EffectsManager.shake(fist, 1.9f, 20);
        // the blast radius: a wide ring of fire racing over the ground, and a white shock ring in the air
        Vec3 ground = feet.add(dir.scale(1.8)).add(0, 0.15, 0);
        add(level, ModParticles.BLAST_RING.get(), ground, new Vec3(0, 3.6, 0));
        add(level, ModParticles.WIND_RING.get(), fist.add(dir.scale(0.4)), dir.scale(3.2));
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI * 2 / 16;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            if (i % 2 == 0) add(level, ModParticles.BLAST_SMOKE.get(), ground.add(out.scale(0.6)), out.scale(0.32).add(0, 0.02, 0));
            add(level, ModParticles.BIG_FIRE.get(), ground.add(out.scale(0.4)), out.scale(0.24).add(0, 0.05, 0));
        }
        // a long jet of fire along the punch (drag 0.78: these reach ~4.5 blocks)
        for (int i = 0; i < 40; i++) {
            Vec3 v = dir.scale(0.75 + r.nextDouble() * 0.35).add(sphere(r, 0.10));
            add(level, ModParticles.BLAST_FIRE.get(), fist.add(sphere(r, 0.2)), v);
        }
        for (int k = 1; k <= 5; k++) {
            final int kk = k;
            EffectsManager.later(k, () -> {
                Vec3 c = fist.add(dir.scale(1.2 * kk)).add(0, -0.07 * kk, 0);
                add(level, ModParticles.BLAST_FLASH.get(), c, Vec3.ZERO);
                add(level, ModParticles.BLAST_RING.get(), c, dir.scale(1.5 + 0.35 * kk));
                for (int i = 0; i < 9; i++) {
                    add(level, ModParticles.BIG_FIRE.get(), c.add(sphere(r, 0.45)), sphere(r, 0.08).add(dir.scale(0.08)));
                }
                for (int i = 0; i < 2; i++) {
                    add(level, ModParticles.BLAST_SMOKE.get(), c.add(sphere(r, 0.6)), sphere(r, 0.04).add(0, 0.04, 0));
                }
                for (int i = 0; i < 10; i++) {
                    add(level, ModParticles.BLAST_EMBER.get(), c, sphere(r, 0.35).add(dir.scale(0.2)).add(0, 0.15, 0));
                }
                if (kk == 5) {
                    add(level, ModParticles.BIG_FLASH.get(), c, Vec3.ZERO);
                    sound(level, c, SoundEvents.GENERIC_EXPLODE, 1.1f, 0.8f);
                }
            });
        }
        rockBanks(level, feet, dir);
        // the ground breaks in front of the player: a strip 3 wide (radius 1.5) and 5 long, spreading forward
        for (int k = 1; k <= 5; k++) {
            final int kk = k;
            EffectsManager.later(k, () -> {
                Vec3 c = feet.add(dir.scale(kk));
                try {
                    yesman.epicfight.api.utils.LevelUtil.circleSlamFracture(null, level, new Vec3(c.x, c.y - 0.5, c.z), 1.5, kk > 1, false);
                } catch (Throwable ignored) {
                    // an Epic Fight version without the fracture: the blast is still there
                }
            });
        }
    }

    /**
     * The blast ploughs the ground in front of the player: two banks of rocks thrown out to the sides of the
     * path, growing bigger farther from the player (like a furrow), plus a few small ones round the feet.
     * Chunks of the real ground block, client-only (RockDebrisEntity): they rest a few seconds, then sink.
     */
    private static void rockBanks(ClientLevel level, Vec3 feet, Vec3 dir) {
        RandomSource r = level.random;
        Vec3 right = new Vec3(-dir.z, 0, dir.x);
        for (int i = 0; i < 6; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 0.5 + r.nextDouble() * 0.5;
            rock(level, feet.add(Math.cos(a) * d, 0, Math.sin(a) * d), 0.14f + r.nextFloat() * 0.12f, 0, r);
        }
        for (int side = -1; side <= 1; side += 2) {
            int n = 0;
            for (double k = 1.0; k <= 6.4; k += 0.55 + r.nextDouble() * 0.25, n++) {
                double off = 1.3 + k * 0.14 + (r.nextDouble() - 0.5) * 0.35;
                Vec3 p = feet.add(dir.scale(k)).add(right.scale(side * off));
                float size = (float) (0.38 + Math.min(k, 5.0) * 0.08 + r.nextDouble() * 0.2);
                int delay = (int) Math.round(k * 0.8);
                rock(level, p, size, delay, r);
                if (r.nextFloat() < 0.35f) {
                    // a smaller piece knocked a little farther out
                    rock(level, p.add(right.scale(side * (0.3 + r.nextDouble() * 0.3))).add(dir.scale((r.nextDouble() - 0.5) * 0.4)),
                            size * 0.5f, delay + 1, r);
                }
            }
        }
    }

    private static void rock(ClientLevel level, Vec3 at, float size, int delay, RandomSource r) {
        // the ground block under that spot (up to 2 blocks up or down)
        BlockPos base = BlockPos.containing(at.x, at.y - 0.01, at.z);
        BlockPos found = null;
        for (int dy = 1; dy >= -2 && found == null; dy--) {
            BlockPos p = base.offset(0, dy, 0);
            if (level.getBlockState(p).isSolidRender(level, p) && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) found = p;
        }
        if (found == null) return;
        BlockState state = level.getBlockState(found);
        if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return;
        final BlockPos g = found;
        Runnable spawn = () -> {
            dev.bgcombat.entity.RockDebrisEntity e = dev.bgcombat.registry.ModEntities.ROCK_DEBRIS.get().create(level);
            if (e == null) return;
            e.state = state;
            e.size = size;
            e.tiltX = (r.nextFloat() - 0.5f) * 70f;
            e.tiltZ = (r.nextFloat() - 0.5f) * 70f;
            e.restTicks = 70 + r.nextInt(30);
            e.restY = g.getY() + 1.0 - size * 0.3;
            e.fromY = e.restY - size;
            e.moveTo(at.x, e.fromY, at.z, r.nextFloat() * 360f, 0f);
            EffectsManager.addClientEntity(e);
            BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, state);
            for (int i = 0; i < 4; i++) {
                level.addParticle(bits, at.x, e.restY + size * 0.5, at.z, (r.nextDouble() - 0.5) * 0.2, 0.15 + r.nextDouble() * 0.15, (r.nextDouble() - 0.5) * 0.2);
            }
        };
        if (delay <= 0) spawn.run();
        else EffectsManager.later(delay, spawn);
    }

    /**
     * A launched target hits a wall. broke: it smashed through (count blocks): a burst of the wall's fragments,
     * a thick dust cloud, a shock ring and a loud crash. Otherwise it was slammed against a wall that holds.
     */
    public static void wallImpact(ClientLevel level, Vec3 at, Vec3 dir, BlockState state, boolean broke, int count) {
        RandomSource r = level.random;
        int n = broke ? 30 + count * 8 : 22;
        if (state != null && !state.isAir()) {
            BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, state);
            for (int i = 0; i < n; i++) {
                Vec3 v = (broke ? dir.scale(0.15 + r.nextDouble() * 0.45) : dir.scale(-(0.05 + r.nextDouble() * 0.2)))
                        .add(sphere(r, 0.3)).add(0, 0.1 + r.nextDouble() * 0.2, 0);
                level.addParticle(bits, true, at.x + (r.nextDouble() - 0.5), at.y + (r.nextDouble() - 0.5) * 1.6, at.z + (r.nextDouble() - 0.5), v.x, v.y, v.z);
            }
        }
        DustFx.burst(level, at, broke ? dir : dir.scale(-1), state, broke ? 18 : 12);
        add(level, ModParticles.WIND_RING.get(), at, dir.scale(broke ? 2.4 : 1.8));
        add(level, ModParticles.IMPACT_PUFF.get(), at, Vec3.ZERO);
        for (int i = 0; i < 6; i++) add(level, ModParticles.IMPACT_SPARK.get(), at, sphere(r, 0.4));
        sound(level, at, SoundEvents.GENERIC_EXPLODE, 1.2f, broke ? 0.7f : 0.9f);
        if (state != null) {
            var st = state.getSoundType();
            sound(level, at, st.getBreakSound(), 1.6f, st.getPitch() * 0.6f);
        }
        if (broke) sound(level, at, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.9f, 0.7f);
        else sound(level, at, ModSounds.LAND_HEAVY.get(), 1.2f, 0.7f);
        EffectsManager.shake(at, broke ? 1.0f : 0.8f, 10);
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
        for (int i = 0; i < 4; i++) {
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

    // ------------------------------------------------------------------ Explosive Pursuit & Grab
    /** The pose with the arms drawn back: heat building behind the hands (k 0..1). */
    public static void pgPose(ClientLevel level, Vec3 handR, Vec3 handL, Vec3 back, double k, int tick) {
        RandomSource r = level.random;
        for (Vec3 h : new Vec3[]{handR, handL}) {
            if (h == null) continue;
            if (r.nextDouble() < 0.4 + 0.5 * k) add(level, ModParticles.BLAST_EMBER.get(), h, sphere(r, 0.08).add(0, 0.05, 0));
            if (tick % 3 == 0) add(level, ModParticles.IMPACT_SPARK.get(), h, sphere(r, 0.15));
        }
        if (k > 0.5 && tick % 2 == 0) add(level, ModParticles.BLAST_FIRE.get(), back.add(sphere(r, 0.2)), sphere(r, 0.03));
        if (tick % 4 == 0) sound(level, back, SoundEvents.FIRECHARGE_USE, 0.3f + 0.4f * (float) k, 0.8f + 0.5f * (float) k);
    }

    /**
     * An explosion BEHIND the player that shoves it forward: the blast sits at its back, the fire and the shock
     * ring blow out backward, smoke and dust roll out on the ground (strength: 1 = the start of the rush,
     * smaller for the pursuit).
     */
    public static void propulsion(ClientLevel level, Vec3 feet, Vec3 dir, float strength) {
        RandomSource r = level.random;
        Vec3 back = feet.add(dir.scale(-0.9)).add(0, 0.9, 0);
        big(level, back, dir.scale(-1));
        add(level, ModParticles.BIG_FLASH.get(), back, Vec3.ZERO);
        add(level, ModParticles.BLAST_RING.get(), back.add(dir.scale(-0.3)), dir.scale(-1.6 * strength));
        add(level, ModParticles.WIND_RING.get(), feet.add(0, 0.1, 0), new Vec3(0, 2.4 * strength, 0));
        for (int i = 0; i < (int) (20 * strength); i++) {
            add(level, ModParticles.BLAST_FIRE.get(), back.add(sphere(r, 0.3)), dir.scale(-0.35 - r.nextDouble() * 0.35).add(sphere(r, 0.1)));
        }
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI * 2 / 12;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            add(level, ModParticles.DUST_PUFF.get(), feet.add(out.scale(0.4)).add(0, 0.1, 0), out.scale(0.3).add(dir.scale(-0.15)));
            if (i % 3 == 0 && strength >= 1f) add(level, ModParticles.BLAST_SMOKE.get(), feet.add(out.scale(0.6)).add(0, 0.2, 0), out.scale(0.2).add(0, 0.03, 0));
        }
        sound(level, back, SoundEvents.GENERIC_EXPLODE, 1.3f * strength, 1.0f);
        sound(level, back, SoundEvents.FIRECHARGE_USE, 1.2f, 0.6f);
        EffectsManager.shake(back, 0.9f * strength, 9);
    }

    /** Each tick of the rush: a streak of energy and fire along the real path (it fades by itself). */
    public static void propulsionTrail(ClientLevel level, Vec3 prev, Vec3 cur, int tick) {
        RandomSource r = level.random;
        double len = cur.distanceTo(prev);
        int n = Math.max(1, (int) Math.ceil(len / 0.35));
        for (int i = 0; i < n; i++) {
            Vec3 p = prev.lerp(cur, (i + 0.5) / n);
            add(level, ModParticles.DASH_TRAIL.get(), p.add(0, 0.9, 0).add(sphere(r, 0.25)), Vec3.ZERO);
            add(level, ModParticles.BLAST_FIRE.get(), p.add(0, 0.6 + r.nextDouble() * 0.5, 0).add(sphere(r, 0.1)), Vec3.ZERO);
            if (r.nextDouble() < 0.4) add(level, ModParticles.BLAST_EMBER.get(), p.add(0, 0.8, 0), sphere(r, 0.1).add(0, 0.08, 0));
        }
        if (len > 0.3 && tick % 2 == 0) add(level, ModParticles.WIND_RING.get(), cur.add(0, 0.9, 0), cur.subtract(prev).normalize().scale(1.0));
    }

    /** The big explosion of the thrust: much stronger than the propulsion - a blinding burst in front of the
     * hands, a shock wave racing forward, a jet of fire, particles everywhere, the air rippling. */
    public static void pgBlast(ClientLevel level, Vec3 hands, Vec3 dir, Vec3 feet) {
        RandomSource r = level.random;
        Vec3 c = hands.add(dir.scale(0.8));
        big(level, c, dir);
        big(level, c.add(dir.scale(1.2)), dir);
        add(level, ModParticles.BIG_FLASH.get(), c, Vec3.ZERO);
        add(level, ModParticles.BIG_FLASH.get(), c.add(dir.scale(1.5)), Vec3.ZERO);
        add(level, ModParticles.ENERGY_FLASH.get(), c.add(dir.scale(0.6)), Vec3.ZERO);
        add(level, ModParticles.BLAST_RING.get(), c.add(dir.scale(0.4)), dir.scale(2.0));
        add(level, ModParticles.WIND_RING.get(), c.add(dir.scale(1.2)), dir.scale(2.8));
        add(level, ModParticles.WIND_RING.get(), c.add(dir.scale(2.6)), dir.scale(3.6));
        add(level, ModParticles.BLAST_RING.get(), feet.add(dir.scale(1.5)).add(0, 0.1, 0), new Vec3(0, 3.0, 0));
        for (int i = 0; i < 34; i++) {
            add(level, ModParticles.BLAST_FIRE.get(), c.add(sphere(r, 0.3)), dir.scale(0.45 + r.nextDouble() * 0.6).add(sphere(r, 0.12)));
        }
        for (int i = 0; i < 24; i++) add(level, ModParticles.BLAST_EMBER.get(), c, sphere(r, 0.8).add(dir.scale(0.3)).add(0, 0.2, 0));
        for (int i = 0; i < 12; i++) add(level, ModParticles.ENERGY_SPARK.get(), c, sphere(r, 0.7).add(dir.scale(0.4)));
        for (int k = 1; k <= 4; k++) {
            final int kk = k;
            EffectsManager.later(k, () -> {
                Vec3 q = c.add(dir.scale(1.1 * kk)).add(0, -0.1 * kk, 0);
                add(level, ModParticles.BIG_FIRE.get(), q, dir.scale(0.2));
                add(level, ModParticles.BLAST_FIRE.get(), q.add(sphere(r, 0.4)), dir.scale(0.3));
                if (kk % 2 == 0) add(level, ModParticles.BLAST_SMOKE.get(), q, dir.scale(0.08).add(0, 0.05, 0));
            });
        }
        sound(level, c, SoundEvents.GENERIC_EXPLODE, 2.2f, 0.6f);
        sound(level, c, SoundEvents.WARDEN_SONIC_BOOM, 0.9f, 0.9f);
        EffectsManager.shake(c, 1.8f, 16);
    }

    /** The blasted target hanging stunned in the air: smoke and a few embers coming off it. */
    public static void suspended(ClientLevel level, Vec3 body, int tick) {
        RandomSource r = level.random;
        if (tick % 2 == 0) add(level, ModParticles.BLAST_SMOKE.get(), body.add(sphere(r, 0.25)), new Vec3(0, 0.03, 0));
        if (r.nextInt(3) == 0) add(level, ModParticles.BLAST_EMBER.get(), body.add(sphere(r, 0.3)), sphere(r, 0.05).add(0, 0.06, 0));
    }

    /** Each tick of the pursuit: a short energy trail and pressure around the flying body. */
    public static void pursuitTrail(ClientLevel level, Vec3 feet, Vec3 vel) {
        RandomSource r = level.random;
        add(level, ModParticles.BLAST_FIRE.get(), feet.add(sphere(r, 0.2)), vel.scale(-0.15));
        add(level, ModParticles.BLAST_EMBER.get(), feet.add(0, 0.4, 0).add(sphere(r, 0.4)), vel.scale(-0.1));
        if (r.nextInt(3) == 0) add(level, ModParticles.BLAST_SMOKE.get(), feet.add(sphere(r, 0.2)), vel.scale(-0.05));
        add(level, ModParticles.DASH_TRAIL.get(), feet.add(0, 0.9, 0).add(sphere(r, 0.35)), Vec3.ZERO);
    }

    /** The hand closes on the foot: a snap of sparks and a burst of pressure. */
    public static void grabCatch(ClientLevel level, Vec3 at) {
        RandomSource r = level.random;
        add(level, ModParticles.BLAST_FLASH.get(), at, Vec3.ZERO);
        add(level, ModParticles.WIND_RING.get(), at, new Vec3(0, 1.4, 0));
        for (int i = 0; i < 10; i++) add(level, ModParticles.IMPACT_SPARK.get(), at, sphere(r, 0.4));
        sound(level, at, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.6f);
        sound(level, at, ModSounds.HIT_FINISHER.get(), 0.8f, 0.7f);
        EffectsManager.shake(at, 0.6f, 6);
    }

    /**
     * One tick of the spin (k: 0..1, grows with the speed): a circle of fire drawn by the swung body, embers
     * flung off it, pressure rings round the pair, a wind cloud on the ground if it is close; all of it builds up.
     */
    public static void spinTick(ClientLevel level, Vec3 centre, Vec3 body, Vec3 prevBody, double k, int tick) {
        RandomSource r = level.random;
        // the circle: particles left along the path of the body this tick
        int n = 2 + (int) Math.round(6 * k);
        for (int i = 0; i < n; i++) {
            Vec3 p = prevBody.lerp(body, (i + 1.0) / n);
            add(level, k > 0.35 ? ModParticles.BLAST_FIRE.get() : ModParticles.DASH_TRAIL.get(), p.add(sphere(r, 0.15)), Vec3.ZERO);
            if (r.nextDouble() < 0.3 + 0.5 * k) {
                Vec3 out = p.subtract(centre.x, p.y, centre.z).normalize();
                add(level, ModParticles.BLAST_EMBER.get(), p, out.scale(0.25 + 0.3 * k).add(0, 0.05, 0));
            }
        }
        if (k > 0.5 && r.nextDouble() < k) add(level, ModParticles.BLAST_SMOKE.get(), body.add(sphere(r, 0.3)), Vec3.ZERO);
        int every = Math.max(3, 10 - (int) Math.round(7 * k));
        if (tick % every == 0) {
            double radius = 1.4 + 1.3 * k;
            add(level, ModParticles.WIND_RING.get(), centre, new Vec3(0, radius, 0));
            sound(level, centre, SoundEvents.PLAYER_ATTACK_SWEEP, 0.5f + 0.5f * (float) k, 0.6f + 0.9f * (float) k);
        }
        Vec3 ground = groundBelow(level, centre, 3.5);
        if (ground != null && tick % 2 == 0) {
            double a = r.nextDouble() * Math.PI * 2;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            add(level, ModParticles.DUST_PUFF.get(), ground.add(out.scale(0.8)).add(0, 0.05, 0), out.scale(0.2 + 0.3 * k));
        }
        if (tick % 20 == 10) EffectsManager.shake(centre, 0.25f + 0.5f * (float) k, 6);
    }

    /** The throw: an explosion at the hand, a shock wave along the throw, a deep boom. */
    public static void grabThrow(ClientLevel level, Vec3 hand, Vec3 dir) {
        RandomSource r = level.random;
        big(level, hand, dir);
        add(level, ModParticles.BIG_FLASH.get(), hand, Vec3.ZERO);
        add(level, ModParticles.BLAST_RING.get(), hand.add(dir.scale(0.6)), dir.scale(2.4));
        add(level, ModParticles.WIND_RING.get(), hand.add(dir.scale(1.2)), dir.scale(3.0));
        add(level, ModParticles.WIND_RING.get(), hand, new Vec3(0, 3.2, 0));
        for (int i = 0; i < 24; i++) {
            add(level, ModParticles.BLAST_FIRE.get(), hand.add(sphere(r, 0.3)), dir.scale(0.35 + r.nextDouble() * 0.5).add(sphere(r, 0.08)));
        }
        sound(level, hand, SoundEvents.GENERIC_EXPLODE, 2.0f, 0.5f);
        sound(level, hand, SoundEvents.WARDEN_SONIC_BOOM, 1.0f, 0.6f);
        EffectsManager.shake(hand, 1.8f, 16);
    }

    /** Behind the thrown body: a long streak of fire, smoke and speed lines. */
    public static void thrownTrail(ClientLevel level, Vec3 c) {
        RandomSource r = level.random;
        add(level, ModParticles.BLAST_FIRE.get(), c.add(sphere(r, 0.3)), Vec3.ZERO);
        add(level, ModParticles.BLAST_SMOKE.get(), c.add(sphere(r, 0.3)), Vec3.ZERO);
        add(level, ModParticles.DASH_TRAIL.get(), c.add(sphere(r, 0.5)), Vec3.ZERO);
        add(level, ModParticles.BLAST_EMBER.get(), c, sphere(r, 0.12));
    }

    // ------------------------------------------------------------------ Explosive Rampage
    /** A ring of rocks thrown up round a crater (chunks of the real ground, client-only). */
    public static void rockRing(ClientLevel level, Vec3 centre, double radius, int n, float smin, float smax, int delay) {
        RandomSource r = level.random;
        double a0 = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double a = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.4;
            double d = radius * (0.85 + r.nextDouble() * 0.3);
            rock(level, centre.add(Math.cos(a) * d, 0, Math.sin(a) * d), smin + r.nextFloat() * (smax - smin), delay + r.nextInt(2), r);
        }
    }

    private static void fracture(ClientLevel level, Vec3 at, double radius, boolean quiet) {
        try {
            yesman.epicfight.api.utils.LevelUtil.circleSlamFracture(null, level, new Vec3(at.x, at.y - 0.5, at.z), radius, quiet, false);
        } catch (Throwable ignored) {
        }
    }

    /** The slam: a double explosion on the crater, a column of energy, rings, two rings of rocks, smoke, shake. */
    public static void slamImpact(ClientLevel level, Vec3 at, Vec3 dir) {
        RandomSource r = level.random;
        Vec3 g = groundBelow(level, at.add(0, 0.6, 0), 3.0);
        Vec3 c = g != null ? g : at;
        Vec3 down = new Vec3(0, -1, 0);
        big(level, c.add(0, 0.6, 0), down);
        add(level, ModParticles.BIG_FLASH.get(), c.add(0, 0.8, 0), Vec3.ZERO);
        add(level, ModParticles.BIG_FLASH.get(), c.add(0, 1.6, 0), Vec3.ZERO);
        add(level, ModParticles.ENERGY_FLASH.get(), c.add(0, 0.6, 0), Vec3.ZERO);
        add(level, ModParticles.ENERGY_FLASH.get(), c.add(0, 1.4, 0), Vec3.ZERO);
        add(level, ModParticles.BLAST_RING.get(), c.add(0, 0.08, 0), new Vec3(0, 5.0, 0));
        add(level, ModParticles.WIND_RING.get(), c.add(0, 0.25, 0), new Vec3(0, 6.0, 0));
        add(level, ModParticles.WIND_RING.get(), c.add(0, 1.2, 0), new Vec3(0, 3.2, 0));
        // the column of light and fire
        for (int i = 0; i < 26; i++) {
            add(level, i % 2 == 0 ? ModParticles.ENERGY_SPARK.get() : ModParticles.BLAST_FIRE.get(),
                    c.add(sphere(r, 0.4)).add(0, 0.3, 0), new Vec3(0, 0.45 + r.nextDouble() * 0.5, 0).add(sphere(r, 0.06)));
        }
        // the fire racing out over the ground
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI * 2 / 24;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            add(level, ModParticles.BIG_FIRE.get(), c.add(out.scale(0.5)).add(0, 0.2, 0), out.scale(0.32).add(0, 0.04, 0));
            if (i % 2 == 0) add(level, ModParticles.BLAST_SMOKE.get(), c.add(out.scale(0.8)).add(0, 0.3, 0), out.scale(0.22).add(0, 0.03, 0));
            add(level, ModParticles.DUST_PUFF.get(), c.add(out.scale(1.0)).add(0, 0.1, 0), out.scale(0.45));
        }
        for (int i = 0; i < 30; i++) add(level, ModParticles.ENERGY_SPARK.get(), c.add(0, 0.5, 0), sphere(r, 0.9).add(0, 0.35, 0));
        dirt(level, c, 50);
        fracture(level, c, 5.0, false);
        rockRing(level, c, 2.0, 10, 0.4f, 0.7f, 0);
        rockRing(level, c, 3.6, 14, 0.5f, 0.95f, 2);
        rockRing(level, c, 5.2, 18, 0.55f, 1.1f, 4);
        EffectsManager.later(2, () -> big(level, c.add(0, 1.2, 0), new Vec3(dir.x * 0.2, 1, dir.z * 0.2).normalize()));
        // the blast keeps growing: a second, wider ring of explosions round the crater
        EffectsManager.later(3, () -> {
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + r.nextDouble() * 0.3;
                Vec3 q = c.add(Math.cos(a) * 2.6, 0.5, Math.sin(a) * 2.6);
                big(level, q, new Vec3(Math.cos(a), 0.4, Math.sin(a)).normalize());
            }
            add(level, ModParticles.BLAST_RING.get(), c.add(0, 0.12, 0), new Vec3(0, 7.5, 0));
            add(level, ModParticles.WIND_RING.get(), c.add(0, 0.4, 0), new Vec3(0, 8.5, 0));
            sound(level, c, SoundEvents.GENERIC_EXPLODE, 2.0f, 0.4f);
        });
        EffectsManager.later(4, () -> {
            for (int i = 0; i < 14; i++) add(level, ModParticles.BLAST_SMOKE.get(), c.add(sphere(r, 1.6)).add(0, 0.8, 0), sphere(r, 0.04).add(0, 0.05, 0));
        });
        sound(level, c, SoundEvents.GENERIC_EXPLODE, 2.4f, 0.5f);
        sound(level, c, SoundEvents.WARDEN_SONIC_BOOM, 1.0f, 0.55f);
        sound(level, c, ModSounds.LAND_HEAVY.get(), 1.6f, 0.5f);
        EffectsManager.shake(c, 2.8f, 28);
    }

    /** Block bits of the ground at p flung up. */
    private static void dirt(ClientLevel level, Vec3 g, int n) {
        RandomSource r = level.random;
        BlockState state = level.getBlockState(BlockPos.containing(g.x, g.y - 0.5, g.z));
        if (state.isAir()) return;
        BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, s = 0.1 + r.nextDouble() * 0.3;
            level.addParticle(bits, g.x, g.y + 0.1, g.z, Math.cos(a) * s, 0.25 + r.nextDouble() * 0.35, Math.sin(a) * s);
        }
    }

    // ------------------------------------------------------------------ Explosive Descent
    /** Charging: embers and small flames rising round the body, a small pop now and then (k 0..1 builds up). */
    public static void auraTick(ClientLevel level, Vec3 feet, double k, int tick) {
        RandomSource r = level.random;
        int n = 2 + (int) (4 * k);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 0.5 + r.nextDouble() * 0.35;
            Vec3 p = feet.add(Math.cos(a) * d, 0.1 + r.nextDouble() * 1.8, Math.sin(a) * d);
            add(level, ModParticles.BLAST_EMBER.get(), p, new Vec3(-Math.sin(a) * 0.03, 0.06 + 0.05 * k, Math.cos(a) * 0.03));
        }
        if (tick % 3 == 0) {
            double a = r.nextDouble() * Math.PI * 2;
            add(level, ModParticles.BLAST_FIRE.get(), feet.add(Math.cos(a) * 0.7, 0.05, Math.sin(a) * 0.7), new Vec3(0, 0.05, 0));
        }
        if (tick % 6 == 0) {
            Vec3 pop = feet.add(sphere(r, 0.5).scale(1.6)).add(0, 1.0, 0);
            add(level, ModParticles.IMPACT_SPARK.get(), pop, sphere(r, 0.12));
            add(level, ModParticles.BLAST_FIRE.get(), pop, sphere(r, 0.05));
        }
        if (tick % 5 == 0) sound(level, feet, SoundEvents.FIRECHARGE_USE, 0.3f + 0.4f * (float) k, 0.6f + 0.4f * (float) k);
    }

    /** The roar: a shockwave on the ground, a column of fire and an explosion round the player. */
    public static void roar(ClientLevel level, Vec3 feet) {
        RandomSource r = level.random;
        big(level, feet.add(0, 1.0, 0), new Vec3(0, 1, 0));
        add(level, ModParticles.BIG_FLASH.get(), feet.add(0, 1.2, 0), Vec3.ZERO);
        add(level, ModParticles.BLAST_RING.get(), feet.add(0, 0.08, 0), new Vec3(0, 4.5, 0));
        add(level, ModParticles.WIND_RING.get(), feet.add(0, 0.3, 0), new Vec3(0, 5.0, 0));
        add(level, ModParticles.WIND_RING.get(), feet.add(0, 1.6, 0), new Vec3(0, 3.0, 0));
        for (int i = 0; i < 30; i++) add(level, ModParticles.BLAST_FIRE.get(), feet.add(sphere(r, 0.3)).add(0, 0.5, 0), new Vec3(0, 0.5 + r.nextDouble() * 0.6, 0).add(sphere(r, 0.05)));
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI * 2 / 20;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            add(level, ModParticles.DUST_PUFF.get(), feet.add(out.scale(0.6)).add(0, 0.1, 0), out.scale(0.5));
        }
        sound(level, feet, SoundEvents.GENERIC_EXPLODE, 1.6f, 0.6f);
        sound(level, feet, SoundEvents.WARDEN_SONIC_BOOM, 0.6f, 0.7f);
        EffectsManager.shake(feet, 1.4f, 14);
    }

    /**
     * The sphere of rock rising round the player (centre, radius): chunks of the ground pop up from below, the
     * lower ones first, and stay; at flyAt (age) they are blown outward.
     */
    public static void rockSphere(ClientLevel level, Vec3 centre, double radius, double groundY, int riseTicks, int flyAt) {
        RandomSource r = level.random;
        BlockState state = Blocks.STONE.defaultBlockState();
        BlockPos gp = BlockPos.containing(centre.x, groundY - 0.5, centre.z);
        BlockState g = level.getBlockState(gp);
        if (!g.isAir() && g.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL && g.isSolidRender(level, gp)) state = g;
        int rings = 9;
        for (int i = 0; i < rings; i++) {
            double el = -0.35 + (Math.PI / 2 + 0.35) * i / (rings - 1); // from a little below the equator to the top
            double rr = Math.cos(el) * radius;
            int n = Math.max(1, (int) Math.round(rr * 2 * Math.PI / 0.55));
            for (int j = 0; j < n; j++) {
                double az = (j + (i % 2) * 0.5) * Math.PI * 2 / n + r.nextDouble() * 0.1;
                Vec3 p = centre.add(Math.cos(az) * rr, Math.sin(el) * radius, Math.sin(az) * rr);
                if (p.y < groundY - 0.2) continue;
                final int delay = (int) Math.round(i * 1.4);
                final BlockState st = state;
                final double py = p.y;
                final Vec3 out = p.subtract(centre).normalize();
                Runnable spawn = () -> {
                    dev.bgcombat.entity.RockDebrisEntity e = dev.bgcombat.registry.ModEntities.ROCK_DEBRIS.get().create(level);
                    if (e == null) return;
                    e.state = st;
                    e.size = 0.62f + r.nextFloat() * 0.25f;
                    e.tiltX = (r.nextFloat() - 0.5f) * 60f;
                    e.tiltZ = (r.nextFloat() - 0.5f) * 60f;
                    // (tickCount goes up twice per tick for these client entities: ages are doubled)
                    e.riseTicks = riseTicks * 2;
                    e.restY = py - e.size * 0.5;
                    e.fromY = Math.min(e.restY, groundY - e.size);
                    e.restTicks = 400;
                    e.flyAt = (flyAt - delay) * 2;
                    double sp = 0.5 + r.nextDouble() * 0.5;
                    e.vx = out.x * sp;
                    e.vy = out.y * sp + 0.25;
                    e.vz = out.z * sp;
                    e.moveTo(p.x, e.fromY, p.z, r.nextFloat() * 360f, 0f);
                    EffectsManager.addClientEntity(e);
                };
                if (delay == 0) spawn.run();
                else EffectsManager.later(delay, spawn);
            }
        }
        sound(level, centre, SoundEvents.STONE_BREAK, 1.2f, 0.5f);
    }

    /** Dust and wind swirling at the foot of the sphere while it rises. */
    public static void sphereSwirl(ClientLevel level, Vec3 feet, double radius, int tick) {
        RandomSource r = level.random;
        for (int i = 0; i < 3; i++) {
            double a = tick * 0.5 + i * Math.PI * 2 / 3;
            Vec3 p = feet.add(Math.cos(a) * (radius + 0.4), 0.15, Math.sin(a) * (radius + 0.4));
            add(level, ModParticles.DUST_PUFF.get(), p, new Vec3(-Math.sin(a) * 0.2, 0.03, Math.cos(a) * 0.2));
        }
        if (tick % 4 == 0) add(level, ModParticles.WIND_RING.get(), feet.add(0, 0.2, 0), new Vec3(0, radius + 1.2, 0));
        if (tick % 3 == 0) sound(level, feet, SoundEvents.GRAVEL_BREAK, 0.7f, 0.5f + r.nextFloat() * 0.2f);
    }

    /** The point-blank blast on top of the sphere: one big explosion, rays of fire all round, the rock blown off. */
    public static void descentBurst(ClientLevel level, Vec3 at, Vec3 dir) {
        RandomSource r = level.random;
        big(level, at, dir);
        add(level, ModParticles.BIG_FLASH.get(), at, Vec3.ZERO);
        add(level, ModParticles.ENERGY_FLASH.get(), at, Vec3.ZERO);
        for (int i = 0; i < 14; i++) {
            Vec3 ray = sphere(r, 1.0).normalize();
            for (int k = 0; k < 5; k++) add(level, ModParticles.BLAST_FIRE.get(), at.add(ray.scale(0.3 + k * 0.35)), ray.scale(0.5 + 0.12 * k));
        }
        add(level, ModParticles.WIND_RING.get(), at, new Vec3(0, 4.5, 0));
        for (int i = 0; i < 24; i++) add(level, ModParticles.BLAST_SMOKE.get(), at.add(sphere(r, 1.2)), sphere(r, 0.12));
        sound(level, at, SoundEvents.GENERIC_EXPLODE, 2.0f, 0.55f);
        sound(level, at, SoundEvents.STONE_BREAK, 1.6f, 0.4f);
        EffectsManager.shake(at, 2.0f, 16);
    }

    /** The punch lands in the face: a small explosion, a flash. */
    public static void faceHit(ClientLevel level, Vec3 at, Vec3 dir) {
        small(level, at, dir);
        dashPunch(level, at, dir);
        add(level, ModParticles.BIG_FLASH.get(), at, Vec3.ZERO);
        sound(level, at, SoundEvents.GENERIC_EXPLODE, 0.8f, 1.2f);
        EffectsManager.shake(at, 1.2f, 6);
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
