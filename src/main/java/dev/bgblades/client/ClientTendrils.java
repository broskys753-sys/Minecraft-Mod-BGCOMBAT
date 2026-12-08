package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.BloodStains;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.LimbSystem;
import dev.bgblades.combat.TendrilSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 2 - Tendrils, on the clients: the black filaments themselves (shot out of the forearms, waving, their
 * grey claw tips stuck in the body, pulled taut, swung round, torn out), the blood, the local player's locked view
 * (turned round with the swing), the cooldown for the HUD. The animations come with the server's action messages.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientTendrils {
    private static final ResourceLocation TEX = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/tendril.png");

    private static final class State {
        int phase;
        int targetId = -1;
        long since;
        /** When it was cast (client ticks), the look it was cast along. */
        long castAt;
        Vec3 dir = new Vec3(0, 0, 1);
        /** Missed: how far the filaments got. Pierced: the flat way to the target and the radius. */
        float length;
        Vec3 flat = new Vec3(0, 0, 1);
        float radius;
        /** Torn out of the body: where the tips were. */
        final Vec3[] tipAt = new Vec3[2];
        /** The final: the two torn-off arms flying (side 0 = the one the right filament carries). */
        final java.util.function.Function<Float, Vec3>[] arms = newArms();
        /** Where the body hit the ground (from the server: the client's copy of it may still be in the air). */
        Vec3 impactAt;
        float seed;
    }

    @SuppressWarnings("unchecked")
    private static java.util.function.Function<Float, Vec3>[] newArms() {
        return new java.util.function.Function[2];
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    /** Limbs the tendrils tore off and fly themselves: entity id * 4 + limb -> client tick. */
    private static final Map<Integer, Long> TAKEN = new HashMap<>();

    // the slow-motion shot of the final's kick (the local attacker only)
    private static net.minecraft.world.entity.decoration.ArmorStand cinemaCam;
    private static Entity cinemaPrev;
    private static net.minecraft.client.CameraType cinemaPrevType;
    private static boolean cinemaPrevHideGui;
    private static Vec3 cinemaBase, cinemaFlat;
    private static long cinemaStart;

    /** The limb flies with the tendrils already: no second one from the cut. */
    public static boolean tookLimb(Entity e, int limb) {
        Long at = TAKEN.remove(e.getId() * 4 + limb);
        return at != null && ticks - at < 40;
    }
    /** entity id -> {right hand, left hand} this frame (from the blade layer), and the frame they were seen in. */
    private static final Map<Integer, Vec3[]> HANDS = new HashMap<>();
    private static final Map<Integer, Long> HANDS_FRAME = new HashMap<>();
    private static long frame;
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private static boolean viewLocked;
    private static float lockYaw, lockPitch, baseYaw;

    private ClientTendrils() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && (s.phase == TendrilSystem.PIERCE || s.phase == TendrilSystem.SLAM || s.phase == TendrilSystem.YANK
                    || s.phase == TendrilSystem.KICK || s.phase == TendrilSystem.TEAR)) return true;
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

    /** From the blade layer: where the hands are this frame (world). */
    public static void recordHand(LivingEntity e, boolean right, Vec3 at) {
        Vec3[] h = HANDS.computeIfAbsent(e.getId(), k -> new Vec3[2]);
        h[right ? 0 : 1] = at;
        HANDS_FRAME.put(e.getId(), frame);
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.TendrilMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity attacker = level.getEntity(m.attackerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        BGBlades.LOGGER.debug("[tendril] phase {} attacker {} target {} d=({}, {}, {}) len {}", m.phase(), attacker, target, m.dx(), m.dy(), m.dz(), m.length());
        if (attacker == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == TendrilSystem.CAST) {
                cooldownTotal = Math.max(1, m.cooldown());
                viewLocked = true;
                lockYaw = mc.player.getYRot();
                lockPitch = mc.player.getXRot();
            }
        }
        if (m.phase() == TendrilSystem.END) {
            STATES.remove(m.attackerId());
            if (attacker == mc.player) {
                viewLocked = false;
                cinemaStop(mc);
            }
            return;
        }
        if (m.phase() == TendrilSystem.SMASH) {
            smashed(mc, level, new Vec3(m.dx(), m.dy(), m.dz()), (int) m.length(), target);
            return;
        }
        State s = STATES.computeIfAbsent(m.attackerId(), k -> new State());
        if (m.phase() == TendrilSystem.IMPACT && attacker instanceof LivingEntity a) {
            for (int side = 0; side < 2; side++) s.tipAt[side] = attached(a, target, side == 0, 1f);
        }
        s.phase = m.phase();
        s.targetId = m.targetId() >= 0 ? m.targetId() : s.targetId;
        s.since = ticks;
        Vec3 d = new Vec3(m.dx(), m.dy(), m.dz());
        switch (m.phase()) {
            case TendrilSystem.CAST -> {
                s.castAt = ticks;
                s.dir = d.lengthSqr() > 1e-6 ? d.normalize() : s.dir;
                s.seed = level.random.nextFloat() * 10f;
                s.targetId = -1;
            }
            case TendrilSystem.MISS -> s.length = m.length();
            case TendrilSystem.PIERCE, TendrilSystem.SLAM, TendrilSystem.YANK, TendrilSystem.KICK, TendrilSystem.TEAR -> {
                if (d.lengthSqr() > 1e-6) s.flat = d.normalize();
                s.radius = m.length();
            }
            case TendrilSystem.RELEASE -> {
                for (int side = 0; side < 2; side++) {
                    s.tipAt[side] = s.arms[side] != null ? s.arms[side].apply(1f)
                            : (attacker instanceof LivingEntity a0 ? attached(a0, target, side == 0, 1f) : null);
                }
            }
            case TendrilSystem.IMPACT -> s.impactAt = d;
            default -> {
            }
        }
        if (attacker == mc.player && m.phase() == TendrilSystem.SLAM) baseYaw = lockYaw;
        if (!(attacker instanceof LivingEntity a)) return;
        switch (m.phase()) {
            case TendrilSystem.CAST -> {
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 1.0f, 0.5f);
                sound(level, a.position(), SoundEvents.TRIDENT_THROW, 0.7f, 0.5f);
            }
            case TendrilSystem.MISS -> sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.8f, 0.7f);
            case TendrilSystem.PIERCE -> {
                if (target instanceof LivingEntity t) pierced(mc, level, a, t);
            }
            case TendrilSystem.SLAM -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.5f);
                sound(level, a.position(), SoundEvents.WARDEN_ATTACK_IMPACT, 0.5f, 1.4f);
            }
            case TendrilSystem.IMPACT -> {
                if (target instanceof LivingEntity t) slammed(mc, level, a, t, s);
            }
            case TendrilSystem.YANK -> {
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.4f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH, 0.9f, 0.6f);
                if (target instanceof LivingEntity t) BladeFx.spray(level, t.position().add(0, t.getBbHeight() * 0.6, 0), s.flat.scale(-1).add(0, 0.2, 0).normalize(), 14, 0.25);
            }
            case TendrilSystem.KICK -> {
                if (a == mc.player) cinemaStart(mc, a, s.flat);
                sound(level, a.position(), SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.5f);
            }
            case TendrilSystem.TEAR -> {
                if (target instanceof LivingEntity t) tornArms(mc, level, a, t, s);
            }
            case TendrilSystem.RELEASE -> {
                if (a == mc.player) cinemaStop(mc);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.9f, 0.6f);
            }
            default -> {
            }
        }
    }

    private static void pierced(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t) {
        Vec3 chest = t.position().add(0, t.getBbHeight() * 0.6, 0);
        Vec3 fwd = new Vec3(t.getX() - a.getX(), 0, t.getZ() - a.getZ());
        fwd = fwd.lengthSqr() > 1e-6 ? fwd.normalize() : new Vec3(0, 0, 1);
        BladeFx.spray(level, chest.add(fwd.scale(0.3)), fwd.add(0, 0.25, 0).normalize(), 30, 0.34);
        BladeFx.spray(level, chest.subtract(fwd.scale(0.2)), fwd.scale(-1).add(0, 0.3, 0).normalize(), 10, 0.2);
        BladeFx.bleed(level, chest, 8);
        for (int i = 0; i < 6; i++) BladeFx.add(level, ModParticles.BLOOD_MIST.get(), chest.add(BladeFx.sphere(level.random, 0.25)), fwd.scale(0.05));
        BloodStains.splatter(level, chest.add(fwd.scale(0.3)), fwd, 10, 4.0);
        sound(level, chest, SoundEvents.TRIDENT_HIT, 1.0f, 0.6f);
        sound(level, chest, SoundEvents.SLIME_SQUISH, 1.0f, 0.55f);
        EffectsManager.shake(chest, 0.5f, 6);
        if (t instanceof Player) AnimationSystem.playAction(t, CombatAction.TENDRIL_STUNNED);
        if (t == mc.player) BloodScreen.splash(0.9f);
        else if (a == mc.player) BloodScreen.splash(0.25f);
    }

    private static void slammed(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t, State s) {
        Vec3 feet = s.impactAt != null ? s.impactAt : t.position();
        Vec3 at = feet.add(0, 0.2, 0);
        // the ground breaks (Epic Fight's fracture), wide
        EffectsManager.groundFractureAt(level, feet, 3.4);
        BladeFx.bleed(level, at.add(0, 0.4, 0), 14);
        for (int i = 0; i < 5; i++) BladeFx.spray(level, at.add(0, 0.3, 0), BladeFx.sphere(level.random, 1.0).add(0, 0.8, 0).normalize(), 8, 0.32);
        BloodStains.pool(level, feet.add(0, 0.05, 0), 1.5);
        BloodStains.splatter(level, at.add(0, 0.5, 0), s.flat.scale(-1), 8, 4.0);
        smoke(level, feet, 1.0f);
        sound(level, at, SoundEvents.GENERIC_EXPLODE, 0.9f, 0.6f);
        sound(level, at, SoundEvents.SLIME_SQUISH, 1.0f, 0.5f);
        sound(level, at, SoundEvents.ANVIL_LAND, 0.4f, 0.5f);
        sound(level, at, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.35f, 0.6f);
        // the camera jolts: hard for the one who slammed it and the one slammed, by distance for the others
        if (a == mc.player) EffectsManager.shakeHard(2.6f, 18);
        else if (t == mc.player) EffectsManager.shakeHard(3.2f, 20);
        else EffectsManager.shake(at, 2.4f, 16);
        if (t == mc.player) BloodScreen.splash(0.9f);
        else if (a == mc.player) BloodScreen.splash(0.3f);
    }

    /**
     * The kick lands (slow motion): the filaments tear both arms off - the right filament carries the arm on the
     * attacker's right away to the right, the left one the other to the left - blood out of both shoulders.
     */
    private static void tornArms(Minecraft mc, ClientLevel level, LivingEntity a, LivingEntity t, State s) {
        CombatConfig cfg = CombatConfig.get();
        Vec3 right = new Vec3(-s.flat.z, 0, s.flat.x);
        int slowTicks = Math.max(1, cfg.tendrilKickTicks - cfg.tendrilKickContact);
        for (int side = 0; side < 2; side++) {
            // the target faces the attacker: its left arm is on the attacker's right
            int limb = side == 0 ? LimbSystem.ARM_L : LimbSystem.ARM_R;
            Vec3 way = side == 0 ? right : right.scale(-1);
            Vec3 vel = way.scale(0.5).add(s.flat.scale(0.08)).add(0, 0.26, 0);
            if (ClientLimbs.shownCut(t, limb, 1f) == LimbSystem.INTACT) {
                TAKEN.put(t.getId() * 4 + limb, ticks);
                s.arms[side] = dev.bgblades.client.fx.SeveredLimbs.fling(level, t, limb, vel, slowTicks, cfg.tendrilFinalSlow);
            }
            Vec3 shoulder = t.position().add(0, t.getBbHeight() * 0.72, 0).add(way.scale(0.3));
            BladeFx.spray(level, shoulder, way.add(0, 0.3, 0).normalize(), 18, 0.12);
            BladeFx.bleed(level, shoulder, 6);
            for (int i = 0; i < 6; i++) BladeFx.add(level, ModParticles.BLOOD_MIST.get(), shoulder.add(BladeFx.sphere(level.random, 0.2)), way.scale(0.02));
            BloodStains.splatter(level, shoulder, way, 6, 3.0);
        }
        Vec3 chest = t.position().add(0, t.getBbHeight() * 0.55, 0);
        sound(level, chest, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.45f);
        sound(level, chest, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.8f, 0.45f);
        sound(level, chest, SoundEvents.SLIME_SQUISH, 1.0f, 0.35f);
        sound(level, chest, SoundEvents.GENERIC_EXPLODE, 0.4f, 0.5f);
        if (t instanceof Player) AnimationSystem.playAction(t, CombatAction.TENDRIL_KICKED);
        if (a == mc.player) EffectsManager.shakeHard(1.2f, 12);
        if (t == mc.player) BloodScreen.splash(1.0f);
    }

    /** The slow-motion shot: the camera on the attacker's right, a little up, the whole scene in view. */
    private static void cinemaStart(Minecraft mc, LivingEntity a, Vec3 flat) {
        if (cinemaCam != null || mc.level == null) return;
        cinemaPrev = mc.getCameraEntity();
        cinemaPrevType = mc.options.getCameraType();
        cinemaPrevHideGui = mc.options.hideGui;
        cinemaBase = a.position();
        cinemaFlat = flat;
        cinemaStart = ticks;
        cinemaCam = new net.minecraft.world.entity.decoration.ArmorStand(mc.level, a.getX(), a.getY(), a.getZ());
        cinemaCam.setInvisible(true);
        cinemaPlace(0f);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        mc.options.hideGui = true;
        mc.setCameraEntity(cinemaCam);
    }

    private static void cinemaPlace(float partial) {
        if (cinemaCam == null) return;
        CombatConfig cfg = CombatConfig.get();
        float k = Mth.clamp((ticks - cinemaStart + partial) / (float) Math.max(1, cfg.tendrilKickTicks), 0f, 1f);
        Vec3 right = new Vec3(-cinemaFlat.z, 0, cinemaFlat.x);
        // a slow drift forward and down while it plays
        // on the right and a little ahead, so the arms flying off to either side are both in the picture
        Vec3 eye = cinemaBase.add(right.scale(4.8 - 0.5 * k)).add(cinemaFlat.scale(3.0 + 0.6 * k)).add(0, 3.0 - 0.4 * k, 0);
        Vec3 look = cinemaBase.add(cinemaFlat.scale(1.4 + 0.5 * k)).add(0, 0.9, 0);
        Vec3 d = look.subtract(eye);
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        double y = eye.y - cinemaCam.getEyeHeight();
        cinemaCam.setPos(eye.x, y, eye.z);
        cinemaCam.xo = cinemaCam.xOld = eye.x;
        cinemaCam.yo = cinemaCam.yOld = y;
        cinemaCam.zo = cinemaCam.zOld = eye.z;
        cinemaCam.setYRot(yaw);
        cinemaCam.yRotO = yaw;
        cinemaCam.setYHeadRot(yaw);
        cinemaCam.yHeadRotO = yaw;
        cinemaCam.setXRot(pitch);
        cinemaCam.xRotO = pitch;
    }

    private static void cinemaStop(Minecraft mc) {
        if (cinemaCam == null) return;
        if (mc.getCameraEntity() == cinemaCam) mc.setCameraEntity(cinemaPrev != null && !cinemaPrev.isRemoved() ? cinemaPrev : mc.player);
        if (cinemaPrevType != null) mc.options.setCameraType(cinemaPrevType);
        mc.options.hideGui = cinemaPrevHideGui;
        cinemaCam = null;
        cinemaPrev = null;
    }

    public static boolean inCinematic() {
        return cinemaCam != null;
    }

    /** Through a wall on the way: rubble dust, smoke, a crash, a jolt. */
    private static void smashed(Minecraft mc, ClientLevel level, Vec3 at, int blocks, Entity t) {
        smoke(level, at, Math.min(1f, 0.35f + blocks * 0.08f));
        sound(level, at, SoundEvents.GENERIC_EXPLODE, 0.6f, 0.9f);
        sound(level, at, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.8f, 0.7f);
        if (t == mc.player) EffectsManager.shakeHard(1.6f, 10);
        else EffectsManager.shake(at, 1.4f, 10);
        if (t instanceof LivingEntity lt) BladeFx.bleed(level, at.add(0, lt.getBbHeight() * 0.5, 0), 4);
    }

    /** A cloud of dust and smoke from a hit on the ground: a ring rolling out, columns rising, debris. */
    private static void smoke(ClientLevel level, Vec3 feet, float k) {
        var r = level.random;
        net.minecraft.core.BlockPos below = net.minecraft.core.BlockPos.containing(feet.x, feet.y - 0.5, feet.z);
        var ground = level.getBlockState(below);
        int ring = (int) (56 * k);
        for (int i = 0; i < ring; i++) {
            double ang = r.nextDouble() * Math.PI * 2, sp = 0.18 + r.nextDouble() * 0.22;
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 p = feet.add(dir.scale(0.4 + r.nextDouble() * 0.6)).add(0, 0.1 + r.nextDouble() * 0.3, 0);
            level.addParticle(i % 3 == 0 ? net.minecraft.core.particles.ParticleTypes.POOF : net.minecraft.core.particles.ParticleTypes.CLOUD,
                    p.x, p.y, p.z, dir.x * sp, 0.02 + r.nextDouble() * 0.05, dir.z * sp);
        }
        int columns = (int) (14 * k);
        for (int i = 0; i < columns; i++) {
            Vec3 p = feet.add(BladeFx.sphere(r, 1.6)).add(0, 0.2, 0);
            level.addAlwaysVisibleParticle(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                    p.x, p.y, p.z, (r.nextDouble() - 0.5) * 0.03, 0.04 + r.nextDouble() * 0.05, (r.nextDouble() - 0.5) * 0.03);
        }
        for (int i = 0; i < (int) (24 * k); i++) {
            Vec3 p = feet.add(BladeFx.sphere(r, 1.0)).add(0, 0.3, 0);
            level.addParticle(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z,
                    (r.nextDouble() - 0.5) * 0.15, 0.05 + r.nextDouble() * 0.1, (r.nextDouble() - 0.5) * 0.15);
        }
        if (!ground.isAir()) {
            var dust = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, ground);
            for (int i = 0; i < (int) (40 * k); i++) {
                Vec3 v = BladeFx.sphere(r, 1.0);
                level.addParticle(dust, feet.x + v.x, feet.y + 0.1, feet.z + v.z, v.x * 0.4, 0.2 + r.nextDouble() * 0.4, v.z * 0.4);
            }
        }
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            HANDS.clear();
            viewLocked = false;
            return;
        }
        ticks++;
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ae = level.getEntity(en.getKey());
            long age = ticks - s.since;
            if (!(ae instanceof LivingEntity a) || age > 20 * 15) {
                it.remove();
                continue;
            }
            Entity te = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            if (te instanceof LivingEntity t && (s.phase == TendrilSystem.PIERCE || s.phase == TendrilSystem.SLAM)) {
                // blood running down the filaments out of the body
                if (age % 3 == 0) BladeFx.bleed(level, t.position().add(0, t.getBbHeight() * 0.55, 0), 1);
                if (s.phase == TendrilSystem.SLAM && age % 2 == 0) BladeFx.bleed(level, t.position().add(0, t.getBbHeight() * 0.5, 0), 2);
                if (a == mc.player && s.phase == TendrilSystem.PIERCE) lookAt((LocalPlayer) a, t);
                if (t instanceof Player && s.phase == TendrilSystem.PIERCE && age % 20 == 19) AnimationSystem.playAction(t, CombatAction.TENDRIL_STUNNED);
            }
            if (te instanceof LivingEntity t && s.phase == TendrilSystem.TEAR && age % 3 == 0) {
                for (int side = 0; side < 2; side++) {
                    if (s.arms[side] != null) BladeFx.bleed(level, s.arms[side].apply(1f), 1);
                }
                BladeFx.bleed(level, t.position().add(0, t.getBbHeight() * 0.7, 0), 1);
            }
            if (s.phase == TendrilSystem.IMPACT && age == 1) {
                for (Vec3 p : s.tipAt) if (p != null) BladeFx.spray(level, p, new Vec3(0, 1, 0), 10, 0.25);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH_SMALL, 0.9f, 0.6f);
            }
        }
    }

    /** While pierced, the attacker's eyes on the body at the end of the filaments (pitch only). */
    private static void lookAt(LocalPlayer p, LivingEntity t) {
        Vec3 d = t.getEyePosition().subtract(p.getEyePosition());
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        lockPitch = Mth.lerp(0.4f, lockPitch, pitch);
    }

    /** Every frame: the mouse cannot move the view; during the swing it turns round with the body. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        frame++;
        if (cinemaCam != null) {
            Minecraft mc0 = Minecraft.getInstance();
            if (mc0.player == null || !isBusy(mc0.player) || ticks - cinemaStart > 100) cinemaStop(mc0);
            else cinemaPlace(event.renderTickTime);
        }
        if (!viewLocked) return;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !isBusy(p)) {
            viewLocked = false;
            return;
        }
        State s = STATES.get(p.getId());
        float yaw = lockYaw, pitch = lockPitch;
        if (s != null && (s.phase == TendrilSystem.SLAM || s.phase == TendrilSystem.IMPACT)) {
            CombatConfig cfg = CombatConfig.get();
            float u = s.phase == TendrilSystem.IMPACT ? 1f
                    : Mth.clamp((ticks - s.since + event.renderTickTime) / (float) Math.max(1, cfg.tendrilSlamTicks), 0f, 1f);
            float e = TendrilSystem.ease(u);
            yaw = baseYaw + 180f * e;
            // the eyes follow the body going over: up while it is overhead, down onto it at the end
            double th = Math.PI * e, r = Math.max(1.0, s.radius);
            double ahead = r * Math.cos(th) * Math.cos(th), up = r * Math.sin(th) - p.getEyeHeight();
            pitch = Mth.clamp((float) -(Math.atan2(up, Math.max(0.5, ahead)) * Mth.RAD_TO_DEG), -55f, 35f);
            if (s.phase == TendrilSystem.IMPACT) pitch = Mth.clamp(pitch, 5f, 35f);
            lockYaw = yaw;
            lockPitch = pitch;
        }
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setYHeadRot(yaw);
        p.yHeadRotO = yaw;
        p.yBodyRot = yaw;
        p.yBodyRotO = yaw;
        p.setXRot(pitch);
        p.xRotO = pitch;
    }

    // ================================================================== the filaments
    /** Where a hand is now: from the blade layer this frame, otherwise worked out from the body. */
    private static Vec3 hand(LivingEntity a, boolean right, float partial) {
        Vec3[] h = HANDS.get(a.getId());
        Long f = HANDS_FRAME.get(a.getId());
        if (h != null && h[right ? 0 : 1] != null && f != null && f >= frame - 1) return h[right ? 0 : 1];
        float yaw = Mth.lerp(partial, a.yBodyRotO, a.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), rgt = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        Vec3 base = new Vec3(Mth.lerp(partial, a.xo, a.getX()), Mth.lerp(partial, a.yo, a.getY()), Mth.lerp(partial, a.zo, a.getZ()));
        return base.add(0, a.getBbHeight() * 0.72, 0).add(fwd.scale(0.6)).add(rgt.scale(right ? 0.3 : -0.3));
    }

    /** Where a tip sits in the body: in the chest, one either side. */
    private static Vec3 attached(LivingEntity a, Entity t, boolean right, float partial) {
        if (t == null) return null;
        Vec3 base = new Vec3(Mth.lerp(partial, t.xo, t.getX()), Mth.lerp(partial, t.yo, t.getY()), Mth.lerp(partial, t.zo, t.getZ()));
        Vec3 chest = base.add(0, t.getBbHeight() * 0.58, 0);
        Vec3 h = hand(a, right, partial);
        Vec3 d = chest.subtract(h);
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 dn = d.lengthSqr() > 1e-6 ? d.normalize() : new Vec3(0, 0, 1);
        // the claw goes in: its root a little short of the middle of the body
        return chest.add(side.scale(right ? -0.1 : 0.1)).subtract(dn.scale(0.12));
    }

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
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(TEX));
        stack.pushPose();
        stack.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose ps = stack.last();
        float time = ticks + partial;
        for (Map.Entry<Integer, State> en : STATES.entrySet()) {
            if (!(level.getEntity(en.getKey()) instanceof LivingEntity a)) continue;
            State s = en.getValue();
            Entity t = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            float age = ticks - s.since + partial;
            for (int side = 0; side < 2; side++) {
                boolean right = side == 0;
                if (ClientLimbs.shownCut(a, right ? LimbSystem.ARM_R : LimbSystem.ARM_L, partial) != LimbSystem.INTACT) continue;
                Vec3 h = hand(a, right, partial);
                Vec3 tip;
                float slack;
                boolean stuck = false;
                switch (s.phase) {
                    case TendrilSystem.CAST -> {
                        float len = (float) Math.min(cfg.tendrilRange, Math.max(0, ticks - s.castAt + partial - cfg.tendrilStartup + 1) * cfg.tendrilSpeed);
                        if (len < 0.05f) continue;
                        tip = h.add(s.dir.scale(len));
                        slack = 0.5f;
                    }
                    case TendrilSystem.MISS -> {
                        float k = Mth.clamp(1f - (age - 1f) / Math.max(1, cfg.tendrilRetractTicks), 0f, 1f);
                        if (k <= 0.02f) continue;
                        tip = h.add(s.dir.scale(s.length * k * k));
                        slack = 0.55f;
                    }
                    case TendrilSystem.PIERCE, TendrilSystem.SLAM, TendrilSystem.YANK, TendrilSystem.KICK -> {
                        tip = attached(a, t, right, partial);
                        if (tip == null) continue;
                        stuck = true;
                        slack = s.phase == TendrilSystem.PIERCE ? Math.max(0.16f, 0.5f - age * 0.06f)
                                : s.phase == TendrilSystem.YANK ? 0.06f : s.phase == TendrilSystem.KICK ? 0.1f : 0.12f;
                    }
                    case TendrilSystem.TEAR -> {
                        // carrying the torn-off arm away to its side
                        tip = s.arms[side] != null ? s.arms[side].apply(partial) : attached(a, t, right, partial);
                        if (tip == null) continue;
                        stuck = true;
                        slack = 0.22f;
                    }
                    case TendrilSystem.IMPACT, TendrilSystem.RELEASE -> {
                        Vec3 from = s.tipAt[side];
                        if (from == null) continue;
                        float k = Mth.clamp(1f - age / Math.max(1, cfg.tendrilRetractTicks), 0f, 1f);
                        if (k <= 0.02f) continue;
                        tip = h.add(from.subtract(h).scale(k * k));
                        slack = 0.45f;
                    }
                    default -> {
                        continue;
                    }
                }
                boolean slowMo = s.phase == TendrilSystem.KICK || s.phase == TendrilSystem.TEAR;
                filament(vc, ps, level, h, tip, slack, slowMo ? time * cfg.tendrilFinalSlow : time, s.seed + side * 3.1f, stuck);
            }
        }
        stack.popPose();
        buffers.endBatch(RenderType.entityCutout(TEX));
    }

    /** Radius along the filament (0 = the arm, 1 = the claw): thin out of the arm, a swelling, thin to the claw. */
    private static double radius(double u, double len) {
        double scale = Mth.clamp(len / 3.0, 0.45, 1.0);
        double bulge = Math.exp(-Math.pow((u - 0.55) / 0.17, 2));
        return (0.036 + 0.034 * bulge - 0.012 * u + 0.012 * Math.exp(-u * 25)) * scale;
    }

    private static final int SIDES = 6;

    /**
     * One filament from the hand h to the claw at tip: a black tube waving like a whip (an S along it, its two
     * ends held still), red veins, a grey rim, then the grey-white hooked claw with its back spike.
     */
    private static void filament(VertexConsumer vc, PoseStack.Pose ps, ClientLevel level, Vec3 h, Vec3 tip, float slack, float time,
                                 float seed, boolean stuck) {
        Vec3 axis = tip.subtract(h);
        double len = axis.length();
        if (len < 0.05) return;
        Vec3 ax = axis.scale(1 / len);
        Vec3 up = Math.abs(ax.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 sideA = ax.cross(up).normalize(), sideB = sideA.cross(ax).normalize();
        int n = Mth.clamp((int) (len * 7), 10, 80);
        Vec3[] pts = new Vec3[n + 1];
        double amp = slack * Math.min(1.0, len / 3.5);
        double k = Math.PI * 2 / 4.6;
        for (int i = 0; i <= n; i++) {
            double u = i / (double) n, d = u * len;
            double env = Math.pow(Math.sin(Math.PI * u), 0.9) * (stuck ? 1.0 : (1 - 0.6 * u));
            double w1 = Math.sin(k * d - time * 0.45 + seed) * amp * env;
            double w2 = Math.cos(k * 0.7 * d - time * 0.33 + seed * 1.7) * amp * 0.55 * env;
            double sag = -Math.sin(Math.PI * u) * Math.min(0.35, len * 0.03) * (stuck ? 0.4 : 1.0);
            pts[i] = h.add(axis.scale(u)).add(sideA.scale(w1)).add(sideB.scale(w2)).add(0, sag, 0);
        }
        // frames along the curve (parallel transport)
        Vec3[] tan = new Vec3[n + 1], nb = new Vec3[n + 1], bb = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            Vec3 d = pts[Math.min(n, i + 1)].subtract(pts[Math.max(0, i - 1)]);
            tan[i] = d.lengthSqr() < 1e-10 ? ax : d.normalize();
        }
        nb[0] = sideA.subtract(tan[0].scale(tan[0].dot(sideA))).normalize();
        for (int i = 1; i <= n; i++) {
            Vec3 v = nb[i - 1].subtract(tan[i].scale(tan[i].dot(nb[i - 1])));
            nb[i] = v.lengthSqr() < 1e-8 ? nb[i - 1] : v.normalize();
        }
        for (int i = 0; i <= n; i++) bb[i] = tan[i].cross(nb[i]).normalize();
        double[] rad = new double[n + 1];
        for (int i = 0; i <= n; i++) rad[i] = radius(i / (double) n, len);
        int[] light = new int[n + 1];
        for (int i = 0; i <= n; i++) light[i] = (i % 6 == 0 || i == n) ? LevelRenderer.getLightColor(level, BlockPos.containing(pts[i])) : light[i - i % 6];
        // the body (black, red veins) and, round it, a grey rim seen only from behind (an outline)
        for (int pass = 0; pass < 2; pass++) {
            boolean rim = pass == 1;
            for (int i = 0; i < n; i++) {
                double r0 = rad[i] + (rim ? 0.010 : 0), r1 = rad[i + 1] + (rim ? 0.010 : 0);
                float v0 = (float) (i / (double) n), v1 = (float) ((i + 1) / (double) n);
                for (int j = 0; j < SIDES; j++) {
                    double a0 = Math.PI * 2 * j / SIDES, a1 = Math.PI * 2 * (j + 1) / SIDES;
                    Vec3 o00 = ring(nb[i], bb[i], a0), o01 = ring(nb[i], bb[i], a1);
                    Vec3 o10 = ring(nb[i + 1], bb[i + 1], a0), o11 = ring(nb[i + 1], bb[i + 1], a1);
                    Vec3 p00 = pts[i].add(o00.scale(r0)), p01 = pts[i].add(o01.scale(r0));
                    Vec3 p10 = pts[i + 1].add(o10.scale(r1)), p11 = pts[i + 1].add(o11.scale(r1));
                    Vec3 out = o00.add(o01).add(o10).add(o11).normalize();
                    float ua = rim ? 17 / 32f : (float) (j / (double) SIDES * 0.5), ub = rim ? 22 / 32f : (float) ((j + 1) / (double) SIDES * 0.5);
                    face(vc, ps, p00, p01, p11, p10, ua, ub, v0, v1, out, light[i], rim);
                }
            }
        }
        claw(vc, ps, pts[n], tan[n], bb[n], nb[n], light[n]);
    }

    private static Vec3 ring(Vec3 n, Vec3 b, double ang) {
        return n.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
    }

    /**
     * The claw: a grey-white hooked blade out of the end of the filament, curving down and narrowing to a point,
     * with a short spike sticking up from its back (a diamond section, flat across).
     */
    private static void claw(VertexConsumer vc, PoseStack.Pose ps, Vec3 base, Vec3 t, Vec3 up, Vec3 flat, int light) {
        int m = 8;
        Vec3[] c = new Vec3[m + 1];
        double[] w = new double[m + 1], th = new double[m + 1];
        for (int i = 0; i <= m; i++) {
            double u = i / (double) m;
            c[i] = base.add(t.scale(0.46 * u - 0.04)).add(up.scale(0.05 * u - 0.17 * u * u * u));
            w[i] = 0.085 * Math.pow(1 - u, 0.8) + 0.004;
            th[i] = 0.032 * (1 - u) + 0.004;
        }
        sweep(vc, ps, c, w, th, up, flat, light);
        // the back spike
        Vec3[] sc = new Vec3[5];
        double[] sw = new double[5], st = new double[5];
        Vec3 sb = base.add(t.scale(0.05)).add(up.scale(0.03));
        Vec3 sd = up.scale(0.9).add(t.scale(-0.3)).normalize();
        for (int i = 0; i <= 4; i++) {
            double u = i / 4.0;
            sc[i] = sb.add(sd.scale(0.2 * u)).add(t.scale(-0.04 * u * u));
            sw[i] = 0.04 * (1 - u) + 0.003;
            st[i] = 0.018 * (1 - u) + 0.003;
        }
        Vec3 sUp = sd.cross(flat).normalize();
        sweep(vc, ps, sc, sw, st, sUp, flat, light);
    }

    /** A diamond-section piece along the points c: half-width w across 'wide', half-thickness th along 'thin'. */
    private static void sweep(VertexConsumer vc, PoseStack.Pose ps, Vec3[] c, double[] w, double[] th, Vec3 wide, Vec3 thin, int light) {
        int m = c.length - 1;
        double[][] dia = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int i = 0; i < m; i++) {
            float v0 = (float) (i / (double) m), v1 = (float) ((i + 1) / (double) m);
            for (int j = 0; j < 4; j++) {
                double[] a = dia[j], b = dia[(j + 1) % 4];
                Vec3 p00 = c[i].add(wide.scale(a[0] * w[i])).add(thin.scale(a[1] * th[i]));
                Vec3 p01 = c[i].add(wide.scale(b[0] * w[i])).add(thin.scale(b[1] * th[i]));
                Vec3 p10 = c[i + 1].add(wide.scale(a[0] * w[i + 1])).add(thin.scale(a[1] * th[i + 1]));
                Vec3 p11 = c[i + 1].add(wide.scale(b[0] * w[i + 1])).add(thin.scale(b[1] * th[i + 1]));
                Vec3 out = wide.scale(a[0] + b[0]).add(thin.scale(a[1] + b[1])).normalize();
                face(vc, ps, p00, p01, p11, p10, 25 / 32f, 31 / 32f, v0, v1, out, light, false);
            }
        }
        // the root closed off
        Vec3 r0 = c[0].add(wide.scale(w[0])), r1 = c[0].add(thin.scale(th[0])), r2 = c[0].add(wide.scale(-w[0])), r3 = c[0].add(thin.scale(-th[0]));
        Vec3 back = c[0].subtract(c[1]).normalize();
        face(vc, ps, r0, r1, r2, r3, 25 / 32f, 31 / 32f, 0f, 0.1f, back, light, false);
    }

    /**
     * A quad facing 'out' (counter-clockwise seen from there, culled from behind); 'inward' turns it round, for the
     * rim that only shows round the edges.
     */
    private static void face(VertexConsumer vc, PoseStack.Pose ps, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float u0, float u1,
                             float v0, float v1, Vec3 out, int light, boolean inward) {
        Vec3 n = p1.subtract(p0).cross(p2.subtract(p0));
        boolean flip = n.dot(out) < 0;
        if (inward) flip = !flip;
        Vec3 nn = inward ? out.scale(-1) : out;
        Matrix4f m = ps.pose();
        Matrix3f nm = ps.normal();
        if (!flip) {
            vert(vc, m, nm, p0, u0, v0, nn, light);
            vert(vc, m, nm, p1, u1, v0, nn, light);
            vert(vc, m, nm, p2, u1, v1, nn, light);
            vert(vc, m, nm, p3, u0, v1, nn, light);
        } else {
            vert(vc, m, nm, p3, u0, v1, nn, light);
            vert(vc, m, nm, p2, u1, v1, nn, light);
            vert(vc, m, nm, p1, u1, v0, nn, light);
            vert(vc, m, nm, p0, u0, v0, nn, light);
        }
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f nm, Vec3 p, float u, float v, Vec3 n, int light) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nm, (float) n.x, (float) n.y, (float) n.z).endVertex();
    }

    public static void clear() {
        cinemaStop(Minecraft.getInstance());
        TAKEN.clear();
        viewLocked = false;
        STATES.clear();
        HANDS.clear();
        HANDS_FRAME.clear();
    }
}
