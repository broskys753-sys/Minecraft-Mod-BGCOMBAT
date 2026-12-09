package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.BloodStains;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.ImpaleSystem;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import dev.bgblades.client.fx.TornHalves;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 1 - Impale, on the clients: the blood (run through, running down the blade while it hangs there, ripped
 * off when it is flung), the attacker's eyes locked on the target's, the local locks, the cooldown for the HUD.
 * The animations come with the server's action messages.
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = dev.bgblades.BGBlades.MOD_ID, value = net.minecraftforge.api.distmarker.Dist.CLIENT)
public final class ClientImpale {
    /** The local player's view, frozen while it impales (the pitch follows the target's eyes while it hangs). */
    private static boolean viewLocked;
    private static float lockYaw, lockPitch;
    private static final class State {
        int phase;
        int targetId = -1;
        long since;
    }

    /** attacker id -> its impale */
    private static final Map<Integer, State> STATES = new HashMap<>();
    /** entity id -> tick it was torn in two: its body is not drawn any more (the halves are). */
    private static final Map<Integer, Long> TORN = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientImpale() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values()) if (s.targetId == e.getId() && (s.phase == ImpaleSystem.HIT || s.phase == ImpaleSystem.THROW || s.phase == ImpaleSystem.FINAL)) return true;
        return false;
    }

    /** Test hook: the ability ready again at once (the server's cooldown is reset apart). */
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

    public static void onMessage(NetworkManager.ImpaleMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (attacker == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == ImpaleSystem.STAB) {
                cooldownTotal = Math.max(1, m.cooldown());
                viewLocked = true;
                lockYaw = mc.player.getYRot();
                lockPitch = mc.player.getXRot();
            }
        }
        if (m.phase() == ImpaleSystem.END) {
            STATES.remove(m.attackerId());
            if (attacker == mc.player) viewLocked = false;
            return;
        }
        State s = STATES.computeIfAbsent(m.attackerId(), k -> new State());
        s.phase = m.phase();
        s.targetId = m.targetId();
        s.since = ticks;
        if (!(attacker instanceof LivingEntity a)) return;
        RandomSource r = level.random;
        switch (m.phase()) {
            case ImpaleSystem.STAB -> sound(level, a.position(), SoundEvents.TRIDENT_THROW, 0.9f, 0.8f);
            case ImpaleSystem.HIT -> {
                if (!(target instanceof LivingEntity t)) return;
                // run through: blood blown out of its back, splashed on the ground and the walls behind it
                Vec3 fwd = t.position().subtract(a.position());
                fwd = new Vec3(fwd.x, 0, fwd.z).normalize();
                Vec3 chest = t.position().add(0, t.getBbHeight() * 0.62, 0);
                Vec3 back = chest.add(fwd.scale(0.3));
                BladeFx.spray(level, back, fwd.add(0, 0.25, 0).normalize(), 36, 0.36);
                BladeFx.spray(level, chest.subtract(fwd.scale(0.25)), fwd.scale(-1).add(0, 0.3, 0).normalize(), 12, 0.2);
                BladeFx.bleed(level, chest, 8);
                for (int i = 0; i < 8; i++) BladeFx.add(level, ModParticles.BLOOD_MIST.get(), back.add(BladeFx.sphere(r, 0.2)), fwd.scale(0.06));
                BladeFx.add(level, ModParticles.BLADE_FLASH.get(), chest, Vec3.ZERO);
                BloodStains.splatter(level, back, fwd, 12, 4.5);
                sound(level, chest, SoundEvents.TRIDENT_HIT, 1.0f, 0.75f);
                sound(level, chest, SoundEvents.SLIME_SQUISH, 1.0f, 0.6f);
                sound(level, chest, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 0.8f);
                EffectsManager.shake(chest, 0.7f, 8);
                if (t == mc.player) BloodScreen.splash(1.0f);
                else if (a == mc.player) BloodScreen.splash(0.35f);
            }
            case ImpaleSystem.THROW -> {
                if (target instanceof LivingEntity t) sound(level, t.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
            }
            case ImpaleSystem.FINAL -> sound(level, a.position(), SoundEvents.TRIDENT_THROW, 0.9f, 0.6f);
            case ImpaleSystem.TEAR -> {
                if (target instanceof LivingEntity t) tear(mc, level, a, t);
            }
            default -> {
            }
        }
    }

    public static void tick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            TORN.clear();
            return;
        }
        TORN.entrySet().removeIf(en -> {
            Entity e = level.getEntity(en.getKey());
            long age = ticks - en.getValue();
            return e == null ? age > 5 : age > 60 && e.isAlive();
        });
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ae = level.getEntity(en.getKey());
            if (!(ae instanceof LivingEntity a) || ticks - s.since > 200) {
                it.remove();
                continue;
            }
            Entity te = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            if (!(te instanceof LivingEntity t)) continue;
            long age = ticks - s.since;
            RandomSource r = level.random;
            if (s.phase == ImpaleSystem.HIT) {
                // blood running down the blade to the attacker's forearm, dripping off the hanging body
                Vec3 elbow = ClientFxJoints.joint(a, "Hand_R");
                Vec3 chest = t.position().add(0, t.getBbHeight() * 0.6, 0);
                if (elbow != null && age % 2 == 0) {
                    Vec3 p = chest.add(elbow.subtract(chest).scale(r.nextDouble()));
                    BladeFx.bleed(level, p, 1);
                }
                if (age % 3 == 0) BladeFx.bleed(level, t.position().add(0, 0.2 + r.nextDouble() * 0.6, 0), 1);
                if (age % 9 == 0) BladeFx.spray(level, chest, BladeFx.sphere(r, 1.0).normalize(), 4, 0.1);
                if (age % 14 == 0) sound(level, chest, SoundEvents.SLIME_SQUISH_SMALL, 0.5f, 0.7f + r.nextFloat() * 0.2f);
                if (a == mc.player) lookAt((LocalPlayer) a, t);
            } else if (s.phase == ImpaleSystem.THROW) {
                if (age <= 4 && a == mc.player) lookAt((LocalPlayer) a, t);
                if (age == 5) {
                    // ripped off the blade, flung to the right: an arc of blood
                    Vec3 chest = t.position().add(0, t.getBbHeight() * 0.6, 0);
                    float rad = a.getYRot() * Mth.DEG_TO_RAD;
                    Vec3 right = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
                    BladeFx.spray(level, chest, right.add(0, 0.4, 0).normalize(), 30, 0.34);
                    BladeFx.bleed(level, chest, 8);
                    BloodStains.splatter(level, chest, right, 10, 4.5);
                    sound(level, chest, SoundEvents.SLIME_SQUISH, 1.0f, 0.5f);
                    sound(level, chest, SoundEvents.TRIDENT_RETURN, 0.9f, 0.6f);
                    if (t == mc.player) BloodScreen.splash(0.7f);
                }
                if (age > 5 && age < 30 && age % 2 == 0) BladeFx.bleed(level, t.position().add(0, t.getBbHeight() * 0.5, 0), 1);
            } else if (s.phase == ImpaleSystem.FINAL) {
                Vec3 chest = t.position().add(0, t.getBbHeight() * 0.6, 0);
                if (a == mc.player) lookAt((LocalPlayer) a, t);
                if (age == 4) {
                    // the second blade goes in, lower: blood out of its belly and back
                    Vec3 fwd = new Vec3(t.getX() - a.getX(), 0, t.getZ() - a.getZ()).normalize();
                    Vec3 belly = t.position().add(0, t.getBbHeight() * 0.45, 0);
                    BladeFx.spray(level, belly.add(fwd.scale(0.3)), fwd.add(0, 0.2, 0).normalize(), 30, 0.34);
                    BladeFx.bleed(level, belly, 8);
                    BladeFx.add(level, ModParticles.BLADE_FLASH.get(), belly, Vec3.ZERO);
                    BloodStains.splatter(level, belly, fwd, 10, 4.0);
                    sound(level, belly, SoundEvents.TRIDENT_HIT, 1.0f, 0.65f);
                    sound(level, belly, SoundEvents.SLIME_SQUISH, 1.0f, 0.5f);
                    EffectsManager.shake(belly, 0.6f, 6);
                    if (t == mc.player) BloodScreen.splash(0.8f);
                } else if (age > 4 && age % 2 == 0) {
                    BladeFx.bleed(level, chest, 1);
                }
            }
        }
    }

    /** Torn in two at the waist: head/torso/arms flung to the attacker's right, the legs to its left. */
    private static void tear(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t) {
        RandomSource r = level.random;
        float rad = a.getYRot() * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
        Vec3 waist = t.position().add(0, t.getBbHeight() * 0.45, 0);
        TornHalves.spawn(level, t, right, right.scale(-1));
        TORN.put(t.getId(), ticks);
        // a burst of blood out of the waist, every way, and both ways along the tear
        BladeFx.spray(level, waist, right.add(0, 0.35, 0).normalize(), 40, 0.4);
        BladeFx.spray(level, waist, right.scale(-1).add(0, 0.3, 0).normalize(), 30, 0.34);
        for (int i = 0; i < 6; i++) BladeFx.spray(level, waist, BladeFx.sphere(r, 1.0).add(0, 0.4, 0).normalize(), 8, 0.28);
        BladeFx.bleed(level, waist, 16);
        for (int i = 0; i < 14; i++) BladeFx.add(level, ModParticles.BLOOD_MIST.get(), waist.add(BladeFx.sphere(r, 0.4)), BladeFx.sphere(r, 0.08));
        BloodStains.splatter(level, waist, right, 10, 5.0);
        BloodStains.splatter(level, waist, right.scale(-1), 8, 4.5);
        Vec3 fwd = new Vec3(t.getX() - a.getX(), 0, t.getZ() - a.getZ());
        if (fwd.lengthSqr() > 1e-4) BloodStains.splatter(level, waist, fwd.normalize(), 6, 3.5);
        BloodStains.pool(level, t.position().add(0, 0.05, 0), 1.6);
        sound(level, waist, SoundEvents.SLIME_SQUISH, 1.2f, 0.4f);
        sound(level, waist, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
        sound(level, waist, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.6f, 1.4f);
        sound(level, waist, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.6f);
        EffectsManager.shake(waist, 1.0f, 10);
        if (t == mc.player) BloodScreen.splash(1.0f);
        else if (a == mc.player) BloodScreen.splash(0.6f);
    }

    /** A torn body is not drawn any more: its two halves are. */
    @net.minecraftforge.eventbus.api.SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (!TORN.isEmpty() && TORN.containsKey(event.getEntity().getId())) event.setCanceled(true);
    }

    /** Another move cut this body in two: it is not drawn any more (its halves are). */
    public static void markTorn(int entityId) {
        TORN.put(entityId, ticks);
    }

    public static boolean isTorn(Entity e) {
        return e != null && TORN.containsKey(e.getId());
    }

    /**
     * The attacker stares the target in the eyes: head (and camera) tilted up to its eyes. Only the pitch - the
     * target hangs where the attacker faces, turning the yaw towards it would chase it round.
     */
    private static void lookAt(LocalPlayer p, LivingEntity t) {
        Vec3 d = t.getEyePosition().subtract(p.getEyePosition());
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        lockPitch = Mth.lerp(0.5f, lockPitch, pitch);
    }

    /** Every frame, after the mouse turned the player: back to the locked view (the mouse cannot move it). */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onRenderTick(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START || !viewLocked) return;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !isBusy(p)) {
            viewLocked = false;
            return;
        }
        p.setYRot(lockYaw);
        p.yRotO = lockYaw;
        p.setYHeadRot(lockYaw);
        p.yHeadRotO = lockYaw;
        p.setXRot(lockPitch);
        p.xRotO = lockPitch;
    }

    public static void clear() {
        viewLocked = false;
        STATES.clear();
        TORN.clear();
    }
}
