package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.RushTrailFx;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.ShadowSlashSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 1 - shadow slash, on the client: the key let go (the local owner tells the server), the dash driven here
 * along the look (the first body in the way reported), the owner not drawn while he dashes - only the black smoke
 * trail - and the effects: the vanishing, the cut on the one passed through, the reappearing behind it.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientSlash {
    private static final class State {
        int phase = ShadowSlashSystem.AIM;
        long since;
        boolean released, reported;
        Vec3 dir = Vec3.ZERO;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    /** Bodies waiting for the final's split (they stand still), and when they started to. */
    private static final Map<Integer, Long> DOOMED = new HashMap<>();
    private static final DustParticleOptions INK = new DustParticleOptions(new Vector3f(0.02f, 0.02f, 0.025f), 1.8f);
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientSlash() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    /** In the stance or with the arm out: standing still. */
    public static boolean isStill(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s != null && s.phase != ShadowSlashSystem.DASH;
    }

    /** Dashing: a shadow, not drawn. */
    public static boolean isHidden(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s != null && s.phase == ShadowSlashSystem.DASH;
    }

    /** Cut, waiting for the final's split: it does not move. */
    public static boolean isDoomed(Entity e) {
        return e != null && DOOMED.containsKey(e.getId());
    }

    public static int phaseOf(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s == null ? -1 : s.phase;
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

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    private static Vec3 facing(float yawDeg) {
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.SlashMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (owner == mc.player && m.phase() != ShadowSlashSystem.AIM) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == ShadowSlashSystem.DASH) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == ShadowSlashSystem.END) {
            STATES.remove(m.ownerId());
            return;
        }
        if (m.phase() == ShadowSlashSystem.SPLIT) {
            if (target instanceof LivingEntity t) split(mc, level, owner, t);
            return;
        }
        if (!(owner instanceof LivingEntity a)) return;
        State s = STATES.computeIfAbsent(m.ownerId(), k -> new State());
        RandomSource rnd = level.random;
        if (m.phase() != ShadowSlashSystem.CUT) {
            s.phase = m.phase();
            s.since = ticks;
        }
        switch (m.phase()) {
            case ShadowSlashSystem.AIM -> {
                sound(level, a.position(), SoundEvents.ARMOR_EQUIP_NETHERITE, 0.7f, 0.6f);
                s.released = false;
                s.reported = false;
            }
            case ShadowSlashSystem.DASH -> {
                s.dir = facing(a.getYRot());
                // gone: a burst of black where he stood, a crack of air
                Vec3 p = a.position().add(0, a.getBbHeight() * 0.5, 0);
                for (int i = 0; i < 10; i++) level.addParticle(INK, p.x + rnd.nextGaussian() * 0.3, p.y + rnd.nextGaussian() * 0.5,
                        p.z + rnd.nextGaussian() * 0.3, 0, 0, 0);
                dev.bgblades.client.fx.PhotonFx.dark(p, 0.9f);
                BladeFx.add(level, ModParticles.WIND_RING.get(), a.position().add(0, 0.1, 0), new Vec3(0, 1.8, 0));
                sound(level, p, SoundEvents.ENDER_DRAGON_FLAP, 0.8f, 1.9f);
                sound(level, p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.5f);
            }
            case ShadowSlashSystem.CUT -> {
                if (target instanceof LivingEntity t) cutFx(mc, level, a, t, s);
            }
            case ShadowSlashSystem.FINAL -> {
                // it would die of the cut: the film, for him (and for it, if it is the player here)
                if (target != null) {
                    DOOMED.put(target.getId(), ticks);
                    if (a == mc.player || target == mc.player) SlashCinema.begin(mc, target);
                }
            }
            case ShadowSlashSystem.AFTER -> {
                // back out of the shadow: black motes fall off him
                Vec3 p = a.position().add(0, a.getBbHeight() * 0.5, 0);
                for (int i = 0; i < 16; i++) level.addParticle(INK, p.x + rnd.nextGaussian() * 0.35, p.y + rnd.nextGaussian() * 0.5,
                        p.z + rnd.nextGaussian() * 0.35, 0, -0.02, 0);
                sound(level, p, SoundEvents.ARMOR_EQUIP_NETHERITE, 0.8f, 1.3f);
                if (a == mc.player) {
                    Vec3 v = a.getDeltaMovement();
                    a.setDeltaMovement(0, Math.min(v.y, 0), 0);
                }
            }
            default -> { }
        }
    }

    /** The final's end: the body falls in two at the waist, the top half thrown on the way the cut went. */
    private static void split(Minecraft mc, ClientLevel level, Entity owner, LivingEntity t) {
        DOOMED.remove(t.getId());
        State s = owner == null ? null : STATES.get(owner.getId());
        Vec3 d = s != null && s.dir.lengthSqr() > 1e-4 ? s.dir : owner != null ? facing(owner.getYRot()) : Vec3.ZERO;
        dev.bgblades.client.fx.TornHalves.spawn(level, t, d.scale(0.9), d.scale(-0.25));
        ClientImpale.markTorn(t.getId());
        Vec3 waist = t.position().add(0, t.getBbHeight() * 0.45, 0);
        Vec3 side = new Vec3(-d.z, 0, d.x);
        BladeFx.spray(level, waist, new Vec3(0, 1, 0), 30, 0.5);
        BladeFx.spray(level, waist, d.add(0, 0.4, 0).normalize(), 16, 0.4);
        BladeFx.spray(level, waist, side.add(0, 0.3, 0).normalize(), 8, 0.3);
        BladeFx.spray(level, waist, side.scale(-1).add(0, 0.3, 0).normalize(), 8, 0.3);
        RandomSource rnd = level.random;
        for (int i = 0; i < 10; i++)
            BladeFx.add(level, ModParticles.BLOOD_MIST.get(), waist.add(BladeFx.sphere(rnd, 0.35)), BladeFx.sphere(rnd, 0.04).add(0, 0.02, 0));
        dev.bgblades.client.fx.BloodStains.pool(level, t.position().add(0, 0.05, 0), 1.8);
        // the cut through the waist lights up as it comes apart
        dev.bgblades.client.fx.PhotonFx.arc(waist, new Vec3(0, 1, 0), side, 1.4f);
        dev.bgblades.client.fx.PhotonFx.flash(waist, 1.4f);
        dev.bgblades.client.fx.PhotonFx.sparks(waist, side, true);
        dev.bgblades.client.fx.PhotonFx.sparks(waist, side.scale(-1), true);
        sound(level, waist, SoundEvents.SLIME_SQUISH, 1.2f, 0.5f);
        sound(level, waist, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.5f);
        EffectsManager.shake(waist, 0.6f, 6);
        if (t == mc.player) BloodScreen.splash(1.0f);
    }

    /** Cut in passing: a slash across its body, blood out of it, a white flash, the ring of the air he split. */
    private static void cutFx(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t, State s) {
        RandomSource rnd = level.random;
        Vec3 d = s.dir.lengthSqr() < 1e-4 ? facing(a.getYRot()) : s.dir;
        Vec3 chest = t.position().add(0, t.getBbHeight() * 0.6, 0);
        Vec3 side = new Vec3(-d.z, 0, d.x);
        // the cut: one long diagonal slash across the body and a short one crossing it
        SlashFx.mark(a, chest, 28, t.getBbHeight() * 1.25, 0.26, true, 14f, false, 0.05);
        SlashFx.mark(a, chest.add(0, 0.15, 0), 152, t.getBbHeight() * 0.7, 0.14, true, 10f, false, 0.2);
        BladeFx.add(level, ModParticles.BLADE_FLASH.get(), chest, Vec3.ZERO);
        BladeFx.spray(level, chest, d.add(0, 0.25, 0).normalize(), 22, 0.4);
        BladeFx.spray(level, chest, side.add(0, 0.3, 0).normalize(), 8, 0.3);
        BladeFx.spray(level, chest, side.scale(-1).add(0, 0.3, 0).normalize(), 8, 0.3);
        for (int i = 0; i < 6; i++)
            BladeFx.add(level, ModParticles.BLOOD_MIST.get(), chest.add(BladeFx.sphere(rnd, 0.3)), d.scale(0.06).add(BladeFx.sphere(rnd, 0.03)));
        for (int i = 0; i < 8; i++)
            BladeFx.add(level, ModParticles.IMPACT_SPARK.get(), chest, d.scale(0.25).add(BladeFx.sphere(rnd, 0.2)));
        BladeFx.add(level, ModParticles.WIND_RING.get(), chest, d.scale(1.4));
        // the light of the two cuts across the body: a long slant and a short one crossing it
        dev.bgblades.client.fx.PhotonFx.arc(chest, d, side.scale(0.88).add(0, 0.47, 0), 1.3f);
        dev.bgblades.client.fx.PhotonFx.arc(chest.add(0, 0.15, 0), d, side.scale(-0.9).add(0, 0.43, 0), 0.8f);
        dev.bgblades.client.fx.PhotonFx.sparks(chest, d.add(0, 0.3, 0), true);
        dev.bgblades.client.fx.BloodStains.splatter(level, chest, d, 6, 3.5);
        sound(level, chest, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.7f);
        sound(level, chest, SoundEvents.TRIDENT_HIT, 0.9f, 1.3f);
        sound(level, chest, SoundEvents.SLIME_SQUISH, 0.8f, 0.7f);
        EffectsManager.shake(chest, 0.7f, 6);
        if (t == mc.player) BloodScreen.splash(0.8f);
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        ticks++;
        SlashCinema.tick(mc);
        DOOMED.values().removeIf(at -> ticks - at > 20L * 6);
        CombatConfig cfg = CombatConfig.get();
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ae = level.getEntity(en.getKey());
            long limit = s.phase == ShadowSlashSystem.AIM ? cfg.slashMaxAimTicks + 40 : 20L * 4;
            if (!(ae instanceof LivingEntity a) || ticks - s.since > limit) {
                it.remove();
                continue;
            }
            if (s.phase == ShadowSlashSystem.DASH) {
                RushTrailFx.push(a);
                dev.bgblades.client.fx.PhotonFx.mote(a.position().add(0, a.getBbHeight() * 0.5, 0));
                Vec3 now = a.position(), was = new Vec3(a.xo, a.yo, a.zo);
                for (int i = 0; i < 3; i++) {
                    Vec3 p = was.lerp(now, level.random.nextDouble());
                    level.addParticle(INK, p.x + (level.random.nextDouble() - 0.5) * 0.4, p.y + a.getBbHeight() * (0.1 + 0.8 * level.random.nextDouble()),
                            p.z + (level.random.nextDouble() - 0.5) * 0.4, 0, 0, 0);
                }
            }
            if (a == mc.player) local(mc, mc.player, s, cfg);
        }
    }

    private static void local(Minecraft mc, LocalPlayer p, State s, CombatConfig cfg) {
        switch (s.phase) {
            case ShadowSlashSystem.AIM -> {
                // the key let go: the dash
                if (!s.released && !KeybindManager.ABILITY_1.isDown()) {
                    s.released = true;
                    NetworkManager.sendToServer(new NetworkManager.AbilityMsg(10, 0));
                }
                still(p);
            }
            case ShadowSlashSystem.DASH -> {
                if (ticks - s.since <= cfg.slashDashTicks) drive(mc, p, s, cfg);
                else still(p);
            }
            default -> still(p);
        }
    }

    private static void still(LocalPlayer p) {
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(0, Math.min(v.y, 0), 0);
    }

    /** The dash: straight along the way it set off, at full speed; the first body within reach ahead is reported. */
    private static void drive(Minecraft mc, LocalPlayer p, State s, CombatConfig cfg) {
        Vec3 f = s.dir.lengthSqr() < 1e-4 ? facing(p.getYRot()) : s.dir;
        p.setDeltaMovement(f.x * cfg.slashDashSpeed, Math.min(p.getDeltaMovement().y, 0), f.z * cfg.slashDashSpeed);
        if (p.horizontalCollision && p.onGround()) p.jumpFromGround();
        if (s.reported) return;
        // the stretch it covers this tick and the next, a little wider than the body
        Vec3 from = p.position();
        double reach = cfg.slashReach + cfg.slashDashSpeed;
        LivingEntity best = null;
        double bestAlong = Double.MAX_VALUE;
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach + 1.0),
                e -> e != p && e.isAlive() && e.isAttackable() && !e.isSpectator())) {
            Vec3 d = e.position().subtract(from);
            double along = d.x * f.x + d.z * f.z;
            double across = Math.abs(d.x * f.z - d.z * f.x);
            double halfWidth = e.getBbWidth() * 0.5 + 0.6;
            if (along < -halfWidth || along > reach || across > halfWidth || Math.abs(d.y) > 2.5) continue;
            if (along < bestAlong) {
                bestAlong = along;
                best = e;
            }
        }
        if (best != null) {
            s.reported = true;
            NetworkManager.sendToServer(new NetworkManager.SlashHitMsg(best.getId()));
        }
    }

    /** The whole move but the dash: the owner's movement keys do nothing (the dash ignores them too). */
    @SubscribeEvent
    public static void onInput(net.minecraftforge.client.event.MovementInputUpdateEvent event) {
        if (!isBusy(event.getEntity())) return;
        net.minecraft.client.player.Input in = event.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    /** Dashing: not drawn at all - only the trail shows. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (!STATES.isEmpty() && isHidden(event.getEntity())) event.setCanceled(true);
    }

    /** Dashing, seen from inside: no hands either. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderHand(net.minecraftforge.client.event.RenderHandEvent event) {
        if (isHidden(Minecraft.getInstance().player)) event.setCanceled(true);
    }

    public static void clear() {
        STATES.clear();
        DOOMED.clear();
        SlashCinema.clear();
    }
}
