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
 * Malakor's ability 2 - the storm of cuts, on the client: while he slashes, a ball of red cuts all round him (his
 * kama aura's red): fresh cuts flash everywhere inside it every tick - thick near its skin, thinner inside - with red
 * mist and drops flung off; the whistle of the kama non-stop; whoever is caught bleeds. At the end a burst of red
 * mist outward as they are thrown out.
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

    /** One tick of the storm round a. */
    private static void storm(ClientLevel level, LivingEntity a, CombatConfig cfg, RandomSource r, long t) {
        Vec3 c = a.position().add(0, a.getBbHeight() * 0.55, 0);
        double R = cfg.mkStormRadius;
        // fresh red cuts everywhere in the ball: most of them out near its skin, some inside
        for (int i = 0; i < 7; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            if (d.lengthSqr() < 1e-4) continue;
            d = d.normalize();
            double k = i < 5 ? 0.72 + r.nextDouble() * 0.28 : 0.3 + r.nextDouble() * 0.5;
            Vec3 p = c.add(d.scale(R * k));
            double ang = (r.nextBoolean() ? 1 : -1) * (20 + r.nextDouble() * 50) + (r.nextBoolean() ? 0 : 180);
            SlashFx.mark(a, p, ang, 0.9 + r.nextDouble() * 1.1, 0.07 + r.nextDouble() * 0.06, false, 5f + r.nextInt(4), true, 0.0);
        }
        // red mist and drops flung off the cuts
        for (int i = 0; i < 3; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            if (d.lengthSqr() < 1e-4) continue;
            Vec3 p = c.add(d.normalize().scale(R * (0.4 + r.nextDouble() * 0.6)));
            BladeFx.add(level, ModParticles.MK_MIST.get(), p, d.normalize().scale(0.03));
            BladeFx.add(level, ModParticles.MK_DROP.get(), p, BladeFx.sphere(r, 0.12).add(0, 0.05, 0));
        }
        if (t % 2 == 0) sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 0.55f, 1.2f + r.nextFloat() * 0.6f);
        if (t % 6 == 0) sound(level, c, SoundEvents.TRIDENT_RIPTIDE_1, 0.35f, 1.6f + r.nextFloat() * 0.3f);
        // whoever is caught bleeds where the cuts land
        if (t % cfg.mkStormHitEvery == 0) {
            for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(R + 1), v -> v != a && v.isAlive())) {
                Vec3 vc = v.position().add(0, v.getBbHeight() * 0.5, 0);
                if (vc.distanceTo(c) > R + v.getBbWidth() * 0.5) continue;
                Vec3 at = vc.add(BladeFx.sphere(r, 0.35));
                BladeFx.spray(level, at, at.subtract(c).normalize(), 6, 0.2);
                SlashFx.mark(a, at, r.nextDouble() * 360, 1.1, 0.1, false, 7f, true, 0.2);
                sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.5f, 1.3f);
                if (v == Minecraft.getInstance().player) BloodScreen.splash(0.35f);
            }
        }
    }

    /** The end: a burst of red mist and cuts thrown outward, a hard whoosh. */
    private static void burst(ClientLevel level, LivingEntity a) {
        RandomSource r = level.random;
        CombatConfig cfg = CombatConfig.get();
        Vec3 c = a.position().add(0, a.getBbHeight() * 0.55, 0);
        for (int i = 0; i < 40; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            if (d.lengthSqr() < 1e-4) continue;
            d = d.normalize();
            BladeFx.add(level, ModParticles.MK_MIST.get(), c.add(d.scale(cfg.mkStormRadius * 0.8)), d.scale(0.25 + r.nextDouble() * 0.15));
            if (i % 3 == 0) BladeFx.add(level, ModParticles.MK_GLINT.get(), c.add(d.scale(cfg.mkStormRadius)), d.scale(0.2));
        }
        sound(level, c, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f);
        sound(level, c, SoundEvents.TRIDENT_RIPTIDE_3, 0.8f, 1.0f);
        EffectsManager.shake(c, 0.9f, 8);
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent ev, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, ev, SoundSource.PLAYERS, vol, pitch, false);
    }
}
