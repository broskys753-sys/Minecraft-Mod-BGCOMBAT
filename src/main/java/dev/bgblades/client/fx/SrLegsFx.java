package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.SrLegsSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrLegsSystem.BURST;
import static dev.bgblades.combat.SrLegsSystem.HIT;
import static dev.bgblades.combat.SrLegsSystem.KICKS;
import static dev.bgblades.combat.SrLegsSystem.LAND;
import static dev.bgblades.combat.SrLegsSystem.LEN;
import static dev.bgblades.combat.SrLegsSystem.MISS_LEN;

/**
 * 0.78: the second ability of Seiran's ultimate on the client (SrLegsSystem), after the user's "Video Project 18": the aura
 * that bursts round him, the cloud of blue fire of the nine kicks with the grey wind round it, the heel driven up behind
 * him (the beam across the picture, black ink, spikes of dust, the second burst beyond the target), the blue rings and the
 * veils that climb after it. Everything is in the world; the one who does it sees it from his right, as in the video.
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrLegsFx {
    private static final ResourceLocation RAY = SeiranFx.tex("sr_ray"), WHITEINK = SeiranFx.tex("sr_whiteink"), CRATER = SeiranFx.tex("sr_crater"), CORONA = SeiranFx.tex("sr_corona"), BLAZE = SeiranFx.tex("sr_blaze");
    private static final float[] BLUE = {0.10f, 0.35f, 1f}, DEEP = {0.16f, 0.30f, 1f}, WHITE = {1f, 1f, 1f}, DUSTY = {0.62f, 0.55f, 0.50f};
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    /** Where each of the nine lands (height; the video's). */
    private static final double[] HIGH = {1.05, 1.60, 0.90, 1.20, 0.45, 1.50, 0.80, 0.50, 0.65};

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0;
        final BlockState ground;
        double baseY;
        int t;

        Run(int owner, int target, Vec3 origin, Vec3 fwd, double d0, BlockState ground) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
            this.ground = ground;
        }

        Vec3 dir(double x, double y, double z) {
            return new Vec3(-fwd.z * x + fwd.x * z, y, fwd.x * x + fwd.z * z);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private SrLegsFx() {}

    // ================================================================== who, where
    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    public static boolean playing(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run != null && run.target >= 0;
    }

    static void start(ClientLevel level, int owner, int target) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Entity v = target < 0 ? null : level.getEntity(target);
        Vec3 fwd = SeiranFx.fwd(a);
        double d0 = 1.2;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        Run run = new Run(owner, target, a.position(), fwd, d0, SeiranFx.groundAt(level, a.position()));
        run.baseY = v != null ? v.getY() : a.getY();
        ALL.put(owner, run);
        if (target >= 0 && a == mc.player && CombatConfig.get().cinematicCamera)
            CamLock.film(mc, partial -> {
                float t = run.t + partial;
                Vec3 b = a.getPosition(partial);
                Vec3[] s = shot(t);
                Vec3 look = b.add(run.dir(s[1].x, s[1].y, s[1].z));
                return new Vec3[]{clear(mc, b.add(0, 1.2, 0), b.add(run.dir(s[0].x, s[0].y, s[0].z))), look};
            }, LEN);
    }

    static void end(int owner) {
        Run run = ALL.remove(owner);
        Minecraft mc = Minecraft.getInstance();
        if (run == null || mc.player == null || mc.player.getId() != owner) return;
        mc.player.setMaxUpStep(0.6f);
        if (run.target >= 0) CamLock.stop(mc);
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (c.target >= 0 && level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    private static Vec3 clear(Minecraft mc, Vec3 from, Vec3 at) {
        if (mc.level == null || mc.player == null) return at;
        HitResult hit = mc.level.clip(new ClipContext(from, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return at;
        Vec3 d = at.subtract(from);
        double l = d.length(), k = hit.getLocation().subtract(from).length() - 0.25;
        return from.add(d.scale(Math.max(0.15, k / l)));
    }

    // ================================================================== the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static Vec3 shake(float t, float from, float k, float fade) {
        if (t < from || t > from + 14) return Vec3.ZERO;
        double q = k * Math.exp(-(t - from) * fade);
        return new Vec3(0, q * Math.sin(t * 12.7 + 1), q * Math.sin(t * 9.1));
    }

    /** {where the camera stands, what it looks at}: from behind his right shoulder round to his right, and it stays there. */
    private static Vec3[] shot(float t) {
        double g = Math.toRadians(Mth.lerp(mix(0, 4.5f, t), 42, 99)), r = 4.5 + 0.9 * mix(HIT - 2, 36, t);
        double rise = 0.55 * mix(31, 38, t) * (1 - mix(43, LAND, t)), along = 0.65 + 0.45 * mix(32, 48, t);
        Vec3 by = shake(t, 1, 0.05f, 0.4f).add(shake(t, HIT, 0.22f, 0.30f)).add(shake(t, LAND, 0.05f, 0.5f));
        for (int b : KICKS) by = by.add(shake(t, b, 0.035f, 0.7f));
        return new Vec3[]{new Vec3(r * Math.sin(g), 1.75 + 0.5 * rise, along - r * Math.cos(g)).add(by), new Vec3(0, 1.10 + rise, along).add(by)};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        if (run != null && run.target >= 0 && CamLock.filming() && event.usedConfiguredFov()) event.setFOV(54);
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            return;
        }
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            boolean miss = run.target < 0;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN) + 4) {
                it.remove();
                if (mc.player != null && mc.player.getId() == run.owner) {
                    mc.player.setMaxUpStep(0.6f);
                    if (!miss) CamLock.stop(mc);
                }
                continue;
            }
            SeiranFx.heat(run.owner);
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (!miss) place(mc, run, a, v, t);
            SrPunchFx.brush(() -> play(mc.level, run, a, v, t, miss));
            SrFlame.hot = false;
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        double along = a.position().subtract(c.origin).dot(c.fwd);
        if (a == mc.player) {
            a.setMaxUpStep(1.05f);
            double[] next = SrLegsSystem.plan(c.d0, t + 1);
            double step = Mth.clamp(next[0] - along, -0.5, 1.2);
            // the target held back by a wall: he does not walk into it
            if (v != null && step > 0 && t < HIT) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - next[1] + 0.45, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > LAND) return;
        v.hurtTime = 0;
        double[] now = SrLegsSystem.plan(c.d0, t);
        if (now[2] < 0.01) c.baseY = v.getY();
        Vec3 to = a.position().add(c.fwd.scale(now[1]));
        double y = now[2] < 0.01 ? v.getY() : c.baseY + now[2];
        Vec3 by = new Vec3(to.x - v.getX(), y - v.getY(), to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, y, to.z);
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(c.dir(x, y, z));
    }

    /** A crescent of grey wind standing in the plane of the two of them. */
    private static void gust(Run c, LivingEntity a, double z, double y, float r0, float r1, float a0, float sweep, float width, float alpha, float delay, float life) {
        ARCS.add(new Arc(at(c, a, 0.15, y, z), c.dir(0, 0, 1), UP, r0, r1, (float) Math.toRadians(a0), (float) Math.toRadians(sweep), width, 0.15f, GUST, GREY, alpha, now() + delay, life, false));
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, boolean miss) {
        RandomSource r = level.random;
        double d = miss ? 1.25 : SrLegsSystem.plan(c.d0, t)[1];
        if (t == BURST) aura(level, c, a, r);
        if (t > BURST && t < KICKS[0]) {
            // what is left of it, torn off round him; the fire on the foot that comes up
            for (int i = 0; i < 3; i++)
                SrFlame.tuft(at(c, a, r.nextGaussian() * 0.7, 0.3 + r.nextDouble() * 1.8, r.nextGaussian() * 0.8), c.dir(r.nextGaussian() * 0.04, 0.05, r.nextGaussian() * 0.05), 0.45f, 0, 6, r);
            card(at(c, a, 0, 1.0, 0), 1.8f, 2.4f, GLOW, 0f, 3f, 0.45f - 0.07f * t, RED, 0, 0, true);
        }
        if (t == KICKS[0] - 2) {
            slash(at(c, a, 0.1, 0.95, 0.2), c.dir(0, 0, 1), UP, 1.05f, -150, 235, 0.8f, 18, 0f, 4.5f);
            SeiranFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_1, 0.8f, 1.3f);
        }
        for (int i = 0; i < KICKS.length && (!miss || i < 4); i++) {
            if (t == KICKS[i] - 1) SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.0f + 0.4f * r.nextFloat());
            if (t == KICKS[i]) kick(level, c, a, d, i, miss, r);
        }
        if (miss) return;
        if (t > KICKS[8] && t < 24) {
            // the air after them, violet threads, grit
            if (t % 2 == 0) gust(c, a, 0.7, 0.9, 1.3f, 1.6f + 0.1f * (t - 18), 30 + 8 * t, 110, 0.35f, 0.55f, 0f, 6f);
            for (int i = 0; i < 2; i++) SrFlame.tuft(at(c, a, r.nextGaussian() * 0.4, 0.2 + r.nextDouble() * 1.3, d + r.nextGaussian() * 0.5), new Vec3(0, 0.03, 0), 0.35f, 0, 7, r);
        }
        if (t >= 25 && t < HIT) {
            // he draws it all in under him
            Vec3 o = at(c, a, 0, 0.6, 0);
            for (int i = 0; i < 3; i++) {
                Vec3 from = o.add(SeiranFx.sph(r, 1.5 + r.nextDouble()));
                BOLTS.add(new Bolt(from, o.add(from.subtract(o).scale(0.25)), 0.14f, RAY, now(), 4f));
            }
            card(o, 1.0f + 0.35f * (t - 25), 1.4f, GLOW, 0f, 2f, 0.35f + 0.12f * (t - 25), BLUE, 0, 0, true);
            if (t == 26) SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_CHARGE, 0.7f, 1.8f);
        }
        if (t == HIT) heel(level, c, a, d, r);
        if (t == HIT + 2) beyond(level, c, a, d, r);
        if (t > HIT && t < 48) after(level, c, a, v, t, r);
        if (t == 47) {
            DustFx.step(level, a, c.fwd.scale(-1), 8);
            SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_STRONG, 0.5f, 0.6f);
        }
        if (t == LAND && v != null) {
            BlockState under = SeiranFx.groundAt(level, v.position());
            for (int i = 0; i < 8; i++) {
                double w = Math.PI * 2 * i / 8;
                DustFx.burst(level, v.position().add(Math.cos(w) * 0.6, 0.1, Math.sin(w) * 0.6), new Vec3(Math.cos(w), 0.3, Math.sin(w)), under, 2);
            }
            EffectsManager.shakeOnly(v.position(), 0.6f, 6);
            SeiranFx.sound(level, v.position(), SoundEvents.PLAYER_BIG_FALL, 1.0f, 0.7f);
            SeiranFx.sound(level, v.position(), SoundEvents.GENERIC_EXPLODE, 0.3f, 1.4f);
        }
    }

    /** It bursts round him: black blots, a crown of fire behind his back, needles. */
    private static void aura(ClientLevel level, Run c, LivingEntity a, RandomSource r) {
        Vec3 o = at(c, a, -0.35, 0.95, 0);
        for (int i = 0; i < 4; i++) ink(o.add(c.dir(-0.2, r.nextGaussian() * 0.35, r.nextGaussian() * 0.45)), 1.5f + 0.4f * r.nextFloat(), 5f);
        card(o, 2.0f, 3.2f, CORONA, 0f, 7f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
        card(o, 1.2f, 2.0f, BLAZE, 0f, 4.5f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
        card(o, 3.2f, 4.6f, GLOW, 0f, 7f, 0.8f, BLUE, 0, 0, true);
        for (int i = 0; i < 11; i++) {
            double g = Math.PI * (0.02 + 0.096 * i);
            fan(at(c, a, -0.3, 0.75, 0), c.dir(-0.25, Math.sin(g), Math.cos(g)), 1.5f + 0.7f * r.nextFloat(), 0.8f, 0.1f * (i % 3), 5.5f, i % 2 == 0 ? SHARDS : SHARDS_B);
        }
        SrFlame.tufts(r, o, UP, 12, 0.9f);
        darts(r, o, UP, 16, 2.2);
        for (int i = 0; i < 2; i++) SrAirFx.piece(SrFlame.HOOP, at(c, a, 0, 0.06 + 0.05 * i, 0), UP, 1.0f, 3.6f + i, r, i, 8, 1f, -1);
        ground(level, a.position(), UP, 14);
        Distortion.add(o, UP, 0.8f, 3.6f, now(), 9, 0.6f);
        blow(level, a, 0.7f, 1.3f, false);
        SeiranFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.9f, 0.7f);
        SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_CHARGE, 0.4f, 2.0f);
    }

    /** One of the nine: the star where it lands, the lumps of fire it drags behind the target, the white of the leg, the wind. */
    private static void kick(ClientLevel level, Run c, LivingEntity a, double d, int i, boolean miss, RandomSource r) {
        double h = HIGH[i];
        Vec3 hip = at(c, a, -0.05, 0.85, 0.2), p = at(c, a, -0.25, h, d - 0.05), f = p.subtract(hip).normalize();
        float k = miss ? 0.45f : 0.46f + 0.06f * (i % 3);
        if (!miss) SrM1Fx.burst(level, p, k, r);
        else card(p, 0.8f, 1.5f, BLAZE, 0f, 4f, 1f, PLAIN, 40 * i, 0, false);
        // the leg seen three times over
        for (int q = 0; q < 2; q++) {
            double y = HIGH[(i + 3 + 4 * q) % 9];
            BOLTS.add(new Bolt(hip, at(c, a, 0.1 * q, y, d - 0.35), 0.42f, q == 0 ? RUSH : RUSH_B, now() + 0.2f * q, 2.6f));
        }
        // great strokes of fire round the target: over it, beyond it, at its feet
        for (int q = 0; q < 3; q++) {
            double w = Math.toRadians(-60 + 75 * ((i * 2 + q * 1.3) % 3) + r.nextGaussian() * 14);
            Vec3 o = at(c, a, -0.3 + r.nextGaussian() * 0.15, 1.0 + 0.75 * Math.sin(w), d + 0.35 + 0.55 * Math.cos(w));
            fan(o, c.dir(r.nextGaussian() * 0.15, 0.45 * Math.sin(w) + 0.12, 1), 1.5f + 0.7f * r.nextFloat(), 1.15f, 0.15f * q, 5f, q % 2 == 0 ? SHARDS : SHARDS_B);
        }
        if (i % 2 == 0) slash(at(c, a, 0.1, 0.95, 0.35), c.dir(0, 0, 1), c.dir(0.12, 1, 0), 1.35f, h > 1 ? -95 : 100, h > 1 ? 165 : -185, 0.7f, 10, 0.1f, 4.2f);
        // the grey wind that goes round the two of them
        gust(c, a, 0.6, 1.0, 1.7f, 2.1f + 0.15f * (i % 3), (i * 97) % 360, 120, 0.40f, 0.8f, 0.3f, 6f);
        if (i % 3 == 1) gust(c, a, 0.6, 1.1, 2.1f, 2.6f, (i * 97 + 170) % 360, 90, 0.32f, 0.6f, 0.8f, 7f);
        darts(r, p, f, 9, 1.4);
        // splinters of the floor, dust at his foot
        if (!c.ground.isAir()) {
            var grit = new BlockParticleOption(ParticleTypes.BLOCK, c.ground);
            for (int q = 0; q < 6; q++) {
                Vec3 g = at(c, a, r.nextGaussian() * 0.7, 0.1, 0.6 + r.nextGaussian() * 0.9);
                level.addParticle(grit, g.x, g.y, g.z, r.nextGaussian() * 0.1, 0.25 + r.nextDouble() * 0.3, r.nextGaussian() * 0.1);
            }
        }
        for (int q = 0; q < 3; q++) SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 0.8, 0.3 + r.nextDouble() * 1.8, 0.6 + r.nextGaussian() * 1.1));
        if (miss) return;
        if (i % 3 == 0) PhotonFx.blueImpact(p, 0.45f);
        blow(level, a, i == 8 ? 0.7f : 0.42f, 1.15f + 0.03f * i + 0.1f * r.nextFloat(), i == 8);
    }

    /** 29: the heel goes up through it. */
    private static void heel(ClientLevel level, Run c, LivingEntity a, double d, RandomSource r) {
        Vec3 p = at(c, a, -0.3, 1.5, d + 0.05), g = at(c, a, 0, 0, 0.2);
        SrM1Fx.burst(level, p, 1.05f, r);
        for (int i = 0; i < 5; i++) ink(p.add(c.dir(-0.3, r.nextGaussian() * 0.7, 0.35 + r.nextGaussian() * 0.6)), 2.0f + r.nextFloat(), 5.5f);
        // the beam that comes across the picture from behind him
        for (int i = 0; i < 5; i++) {
            double y = 0.95 + 0.11 * i;
            BOLTS.add(new Bolt(at(c, a, 0.05 * (i - 2), y - 0.25, -6.5), p.add(0, 0.05 * (i - 2), 0), 0.55f + 0.15f * (i % 2), i % 2 == 0 ? RUSH : RUSH_B, now() + 0.1f * i, 7f));
        }
        BOLTS.add(new Bolt(at(c, a, 0, 0.95, -7), p, 0.45f, RAY, now(), 7f));
        for (int i = 0; i < 12; i++) {
            double w = Math.PI * 2 * i / 12 + r.nextDouble() * 0.3;
            fan(p, c.dir(r.nextGaussian() * 0.3, Math.sin(w) + 0.25, Math.cos(w)), 1.6f + 0.9f * r.nextFloat(), 0.9f, 0.12f * (i % 3), 5f, i % 3 == 0 ? WHITEINK : i % 2 == 0 ? SHARDS : SHARDS_B);
        }
        // up the line of the leg
        for (int i = 0; i < 4; i++)
            fan(at(c, a, -0.35 + 0.1 * (i - 1.5), 1.2, 0.5), c.dir(0.08 * (i - 1.5), 1, 0.35 + 0.1 * i), 2.6f + 0.5f * i, 1.1f, 0.2f * i, 7f, i % 2 == 0 ? SHARDS : SHARDS_B);
        halo(p, 1.4f, 4.6f, 7f);
        gust(c, a, d - 0.1, 1.2, 1.5f, 2.6f, 200, 300, 0.4f, 0.95f, 0f, 7f);
        darts(r, p, UP, 34, 2.2);
        spikes(level, c, a, r);
        DISCS.add(new Disc(g.add(0, 0.05, 0), X, Z, 2.0f, 4.6f, CRATER, PLAIN, 1f, r.nextFloat() * 6.28f, 0f, now(), 34f));
        EffectsManager.groundFractureDark(level, g, 1.8, false);
        SrCompassFx.lumps(c.ground, g, 10, 0.08f, 0.20f, 0.22, 0.46, 0.035, 34, r);
        PhotonFx.blueImpact(p, 1.5f);
        Distortion.add(p, c.fwd, 1.4f, 6.5f, now(), 14, 1f);
        blow(level, a, 1.8f, 0.55f, true);
        SeiranFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.3f);
        SeiranFx.sound(level, p, SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.9f, 0.9f);
        SeiranFx.sound(level, p, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6f, 1.0f);
    }

    /** Tall splinters of dust out of the ground behind him. */
    private static void spikes(ClientLevel level, Run c, LivingEntity a, RandomSource r) {
        for (int i = 0; i < 9; i++) {
            Vec3 g = at(c, a, -1.1 + r.nextGaussian() * 0.2, 0.1, -0.9 + 0.2 * i + r.nextGaussian() * 0.1);
            DustFx.burst(level, g, c.dir(-0.3, 0.7, -0.35 + 0.08 * i), c.ground, 1);
            CARDS.add(new Card(g.add(0, 0.5, 0), null, 0.5f, 1.7f, 0f, CLOUD, DUSTY, 0.5f, r.nextFloat() * 6.28f, now() + 0.1f * i, 15f + r.nextInt(7), false));
        }
    }

    /** 31: it goes off a second time on the far side of the target. */
    private static void beyond(ClientLevel level, Run c, LivingEntity a, double d, RandomSource r) {
        Vec3 p = at(c, a, 0, 1.35, d + 0.75);
        SrM1Fx.burst(level, p, 0.72f, r);
        for (int i = 0; i < 7; i++)
            fan(p, c.dir(r.nextGaussian() * 0.4, r.nextGaussian() * 0.8 + 0.3, 1), 1.7f + 0.6f * r.nextFloat(), 0.9f, 0.1f * i, 5f, i % 2 == 0 ? SHARDS : SHARDS_B);
        darts(r, p, c.dir(0, 0.3, 1), 20, 1.6);
        // the ring of fire that runs out, standing across the picture: two thin lines of light
        for (int i = 0; i < 3; i++)
            ARCS.add(new Arc(at(c, a, 0.1, 1.1, 0.7), c.dir(0, 0, 1), UP, 1.9f + 0.4f * i, 3.6f + 0.7f * i, (float) Math.toRadians(-40 - 12 * i), (float) Math.toRadians(235), 0.28f, 0.1f, WISP, PLAIN, 1f, now() + 0.8f * i, 17f + 2 * i, false));
        EffectsManager.shakeOnly(p, 0.8f, 6);
        SeiranFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.3f);
    }

    /** The veils that climb round the leg after the target, the white wind along the ground, the dust; then it thins out. */
    private static void after(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, RandomSource r) {
        float k = 1 - Mth.clamp((t - 34) / 14f, 0f, 1f);
        Vec3 o = at(c, a, -0.35, 1.25, 0.45);
        if (t >= 31 && t < 42) {
            float up = (t - 31) / 11f;
            // a whirl of blue that opens as it goes up
            for (int i = 0; i < 2; i++) {
                double lean = 0.35 * r.nextGaussian();
                ARCS.add(new Arc(o.add(0, 0.3 + 1.5 * up * r.nextDouble(), 0), c.dir(1, lean, 0), c.dir(0, 0.25, 1), 0.5f + 0.7f * up, 1.0f + 1.1f * up, r.nextFloat() * 6.28f, 3.6f, 0.7f, 0.5f, i == 0 ? SLASH : WISP, PLAIN, 0.85f * (0.4f + 0.6f * k), now(), 7f, false));
            }
            if (t % 2 == 0) {
                fan(o.add(c.dir(-0.3 + r.nextGaussian() * 0.15, 0, r.nextGaussian() * 0.3)), c.dir(r.nextGaussian() * 0.3, 1, 0.1 + r.nextGaussian() * 0.4), 2.0f + 1.0f * up, 1.3f, 0f, 8f, t % 4 == 0 ? SHARDS : SHARDS_B);
                PhotonFx.lightCurtain(at(c, a, 0, 0, 0.3), 0.9f + 0.6f * up, 0.6f);
            }
        }
        if (t >= 32 && t <= 40 && t % 2 == 0) {
            // white wind running out low over the ground
            ARCS.add(new Arc(at(c, a, 0, 0.15 + 0.1 * r.nextDouble(), 0.4), X, Z, 1.2f, 3.0f + 0.12f * (t - 32), r.nextFloat() * 6.28f, 3.6f, 0.55f, 0.75f, GUST, WHITE, 0.8f, now(), 9f, false));
            card(at(c, a, r.nextGaussian() * 0.3 - 1.0, 0.35, 0.4 + r.nextGaussian() * 1.2), 1.0f, 2.6f, CLOUD, 0f, 18 + r.nextInt(8), 0.35f, DUSTY, r.nextFloat() * 360, 0, false);
        }
        if (k > 0) {
            for (int i = 0; i < (t < 40 ? 2 : 1); i++)
                SrFlame.tuft(at(c, a, -0.6 + r.nextGaussian() * 0.35, 1.0 + r.nextDouble() * 1.8, 0.4 + r.nextGaussian() * 0.9), new Vec3(0, 0.06, 0), 0.3f + 0.3f * k, 0, 8, r);
            PhotonFx.blueEmbers(at(c, a, r.nextGaussian() * 0.8, 0.4 + r.nextDouble() * 1.8, 0.3 + r.nextGaussian()), 0.7f * k + 0.1f);
            card(o.add(0, 0.6, 0), 2.4f, 3.0f, GLOW, 0f, 3f, 0.40f * k, DEEP, 0, 0, true);
        }
        for (int i = 0; i < 2; i++) SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 1.5, r.nextDouble() * 2.4, 0.5 + r.nextGaussian() * 1.6));
        if (v != null && t > 32 && t < LAND - 5 && t % 2 == 0) SrFlame.tuft(v.position().add(0, 0.9, 0), new Vec3(0, -0.02, 0), 0.4f, 0, 6, r);
    }
}
