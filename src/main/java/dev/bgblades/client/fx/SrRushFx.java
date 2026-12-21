package dev.bgblades.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.SrRushSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrRushSystem.*;

/**
 * Seiran's ability 2 (X, 0.68) on the client, after the user's third reference video: where the two stand (the tables of
 * SrRushSystem, every tick), the two close ups (his face, his fist - for the one who does the move), the blur of the dash,
 * the cloud of flashes and pale bursts of the barrage, and the last blow: a tunnel of torn air with the target shot down
 * it, white ink, stones, violet flecks. Textures: tools/srs2gen.py; the pieces are SrComboFx's.
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrRushFx {
    private static final ResourceLocation FLASH = SeiranFx.tex("sr_flash"), FLASH_B = SeiranFx.tex("sr_flash_b"), PLUME = SeiranFx.tex("sr_plume"),
            PLUME_B = SeiranFx.tex("sr_plume_b"), TUNNEL = SeiranFx.tex("sr_tunnel"), TUNNEL_B = SeiranFx.tex("sr_tunnel_b"), INKRAYS = SeiranFx.tex("sr_inkrays"),
            BLUR = SeiranFx.tex("sr_rushblur"), BLAZE = SeiranFx.tex("sr_blaze"), CORONA = SeiranFx.tex("sr_corona"), WHITEINK = SeiranFx.tex("sr_whiteink"),
            RAY = SeiranFx.tex("sr_ray");
    private static final float[] BLUE = {0.10f, 0.35f, 1f}, TEAL = {0.35f, 0.80f, 0.90f}, SMOKE = {0.86f, 0.90f, 0.96f}, WHITE = {1f, 1f, 1f};
    /** The close ups last this long; then the camera goes back to their side (under the blur). */
    private static final int FILM = 14;

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0, baseY;
        int t;

        Run(int owner, int target, Vec3 origin, Vec3 fwd, double d0, double baseY) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
            this.baseY = baseY;
        }
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();

    private SrRushFx() {}

    static boolean busy(int id) {
        return RUNS.containsKey(id);
    }

    /** The move starts (target -1: nothing in reach). */
    static void start(ClientLevel level, int owner, int target) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Entity v = target < 0 ? null : level.getEntity(target);
        Vec3 fwd = SeiranFx.fwd(a);
        double d0 = 1.2;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        Run run = new Run(owner, target, a.position(), fwd, d0, v == null ? a.getY() : v.getY());
        RUNS.put(owner, run);
        Minecraft mc = Minecraft.getInstance();
        if (v != null && a == mc.player && CombatConfig.get().cinematicCamera) CamLock.film(mc, partial -> closeUp(run, a, partial), FILM);
    }

    static void end(int owner) {
        RUNS.remove(owner);
    }

    // ================================================================== the close ups
    private static float mix(float a, float b, float u) {
        u = Mth.clamp(u, 0f, 1f);
        return a + (b - a) * u * u * (3 - 2 * u);
    }

    /** {where the camera stands, what it looks at}: before his face, closing in as he leans; then his fist, coming. */
    private static Vec3[] closeUp(Run run, LivingEntity a, float partial) {
        float t = run.t + partial;
        Vec3 feet = a.getPosition(partial);
        Vec3 look, from;
        if (t < THROW - 0.7f) {
            float lean = mix(0, 1, t / 2.6f) * 0.35f + 0.65f * mix(0, 1, (t - 2.6f) / 7.2f);
            // (his head as the clip has it)
            double hx = 0.01 + 0.20 * lean * lean, hy = 1.61 - 0.21 * lean, hz = 0.05 + 0.42 * lean;
            float in = mix(0, 1, t / 8.5f);
            look = new Vec3(hx + 0.10 * (1 - in), hy - 0.06 * (1 - in), hz);
            from = new Vec3(hx + 0.55 - 0.33 * in, hy + 0.10 - 0.20 * in, hz + 1.45 - 0.62 * in);
        } else {
            float u = Mth.clamp((t - THROW + 0.7f) / 2.4f, 0f, 1f);
            look = new Vec3(-0.16, 1.0, 0.9);
            // in the line of his arm: the fist is the middle of the picture
            from = new Vec3(-0.42 - 0.04 * u, 0.94, 2.05 - 0.25 * u);
        }
        return new Vec3[]{feet.add(dir(run, from.x, from.y, from.z)), feet.add(dir(run, look.x, look.y, look.z))};
    }

    /** The target is not in the picture while the camera stands where it is. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (!CamLock.filming()) return;
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : RUNS.get(mc.player.getId());
        if (run != null && event.getEntity().getId() == run.target) event.setCanceled(true);
    }

    /** Over the world, under the HUD: the inked rays round the fist, then the blur of the dash. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : RUNS.get(mc.player.getId());
        if (run == null || run.target < 0 || run.t > RUSH0 + 2 || !CombatConfig.get().cinematicCamera) return;
        float t = run.t + event.getPartialTick();
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float rays = Mth.clamp((t - THROW + 0.5f) / 0.4f, 0f, 1f) * Mth.clamp((13.3f - t) / 0.4f, 0f, 1f);
        float blur = Mth.clamp((t - 12.7f) / 0.5f, 0f, 1f) * Mth.clamp((15.4f - t) / 1.2f, 0f, 1f);
        if (rays <= 0.01f && blur <= 0.01f) return;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (rays > 0.01f) {
            // redrawn by hand every tick: turned and a little larger
            int size = (int) (Math.hypot(w, h) * (1.08 + 0.06 * (run.t % 2)));
            g.setColor(1f, 1f, 1f, 0.95f * rays);
            g.pose().pushPose();
            g.pose().translate(w / 2f, h / 2f, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(run.t * 47f));
            g.blit(INKRAYS, -size / 2, -size / 2, 0, 0, size, size, size, size);
            g.pose().popPose();
        }
        if (blur > 0.01f) {
            g.setColor(1f, 1f, 1f, 0.94f * blur);
            int tw = w * 2, off = (int) (t * w * 0.9f) % tw;
            for (int x = -off; x < w; x += tw) g.blit(BLUR, x, 0, 0, 0, tw, h, tw, h);
        }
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
            return;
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
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le && le.isAlive() ? le : null;
            if (!miss) place(mc, run, a, v, t);
            play(mc, mc.level, run, a, v, t, miss);
        }
    }

    /** Every frame: nobody is red while the move beats it. */
    static void unred(ClientLevel level) {
        for (Run c : RUNS.values()) if (c.target >= 0 && c.t < LAND && level.getEntity(c.target) instanceof LivingEntity v) v.hurtTime = 0;
    }

    /** He walks his part of the plan; the target is drawn at its distance from him, up in the air at the end. */
    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (a == mc.player) {
            double along = a.position().subtract(c.origin).dot(c.fwd);
            double[] next = SrRushSystem.plan(c.d0, t + 1);
            double step = Mth.clamp(next[0] - along, -0.5, 1.5);
            if (v != null && step > 0 && t < FIN) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - next[1] + 0.45, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            // while the camera is not the player vanilla no longer sends his position
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || t > LAND + 5) return;
        v.hurtTime = 0;
        double[] now = SrRushSystem.plan(c.d0, t);
        Vec3 to = a.position().add(c.fwd.scale(now[1]));
        double y = t > FIN && t <= LAND && Math.abs(c.baseY + now[2] - v.getY()) < 1.6 ? c.baseY + now[2] : v.getY();
        // down: held there until what the server sends has caught up
        if (t > LAND) y = Math.min(y, c.baseY);
        Vec3 by = new Vec3(to.x - v.getX(), y - v.getY(), to.z - v.getZ());
        if (by.lengthSqr() < (t > LAND ? 4 : 16) && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, y, to.z);
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(dir(c, x, y, z));
    }

    private static Vec3 dir(Run c, double x, double y, double z) {
        return new Vec3(-c.fwd.z * x + c.fwd.x * z, y, c.fwd.x * x + c.fwd.z * z);
    }

    // ================================================================== what is seen
    private static void play(Minecraft mc, ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, boolean miss) {
        RandomSource r = level.random;
        if (miss) {
            if (t >= 4 && t <= 13) volley(level, c, a, 1.15, t, 0.55f, true, r);
            return;
        }
        double d = SrRushSystem.plan(c.d0, t)[1];
        // in the first person the bursts are right before his eyes
        float k = a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson() ? 0.6f : 1f;
        // the blue fire: the cocked fist, both in the barrage, both as he winds up, the right one after the blow
        if (t >= 2 && t <= 56) fire(a, true, t < RUSH0 ? 1.5f : 1.2f);
        if (t >= RUSH0 && t <= 54) fire(a, false, t > RUSH1 && t < FIN ? 1.7f : 1.2f);
        if (t >= RUSH0 && t < RUSH1) volley(level, c, a, d, t, k, false, r);
        switch (t) {
            case 1 -> SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.6f);
            case 3 -> SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.45f, 1.7f);
            case THROW -> {
                SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
                SeiranFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_2, 0.5f, 1.4f);
                card(at(c, a, -0.14, 1.06, 1.0), 1.6f, 2.6f, GLOW, 0f, 4f, 0.8f, BLUE, 0, 0, true);
            }
            case 12 -> {
                // the dash: lines of light from where he stood
                for (int i = 0; i < 6; i++)
                    BOLTS.add(new Bolt(at(c, a, r.nextGaussian() * 0.35, 0.4 + 0.24 * i, -0.8), at(c, a, r.nextGaussian() * 0.2, 0.5 + 0.2 * i, Math.max(1.4, c.d0)), 0.45f,
                            i % 2 == 0 ? RAY : RUSH_B, now() + 0.2f * i, 4f));
                DustFx.step(level, a, c.fwd.scale(-1), 12);
                ground(level, at(c, a, 0, 0, 0), c.fwd.scale(-1), 14);
            }
            case RUSH1 + 1 -> {
                // the cloud comes apart: shreds of light, blue haze drifting off behind the target
                darts(r, at(c, a, 0, 1.3, d), dir(c, 0, 0.4, 1), 26, 2.6);
                for (int i = 0; i < 6; i++) haze(c, a, r, d, 9 + r.nextInt(5));
                SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.7f);
            }
            case 41 -> SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.5f, 1.8f);
            case 43 -> {
                SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.5f);
                DustFx.step(level, a, c.fwd.scale(-1), 12);
                // the fist comes past his hip
                slash(at(c, a, -0.1, 0.95, 0.1), dir(c, 0, 0.06, 1), dir(c, -1, 0, 0), 1.2f * Math.max(k, 0.8f), 175, -170, 0.34f, 60, 0.4f, 4f);
            }
            case FIN -> finish(level, c, a, d, k, r);
            case FIN + 1 -> {
                // white torn up over them
                Vec3 p = at(c, a, 0, 1.2, 1.3);
                for (int i = 0; i < 5; i++) {
                    double g = Math.toRadians(20 + 35 * i + r.nextInt(12));
                    fan(p.add(dir(c, Math.cos(g) * 0.9 * k, Math.sin(g) * 0.9 * k, 0.3)), dir(c, Math.cos(g), Math.sin(g), 0.35), (2.4f + r.nextFloat()) * k,
                            (1.8f + 0.6f * r.nextFloat()) * k, 0.25f * i, 6.5f, WHITEINK);
                }
                tunnel(c, a, k, r);
            }
            case FIN + 3 -> {
                // hoops of white standing round him, one behind the other
                for (int i = 0; i < 4; i++) {
                    float rad = (1.7f + 0.35f * i) * k;
                    ARCS.add(new Arc(at(c, a, 0, 1.15, -0.5 + 0.5 * i), dir(c, 1, 0, 0), dir(c, 0, 1, 0), rad, rad * 1.45f, r.nextFloat() * 6.28f, 3.4f + r.nextFloat() * 1.6f, 0.3f,
                            (float) Math.toRadians(68), GUST, WHITE, 0.9f, now() + 0.5f * i, 7f + i, false));
                }
            }
            case LAND -> {
                if (v != null) {
                    Vec3 p = v.position();
                    halo(p.add(0, 0.5, 0), 0.8f, 3.2f, 5f);
                    halo(p.add(0, 0.4, 0), 0.4f, 2.0f, 4f);
                    ground(level, p, new Vec3(0, 1, 0), 22);
                    DustFx.burst(level, p.add(0, 0.3, 0), c.fwd, SeiranFx.groundAt(level, p), 8);
                    EffectsManager.shakeOnly(p, 0.5f, 6);
                }
            }
            case 66 -> {
                // he lets it go: the aura
                Vec3 p = at(c, a, 0, 1.1, 0);
                card(p, 1.6f, 4.2f, GLOW, 0f, 7f, 0.6f, new float[]{0.1f, 0.6f, 0.9f}, 0, 0, true);
                ARCS.add(new Arc(at(c, a, 0, 0.08, 0), dir(c, 1, 0, 0), dir(c, 0, 0, 1), 0.7f, 2.4f, 0f, 6.28f, 0.3f, (float) Math.toRadians(30), WISP, PLAIN, 0.8f, now(), 8f, false));
                SeiranFx.sound(level, p, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.9f);
                SeiranFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.5f, 0.7f);
            }
            default -> {}
        }
        // before the last blow: wind drawn in to the raised fist, the haze of the barrage still hanging
        if (t > RUSH1 && t < FIN - 2 && t % 2 == 0) wisp(at(c, a, -0.3, 1.5, -0.2), dir(c, 1, 0.2, 0), dir(c, 0, 0.3, 1), 1.1f, r.nextFloat() * 360, 150, 0.45f, 40, 0f, 5f);
        if (t >= RUSH1 && t < FIN && t % 3 == 0) haze(c, a, r, d, 8);
        // dust and stones hanging round him, flecks of blue and violet pouring off the fist that struck
        if (t >= FIN && t <= FIN + 10) {
            if (t % 2 == 1)
                card(at(c, a, r.nextGaussian() * 0.8, 0.3 + r.nextDouble() * 0.5, -0.6 + r.nextGaussian() * 0.7), 0.9f, 2.4f, CLOUD, r.nextFloat(), 11 + r.nextInt(5), 0.45f, SMOKE,
                        r.nextFloat() * 360, 0, false);
            if (t % 3 == 0) ground(level, at(c, a, 0, 0, 0.2), new Vec3(0, 1, 0), 9);
        }
        if (t >= FIN && t <= 62) for (int i = 0; i < (t < 54 ? 14 : 4); i++)
            SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 0.55, 0.6 + r.nextDouble() * 1.5, 0.5 + r.nextGaussian() * 0.8));
        // the target in the air: the wake of it
        if (t > FIN && t < LAND && v != null) {
            Vec3 p = v.position().add(0, 0.5, 0);
            if (t <= FIN + 9) BOLTS.add(new Bolt(p.subtract(c.fwd.scale(2.4)).add(0, r.nextGaussian() * 0.25, 0), p.add(0, r.nextGaussian() * 0.2, 0), 0.5f, t % 2 == 0 ? RUSH : RUSH_B, now(), 4f));
            card(p, 0.8f, 1.8f, CLOUD, 0f, 10f, 0.45f, SMOKE, r.nextFloat() * 360, 0, false);
        }
        if (t >= 64 && t <= 71) {
            fire(a, true, 1.8f);
            fire(a, false, 1.8f);
            for (int i = 0; i < 3; i++) PhotonFx.coldFlame(at(c, a, r.nextGaussian() * 0.3, 0.3 + r.nextDouble() * 1.4, r.nextGaussian() * 0.25), 0.9f);
            for (int i = 0; i < 4; i++) SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 0.5, 0.3 + r.nextDouble() * 1.5, r.nextGaussian() * 0.4));
        }
    }

    /** The blue fire on a fist, with its light. */
    private static void fire(LivingEntity a, boolean right, float k) {
        Vec3 p = SeiranFx.limb(a, right ? 1 : 3, 1f);
        if (p == null) return;
        PhotonFx.coldFlame(p, k);
        card(p, 0.55f * k, 0.7f * k, GLOW, 0f, 1.6f, 0.9f, BLUE, 0, 0, true);
    }

    /** Dust lit blue, behind and round the target. */
    private static void haze(Run c, LivingEntity a, RandomSource r, double d, float life) {
        card(at(c, a, -0.6 + r.nextGaussian() * 0.4, 0.5 + r.nextDouble() * 1.5, d + 0.4 + r.nextGaussian() * 0.6), 1.4f, 2.8f, CLOUD, r.nextFloat(), life, 0.4f, TEAL,
                r.nextFloat() * 360, 0, false);
    }

    /** A tick of the barrage: flashes bursting all over the target and round it, the great pale ones behind them, lines of
     *  white driven through it from his fists. */
    private static void volley(ClientLevel level, Run c, LivingEntity a, double d, int t, float k, boolean air, RandomSource r) {
        for (int i = 0; i < 2; i++) {
            // never on him: from between the two of them to well behind the target, knee to over the head
            Vec3 p = at(c, a, (r.nextDouble() * 2 - 1) * 0.8, 0.25 + r.nextDouble() * 2.2, d - 0.55 + r.nextDouble() * 1.7);
            float s = (0.55f + 0.55f * r.nextFloat()) * k;
            card(p, s * 0.6f, s * 1.25f, r.nextBoolean() ? FLASH : FLASH_B, 0.5f * i, 3.2f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
            if (i == 0) card(p, s * 2.2f, s * 2.8f, GLOW, 0f, 3.5f, 0.5f, BLUE, 0, 0, true);
        }
        if (!air) {
            Vec3 q = at(c, a, -0.35 + (r.nextDouble() * 2 - 1) * 0.6, 0.7 + r.nextDouble() * 1.6, d + 0.15 + r.nextDouble() * 0.9);
            card(q, 1.1f * k, (2.0f + 0.9f * r.nextFloat()) * k, r.nextBoolean() ? PLUME : PLUME_B, 0f, 4.6f, 0.95f, PLAIN, r.nextFloat() * 360, 0, false);
            if (t % 4 == 0) card(q, 1.4f * k, 2.6f * k, CORONA, 0.6f, 3.6f, 0.9f, PLAIN, r.nextFloat() * 360, 0, false);
            // 0.75: a crescent of fire after every few fists, now from one side, now from the other
            if (t % 4 == 1) slash(at(c, a, 0, 1.15, d * 0.55), dir(c, 0, r.nextGaussian() * 0.25, 1), dir(c, t % 8 == 1 ? 1 : -1, r.nextGaussian() * 0.4, 0), 1.15f * k, 190, -200, 0.5f, 45, 0f, 3.2f);
            if (t % 5 == 0) halo(q, 1.2f * k, 2.6f * k, 3f);
            if (t % 3 == 0) haze(c, a, r, d, 8);
        }
        // the sheaf of lines along the arm
        double x = t % 2 == 0 ? 0.25 : -0.25, y = 0.95 + r.nextDouble() * 0.6;
        BOLTS.add(new Bolt(at(c, a, x, y, 0.3), at(c, a, x * 0.3, y + r.nextGaussian() * 0.15, d + 0.5), 0.5f, GUST, now() + 0.2f, 2.8f));
        BOLTS.add(new Bolt(at(c, a, -x, y * 0.9 + 0.2, 0.2), at(c, a, -x * 0.4, y * 0.9 + 0.2, d + 0.9), 0.42f, t % 3 == 0 ? RAY : RUSH, now() + 0.5f, 2.6f));
        darts(r, at(c, a, 0, 1.2, d), dir(c, 0, 0.3, 1), 3, 2.2);
        if (t % 3 == 2) return; // (the clip: two fists in every three ticks)
        Vec3 p = at(c, a, 0, 1.1, d);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.75f, 1.0f + 0.25f * r.nextFloat());
        if (air) return;
        EffectsManager.shakeOnly(p, 0.3f, 4);
        SeiranFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.4f, 1.3f + 0.3f * r.nextFloat());
        if (t % 6 == 0) {
            SeiranFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.22f, 1.8f);
            ground(level, at(c, a, 0, 0, d), c.fwd, 6);
        }
    }

    /** The last left: the air bursts, cyan over the target, rays of white everywhere, the ground blown flat. */
    private static void finish(ClientLevel level, Run c, LivingEntity a, double d, float k, RandomSource r) {
        Vec3 p = at(c, a, 0.05, 1.2, d - 0.1);
        card(p, 5.5f * k, 7f * k, GLOW, 0f, 7f, 0.55f, BLUE, 0, 0, true);
        card(p, 2.2f * k, 5.0f * k, NEEDLES, 0.1f, 2.6f, 0.95f, PLAIN, r.nextFloat() * 360, 0, false);
        card(p, 1.8f * k, 3.0f * k, BLAZE, 0.1f, 2.2f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
        card(p, 2.6f * k, 4.2f * k, PLUME, 1.2f, 4.5f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
        halo(p, 1.4f * k, 4.4f * k, 4f);
        fan(p, dir(c, 0, 1, 0.5), 2.6f * k, 2.2f * k, 0.2f, 5f, SHARDS);
        fan(p, dir(c, 0.1, 0.4, 1), 2.8f * k, 2.0f * k, 0.5f, 5f, SHARDS_B);
        // long thin rays, up and to the sides
        for (int i = 0; i < 12; i++) {
            double g = Math.toRadians(-10 + 200.0 * i / 11 + r.nextInt(8));
            Vec3 o = dir(c, Math.cos(g), Math.sin(g), 0.25 + r.nextDouble() * 0.4).normalize();
            BOLTS.add(new Bolt(p.add(o.scale(0.9 * k)), p.add(o.scale((3.4 + r.nextDouble() * 1.8) * k)), 0.22f, GUST, now() + 0.15f * (i % 3), 4.5f));
        }
        for (int i = 0; i < 5; i++)
            BOLTS.add(new Bolt(at(c, a, r.nextGaussian() * 0.6, 0.15 + 0.4 * i, 0.4), at(c, a, r.nextGaussian() * 0.9, 0.15 + 0.45 * i, 5.5), 0.5f, i % 2 == 0 ? GUST : RAY, now() + 0.2f * i, 5f));
        ink(at(c, a, -0.8, 1.4, d + 1.0), 3.0f * k, 4.5f);
        darts(r, p, dir(c, 0, 0.35, 1), 34, 2.0);
        ground(level, at(c, a, 0, 0, 0.4), new Vec3(0, 1, 0), 46);
        DustFx.burst(level, at(c, a, 0, 0.4, 1.6), c.fwd, SeiranFx.groundAt(level, a.position()), 14);
        blow(level, a, 1.7f, 0.6f, true);
        Distortion.add(p, c.fwd, 1.8f, 6.5f, now(), 16, 1f);
        SeiranFx.sound(level, p, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5f, 1.2f);
        SeiranFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.5f);
    }

    /** The air bored through: rings of it one after the other down the line of the blow, turning, opening, dark inside. */
    private static void tunnel(Run c, LivingEntity a, float k, RandomSource r) {
        Vec3 x = dir(c, 1, 0, 0), y = new Vec3(0, 1, 0);
        for (int i = 0; i < 9; i++) {
            float s = (2.3f + 0.28f * i) * k;
            DISCS.add(new Disc(at(c, a, 0.05, 1.25 + 0.03 * i, 0.9 + 0.62 * i), x, y, s, s * 1.75f, i % 2 == 0 ? TUNNEL : TUNNEL_B, i % 3 == 2 ? new float[]{0.62f, 0.95f, 1f} : PLAIN, 0.95f,
                    r.nextFloat() * 6.28f, 0.22f - 0.012f * i, now() + 0.28f * i, 9.5f + 0.4f * i));
        }
        for (int i = 0; i < 7; i++)
            card(at(c, a, -0.5 + r.nextGaussian() * 0.7, 0.6 + r.nextDouble() * 1.4, 2.2 + 0.7 * i), 1.8f, 4.0f, CLOUD, 0.3f * i, 11 + r.nextInt(5), 0.42f, SMOKE, r.nextFloat() * 360, 0, false);
    }
}
