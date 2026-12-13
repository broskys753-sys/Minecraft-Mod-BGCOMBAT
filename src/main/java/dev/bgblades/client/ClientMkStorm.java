package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.MkStormSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Malakor's ability 2 - the storm of cuts, on the client: while he slashes, a dome of red crescent cuts all round him
 * (his kama aura's red), packed and overlapping, with gold flashes of the blades going through and black chips off
 * the ground; the whistle of the kama non-stop; whoever is caught bleeds. At the end the dome bursts outward.
 */
public final class ClientMkStorm {
    private static final Map<Integer, Long> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientMkStorm() {}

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

    public static void onMessage(NetworkManager.MkStormMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == MkStormSystem.START) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == MkStormSystem.START) {
            STATES.put(m.ownerId(), ticks);
            if (owner != null) {
                sound(level, owner.position(), SoundEvents.TRIDENT_RIPTIDE_2, 0.8f, 1.3f);
                sound(level, owner.position(), SoundEvents.ENDER_DRAGON_FLAP, 0.6f, 1.6f);
            }
            return;
        }
        // END: the storm stops, they are thrown out
        STATES.remove(m.ownerId());
        if (owner instanceof LivingEntity a) burst(level, a);
        // the final: those it killed are cut to pieces - both arms, both legs and the head off, everything flying
        for (int id : m.doomed()) {
            if (level.getEntity(id) instanceof LivingEntity t) dismember(level, owner, t, mc);
        }
    }

    private static void dismember(ClientLevel level, Entity owner, LivingEntity t, Minecraft mc) {
        RandomSource r = level.random;
        Vec3 c = t.position().add(0, t.getBbHeight() * 0.55, 0);
        Vec3 away = owner == null ? new Vec3(0, 0, 1) : t.position().subtract(owner.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : away.normalize();
        Vec3 side = new Vec3(-away.z, 0, away.x);
        for (int i = 0; i < 5; i++) {
            Vec3 n = BladeFx.sphere(r, 1.0);
            if (n.lengthSqr() > 1e-4) SlashFx.arc(c.add(BladeFx.sphere(r, 0.3)), n, 0.8 + r.nextDouble() * 0.5, 0.1, r.nextDouble() * Math.PI * 2,
                    Math.toRadians(140 + r.nextDouble() * 80), 0.2, 9f);
        }
        SlashFx.flash(c, side.add(0, 0.6, 0), 3.4, 0.12, 6f);
        SlashFx.flash(c, side.scale(-1).add(0, 0.6, 0), 3.4, 0.12, 6f);
        if (dev.bgblades.combat.LimbSystem.hasLimbs(t)) {
            // each limb flung its own way (its side, away from him, up), slowed a moment like the head
            Vec3[] dirs = {side.scale(-1), side, side.scale(-0.6).add(away.scale(0.4)), side.scale(0.6).add(away.scale(0.4))};
            for (int limb = 0; limb < 4; limb++) {
                Vec3 v = dirs[limb].scale(0.22 + r.nextDouble() * 0.1).add(away.scale(0.1)).add(0, 0.42 + r.nextDouble() * 0.18, 0);
                dev.bgblades.client.fx.SeveredLimbs.fling(level, t, limb, v, 18, 0.35f);
            }
            Vec3 hv = away.scale(0.06).add(side.scale((r.nextDouble() - 0.5) * 0.08)).add(0, 0.66 + r.nextDouble() * 0.08, 0);
            dev.bgblades.client.fx.SeveredLimbs.head(level, t, hv, new org.joml.Vector3f(0.05f, 0.09f, 0.04f));
            dev.bgblades.client.fx.TornHalves.spawnLimbless(level, t, away.scale(0.16).add(0, 0.5, 0),
                    new org.joml.Vector3f(-0.18f, (float) r.nextGaussian() * 0.06f, (float) r.nextGaussian() * 0.06f));
            ClientImpale.markTorn(t.getId());
            for (int i = 0; i < 5; i++) BladeFx.spray(level, c, BladeFx.sphere(r, 1.0).add(0, 0.6, 0).normalize(), 10, 0.4);
        } else {
            BladeFx.spray(level, c, new Vec3(0, 1, 0), 20, 0.35);
        }
        dev.bgblades.client.fx.PhotonFx.blood(c, side, 12, 0.24);
        dev.bgblades.client.fx.PhotonFx.blood(c, side.scale(-1), 12, 0.24);
        sound(level, c, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.7f);
        sound(level, c, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.85f);
        sound(level, c, SoundEvents.SLIME_SQUISH, 1.0f, 0.6f);
        if (t == mc.player) BloodScreen.splash(1.0f);
    }

    public static void tick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            return;
        }
        CombatConfig cfg = CombatConfig.get();
        RandomSource r = level.random;
        Iterator<Map.Entry<Integer, Long>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Long> en = it.next();
            Entity e = level.getEntity(en.getKey());
            long age = ticks - en.getValue();
            if (!(e instanceof LivingEntity a) || !a.isAlive() || age > cfg.mkStormWindup + cfg.mkStormTicks + 40) {
                it.remove();
                continue;
            }
            long t = age - cfg.mkStormWindup;
            if (t < 0 || t >= cfg.mkStormTicks) continue;
            storm(level, a, cfg, r, t);
        }
    }

    /** One tick of the storm round a: a dome of red crescent cuts, packed and overlapping, new ones every tick;
     *  long gold flashes of the blades going through; black chips and dust thrown off the ground. */
    private static void storm(ClientLevel level, LivingEntity a, CombatConfig cfg, RandomSource r, long t) {
        Vec3 c = a.position().add(0, a.getBbHeight() * 0.45, 0);
        double R = cfg.mkStormRadius;
        for (int i = 0; i < 11; i++) {
            Vec3 n = BladeFx.sphere(r, 1.0);
            if (n.lengthSqr() < 1e-4) continue;
            Vec3 off = BladeFx.sphere(r, 0.9).multiply(1, 0.6, 1);
            double rad = R * (0.35 + r.nextDouble() * 0.5);
            double sweep = Math.toRadians(90 + r.nextDouble() * 130) * (r.nextBoolean() ? 1 : -1);
            SlashFx.arc(c.add(off), n, rad, (r.nextDouble() - 0.4) * 0.35, r.nextDouble() * Math.PI * 2, sweep,
                    0.12 + r.nextDouble() * 0.2, 7f + r.nextInt(5), r.nextFloat() < 0.3f ? 0.45f + r.nextFloat() * 0.25f : 0.85f + r.nextFloat() * 0.15f);
        }
        // the blades flashing through: long thin gold streaks, mostly oblique
        if (t % 2 == 0) {
            Vec3 p = c.add(BladeFx.sphere(r, R * 0.6).multiply(1, 0.5, 1));
            Vec3 d = new Vec3(r.nextDouble() - 0.5, (r.nextDouble() - 0.5) * 1.6, r.nextDouble() - 0.5);
            if (d.lengthSqr() > 1e-4) SlashFx.flash(p, d, R * (1.3 + r.nextDouble() * 0.8), 0.08 + r.nextDouble() * 0.05, 4f + r.nextInt(3));
        }
        // red mist, drops, black chips and dust off the ground
        for (int i = 0; i < 3; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            if (d.lengthSqr() < 1e-4) continue;
            Vec3 p = c.add(d.normalize().scale(R * (0.4 + r.nextDouble() * 0.6)));
            BladeFx.add(level, ModParticles.MK_MIST.get(), p, d.normalize().scale(0.03));
            BladeFx.add(level, ModParticles.MK_DROP.get(), p, BladeFx.sphere(r, 0.12).add(0, 0.05, 0));
        }
        for (int i = 0; i < 2; i++) {
            double ang = r.nextDouble() * Math.PI * 2, d = R * (0.3 + r.nextDouble() * 0.9);
            Vec3 g = a.position().add(Math.cos(ang) * d, 0.1, Math.sin(ang) * d);
            BladeFx.add(level, ModParticles.DARK_SHARD.get(), g, new Vec3(Math.cos(ang) * 0.12, 0.18 + r.nextDouble() * 0.2, Math.sin(ang) * 0.12));
            if (i == 0 && t % 3 == 0) BladeFx.add(level, ModParticles.MK_SMOKE.get(), g, new Vec3(Math.cos(ang) * 0.04, 0.02, Math.sin(ang) * 0.04));
        }
        if (t % 2 == 0) sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 0.55f, 1.2f + r.nextFloat() * 0.6f);
        if (t % 6 == 0) sound(level, c, SoundEvents.TRIDENT_RIPTIDE_1, 0.35f, 1.6f + r.nextFloat() * 0.3f);
        // whoever is caught bleeds where the cuts land, a blade flash right through it
        if (t % cfg.mkStormHitEvery == 0) {
            for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(R + 1), v -> v != a && v.isAlive())) {
                Vec3 vc = v.position().add(0, v.getBbHeight() * 0.5, 0);
                if (vc.distanceTo(c) > R + v.getBbWidth() * 0.5) continue;
                Vec3 at = vc.add(BladeFx.sphere(r, 0.35));
                BladeFx.spray(level, at, at.subtract(c).normalize(), 6, 0.2);
                Vec3 d = new Vec3(r.nextDouble() - 0.5, (r.nextDouble() - 0.5) * 1.8, r.nextDouble() - 0.5);
                if (d.lengthSqr() > 1e-4) SlashFx.flash(at, d, 3.2, 0.1, 5f);
                sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.5f, 1.3f);
                if (v == Minecraft.getInstance().player) BloodScreen.splash(0.35f);
            }
        }
    }

    /** The end: the dome bursts - big red crescents flung outward, flashes, red mist, a hard whoosh. */
    private static void burst(ClientLevel level, LivingEntity a) {
        RandomSource r = level.random;
        CombatConfig cfg = CombatConfig.get();
        Vec3 c = a.position().add(0, a.getBbHeight() * 0.45, 0);
        for (int i = 0; i < 18; i++) {
            Vec3 n = BladeFx.sphere(r, 1.0);
            if (n.lengthSqr() < 1e-4) continue;
            SlashFx.arc(c.add(BladeFx.sphere(r, 0.5)), n, cfg.mkStormRadius * (0.8 + r.nextDouble() * 0.5), 0.6 + r.nextDouble() * 0.6,
                    r.nextDouble() * Math.PI * 2, Math.toRadians(120 + r.nextDouble() * 120) * (r.nextBoolean() ? 1 : -1),
                    0.16 + r.nextDouble() * 0.18, 12f + r.nextInt(6));
        }
        for (int i = 0; i < 3; i++) {
            Vec3 d = new Vec3(r.nextDouble() - 0.5, (r.nextDouble() - 0.5) * 1.4, r.nextDouble() - 0.5);
            if (d.lengthSqr() > 1e-4) SlashFx.flash(c.add(BladeFx.sphere(r, 0.8)), d, cfg.mkStormRadius * 1.8, 0.1, 6f);
        }
        for (int i = 0; i < 40; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            if (d.lengthSqr() < 1e-4) continue;
            d = d.normalize();
            BladeFx.add(level, ModParticles.MK_MIST.get(), c.add(d.scale(cfg.mkStormRadius * 0.8)), d.scale(0.25 + r.nextDouble() * 0.15));
            if (i % 3 == 0) BladeFx.add(level, ModParticles.DARK_SHARD.get(), c.add(d.scale(cfg.mkStormRadius * 0.6)), d.scale(0.3));
        }
        sound(level, c, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f);
        sound(level, c, SoundEvents.TRIDENT_RIPTIDE_3, 0.8f, 1.0f);
        EffectsManager.shake(c, 0.9f, 8);
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent ev, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, ev, SoundSource.PLAYERS, vol, pitch, false);
    }
}
