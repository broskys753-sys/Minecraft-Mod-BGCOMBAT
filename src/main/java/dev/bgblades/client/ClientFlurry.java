package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.FlurrySystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 4 - blade flurry, on the client: the two filaments shot out of his forearms at the body (or at nothing,
 * and back), biting, hauling it in, let go; the six cuts (blood, sparks, the ring of each); the rising cut that
 * throws it up - or splits it in two from below.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientFlurry {
    private static final class State {
        int phase = FlurrySystem.SHOOT;
        int targetId = -1;
        long since, shotAt = -1, latchAt = -1, letGoAt = -1;
        int reach = 1;
        Vec3 dir = Vec3.ZERO;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientFlurry() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    /** Caught by the filaments, being cut: it does not move. */
    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && (s.phase == FlurrySystem.LATCH || s.phase == FlurrySystem.COMBO || s.phase == FlurrySystem.CUT
                    || s.phase == FlurrySystem.FINISH)) return true;
        return false;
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

    private static Vec3 chest(Entity t) {
        return t.position().add(0, t.getBbHeight() * 0.6, 0);
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.FlurryMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            if (m.phase() == FlurrySystem.SHOOT || m.phase() == FlurrySystem.MISS) cooldownTotal = Math.max(1, m.cooldown());
            readyAt = ticks + m.cooldown();
        }
        if (m.phase() == FlurrySystem.END) {
            STATES.remove(m.ownerId());
            return;
        }
        if (!(owner instanceof LivingEntity a)) return;
        State s = STATES.computeIfAbsent(m.ownerId(), k -> new State());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (target != null) s.targetId = target.getId();
        RandomSource rnd = level.random;
        if (m.phase() != FlurrySystem.CUT) {
            s.phase = m.phase();
            s.since = ticks;
        }
        switch (m.phase()) {
            case FlurrySystem.SHOOT -> {
                s.shotAt = ticks;
                s.reach = Math.max(1, m.index());
                sound(level, a.position(), SoundEvents.FISHING_BOBBER_THROW, 1.0f, 0.5f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.8f, 0.6f);
            }
            case FlurrySystem.MISS -> {
                s.shotAt = ticks;
                Vec3 l = a.getLookAngle();
                s.dir = l;
                sound(level, a.position(), SoundEvents.FISHING_BOBBER_THROW, 1.0f, 0.5f);
            }
            case FlurrySystem.LATCH -> {
                s.latchAt = ticks;
                if (target instanceof LivingEntity t) {
                    BladeFx.spray(level, chest(t), a.position().subtract(t.position()).normalize().add(0, 0.3, 0), 12, 0.35);
                    sound(level, chest(t), SoundEvents.TRIDENT_HIT, 1.0f, 0.8f);
                    sound(level, chest(t), SoundEvents.SLIME_SQUISH, 0.8f, 0.6f);
                    if (t == mc.player) BloodScreen.splash(0.5f);
                }
                sound(level, a.position(), SoundEvents.CROSSBOW_LOADING_END, 1.0f, 0.6f);
            }
            case FlurrySystem.COMBO -> {
                s.letGoAt = ticks;
                dev.bgblades.client.fx.SlashFx.arm(a, dev.bgblades.combat.CombatAction.FL_COMBO);
                sound(level, a.position(), SoundEvents.ARMOR_EQUIP_CHAIN, 0.8f, 0.6f);
            }
            case FlurrySystem.CUT -> {
                if (target instanceof LivingEntity t) {
                    int i = m.index();
                    Vec3 c = chest(t);
                    Vec3 side = new Vec3(-(t.getZ() - a.getZ()), 0, t.getX() - a.getX());
                    side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
                    Vec3 out = i % 2 == 0 ? side : side.scale(-1);
                    if (i == 4) out = BladeFx.sphere(rnd, 1).add(0, 0.2, 0).normalize();
                    BladeFx.add(level, ModParticles.BLADE_FLASH.get(), c, Vec3.ZERO);
                    // each cut's crescent of light, in the cut's own plane
                    Vec3 f = t.position().subtract(a.position());
                    f = new Vec3(f.x, 0, f.z);
                    f = f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
                    Vec3 sd = new Vec3(-f.z, 0, f.x), up = new Vec3(0, 1, 0);
                    switch (i) {
                        case 0 -> dev.bgblades.client.fx.PhotonFx.arc(c, f, sd.scale(-0.6).add(0, 0.8, 0), 1.1f);
                        case 1 -> dev.bgblades.client.fx.PhotonFx.arc(c, f, sd.scale(0.6).add(0, 0.8, 0), 1.1f);
                        case 2 -> dev.bgblades.client.fx.PhotonFx.arc(c, up, sd.scale(-1), 1.2f);
                        case 3 -> dev.bgblades.client.fx.PhotonFx.arc(c, up, sd, 1.2f);
                        case 4 -> {
                            dev.bgblades.client.fx.PhotonFx.arc(c, up, sd, 1.8f);
                            dev.bgblades.client.fx.PhotonFx.arc(c, up, sd.scale(-1), 1.8f);
                        }
                        default -> {
                            dev.bgblades.client.fx.PhotonFx.arc(c, f, sd.add(up).normalize(), 1.2f);
                            dev.bgblades.client.fx.PhotonFx.arc(c, f, sd.scale(-1).add(up).normalize(), 1.2f);
                        }
                    }
                    dev.bgblades.client.fx.PhotonFx.sparks(c, out.add(0, 0.3, 0), i >= 4);
                    BladeFx.spray(level, c, out.add(0, 0.25, 0).normalize(), 10 + i * 2, 0.35);
                    for (int k = 0; k < 5; k++)
                        level.addParticle(ParticleTypes.CRIT, c.x, c.y, c.z, rnd.nextGaussian() * 0.4, rnd.nextGaussian() * 0.3, rnd.nextGaussian() * 0.4);
                    sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.1f + i * 0.08f);
                    sound(level, c, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.9f + rnd.nextFloat() * 0.3f);
                    EffectsManager.shake(c, 0.18f + 0.04f * i, 3);
                    if (t == mc.player) BloodScreen.splash(0.35f);
                }
            }
            case FlurrySystem.FINISH -> {
                dev.bgblades.client.fx.SlashFx.arm(a, dev.bgblades.combat.CombatAction.FL_FINISH);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.5f);
            }
            case FlurrySystem.FINAL_CUT -> {
                if (target instanceof LivingEntity t) {
                    Vec3 c = chest(t);
                    BladeFx.add(level, ModParticles.BLADE_FLASH.get(), c, Vec3.ZERO);
                    BladeFx.add(level, ModParticles.WIND_RING.get(), c, new Vec3(0, 2.0, 0));
                    Vec3 f = t.position().subtract(a.position());
                    f = new Vec3(f.x, 0, f.z);
                    f = f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
                    dev.bgblades.client.fx.PhotonFx.arc(c, new Vec3(-f.z, 0, f.x), f.scale(-1).add(0, -0.4, 0), 1.6f);
                    dev.bgblades.client.fx.PhotonFx.sparks(c, new Vec3(0, 1, 0), true);
                    BladeFx.spray(level, c, new Vec3(0, 1, 0), 26, 0.5);
                    sound(level, c, SoundEvents.PLAYER_ATTACK_CRIT, 1.2f, 0.6f);
                    sound(level, c, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.5f);
                    EffectsManager.shake(c, 0.6f, 6);
                    if (t == mc.player) BloodScreen.splash(0.9f);
                }
            }
            case FlurrySystem.SPLIT -> {
                if (target instanceof LivingEntity t) {
                    // the rising cut opens it from below: the halves fall apart sideways
                    Vec3 d = t.position().subtract(a.position());
                    d = new Vec3(d.x, 0, d.z);
                    d = d.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : d.normalize();
                    Vec3 side = new Vec3(-d.z, 0, d.x);
                    dev.bgblades.client.fx.TornHalves.spawnSplit(level, t, side.add(d.scale(0.4)), side.scale(-1).add(d.scale(0.4)));
                    dev.bgblades.client.fx.PhotonFx.arc(chest(t), side, d.scale(-1).add(0, -0.4, 0), (float) (t.getBbHeight() * 0.85));
                    dev.bgblades.client.fx.PhotonFx.splitLine(t.position(), t.getBbHeight(), side);
                    ClientImpale.markTorn(t.getId());
                    for (int i = 0; i <= 6; i++) {
                        Vec3 p = t.position().add(0, t.getBbHeight() * (0.1 + 0.9 * i / 6.0), 0);
                        BladeFx.spray(level, p, side.add(0, 0.4, 0).normalize(), 6, 0.35);
                        BladeFx.spray(level, p, side.scale(-1).add(0, 0.4, 0).normalize(), 6, 0.35);
                    }
                    BladeFx.add(level, ModParticles.BLADE_FLASH.get(), chest(t), Vec3.ZERO);
                    BladeFx.add(level, ModParticles.WIND_RING.get(), chest(t), new Vec3(0, 2.4, 0));
                    dev.bgblades.client.fx.BloodStains.pool(level, t.position().add(0, 0.05, 0), 1.8);
                    sound(level, t.position(), SoundEvents.PLAYER_ATTACK_CRIT, 1.2f, 0.5f);
                    sound(level, t.position(), SoundEvents.SLIME_SQUISH, 1.2f, 0.5f);
                    EffectsManager.shake(t.position(), 0.7f, 7);
                    if (t == mc.player) BloodScreen.splash(1.0f);
                }
            }
            default -> { }
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            clear();
            return;
        }
        ticks++;
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            if (ticks - en.getValue().since > 20L * 5 || mc.level.getEntity(en.getKey()) == null) it.remove();
        }
    }

    // ================================================================== the filaments
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || STATES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        CombatConfig cfg = CombatConfig.get();
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutout(ClientTendrils.TEX);
        VertexConsumer vc = null;
        float time = ticks + partial;
        for (Map.Entry<Integer, State> en : STATES.entrySet()) {
            State s = en.getValue();
            if (!(level.getEntity(en.getKey()) instanceof LivingEntity a)) continue;
            Entity t = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            for (int side = 0; side < 2; side++) {
                boolean right = side == 0;
                Vec3 h = ClientTendrils.hand(a, right, partial);
                Vec3 tip;
                float slack;
                boolean stuck = false;
                switch (s.phase) {
                    case FlurrySystem.SHOOT -> {
                        if (t == null) continue;
                        Vec3 att = ClientTendrils.attached(a, t, right, partial);
                        float k = Mth.clamp((ticks - s.shotAt + partial) / s.reach, 0f, 1f);
                        tip = h.add(att.subtract(h).scale(k));
                        slack = 0.45f;
                    }
                    case FlurrySystem.MISS -> {
                        float age = ticks - s.shotAt + partial;
                        float out = Math.min(age, 5f) * (float) cfg.flurryShootSpeed;
                        float k = age < 5f ? 1f : Mth.clamp(1f - (age - 5f) / 4f, 0f, 1f);
                        if (k <= 0.02f) continue;
                        tip = h.add(s.dir.scale(out * k));
                        slack = 0.5f;
                    }
                    case FlurrySystem.LATCH -> {
                        if (t == null) continue;
                        tip = ClientTendrils.attached(a, t, right, partial);
                        stuck = true;
                        slack = Math.max(0.05f, 0.3f - (ticks - s.latchAt + partial) * 0.05f);
                    }
                    case FlurrySystem.COMBO, FlurrySystem.CUT -> {
                        if (t == null) continue;
                        float k = 1f - (ticks - s.letGoAt + partial) / 4f;
                        if (k <= 0.02f) continue;
                        Vec3 att = ClientTendrils.attached(a, t, right, partial);
                        tip = h.add(att.subtract(h).scale(k * k));
                        slack = 0.4f;
                    }
                    default -> {
                        continue;
                    }
                }
                if (tip == null) continue;
                if (vc == null) {
                    vc = buffers.getBuffer(type);
                    stack.pushPose();
                    stack.translate(-cam.x, -cam.y, -cam.z);
                }
                ClientTendrils.filament(vc, stack.last(), level, h, tip, slack, time, en.getKey() * 0.53f + side * 3.1f, stuck);
            }
        }
        if (vc != null) {
            stack.popPose();
            buffers.endBatch(type);
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
