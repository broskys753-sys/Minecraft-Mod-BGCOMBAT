package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.RushTrailFx;
import dev.bgblades.combat.SkySystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ability 2 - sky skewer, on the client: the owner's own leap at the body and rise with it (driven here), the body
 * drawn on his blade from his own positions - turned with the spin - and the effects: the kick's burst, the body's
 * dark wake on the way up, the leap's trail, the blood of the skewering, the black storm of the spin (smoke
 * crescents whirling round him the way he spins, black motes flung off them), the whoosh of the fling and the
 * broken ground (Epic Fight's fracture), dust and a small shake where it hits.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientSky {
    private static final ResourceLocation SMOKE = new ResourceLocation(BGBlades.MOD_ID, "textures/entity/rush_trail.png");
    private static final DustParticleOptions INK = new DustParticleOptions(new Vector3f(0.02f, 0.02f, 0.025f), 0.6f);
    private static final DustParticleOptions INK_BIG = new DustParticleOptions(new Vector3f(0f, 0f, 0f), 0.9f);

    private static final class State {
        int phase = SkySystem.KICK;
        int targetId = -1;
        long since;
        /** The final: when the filaments went in, when the stomp came, when it was let go (sent down). */
        long finSince = -1, stompAt = -1, releaseAt = -1;
        /** The fall after the release, worked out here (the drawn body lags the server's): from, the ground, done. */
        Vec3 fallFrom;
        double groundY;
        boolean impacted;
        /** Where it was kicked up from, and when: its rise as the server runs it (the drawn body lags behind). */
        Vec3 launchFrom;
        long launchAt = -1;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientSky() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
    }

    /** Kicked up, hanging, or on the blade: nothing moves it but the move. */
    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (State s : STATES.values())
            if (s.targetId == e.getId() && ((s.phase >= SkySystem.LAUNCH && s.phase <= SkySystem.SPIN)
                    || s.phase == SkySystem.F_PULL || s.phase == SkySystem.F_CHARGE || s.phase == SkySystem.F_STOMP)) return true;
        return false;
    }

    /** The final's filaments come out of his hands: the blade layer records where they are. */
    public static boolean wantsHands(Entity e) {
        State s = e == null ? null : STATES.get(e.getId());
        return s != null && (s.phase == SkySystem.F_PULL || s.phase == SkySystem.F_CHARGE || s.phase == SkySystem.F_STOMP
                || s.phase == SkySystem.F_RELEASE);
    }

    /** The final's two filaments: shot down into the body, hauling it up, taut while he coils, torn out by the stomp. */
    @SubscribeEvent
    public static void onRenderFilaments(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || STATES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutout(ClientTendrils.TEX);
        VertexConsumer vc = null;
        float time = ticks + partial;
        for (Map.Entry<Integer, State> en : STATES.entrySet()) {
            State s = en.getValue();
            if (s.phase != SkySystem.F_PULL && s.phase != SkySystem.F_CHARGE && s.phase != SkySystem.F_STOMP
                    && s.phase != SkySystem.F_RELEASE) continue;
            if (!(level.getEntity(en.getKey()) instanceof LivingEntity a)) continue;
            Entity t = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            if (t == null) continue;
            if (vc == null) {
                vc = buffers.getBuffer(type);
                stack.pushPose();
                stack.translate(-cam.x, -cam.y, -cam.z);
            }
            for (int side = 0; side < 2; side++) {
                boolean right = side == 0;
                Vec3 h = ClientTendrils.hand(a, right, partial);
                // one in the chest, one in the legs: it lies on its back along his facing, its head ahead of him
                Vec3 f = facing(Mth.rotLerp(partial, a.yRotO, a.getYRot()));
                Vec3 base = new Vec3(Mth.lerp(partial, t.xo, t.getX()), Mth.lerp(partial, t.yo, t.getY()), Mth.lerp(partial, t.zo, t.getZ()));
                Vec3 att = right ? base.add(0, 0.84, 0).add(f.scale(0.36)) : base.add(0, 0.74, 0).add(f.scale(-0.42));
                Vec3 tip;
                float slack;
                boolean stuck = true;
                if (s.phase == SkySystem.F_PULL) {
                    float k = Mth.clamp((ticks - s.finSince + partial) / 2f, 0f, 1f);
                    tip = h.add(att.subtract(h).scale(k));
                    stuck = k >= 1f;
                    slack = Math.max(0.08f, 0.4f - (ticks - s.finSince + partial) * 0.05f);
                } else if (s.phase == SkySystem.F_CHARGE || s.phase == SkySystem.F_STOMP) {
                    tip = att;
                    slack = 0.05f;
                } else {
                    float k = 1f - (ticks - s.releaseAt + partial) / 5f;
                    if (k <= 0.02f) continue;
                    tip = h.add(att.subtract(h).scale(k * k));
                    slack = 0.35f;
                    stuck = false;
                }
                boolean slow = s.phase == SkySystem.F_CHARGE || s.phase == SkySystem.F_STOMP;
                ClientTendrils.filament(vc, stack.last(), level, h, tip, slack, slow ? time * 0.25f : time, en.getKey() * 0.37f + side * 3.1f, stuck);
            }
        }
        if (vc != null) {
            stack.popPose();
            buffers.endBatch(type);
        }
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

    private static Vec3 chest(Entity t) {
        return t.position().add(0, t.getBbHeight() * 0.6, 0);
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.SkyMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        if (owner == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == SkySystem.KICK) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == SkySystem.IMPACT) {
            if (target instanceof LivingEntity t) impact(mc, level, t);
            return;
        }
        if (m.phase() == SkySystem.F_IMPACT) {
            // the server's landing: only if the fall worked out here has not already hit the ground
            State fs = STATES.get(m.ownerId());
            if (target instanceof LivingEntity t && (fs == null || !fs.impacted)) {
                if (fs != null) fs.impacted = true;
                finalImpact(mc, level, t);
            }
            return;
        }
        if (m.phase() == SkySystem.END) {
            STATES.remove(m.ownerId());
            return;
        }
        if (!(owner instanceof LivingEntity a)) return;
        State s = STATES.computeIfAbsent(m.ownerId(), k -> new State());
        s.phase = m.phase();
        s.since = ticks;
        if (target != null) s.targetId = target.getId();
        RandomSource rnd = level.random;
        switch (m.phase()) {
            case SkySystem.KICK -> sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.7f);
            case SkySystem.LAUNCH -> {
                if (target != null) {
                    s.launchFrom = target.position();
                    s.launchAt = ticks;
                }
                if (target instanceof LivingEntity t) {
                    // the kick lands: a dark burst at the foot, a ring of wind, the crack of it
                    Vec3 hit = t.position().add(0, t.getBbHeight() * 0.35, 0);
                    BladeFx.add(level, ModParticles.BLADE_FLASH.get(), hit, Vec3.ZERO);
                    // the kick: sparks shot up with it, the crescent of the leg
                    dev.bgblades.client.fx.PhotonFx.sparks(hit, new Vec3(0, 1, 0), true);
                    dev.bgblades.client.fx.PhotonFx.arc(hit.add(0, 0.4, 0), new Vec3(-facing(a.getYRot()).z, 0, facing(a.getYRot()).x), new Vec3(0, -1, 0).add(facing(a.getYRot()).scale(-0.4)), 1.1f);
                    BladeFx.add(level, ModParticles.WIND_RING.get(), hit, new Vec3(0, 2.2, 0));
                    for (int i = 0; i < 18; i++)
                        level.addParticle(INK, hit.x + rnd.nextGaussian() * 0.3, hit.y + rnd.nextDouble() * 0.6, hit.z + rnd.nextGaussian() * 0.3,
                                0, 0.15 + rnd.nextDouble() * 0.2, 0);
                    for (int i = 0; i < 8; i++)
                        BladeFx.add(level, ModParticles.DUST_PUFF.get(), t.position().add(BladeFx.sphere(rnd, 0.6)).add(0, 0.1, 0),
                                BladeFx.sphere(rnd, 0.06).add(0, 0.03, 0));
                    sound(level, hit, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.5f);
                    sound(level, hit, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.6f);
                    EffectsManager.shake(hit, 0.5f, 5);
                }
            }
            case SkySystem.HANG -> {
                // into position under it: sunk low, the ground scuffed
                Vec3 p = a.position();
                for (int i = 0; i < 6; i++)
                    BladeFx.add(level, ModParticles.DUST_PUFF.get(), p.add(BladeFx.sphere(rnd, 0.5)).add(0, 0.05, 0),
                            BladeFx.sphere(rnd, 0.03).add(0, 0.01, 0));
                sound(level, p, SoundEvents.PLAYER_ATTACK_WEAK, 0.6f, 0.6f);
            }
            case SkySystem.LEAP -> {
                Vec3 p = a.position();
                BladeFx.add(level, ModParticles.WIND_RING.get(), p.add(0, 0.1, 0), new Vec3(0, 1.8, 0));
                for (int i = 0; i < 8; i++)
                    BladeFx.add(level, ModParticles.DUST_PUFF.get(), p.add(BladeFx.sphere(rnd, 0.5)).add(0, 0.1, 0),
                            BladeFx.sphere(rnd, 0.05).add(0, 0.02, 0));
                sound(level, p, SoundEvents.ENDER_DRAGON_FLAP, 0.8f, 1.6f);
                sound(level, p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 1.2f);
            }
            case SkySystem.SKEWER -> {
                if (target instanceof LivingEntity t) {
                    Vec3 c = chest(t);
                    Vec3 f = facing(a.getYRot());
                    BladeFx.add(level, ModParticles.BLADE_FLASH.get(), c, Vec3.ZERO);
                    dev.bgblades.client.fx.PhotonFx.sparks(c, f.add(0, 0.2, 0), true);
                    dev.bgblades.client.fx.PhotonFx.shockwave(c, f, 1.4);
                    BladeFx.spray(level, c, f.add(0, 0.2, 0).normalize(), 24, 0.45);
                    BladeFx.spray(level, c, f.scale(-1).add(0, 0.3, 0).normalize(), 8, 0.3);
                    sound(level, c, SoundEvents.TRIDENT_HIT, 1.1f, 0.7f);
                    sound(level, c, SoundEvents.SLIME_SQUISH, 1.0f, 0.6f);
                    EffectsManager.shake(c, 0.6f, 6);
                    if (t == mc.player) BloodScreen.splash(0.8f);
                }
            }
            case SkySystem.SPIN -> {
                sound(level, a.position(), SoundEvents.ELYTRA_FLYING, 0.8f, 1.6f);
                sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_3, 1.0f, 0.8f);
            }
            case SkySystem.THROW -> {
                Vec3 p = a.position().add(0, a.getBbHeight() * 0.5, 0);
                sound(level, p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.5f);
                sound(level, p, SoundEvents.TRIDENT_THROW, 1.0f, 0.6f);
                BladeFx.add(level, ModParticles.WIND_RING.get(), p, facing(a.getYRot()).add(0, -1.5, 0).normalize().scale(2.0));
            }
            case SkySystem.LAND -> {
                Vec3 p = a.position();
                for (int i = 0; i < 8; i++)
                    BladeFx.add(level, ModParticles.DUST_PUFF.get(), p.add(BladeFx.sphere(rnd, 0.6)).add(0, 0.1, 0),
                            BladeFx.sphere(rnd, 0.05).add(0, 0.02, 0));
                sound(level, p, SoundEvents.GENERIC_SMALL_FALL, 1.0f, 0.7f);
            }
            case SkySystem.MISS -> sound(level, a.position(), SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.8f, 0.8f);
            case SkySystem.F_PULL -> {
                // the filaments shot down into it, and it is yanked back up
                s.finSince = ticks;
                sound(level, a.position(), SoundEvents.FISHING_BOBBER_THROW, 1.0f, 0.5f);
                sound(level, a.position(), SoundEvents.SLIME_SQUISH, 0.8f, 0.5f);
                if (target instanceof LivingEntity t) BladeFx.spray(level, chest(t), new Vec3(0, 1, 0), 10, 0.3);
            }
            case SkySystem.F_CHARGE -> {
                // the film: slow motion from here to the release
                sound(level, a.position(), SoundEvents.CROSSBOW_LOADING_MIDDLE, 1.0f, 0.4f);
                sound(level, a.position(), SoundEvents.BEACON_POWER_SELECT, 0.6f, 0.5f);
                if (a == mc.player || target == mc.player) SkyCinema.begin(mc, a, target);
            }
            case SkySystem.F_STOMP -> {
                // the feet going into it, slowly
                s.stompAt = ticks;
                Vec3 feet = a.position();
                BladeFx.add(level, ModParticles.BLADE_FLASH.get(), feet, Vec3.ZERO);
                dev.bgblades.client.fx.PhotonFx.sparks(feet, new Vec3(0, -1, 0), true);
                if (target instanceof LivingEntity t) BladeFx.spray(level, chest(t), new Vec3(0, -1, 0), 10, 0.2);
                sound(level, feet, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.4f, 0.3f);
                sound(level, feet, SoundEvents.WARDEN_HEARTBEAT, 1.0f, 0.6f);
            }
            case SkySystem.F_RELEASE -> {
                // full speed again: sent down, hard
                s.releaseAt = ticks;
                s.impacted = false;
                Vec3 f = facing(a.getYRot());
                s.fallFrom = a.position().add(f.scale(-0.1)).add(0, -SkySystem.PIVOT - 0.35 + 0.55 - 1.0, 0);
                s.groundY = ground(level, s.fallFrom).y;
                Vec3 feet = a.position();
                BladeFx.add(level, ModParticles.WIND_RING.get(), feet, new Vec3(0, -2.4, 0));
                if (target instanceof LivingEntity t) BladeFx.spray(level, chest(t), new Vec3(0, -1, 0), 18, 0.45);
                sound(level, feet, SoundEvents.PLAYER_ATTACK_STRONG, 1.4f, 0.5f);
                sound(level, feet, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.6f);
                EffectsManager.shake(feet, 0.5f, 5);
                SkyCinema.released();
                // the kick throws him back up a little
                if (a == mc.player) mc.player.setDeltaMovement(0, 0.45, 0);
            }
            default -> { }
        }
    }

    /** The final's landing: a crater, the ground broken wide, blood everywhere, a hard shake. */
    private static void finalImpact(Minecraft mc, ClientLevel level, LivingEntity t) {
        SkyCinema.impacted();
        RandomSource rnd = level.random;
        Vec3 feet = ground(level, t.position());
        t.setPos(t.getX(), feet.y, t.getZ());
        EffectsManager.groundFractureAt(level, feet, 4.6);
        dev.bgblades.client.fx.PhotonFx.flash(feet.add(0, 0.6, 0), 2.2f);
        dev.bgblades.client.fx.PhotonFx.shockwave(feet.add(0, 0.15, 0), new Vec3(0, 1, 0), 5.5);
        BladeFx.add(level, ModParticles.WIND_RING.get(), feet.add(0, 0.1, 0), new Vec3(0, 4.6, 0));
        BladeFx.add(level, ModParticles.WIND_RING.get(), feet.add(0, 0.3, 0), new Vec3(0, 2.6, 0));
        for (int i = 0; i < 34; i++)
            BladeFx.add(level, ModParticles.DUST_PUFF.get(), feet.add(BladeFx.sphere(rnd, 1.8)).add(0, 0.15, 0),
                    BladeFx.sphere(rnd, 0.12).add(0, 0.06, 0));
        Vec3 c = feet.add(0, 0.5, 0);
        BladeFx.spray(level, c, new Vec3(0, 1, 0), 40, 0.6);
        for (int i = 0; i < 6; i++) BladeFx.spray(level, c, BladeFx.sphere(rnd, 1).add(0, 0.5, 0).normalize(), 8, 0.5);
        for (int i = 0; i < 12; i++)
            BladeFx.add(level, ModParticles.BLOOD_MIST.get(), c.add(BladeFx.sphere(rnd, 0.6)), BladeFx.sphere(rnd, 0.06).add(0, 0.03, 0));
        dev.bgblades.client.fx.BloodStains.pool(level, feet.add(0, 0.05, 0), 2.6);
        sound(level, feet, SoundEvents.GENERIC_EXPLODE, 1.0f, 0.8f);
        sound(level, feet, SoundEvents.ANVIL_LAND, 0.9f, 0.4f);
        sound(level, feet, SoundEvents.PLAYER_BIG_FALL, 1.4f, 0.5f);
        sound(level, feet, SoundEvents.SLIME_SQUISH, 1.2f, 0.4f);
        EffectsManager.shake(feet, 1.0f, 10);
        if (t == mc.player) BloodScreen.splash(1.0f);
    }

    /** Where it hits the ground: the ground breaks (Epic Fight's fracture), dust, blood, a small shake of the view. */
    private static void impact(Minecraft mc, ClientLevel level, LivingEntity t) {
        RandomSource rnd = level.random;
        // the body may still be drawn in the air here (interpolation): the ground right under it
        Vec3 feet = ground(level, t.position());
        t.setPos(t.getX(), feet.y, t.getZ());
        EffectsManager.groundFractureAt(level, feet, 3.2);
        BladeFx.add(level, ModParticles.WIND_RING.get(), feet.add(0, 0.1, 0), new Vec3(0, 3.2, 0));
        for (int i = 0; i < 20; i++)
            BladeFx.add(level, ModParticles.DUST_PUFF.get(), feet.add(BladeFx.sphere(rnd, 1.2)).add(0, 0.15, 0),
                    BladeFx.sphere(rnd, 0.08).add(0, 0.05, 0));
        BladeFx.spray(level, chest(t), new Vec3(0, 1, 0), 18, 0.4);
        dev.bgblades.client.fx.BloodStains.pool(level, feet.add(0, 0.05, 0), 1.6);
        sound(level, feet, SoundEvents.GENERIC_EXPLODE, 0.7f, 1.3f);
        sound(level, feet, SoundEvents.ANVIL_LAND, 0.6f, 0.6f);
        sound(level, feet, SoundEvents.PLAYER_BIG_FALL, 1.2f, 0.6f);
        // a small shake of the view, for whoever is near
        EffectsManager.shake(feet, 0.55f, 7);
        if (t == mc.player) BloodScreen.splash(0.6f);
    }

    private static Vec3 ground(ClientLevel level, Vec3 p) {
        net.minecraft.core.BlockPos.MutableBlockPos b = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int dy = 1; dy >= -24; dy--) {
            b.set(Mth.floor(p.x), Mth.floor(p.y) + dy, Mth.floor(p.z));
            if (!level.getBlockState(b).getCollisionShape(level, b).isEmpty())
                return new Vec3(p.x, b.getY() + level.getBlockState(b).getCollisionShape(level, b).max(net.minecraft.core.Direction.Axis.Y), p.z);
        }
        return p;
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        ticks++;
        SkyCinema.tick(mc);
        CombatConfig cfg = CombatConfig.get();
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State s = en.getValue();
            Entity ae = level.getEntity(en.getKey());
            if (!(ae instanceof LivingEntity a) || ticks - s.since > 20L * 6) {
                it.remove();
                continue;
            }
            Entity te = s.targetId >= 0 ? level.getEntity(s.targetId) : null;
            float age = ticks - s.since;
            // on the way up: a dark wake behind the body
            if (te != null && (s.phase == SkySystem.LAUNCH) && level.random.nextInt(2) == 0) {
                Vec3 p = te.position().add(0, te.getBbHeight() * 0.5, 0);
                level.addParticle(INK, p.x + level.random.nextGaussian() * 0.25, p.y - 0.4, p.z + level.random.nextGaussian() * 0.25, 0, -0.05, 0);
            }
            if (s.phase == SkySystem.LEAP || s.phase == SkySystem.SKEWER) {
                RushTrailFx.push(a);
                if (s.phase == SkySystem.LEAP) dev.bgblades.client.fx.PhotonFx.mote(a.position().add(0, a.getBbHeight() * 0.5, 0));
            }
            // the spin: crescents of light whirling on its wheel
            if (s.phase == SkySystem.SPIN && (ticks - s.since) % 2 == 0) {
                Vec3 f = facing(a.getYRot());
                Vec3 hub = a.position().add(0, SkySystem.PIVOT, 0);
                double turn = SkySystem.spinAngle(ticks - s.since, cfg);
                dev.bgblades.client.fx.PhotonFx.arc(hub, new Vec3(-f.z, 0, f.x), SkySystem.wheel(f, turn), 1.7f);
            }
            if (te instanceof LivingEntity t && (s.phase == SkySystem.SKEWER || s.phase == SkySystem.SPIN)) {
                if (t != mc.player) place(a, t, s.phase == SkySystem.SPIN ? age : 0f, s.phase == SkySystem.SPIN ? age - 1f : 0f, cfg);
                if ((int) age % 3 == 0) BladeFx.bleed(level, chest(t), 1);
            }
            if (s.phase == SkySystem.SPIN) stormMotes(level, a, age, cfg);
            // the final's fall, worked out here so the ground breaks the very moment the body is seen to hit it
            if (s.phase == SkySystem.F_RELEASE && !s.impacted && s.fallFrom != null && te instanceof LivingEntity t && t != mc.player) {
                float fage = ticks - s.releaseAt;
                double y = s.fallFrom.y - cfg.skyFinalStompSpeed * fage;
                double yPrev = s.fallFrom.y - cfg.skyFinalStompSpeed * Math.max(0f, fage - 1f);
                boolean hit = y <= s.groundY;
                if (hit) y = s.groundY;
                t.setPos(s.fallFrom.x, y, s.fallFrom.z);
                t.xo = t.xOld = s.fallFrom.x;
                t.yo = t.yOld = Math.max(yPrev, y);
                t.zo = t.zOld = s.fallFrom.z;
                t.setDeltaMovement(Vec3.ZERO);
                if (hit) {
                    s.impacted = true;
                    finalImpact(mc, level, t);
                }
            }
            if (a == mc.player) local(mc.player, s, te, age, cfg);
        }
    }

    private static void local(LocalPlayer p, State s, Entity te, float age, CombatConfig cfg) {
        switch (s.phase) {
            case SkySystem.LEAP -> {
                if (te == null) return;
                // at the body - where the server has it on its way up, not where it is drawn (lagging below) -
                // stopping at the blade's length from it
                Vec3 at = te.position();
                if (s.launchFrom != null && s.launchAt >= 0) {
                    float k = Mth.clamp((ticks - s.launchAt + 1) / (float) cfg.skyLaunchTicks, 0f, 1f);
                    at = s.launchFrom.add(0, cfg.skyBlocksUp * (1f - (1f - k) * (1f - k)), 0);
                }
                Vec3 target = at.add(0, te.getBbHeight() * 0.5, 0);
                Vec3 me = p.position().add(0, p.getBbHeight() * 0.5, 0);
                Vec3 to = target.subtract(me);
                double d = to.length();
                Vec3 flat = new Vec3(to.x, 0, to.z);
                if (flat.lengthSqr() > 1e-4) faceTowards(p, flat);
                double go = Math.max(0, Math.min(cfg.skyLeapSpeed, d - cfg.skyHoldForward * 0.9));
                Vec3 v = d > 1e-4 ? to.scale(go / d) : Vec3.ZERO;
                p.setDeltaMovement(v);
            }
            case SkySystem.SKEWER -> {
                // up with it, skyRiseBlocks over skyRiseTicks
                double up = age < cfg.skyRiseTicks ? cfg.skyRiseBlocks / cfg.skyRiseTicks : 0;
                p.setDeltaMovement(0, up, 0);
            }
            case SkySystem.F_PULL, SkySystem.F_CHARGE, SkySystem.F_STOMP -> p.setDeltaMovement(Vec3.ZERO);
            case SkySystem.HANG -> {
                // in position: turned to it, still
                if (te != null) {
                    Vec3 flat = new Vec3(te.getX() - p.getX(), 0, te.getZ() - p.getZ());
                    if (flat.lengthSqr() > 1e-4) faceTowards(p, flat);
                }
                p.setDeltaMovement(0, Math.min(p.getDeltaMovement().y, 0), 0);
            }
            case SkySystem.SPIN -> p.setDeltaMovement(Vec3.ZERO);
            case SkySystem.KICK, SkySystem.LAUNCH, SkySystem.MISS, SkySystem.LAND -> {
                // in the pose under it: turned to it
                if (s.phase == SkySystem.LAUNCH && te != null) {
                    Vec3 flat = new Vec3(te.getX() - p.getX(), 0, te.getZ() - p.getZ());
                    if (flat.lengthSqr() > 1e-4) faceTowards(p, flat);
                }
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(0, Math.min(v.y, 0), 0);
            }
            default -> { }
        }
    }

    private static void faceTowards(LocalPlayer p, Vec3 flat) {
        float yaw = (float) (Mth.atan2(flat.z, flat.x) * Mth.RAD_TO_DEG) - 90f;
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setYHeadRot(yaw);
        p.yBodyRot = yaw;
    }

    /** On the blade, drawn from the owner's own positions and turned with the spin (no lag behind the blade). */
    private static void place(LivingEntity a, LivingEntity t, float spinNow, float spinThen, CombatConfig cfg) {
        Vec3 f = facing(a.getYRot()), fo = facing(a.yRotO);
        Vec3 now = SkySystem.bladeSpot(a.position(), f, SkySystem.spinAngle(spinNow, cfg), cfg);
        Vec3 then = SkySystem.bladeSpot(new Vec3(a.xo, a.yo, a.zo), fo, SkySystem.spinAngle(Math.max(0f, spinThen), cfg), cfg);
        t.setPos(now.x, now.y, now.z);
        t.xo = t.xOld = then.x;
        t.yo = t.yOld = then.y;
        t.zo = t.zOld = then.z;
        t.setDeltaMovement(Vec3.ZERO);
        // facing him all the way round: the turn is head over heels
        float yaw = a.getYRot() + 180f;
        float yawO = a.yRotO + 180f;
        t.setYRot(yaw);
        t.yRotO = yawO;
        t.yBodyRot = yaw;
        t.yBodyRotO = yawO;
        t.yHeadRot = yaw;
        t.yHeadRotO = yawO;
    }

    /** Black motes flung off the storm, round the wheel he turns on, the way it turns; some drift down. */
    private static void stormMotes(ClientLevel level, LivingEntity a, float age, CombatConfig cfg) {
        RandomSource r = level.random;
        double turn = SkySystem.spinAngle(age, cfg);
        Vec3 f = facing(a.getYRot()), side = new Vec3(-f.z, 0, f.x);
        Vec3 hub = a.position().add(0, SkySystem.PIVOT, 0);
        for (int i = 0; i < 4; i++) {
            double ang = turn + r.nextDouble() * Math.PI * 2;
            double rad = 1.0 + r.nextDouble() * 1.8;
            Vec3 at = hub.add(SkySystem.wheel(f, ang).scale(rad)).add(side.scale(r.nextGaussian() * 0.7));
            // the tangent, the way the wheel turns
            Vec3 tan = SkySystem.wheel(f, ang + Math.PI / 2).scale(0.35 + r.nextDouble() * 0.25);
            if (i == 0) BladeFx.add(level, ModParticles.DARK_SHARD.get(), at, tan.scale(1.4));
            else level.addParticle(r.nextInt(3) == 0 ? INK_BIG : INK, at.x, at.y, at.z, tan.x, tan.y, tan.z);
        }

    }

    // ================================================================== the black storm
    /**
     * Round the somersaulting owner: crescents of black smoke whirling on the wheel he turns on, the way he turns, at
     * several radii and offsets to his sides, leaning in and out, faster near him. Drawn every frame from the
     * spin's own angle, so it turns smoothly with him.
     */
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || STATES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        CombatConfig cfg = CombatConfig.get();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucent(SMOKE);
        VertexConsumer vc = null;
        for (Map.Entry<Integer, State> en : STATES.entrySet()) {
            State s = en.getValue();
            if (s.phase != SkySystem.SPIN) continue;
            Entity a = mc.level.getEntity(en.getKey());
            if (a == null) continue;
            if (vc == null) vc = buffers.getBuffer(type);
            float age = ticks - s.since + partial;
            float in = Mth.clamp(age / 5f, 0f, 1f), out = Mth.clamp((cfg.skySpinTicks + 2 - age) / 5f, 0f, 1f);
            float alpha = Math.min(in, out);
            Vec3 c = a.getPosition(partial).add(0, SkySystem.PIVOT, 0);
            Vec3 f = facing(Mth.rotLerp(partial, a.yRotO, a.getYRot()));
            double turn = SkySystem.spinAngle(age, cfg);
            // {radius, offset to the side, arc span (rad), width, speed factor, lean}
            double[][] arcs = {
                    {1.0, 0.6, 2.6, 0.55, 1.00, 0.25}, {1.25, -0.1, 2.2, 0.7, 0.92, -0.15}, {1.6, 0.9, 1.9, 0.6, 0.80, 0.35},
                    {1.9, 0.2, 2.4, 0.9, 0.70, -0.25}, {2.3, -0.6, 2.0, 0.7, 0.60, 0.15}, {2.6, 1.4, 1.6, 0.5, 0.55, -0.35},
                    {1.4, -0.9, 3.4, 0.45, 0.85, 0.0}};
            for (int i = 0; i < arcs.length; i++) {
                double[] g = arcs[i];
                double start = turn * g[4] + i * 2.1;
                arc(vc, ps, cam, c, f, g[0], g[1], start, g[2], g[3], g[5], alpha * (i == 6 ? 0.6f : 0.8f), (float) (age * 0.06 + i * 0.37));
                // its twin across the circle
                arc(vc, ps, cam, c, f, g[0] * 0.92, -g[1] * 0.8, start + Math.PI, g[2] * 0.8, g[3] * 0.8, -g[5], alpha * 0.6f, (float) (age * 0.05 + i));
            }
        }
        if (vc != null) buffers.endBatch(type);
    }

    /**
     * One crescent: a band round the hub on the wheel he turns on (the upright plane of his facing), from 'start' over
     * 'span' radians, thinning to nothing at its ends; 'offset' sets it out to his side, 'lean' tilts it in or out.
     */
    private static void arc(VertexConsumer vc, PoseStack.Pose ps, Vec3 cam, Vec3 c, Vec3 f, double radius, double offset, double start,
                            double span, double width, double lean, float alpha, float uShift) {
        Matrix4f m = ps.pose();
        Matrix3f n = ps.normal();
        int seg = 14;
        Vec3 pa = null, pb = null;
        float ua = 0, wa = 0;
        for (int k = 0; k <= seg; k++) {
            float t = k / (float) seg;
            double ang = start - span * t; // the head of the crescent leads, the tail follows
            Vec3 dir = SkySystem.wheel(f, ang);
            Vec3 side = new Vec3(-f.z, 0, f.x);
            // thick at the head, thinning along the tail
            float shape = (float) Math.sin(Math.PI * Math.pow(t, 0.7));
            double w = width * shape;
            Vec3 mid = c.add(dir.scale(radius)).add(side.scale(offset * 0.7));
            // the band spreads out to the sides, leaning in (or out) a little
            Vec3 across = side.add(dir.scale(lean)).normalize().scale(w * 0.5);
            Vec3 a = mid.subtract(across), b = mid.add(across);
            float u = uShift + t * 1.6f;
            float al = alpha * shape;
            if (pa != null) {
                v(vc, m, n, pa.subtract(cam), ua, 1f, wa);
                v(vc, m, n, pb.subtract(cam), ua, 0f, wa);
                v(vc, m, n, b.subtract(cam), u, 0f, al);
                v(vc, m, n, a.subtract(cam), u, 1f, al);
                v(vc, m, n, a.subtract(cam), u, 1f, al);
                v(vc, m, n, b.subtract(cam), u, 0f, al);
                v(vc, m, n, pb.subtract(cam), ua, 0f, wa);
                v(vc, m, n, pa.subtract(cam), ua, 1f, wa);
            }
            pa = a;
            pb = b;
            ua = u;
            wa = al;
        }
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, Vec3 p, float u, float vv, float a) {
        vc.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(0.16f, 0.15f, 0.18f, Mth.clamp(a * 1.25f, 0f, 1f)).uv(u, vv)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(n, 0f, 1f, 0f).endVertex();
    }

    /** The whole move: the owner's movement keys do nothing (the leap and the rise are driven). */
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

    public static void clear() {
        STATES.clear();
        SkyCinema.clear();
    }
}
