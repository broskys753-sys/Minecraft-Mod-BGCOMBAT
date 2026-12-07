package dev.bgblades.client.fx;

import dev.bgblades.client.ClientFxJoints;
import dev.bgblades.client.ClientLimbs;
import dev.bgblades.combat.LimbSystem;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Blood and sounds of the limbs: a limb cut off, a limb growing back. */
public final class LimbFx {
    private LimbFx() {}

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    /** A limb was just cut off: blood everywhere - out of the stump, on the ground and the walls, on the screen. */
    public static void sever(ClientLevel level, LivingEntity e, int limb, byte to, byte from, Vec3 dir) {
        RandomSource r = level.random;
        Vec3 stump = ClientLimbs.stumpWorld(e, limb, to);
        if (stump == null) stump = e.position().add(0, e.getBbHeight() * (limb < 2 ? 0.7 : 0.25), 0);
        Vec3 out = dir.add(0, 0.6, 0).normalize();
        BladeFx.spray(level, stump, out, 34, 0.34);
        BladeFx.spray(level, stump, BladeFx.sphere(r, 1.0).normalize(), 14, 0.22);
        BladeFx.bleed(level, stump, 10);
        for (int i = 0; i < 8; i++) BladeFx.add(level, ModParticles.BLOOD_MIST.get(), stump.add(BladeFx.sphere(r, 0.2)), BladeFx.sphere(r, 0.06));
        BloodStains.splatter(level, stump, dir, 12, 4.5);
        BloodStains.pool(level, e.position(), 1.0 + r.nextDouble() * 0.5);
        sound(level, stump, SoundEvents.SLIME_SQUISH, 1.0f, 0.55f);
        sound(level, stump, SoundEvents.SKELETON_HURT, 0.8f, 0.5f);
        sound(level, stump, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 0.7f);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            if (e == mc.player) BloodScreen.splash(1.0f);
            else if (mc.player.distanceToSqr(e) < 16) BloodScreen.splash(0.45f); // close enough to get splashed
        }
        EffectsManager.shake(stump, 0.5f, 6);
    }

    public static void regenStart(ClientLevel level, LivingEntity e) {
        Vec3 c = e.position().add(0, e.getBbHeight() * 0.5, 0);
        sound(level, c, SoundEvents.HONEY_BLOCK_SLIDE, 1.0f, 0.5f);
        sound(level, c, SoundEvents.SLIME_SQUISH, 0.8f, 0.7f);
    }

    /** Every tick of a regeneration: wet fibres and blood while the muscle grows, then steam off the new limb. */
    public static void regenTick(ClientLevel level, LivingEntity e, ClientLimbs.View v, float p, int t) {
        RandomSource r = level.random;
        for (int limb = 0; limb < 4; limb++) {
            if (v.regrow[limb] == LimbSystem.INTACT) continue;
            Vec3 a = ClientLimbs.stumpWorld(e, limb, v.regrow[limb]);
            Vec3 b = limb < 2 ? ClientFxJoints.joint(e, limb == LimbSystem.ARM_R ? "Tool_R" : "Tool_L") : e.position();
            if (a == null || b == null) continue;
            if (p < ClientLimbs.MUSCLE_END) {
                float q = p / ClientLimbs.MUSCLE_END;
                Vec3 tip = a.add(b.subtract(a).scale(q));
                BladeFx.add(level, ModParticles.BLOOD_MIST.get(), tip.add(BladeFx.sphere(r, 0.08)), BladeFx.sphere(r, 0.02));
                if (t % 2 == 0) BladeFx.bleed(level, tip, 1);
                if (t % 3 == 0) BladeFx.add(level, ModParticles.EMBER.get(), tip, BladeFx.sphere(r, 0.05));
                if (t % 7 == 0) sound(level, tip, SoundEvents.SLIME_SQUISH_SMALL, 0.7f, 0.6f + r.nextFloat() * 0.3f);
            } else if (p < ClientLimbs.PALE_END) {
                Vec3 at = a.add(b.subtract(a).scale(r.nextDouble()));
                level.addParticle(ParticleTypes.CLOUD, at.x, at.y, at.z, (r.nextDouble() - 0.5) * 0.02, 0.04 + r.nextDouble() * 0.03, (r.nextDouble() - 0.5) * 0.02);
                if (t % 4 == 0) level.addParticle(ParticleTypes.POOF, at.x, at.y, at.z, 0, 0.03, 0);
                int first = (int) Math.ceil(ClientLimbs.MUSCLE_END * dev.bgblades.config.CombatConfig.get().regenTicks);
                if (t == first) sound(level, at, SoundEvents.FIRE_EXTINGUISH, 0.6f, 1.4f); // the hiss of the steam
            }
        }
    }
}
