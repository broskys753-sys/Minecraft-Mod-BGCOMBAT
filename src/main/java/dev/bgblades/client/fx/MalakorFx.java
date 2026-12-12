package dev.bgblades.client.fx;

import dev.bgblades.combat.CombatAction;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Malakor's effects: the kama, the whoosh of each cut, the cuts that land, the X of the dash - all in the red of his kama's aura
 *  (only the ooze of the transformation, that coats the kama, is black). */
public final class MalakorFx {
    private MalakorFx() {}

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    /** Red splashed out at a point (the aura's red): glowing red drops flung out, a little red mist. */
    public static void redSplash(ClientLevel level, Vec3 at, Vec3 dir, int n) {
        RandomSource r = level.random;
        for (int i = 0; i < n; i++) {
            Vec3 v = BladeFx.sphere(r, 0.16).add(dir.scale(0.12 + r.nextDouble() * 0.12)).add(0, 0.06, 0);
            BladeFx.add(level, ModParticles.MK_DROP.get(), at.add(BladeFx.sphere(r, 0.08)), v);
        }
        for (int i = 0; i < n / 3 + 1; i++) {
            BladeFx.add(level, ModParticles.MK_MIST.get(), at.add(BladeFx.sphere(r, 0.2)), dir.scale(0.03).add(BladeFx.sphere(r, 0.02)));
        }
    }

    /** The transformation's ooze (it coats the kama black): black drops flung out, a little black mist. */
    public static void poisonSplash(ClientLevel level, Vec3 at, Vec3 dir, int n) {
        RandomSource r = level.random;
        for (int i = 0; i < n; i++) {
            Vec3 v = BladeFx.sphere(r, 0.16).add(dir.scale(0.12 + r.nextDouble() * 0.12)).add(0, 0.06, 0);
            BladeFx.add(level, ModParticles.POISON_DROP.get(), at.add(BladeFx.sphere(r, 0.08)), v);
        }
        for (int i = 0; i < n / 3 + 1; i++) {
            BladeFx.add(level, ModParticles.POISON_MIST.get(), at.add(BladeFx.sphere(r, 0.2)), dir.scale(0.03).add(BladeFx.sphere(r, 0.02)));
        }
    }

    /** One glowing red drop falling off a kama. */
    public static void drip(ClientLevel level, Vec3 at) {
        BladeFx.add(level, ModParticles.MK_DROP.get(), at, new Vec3(0, -0.02, 0));
    }

    /** A red sparkle on the point of a kama. */
    public static void glint(ClientLevel level, Vec3 at) {
        BladeFx.add(level, ModParticles.MK_GLINT.get(), at, Vec3.ZERO);
    }

    /** The whoosh of a cut (kind 10..14 from EffectsManager.swingCuts), red drops flung off the arc. */
    public static void swing(ClientLevel level, Entity e, CombatAction action, int kind) {
        RandomSource r = level.random;
        Vec3 at = e.position().add(0, e.getBbHeight() * 0.6, 0);
        switch (kind) {
            case 10 -> sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.75f, 1.55f + r.nextFloat() * 0.1f);
            case 11 -> sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.75f, 1.4f + r.nextFloat() * 0.1f);
            case 12 -> {
                sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 1.7f);
                sound(level, at, SoundEvents.TRIDENT_THROW, 0.5f, 1.6f);
            }
            case 13 -> {
                sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.9f);
                sound(level, at, SoundEvents.TRIDENT_RIPTIDE_1, 0.6f, 1.5f);
            }
            default -> {
                // the dash X: both kama at once, and the X itself in front of him
                sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.0f);
                sound(level, at, SoundEvents.TRIDENT_RIPTIDE_1, 0.7f, 1.7f);
                sound(level, at, SoundEvents.BREWING_STAND_BREW, 0.8f, 1.6f);
                xCut(level, e);
            }
        }
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        int n = kind >= 13 ? 8 : 4;
        for (int i = 0; i < n; i++) {
            Vec3 p = at.add(fwd.scale(0.9 + r.nextDouble() * 0.7)).add(BladeFx.sphere(r, 0.6));
            BladeFx.add(level, ModParticles.MK_DROP.get(), p, BladeFx.sphere(r, 0.1).add(fwd.scale(0.08)).add(0, 0.05, 0));
        }
    }

    /**
     * The big red X of the dash cut, in front of Malakor along his two cuts: "/" and "\" opening out from where
     * they cross, glowing, gone in about half a second.
     */
    public static void xCut(ClientLevel level, Entity e) {
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 centre = e.position().add(fwd.scale(1.7)).add(0, e.getBbHeight() * 0.62, 0);
        SlashFx.mark(e, centre, 48, 3.4, 0.28, true, 10f, true, 0.0);
        SlashFx.mark(e, centre, -48, 3.4, 0.28, true, 10f, true, 0.0);
        redSplash(level, centre, fwd, 14);
        BladeFx.add(level, ModParticles.MK_GLINT.get(), centre, Vec3.ZERO);
    }

    /** A kama cut landing: blood, red splashed into the wound, the cut mark in red. */
    public static void landed(ClientLevel level, Entity attacker, Entity target, Vec3 at, CombatAction action) {
        RandomSource r = level.random;
        Vec3 away = attacker != null ? at.subtract(attacker.position().add(0, at.y - attacker.getY(), 0)) : new Vec3(0, 0, 1);
        away = away.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : away.normalize();
        BladeFx.cut(level, at, attacker, action.isFinisher());
        redSplash(level, at, away, action.isFinisher() ? 16 : 8);
        switch (action) {
            case MK_M1_1 -> {
                SlashFx.mark(attacker, at, 42, 1.7, 0.1, false);
                sound(level, at, SoundEvents.TRIDENT_HIT, 0.8f, 1.5f + r.nextFloat() * 0.1f);
            }
            case MK_M1_2 -> {
                SlashFx.mark(attacker, at, -42, 1.7, 0.1, false);
                sound(level, at, SoundEvents.TRIDENT_HIT, 0.8f, 1.35f + r.nextFloat() * 0.1f);
            }
            case MK_M1_3 -> {
                SlashFx.mark(attacker, at, 82, 1.9, 0.11, false);
                sound(level, at, SoundEvents.TRIDENT_HIT, 0.85f, 1.25f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.7f, 1.3f);
            }
            case MK_M1_4 -> {
                SlashFx.mark(attacker, at, 0, 3.0, 0.2, true);
                BladeFx.add(level, ModParticles.MK_GLINT.get(), at, Vec3.ZERO);
                sound(level, at, SoundEvents.TRIDENT_HIT, 1.0f, 0.75f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.8f);
                sound(level, at, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.95f);
                EffectsManager.shake(at, 1.0f, 9);
            }
            default -> {
                sound(level, at, SoundEvents.TRIDENT_HIT, 0.9f, 1.1f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.8f, 1.2f);
            }
        }
        sound(level, at, SoundEvents.SLIME_SQUISH_SMALL, 0.6f, 1.4f);
    }
}
