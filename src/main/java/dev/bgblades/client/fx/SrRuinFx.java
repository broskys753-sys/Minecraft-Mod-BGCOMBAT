package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.SrRuinSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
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
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrRuinSystem.BACK;
import static dev.bgblades.combat.SrRuinSystem.BLAST;
import static dev.bgblades.combat.SrRuinSystem.BLOWS;
import static dev.bgblades.combat.SrRuinSystem.EYE;
import static dev.bgblades.combat.SrRuinSystem.FACE;
import static dev.bgblades.combat.SrRuinSystem.HIT;
import static dev.bgblades.combat.SrRuinSystem.INK;
import static dev.bgblades.combat.SrRuinSystem.LAND;
import static dev.bgblades.combat.SrRuinSystem.LEN;
import static dev.bgblades.combat.SrRuinSystem.MISS_LEN;
import static dev.bgblades.combat.SrRuinSystem.NEGATIVE;
import static dev.bgblades.combat.SrRuinSystem.NIGHT;
import static dev.bgblades.combat.SrRuinSystem.NOVA;
import static dev.bgblades.combat.SrRuinSystem.PART;
import static dev.bgblades.combat.SrRuinSystem.SPHERE;
import static dev.bgblades.combat.SrRuinSystem.WHITE;
import static dev.bgblades.combat.SrRuinSystem.WIDE;

/**
 * 0.77: the first ability of Seiran's ultimate on the client (SrRuinSystem). The series of twelve is drawn by SrDragonFx; from
 * SPHERE on the one who does it sees a film after the user's "Video Project 17", with the backgrounds of the video (shader
 * core/sr_ruin) behind the two of them: the violet room and the sphere between his hands, the threads of light, his face,
 * his eye, the ink, the two fists in the storm of magenta and white, the spiral, the star, the dome, the column, and the
 * broken ground with the light still hanging over it. The others (or with cinematicCamera off) see the same move in the
 * world: the sphere, the fists alight, the blast.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrRuinFx {
    /** The cuts of the film. */
    private static final float FROM = SPHERE - 0.4f, OPEN = WIDE - 0.8f, FISTS = HIT - 0.4f, STAR_ = 133.3f, CRACK = 135.7f, NEG = NEGATIVE + 0.2f, DARK = NEGATIVE + 1, DOME = BLAST + 0.3f, COLUMN = 144.6f;
    private static final int P_ROOM = 0, P_VORTEX = 1, P_THREADS = 2, P_BALL = 3, P_EYE = 4, P_SLASH = 5, P_STORM = 6, P_DASHES = 7, P_WAKES = 8, P_SPIRAL = 9, P_NOVA = 10, P_DOME = 11, P_COLUMN = 12, P_FLAT = 13, P_SHAFTS = 14;
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final float[] ONE = {1, 1, 1}, BLUE = {0.10f, 0.35f, 1f};
    private static final ResourceLocation CRATER = SeiranFx.tex("sr_crater"), RAY = SeiranFx.tex("sr_ray");
    private static ShaderInstance shader;
    private static boolean broken, drawing;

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

        /** x = his right, y = up, z = forward. */
        Vec3 dir(double x, double y, double z) {
            return new Vec3(-fwd.z * x + fwd.x * z, y, fwd.x * x + fwd.z * z);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private SrRuinFx() {}

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_ruin"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] ruin shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    // ================================================================== who, where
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
        if (target >= 0 && ready() && a == mc.player && CombatConfig.get().cinematicCamera)
            CamLock.film(mc, partial -> {
                float t = run.t + partial;
                Vec3 b = base(run, partial);
                Vec3[] s = shot(t);
                Vec3 at = b.add(run.dir(s[0].x, s[0].y, s[0].z)), look = b.add(run.dir(s[1].x, s[1].y, s[1].z));
                return new Vec3[]{inWorld(t) ? clear(mc, b.add(0, 1.2, 0), at) : at, look};
            }, LEN);
    }

    static void end(int owner) {
        SrFilmSound.end(owner);
        Run run = ALL.remove(owner);
        if (run == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.getId() != owner) return;
        mc.player.setMaxUpStep(0.6f);
        if (run.target >= 0) CamLock.stop(mc);
    }

    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    /** In the film. */
    public static boolean playing(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run != null && run.target >= 0;
    }

    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        return run != null && run.target >= 0 && shader != null && !broken && CamLock.filming() ? run : null;
    }

    /** The parts that are seen in the world as it is. */
    private static boolean inWorld(float t) {
        return t < FROM || t >= WHITE;
    }

    private static Vec3 base(Run run, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(run.owner) instanceof LivingEntity a)) return run.origin;
        return new Vec3(Mth.lerp(partial, a.xo, a.getX()), Mth.lerp(partial, a.yo, a.getY()), Mth.lerp(partial, a.zo, a.getZ()));
    }

    /** A camera that does not stand in a wall: pulled in towards him. */
    private static Vec3 clear(Minecraft mc, Vec3 from, Vec3 at) {
        if (mc.level == null || mc.player == null) return at;
        HitResult hit = mc.level.clip(new ClipContext(from, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return at;
        Vec3 d = at.subtract(from);
        double l = d.length(), k = hit.getLocation().subtract(from).length() - 0.25;
        return from.add(d.scale(Math.max(0.15, k / l)));
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (c.target >= 0 && level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    // ================================================================== the camera
    private static float ramp(float from, float to, float t) {
        return Mth.clamp((t - from) / (to - from), 0f, 1f);
    }

    private static float mix(float from, float to, float t) {
        float u = ramp(from, to, t);
        return u * u * (3 - 2 * u);
    }

    /** A flash: full at 'at', gone 'ticks' later. */
    private static float wash(float t, float at, float ticks) {
        return t < at ? 0 : 1 - ramp(at, at + ticks, t);
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static Vec3[] move(Vec3 at0, Vec3 look0, Vec3 at1, Vec3 look1, float k, Vec3 by) {
        return new Vec3[]{at0.lerp(at1, k).add(by), look0.lerp(look1, k).add(by)};
    }

    private static Vec3 shake(float t, float from, float k) {
        if (t < from || t > from + 12) return Vec3.ZERO;
        double q = k * Math.exp(-(t - from) * 0.42);
        return v(q * Math.sin(t * 9.1), q * Math.sin(t * 12.7 + 1), q * 0.5 * Math.sin(t * 7.3 + 2));
    }

    /** {where the camera stands, what it looks at}, from where he stands: x = his right, y = up, z = forward. */
    private static Vec3[] shot(float t) {
        if (t < FROM) {
            // along at their side through the twelve blows, swinging slowly from behind him to across from them
            Vec3 by = Vec3.ZERO;
            for (int b : BLOWS) by = by.add(shake(t, b, 0.07f));
            double g = Math.toRadians(Mth.lerp(mix(2, 60, t), 28, 112)), r = Mth.lerp(mix(0, 8, t), 4.8, 4.2) - 0.5 * mix(54, 60, t);
            return new Vec3[]{v(-r * Math.sin(g), 1.55 - 0.4 * mix(30, 60, t), 0.5 - r * Math.cos(g)).add(by), v(0, 1.05, 0.55).add(by)};
        }
        if (t < OPEN) return move(v(0.75, 1.30, 1.95), v(0.02, 1.16, 0.10), v(0.55, 1.22, 1.70), v(0.02, 1.16, 0.15), ramp(FROM, PART, t), shake(t, PART, 0.10f));
        if (t < FACE) return move(v(-0.10, 0.72, 1.50), v(0, 1.22, -0.05), v(0.05, 0.70, 1.32), v(0, 1.26, -0.05), ramp(OPEN, FACE, t), shake(t, OPEN, 0.10f));
        if (t < EYE) return move(v(0.05, 0.74, 1.30), v(0, 1.28, -0.05), v(0.20, 1.12, 0.82), v(-0.02, 1.46, -0.12), mix(FACE, EYE - 1, t), v(0, 0.008 * Math.sin(t * 5), 0));
        if (t < NIGHT) return move(v(-3.25, 0.98, 0.45), v(0, 1.14, 0.52), v(-2.95, 0.92, 0.52), v(0, 1.08, 0.56), ramp(FISTS, NIGHT, t), shake(t, FISTS, 0.20f).add(v(0, 0.006 * Math.sin(t * 3), 0.006 * Math.sin(t * 4.1))));
        if (t < WHITE) return move(v(0.4, 1.10, 5.6), v(0, 0.80, 0), v(0.3, 1.05, 5.2), v(0, 0.80, 0), ramp(NIGHT, NOVA, t), Vec3.ZERO);
        return move(v(-4.6, 1.75, -3.1), v(0, 0.95, 1.9), v(-4.9, 1.65, -2.9), v(0, 0.95, 1.9), mix(WHITE, LEN, t), Vec3.ZERO);
    }

    private static float fov(float t) {
        return t < FROM ? 56 : t < OPEN ? 50 : t < FACE ? 66 : t < EYE ? 58 : t < NIGHT ? 50 : t < WHITE ? 46 : 55;
    }

    private static float roll(float t) {
        return t < FROM ? 0 : t < OPEN ? -4 : t < FACE ? 0 : t < EYE ? 6 * mix(FACE, EYE, t) : t >= FISTS && t < NIGHT ? -5 : 0;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run run = filming();
        if (run != null && event.usedConfiguredFov()) event.setFOV(fov(run.t + (float) event.getPartialTick()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        Run run = filming();
        if (run != null) event.setRoll(roll(run.t + (float) event.getPartialTick()));
    }

    /** Before the pictures the two of them are drawn by the film, not by the world. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (drawing || ALL.isEmpty()) return;
        Run run = filming();
        if (run == null || event.getEntity().getId() != run.owner && event.getEntity().getId() != run.target || inWorld(run.t + event.getPartialTick())) return;
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGui(RenderGuiEvent.Pre event) {
        Run run = filming();
        if (run == null) return;
        event.setCanceled(true);
        GuiGraphics g = event.getGuiGraphics();
        SrUltFx.line(g, Minecraft.getInstance(), run.t + event.getPartialTick(), 70, 92, "film.bgblades.sr_u2", g.guiWidth(), g.guiHeight());
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.keySet().forEach(SrFilmSound::end);
            ALL.clear();
            return;
        }
        // (the shader is read now, not in the middle of the move)
        if (shader == null && !broken && dev.bgblades.client.hud.UltimateHud.running()) ready();
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            SeiranFx.heat(run.owner);
            boolean miss = run.target < 0;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN) + 4) {
                it.remove();
                SrFilmSound.end(run.owner);
                if (mc.player != null && mc.player.getId() == run.owner) {
                    mc.player.setMaxUpStep(0.6f);
                    if (!miss) CamLock.stop(mc);
                }
                continue;
            }
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (!miss) place(mc, run, a, v, t);
            double d = miss ? 1.1 : SrRuinSystem.plan(run.d0, t)[1];
            // (0.124: the film has its own sound, given by the user; the series before it keeps its own)
            if (!miss && t == SPHERE) SrFilmSound.start(dev.bgblades.registry.ModSounds.SR_RUIN.get(), run.owner, run.target);
            SrFilmSound.mute = !miss && t >= SPHERE;
            SrPunchFx.brush(() -> {
                if (!miss || t < 18) SrDragonFx.series(mc.level, run.owner, run.origin, run.fwd, run.d0, run.ground, a, t, d);
                if (!miss && t >= SPHERE) play(mc.level, run, a, v, t, d, run == filming());
            });
            SrFilmSound.mute = false;
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        double along = a.position().subtract(c.origin).dot(c.fwd);
        if (a == mc.player) {
            a.setMaxUpStep(1.05f);
            double[] next = SrRuinSystem.plan(c.d0, t + 1);
            double step = Mth.clamp(next[0] - along, -0.5, 1.2);
            // the target held back by a wall: he does not walk into it
            if (v != null && step > 0 && t < BLAST) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - next[1] + 0.45, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > LAND) return;
        v.hurtTime = 0;
        double[] now = SrRuinSystem.plan(c.d0, t);
        if (now[2] < 0.01) c.baseY = v.getY();
        Vec3 to = a.position().add(c.fwd.scale(now[1]));
        double y = now[2] < 0.01 ? v.getY() : c.baseY + now[2];
        Vec3 by = new Vec3(to.x - v.getX(), y - v.getY(), to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, y, to.z);
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(c.dir(x, y, z));
    }

    /** Between his two hands. */
    private static Vec3 between(LivingEntity a, Run c, float partial) {
        Vec3 r = SeiranFx.limb(a, 1, partial), l = SeiranFx.limb(a, 3, partial), o = a.getPosition(partial);
        Vec3 m = r == null || l == null ? null : r.add(l).scale(0.5);
        return m == null || m.distanceToSqr(o) > 9 ? o.add(c.dir(0, 1.1, 0.5)) : m;
    }

    private static Vec3 fist(LivingEntity a, Run c, boolean right, float partial) {
        Vec3 p = SeiranFx.limb(a, right ? 1 : 3, partial);
        return p == null || p.distanceToSqr(a.getPosition(partial)) > 9 ? a.getPosition(partial).add(c.dir(right ? 0.4 : -0.4, 1.1, 0.4)) : p;
    }

    // ================================================================== what is heard, and seen in the world
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, double d, boolean film) {
        RandomSource r = level.random;
        Vec3 o = a.position(), belly = at(c, a, 0, 1.0, d - 0.25);
        switch (t) {
            case SPHERE -> {
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_CHARGE, 1.0f, 1.3f);
                SeiranFx.sound(level, o, SoundEvents.BEACON_ACTIVATE, 0.9f, 1.6f);
            }
            case PART -> {
                SeiranFx.sound(level, o, SoundEvents.AMETHYST_BLOCK_BREAK, 1.2f, 0.6f);
                SeiranFx.sound(level, o, SoundEvents.TRIDENT_THUNDER, 0.5f, 1.8f);
            }
            case WIDE -> SeiranFx.sound(level, o, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.7f, 1.5f);
            case FACE -> SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_CHARGE, 0.9f, 0.7f);
            case EYE -> SeiranFx.sound(level, o, SoundEvents.BELL_RESONATE, 0.8f, 1.9f);
            case INK -> SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.5f);
            case HIT -> {
                SeiranFx.sound(level, belly, SoundEvents.WARDEN_SONIC_BOOM, 1.0f, 1.2f);
                SeiranFx.sound(level, belly, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.9f, 0.5f);
                SeiranFx.sound(level, belly, SoundEvents.PLAYER_ATTACK_CRIT, 1.2f, 0.5f);
            }
            case NIGHT -> SeiranFx.sound(level, o, SoundEvents.TRIDENT_RIPTIDE_3, 0.9f, 0.6f);
            case NOVA -> SeiranFx.sound(level, o, SoundEvents.BEACON_POWER_SELECT, 1.0f, 1.8f);
            case NEGATIVE -> SeiranFx.sound(level, o, SoundEvents.GLASS_BREAK, 1.0f, 0.5f);
            case BLAST -> {
                SeiranFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 2.0f, 0.5f);
                SeiranFx.sound(level, o, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.4f, 0.8f);
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_BOOM, 1.0f, 0.6f);
            }
            case LAND -> SeiranFx.sound(level, at(c, a, 0, 0, d), SoundEvents.ANVIL_LAND, 0.25f, 0.6f);
            default -> {}
        }
        if (t > BLAST && t < WHITE && t % 5 == 0) SeiranFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.9f, 0.5f);
        // ---- (the one in the film sees none of this: it is for the others)
        if (!film && t < BLAST) {
            if (t < WIDE) {
                Vec3 m = between(a, c, 1f);
                if (t % 2 == 0) BOLTS.add(new Bolt(m.add(SeiranFx.sph(r, 1.6)), m, 0.16f, RAY, now(), 4f));
                PhotonFx.blueEmbers(m, 0.6f);
                if (t == PART) SrM1Fx.burst(level, m, 0.9f, r);
            } else if (t < HIT) for (int i = 0; i < 2; i++) {
                Vec3 p = fist(a, c, i == 0, 1f);
                SrFlame.tufts(r, p, UP, 1, 0.45f);
                card(p, 1.1f, 1.4f, GLOW, 0f, 2f, 0.8f, BLUE, 0, 0, true);
            }
            if (t == HIT) {
                SrM1Fx.burst(level, belly, 1.5f, r);
                ink(belly, 2.4f, 4f);
                for (int i = 0; i < 6; i++)
                    BOLTS.add(new Bolt(belly, belly.add(c.dir(r.nextGaussian() * 0.5, 0.2 * i, 5 + 0.5 * i)), 1.0f, i % 2 == 0 ? RUSH : RUSH_B, now() + 0.2f * i, 7f));
                for (int i = 0; i < 3; i++) fan(belly, c.dir(0.5 * (i - 1), 0.4, 1), 2.8f, 2.0f, 0.2f * i, 7f, i % 2 == 0 ? SHARDS : SHARDS_B);
                Distortion.add(belly, c.fwd, 1.2f, 6f, now(), 14, 1f);
                DustFx.step(level, a, c.fwd.scale(-1), 12);
                blow(level, a, 1.6f, 0.6f, true);
            }
            if (t > HIT && t < NIGHT && t % 3 == 0) {
                double g = r.nextDouble() * Math.PI * 2, w = 0.3 + r.nextDouble() * 0.8;
                ARCS.add(new Arc(belly, c.dir(Math.cos(g), 0, Math.sin(g)), c.dir(-Math.sin(g) * Math.cos(w), Math.sin(w), Math.cos(g) * Math.cos(w)), 1.2f, 1.9f, r.nextFloat() * 6.28f, 4.2f, 0.45f, 0.3f, SLASH, PLAIN, 0.9f, now(), 7f, false));
                EffectsManager.shakeOnly(o, 0.3f, 4);
            }
            if (t >= NIGHT && t < NEGATIVE && t % 2 == 0) {
                // wound in round him
                ARCS.add(new Arc(o.add(0, 0.2 + 1.4 * r.nextDouble(), 0), X, Z, 3.4f, 1.3f, r.nextFloat() * 6.28f, 4.0f, 0.7f, 0.5f, SLASH, PLAIN, 0.9f, now(), 8f, true));
                SrFlame.tufts(r, o.add(0, 1, 0), UP, 2, 0.7f);
            }
        }
        if (t == BLAST) blast(level, c, a, o.add(c.dir(0, 0, 0.6)), film, r);
        if (t > BLAST && t < WHITE && !film) {
            Vec3 g = o.add(c.dir(r.nextGaussian() * 1.6, 0.1, 0.6 + r.nextGaussian() * 1.6));
            BOLTS.add(new Bolt(g, g.add(0, 7 + r.nextDouble() * 4, 0), 0.5f + 0.5f * r.nextFloat(), t % 2 == 0 ? RUSH : RUSH_B, now(), 6f));
            SrFlame.tufts(r, g, UP, 3, 1.0f);
        }
        if (t == LAND && v != null) {
            ground(level, v.position(), UP, 16);
            DustFx.burst(level, v.position(), c.fwd, c.ground, 8);
            EffectsManager.shakeOnly(v.position(), 0.5f, 6);
        }
        if (t == WHITE + 1) {
            // the stones that were thrown up come down again
            SrCompassFx.lumps(c.ground, o.add(c.dir(0, 1.5, 1.6)), o.y, 22, 0.14f, 0.42f, 0.10, 0.30, 0.045, 30, r);
        }
        if (t >= WHITE && t < LEN - 6) {
            // the light still on him, the motes that hang over the ground
            float k = 1 - ramp(LEN - 30, LEN - 6, t);
            Vec3 hand = fist(a, c, true, 1f);
            if (t % 2 == 0) {
                SrFlame.tufts(r, hand, UP, 1, 0.5f * (0.5f + 0.5f * k));
                SrFlame.tuft(at(c, a, r.nextGaussian() * 0.3, 0.3 + r.nextDouble() * 1.3, r.nextGaussian() * 0.3), new Vec3(0, 0.05, 0), 0.5f * k + 0.1f, 0, 7, r);
            }
            PhotonFx.blueEmbers(at(c, a, r.nextGaussian() * 0.5, 0.4 + r.nextDouble() * 1.4, r.nextGaussian() * 0.5), 0.7f * k + 0.1f);
            for (int i = 0; i < 3; i++) SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 3, r.nextDouble() * 3, 2 + r.nextGaussian() * 3));
        }
    }

    /** The ground goes: the column of fire, the ring that runs out, stones, the hole. */
    private static void blast(ClientLevel level, Run c, LivingEntity a, Vec3 g, boolean film, RandomSource r) {
        EffectsManager.groundFractureDark(level, g, 5.5, false);
        EffectsManager.groundFractureDark(level, g.add(c.dir(0, 0, 2.6)), 3.5, false);
        DISCS.add(new Disc(g.add(0, 0.05, 0), X, Z, 4f, 9f, CRATER, PLAIN, 1f, r.nextFloat() * 6.28f, 0f, now(), 58f));
        if (film) return;
        SrAirFx.piece(SrFlame.COLUMN, g, null, 8f, 12f, r, 0, 20, 1f, -1);
        for (int i = 0; i < 4; i++) {
            double q = Math.PI * 0.5 * i + 0.6;
            SrAirFx.piece(SrFlame.COLUMN, g.add(Math.cos(q) * 1.8, 0, Math.sin(q) * 1.8), null, 3.5f, 6f, r, 1 + i, 15, 1f, -1);
        }
        for (int i = 0; i < 3; i++) SrAirFx.piece(SrFlame.HOOP, g.add(0, 0.08 + 0.1 * i, 0), UP, 2f, 11f + 3f * i, r, 1.5f * i, 12, 1f, -1);
        SrM1Fx.burst(level, g.add(0, 1.2, 0), 2.4f, r);
        SrFlame.tufts(r, g.add(0, 0.8, 0), UP, 26, 1.6f);
        PhotonFx.blueImpact(g.add(0, 1, 0), 2.2f);
        SrCompassFx.lumps(c.ground, g, 26, 0.12f, 0.40f, 0.35, 0.70, 0.045, 30, r);
        darts(r, g.add(0, 1, 0), UP, 40, 2.6);
        ground(level, g, UP, 40);
        Distortion.add(g.add(0, 1, 0), UP, 2f, 11f, now(), 18, 1f);
        blow(level, a, 2.2f, 0.5f, true);
    }

    // ================================================================== drawing
    private interface Shape {
        void build(BufferBuilder b);
    }

    private static void draw(int mode, float t, float z, float w, Shape s) {
        resync();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        shader.safeGetUniform("Ult").set((float) mode, t, z, w);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        s.build(b);
        BufferUploader.drawWithShader(b.end());
    }

    private static void p(BufferBuilder b, Matrix4f m, Vec3 p, float u, float v, float[] c, float k) {
        b.vertex(m, (float) p.x, (float) p.y, (float) p.z).uv(u, v).color(Math.min(1, c[0]), Math.min(1, c[1]), Math.min(1, c[2]), Mth.clamp(k, 0f, 1f)).endVertex();
    }

    /** A picture over the whole screen; (cx, cy) = the point of the screen its own middle lies on; zoom > 1 = nearer. */
    private static void screen(int mode, float t, float z, float w, float cx, float cy, float zoom, float[] col, float k) {
        if (k <= 0.004f) return;
        Matrix4f pr = RenderSystem.getProjectionMatrix(), id = new Matrix4f();
        float h = 1f / pr.m11() * 1.02f, l = 1f / pr.m00() * 1.02f, a = l / h;
        RenderSystem.disableDepthTest();
        draw(mode, t, z, w, b -> {
            p(b, id, v(-l, -h, -1), (-a - cx) / zoom, (-1 - cy) / zoom, col, k);
            p(b, id, v(l, -h, -1), (a - cx) / zoom, (-1 - cy) / zoom, col, k);
            p(b, id, v(l, h, -1), (a - cx) / zoom, (1 - cy) / zoom, col, k);
            p(b, id, v(-l, h, -1), (-a - cx) / zoom, (1 - cy) / zoom, col, k);
        });
        RenderSystem.enableDepthTest();
    }

    private static void full(int mode, float t, float z) {
        screen(mode, t, z, 0, 0, 0, 1, ONE, 1);
    }

    private static void tint(float[] col, float k) {
        screen(P_FLAT, 0, 0, 0, 0, 0, 1, col, k);
    }

    private static void white(float k) {
        tint(ONE, k);
    }

    /** Where a point (seen from the camera) lies on the screen: y one = half of it. */
    private static float[] onScreen(Matrix4f m, Vec3 p) {
        Vector3f q = m.transformPosition(new Vector3f((float) p.x, (float) p.y, (float) p.z));
        float f = RenderSystem.getProjectionMatrix().m11(), z = Math.max(0.05f, -q.z);
        return new float[]{q.x / z * f, q.y / z * f};
    }

    /** A picture facing the camera: size = half its width; drawn 'near' blocks in front of where it is. */
    private static void board(Matrix4f m, int mode, float t, float z, float w, Vec3 at, double size, double near, float k) {
        if (k <= 0.004f || at.lengthSqr() < 1e-6) return;
        Vec3 n = at.normalize(), c = at.subtract(n.scale(Math.min(near, at.length() * 0.4))), x0 = Math.abs(n.y) > 0.98 ? X : n.cross(UP).normalize(), y0 = x0.cross(n).normalize();
        double s = size * c.length() / at.length();
        Vec3 sx = x0.scale(s), sy = y0.scale(s);
        draw(mode, t, z, w, b -> {
            p(b, m, c.subtract(sy).subtract(sx), -1, -1, ONE, k);
            p(b, m, c.subtract(sy).add(sx), 1, -1, ONE, k);
            p(b, m, c.add(sy).add(sx), 1, 1, ONE, k);
            p(b, m, c.add(sy).subtract(sx), -1, 1, ONE, k);
        });
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        boolean last = event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!last && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ALL.isEmpty() || broken || !ready()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        Run film = filming();
        float partial = event.getPartialTick();
        try {
            if (last) {
                if (film == null) return;
                // (that stage comes without the turn of the camera)
                PoseStack ps = new PoseStack();
                ps.mulPose(Axis.ZP.rotationDegrees(roll(film.t + partial)));
                ps.mulPose(Axis.XP.rotationDegrees(event.getCamera().getXRot()));
                ps.mulPose(Axis.YP.rotationDegrees(event.getCamera().getYRot() + 180f));
                film(mc, ps, film, cam, film.t + partial, partial);
            } else {
                plain(false);
                for (Run run : ALL.values()) if (run.target >= 0 && mc.level.getEntity(run.owner) instanceof LivingEntity a && (run != film || inWorld(run.t + partial)))
                    lights(event.getPoseStack().last().pose(), run, a, cam, run.t + partial, partial);
            }
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] ruin film disabled", ex);
            CamLock.stop(mc);
        } finally {
            drawing = false;
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            resync();
        }
    }

    private static void plain(boolean depth) {
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(depth);
        RenderSystem.disableCull();
    }

    /** One of the two, under a light of one colour, where he stands. */
    private static void someone(Minecraft mc, PoseStack ps, Entity who, Vec3 cam, float partial, float r, float g, float b) {
        if (!(who instanceof LivingEntity e) || e.isRemoved()) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        Vec3 p = e.getPosition(partial).subtract(cam);
        plain(true);
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(r, g, b, 1f);
        int hurt = e.hurtTime;
        e.hurtTime = 0;
        d.setRenderShadow(false);
        drawing = true;
        try {
            d.render(e, p.x, p.y, p.z, Mth.lerp(partial, e.yRotO, e.getYRot()), partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            drawing = false;
            d.setRenderShadow(mc.options.entityShadows().get());
            e.hurtTime = hurt;
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
        plain(false);
    }

    /** The light he holds: between his hands, on his fists, at its belly - the same in the world and in the film. */
    private static void lights(Matrix4f m, Run run, LivingEntity a, Vec3 cam, float t, float partial) {
        if (t >= SPHERE - 1 && t < OPEN) {
            float k = mix(SPHERE - 1, PART - 1.5f, t), pop = ramp(PART, OPEN, t);
            Vec3 at = between(a, run, partial).subtract(cam);
            board(m, P_VORTEX, t, k, 0, at, (0.12 + 0.34 * k) * (1 + 0.25 * pop), 0.30, 1 - 0.75f * pop);
            if (t > PART - 2) board(m, P_THREADS, t, 1, 0.25f, at, 1.5, 0.5, ramp(PART - 2, PART, t));
        }
        if (t >= OPEN - 0.5f && t < HIT - 1) {
            float k = mix(OPEN - 0.5f, WIDE + 2, t);
            for (int i = 0; i < 2; i++) board(m, P_BALL, t + 40 * i, 1, 0, fist(a, run, i == 0, partial).subtract(cam), 0.30 + 0.16 * k, 0.2, 1);
            if (t < FACE) board(m, P_THREADS, t, 1, 0.12f, a.getPosition(partial).add(0, 1.15, 0).subtract(cam), 1.7, 0.6, 1 - 0.9f * ramp(WIDE + 3, FACE, t));
        }
        if (t >= HIT - 0.3f && t < NIGHT && run != filming()) {
            Vec3 at = between(a, run, partial).add(run.dir(0, 0, 0.2)).subtract(cam);
            board(m, P_BALL, t, 1, 0, at, 0.8 - 0.25 * ramp(HIT, HIT + 8, t), 0.6, 1);
            board(m, P_THREADS, t, 0.8f, 0.2f, at, 1.5, 0.6, 1 - ramp(HIT + 6, NIGHT, t) * 0.6f);
        }
        if (t >= WHITE && t < LEN) {
            float k = 1 - ramp(LEN - 26, LEN - 4, t);
            board(m, P_BALL, t, 1, 0, fist(a, run, true, partial).subtract(cam), 0.20 + 0.14 * k, 0.15, k);
        }
    }

    // ================================================================== the film
    private static void film(Minecraft mc, PoseStack ps, Run run, Vec3 cam, float t, float partial) {
        mc.getMainRenderTarget().bindWrite(false);
        Matrix4f m = ps.last().pose();
        if (!(mc.level.getEntity(run.owner) instanceof LivingEntity he)) return;
        Entity it = mc.level.getEntity(run.target);
        FogRenderer.setupNoFog();
        Lighting.setupLevel(m);
        plain(false);
        if (t < FROM) {
            // (the series: white a moment at every blow; then it goes white into the violet)
            float w = ramp(FROM - 1.6f, FROM - 0.2f, t);
            for (int b : BLOWS) w += 0.22f * wash(t, b, 1.2f);
            white(w);
            return;
        }
        if (t >= WHITE) {
            // the white thins, the light hangs in the air, the world comes back
            screen(P_SHAFTS, t - WHITE, 1 - ramp(BACK + 2, BACK + 14, t), 0, 0, 0, 1, ONE, 1);
            white(1 - mix(WHITE + 1, BACK + 3, t));
            return;
        }
        // (nothing of the world hides the two of them)
        RenderSystem.depthMask(true);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        plain(false);
        if (t < EYE) {
            full(P_ROOM, t - SPHERE, mix(FACE - 1, FACE + 3, t));
            float lit = 1.0f + 0.12f * Mth.sin(t * 2.3f);
            someone(mc, ps, he, cam, partial, 0.92f * lit, 0.84f * lit, 1.15f * lit);
            lights(m, run, he, cam, t, partial);
            if (t >= OPEN && t < FACE + 4) {
                // threads of light over the whole picture, thinning out
                float[] f = onScreen(m, he.getPosition(partial).add(0, 1.2, 0).subtract(cam));
                screen(P_THREADS, t + 7, 1, 0.1f, f[0], f[1], 1.25f, ONE, 1 - ramp(WIDE + 1, FACE + 4, t));
            }
            // cut to cut: a flash of cyan
            tint(new float[]{0.75f, 0.97f, 1f}, 0.9f * wash(t, FROM, 1.6f) + 0.9f * wash(t, OPEN, 1.4f) + 0.5f * wash(t, PART, 1.0f) * (t < OPEN ? 1 : 0));
            return;
        }
        if (t < INK + 0.2f) {
            full(P_EYE, (t - EYE) * 2.2f, 0);
            white(0.6f * wash(t, EYE, 0.6f));
            return;
        }
        if (t < FISTS) {
            if (t < INK + 1) full(P_SLASH, 0, 0);
            else full(P_SLASH, t, 1);
            white(ramp(FISTS - 0.5f, FISTS - 0.2f, t));
            return;
        }
        if (t < NIGHT) {
            fists(mc, ps, m, run, he, it, cam, t, partial);
            return;
        }
        if (t < NOVA + 0.3f) {
            float k = ramp(NIGHT, NOVA + 0.3f, t);
            float[] f = onScreen(m, he.getPosition(partial).add(0, 0.75, 0).subtract(cam));
            screen(P_SPIRAL, t - NIGHT, k, 0, f[0], f[1], 1, ONE, 1);
            someone(mc, ps, he, cam, partial, 0.42f, 0.46f, 0.72f);
            white(0.5f * wash(t, NIGHT, 0.8f));
            return;
        }
        if (t < DOME) {
            if (t < STAR_) full(P_NOVA, t - NOVA, 0);
            else if (t < CRACK) full(P_NOVA, t - STAR_, 1);
            else if (t < NEG) full(P_NOVA, t - CRACK, 2);
            else if (t < DARK) full(P_NOVA, t - NEG, 3);
            else tint(new float[]{0f, 0f, 0.01f}, 1);
            white(t >= BLAST - 0.3f ? 1 : 0);
            return;
        }
        if (t < COLUMN) {
            full(P_DOME, t - DOME, 0);
            white(wash(t, DOME, 1.2f));
            return;
        }
        float by = 0.012f * (1 - ramp(COLUMN, WHITE, t)) + 0.006f;
        screen(P_COLUMN, t - COLUMN, mix(149, WHITE, t), 0, by * Mth.sin(t * 11), by * Mth.sin(t * 14 + 1), 1.03f, ONE, 1);
        white(0.8f * wash(t, COLUMN, 1.4f) + mix(WHITE - 3, WHITE - 0.2f, t));
    }

    /** Both fists in its belly: the storm behind them, the light running off his arms, the two going dark as it goes on. */
    private static void fists(Minecraft mc, PoseStack ps, Matrix4f m, Run run, LivingEntity he, Entity it, Vec3 cam, float t, float partial) {
        float k = ramp(FISTS + 3, FISTS + 19, t), age = t - FISTS, end = ramp(NIGHT - 1.2f, NIGHT, t);
        float[] f = onScreen(m, between(he, run, partial).add(run.dir(0, 0, 0.15)).subtract(cam));
        screen(P_STORM, age, k, 0, 0.05f * end, 0, 1, ONE, 1);
        float beam = 1 - 0.85f * ramp(FISTS + 4, FISTS + 14, t);
        // (the streak lies behind him, the claws of light before the two)
        screen(P_WAKES, age, beam, 0, f[0], f[1], 0.62f, ONE, beam);
        // (0.108: the light shines through the bow of its body from behind; only its heart is before the two, or it would hide the legs)
        screen(P_BALL, age, 1, 0, f[0], f[1] + 0.05f, 0.36f + 0.04f * Mth.sin(t * 2.1f) - 0.08f * k, ONE, 1 - 0.25f * k);
        float d = mix(FISTS + 2, FISTS + 16, t);
        someone(mc, ps, it, cam, partial, Mth.lerp(d, 1.25f, 0.46f), Mth.lerp(d, 1.0f, 0.32f), Mth.lerp(d, 1.9f, 1.25f));
        someone(mc, ps, he, cam, partial, Mth.lerp(d, 1.05f, 0.17f), Mth.lerp(d, 0.95f, 0.22f), Mth.lerp(d, 1.5f, 0.75f));
        screen(P_BALL, age, 1, 0, f[0], f[1] + 0.05f, 0.17f + 0.02f * Mth.sin(t * 2.1f) - 0.03f * k, ONE, 1 - 0.25f * k);
        screen(P_DASHES, age * 0.6f, k, 0, 0, 0, 1, ONE, 1);
        white(wash(t, FISTS, 2.2f));
        // it all runs at the end
        tint(new float[]{0.35f, 0.75f, 1f}, 0.5f * end);
    }
}
