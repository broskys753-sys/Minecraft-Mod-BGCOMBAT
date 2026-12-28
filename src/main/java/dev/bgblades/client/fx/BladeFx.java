package dev.bgblades.client.fx;

import dev.bgblades.client.ClientFxJoints;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The blade demon's effects: blood, steel sparks, crimson flashes, the arcs of the blades. */
public final class BladeFx {
    private BladeFx() {}

    public static Vec3 sphere(RandomSource r, double s) {
        return new Vec3((r.nextDouble() - 0.5) * 2 * s, (r.nextDouble() - 0.5) * 2 * s, (r.nextDouble() - 0.5) * 2 * s);
    }

    public static void add(ClientLevel level, ParticleOptions p, Vec3 at, Vec3 v) {
        // the flashes and the rings are Photon's now (bloom, a real shockwave); the old ones if it is off
        if (PhotonFx.on()) {
            if (p == ModParticles.BLADE_FLASH.get()) {
                PhotonFx.flash(at, 1.0f);
                return;
            }
            if (p == ModParticles.WIND_RING.get()) {
                PhotonFx.shockwave(at, v, v.length());
                return;
            }
        }
        level.addParticle(p, true, at.x, at.y, at.z, v.x, v.y, v.z);
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    /** Drops of blood flung out of a point (they fall), a little red mist. */
    public static void bleed(ClientLevel level, Vec3 at, int n) {
        RandomSource r = level.random;
        for (int i = 0; i < n; i++) add(level, ModParticles.BLOOD_DROP.get(), at.add(sphere(r, 0.1)), sphere(r, 0.14).add(0, 0.08, 0));
        if (n >= 3) add(level, ModParticles.BLOOD_MIST.get(), at, sphere(r, 0.02));
    }

    /** A spray of blood along a direction. */
    public static void spray(ClientLevel level, Vec3 at, Vec3 dir, int n, double speed) {
        RandomSource r = level.random;
        // Photon's drops (they fall and stop where they land); a third of the old ones still go (they stain)
        if (PhotonFx.on()) {
            PhotonFx.blood(at, dir, n, speed);
            n = Math.max(1, n / 3);
        }
        for (int i = 0; i < n; i++) {
            Vec3 v = dir.scale(speed * (0.5 + r.nextDouble())).add(sphere(r, speed * 0.45)).add(0, 0.05, 0);
            add(level, ModParticles.BLOOD_DROP.get(), at.add(sphere(r, 0.05)), v);
        }
    }

    /** A blow of Akaza's that landed: no blood - a flash of blue where it lands. */
    public static void landed(ClientLevel level, Entity attacker, Entity target, Vec3 at, CombatAction action, int window) {
        if (action.isMuichiroM1() || action == CombatAction.MUICHIRO_DASH_SLASH) MuichiroFx.landed(level, attacker, target, at, action);
        else if (action.isGenosM1() || action == CombatAction.GENOS_DASH_PUNCH) GenosFx.landed(level, attacker, target, at, action);
        else if (action.isIgrisM1()) IgrisFx.landed(level, attacker, target, at, action);
        else if (action.isGojos()) GojoFx.landed(level, attacker, target, at, action);
        else AkazaFx.landed(level, attacker, at, action, window);
        SrM1Fx.landed(attacker, target, action);
    }

    /** A body thrown by the execution slash hits the ground: a dust ring, black shards, a shake. */
    public static void groundSlam(ClientLevel level, Entity target) {
        RandomSource r = level.random;
        Vec3 c = target.position().add(0, 0.1, 0);
        add(level, ModParticles.WIND_RING.get(), c, new Vec3(0, 3.0, 0));
        for (int i = 0; i < 18; i++) {
            double a = i * Math.PI * 2 / 18;
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            add(level, ModParticles.DUST_PUFF.get(), c.add(d.scale(0.4)), d.scale(0.16 + r.nextDouble() * 0.06).add(0, 0.03, 0));
        }
        for (int i = 0; i < 10; i++) add(level, ModParticles.DARK_SHARD.get(), c.add(sphere(r, 0.3)), sphere(r, 0.25).add(0, 0.2, 0));
        bleed(level, c.add(0, 0.3, 0), 4);
        BloodStains.pool(level, target.position(), 1.5 + r.nextDouble() * 0.5); // where the body crashed down
        EffectsManager.shake(c, 0.8f, 8);
    }

    /** A blade cuts into a body: blood sprays away from the attacker; darkness bursts out of the wound - a black
     *  flash, black shards, a puff of black smoke (no more crimson light). */
    public static void cut(ClientLevel level, Vec3 at, Entity attacker, boolean heavy) {
        RandomSource r = level.random;
        Vec3 dir = attacker != null ? at.subtract(attacker.position().add(0, at.y - attacker.getY(), 0)) : new Vec3(0, 0, 1);
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        spray(level, at, dir, heavy ? 26 : 12, heavy ? 0.32 : 0.22);
        bleed(level, at, heavy ? 8 : 4);
        // blood thrown onto the ground and the walls around: splats, streaks, specks
        BloodStains.splatter(level, at, dir, heavy ? 12 : 5, heavy ? 4.5 : 3.0);
        var flash = ModParticles.DARK_FLASH.get();
        var shard = ModParticles.DARK_SHARD.get();
        var smoke = ModParticles.SHADOW_TRAIL.get();
        add(level, flash, at, Vec3.ZERO);
        for (int i = 0; i < (heavy ? 16 : 7); i++) add(level, shard, at.add(sphere(r, 0.15)), sphere(r, 0.3).add(dir.scale(0.15)));
        for (int i = 0; i < (heavy ? 8 : 3); i++) add(level, smoke, at.add(sphere(r, 0.2)), sphere(r, 0.06).add(dir.scale(0.05)));
        if (heavy) {
            // a ring of smoke blown out round the blow
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI * 2 / 16;
                Vec3 d = side.scale(Math.cos(a)).add(0, Math.sin(a), 0);
                add(level, smoke, at.add(d.scale(0.3)), d.scale(0.22));
            }
            EffectsManager.shake(at, 0.7f, 8);
        }
    }

}
