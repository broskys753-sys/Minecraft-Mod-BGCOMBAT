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

    private static void add(ClientLevel level, ParticleOptions p, Vec3 at, Vec3 v) {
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
        for (int i = 0; i < n; i++) {
            Vec3 v = dir.scale(speed * (0.5 + r.nextDouble())).add(sphere(r, speed * 0.45)).add(0, 0.05, 0);
            add(level, ModParticles.BLOOD_DROP.get(), at.add(sphere(r, 0.05)), v);
        }
    }

    /**
     * The swing of a blade attack: a fan of pale streaks along the arc the blades cut through in front of the
     * body (a short sweep for the light hits, a wide one for the finisher).
     */
    public static void swing(ClientLevel level, Entity e, CombatAction action) {
        float yaw = e.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        boolean heavy = action.isFinisher();
        // the arc: from one side across the front to the other (direction alternates with the hand)
        int side = switch (action) {
            case M1_2, AIR_M1_2 -> -1;
            default -> 1;
        };
        double h = e.getBbHeight() * (action == CombatAction.M1_3 ? 0.45 : 0.62);
        int n = heavy ? 11 : 7;
        double span = heavy ? 2.4 : 1.7;
        for (int i = 0; i < n; i++) {
            double a = -span / 2 + span * i / (n - 1);
            Vec3 dir = fwd.scale(Math.cos(a)).add(right.scale(Math.sin(a) * side));
            Vec3 p = e.position().add(0, h + (heavy ? 0.4 * (i / (double) n - 0.5) : 0), 0).add(dir.scale(1.35));
            Vec3 tangent = right.scale(-Math.cos(a) * side).add(fwd.scale(Math.sin(a))).scale(0.18);
            add(level, ModParticles.SWING_STREAK.get(), p, tangent);
        }
        sound(level, e.position(), SoundEvents.PLAYER_ATTACK_SWEEP, heavy ? 0.9f : 0.6f, heavy ? 0.7f : 1.2f + level.random.nextFloat() * 0.2f);
    }

    /** A blade cuts into a body: blood sprays away from the attacker, steel sparks, a short crimson flash. */
    public static void cut(ClientLevel level, Vec3 at, Entity attacker, boolean heavy) {
        RandomSource r = level.random;
        Vec3 dir = attacker != null ? at.subtract(attacker.position().add(0, at.y - attacker.getY(), 0)) : new Vec3(0, 0, 1);
        dir = dir.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : dir.normalize();
        spray(level, at, dir, heavy ? 26 : 12, heavy ? 0.32 : 0.22);
        bleed(level, at, heavy ? 8 : 4);
        for (int i = 0; i < (heavy ? 10 : 5); i++) add(level, ModParticles.IMPACT_SPARK.get(), at.add(sphere(r, 0.15)), sphere(r, 0.35));
        add(level, ModParticles.BLADE_FLASH.get(), at, Vec3.ZERO);
        if (heavy) {
            add(level, ModParticles.WIND_RING.get(), at, dir.scale(2.2));
            EffectsManager.shake(at, 0.7f, 8);
        }
    }

    /** One blade bursting out of a forearm (elbow to hand): blood squirting, steel sparks, a crimson flash. */
    public static void bladeBurst(ClientLevel level, net.minecraft.world.entity.LivingEntity e, boolean right) {
        Vec3 elbow = ClientFxJoints.joint(e, right ? "Hand_R" : "Hand_L");
        Vec3 hand = ClientFxJoints.joint(e, right ? "Tool_R" : "Tool_L");
        if (elbow == null || hand == null) return;
        RandomSource r = level.random;
        Vec3 axis = hand.subtract(elbow);
        for (int i = 0; i < 6; i++) {
            Vec3 p = elbow.add(axis.scale(i / 5.0));
            Vec3 out = sphere(r, 1.0).normalize();
            spray(level, p, out, 3, 0.18);
            add(level, ModParticles.IMPACT_SPARK.get(), p, out.scale(0.3));
        }
        add(level, ModParticles.BLADE_FLASH.get(), elbow.add(axis.scale(0.5)), Vec3.ZERO);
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
        spray(level, brow, new Vec3(0, 1, 0).add(fwd.scale(0.4)).normalize(), 10, 0.16);
        bleed(level, brow, 5);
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
