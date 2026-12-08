package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.BloodStains;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.RisingSystem;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 3 - Rising slash, on the clients: the cut that throws the body up, the trail of the leap, the slam and
 * its devastating impact (Epic Fight's ground fracture, smoke, dust, a hard jolt of the camera), the local view
 * held on the body from the launch to the impact, the cooldown for the HUD.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientRising {
    private static final class State {
        int phase;
        int targetId = -1;
        long since;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;
    private static boolean viewLocked;

    private ClientRising() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && s.phase >= RisingSystem.LAUNCH && s.phase < RisingSystem.IMPACT) return true;
        return false;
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

    // ================================================================== messages
    public static void onMessage(NetworkManager.RisingMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (attacker == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == RisingSystem.START) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == RisingSystem.END) {
            STATES.remove(m.attackerId());
            if (attacker == mc.player) viewLocked = false;
            return;
        }
        State s = STATES.computeIfAbsent(m.attackerId(), k -> new State());
        s.phase = m.phase();
        s.since = ticks;
        if (m.targetId() >= 0) s.targetId = m.targetId();
        if (!(attacker instanceof LivingEntity a)) return;
        Vec3 pos = new Vec3(m.x(), m.y(), m.z());
        Vec3 fwd = new Vec3(m.dx(), 0, m.dz());
        switch (m.phase()) {
            case RisingSystem.START -> sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.6f);
            case RisingSystem.MISS -> sound(level, a.position(), SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.8f, 0.7f);
            case RisingSystem.LAUNCH -> {
                if (target instanceof LivingEntity t) launched(mc, level, a, t, fwd);
                if (a == mc.player) viewLocked = true;
            }
            case RisingSystem.LEAP -> {
                BladeFx.add(level, ModParticles.DUST_PUFF.get(), a.position().add(0, 0.1, 0), new Vec3(0, 0.05, 0));
                ClientTendrils.smoke(level, a.position(), 0.25f);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.8f);
                sound(level, a.position(), SoundEvents.ENDER_DRAGON_FLAP, 0.5f, 1.6f);
            }
            case RisingSystem.SLAM -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
                sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_3, 0.8f, 0.9f);
            }
            case RisingSystem.IMPACT -> {
                impact(mc, level, a, target, pos);
                if (a == mc.player) viewLocked = false;
            }
            default -> {
            }
        }
    }

    /** The upward cut lands: blood thrown up, a tall crimson cut in the air, dust thrown up from under it. */
    private static void launched(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t, Vec3 fwd) {
        Vec3 at = t.position().add(0, t.getBbHeight() * 0.5, 0);
        BladeFx.spray(level, at, new Vec3(0, 1, 0).add(fwd.scale(0.3)).normalize(), 28, 0.4);
        BladeFx.bleed(level, at, 8);
        BloodStains.splatter(level, at, fwd, 6, 3.0);
        SlashFx.mark(a, at, 86, 2.6, 0.18, true);
        ClientTendrils.smoke(level, t.position(), 0.35f);
        sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.7f);
        sound(level, at, SoundEvents.TRIDENT_HIT, 1.0f, 0.6f);
        sound(level, at, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 0.9f, 1.1f);
        EffectsManager.shake(at, 0.8f, 8);
        if (t == mc.player) BloodScreen.splash(0.6f);
    }

    /** Into the ground: the ground breaks wide, smoke and dust roll out, the camera jolts hard. */
    private static void impact(Minecraft mc, ClientLevel level, LivingEntity a, Entity target, Vec3 feet) {
        EffectsManager.groundFractureAt(level, feet, 4.2);
        ClientTendrils.smoke(level, feet, 1.0f);
        Vec3 at = feet.add(0, 0.4, 0);
        BladeFx.bleed(level, at, 14);
        for (int i = 0; i < 4; i++) BladeFx.spray(level, at, BladeFx.sphere(level.random, 1.0).add(0, 0.9, 0).normalize(), 8, 0.32);
        BloodStains.pool(level, feet.add(0, 0.05, 0), 1.6);
        SlashFx.mark(a, at.add(0, 0.6, 0), 48, 2.4, 0.16, true);
        SlashFx.mark(a, at.add(0, 0.6, 0), -48, 2.4, 0.16, true);
        sound(level, at, SoundEvents.GENERIC_EXPLODE, 1.0f, 0.55f);
        sound(level, at, SoundEvents.ANVIL_LAND, 0.5f, 0.45f);
        sound(level, at, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.4f, 0.6f);
        sound(level, at, SoundEvents.SLIME_SQUISH, 1.0f, 0.5f);
        if (a == mc.player) EffectsManager.shakeHard(2.8f, 18);
        else if (target == mc.player) EffectsManager.shakeHard(3.2f, 20);
        else EffectsManager.shake(at, 2.6f, 16);
        if (target == mc.player) BloodScreen.splash(0.9f);
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        ticks++;
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ae = level.getEntity(en.getKey());
            if (!(ae instanceof LivingEntity a) || ticks - s.since > 100) {
                it.remove();
                continue;
            }
            Entity te = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            if (s.phase == RisingSystem.LEAP || s.phase == RisingSystem.SLAM) {
                // the leap and the fall: a dark streak behind him
                BladeFx.add(level, ModParticles.SHADOW_TRAIL.get(), a.position().add(0, a.getBbHeight() * 0.5, 0), Vec3.ZERO);
                BladeFx.add(level, ModParticles.DARK_SHARD.get(), a.position().add(0, a.getBbHeight() * 0.6, 0), BladeFx.sphere(level.random, 0.08));
            }
            if (te instanceof LivingEntity t && s.phase >= RisingSystem.LAUNCH && s.phase < RisingSystem.IMPACT && ticks % 2 == 0) {
                BladeFx.bleed(level, t.position().add(0, t.getBbHeight() * 0.5, 0), 1);
            }
        }
    }

    /** Every frame from the launch to the impact: the view on the body (the mouse cannot move it). */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !viewLocked) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        State s = p == null ? null : STATES.get(p.getId());
        if (p == null || s == null || mc.level == null) {
            viewLocked = false;
            return;
        }
        Entity t = s.targetId >= 0 ? mc.level.getEntity(s.targetId) : null;
        if (t == null) return;
        float pt = event.renderTickTime;
        Vec3 tp = new Vec3(Mth.lerp(pt, t.xo, t.getX()), Mth.lerp(pt, t.yo, t.getY()), Mth.lerp(pt, t.zo, t.getZ()));
        Vec3 d = tp.add(0, t.getBbHeight() * 0.5, 0).subtract(p.getEyePosition(pt));
        if (d.horizontalDistanceSqr() < 0.05) return;
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = Mth.clamp((float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG), -70f, 80f);
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setYHeadRot(yaw);
        p.yHeadRotO = yaw;
        p.setXRot(pitch);
        p.xRotO = pitch;
    }

    public static void clear() {
        STATES.clear();
        viewLocked = false;
    }
}
