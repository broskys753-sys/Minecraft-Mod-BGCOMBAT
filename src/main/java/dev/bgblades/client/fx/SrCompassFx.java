package dev.bgblades.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.client.ClientFxJoints;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.SrCompassSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrCompassSystem.*;

/**
 * Seiran's ability 3 (C, 0.69) on the client, after the user's fourth reference video: where the two stand (plan of
 * SrCompassSystem), the cuts of the camera (from far in front, his face, his eye, over the kick - for the one who does the
 * move), the circle of light on the ground, the column round him, the heel that drives the target into the ground:
 * the flash, the feathers of violet, the ground thrown up in pieces, the light pouring out of the hole in curtains
 * (Photon). Textures: tools/srs3gen.py; the pieces are SrComboFx's, and lumps of the ground itself (Lump).
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrCompassFx {
    private static final ResourceLocation CIRCLE = SeiranFx.tex("sr_compass"), HOT = SeiranFx.tex("sr_compass_hot"), CRATER = SeiranFx.tex("sr_crater"),
            BURST = SeiranFx.tex("sr_burst"), BURST_B = SeiranFx.tex("sr_burst_b"), RAYS = SeiranFx.tex("sr_screenrays"), STAR8 = SeiranFx.tex("sr_star8"),
            GOLD = SeiranFx.tex("sr_gold"), WHITEINK = SeiranFx.tex("sr_whiteink"), BLAZE = SeiranFx.tex("sr_blaze"), RAY = SeiranFx.tex("sr_ray");
    private static final ResourceLocation NIGHT = SeiranFx.tex("sr_night"), FLOOR = SeiranFx.tex("sr_nightfloor");
    /** 0.70: the circle, rim to rim; the night round it. */
    private static final float CIRCLE_SIZE = 16f, NIGHT_R = 14f, NIGHT_H = 13f;
    private static final float[] BLUE = {0.10f, 0.35f, 1f}, AMBER = {1f, 0.55f, 0.12f}, VIOLET = {0.35f, 0.12f, 1f}, DUSTY = {0.86f, 0.84f, 0.84f}, WHITE = {1f, 1f, 1f};
    /** The cuts: from far in front, (with the dash) his face, his eye, over the kick; then the camera is at their side. */
    private static final float CUT = 16.5f, FACE = 24.2f, EYE = 28.2f, FIST = 33.5f, SIDE = 41.4f;
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0;
        /** What the ground is made of (read before it is broken: the broken one has no texture), where the heel goes in. */
        final BlockState ground;
        Vec3 hole;
        int t;

        Run(int owner, int target, Vec3 origin, Vec3 fwd, double d0, BlockState ground) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
            this.ground = ground;
        }
    }

    /** A lump of the ground in the air. 'still' = until then it hangs and turns slowly. */
    private static final class Lump {
        final BlockState state;
        final Vec3 axis;
        final float size, spin, rot, born, life;
        final double floor;
        Vec3 pos, old, vel;
        double gravity;

        Lump(BlockState state, Vec3 pos, Vec3 vel, double gravity, float size, float spin, RandomSource r, float life, double floor) {
            this.state = state;
            this.pos = this.old = pos;
            this.vel = vel;
            this.gravity = gravity;
            this.size = size;
            this.spin = spin;
            this.axis = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            this.rot = r.nextFloat() * 360;
            this.born = now();
            this.life = life;
            this.floor = floor;
        }
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static final List<Lump> LUMPS = new ArrayList<>();

    private SrCompassFx() {}

    static boolean busy(int id) {
        return RUNS.containsKey(id);
    }

    /** The move starts (target -1: nobody in reach). */
    static void start(ClientLevel level, int owner, int target) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Entity v = target < 0 ? null : level.getEntity(target);
        Vec3 fwd = SeiranFx.fwd(a);
        double d0 = 3;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        RUNS.put(owner, new Run(owner, target, a.position(), fwd, d0, SeiranFx.groundAt(level, a.position())));
    }

    static void end(int owner) {
        RUNS.remove(owner);
    }

    // ================================================================== the cuts of the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    /** {where the camera stands, what it looks at}. */
    private static Vec3[] shot(Minecraft mc, Run run, LivingEntity a, float partial) {
        float t = run.t + partial;
        Vec3 feet = a.getPosition(partial);
        // (his head as the clip has it, from the dash on)
        Vec3 head = new Vec3(0.25, 1.21, 0.78), look, from;
        if (t < DASH) {
            // (the user's picture: the whole crystal, an arm of it running to the camera)
            look = new Vec3(0, 0.88, 0.3);
            from = new Vec3(0, 1.45, 5.7 - 0.12 * (t - CUT));
        } else if (t < FIST) {
            Vec3 far = new Vec3(0, 1.45, 5.0), face = head.add(0.40 - 0.02 * (t - FACE), -0.08, 1.45 - 0.03 * (t - FACE));
            float in = mix(DASH, FACE, t), push = mix(26.6f, EYE, t), round = mix(EYE, 30.4f, t), on = Mth.clamp((t - 30f) / 4f, 0f, 1f);
            from = far.lerp(face, in).lerp(head.add(0.30, 0.0, 0.98), push).lerp(head.add(0.78 - 0.08 * on, -0.04, 0.56 - 0.04 * on), round);
            look = new Vec3(0, 0.95, 0.5).lerp(head.add(-0.26, -0.06, 0), in).lerp(head.add(0, 0.02, 0), push).lerp(head.add(0.02, -0.13 - 0.03 * on, 0.16), round);
        } else {
            // (0.70) from his right, the whole kick in the picture; drawn back by the blow
            float k = mix(HIT - 0.8f, HIT + 1.4f, t);
            look = new Vec3(0, 1.45 - 0.55 * k, 0.75 + 0.15 * k);
            from = new Vec3(3.5 + 0.5 * k, 1.5 + 0.45 * k, 0.1 - 0.2 * k);
        }
        Vec3 at = feet.add(dir(run, from.x, from.y, from.z)), eye = feet.add(0, 1.2, 0);
        // never behind a wall
        HitResult hit = mc.level.clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, a));
        if (hit.getType() != HitResult.Type.MISS) at = hit.getLocation().add(eye.subtract(at).normalize().scale(0.2));
        return new Vec3[]{at, feet.add(dir(run, look.x, look.y, look.z))};
    }

    /** The target is not in the picture while the camera stands before his face. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (!CamLock.filming()) return;
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : RUNS.get(mc.player.getId());
        if (run != null && event.getEntity().getId() == run.target && run.t + event.getPartialTick() < FIST) event.setCanceled(true);
    }

    /** Over the world, under the HUD: the night that falls on the blow, the rays that fill the screen. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : RUNS.get(mc.player.getId());
        if (run == null || run.target < 0 || run.t < FIST - 1 || run.t > 56 || !CombatConfig.get().cinematicCamera) return;
        float t = run.t + event.getPartialTick();
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float night = Mth.clamp((t - HIT) / 1.2f, 0f, 1f) * Mth.clamp((55 - t) / 7f, 0f, 1f);
        float rays = Mth.clamp((t - SIDE + 0.3f) / 0.4f, 0f, 1f) * Mth.clamp((45.2f - t) / 3.2f, 0f, 1f);
        if (night > 0.01f) g.fill(0, 0, w, h, (int) (night * 92) << 24 | 0x05061E);
        if (rays <= 0.01f) return;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int size = (int) (Math.hypot(w, h) * (1.05 + 0.10 * Math.max(0, t - SIDE)));
        g.setColor(1f, 1f, 1f, rays);
        g.pose().pushPose();
        g.pose().translate(w / 2f, h * 0.55f, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(run.t * 61f));
        g.blit(RAYS, -size / 2, -size / 2, 0, 0, size, size, size, size);
        g.pose().popPose();
        g.flush();
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }

    // ================================================================== who, where
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            RUNS.clear();
            LUMPS.clear();
            return;
        }
        float time = now();
        LUMPS.removeIf(l -> time - l.born > l.life || l.born - time > 40);
        for (Lump l : LUMPS) {
            l.old = l.pos;
            l.vel = new Vec3(l.vel.x * 0.97, l.vel.y - l.gravity, l.vel.z * 0.97);
            l.pos = l.pos.add(l.vel);
            if (l.pos.y < l.floor + l.size * 0.3 && l.vel.y < 0) {
                l.pos = new Vec3(l.pos.x, l.floor + l.size * 0.3, l.pos.z);
                l.vel = new Vec3(l.vel.x * 0.5, Math.abs(l.vel.y) < 0.12 ? 0 : -l.vel.y * 0.3, l.vel.z * 0.5);
            }
        }
        Iterator<Run> it = RUNS.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            SeiranFx.heat(run.owner);
            boolean miss = run.target < 0;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN)) {
                it.remove();
                continue;
            }
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (!miss) {
                place(mc, run, a, v, t);
                if (t == (int) CUT && a == mc.player && v != null && CombatConfig.get().cinematicCamera)
                    CamLock.film(mc, partial -> shot(mc, run, a, partial), Math.round(SIDE - CUT) + 1);
            }
            play(mc.level, run, a, v, t, miss);
        }
    }

    /** Every frame: nobody is red while the move has hold of it. */
    static void unred(ClientLevel level) {
        for (Run c : RUNS.values()) if (c.target >= 0 && c.t < LEN && level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (a == mc.player) {
            double along = a.position().subtract(c.origin).dot(c.fwd);
            double step = Mth.clamp(SrCompassSystem.plan(c.d0, t + 1)[0] - along, -0.6, 1.5);
            // the target is nearer than planned (a wall behind it): not through it
            if (v != null && step > 0) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - 0.9, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            // while the camera is not the player vanilla no longer sends his position
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > HIT) return;
        v.hurtTime = 0;
        Vec3 to = c.origin.add(c.fwd.scale(SrCompassSystem.plan(c.d0, t)[1])), by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
        if (by.lengthSqr() < 4 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, v.getY(), to.z);
    }

    /** Where the heel goes in, known before he is there. */
    private static Vec3 hole(Run c, LivingEntity a) {
        Vec3 p = c.origin.add(c.fwd.scale(SrCompassSystem.plan(c.d0, HIT)[0] + 1.0));
        return new Vec3(p.x, a.getY(), p.z);
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(dir(c, x, y, z));
    }

    private static Vec3 dir(Run c, double x, double y, double z) {
        return new Vec3(-c.fwd.z * x + c.fwd.x * z, y, c.fwd.x * x + c.fwd.z * z);
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, boolean miss) {
        RandomSource r = level.random;
        int circle = DASH + 3;
        // the aura: all of him while he gathers it, all of him again at the end
        if (t <= 5 || !miss && t >= 63) {
            flame(a, true, 1.5f);
            flame(a, false, 1.5f);
            for (int i = 0; i < 2; i++) PhotonFx.blueFire(at(c, a, r.nextGaussian() * 0.22, 0.3 + r.nextDouble() * 1.3, r.nextGaussian() * 0.2), 0.8f);
            if (t % 2 == 0) SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 0.5, 0.3 + r.nextDouble() * 1.5, r.nextGaussian() * 0.4));
        } else if (!miss && t >= HIT - 1 && t < HIT + 2) foot(a, 1.3f, t >= HIT);

        if (t == 1) {
            SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.7f);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.45f, 1.8f);
        }
        if (t == STOMP) stomp(level, c, a, r);
        if (t == BLAST && v != null) blast(level, c, v, r);
        // the column of light round him while the circle is open, pebbles hanging in it
        if (t > STOMP && t < circle - 3) {
            // (behind him once the camera is in front: he is to be seen)
            if (t % 3 == 1) PhotonFx.lightColumn(at(c, a, 0, 0, t < 9 ? 0 : -1.8), t < 12);
            if (t % 2 == 0) PhotonFx.lightCurtain(at(c, a, 0, 0, 0), 6.2f, 1.5f);
            for (int i = 0; i < 4; i++) {
                double g = r.nextDouble() * Math.PI * 2, q = 0.6 + r.nextDouble() * 6;
                SeiranFx.fleck(r, at(c, a, Math.cos(g) * q, 0.1 + r.nextDouble() * 0.5, Math.sin(g) * q));
            }
        }
        if (miss) return;

        if (t == 18) SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.6f, 1.5f);
        if (t == DASH) {
            SeiranFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_3, 0.6f, 1.2f);
            SeiranFx.sound(level, a.position(), SoundEvents.GENERIC_EXPLODE, 0.4f, 1.6f);
            // white torn up behind him
            for (int i = 0; i < 7; i++) {
                double g = Math.toRadians(-20 + 220.0 * i / 6);
                fan(at(c, a, 0.2 * Math.cos(g), 0.5, -0.5), dir(c, Math.cos(g), 0.25 + Math.abs(Math.sin(g)), -0.5), 2.0f + r.nextFloat(), 1.3f, 0.1f * i, 6f, WHITEINK);
            }
            lumps(c, at(c, a, 0, 0, -0.8), 6, 0.08f, 0.13f, 0.12, 0.18, 0.045, 12, r);
            EffectsManager.shakeOnly(a.position(), 0.6f, 6);
        }
        if (t == (int) EYE) SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8f, 0.5f);
        if (t == 30) SeiranFx.sound(level, a.position(), SoundEvents.BEACON_POWER_SELECT, 0.35f, 1.8f);
        if (t == OVER) SeiranFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_1, 0.8f, 0.8f);
        if (t == HIT - 2 || t == HIT - 1) {
            // the light comes down with the heel
            Vec3 p = hole(c, a).add(0, 0.1, 0);
            for (int i = 0; i < 4; i++) {
                Vec3 o = dir(c, r.nextGaussian() * 0.10, 0, r.nextGaussian() * 0.10);
                BOLTS.add(new Bolt(p.add(o).add(0, 6, 0), p.add(o.scale(0.6)), 0.75f, i % 2 == 0 ? RUSH : RAY, now() + 0.2f * i, 3.4f));
            }
            card(p.add(0, 0.6, 0), 1.2f, 1.8f, GLOW, 0f, 2.5f, 0.9f, BLUE, 0, 0, true);
            // 0.70: the heel's way down, a crescent from over his head to the ground
            if (t == HIT - 1) {
                Vec3 hip = hole(c, a).add(c.fwd.scale(-0.35)).add(0, 1.25, 0);
                slash(hip, c.fwd, new Vec3(0, 1, 0), 1.35f, 105, -150, 0.95f, 8, 0f, 4.5f);
                wisp(hip, c.fwd, new Vec3(0, 1, 0), 1.75f, 100, -150, 0.5f, -6, 0.4f, 6f);
                SeiranFx.sound(level, hip, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
            }
        }
        if (t == HIT) {
            // the hole is the heel's
            c.hole = hole(c, a);
            impact(level, c, a, r);
        }
        if (c.hole == null) return;
        int q = t - HIT;
        Vec3 h = c.hole;
        if (q == 1) {
            // a breath held: only the star over the foot
            card(h.add(0, 0.35, 0), 4.6f, 5.4f, STAR8, 0f, 3.4f, 1f, PLAIN, 8, 0, false);
            card(h.add(0, 0.35, 0), 2.2f, 2.8f, GLOW, 0f, 3.5f, 0.9f, BLUE, 0, 0, true);
        }
        if (q == 3) {
            // and the ground gives: pieces of it as big as he is
            EffectsManager.groundFractureDark(level, h, 3.4, false);
            lumps(c, h, 13, 0.34f, 0.62f, 0.13, 0.24, 0.016, 46, r);
            lumps(c, h, 26, 0.10f, 0.24f, 0.22, 0.40, 0.024, 44, r);
            // (grit and no dust: it would hide the one lying there)
            var grit = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, c.ground);
            if (!c.ground.isAir()) for (int i = 0; i < 60; i++)
                level.addParticle(grit, h.x + r.nextGaussian() * 1.3, h.y + 0.1, h.z + r.nextGaussian() * 1.3, r.nextGaussian() * 0.2, 0.2 + r.nextDouble() * 0.4, r.nextGaussian() * 0.2);
            blow(level, a, 1.9f, 0.5f, true);
            Distortion.add(h.add(0, 0.6, 0), new Vec3(0, 1, 0), 2.2f, 8f, now(), 18, 1f);
            SeiranFx.sound(level, h, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.8f, 0.7f);
            SeiranFx.sound(level, h, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6f, 0.8f);
            PhotonFx.lightBurst(h.add(0, 0.2, 0));
        }
        if (q >= 3 && q <= 12) {
            // light shot out of the hole on every side
            for (int i = 0; i < (q < 8 ? 7 : 3); i++) {
                double g = r.nextDouble() * Math.PI * 2, up = 0.15 + r.nextDouble() * 1.1;
                Vec3 o = new Vec3(Math.cos(g), up, Math.sin(g)).normalize();
                BOLTS.add(new Bolt(h.add(o.scale(0.7)).add(0, 0.1, 0), h.add(o.scale(3 + r.nextDouble() * 3.5)).add(0, 0.1, 0), 0.16f + 0.14f * r.nextFloat(), i % 3 == 0 ? RAY : i % 3 == 1 ? RUSH : RUSH_B,
                        now() + 0.3f * (i % 3), 4.5f));
            }
            darts(r, h.add(0, 0.3, 0), new Vec3(0, 1, 0), 5, 2.4);
            EffectsManager.shakeOnly(h, 0.35f, 4);
        }
        // the curtains of light round the hole: blue and near while he is there, then violet, wide, dying down
        if (q >= 5 && q <= 21 && q % 2 == 1) PhotonFx.lightCurtain(h, q < 12 ? 2.3f : 3.6f, q < 12 ? 1.3f : 1f);
        if (q >= 6 && q <= 24) for (int i = 0; i < 4; i++) {
            double g = r.nextDouble() * Math.PI * 2, w = r.nextDouble() * 3.4;
            SeiranFx.fleck(r, h.add(Math.cos(g) * w, 0.2 + r.nextDouble() * 1.8, Math.sin(g) * w));
        }
        if (q >= 14 && q <= 24 && q % 4 == 2) {
            double g = r.nextDouble() * Math.PI * 2;
            card(h.add(Math.cos(g) * 4.0, 0.35, Math.sin(g) * 4.0), 1.0f, 2.2f, CLOUD, 0f, 14 + r.nextInt(6), 0.28f, DUSTY, r.nextFloat() * 360, 0, false);
        }
        if (t == FLIP) {
            SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.8f);
            wisp(at(c, a, 0, 1.2, 0), dir(c, 0, 0, 1), new Vec3(0, 1, 0), 1.1f, 0, -300, 0.5f, 10, 0f, 7f);
            lumps(c, at(c, a, 0, 0.2, 0.4), 6, 0.08f, 0.16f, 0.10, 0.2, 0.03, 20, r);
        }
        if (t == TIP) {
            DustFx.step(level, a, c.fwd, 10);
            SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_BIG_FALL, 0.5f, 1.1f);
        }
        if (t == 66) {
            card(at(c, a, 0, 1.0, 0), 1.6f, 3.6f, GLOW, 0f, 7f, 0.55f, BLUE, 0, 0, true);
            ARCS.add(new Arc(at(c, a, 0, 0.08, 0), X, Z, 0.7f, 2.4f, 0f, 6.28f, 0.3f, (float) Math.toRadians(30), WISP, PLAIN, 0.8f, now(), 8f, false));
            SeiranFx.sound(level, a.position(), SoundEvents.BLAZE_SHOOT, 0.5f, 0.7f);
        }
    }

    private static void foot(LivingEntity a, float k, boolean fire) {
        Vec3 p = SeiranFx.limb(a, 5, 1f);
        if (p == null) return;
        card(p, 0.7f * k, 0.9f * k, GLOW, 0f, 1.6f, 0.9f, BLUE, 0, 0, true);
        if (fire) PhotonFx.blueFire(p, 0.9f * k);
    }

    private static void flame(LivingEntity a, boolean right, float k) {
        Vec3 p = SeiranFx.limb(a, right ? 1 : 3, 1f);
        if (p == null) return;
        PhotonFx.coldFlame(p, k);
        card(p, 0.5f * k, 0.65f * k, GLOW, 0f, 1.6f, 0.8f, BLUE, 0, 0, true);
    }

    /** The foot comes down: white spikes standing up round him, the circle opens - red for an instant, then blue - with a
     *  white ring running out along its rim. */
    private static void stomp(ClientLevel level, Run c, LivingEntity a, RandomSource r) {
        Vec3 p = at(c, a, 0, 0.035, 0);
        // 0.70: thrown open by the flash, then it lies still at its full size; one arm of it along his line of sight
        Vec3 x = dir(c, 1, 0, 0), z = dir(c, 0, 0, 1);
        DISCS.add(new Disc(p.add(0, 0.04, 0), x, z, 1.5f, CIRCLE_SIZE * 1.04f, HOT, PLAIN, 1f, 0f, 0f, now(), 8f));
        DISCS.add(new Disc(p.add(0, 0.045, 0), x, z, CIRCLE_SIZE * 0.96f, CIRCLE_SIZE * 1.03f, HOT, PLAIN, 0.55f, 0f, 0f, now() + 9f, 9f));
        for (int i = 0; i < 2; i++)
            ARCS.add(new Arc(p.add(0, 0.06 + 0.1 * i, 0), X, Z, 1.2f + i, 7.0f + 1.2f * i, r.nextFloat() * 6.28f, 5.6f, 0.7f, (float) Math.toRadians(14 + 30 * i), GUST, WHITE, 0.95f, now() + 0.6f * i, 7f + 2 * i, false));
        for (int ring = 0; ring < 2; ring++) for (int i = 0; i < 9; i++) {
            double g = Math.PI * 2 * (i + 0.5 * ring) / 9 + r.nextDouble() * 0.2;
            Vec3 o = new Vec3(Math.cos(g), 0, Math.sin(g));
            fan(p.add(o.scale(0.7 + 0.8 * ring)), o.scale(0.75).add(0, 1 - 0.25 * ring, 0), 2.3f + 0.8f * r.nextFloat(), 1.2f, 0.35f * ring + 0.05f * i, 5.5f, WHITEINK);
        }
        card(p.add(0, 0.8, 0), 3.0f, 4.6f, GLOW, 0f, 5f, 0.75f, BLUE, 0, 0, true);
        PhotonFx.lightColumn(p, true);
        lumps(c, p, 12, 0.07f, 0.17f, 0.05, 0.11, 0.0022, 18, r);
        ground(level, p, new Vec3(0, 1, 0), 30);
        blow(level, a, 1.1f, 0.65f, true);
        SeiranFx.sound(level, p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.5f);
        SeiranFx.sound(level, p, SoundEvents.BEACON_ACTIVATE, 0.7f, 1.6f);
    }

    /** The blast reaches the target. */
    private static void blast(ClientLevel level, Run c, LivingEntity v, RandomSource r) {
        Vec3 p = v.position().add(0, 0.95, 0).subtract(c.fwd.scale(0.35));
        card(p, 1.6f, 3.6f, NEEDLES, 0f, 4f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
        card(p, 1.2f, 2.0f, BLAZE, 0f, 2.6f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
        card(p, 3.4f, 4.2f, GLOW, 0f, 5f, 0.6f, BLUE, 0, 0, true);
        halo(p, 0.8f, 2.4f, 3.5f);
        fan(p, dir(c, 0.2, 0.5, 1), 1.9f, 1.4f, 0.2f, 4.5f, SHARDS);
        fan(p, dir(c, -0.5, 0.9, 0.3), 1.8f, 1.3f, 0.5f, 4.5f, SHARDS_B);
        darts(r, p, dir(c, 0, 0.3, 1), 16, 1.6);
        PhotonFx.blueImpact(p, 0.8f);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.8f);
        SeiranFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.7f, 1.2f);
    }

    /** The heel drives it into the ground. */
    private static void impact(ClientLevel level, Run c, LivingEntity a, RandomSource r) {
        Vec3 h = c.hole, p = h.add(0, 0.3, 0);
        // feathers of blue and violet thrown up all round, white at the root
        for (int i = 0; i < 9; i++) {
            double g = Math.PI * 2 * i / 9 + r.nextDouble() * 0.3;
            fan(h, new Vec3(Math.cos(g) * 0.85, 0.5 + 0.8 * r.nextDouble(), Math.sin(g) * 0.85), 3.4f + 1.4f * r.nextFloat(), 3.0f, 0.1f * (i % 3), 4.2f, i % 2 == 0 ? BURST : BURST_B);
        }
        card(p, 2.0f, 3.4f, BLAZE, 0f, 2.2f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
        card(p, 5f, 7f, GLOW, 0f, 7f, 0.6f, VIOLET, 0, 0, true);
        // the light left in the hole: it goes on shining under the one lying there
        DISCS.add(new Disc(h.add(0, 0.045, 0), X, Z, 2.5f, 7.2f, CRATER, PLAIN, 1f, r.nextFloat() * 6.28f, 0f, now(), 34f));
        ARCS.add(new Arc(h.add(0, 0.12, 0), X, Z, 0.8f, 4.6f, r.nextFloat() * 6.28f, 6.0f, 0.6f, (float) Math.toRadians(16), GUST, WHITE, 0.95f, now() + 2.4f, 9f, false));
        EffectsManager.shakeOnly(h, 1.2f, 6);
        SeiranFx.sound(level, h, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.5f);
        SeiranFx.sound(level, h, SoundEvents.ANVIL_LAND, 0.25f, 0.5f);
        SeiranFx.sound(level, h, SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.3f);
    }

    /** n lumps of the ground thrown up round a point. */
    private static void lumps(Run c, Vec3 p, int n, float s0, float s1, double v0, double v1, double gravity, float life, RandomSource r) {
        lumps(c.ground, p, n, s0, s1, v0, v1, gravity, life, r);
    }

    static void lumps(BlockState ground, Vec3 p, int n, float s0, float s1, double v0, double v1, double gravity, float life, RandomSource r) {
        lumps(ground, p, p.y, n, s0, s1, v0, v1, gravity, life, r);
    }

    /** floor = the height they come to rest at. */
    static void lumps(BlockState ground, Vec3 p, double floor, int n, float s0, float s1, double v0, double v1, double gravity, float life, RandomSource r) {
        if (ground.isAir() || ground.getRenderShape() != RenderShape.MODEL) return;
        for (int i = 0; i < n && LUMPS.size() < 160; i++) {
            double g = Math.PI * 2 * (i + r.nextDouble() * 0.8) / n, out = 0.5 + r.nextDouble() * 1.4, up = v0 + r.nextDouble() * (v1 - v0);
            float size = s0 + r.nextFloat() * (s1 - s0);
            LUMPS.add(new Lump(ground, p.add(Math.cos(g) * out, 0.1, Math.sin(g) * out), new Vec3(Math.cos(g) * up * 0.55, up, Math.sin(g) * up * 0.55), gravity, size,
                    (2 + 9 * r.nextFloat()) * (gravity < 0.01 ? 0.4f : 1f), r, life * (0.75f + 0.25f * r.nextFloat()), floor));
        }
    }

    // ================================================================== lumps, threads of gold
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack ps = event.getPoseStack();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            for (Run c : RUNS.values()) {
                night(buffers, ps.last(), cam, c, c.t + partial);
                circle(buffers, ps.last(), c.origin.subtract(cam), c, c.t + partial);
            }
            if (LUMPS.isEmpty()) return;
            float time = now() + partial;
            for (Lump l : LUMPS) {
                float age = time - l.born, left = l.life - age;
                if (left <= 0) continue;
                Vec3 p = l.old.lerp(l.pos, partial);
                float s = l.size * Math.min(1f, left / 5f);
                ps.pushPose();
                ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
                ps.mulPose(Axis.of(new org.joml.Vector3f((float) l.axis.x, (float) l.axis.y, (float) l.axis.z)).rotationDegrees(l.rot + l.spin * age));
                // slabs rather than cubes
                ps.scale(s, s * 0.55f, s * 0.8f);
                ps.translate(-0.5, -0.5, -0.5);
                mc.getBlockRenderer().renderSingleBlock(l.state, ps, buffers, LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, p.y + 0.5, p.z)), OverlayTexture.NO_OVERLAY);
                ps.popPose();
            }
            buffers.endBatch();
            return;
        }
        for (Run c : RUNS.values()) {
            float t = c.t + partial;
            if (c.target < 0 || t < FACE || t > FIST || !(mc.level.getEntity(c.owner) instanceof LivingEntity a)) continue;
            float on = Mth.clamp((t - FACE) / 4f, 0f, 1f), threads = Mth.clamp((t - EYE - 0.8f) / 2f, 0f, 1f);
            RenderType type = RenderType.entityTranslucentEmissive(GOLD);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 eye = ClientFxJoints.point(a, "Head", new Vec3(0.125 * side, 0.235, -0.268), partial);
                if (eye == null) continue;
                Vec3 e = eye.subtract(cam), view = e.normalize(), right = view.cross(new Vec3(0, 1, 0)).normalize(), up = right.cross(view).normalize();
                VertexConsumer vc = buffers.getBuffer(type);
                PoseStack.Pose pose = ps.last();
                // the pupil alight
                double s = 0.026 * on * (1 + 0.15 * Math.sin(t * 1.7));
                quad(vc, pose, e.subtract(right.scale(s)), e.add(right.scale(s)), up.scale(s), 1f);
                if (threads <= 0) continue;
                // a thread of light off the corner of the eye, up and away, swaying
                Vec3 last = e;
                int n = 18;
                for (int i = 1; i <= n; i++) {
                    float k = i / (float) n;
                    if (k > threads) break;
                    double sway = Math.sin(k * 7 - t * 0.35 + side) * 0.05 * k + 0.10 * k * side;
                    Vec3 q = e.add(up.scale(0.55 * k)).add(right.scale(sway)).subtract(view.scale(0.06 + 0.16 * Math.sin(Math.min(1, k * 1.6) * 1.57)));
                    Vec3 w = q.subtract(last).cross(view).normalize().scale(0.017 * (1 - 0.6 * k));
                    float al = 1 - 0.7f * k;
                    SeiranFx.v(vc, pose.pose(), pose.normal(), last.subtract(w), k, 0f, 1f, 1f, 1f, al);
                    SeiranFx.v(vc, pose.pose(), pose.normal(), last.add(w), k, 1f, 1f, 1f, 1f, al);
                    SeiranFx.v(vc, pose.pose(), pose.normal(), q.add(w), k, 1f, 1f, 1f, 1f, al);
                    SeiranFx.v(vc, pose.pose(), pose.normal(), q.subtract(w), k, 0f, 1f, 1f, 1f, al);
                    last = q;
                }
            }
            buffers.endBatch(type);
        }
    }

    /** 0.70: the dark that closes round the circle while it is open, curtains of light standing in it (the user's picture).
     *  Only for who is inside it, and who has the cinematic camera on. */
    private static void night(MultiBufferSource.BufferSource buffers, PoseStack.Pose pose, Vec3 cam, Run c, float t) {
        float al = mix(STOMP + 1.5f, STOMP + 5.5f, t) * (c.target < 0 ? 1 - mix(MISS_LEN - 7, MISS_LEN, t) : 1 - mix(HIT + 2.6f, HIT + 4.8f, t));
        nightAt(buffers, pose, cam, c.origin, al, t);
    }

    /** 0.80: the same dark round any point (the third ability of the ultimate opens it too). */
    static void nightAt(MultiBufferSource.BufferSource buffers, PoseStack.Pose pose, Vec3 cam, Vec3 origin, float al, float t) {
        if (al < 0.11f || !CombatConfig.get().cinematicCamera || cam.subtract(origin).horizontalDistance() > NIGHT_R - 1 || cam.y > origin.y + NIGHT_H - 1) return;
        Vec3 o = origin.subtract(cam);
        RenderType wall = RenderType.entityTranslucent(NIGHT), floor = RenderType.entityTranslucentEmissive(FLOOR);
        VertexConsumer vc = buffers.getBuffer(wall);
        int n = 48;
        float drift = t * 0.0012f;
        for (int i = 0; i < n; i++) {
            double g0 = Math.PI * 2 * i / n, g1 = Math.PI * 2 * (i + 1) / n;
            Vec3 a = o.add(Math.cos(g0) * NIGHT_R, -0.6, Math.sin(g0) * NIGHT_R), b = o.add(Math.cos(g1) * NIGHT_R, -0.6, Math.sin(g1) * NIGHT_R), up = new Vec3(0, NIGHT_H, 0);
            float u0 = i / (float) n + drift, u1 = (i + 1) / (float) n + drift;
            SeiranFx.v(vc, pose.pose(), pose.normal(), a, u0, 0.995f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b, u1, 0.995f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b.add(up), u1, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), a.add(up), u0, 0.005f, 1f, 1f, 1f, al);
            // the lid
            Vec3 top = o.add(0, NIGHT_H + 3, 0);
            SeiranFx.v(vc, pose.pose(), pose.normal(), a.add(up), 0.5f, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b.add(up), 0.5f, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), top, 0.5f, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), top, 0.5f, 0.005f, 1f, 1f, 1f, al);
        }
        buffers.endBatch(wall);
        Vec3 f = o.add(0, 0.02, 0), dx = new Vec3(NIGHT_R, 0, 0), dz = new Vec3(0, 0, NIGHT_R);
        vc = buffers.getBuffer(floor);
        float fa = al * 0.94f;
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.subtract(dx).subtract(dz), 0f, 0f, 1f, 1f, 1f, fa);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.subtract(dx).add(dz), 0f, 1f, 1f, 1f, 1f, fa);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.add(dx).add(dz), 1f, 1f, 1f, 1f, 1f, fa);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.add(dx).subtract(dz), 1f, 0f, 1f, 1f, 1f, fa);
        buffers.endBatch(floor);
    }

    /** The circle itself: there when the flash has opened it, till the ground under it is broken. */
    private static void circle(MultiBufferSource.BufferSource buffers, PoseStack.Pose pose, Vec3 o, Run c, float t) {
        float al = mix(STOMP + 2.5f, STOMP + 4, t) * (c.target < 0 ? 1 - mix(MISS_LEN - 7, MISS_LEN, t) : 1 - mix(HIT + 2.6f, HIT + 4.8f, t));
        circleAt(buffers, pose, o, c.fwd, al, CIRCLE_SIZE);
    }

    /** 0.80: the crystal on the ground round any point, 'size' across, its arm towards fwd. */
    static void circleAt(MultiBufferSource.BufferSource buffers, PoseStack.Pose pose, Vec3 o, Vec3 fwd, float al, float size) {
        if (al < 0.11f) return;
        RenderType type = RenderType.entityTranslucentEmissive(CIRCLE);
        double h = size / 2;
        Vec3 p = o.add(0, 0.055, 0), x = new Vec3(-fwd.z * h, 0, fwd.x * h), z = new Vec3(fwd.x * h, 0, fwd.z * h);
        VertexConsumer vc = buffers.getBuffer(type);
        SeiranFx.v(vc, pose.pose(), pose.normal(), p.subtract(x).subtract(z), 0f, 1f, 1f, 1f, 1f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), p.subtract(x).add(z), 0f, 0f, 1f, 1f, 1f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), p.add(x).add(z), 1f, 0f, 1f, 1f, 1f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), p.add(x).subtract(z), 1f, 1f, 1f, 1f, 1f, al);
        buffers.endBatch(type);
    }

    /** A bar from a to b, 'half' to each side of it. */
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 half, float alpha) {
        SeiranFx.v(vc, pose.pose(), pose.normal(), a.subtract(half), 0f, 0f, 1f, 1f, 1f, alpha);
        SeiranFx.v(vc, pose.pose(), pose.normal(), b.subtract(half), 1f, 0f, 1f, 1f, 1f, alpha);
        SeiranFx.v(vc, pose.pose(), pose.normal(), b.add(half), 1f, 1f, 1f, 1f, 1f, alpha);
        SeiranFx.v(vc, pose.pose(), pose.normal(), a.add(half), 0f, 1f, 1f, 1f, 1f, alpha);
    }
}
