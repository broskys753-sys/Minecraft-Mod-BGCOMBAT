package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.BloodStains;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.ChokeSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 3 - Choke, on the clients: the left blade drawn back into the forearm (and out again at the end), the
 * filament from the left hand (the tendrils' look), the view held on the target's eyes, the blood of the catch and
 * of each stab, the cooldown for the HUD.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientChoke {
    private static final class State {
        int phase;
        int targetId = -1;
        long since, startAt;
        Vec3 dir = new Vec3(0, 0, 1);
        float length;
        /** Where the tip was when it let go of the body (the grab), for its way back. */
        Vec3 tipAt;
        float seed;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;
    private static boolean viewLocked;
    private static float lockYaw, lockPitch;

    private ClientChoke() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && s.phase >= ChokeSystem.PIERCE && s.phase <= ChokeSystem.THROW) return true;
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

    /** How far the left blade is out (1 = all of it): drawn in at the start, back out at the end. */
    public static float leftBlade(Entity e, float partial) {
        State s = STATES.get(e.getId());
        if (s == null) return 1f;
        float age = ticks - s.since + partial;
        if (s.phase == ChokeSystem.SHOOT) return 1f - Mth.clamp((age - 1f) / 5f, 0f, 1f);
        if (s.phase == ChokeSystem.REARM) return Mth.clamp((age - 4f) / 6f, 0f, 1f);
        return 0f;
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.ChokeMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (attacker == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == ChokeSystem.SHOOT) {
                cooldownTotal = Math.max(1, m.cooldown());
                viewLocked = true;
                lockYaw = mc.player.getYRot();
                lockPitch = mc.player.getXRot();
            }
        }
        if (m.phase() == ChokeSystem.END) {
            STATES.remove(m.attackerId());
            if (attacker == mc.player) viewLocked = false;
            return;
        }
        if (m.phase() == ChokeSystem.STAB) {
            if (attacker instanceof LivingEntity a && target instanceof LivingEntity t) stabbed(mc, level, a, t, (int) m.value());
            return;
        }
        State s = STATES.computeIfAbsent(m.attackerId(), k -> new State());
        if (m.phase() == ChokeSystem.GRAB && attacker instanceof LivingEntity a0) s.tipAt = chest(target, 1f);
        s.phase = m.phase();
        s.since = ticks;
        if (m.targetId() >= 0) s.targetId = m.targetId();
        if (m.phase() == ChokeSystem.SHOOT) {
            s.startAt = ticks;
            s.dir = new Vec3(m.dx(), m.dy(), m.dz());
            s.seed = level.random.nextFloat() * 10f;
            s.targetId = -1;
        }
        if (m.phase() == ChokeSystem.MISS) s.length = m.value();
        if (!(attacker instanceof LivingEntity a)) return;
        switch (m.phase()) {
            case ChokeSystem.SHOOT -> {
                sound(level, a.position(), SoundEvents.ARMOR_EQUIP_IRON, 0.8f, 0.6f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.8f, 0.6f);
            }
            case ChokeSystem.PIERCE -> {
                if (target instanceof LivingEntity t) {
                    Vec3 c = chest(t, 1f);
                    BladeFx.spray(level, c, s.dir.add(0, 0.2, 0).normalize(), 18, 0.28);
                    BladeFx.bleed(level, c, 5);
                    sound(level, c, SoundEvents.TRIDENT_HIT, 1.0f, 0.7f);
                    sound(level, c, SoundEvents.SLIME_SQUISH, 0.8f, 0.6f);
                    if (t instanceof Player) AnimationSystem.playAction(t, CombatAction.TENDRIL_STUNNED);
                    if (t == mc.player) BloodScreen.splash(0.5f);
                }
            }
            case ChokeSystem.YANK -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.45f);
                sound(level, a.position(), SoundEvents.FISHING_BOBBER_RETRIEVE, 1.0f, 0.6f);
            }
            case ChokeSystem.GRAB -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.9f, 0.6f);
                if (target instanceof Player) AnimationSystem.playAction((LivingEntity) target, CombatAction.IMPALED);
                if (target == mc.player) EffectsManager.shakeHard(0.6f, 6);
            }
            case ChokeSystem.THROW -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.55f);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.7f);
            }
            case ChokeSystem.REARM -> {
                // the left blade bursts back out of the forearm
                Vec3 h = ClientTendrils.hand(a, false, 1f);
                BladeFx.spray(level, h, BladeFx.sphere(level.random, 1.0).add(0, 0.6, 0).normalize(), 14, 0.2);
                BladeFx.bleed(level, h, 4);
                sound(level, h, SoundEvents.ARMOR_EQUIP_NETHERITE, 1.0f, 0.7f);
                sound(level, h, SoundEvents.SLIME_SQUISH, 0.7f, 0.8f);
            }
            default -> {
            }
        }
    }

    private static Vec3 chest(Entity t, float partial) {
        if (t == null) return null;
        Vec3 b = new Vec3(Mth.lerp(partial, t.xo, t.getX()), Mth.lerp(partial, t.yo, t.getY()), Mth.lerp(partial, t.zo, t.getZ()));
        return b.add(0, t.getBbHeight() * 0.6, 0);
    }

    /** The right blade goes in: blood out of the back, the body jerks. */
    private static void stabbed(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t, int i) {
        Vec3 c = chest(t, 1f).add(0, -0.1 * (i % 2), 0);
        Vec3 through = new Vec3(t.getX() - a.getX(), 0, t.getZ() - a.getZ());
        through = through.lengthSqr() > 1e-4 ? through.normalize() : new Vec3(0, 0, 1);
        BladeFx.spray(level, c.add(through.scale(0.3)), through.add(0, 0.15, 0).normalize(), 22, 0.32);
        BladeFx.spray(level, c.subtract(through.scale(0.25)), through.scale(-1).add(0, 0.3, 0).normalize(), 6, 0.15);
        BladeFx.bleed(level, c, 5);
        BladeFx.add(level, ModParticles.BLOOD_MIST.get(), c, through.scale(0.04));
        BloodStains.splatter(level, c, through, 5, 3.0);
        sound(level, c, SoundEvents.TRIDENT_HIT, 0.9f, 0.85f + i * 0.08f);
        sound(level, c, SoundEvents.SLIME_SQUISH, 0.9f, 0.6f + i * 0.05f);
        EffectsManager.shake(c, 0.4f, 4);
        if (t == mc.player) BloodScreen.splash(0.5f + i * 0.1f);
        else if (a == mc.player && i == 3) BloodScreen.splash(0.25f);
    }

    // ================================================================== tick / view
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
            if (!(ae instanceof LivingEntity a) || ticks - s.since > 200) {
                it.remove();
                continue;
            }
            Entity te = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            if (te instanceof LivingEntity t && s.phase >= ChokeSystem.PIERCE && s.phase <= ChokeSystem.STABS) {
                if ((ticks - s.since) % 3 == 0) BladeFx.bleed(level, chest(t, 1f), 1);
                if (a == mc.player && s.phase >= ChokeSystem.GRAB) {
                    // eye to eye
                    Vec3 d = t.getEyePosition().subtract(a.getEyePosition());
                    float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
                    lockPitch = Mth.lerp(0.4f, lockPitch, pitch);
                }
                if (t instanceof Player && s.phase >= ChokeSystem.GRAB && (ticks - s.since) % 20 == 19)
                    AnimationSystem.playAction(t, CombatAction.IMPALED);
            }
        }
    }

    /** Every frame: the mouse cannot move the view. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !viewLocked) return;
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

    // ================================================================== the filament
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
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(ClientTendrils.TEX));
        stack.pushPose();
        stack.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose ps = stack.last();
        float time = ticks + partial;
        boolean drew = false;
        for (Map.Entry<Integer, State> en : STATES.entrySet()) {
            if (!(level.getEntity(en.getKey()) instanceof LivingEntity a)) continue;
            State s = en.getValue();
            Entity t = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            float age = ticks - s.since + partial;
            Vec3 h = ClientTendrils.hand(a, false, partial);
            Vec3 tip;
            float slack;
            boolean stuck = false;
            switch (s.phase) {
                case ChokeSystem.SHOOT -> {
                    float len = (float) Math.min(cfg.chokeRange, Math.max(0, ticks - s.startAt + partial - cfg.chokeStartup + 1) * cfg.chokeSpeed);
                    if (len < 0.05f) continue;
                    tip = h.add(s.dir.scale(len));
                    slack = 0.45f;
                }
                case ChokeSystem.MISS -> {
                    float k = Mth.clamp(1f - age / 6f, 0f, 1f);
                    if (k <= 0.02f) continue;
                    tip = h.add(s.dir.scale(s.length * k * k));
                    slack = 0.5f;
                }
                case ChokeSystem.PIERCE, ChokeSystem.YANK -> {
                    tip = chest(t, partial);
                    if (tip == null) continue;
                    stuck = true;
                    slack = s.phase == ChokeSystem.YANK ? 0.05f : 0.2f;
                }
                case ChokeSystem.GRAB -> {
                    // let go of the body once the hand has it: back into the hand
                    if (s.tipAt == null) continue;
                    float k = Mth.clamp(1f - age / 4f, 0f, 1f);
                    if (k <= 0.02f) continue;
                    tip = h.add(s.tipAt.subtract(h).scale(k));
                    slack = 0.1f;
                }
                default -> {
                    continue;
                }
            }
            ClientTendrils.filament(vc, ps, level, h, tip, slack, time, s.seed, stuck);
            drew = true;
        }
        stack.popPose();
        if (drew) buffers.endBatch(RenderType.entityCutout(ClientTendrils.TEX));
    }

    public static void clear() {
        STATES.clear();
        viewLocked = false;
    }
}
