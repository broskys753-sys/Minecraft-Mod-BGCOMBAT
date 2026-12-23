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
 * and since 0.112 the brush strokes and bursts of the Z (SrPunchFx) for the barrage and the last blow. Textures: tools/srs2gen.py.
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrRushFx {
    private static final ResourceLocation INKRAYS = SeiranFx.tex("sr_inkrays"), BLUR = SeiranFx.tex("sr_rushblur");
    private static final float[] BLUE = {0.10f, 0.35f, 1f}, SMOKE = {0.86f, 0.90f, 0.96f};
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
        double d = miss ? 1.15 : SrRushSystem.plan(c.d0, t)[1];
        // in the first person the bursts are right before his eyes
        float k = a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson() ? 0.6f : 1f;
        SrPunchFx.normal(k, a.getY(), () -> energy(c, a, v, d, t, miss));
        if (miss) {
            if (t >= 4 && t <= 13 && t % 3 != 2) SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_STRONG, 0.75f, 1.0f + 0.25f * r.nextFloat());
            return;
        }
        // the blue fire on the cocked fist, and on both when he lets it go
        if (t >= 2 && t <= THROW) fire(a, true, 1.3f);
        if (t >= RUSH0 && t < RUSH1) beat(level, c, a, d, t, r);
        switch (t) {
            case 1 -> SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.6f);
            case 3 -> SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.45f, 1.7f);
            case THROW -> {
                SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
                SeiranFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_2, 0.5f, 1.4f);
            }
            case 12 -> {
                DustFx.step(level, a, c.fwd.scale(-1), 12);
                ground(level, at(c, a, 0, 0, 0), c.fwd.scale(-1), 14);
            }
            case RUSH1 + 1 -> SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.7f);
            case 41 -> SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.5f, 1.8f);
            case 43 -> {
                SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.5f);
                DustFx.step(level, a, c.fwd.scale(-1), 12);
            }
            case FIN -> finish(level, c, a, d);
            case LAND -> {
                if (v != null) {
                    Vec3 p = v.position();
                    ground(level, p, new Vec3(0, 1, 0), 22);
                    DustFx.burst(level, p.add(0, 0.3, 0), c.fwd, SeiranFx.groundAt(level, p), 8);
                    EffectsManager.shakeOnly(p, 0.5f, 6);
                }
            }
            case 66 -> {
                Vec3 p = at(c, a, 0, 1.1, 0);
                SeiranFx.sound(level, p, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.9f);
                SeiranFx.sound(level, p, SoundEvents.BLAZE_SHOOT, 0.5f, 0.7f);
            }
            default -> {}
        }
        // dust and stones hanging round him
        if (t >= FIN && t <= FIN + 10) {
            if (t % 2 == 1)
                card(at(c, a, r.nextGaussian() * 0.8, 0.3 + r.nextDouble() * 0.5, -0.6 + r.nextGaussian() * 0.7), 0.9f, 2.4f, CLOUD, r.nextFloat(), 11 + r.nextInt(5), 0.45f, SMOKE,
                        r.nextFloat() * 360, 0, false);
            if (t % 3 == 0) ground(level, at(c, a, 0, 0, 0.2), new Vec3(0, 1, 0), 9);
        }
        if (t >= 64 && t <= 71) {
            fire(a, true, 1.5f);
            fire(a, false, 1.5f);
        }
    }

    /** 0.112: the energy of the move in the brush of the Z (the user's request). */
    private static void energy(Run c, LivingEntity a, LivingEntity v, double d, int t, boolean miss) {
        Vec3 up = new Vec3(0, 1, 0);
        // ---- the barrage: strokes straight through, high and low, a burst for every one (the clip: two fists in every three ticks)
        if (miss ? t >= 4 && t <= 13 : t >= RUSH0 && t < RUSH1) {
            if (t % 3 != 2) {
                int i = t % 9;
                double y = new double[]{1.55, 0.60, 1.10, 1.65, 0.45, 1.35, 0.80, 1.45, 1.00}[i], x = t % 3 == 0 ? 0.35 : -0.25;
                SrPunchFx.thrust(at(c, a, x, 0.5 * y + 0.5, -1.2), at(c, a, x * 0.6, y, d + 1.2 + 0.3 * (i % 4)), i % 3 == 0 ? 1.35 : 1.05, 0.2f, 7);
                if (!miss) SrPunchFx.impact(at(c, a, x * 0.6, y, d + 0.4), i % 3 == 0 ? 3.4 : 2.5, c.fwd, 5, 0.9f);
            }
            // now and then one that comes round, from one side and the other
            if (!miss && t % 6 == 1) {
                int s = t % 12 == 1 ? 1 : -1;
                SrPunchFx.swing(at(c, a, 0, 1.05, 0.30), dir(c, 0, 0.12 * s, 1), dir(c, s, 0.22, 0), 1.9, 190, -212, 1.5, 0, 9);
            }
        }
        if (miss) return;
        // ---- the dash in
        if (t == 12) {
            SrPunchFx.thrust(at(c, a, 0.2, 1.25, -1.2), at(c, a, 0, 1.2, Math.max(1.4, d)), 1.5, 0, 9);
            SrPunchFx.thrust(at(c, a, -0.2, 0.6, -1.0), at(c, a, 0, 0.7, Math.max(1.2, d - 0.3)), 1.1, 0.5f, 9);
        }
        // ---- drawn in to the fist for the last one
        if (t == RUSH1 + 1) SrPunchFx.smoke(at(c, a, 0, 1.0, 0), dir(c, 0.2, 0, 1), up, 1.35, 40, 320, 1.6, 0, 9);
        if (t == 40) SrPunchFx.smoke(at(c, a, 0, 0.8, 0), dir(c, 0, 0.1, 1), dir(c, -1, 0, 0), 1.5, 200, 330, 1.3, 0, 8);
        // ---- the last left, past his hip and through the target
        if (t == 43) SrPunchFx.swing(at(c, a, 0, 0.95, 0.5), dir(c, 0.05, 0.16, 1), dir(c, -1, -0.30, 0), 2.7, 195, -222, 2.5, 0.4f, 14);
        if (t == FIN) {
            SrPunchFx.impact(at(c, a, 0, 1.2, d + 0.4), 8.6, c.fwd, 44, 0);
            SrPunchFx.thrust(at(c, a, -0.1, 1.05, -1.4), at(c, a, 0, 1.45, d + 5.0), 2.4, 0.4f, 11);
        }
        if (t == FIN + 2) SrPunchFx.swing(at(c, a, 0, 1.0, 0.6), dir(c, -0.10, -0.26, 1), dir(c, -0.55, 0.60, 0), 2.5, 215, -235, 1.8, 0, 13);
        if (t == FIN + 5 || t == FIN + 9) SrPunchFx.smoke(at(c, a, 0, 1.05, 0.4), dir(c, -0.1, -0.12, 1), dir(c, 0.6, 0.38, 0), 2.1, t == FIN + 5 ? -45 : -20, 230, 1.4, 0, 13);
        // ---- the wake of the one in the air, and where it comes down
        if (t > FIN + 1 && t < LAND - 3 && t % 2 == 0 && v != null) {
            Vec3 p = v.position().add(0, 0.6, 0);
            SrPunchFx.thrust(p.subtract(c.fwd.scale(2.6)), p.add(c.fwd.scale(0.4)), 1.1, 0, 7);
        }
        if (t == LAND && v != null) SrPunchFx.impact(v.position().add(0, 0.5, 0), 4.4, up, 18, 0);
        // ---- he lets it go
        if (t == 66) SrPunchFx.smoke(at(c, a, 0, 0.35, 0), dir(c, 1, 0, 0), dir(c, 0, 0, 1), 1.5, 0, 330, 1.1, 0, 10);
    }

    /** The blue fire on a fist, with its light. */
    private static void fire(LivingEntity a, boolean right, float k) {
        Vec3 p = SeiranFx.limb(a, right ? 1 : 3, 1f);
        if (p == null) return;
        PhotonFx.coldFlame(p, k);
        card(p, 0.55f * k, 0.7f * k, GLOW, 0f, 1.6f, 0.9f, BLUE, 0, 0, true);
    }

    /** What is heard and felt of a tick of the barrage. */
    private static void beat(ClientLevel level, Run c, LivingEntity a, double d, int t, RandomSource r) {
        if (t % 3 == 2) return;
        Vec3 p = at(c, a, 0, 1.1, d);
        SeiranFx.sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.75f, 1.0f + 0.25f * r.nextFloat());
        EffectsManager.shakeOnly(p, 0.3f, 4);
        SeiranFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.4f, 1.3f + 0.3f * r.nextFloat());
        if (t % 6 == 0) {
            SeiranFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.22f, 1.8f);
            ground(level, at(c, a, 0, 0, d), c.fwd, 6);
        }
    }

    /** The last left: the ground blown flat, the air bent. */
    private static void finish(ClientLevel level, Run c, LivingEntity a, double d) {
        Vec3 p = at(c, a, 0.05, 1.2, d - 0.1);
        ground(level, at(c, a, 0, 0, 0.4), new Vec3(0, 1, 0), 40);
        DustFx.burst(level, at(c, a, 0, 0.4, 1.6), c.fwd, SeiranFx.groundAt(level, a.position()), 12);
        blow(level, a, 1.7f, 0.6f, true);
        Distortion.add(p, c.fwd, 1.8f, 6.5f, now(), 16, 1f);
        SeiranFx.sound(level, p, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5f, 1.2f);
        SeiranFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.5f);
    }
}
