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

    /** The whoosh of one cut, on the frame it swings (kind: 0 right slash, 1 left, 2/3 the two cuts of the X, 4 the execution). */
    public static void swing(ClientLevel level, Entity e, CombatAction action, int kind) {
        if (kind >= 10) {
            MalakorFx.swing(level, e, action, kind);
            return;
        }
        RandomSource r = level.random;
        Vec3 at = e.position().add(0, e.getBbHeight() * 0.6, 0);
        switch (kind) {
            case 0 -> sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.5f + r.nextFloat() * 0.1f);
            case 1 -> {
                sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.75f, 1.25f + r.nextFloat() * 0.1f);
                sound(level, at, SoundEvents.TRIDENT_THROW, 0.45f, 1.6f);
            }
            case 2 -> sound(level, at, SoundEvents.TRIDENT_THROW, 0.8f, 1.4f + r.nextFloat() * 0.1f);
            case 3 -> sound(level, at, SoundEvents.TRIDENT_THROW, 0.85f, 1.12f + r.nextFloat() * 0.1f);
            case 5 -> { // the heel drop: just the whoosh of the leg
                sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.8f);
                return;
            }
            case 6 -> {
                sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 1.0f);
                sound(level, at, SoundEvents.TRIDENT_THROW, 0.7f, 1.3f);
            }
            default -> {
                sound(level, at, SoundEvents.TRIDENT_RIPTIDE_1, 0.8f, 1.35f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.65f);
            }
        }
        // a few black shards and a wisp of darkness thrown off the arc in front of the body
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        int n = kind == 4 ? 10 : 4;
        for (int i = 0; i < n; i++) {
            Vec3 p = at.add(fwd.scale(1.0 + r.nextDouble() * 0.6)).add(sphere(r, 0.6));
            add(level, i % 2 == 0 ? ModParticles.DARK_SHARD.get() : ModParticles.SHADOW_TRAIL.get(), p, sphere(r, 0.12).add(fwd.scale(0.1)));
        }
    }

    /**
     * A cut that landed: each M1 has its own mark and sound.
     * 1st: a level black slash, metallic and sharp. 2nd: the other way, a little bigger, a different ring.
     * 3rd: "/" on the first cut, "\" on the second - an X - with a crimson flash where they cross.
     * 4th: a big black X with crimson edges, black shards blown out, a much heavier sound and a shake.
     */
    public static void landed(ClientLevel level, Entity attacker, Entity target, Vec3 at, CombatAction action, int window) {
        if (action.isMalakorAttack()) {
            MalakorFx.landed(level, attacker, target, at, action);
            return;
        }
        if (dev.bgblades.combat.SeiranM1.is(action) || action == CombatAction.SR_DASH_PUNCH) {
            // Seiran's blows: no blood, no ink - a flash of blue where the blow lands
            SeiranFx.landed(level, attacker, at, action, window);
            return;
        }
        if (dev.bgblades.combat.KryosM1.is(action)) {
            // Kryos' cleaver bites: a burst of the cold blue fire, a little blood, ice and steel ringing
            PhotonFx.coldFlame(at, 1.8f);
            PhotonFx.coldFlame(at.add(0, 0.3, 0), 1.3f);
            spray(level, at, at.subtract(attacker.position()).multiply(1, 0, 1).normalize(), 8, 0.22);
            sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 1.3f);
            sound(level, at, SoundEvents.GLASS_HIT, 0.8f, 0.7f);
            sound(level, at, SoundEvents.CHAIN_HIT, 0.6f, 1.2f);
            if (action == CombatAction.KR_M1_4) {
                PhotonFx.coldFlame(at, 2.4f);
                sound(level, at, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0f, 0.6f);
            }
            return;
        }
        RandomSource r = level.random;
        Boolean oneArm = dev.bgblades.client.ClientLimbs.oneArmRight(attacker);
        if (oneArm != null && (action == CombatAction.M1_3 || action == CombatAction.M1_4)) {
            if (action == CombatAction.M1_3) {
                // the thrust: one short straight cut, blood blown out the back
                cut(level, at, attacker, false);
                SlashFx.mark(attacker, at, 0, 0.9, 0.12, false);
                sound(level, at, SoundEvents.TRIDENT_HIT, 0.9f, 1.1f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.8f, 1.2f);
            } else {
                // the kick: a heavy thud that sends it flying
                add(level, ModParticles.IMPACT_PUFF.get(), at, Vec3.ZERO);
                for (int i = 0; i < 8; i++) add(level, ModParticles.IMPACT_SPARK.get(), at.add(sphere(r, 0.15)), sphere(r, 0.35));
                bleed(level, at, 4);
                sound(level, at, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.6f);
                sound(level, at, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 0.9f, 1.0f);
                EffectsManager.shake(at, 0.9f, 8);
            }
            return;
        }
        switch (action) {
            case M1_1, AIR_M1_1 -> {
                cut(level, at, attacker, false);
                SlashFx.mark(attacker, at, 40, 1.6, 0.09, false);
                sound(level, at, SoundEvents.TRIDENT_HIT, 0.8f, 1.45f + r.nextFloat() * 0.1f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_STRONG, 0.6f, 1.2f);
            }
            case M1_2, AIR_M1_2 -> {
                cut(level, at, attacker, false);
                SlashFx.mark(attacker, at, -40, 1.8, 0.11, false);
                sound(level, at, SoundEvents.TRIDENT_HIT, 0.85f, 1.2f + r.nextFloat() * 0.1f);
                sound(level, at, SoundEvents.CHAIN_BREAK, 0.7f, 1.6f);
            }
            case M1_3, AIR_M1_3 -> {
                cut(level, at, attacker, false);
                if (window == 0) {
                    SlashFx.mark(attacker, at, 48, 1.8, 0.11, false);
                    sound(level, at, SoundEvents.TRIDENT_HIT, 0.85f, 1.32f);
                } else {
                    SlashFx.mark(attacker, at, -48, 1.8, 0.11, false);
                    add(level, ModParticles.DARK_FLASH.get(), at, Vec3.ZERO);
                    for (int i = 0; i < 10; i++) add(level, ModParticles.DARK_SHARD.get(), at.add(sphere(r, 0.1)), sphere(r, 0.3));
                    sound(level, at, SoundEvents.TRIDENT_HIT, 0.9f, 1.02f);
                    sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.8f, 1.25f);
                }
            }
            case M1_4 -> {
                cut(level, at, attacker, true);
                SlashFx.mark(attacker, at, 40, 3.0, 0.2, true);
                SlashFx.mark(attacker, at, -40, 3.0, 0.2, true);
                add(level, ModParticles.DARK_FLASH.get(), at, Vec3.ZERO);
                Vec3 away = attacker != null ? at.subtract(attacker.position().add(0, at.y - attacker.getY(), 0)) : new Vec3(0, 0, 1);
                away = away.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : away.normalize();
                for (int i = 0; i < 34; i++) {
                    Vec3 v = sphere(r, 0.45).add(away.scale(0.35 * r.nextDouble()));
                    add(level, ModParticles.DARK_SHARD.get(), at.add(sphere(r, 0.2)), v);
                }
                for (int i = 0; i < 18; i++) add(level, ModParticles.SHADOW_TRAIL.get(), at.add(sphere(r, 0.3)), sphere(r, 0.4));
                sound(level, at, SoundEvents.GENERIC_EXPLODE, 0.55f, 1.7f);
                sound(level, at, SoundEvents.TRIDENT_HIT, 1.0f, 0.7f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.75f);
                sound(level, at, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.9f);
                EffectsManager.shake(at, 1.1f, 10);
                if (target != null) {
                    // blood and black dust trailing behind the body thrown away
                    for (int k = 1; k <= 10; k += 2) {
                        EffectsManager.later(k, () -> {
                            ClientLevel lv = net.minecraft.client.Minecraft.getInstance().level;
                            if (target.isRemoved() || lv == null) return;
                            Vec3 c = target.position().add(0, target.getBbHeight() * 0.5, 0);
                            bleed(lv, c, 3);
                            add(lv, ModParticles.DARK_SHARD.get(), c, sphere(lv.random, 0.05));
                        });
                    }
                }
            }
            case M1_4_AIR_KICK -> {
                // the heel drop: no blade, no explosion - the kick and the ground breaking under the target
                add(level, ModParticles.IMPACT_PUFF.get(), at, Vec3.ZERO);
                for (int i = 0; i < 6; i++) add(level, ModParticles.IMPACT_SPARK.get(), at.add(sphere(r, 0.15)), sphere(r, 0.3));
                sound(level, at, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.7f);
                sound(level, at, dev.bgblades.registry.ModSounds.LAND_HEAVY.get(), 1.0f, 0.8f);
                if (target != null) {
                    EffectsManager.groundFracture(level, target);
                    Vec3 c = target.position().add(0, 0.1, 0);
                    for (int i = 0; i < 14; i++) {
                        double a = i * Math.PI * 2 / 14;
                        Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
                        add(level, ModParticles.DUST_PUFF.get(), c.add(d.scale(0.4)), d.scale(0.14).add(0, 0.03, 0));
                    }
                }
                EffectsManager.shake(at, 0.8f, 8);
            }
            case DASH_SLASH -> {
                cut(level, at, attacker, false);
                SlashFx.mark(attacker, at, 30, 2.0, 0.13, false);
                for (int i = 0; i < 8; i++) add(level, ModParticles.SHADOW_TRAIL.get(), at.add(sphere(r, 0.2)), sphere(r, 0.3));
                sound(level, at, SoundEvents.TRIDENT_HIT, 0.9f, 1.15f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.8f, 1.1f);
            }
            default -> cut(level, at, attacker, false);
        }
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
        // Malakor's cuts: the red of his kama's aura in place of the black
        boolean red = attacker != null && dev.bgblades.client.ClientCharacters.isMalakor(attacker);
        var flash = red ? ModParticles.BLADE_FLASH.get() : ModParticles.DARK_FLASH.get();
        var shard = red ? ModParticles.MK_GLINT.get() : ModParticles.DARK_SHARD.get();
        var smoke = red ? ModParticles.MK_MIST.get() : ModParticles.SHADOW_TRAIL.get();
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

    /** The wet sound of the blades / horns sinking back in. */
    public static void sheatheSound(ClientLevel level, Entity e, boolean horns) {
        Vec3 at = e.position().add(0, e.getBbHeight() * (horns ? 0.9 : 0.6), 0);
        if (horns) {
            sound(level, at, SoundEvents.BONE_BLOCK_BREAK, 0.8f, 0.5f);
        } else {
            sound(level, at, SoundEvents.TRIDENT_RETURN, 0.8f, 0.5f);
            sound(level, at, SoundEvents.HONEY_BLOCK_SLIDE, 0.9f, 0.6f);
        }
    }

    /** One blade bursting out of a forearm (elbow to hand): blood squirting, steel sparks, a crimson flash. */
    public static void bladeBurst(ClientLevel level, net.minecraft.world.entity.LivingEntity e, boolean right) {
        Vec3 elbow = ClientFxJoints.joint(e, right ? "Hand_R" : "Hand_L");
        Vec3 hand = ClientFxJoints.joint(e, right ? "Tool_R" : "Tool_L");
        if (elbow == null || hand == null) return;
        RandomSource r = level.random;
        Vec3 axis = hand.subtract(elbow);
        for (int i = 0; i < 8; i++) {
            Vec3 p = elbow.add(axis.scale(i / 7.0));
            Vec3 out = sphere(r, 1.0).normalize();
            spray(level, p, out, 7, 0.24);  // the forearm torn open all along the blade: a burst of blood
            bleed(level, p, 3);
            add(level, ModParticles.IMPACT_SPARK.get(), p, out.scale(0.3));
        }
        for (int i = 0; i < 4; i++) add(level, ModParticles.BLOOD_MIST.get(), elbow.add(axis.scale(r.nextDouble())), sphere(r, 0.04));
        add(level, ModParticles.BLADE_FLASH.get(), elbow.add(axis.scale(0.5)), Vec3.ZERO);
        BloodStains.splatter(level, elbow.add(axis.scale(0.5)), sphere(r, 1.0).normalize(), 6, 3.0);
        BloodStains.pool(level, e.position(), 1.1 + r.nextDouble() * 0.5);
        sound(level, elbow, SoundEvents.TRIDENT_RETURN, 0.9f, 0.6f + r.nextFloat() * 0.1f);
        sound(level, elbow, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 0.8f, 0.7f);
    }

    /** The horns tearing out of the forehead. */
    public static void hornBurst(ClientLevel level, net.minecraft.world.entity.LivingEntity e) {
        Vec3 head = ClientFxJoints.joint(e, "Head");
        if (head == null) return;
        RandomSource r = level.random;
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 brow = head.add(0, 0.42, 0).add(fwd.scale(0.2));
        spray(level, brow, new Vec3(0, 1, 0).add(fwd.scale(0.4)).normalize(), 18, 0.18);
        bleed(level, brow, 8);
        spray(level, brow, fwd, 8, 0.12); // running down the face
        for (int i = 0; i < 6; i++) add(level, ModParticles.IMPACT_SPARK.get(), brow, sphere(r, 0.25).add(0, 0.15, 0));
        sound(level, brow, SoundEvents.BONE_BLOCK_BREAK, 1.0f, 0.6f);
    }

    /** The whole transformation burst (the blades are out): a dark crimson shockwave, blood all round. */
    public static void transformBurst(ClientLevel level, Entity e) {
        RandomSource r = level.random;
        Vec3 c = e.position().add(0, e.getBbHeight() * 0.55, 0);
        add(level, ModParticles.WIND_RING.get(), e.position().add(0, 0.1, 0), new Vec3(0, 3.2, 0));
        add(level, ModParticles.WIND_RING.get(), c, new Vec3(0, 2.2, 0));
        add(level, ModParticles.BLADE_FLASH.get(), c, Vec3.ZERO);
        for (int i = 0; i < 18; i++) {
            double a = i * Math.PI * 2 / 18;
            Vec3 out = new Vec3(Math.cos(a), 0.2 + r.nextDouble() * 0.3, Math.sin(a));
            add(level, ModParticles.BLOOD_DROP.get(), c.add(out.scale(0.3)), out.scale(0.25 + r.nextDouble() * 0.15));
        }
        for (int i = 0; i < 4; i++) add(level, ModParticles.BLOOD_MIST.get(), c.add(sphere(r, 0.5)), sphere(r, 0.04));
        sound(level, c, SoundEvents.WITHER_SPAWN, 0.25f, 1.6f);
        EffectsManager.shake(c, 0.6f, 8);
    }

    /** Small drips from the blades while transformed (now and then). */
    public static void drip(ClientLevel level, Vec3 at) {
        add(level, ModParticles.BLOOD_DROP.get(), at, new Vec3(0, -0.02, 0));
    }
}
