package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.ShadowSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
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
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 3 - Shadow, on the clients: the rush (the local player is driven along his view), its black trail, the
 * blinks, the black aura round the target, the two black copies of the player (drawn as the player himself, in
 * black, where they stand) and their strikes, the view held on the target, the cooldown for the HUD.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientShadow {
    private static final class State {
        int phase;
        int targetId = -1;
        long since;
        /** Where the target was when he blinked behind it, and the way from where he came. */
        Vec3 base = Vec3.ZERO, dir = new Vec3(0, 0, 1);
        /** When each copy started its dash (client ticks), -1 = not yet; whether it is gone. */
        long dashA = -1, dashB = -1;
        boolean clones, goneA, goneB;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;
    private static boolean viewLocked;
    private static boolean loggedError, loggedDraw;

    private ClientShadow() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && s.phase >= ShadowSystem.TELEPORT && s.phase < ShadowSystem.HIT) return true;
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

    private static Vec3 side(State s) {
        return new Vec3(-s.dir.z, 0, s.dir.x);
    }

    /** Where copy 0 / 1 stands, at the target's sides. */
    private static Vec3 cloneSpot(State s, int i) {
        return s.base.add(side(s).scale((i == 0 ? 1 : -1) * CombatConfig.get().shadowCloneSide));
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.ShadowMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (attacker == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == ShadowSystem.READY) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == ShadowSystem.END) {
            STATES.remove(m.attackerId());
            if (attacker == mc.player) viewLocked = false;
            return;
        }
        State s = STATES.computeIfAbsent(m.attackerId(), k -> new State());
        s.phase = m.phase();
        s.since = ticks;
        if (m.targetId() >= 0) s.targetId = m.targetId();
        if (m.phase() >= ShadowSystem.TELEPORT) {
            s.base = new Vec3(m.x(), m.y(), m.z());
            Vec3 d = new Vec3(m.dx(), 0, m.dz());
            if (d.lengthSqr() > 1e-6) s.dir = d.normalize();
        }
        if (!(attacker instanceof LivingEntity a)) return;
        CombatConfig cfg = CombatConfig.get();
        switch (m.phase()) {
            case ShadowSystem.READY -> sound(level, a.position(), SoundEvents.ENDERMAN_AMBIENT, 0.5f, 0.6f);
            case ShadowSystem.RUSH -> {
                puff(level, a.position().add(0, 0.9, 0), 10, 0.5);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
                sound(level, a.position(), SoundEvents.WITHER_SHOOT, 0.35f, 1.6f);
            }
            case ShadowSystem.TELEPORT -> {
                // gone from where he was (this message comes before the blink), there behind it
                Vec3 to = s.base.add(s.dir.scale(cfg.shadowBehind));
                puff(level, a.position().add(0, 0.9, 0), 26, 0.6);
                puff(level, to.add(0, 0.9, 0), 26, 0.6);
                sound(level, a.position(), SoundEvents.ENDERMAN_TELEPORT, 1.0f, 0.6f);
                sound(level, to, SoundEvents.ENDERMAN_TELEPORT, 1.0f, 0.5f);
                if (target != null) {
                    sound(level, target.position(), SoundEvents.WITHER_SPAWN, 0.25f, 1.8f);
                    puff(level, target.position().add(0, 1.0, 0), 20, 0.7);
                }
                if (a == mc.player) viewLocked = true;
                if (target == mc.player) EffectsManager.shakeHard(0.8f, 8);
            }
            case ShadowSystem.CLONES -> {
                s.clones = true;
                for (int i = 0; i < 2; i++) {
                    Vec3 p = cloneSpot(s, i);
                    puff(level, p.add(0, 0.9, 0), 22, 0.5);
                    sound(level, p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.0f, 0.7f);
                }
            }
            case ShadowSystem.CLONE_A -> {
                s.dashA = ticks;
                sound(level, cloneSpot(s, 0), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.7f);
                sound(level, cloneSpot(s, 0), SoundEvents.TRIDENT_RIPTIDE_1, 0.7f, 1.6f);
            }
            case ShadowSystem.CLONE_B -> {
                s.dashB = ticks;
                sound(level, cloneSpot(s, 1), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.75f);
                sound(level, cloneSpot(s, 1), SoundEvents.TRIDENT_RIPTIDE_1, 0.7f, 1.7f);
            }
            case ShadowSystem.FINAL -> {
                puff(level, a.position().add(0, 0.9, 0), 18, 0.5);
                sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_3, 0.9f, 1.3f);
                sound(level, a.position(), SoundEvents.ENDERMAN_TELEPORT, 0.8f, 0.8f);
            }
            case ShadowSystem.HIT -> {
                if (target != null) puff(level, target.position().add(0, 1.0, 0), 30, 0.9);
                s.clones = false;
            }
            default -> {
            }
        }
    }

    /** Black smoke thrown out round a point. */
    private static void puff(ClientLevel level, Vec3 at, int n, double r) {
        RandomSource rnd = level.random;
        for (int i = 0; i < n; i++) {
            Vec3 p = at.add(BladeFx.sphere(rnd, r));
            BladeFx.add(level, ModParticles.SHADOW_TRAIL.get(), p, BladeFx.sphere(rnd, 0.12));
            if (i % 3 == 0) level.addParticle(ParticleTypes.SQUID_INK, p.x, p.y, p.z, rnd.nextGaussian() * 0.05, rnd.nextDouble() * 0.06, rnd.nextGaussian() * 0.05);
        }
    }

    /** A trail of black left behind a moving body. */
    private static void trail(ClientLevel level, Vec3 feet, double height, int n) {
        RandomSource rnd = level.random;
        for (int i = 0; i < n; i++) {
            Vec3 p = feet.add((rnd.nextDouble() - 0.5) * 0.5, rnd.nextDouble() * height, (rnd.nextDouble() - 0.5) * 0.5);
            BladeFx.add(level, ModParticles.SHADOW_TRAIL.get(), p, new Vec3(0, 0.01, 0));
        }
        if (rnd.nextBoolean()) BladeFx.add(level, ModParticles.DARK_SHARD.get(), feet.add(0, height * 0.6, 0), BladeFx.sphere(rnd, 0.1));
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        ticks++;
        CombatConfig cfg = CombatConfig.get();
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
            if (s.phase == ShadowSystem.RUSH) {
                trail(level, a.position(), a.getBbHeight(), 4);
                if (a == mc.player) {
                    // driven along the view (steered with the camera), the trail left behind
                    LocalPlayer p = (LocalPlayer) a;
                    float yaw = p.getYRot() * Mth.DEG_TO_RAD;
                    Vec3 v = p.getDeltaMovement();
                    p.setDeltaMovement(-Mth.sin(yaw) * cfg.shadowRushSpeed, Math.min(v.y, 0.1), Mth.cos(yaw) * cfg.shadowRushSpeed);
                    p.fallDistance = 0;
                }
            } else if (s.phase == ShadowSystem.FINAL) {
                trail(level, a.position(), a.getBbHeight(), 6);
            }
            if (a == mc.player && s.phase >= ShadowSystem.TELEPORT && s.phase < ShadowSystem.FINAL) {
                // he stands still behind the target while the copies strike
                Vec3 v = a.getDeltaMovement();
                a.setDeltaMovement(0, v.y, 0);
            }
            if (te instanceof LivingEntity t && s.phase >= ShadowSystem.TELEPORT && s.phase < ShadowSystem.HIT) {
                // the black aura: smoke winding up round the body, shards circling
                RandomSource r = level.random;
                double ang = ticks * 0.6;
                for (int k = 0; k < 3; k++) {
                    double aa = ang + k * Math.PI * 2 / 3, h = ((ticks * 0.08 + k * 0.33) % 1.0) * t.getBbHeight();
                    Vec3 p = t.position().add(Math.cos(aa) * 0.55, h, Math.sin(aa) * 0.55);
                    BladeFx.add(level, ModParticles.SHADOW_TRAIL.get(), p, new Vec3(0, 0.03, 0));
                }
                if (r.nextInt(3) == 0) {
                    Vec3 p = t.position().add(BladeFx.sphere(r, 0.5)).add(0, t.getBbHeight() * 0.5, 0);
                    level.addParticle(ParticleTypes.SQUID_INK, p.x, p.y, p.z, 0, 0.03, 0);
                }
            }
            // the copies' dashes: a trail along the way, a puff where each one ends
            for (int i = 0; i < 2; i++) {
                long start = i == 0 ? s.dashA : s.dashB;
                if (start < 0 || (i == 0 ? s.goneA : s.goneB)) continue;
                long age = ticks - start;
                Vec3 p = clonePos(s, i, 0f);
                trail(level, p, 1.8, 6);
                if (age > cfg.shadowCloneDash) {
                    puff(level, p.add(0, 0.9, 0), 16, 0.4);
                    if (i == 0) s.goneA = true;
                    else s.goneB = true;
                }
            }
        }
    }

    /** Where copy i is now: at its spot, or dashing through the target (and a little past it). */
    private static Vec3 clonePos(State s, int i, float partial) {
        Vec3 spot = cloneSpot(s, i);
        long start = i == 0 ? s.dashA : s.dashB;
        if (start < 0) return spot;
        float u = Mth.clamp((ticks - start + partial) / (float) Math.max(1, CombatConfig.get().shadowCloneDash), 0f, 1f);
        Vec3 through = s.base.subtract(spot).normalize().scale(0.9);
        return spot.lerp(s.base.add(through), u * u);
    }

    /** Every frame: the view held on the target from the blink to the end (the mouse cannot move it). */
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
        Vec3 look = t != null ? t.position().add(0, t.getBbHeight() * 0.6, 0) : s.base.add(0, 1, 0);
        Vec3 d = look.subtract(p.getEyePosition());
        if (d.horizontalDistanceSqr() < 0.04) return;
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setYHeadRot(yaw);
        p.yHeadRotO = yaw;
        p.setXRot(pitch);
        p.xRotO = pitch;
    }

    // ================================================================== the black copies
    /**
     * The copies are the attacker himself, drawn again where each one stands, turned to face the target, every
     * vertex coloured black (no name tag).
     */
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || STATES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        MultiBufferSource dark = new Dark(buffers);
        boolean drew = false;
        for (Map.Entry<Integer, State> en : STATES.entrySet()) {
            State s = en.getValue();
            if (!s.clones || !(level.getEntity(en.getKey()) instanceof LivingEntity a)) continue;
            @SuppressWarnings("unchecked")
            EntityRenderer<Entity> r = (EntityRenderer<Entity>) mc.getEntityRenderDispatcher().getRenderer(a);
            float bodyYaw = Mth.lerp(partial, a.yBodyRotO, a.yBodyRot);
            for (int i = 0; i < 2; i++) {
                if (i == 0 ? s.goneA : s.goneB) continue;
                Vec3 p = clonePos(s, i, partial);
                Vec3 to = s.base.subtract(p);
                float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
                stack.pushPose();
                stack.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
                // the renderer turns the body by the attacker's own facing: add the difference to face the target
                stack.mulPose(Axis.YP.rotationDegrees(bodyYaw - yaw));
                try {
                    r.render(a, yaw, partial, stack, dark, LevelRenderer.getLightColor(level, BlockPos.containing(p.add(0, 1, 0))));
                    drew = true;
                } catch (Throwable ex) {
                    // never break the world rendering
                    if (!loggedError) {
                        loggedError = true;
                        BGBlades.LOGGER.warn("Shadow copies: could not draw", ex);
                    }
                }
                stack.popPose();
            }
        }
        if (drew) buffers.endBatch();
        if (drew && !loggedDraw) {
            loggedDraw = true;
            BGBlades.LOGGER.info("Shadow copies drawn");
        }
    }

    /** Hands out the real buffers, painting everything black; text (the name tag) is not drawn. */
    private static final class Dark implements MultiBufferSource {
        private final MultiBufferSource inner;

        Dark(MultiBufferSource inner) {
            this.inner = inner;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            String n = type.toString();
            if (n.contains("text") || n.contains("Text")) return NOOP;
            return new Black(inner.getBuffer(type));
        }
    }

    private static final class Black implements VertexConsumer {
        private final VertexConsumer d;

        Black(VertexConsumer d) {
            this.d = d;
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { d.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { d.color(10, 8, 14, a); return this; }
        @Override public VertexConsumer uv(float u, float v) { d.uv(u, v); return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { d.overlayCoords(u, v); return this; }
        @Override public VertexConsumer uv2(int u, int v) { d.uv2(u, v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { d.normal(x, y, z); return this; }
        @Override public void endVertex() { d.endVertex(); }
        @Override public void defaultColor(int r, int g, int b, int a) { d.defaultColor(10, 8, 14, a); }
        @Override public void unsetDefaultColor() { d.unsetDefaultColor(); }
    }

    private static final VertexConsumer NOOP = new VertexConsumer() {
        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() { }
        @Override public void defaultColor(int r, int g, int b, int a) { }
        @Override public void unsetDefaultColor() { }
    };

    public static void clear() {
        STATES.clear();
        viewLocked = false;
    }
}
