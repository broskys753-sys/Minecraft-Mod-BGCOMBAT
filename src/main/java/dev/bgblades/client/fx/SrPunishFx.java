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
import dev.bgblades.client.ClientFxJoints;
import dev.bgblades.combat.SrPunishSystem;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrPunishSystem.*;

/**
 * 0.74: the first ability of Seiran's ultimate on the client: the user's second film for it, cut for cut (tick = (frame - 4) / 1.5),
 * every colour of it turned to blue. Nearly all of it happens in the world, in daylight: the world draws the two of them, the
 * claws, the ink and the smoke are pictures of the shader core/sr_punish left in it (MARKS: everybody sees them), with the
 * pieces of SrComboFx. The rest is laid over the finished picture for the one who does it: the bones seen through the skin
 * (tools/sru1gen.py), the two as shadows among strokes of fire, the instant of the throw, the dark while the arms wheel round,
 * the colours of the end. For the others (or with cinematicCamera off) those moments stay in the world too.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrPunishFx {
    /** The cuts. */
    private static final float DASHED = 55.2f, RISEN = 124, RAYS1 = 88, GATHERED = 306.5f, RAYS2 = 314.7f;
    private static final int SIGN_A = 385 - 1, SIGN_B = 388, SIGN_C = 395;
    /** When only their shadows are seen, from - to. */
    private static final float[][] DARKS = {{233.8f, 236}, {237.6f, 240}, {241.6f, 244}, {245.6f, 249.2f}, {251.6f, 253.8f}, {255.6f, 258}, {261.6f, 263.8f}, {265.6f, 271}};
    /** The stroke of each: how it is turned, how big, which way round. */
    private static final float[][] CURVES = {{0.5f, 1.25f, 1}, {-0.5f, 1.2f, 1}, {1.2f, 1.3f, -1}, {0.1f, 1.45f, 1}, {-1.0f, 1.2f, -1}, {0.7f, 1.3f, 1}, {-0.3f, 1.4f, -1}, {0.3f, 1.25f, 1}};
    private static final int P_FLAME = 0, P_SPIKES = 1, P_CLAWS = 2, P_FIRECLAW = 3, P_SPLASH = 4, P_SWIRL = 5, P_RING = 6, P_BLOT = 7, P_PAPER = 8, P_RUSH = 9, P_ROAD = 10, P_SCRATCH = 11, P_XRAY = 12, P_GLYPH = 13,
            P_LIGHT = 14, P_NIGHT = 15, P_FLAT = 16;
    private static final ResourceLocation RAY = SeiranFx.tex("sr_ray"), WHITEINK = SeiranFx.tex("sr_whiteink"), CRATER = SeiranFx.tex("sr_crater"), GLINT = SeiranFx.tex("sr_star8"),
            HEAD_RAYS = SeiranFx.tex("sr_xray_head"), CHEST_RAYS = SeiranFx.tex("sr_xray_chest"), GLYPHS = SeiranFx.tex("sr_glyphs");
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final float[] ONE = {1, 1, 1}, BLUE = {0.10f, 0.30f, 1f}, CYAN = {0.05f, 0.55f, 1f};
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

        Vec3 dir(double x, double y, double z) {
            return new Vec3(-fwd.z * x + fwd.x * z, y, fwd.x * x + fwd.z * z);
        }

        /** The ground where the target was when it began, 'z' further on. */
        Vec3 ground(double z) {
            Vec3 p = origin.add(fwd.scale(d0 + z));
            return new Vec3(p.x, baseY, p.z);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private SrPunishFx() {}

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_punish"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] punish shader not loaded: {}", ex.toString());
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
        if (v != null) run.baseY = v.getY();
        ALL.put(owner, run);
        if (target >= 0 && ready() && SrUltFx.ready() && a == mc.player && CombatConfig.get().cinematicCamera)
            CamLock.film(mc, partial -> {
                float t = run.t + partial;
                Vec3 b = base(run, partial);
                Vec3[] s = shot(run, t, partial);
                Vec3 at = b.add(run.dir(s[0].x, s[0].y, s[0].z)), look = b.add(run.dir(s[1].x, s[1].y, s[1].z));
                return new Vec3[]{inWorld(t) ? clear(mc, b.add(0, 1.2, 0), at) : at, look};
            }, LEN);
    }

    static void end(int owner) {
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

    /** The film draws the strokes and stars of SrComboFx itself: no (0.74: they stay in the world). */
    static boolean owns() {
        return false;
    }

    /** The cuts that are seen in the world as it is (the others: drawn over it). */
    private static boolean inWorld(float t) {
        for (float[] q : DARKS) if (t >= q[0] && t < q[1]) return false;
        return !(t >= RAYS1 && t < LET + 0.4f || t >= 271 && t < 273.8f || t >= WHEEL && t < BLOW - 0.3f);
    }

    /** Where he stands. */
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
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static float ramp(float from, float to, float t) {
        return Mth.clamp((t - from) / (to - from), 0f, 1f);
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static Vec3[] move(Vec3 at0, Vec3 look0, Vec3 at1, Vec3 look1, float k) {
        return new Vec3[]{at0.lerp(at1, k), look0.lerp(look1, k)};
    }

    /** A point of his body in his own frame (the last known one when it cannot be told). */
    private static final Map<String, Vec3> SEEN = new HashMap<>();

    private static Vec3 body(Run run, String joint, Vec3 local, float partial, Vec3 other) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(run.owner) instanceof LivingEntity a) {
            Vec3 p = ClientFxJoints.point(a, joint, local, partial);
            if (p != null) {
                Vec3 d = p.subtract(base(run, partial));
                Vec3 in = v(-run.fwd.z * d.x + run.fwd.x * d.z, d.y, run.fwd.x * d.x + run.fwd.z * d.z);
                // (the pose moves once a tick: eased, so that a close camera does not tremble)
                Vec3 old = SEEN.get(joint);
                Vec3 now = old == null || old.distanceToSqr(in) > 0.36 ? in : old.lerp(in, 0.18);
                SEEN.put(joint, now);
                return now;
            }
        }
        return SEEN.getOrDefault(joint, other);
    }

    private static Vec3 shake(float t, float from, float k) {
        if (t < from || t > from + 12) return Vec3.ZERO;
        double q = k * Math.exp(-(t - from) * 0.42);
        return v(q * Math.sin(t * 9.1), q * Math.sin(t * 12.7 + 1), q * 0.5 * Math.sin(t * 7.3 + 2));
    }

    /** {where the camera stands, what it looks at}, from where he stands: x = his right, y = up, z = forward. */
    private static Vec3[] shot(Run run, float t, float partial) {
        // (d0 = where the target stood when it began, g = that place now, from where he is)
        double he = SrPunishSystem.plan(run.d0, t)[0], g = run.d0 - he;
        if (t < 27.5f) {
            // high over the two of them
            Vec3 by = shake(t, LEAP, 0.10f).add(shake(t, SLASH1, 0.34f)).add(shake(t, SLASH2, 0.34f));
            float k = mix(2, 13, t);
            Vec3 at = v(1.2, 5.6, -6.4 - he).lerp(v(0.4, 10.2, g - 5.2), k), look = v(0, 0.8, 0.5 * run.d0 - he).lerp(v(0, 0.2, g - 0.5), k);
            return new Vec3[]{at.add(by), look.add(by)};
        }
        if (t < DASHED) {
            Vec3 by = shake(t, 29, 0.10f).add(shake(t, 33, 0.08f)).add(shake(t, BACK, 0.12f));
            return new Vec3[]{v(0.4, 5.6, g - 7.0).lerp(v(0.2, 4.0, g - 10.2), mix(36, 44, t)).add(by), v(0, 0.5, g - 0.2).lerp(v(0, 0.7, g - 1.2), mix(36, 44, t)).add(by)};
        }
        if (t < 60.2f) return move(v(-1.15, 1.75, -2.1), v(0.35, 1.15, 1.6), v(-1.45, 1.35, -1.85), v(0.25, 1.15, 1.4), mix(DASHED, 60, t));
        if (t < 71.5f) {
            Vec3 by = shake(t, CLAW, 0.22f);
            return move(v(-3.5, 1.0, -0.1).add(by), v(0, 1.15, 0.65).add(by), v(-3.2, 1.05, 0.2).add(by), v(0, 1.15, 0.65).add(by), ramp(60, 71, t));
        }
        if (t < KICK - 0.5f) return move(v(-0.95, 1.45, 2.35), v(0.05, 1.40, 0.85), v(-0.85, 1.48, 2.15), v(0.05, 1.42, 0.85), ramp(71, KICK, t));
        if (t < LET + 0.4f) {
            Vec3 by = shake(t, KICK, 0.16f).add(v(0.012 * Math.sin(t * 8.3), 0.014 * Math.sin(t * 11.1), 0));
            return move(v(-2.45, 1.42, 1.35).add(by), v(0.05, 1.32, 0.42).add(by), v(-2.15, 1.42, 1.20).add(by), v(0.05, 1.36, 0.42).add(by), mix(KICK, KICK + 8, t));
        }
        if (t < RISEN) {
            Vec3 by = shake(t, LET + 0.6f, 0.26f).add(shake(t, 114, 0.14f));
            return move(v(-7.2, 1.25, 2.2).add(by), v(0, 1.05, 2.3).add(by), v(-6.8, 1.15, 2.2).add(by), v(0, 1.0, 2.2).add(by), ramp(LET, RISEN, t));
        }
        if (t < 157.5f) {
            // his face; then round him to his side, the target on its knee across from him
            float k = mix(148.5f, 155, t);
            Vec3 by = shake(t, HAND, 0.10f);
            Vec3 at = v(-0.35, 1.45, 2.45).lerp(v(-0.25, 1.50, 2.15), ramp(RISEN, 148, t)), far = v(-5.1, 1.35, 1.55);
            double w = k * 1.15;
            Vec3 round = k <= 0 ? at : v(Mth.lerp(k, at.x, far.x), Mth.lerp(k, at.y, far.y), Mth.lerp(k, at.z, far.z) + Math.sin(w * Math.PI / 1.15) * 1.3);
            return new Vec3[]{round.add(by), v(0, 1.32, 0).lerp(v(0, 1.05, 1.45), k).add(by)};
        }
        if (t < 176) {
            Vec3 by = shake(t, BURST, 0.16f);
            return move(v(-5.1, 1.35, 1.55).add(by), v(0, 1.05, 1.45).add(by), v(-4.5, 1.15, 1.45).add(by), v(0, 1.05, 1.35).add(by), mix(BURST, 176, t));
        }
        if (t < 208) {
            Vec3 by = shake(t, 183, 0.05f).add(shake(t, 191, 0.07f)).add(shake(t, 196.5f, 0.05f)).add(shake(t, 203, 0.07f)).add(shake(t, 207, 0.05f));
            return move(v(-4.5, 1.15, 1.45), v(0, 1.05, 1.35), v(-2.35, 1.42, 0.55).add(by), v(0, 1.22, 0.55).add(by), mix(176, 182, t));
        }
        if (t < 220) {
            Vec3 by = shake(t, FACE, 0.18f);
            return move(v(-2.10, 1.40, 0.30).add(by), v(0, 1.30, 0.60).add(by), v(-1.90, 1.35, 0.45).add(by), v(0, 1.25, 0.65).add(by), ramp(208, 220, t));
        }
        if (t < 231.6f) {
            Vec3 by = shake(t, BELLY1, 0.10f).add(shake(t, BELLY2, 0.12f));
            return t < 227 ? move(v(-1.35, 1.05, 0.55).add(by), v(0.1, 0.98, 0.75).add(by), v(-1.25, 1.02, 0.60).add(by), v(0.1, 0.98, 0.78).add(by), ramp(220, 227, t))
                    : move(v(-1.45, 0.80, 0.95).add(by), v(0.1, 1.05, 0.70).add(by), v(-1.35, 0.80, 1.00).add(by), v(0.1, 1.05, 0.72).add(by), ramp(227, 231, t));
        }
        if (t < 270.8f) {
            // round them, another angle with every claw
            int n = 0;
            for (float[] q : DARKS) if (t >= q[0]) n++;
            double[][] at = {{-4.6, 0.95, 0.6}, {-4.2, 1.5, -0.6}, {-4.4, 0.6, 1.3}, {-3.4, 0.5, 2.0}, {-4.0, 2.1, 0.2}, {-4.4, 0.8, -0.7}, {-3.5, 1.2, 1.6}, {-4.3, 0.7, 0.4}, {-3.0, 1.0, 0.5}};
            double[] q = at[n];
            Vec3 by = v(0.02 * Math.sin(t * 7), 0.025 * Math.sin(t * 9.4), 0);
            return new Vec3[]{v(q[0] + 0.04 * ((t * 0.5) % 4), q[1], q[2]).add(by), v(0, 1.05, 0.58).add(by)};
        }
        if (t < 277.5f) {
            Vec3 by = shake(t, THROW, 0.22f);
            return move(v(-4.7, 1.05, 1.5).add(by), v(0, 1.05, 1.6).add(by), v(-5.0, 1.05, 1.8).add(by), v(0, 1.0, 1.8).add(by), ramp(THROW, 277, t));
        }
        if (t < FREE - 0.4f) return move(v(-2.2, 1.38, 0.95), v(0, 1.15, 0.60), v(-1.85, 1.32, 0.80), v(0, 1.15, 0.60), mix(278, 288, t));
        if (t < WHEEL) {
            Vec3 by = shake(t, FREE, 0.22f);
            return move(v(-5.0, 1.0, 1.4).add(by), v(0, 1.0, 1.5).add(by), v(-5.2, 1.0, 1.6).add(by), v(0, 1.0, 1.6).add(by), ramp(FREE, WHEEL, t));
        }
        if (t < GATHERED) return move(v(-0.45, 0.85, 2.35), v(0, 1.28, 0), v(-0.25, 1.15, 1.75), v(0, 1.32, 0), ramp(WHEEL, GATHERED, t));
        if (t < BLOW) return move(v(-1.75, 1.35, 0.60), v(0.05, 1.12, 0.62), v(-1.45, 1.28, 0.66), v(0.05, 1.12, 0.64), mix(GATHERED, THRUST + 3, t));
        if (t < BLAST - 0.6f) {
            Vec3 by = shake(t, BLOW, 0.26f);
            return move(v(-5.2, 0.95, 0.9).add(by), v(0, 1.05, 1.0).add(by), v(-4.1, 0.80, 1.0).add(by), v(0, 1.1, 1.05).add(by), ramp(BLOW, BLAST, t));
        }
        Vec3 by = shake(t, BLAST, 0.40f).add(shake(t, SIGN_A, 0.12f)).add(shake(t, SIGN_B, 0.12f)).add(shake(t, SIGN_C, 0.18f));
        return move(v(0.5, 2.6, -8.0).add(by), v(0, 1.3, 4).add(by), v(0.2, 5.4, -14.0).add(by), v(0, 1.2, 4).add(by), mix(BLAST, 384, t));
    }

    private static float fov(float t) {
        return t < 27.5f ? 52 : t < DASHED ? 50 : t < 60.2f ? 56 : t < 71.5f ? 48 : t < KICK - 0.5f ? 42 : t < LET ? 44 : t < RISEN ? 50 : t < 148.5f ? 42 : t < 208 ? 48 : t < 220 ? 50 : t < 231.6f ? 56 : t < 270.8f ? 46 : t < 277.5f ? 50
                : t < FREE - 0.4f ? 46 : t < WHEEL ? 50 : t < GATHERED ? 50 : t < BLOW ? 48 : t < BLAST - 0.6f ? 44 : 56;
    }

    private static float roll(float t) {
        if (t < DASHED) return 0;
        if (t < 60.2f) return -8;
        if (t < 71.5f) return 5;
        if (t < LET) return t < KICK - 0.5f ? 4 : -4;
        if (t >= 208 && t < 220) return -5;
        if (t >= 220 && t < 227) return 9;
        if (t >= 227 && t < 231.6f) return -9;
        if (t >= 231.6f && t < 270.8f) {
            int n = 0;
            for (float[] q : DARKS) if (t >= q[0]) n++;
            return new float[]{0, -9, 7, 12, -6, 5, -12, 9, 10}[n];
        }
        if (t >= WHEEL && t < GATHERED) return 5;
        return t >= GATHERED && t < BLOW ? -3 : 0;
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

    /** In the dark the two of them are drawn by the film, not by the world. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (drawing || ALL.isEmpty()) return;
        Run run = filming();
        if (run == null || event.getEntity().getId() != run.owner && event.getEntity().getId() != run.target) return;
        if (inWorld(run.t + event.getPartialTick())) return;
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGui(RenderGuiEvent.Pre event) {
        Run run = filming();
        if (run == null) return;
        event.setCanceled(true);
        GuiGraphics g = event.getGuiGraphics();
        SrUltFx.line(g, Minecraft.getInstance(), run.t + event.getPartialTick(), 128, 174, "film.bgblades.sr_u1", g.guiWidth(), g.guiHeight());
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            MARKS.clear();
            return;
        }
        // (the two shaders are read now, not in the middle of the move)
        if (shader == null && !broken && dev.bgblades.client.hud.UltimateHud.running() && ready()) SrUltFx.ready();
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            SeiranFx.heat(run.owner);
            boolean miss = run.target < 0;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN) + 4) {
                it.remove();
                if (mc.player != null && mc.player.getId() == run.owner) {
                    mc.player.setMaxUpStep(0.6f);
                    if (!miss) CamLock.stop(mc);
                }
                continue;
            }
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (miss) {
                if (t == 11) {
                    ready();
                    flat(P_CLAWS, at(run, a, 0, 0.04, 1.6), run.dir(1.5, 0, 1.5).normalize().scale(2.2), run.dir(-1.5, 0, 1.5).normalize().scale(0.75), 4, 3, 1f, 18, CLOCK);
                    blow(mc.level, a, 0.7f, 0.9f, true);
                }
                continue;
            }
            place(mc, run, a, v, t);
            play(mc.level, run, a, v, t, run == filming());
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        double along = a.position().subtract(c.origin).dot(c.fwd);
        if (a == mc.player) {
            a.setMaxUpStep(1.05f);
            double[] next = SrPunishSystem.plan(c.d0, t + 1);
            double step = Mth.clamp(next[0] - along, -1.9, 2.3);
            // the target held back by a wall: he does not walk into it
            if (v != null && step > 0) step = Mth.clamp(v.position().subtract(a.position()).dot(c.fwd) - 0.35, 0, step);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > LAND) return;
        v.hurtTime = 0;
        double[] now = SrPunishSystem.plan(c.d0, t);
        if (now[2] < 0.01) c.baseY = floor(mc, c, v);
        // (he could not leap back all the way: the target does not come along)
        Vec3 to = a.position().add(c.fwd.scale(now[1] + Math.min(0, now[0] - along)));
        double y = c.baseY + now[2];
        Vec3 by = new Vec3(to.x - v.getX(), y - v.getY(), to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, y, to.z);
    }

    /** The ground under the target, from where it was last: up a step, down with the slope (as the server does). */
    private static double floor(Minecraft mc, Run c, LivingEntity v) {
        double y = c.baseY;
        net.minecraft.world.phys.AABB box = v.getBoundingBox().deflate(1e-3).move(0, -v.getY(), 0);
        for (int i = 0; i < 4 && !mc.level.noCollision(v, box.move(0, y, 0)); i++) y += 0.25;
        for (int i = 0; i < 5 && mc.level.noCollision(v, box.move(0, y - 0.0625, 0)); i++) y -= 0.0625;
        return y;
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(c.dir(x, y, z));
    }

    private static Arc wind(Vec3 p, Vec3 x, Vec3 y, float r0, float r1, float sweep, float width, float lean, float[] col, float alpha, float delay, float life, RandomSource r) {
        return new Arc(p, x, y, r0, r1, r.nextFloat() * 6.28f, sweep, width, lean, GUST, col, alpha, now() + delay, life, false);
    }

    // ================================================================== the pictures of the shader left in the world
    /** How the time of a picture runs: in ticks; from 0 to 1 over its life; its z opened in two ticks; a sign (z = which of them). */
    private static final int CLOCK = 0, SPAN = 1, OPEN = 2, SIGN = 3;

    /** x != null: lying in the plane (x, y) = its half sides; else facing the camera, s0 -> s1 half its side, turned by 'rot'. */
    private record Mark(int mode, Vec3 c, Vec3 x, Vec3 y, float s0, float s1, float rot, float z, float w, float[] col, float alpha, float born, float life, int time) {}

    private static final List<Mark> MARKS = new ArrayList<>();

    private static void flat(int mode, Vec3 c, Vec3 x, Vec3 y, float z, float w, float alpha, float life, int time) {
        MARKS.add(new Mark(mode, c, x, y, 1, 1, 0, z, w, ONE, alpha, now(), life, time));
    }

    private static void mark(int mode, Vec3 c, float s0, float s1, float rot, float z, float w, float alpha, float delay, float life, int time) {
        MARKS.add(new Mark(mode, c, null, null, s0, s1, rot, z, w, ONE, alpha, now() + delay, life, time));
    }

    /** A blow in ink: the star of white, the blue flung out of it, black threads. */
    private static void struck(ClientLevel level, Run c, Vec3 p, float k, RandomSource r) {
        mark(P_SPIKES, p, 0.9f * k, 1.5f * k, 0, 1.0f, 0, 0.95f, 0, 3.2f, CLOCK);
        mark(P_SPLASH, p, 0.8f * k, 2.1f * k, r.nextFloat() * 6.28f, r.nextInt(50), 0, 1f, 0.3f, 7, SPAN);
        mark(P_SPLASH, p, 1.0f * k, 2.5f * k, r.nextFloat() * 6.28f, r.nextInt(50), 1, 0.7f, 0.2f, 4, SPAN);
        for (int i = 0; i < 4; i++) fan(p, c.dir(r.nextGaussian(), r.nextGaussian() + 0.3, r.nextGaussian() + 0.4), (1.5f + r.nextFloat()) * k, 0.8f * k, 0.1f * i, 5f, i % 2 == 0 ? WHITEINK : SHARDS);
        darts(r, p, c.dir(0, 0.3, 1), (int) (12 * k), 1.8);
    }

    /** Small crosses of light on the air. */
    private static void stars(Vec3 p, double far, int n, RandomSource r) {
        for (int i = 0; i < n; i++)
            card(p.add(r.nextGaussian() * far, Math.abs(r.nextGaussian()) * far * 0.4, r.nextGaussian() * far), 0.75f, 0.25f, GLINT, 0.4f * i, 7f, 1f, i % 3 == 0 ? new float[]{0.02f, 0.03f, 0.10f} : new float[]{0.15f, 0.5f, 1f}, 20 * i, 0, false);
    }

    /** A claw across the ground: four torn lines, ink thrown along them, the ground in pieces. turn = from his forward, to the right. */
    private static void slashed(ClientLevel level, Run c, Vec3 g, double turn, float k, int life, RandomSource r) {
        Vec3 x = c.dir(Math.sin(turn), 0, Math.cos(turn)), y = new Vec3(-x.z, 0, x.x);
        flat(P_CLAWS, g.add(0, 0.05 + (turn < 0 ? 0.02 : 0), 0), x.scale(8.4 * k), y.scale(2.2 * k), 4, r.nextInt(40), 1f, life, CLOCK);
        for (int i = 0; i < 7; i++) {
            double s = (r.nextDouble() * 2 - 1) * 4.8 * k;
            mark(P_SPLASH, g.add(x.scale(s)).add(0, 0.5 + 0.4 * r.nextDouble(), 0), 0.8f * k, (1.5f + r.nextFloat()) * k, r.nextFloat() * 6.28f, r.nextInt(60), i % 4 == 3 ? 1 : 0, 1f, 0.5f + 0.3f * i, 8 + r.nextInt(5), SPAN);
        }
        for (int i = 0; i < 4; i++) {
            Vec3 o = g.add(y.scale((i - 1.5) * 0.7 * k)).add(0, 0.3, 0);
            BOLTS.add(new Bolt(o.subtract(x.scale(5.5 * k)), o.add(x.scale(5.5 * k)), 0.5f * k, i % 2 == 0 ? RUSH : RAY, now() + 0.15f * i, 4.5f));
        }
        mark(P_SPIKES, g.add(0, 0.6, 0), 1.6f * k, 2.6f * k, 0, 1f, 0, 0.9f, 0, 3f, CLOCK);
        stars(g.add(0, 0.6, 0), 2.6 * k, 6, r);
        SrCompassFx.lumps(c.ground, g, 16, 0.10f, 0.30f, 0.16, 0.40, 0.045, 18, r);
        grit(level, c, g, UP, 30);
        Distortion.add(g.add(0, 0.5, 0), UP, 1.0f, 6f, now(), 12, 0.9f);
        SeiranFx.sound(level, g, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.1f);
        SeiranFx.sound(level, g, SoundEvents.TRIDENT_RIPTIDE_2, 1.0f, 1.3f);
        SeiranFx.sound(level, g, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.5f);
    }

    /** What happens in the world at every tick, and all the sounds. */
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, boolean film) {
        RandomSource r = level.random;
        Vec3 o = a.position();
        double[] pl = SrPunishSystem.plan(c.d0, t);
        double d = pl[1], h = pl[2];
        Vec3 right = c.dir(0.72, 0, 0.69);
        if (t < LEAP) {
            for (int i = 1; i <= 3; i += 2) {
                Vec3 f = SeiranFx.limb(a, i, 1f);
                if (f != null) card(f, 0.5f, 0.9f, GLOW, 0f, 2.4f, 0.9f, CYAN, 0, 0, true);
            }
        }
        // the hands leave light behind whenever a claw is on its way
        if (t >= 14 && t < 27 || t >= BACK && t < 63 || t > 208 && t < 296) {
            Vec3 f = SeiranFx.limb(a, t % 2 == 0 ? 1 : 3, 1f);
            if (f != null) card(f, 0.28f, 0.5f, GLOW, 0f, 2.5f, 0.7f, BLUE, 0, 0, true);
        }
        switch (t) {
            case 1 -> {
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_CHARGE, 0.7f, 1.6f);
                SeiranFx.sound(level, o, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.6f);
            }
            case LEAP -> {
                // the bell of white smoke, the ground in slabs, a black star
                Vec3 g = at(c, a, 0, 0.06, 0);
                mark(P_SPIKES, g.add(0, 0.7, 0), 1.8f, 3.4f, 0, 1.1f, 1, 1f, 0, 3.4f, CLOCK);
                for (int i = 0; i < 4; i++) {
                    double q = 2.6 + 0.9 * i;
                    MARKS.add(new Mark(P_SWIRL, g.add(0, 0.04 + 0.35 * i, 0), X.scale(q), Z.scale(q), 0.45f, 1.25f, 0, i % 2 == 0 ? 2.2f : -1.6f, 0, ONE, 0.62f, now() + 1.1f * i, 13f, SPAN));
                }
                mark(P_BLOT, g.add(c.dir(0.9, 1.6, 0.8)), 0.9f, 1.3f, 0, 0.8f, 5, 1f, 0.4f, 5f, OPEN);
                for (int i = 0; i < 6; i++) fan(g, c.dir(r.nextGaussian() * 0.6, 1, r.nextGaussian() * 0.6), 2.0f + r.nextFloat(), 1.0f, 0.1f * i, 5f, WHITEINK);
                SrCompassFx.lumps(c.ground, g, 9, 0.34f, 0.62f, 0.34, 0.52, 0.050, 22, r);
                SrCompassFx.lumps(c.ground, g, 14, 0.10f, 0.24f, 0.20, 0.44, 0.050, 18, r);
                DustFx.burst(level, g, UP, c.ground, 8);
                stars(g, 1.6, 4, r);
                blow(level, a, 1.1f, 0.8f, true);
                SeiranFx.sound(level, o, SoundEvents.TRIDENT_RIPTIDE_3, 1.0f, 1.0f);
            }
            case 8, 11, 14 -> {
                ARCS.add(wind(at(c, a, 0, 2.6, 0), X, Z, 0.7f, 1.9f, 4.6f, 0.30f, 0.3f, PLAIN, 0.9f, 0f, 7f, r));
                SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.8f + 0.03f * t);
            }
            case SLASH1 -> {
                slashed(level, c, c.ground(0), 0.95, 1f, 92, r);
                blow(level, a, 1.6f, 0.7f, true);
            }
            case SLASH2 -> {
                slashed(level, c, c.ground(0), -0.95, 1f, 85, r);
                blow(level, a, 1.6f, 0.65f, true);
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_BOOM, 0.4f, 1.6f);
                // what is left of the ground in the middle of the cross
                SrCompassFx.lumps(c.ground, c.ground(0), 18, 0.22f, 0.46f, 0.05, 0.12, 0.030, 78, r);
                DISCS.add(new Disc(c.ground(0).add(0, 0.03, 0), X, Z, 1.6f, 2.1f, CRATER, PLAIN, 1f, 0.7f, 0f, now(), 84f));
            }
            case 29, 31, 33, 35 -> {
                Vec3 p = c.ground(0.2).add(0, 0.45, 0);
                struck(level, c, p.add(r.nextGaussian() * 0.2, 0, r.nextGaussian() * 0.2), 0.65f, r);
                SrCompassFx.lumps(c.ground, p, 5, 0.08f, 0.2f, 0.16, 0.34, 0.045, 14, r);
                blow(level, a, 0.7f, 1.1f, false);
            }
            case BACK -> {
                Vec3 p = at(c, a, 0, 0.5, 0.3);
                mark(P_SPIKES, p, 1.4f, 2.8f, 0, 1.1f, 1, 1f, 0, 3.4f, CLOCK);
                for (int i = 0; i < 2; i++) flat(P_SWIRL, p.add(0, -0.35 + 0.3 * i, 0), X.scale(2.2 + i), Z.scale(2.2 + i), 2f, 0, 0.9f, 12, SPAN);
                DustFx.burst(level, o, UP, c.ground, 6);
                blow(level, a, 0.9f, 1.2f, true);
            }
            case BACKED -> {
                DustFx.burst(level, o, c.fwd.scale(-1).add(0, 0.3, 0), c.ground, 8);
                SeiranFx.sound(level, o, SoundEvents.PLAYER_BIG_FALL, 0.8f, 1.0f);
            }
            case 46 -> SeiranFx.sound(level, o, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.8f);
            case DASH -> {
                Vec3 g = at(c, a, 0, 0.05, 2.2);
                flat(P_CLAWS, g, c.dir(0, 0, 2.9), c.dir(0.8, 0, 0), 3, 17, 1f, 50, CLOCK);
                for (int i = 0; i < 4; i++) BOLTS.add(new Bolt(at(c, a, 0.4 * i - 0.6, 0.5 + 0.3 * i, -0.8), at(c, a, 0.4 * i - 0.6, 0.7 + 0.3 * i, 4.2), 0.6f, i % 2 == 0 ? RUSH : RAY, now() + 0.2f * i, 5f));
                for (int i = 0; i < 5; i++) fan(at(c, a, 0, 0.1, -0.2), c.dir(r.nextGaussian() * 0.5, 0.5, -1), 1.8f, 0.8f, 0.1f * i, 5f, WHITEINK);
                SeiranFx.sound(level, o, SoundEvents.TRIDENT_RIPTIDE_3, 1.0f, 1.4f);
                blow(level, a, 0.8f, 1.2f, true);
            }
            case 56 -> {
                SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.8f);
                EffectsManager.shakeOnly(o, 0.6f, 6);
            }
            case CLAW -> {
                // the claw standing in the air, torn upwards through it; the ink behind
                Vec3 p = at(c, a, 0, 1.15, d);
                MARKS.add(new Mark(P_CLAWS, at(c, a, 0.25, 1.5, d + 0.15), c.dir(0, 1, 0.34).normalize().scale(2.7), c.dir(0, -0.34, 1).normalize().scale(0.95), 1, 1, 0, 4, 23, ONE, 1f, now(), 11, CLOCK));
                struck(level, c, p.add(c.dir(0, 0.1, 0.2)), 1.35f, r);
                mark(P_SPLASH, p.add(c.dir(0, 0.2, 0.9)), 1.2f, 2.9f, 0.4f, 8, 0, 1f, 0.2f, 10, SPAN);
                mark(P_SPLASH, p.add(c.dir(0, 0.5, 1.3)), 1.0f, 2.4f, 2.4f, 31, 0, 1f, 0.8f, 10, SPAN);
                SrCompassFx.lumps(c.ground, at(c, a, 0, 0, d), 12, 0.14f, 0.34f, 0.18, 0.38, 0.045, 18, r);
                Distortion.add(p, c.fwd, 1.2f, 6f, now(), 12, 1f);
                blow(level, a, 1.5f, 0.75f, true);
                SeiranFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_2, 1.0f, 1.2f);
            }
            case 73 -> SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
            case KICK -> {
                Vec3 p = at(c, a, -0.05, 1.5, d - 0.2);
                struck(level, c, p, 0.75f, r);
                for (int i = 0; i < 3; i++) ARCS.add(wind(p, right, UP, 0.5f + 0.3f * i, 1.3f + 0.4f * i, 5.0f, 0.2f, 0.3f, PLAIN, 0.85f, 0.4f * i, 9f, r));
                blow(level, a, 1.2f, 0.7f, true);
                SeiranFx.sound(level, p, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.5f, 0.7f);
            }
            case 80 -> {
                mark(P_SPIKES, at(c, a, -0.1, 1.5, d - 0.15), 0.8f, 1.6f, 0, 1.1f, 0, 1f, 0, 5f, CLOCK);
                SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.6f);
                EffectsManager.shakeOnly(o, 0.8f, 6);
            }
            case 88 -> {
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_BOOM, 0.6f, 1.2f);
                SeiranFx.sound(level, o, SoundEvents.BEACON_DEACTIVATE, 1.0f, 0.7f);
            }
            case 91 -> {
                SeiranFx.sound(level, o, SoundEvents.SKELETON_HURT, 1.2f, 0.5f);
                SeiranFx.sound(level, o, SoundEvents.TURTLE_EGG_CRACK, 1.4f, 0.5f);
                SeiranFx.sound(level, o, SoundEvents.ANVIL_LAND, 0.35f, 0.6f);
            }
            case 97, 102 -> SeiranFx.sound(level, o, SoundEvents.TURTLE_EGG_CRACK, 1.0f, 0.7f);
            case LET -> {
                // off it goes; the wheel of ink behind him
                Vec3 p = at(c, a, 0, 1.2, 0.4);
                for (int i = 0; i < 6; i++) BOLTS.add(new Bolt(p.add(c.dir(0, 0.14 * i - 0.35, 0)), p.add(c.dir(0, 0.10 * i - 0.55, 5.2)), 0.9f - 0.08f * i, i % 2 == 0 ? RUSH : RUSH_B, now() + 0.2f * i, 7f));
                MARKS.add(new Mark(P_CLAWS, p.add(c.dir(0.1, -0.1, 2.7)), c.dir(0, -0.05, 2.7), c.dir(0, 0.5, 0), 1, 1, 0, 3, 41, ONE, 1f, now(), 7, CLOCK));
                for (int i = 0; i < 3; i++) MARKS.add(new Mark(P_SPLASH, p.add(c.dir(0, 0, -0.5 - 0.2 * i)), UP.scale(1.7 + 0.5 * i), right.add(c.dir(0, 0, 0.5)).normalize().scale(1.7 + 0.5 * i), 0.7f, 1.4f, 0, 4 + 9 * i, 0, ONE, 1f, now() + 0.5f * i, 9, SPAN));
                struck(level, c, p.add(c.dir(0, 0.2, 0.3)), 1.2f, r);
                for (int i = 0; i < 3; i++) ARCS.add(wind(at(c, a, 0, 0.2 + 0.4 * i, 0), X, Z, 1.2f, 3.2f + 0.4f * i, 5f, 0.4f, 0.4f, PLAIN, 0.9f, 0.5f * i, 12f, r));
                DustFx.burst(level, o, UP, c.ground, 8);
                Distortion.add(p, c.fwd, 1.2f, 6f, now(), 12, 1f);
                blow(level, a, 1.7f, 0.6f, true);
                SeiranFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_3, 1.0f, 0.9f);
            }
            case 114 -> {
                Vec3 p = at(c, a, 0, 0.3, d);
                mark(P_SPIKES, p, 1.2f, 2.3f, 0, 1.1f, 1, 1f, 0, 3.4f, CLOCK);
                flat(P_SWIRL, p.add(0, -0.2, 0), X.scale(2.4), Z.scale(2.4), 2f, 0, 0.9f, 12, SPAN);
                SrCompassFx.lumps(c.ground, p, 10, 0.10f, 0.26f, 0.16, 0.34, 0.045, 16, r);
                grit(level, c, p, c.fwd, 16);
                SeiranFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.7f, 1.2f);
            }
            case 125 -> SeiranFx.sound(level, o, SoundEvents.ARMOR_EQUIP_LEATHER, 1.0f, 0.7f);
            case HAND -> {
                Vec3 f = SeiranFx.limb(a, 1, 1f);
                if (f == null) f = at(c, a, 0.4, 1.2, 0.4);
                mark(P_RING, f, 0.4f, 3.4f, 0, 0.86f, 0, 1f, 0, 9f, CLOCK);
                mark(P_RING, f, 0.2f, 1.9f, 0, 0.86f, 0, 0.8f, 1.5f, 9f, CLOCK);
                card(f, 3.4f, 0.5f, GLOW, 0f, 8f, 1f, CYAN, 0, 0, true);
                stars(f, 0.5, 5, r);
                SeiranFx.sound(level, o, SoundEvents.BEACON_ACTIVATE, 1.2f, 1.8f);
                SeiranFx.sound(level, o, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f, 0.7f);
            }
            case BURST -> {
                Vec3 p = at(c, a, 0, 1.0, 0);
                mark(P_SPIKES, p, 1.8f, 2.9f, 0, 1.0f, 0, 0.9f, 0, 4f, CLOCK);
                mark(P_RING, p, 0.6f, 2.6f, 0, 0.86f, 0, 1f, 0, 14f, CLOCK);
                mark(P_RING, p, 0.4f, 3.6f, 0, 0.86f, 0, 0.8f, 2f, 12f, CLOCK);
                for (int i = 0; i < 3; i++) flat(P_SWIRL, at(c, a, 0, 0.06 + 0.2 * i, 0), X.scale(2.4 + 0.8 * i), Z.scale(2.4 + 0.8 * i), i % 2 == 0 ? 2f : -2f, 0, 0.9f, 14 + 3 * i, SPAN);
                for (int i = 0; i < 12; i++) fan(p, c.dir(r.nextGaussian(), r.nextGaussian() + 0.2, r.nextGaussian()), 1.8f + r.nextFloat(), 0.6f, 0.15f * i, 6f, i % 2 == 0 ? SHARDS : WHITEINK);
                SrCompassFx.lumps(c.ground, at(c, a, 0, 0, 0), 16, 0.12f, 0.30f, 0.16, 0.36, 0.035, 24, r);
                EffectsManager.groundFractureDark(level, o, 1.6, false);
                Distortion.add(p, UP, 1.0f, 5f, now(), 14, 1f);
                blow(level, a, 1.3f, 0.8f, true);
                SeiranFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 1.2f, 0.5f);
                SeiranFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 1.2f, 0.5f);
            }
            case 177 -> {
                DustFx.burst(level, o, c.fwd.add(0, 0.3, 0), c.ground, 8);
                SeiranFx.sound(level, o, SoundEvents.TRIDENT_RIPTIDE_1, 0.8f, 1.5f);
            }
            case 183, 197, 207 -> {
                // its fist on his arm
                Vec3 p = at(c, a, t == 197 ? -0.15 : 0.15, 1.38, 0.42);
                mark(P_SPIKES, p, 0.45f, 0.85f, 0, 1.1f, 0, 1f, 0, 3f, CLOCK);
                card(p, 1.2f, 0.4f, GLOW, 0f, 5f, 1f, CYAN, 0, 0, true);
                ARCS.add(wind(p, right, UP, 0.25f, 0.9f, 5.4f, 0.12f, 0.2f, PLAIN, 0.9f, 0f, 7f, r));
                blow(level, a, 0.5f, 1.4f, false);
                SeiranFx.sound(level, p, SoundEvents.SHIELD_BLOCK, 0.9f, 1.3f);
            }
            case 191, 203 -> {
                Vec3 p = at(c, a, 0, 1.2, d - 0.25);
                struck(level, c, p, 0.6f, r);
                for (int i = 0; i < 2; i++) ARCS.add(wind(p, right, UP, 0.3f + 0.2f * i, 1.1f + 0.3f * i, 5.4f, 0.16f, 0.2f, PLAIN, 0.9f, 0.5f * i, 8f, r));
                blow(level, a, 0.8f, 1.1f, false);
            }
            case 209 -> {
                MARKS.add(new Mark(P_RUSH, at(c, a, -0.25, 1.4, d - 0.2), c.dir(0, 0, 1.2), UP.scale(0.45), 1, 1, 0, 4, 0, ONE, 1f, now(), 4f, SPAN));
                SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.1f, 0.7f);
            }
            case FACE -> {
                Vec3 p = at(c, a, 0, 1.48, d - 0.2);
                struck(level, c, p, 1.1f, r);
                mark(P_RING, p, 0.3f, 2.0f, 0, 0.86f, 0, 1f, 0, 8f, CLOCK);
                // the white ribbon his fist leaves, folded; it comes apart in lines
                for (int i = 0; i < 4; i++) ARCS.add(new Arc(at(c, a, 0, 1.5 + 0.05 * i, 0.2), c.dir(0, 0.15, 1), c.dir(-1, 0.25, 0), 0.75f + 0.1f * i, 1.2f + 0.16f * i, -1.2f, 3.4f, 0.16f, 0.5f, GUST, PLAIN, 1f, now() + 0.5f * i, 9f, false));
                stars(p, 0.8, 4, r);
                Distortion.add(p, c.fwd, 0.9f, 4.5f, now(), 10, 1f);
                blow(level, a, 1.4f, 0.75f, true);
            }
            case BELLY1, BELLY2 -> {
                Vec3 p = at(c, a, 0, 1.02, d - 0.15);
                struck(level, c, p, 0.95f, r);
                for (int i = 0; i < 3; i++) mark(P_RING, p.add(c.dir(0, 0, 0.1 * i)), 0.25f, 1.0f + 0.4f * i, 0, 0.86f, 0, 0.9f, 0.7f * i, 7f, CLOCK);
                for (int i = 0; i < 4; i++) BOLTS.add(new Bolt(at(c, a, 0.08 * i - 0.1, 1.2 - 0.07 * i, -0.4), at(c, a, 0.08 * i - 0.1, 0.95 + 0.04 * i, d + 0.9), 0.14f, RAY, now() + 0.1f * i, 5f));
                blow(level, a, 1.2f, 0.8f, true);
            }
            case THROW -> {
                Vec3 p = at(c, a, 0, 1.1, d - 0.2);
                struck(level, c, p, 1.5f, r);
                for (int i = 0; i < 5; i++) BOLTS.add(new Bolt(p, p.add(c.dir(r.nextGaussian() * 0.3, 0.1 * i, 4)), 0.8f, i % 2 == 0 ? RUSH : RUSH_B, now() + 0.2f * i, 6f));
                for (int i = 0; i < 2; i++) flat(P_SWIRL, at(c, a, 0, 0.06 + 0.3 * i, 0.6), X.scale(2.8 + i), Z.scale(2.8 + i), 2f, 0, 0.9f, 12, SPAN);
                Distortion.add(p, c.fwd, 1.2f, 6f, now(), 12, 1f);
                blow(level, a, 1.7f, 0.6f, true);
                SeiranFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.2f);
            }
            case 278 -> DustFx.burst(level, o, c.fwd.add(0, 0.3, 0), c.ground, 8);
            case PALMS -> {
                Vec3 p = at(c, a, 0, 1.15, d - 0.25);
                for (int i = 0; i < 3; i++) ARCS.add(wind(p, right, UP, 0.3f + 0.15f * i, 1.0f + 0.3f * i, 4.8f, 0.14f, 0.2f, PLAIN, 0.8f, 0.6f * i, 9f, r));
                SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_STRONG, 1.0f, 0.7f);
                EffectsManager.shakeOnly(o, 0.5f, 5);
            }
            case FREE -> {
                push(level, c, a, d, 0.9f, r);
                blow(level, a, 1.4f, 0.75f, true);
            }
            case WHEEL -> {
                Vec3 p = at(c, a, 0, 1.4, 0);
                mark(P_RING, p, 0.4f, 3.0f, 0, 0.86f, 0, 1f, 0, 12f, CLOCK);
                SeiranFx.sound(level, o, SoundEvents.BEACON_ACTIVATE, 1.2f, 1.2f);
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_CHARGE, 0.9f, 1.0f);
            }
            case 299, 301, 304 -> SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.6f);
            case 308 -> SeiranFx.sound(level, o, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.2f, 0.7f);
            case 315 -> {
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.4f);
                SeiranFx.sound(level, o, SoundEvents.BEACON_DEACTIVATE, 1.0f, 0.7f);
            }
            case 319 -> {
                SeiranFx.sound(level, o, SoundEvents.SKELETON_HURT, 1.2f, 0.5f);
                SeiranFx.sound(level, o, SoundEvents.TURTLE_EGG_CRACK, 1.4f, 0.5f);
            }
            case BLOW -> {
                push(level, c, a, d, 1.25f, r);
                flat(P_SCRATCH, at(c, a, 0, 0.05, 0.3), X.scale(4.5), Z.scale(4.5), 3, 0, 0.9f, 40, CLOCK);
                blow(level, a, 1.8f, 0.55f, true);
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_BOOM, 0.9f, 0.9f);
            }
            case 336, 348, 360 -> SeiranFx.sound(level, o, SoundEvents.WARDEN_HEARTBEAT, 1.3f, 0.7f);
            case BLAST -> {
                // the road torn through the ground, from far behind him to the horizon
                Vec3 g = at(c, a, 0, 0.06, 0);
                flat(P_SCRATCH, g.add(c.dir(0, 0, 1.5)), X.scale(15), Z.scale(15), 9, 0, 1f, 36, CLOCK);
                for (int i = 0; i < 2; i++) flat(P_SWIRL, g.add(0, 0.1 + 0.3 * i, 0), X.scale(6 + 3 * i), Z.scale(6 + 3 * i), i % 2 == 0 ? 2f : -2f, 0, 0.45f, 18 + 3 * i, SPAN);
                MARKS.add(new Mark(P_ROAD, g.add(c.dir(0, 0.45, -13)), c.dir(6.4, 0, 0), c.dir(0, 0, 44), 1, 1, 0, 5, 0, ONE, 1f, now(), 26, CLOCK));
                Vec3 p = at(c, a, 0, 1.4, 2.2);
                struck(level, c, p, 2.2f, r);
                for (int i = 0; i < 5; i++) mark(P_SPLASH, p.add(c.dir(r.nextGaussian() * 2.2, 0.6 + r.nextDouble() * 1.6, r.nextGaussian())), 1.2f, 3.2f, r.nextFloat() * 6.28f, r.nextInt(70), i % 2, 1f, 0.6f * i, 11, SPAN);
                for (int i = 0; i < 5; i++) {
                    float lean = 0.9f - 0.45f * i;
                    ARCS.add(new Arc(at(c, a, 0, 0.4, 1.5), c.dir(1, 0.10 * i, 0), c.dir(0, 1, 0.5), 2.4f + 0.9f * i, 5.0f + 1.4f * i, lean, 2.2f, 0.9f, 0.4f, GUST, PLAIN, 0.9f, now() + 0.6f * i, 15f, false));
                }
                
                SrCompassFx.lumps(c.ground, g, 30, 0.2f, 0.6f, 0.30, 0.62, 0.030, 44, r);
                EffectsManager.groundFractureDark(level, at(c, a, 0, 0.1, 1.0), 2.6, false);
                Distortion.add(p, c.fwd, 2.0f, 11f, now(), 18, 1f);
                stars(p, 3.0, 8, r);
                PhotonFx.lightBurst(g);
                blow(level, a, 2.2f, 0.45f, true);
                SeiranFx.sound(level, g, SoundEvents.DRAGON_FIREBALL_EXPLODE, 1.2f, 0.6f);
                SeiranFx.sound(level, g, SoundEvents.GENERIC_EXPLODE, 1.5f, 0.5f);
                SeiranFx.sound(level, g, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6f, 0.8f);
            }
            case 373, 376, 379 -> {
                for (int i = 0; i < 4; i++) {
                    Vec3 f = at(c, a, r.nextGaussian() * 3.5, 0.05, 2 + r.nextGaussian() * 4);
                    BOLTS.add(new Bolt(f, f.add(c.dir(r.nextGaussian() * 1.2, 3 + 2 * r.nextDouble(), 1)), 0.5f, i % 2 == 0 ? RUSH : RAY, now() + 0.4f * i, 9f));
                }
                ARCS.add(new Arc(at(c, a, 0, 0.3, 2), right, UP, 3f, 6f, 0.2f * (t - 374), 2.8f, 0.7f, 0.5f, GUST, PLAIN, 0.8f, now(), 14f, false));
            }
            case SIGN_A, SIGN_B -> {
                Vec3 p = at(c, a, 0, 4.3, 3.0);
                mark(P_GLYPH, p, 3.6f, 2.7f, 0, t == SIGN_A ? 0 : 1, 0.55f, 1f, 0, 4.2f, SIGN);
                mark(P_BLOT, p, 2.6f, 3.6f, 0, 0.9f, r.nextInt(40), 0.55f, 0, 5, OPEN);
                card(p, 7f, 9f, GLOW, 0f, 6f, 0.9f, BLUE, 0, 0, true);
                stars(p, 2.2, 4, r);
                EffectsManager.shakeOnly(o, 1.0f, 6);
                SeiranFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 0.9f, t == SIGN_A ? 1.0f : 0.85f);
                SeiranFx.sound(level, o, SoundEvents.BELL_BLOCK, 1.2f, t == SIGN_A ? 0.8f : 0.65f);
            }
            case LAND -> {
                if (v != null) {
                    DustFx.burst(level, v.position().add(0, 0.1, 0), UP, c.ground, 6);
                    SeiranFx.sound(level, v.position(), SoundEvents.PLAYER_BIG_FALL, 1.0f, 0.7f);
                }
            }
            case SIGN_C -> {
                // the last of them, burning on its own smoke
                Vec3 p = at(c, a, 0, 4.3, 3.0);
                mark(P_BLOT, p, 4.6f, 5.4f, 0, 1f, 12, 0.96f, 0, 22, OPEN);
                mark(P_BLOT, p.add(0, 0.3, 0), 4.0f, 4.8f, 2.1f, 1f, 27, 0.9f, 0.4f, 18, OPEN);
                
                mark(P_GLYPH, p, 3.6f, 3.0f, 0, 2, 0.8f, 1f, 0, 36, SIGN);
                mark(P_SPLASH, p, 2.4f, 4.8f, 1, 11, 1, 0.9f, 0, 9, SPAN);
                stars(p, 2.8, 7, r);
                darts(r, p, UP, 30, 3.0);
                for (int i = 0; i < 2; i++) ARCS.add(wind(p, right, UP, 2.4f, 4.4f + i, 4.8f, 0.4f, 0.2f, PLAIN, 0.8f, 1f * i, 16f, r));
                EffectsManager.shakeOnly(o, 1.6f, 10);
                SeiranFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 1.3f, 0.6f);
                SeiranFx.sound(level, o, SoundEvents.BELL_BLOCK, 1.5f, 0.5f);
                SeiranFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 1.2f, 0.5f);
            }
            default -> {
            }
        }
        for (int i = 0; i < DARK.length; i++) if (t == DARK[i]) {
            // the claws of the dark (whoever is not shown it sees them cross the air)
            Vec3 p = at(c, a, 0, 1.15, d * 0.6);
            if (!film) {
                double w = CURVES[i][0];
                Vec3 x = c.dir(0, Math.sin(w), Math.cos(w)), y = c.dir(0, -Math.cos(w), Math.sin(w));
                MARKS.add(new Mark(P_FIRECLAW, p, x.scale(1.9), y.scale(1.9), 1, 1, 0, 4, i, ONE, 1f, now(), 8, CLOCK));
                struck(level, c, at(c, a, 0, 1.1, d - 0.1), 0.7f, r);
            }
            blow(level, a, 0.9f, 0.9f + 0.05f * i, false);
            SeiranFx.sound(level, o, SoundEvents.PLAYER_ATTACK_SWEEP, 1.1f, 0.6f + 0.07f * i);
            SeiranFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.6f, 1.3f);
        }
        // the two blows he is seen giving between them
        if (t == 250 || t == 260) {
            struck(level, c, at(c, a, 0, 1.1, d - 0.15), 0.8f, r);
            blow(level, a, 0.9f, 1.0f, true);
        }
        if (t > BURST && t < 177) {
            // the fire round him: threads of it, the ring of it
            if (t % 2 == 0) ARCS.add(new Arc(at(c, a, 0, 1.0, 0), right.add(c.dir(0, 0, 0.5)).normalize(), UP, 1.25f, 1.7f, r.nextFloat() * 6.28f, 2.4f, 0.13f, 0.2f, RUSH, PLAIN, 0.9f, now(), 5f, false));
            if (t % 3 == 0) PhotonFx.blueEmbers(at(c, a, r.nextGaussian() * 0.6, 0.8 + r.nextDouble(), r.nextGaussian() * 0.6), 0.8f);
            SeiranFx.fleck(r, at(c, a, r.nextGaussian(), r.nextDouble() * 2, r.nextGaussian()));
        }
        if (t > BLOW && t < BLAST) {
            // while everything stands still: threads of wind about the two
            if (t % 5 == 0) ARCS.add(wind(at(c, a, 0, 0.3 + 1.4 * r.nextDouble(), d * 0.5 * r.nextDouble()), X, Z, 1.0f, 1.9f, 2.6f, 0.10f, 0.4f, PLAIN, 0.55f, 0f, 14f, r));
            SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 1.6, r.nextDouble() * 2.2, 1 + r.nextGaussian() * 1.6));
        }
        if (t > BLAST && t < SIGN_C + 22) for (int i = 0; i < 4; i++) SeiranFx.fleck(r, at(c, a, r.nextGaussian() * 4, r.nextDouble() * 4, 2 + r.nextGaussian() * 4));
        if (!film && t > WHEEL && t < THRUST) for (int i = 1; i <= 3; i += 2) {
            Vec3 f = SeiranFx.limb(a, i, 1f);
            if (f != null) card(f, 0.7f, 0.4f, GLOW, 0f, 3f, 0.9f, CYAN, 0, 0, true);
        }
    }

    /** Bits of the ground he began on (what lies there now may be one of Epic Fight's broken blocks: no picture of its own). */
    private static void grit(ClientLevel level, Run c, Vec3 at, Vec3 dir, int n) {
        if (c.ground.isAir()) return;
        RandomSource r = level.random;
        DustFx.burst(level, at.add(0, 0.2, 0), dir.add(0, 0.6, 0), c.ground, Math.max(3, n / 3));
        var bits = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, c.ground);
        for (int i = 0; i < n; i++)
            level.addParticle(bits, at.x + r.nextGaussian() * 0.5, at.y + 0.1, at.z + r.nextGaussian() * 0.5, dir.x * 0.2 + r.nextGaussian() * 0.15, 0.2 + r.nextDouble() * 0.35, dir.z * 0.2 + r.nextGaussian() * 0.15);
    }

    /** The palms let go: a line of light through the two of them, the air wound up round where it was. */
    private static void push(ClientLevel level, Run c, LivingEntity a, double d, float k, RandomSource r) {
        Vec3 p = at(c, a, 0, 1.15, d - 0.2);
        for (int i = 0; i < 3; i++) BOLTS.add(new Bolt(at(c, a, 0, 1.15 + 0.05 * i, -4.5), at(c, a, 0, 1.2 + 0.05 * i, d + 5.5), (0.75f - 0.2f * i) * k, RAY, now() + 0.2f * i, 6f));
        mark(P_SPIKES, p, 1.1f * k, 1.9f * k, 0, 1f, 0, 0.95f, 0, 3.4f, CLOCK);
        mark(P_SPLASH, p.add(c.dir(0, 0.4, 0.6)), 1.0f * k, 2.4f * k, r.nextFloat() * 6, r.nextInt(60), 0, 1f, 0.4f, 9, SPAN);
        for (int i = 0; i < 6; i++) ARCS.add(wind(at(c, a, 0, 0.15 + 0.42 * i, d + 0.25), X, Z, (0.6f + 0.10f * i) * k, (1.2f + 0.15f * i) * k, 4.4f, 0.26f, 0.9f, i % 3 == 2 ? new float[]{0.35f, 0.65f, 1f} : PLAIN, 0.9f, 0.35f * i, 12f, r));
        for (int i = 0; i < 2; i++) flat(P_SWIRL, at(c, a, 0, 0.06 + 0.2 * i, 0.4), X.scale((2.4 + i) * k), Z.scale((2.4 + i) * k), 2f, 0, 0.9f, 15, SPAN);
        DustFx.burst(level, a.position(), c.fwd, c.ground, 8);
        SrCompassFx.lumps(c.ground, at(c, a, 0, 0, 0.6), 10, 0.10f, 0.26f, 0.16, 0.34, 0.045, 18, r);
        darts(r, p, c.dir(0, 0.2, 1), 24, 1.6);
        Distortion.add(p, c.fwd, 1.2f * k, 6f, now(), 12, 1f);
        SeiranFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_2, 1.0f, 1.0f);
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

    private static void picture(ResourceLocation tex) {
        Minecraft.getInstance().getTextureManager().getTexture(tex).setFilter(true, false);
        RenderSystem.setShaderTexture(0, tex);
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

    /** A picture facing the camera: size = half its width, turned by 'rot'; standing = it stands on 'at'. */
    private static void board(Matrix4f m, int mode, float t, float z, float w, Vec3 at, double size, float rot, boolean standing, float[] col, float k) {
        if (k <= 0.004f) return;
        Vec3 n = at.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : at.normalize(), x0 = Math.abs(n.y) > 0.98 ? new Vec3(1, 0, 0) : n.cross(UP).normalize(), y0 = standing ? UP : x0.cross(n).normalize();
        double cs = Math.cos(rot), sn = Math.sin(rot);
        Vec3 sx = x0.scale(cs).add(y0.scale(sn)).scale(size), sy = y0.scale(cs).subtract(x0.scale(sn)).scale(size);
        draw(mode, t, z, w, b -> {
            Vec3 lo = standing ? at : at.subtract(sy), hi = standing ? at.add(sy.scale(1.6)) : at.add(sy);
            float v0 = standing ? 0 : -1, v1 = standing ? 1.6f : 1;
            p(b, m, lo.subtract(sx), -1, v0, col, k);
            p(b, m, lo.add(sx), 1, v0, col, k);
            p(b, m, hi.add(sx), 1, v1, col, k);
            p(b, m, hi.subtract(sx), -1, v1, col, k);
        });
    }

    private static void light(Matrix4f m, Vec3 at, double size, float core, float streak, float[] col, float k) {
        board(m, P_LIGHT, 0, core, streak, at, size, 0, false, col, k);
    }

    private static void draw(Matrix4f m, Mark q, Vec3 cam, float time) {
        float age = time - q.born, u = age / q.life;
        if (age < 0 || u > 1) return;
        float t = q.time == SPAN ? u : age, z = q.z, w = q.w, k = q.alpha * (1 - ramp(q.time == SPAN ? 0.65f : 0.8f, 1f, u)), size = Mth.lerp(1 - (1 - u) * (1 - u), q.s0, q.s1);
        if (q.time == OPEN) z = q.z * (0.35f + 0.65f * ramp(0, 1.6f, age));
        if (q.time == SIGN) {
            // (white at first; it burns out in the last part of its life)
            z = q.z + 0.98f * (1 - ramp(q.w, 1f, u));
            w = 1 - ramp(0, 2.2f, age);
            k = q.alpha;
            size = Mth.lerp(ramp(0, 1.5f, age), q.s0, q.s1);
        }
        Vec3 c = q.c.subtract(cam);
        if (q.mode == P_GLYPH) picture(GLYPHS);
        if (q.x == null) {
            board(m, q.mode, t, z, w, c, size, q.rot, false, q.col, k);
            return;
        }
        Vec3 x = q.x.scale(size), y = q.y.scale(size);
        boolean road = q.mode == P_ROAD;
        float a = k;
        draw(q.mode, t, z, w, b -> {
            Vec3 lo = road ? c : c.subtract(y), hi = c.add(y);
            float v0 = road ? 0 : -1;
            p(b, m, lo.subtract(x), -1, v0, q.col, a);
            p(b, m, lo.add(x), 1, v0, q.col, a);
            p(b, m, hi.add(x), 1, 1, q.col, a);
            p(b, m, hi.subtract(x), -1, 1, q.col, a);
        });
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        boolean last = event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!last && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ALL.isEmpty() && MARKS.isEmpty() || broken || !ready()) return;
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
                Matrix4f m = event.getPoseStack().last().pose();
                float time = now() + partial;
                MARKS.removeIf(q -> time - q.born > q.life || q.born - time > 40);
                plain(false);
                // what lies on the ground first, the signs last
                for (Mark q : MARKS) if (q.x != null) draw(m, q, cam, time);
                for (Mark q : MARKS) if (q.x == null && q.mode != P_GLYPH) draw(m, q, cam, time);
                for (Mark q : MARKS) if (q.mode == P_GLYPH) draw(m, q, cam, time);
                for (Run run : ALL.values()) if (run.target >= 0) pieces(m, run, base(run, partial).subtract(cam), run.t + partial, partial);
            }
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] claws film disabled", ex);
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

    /** One of the two, under a light of one colour, p = where (seen from the camera). */
    private static void someone(Minecraft mc, PoseStack ps, Entity who, Vec3 p, float partial, float r, float g, float b) {
        if (!(who instanceof LivingEntity e) || e.isRemoved()) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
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

    private static Vec3 seen(Entity e, float partial, Vec3 cam) {
        return new Vec3(Mth.lerp(partial, e.xo, e.getX()) - cam.x, Mth.lerp(partial, e.yo, e.getY()) - cam.y, Mth.lerp(partial, e.zo, e.getZ()) - cam.z);
    }

    /** What goes with him in the world (o = where he stands, seen from the camera). */
    private static void pieces(Matrix4f m, Run run, Vec3 o, float t, float partial) {
        if (t >= HAND - 0.5f && t < BURST) {
            // the light in his hand
            Vec3 f = o.add(v2(run, body(run, "Hand_R", v(0, -0.22, 0), partial, v(0.4, 1.3, 0.3))));
            float k = ramp(HAND - 0.5f, HAND, t) * (1 - 0.75f * ramp(HAND + 2, HAND + 8, t)), beat = 0.9f + 0.1f * Mth.sin(t * 2.1f);
            light(m, f, 2.4, 0.10f, 1.4f, CYAN, k);
            light(m, f, 0.75, 0.22f, 0.8f, BLUE, beat);
        }
        if (t >= BURST - 0.3f && t < 177) {
            float k = ramp(BURST - 0.3f, BURST + 1, t) * (1 - ramp(171, 177, t)), beat = 0.9f + 0.1f * Mth.sin(t * 1.7f);
            Vec3 at = o.add(0, 1.0, 0);
            light(m, at, 3.6, 0, 0.5f, CYAN, 0.75f * k * beat);
            board(m, P_FLAME, t, 1, 0.75f, o.add(0, -0.1, 0), 1.5, 0, true, ONE, 0.75f * k * (1 - 0.5f * ramp(162, 170, t)));
            board(m, P_FLAME, t + 40, 1, 0.6f, o.add(run.dir(0.2, -0.1, -0.5)), 1.1, 0, true, ONE, 0.6f * k);
            board(m, P_RING, t, 0.86f, 0, at, 1.75 + 0.05 * Math.sin(t * 0.9), 0, false, ONE, k * beat);
            board(m, P_RING, t, 0.86f, 0, at, 1.45, 0, false, ONE, 0.5f * k);
        }
        if (t >= BLOW && t < BLAST) {
            // the light left between the palms and its chest
            float k = 1 - 0.8f * ramp(BLOW, BLOW + 8, t), beat = 0.9f + 0.1f * Mth.sin(t * 0.8f);
            light(m, o.add(run.dir(0, 1.12, 0.95)), 2.6, 0.06f, 1.2f, CYAN, k * beat);
        }
        if (t >= BLAST - 0.3f && t < BLAST + 12) light(m, o.add(run.dir(0, 1.4, 2.0)), 8, 0.12f, 0.6f, CYAN, 1 - ramp(BLAST + 2, BLAST + 12, t));
    }

    // ================================================================== the film: the dark, and what lies over the picture
    private static void film(Minecraft mc, PoseStack ps, Run run, Vec3 cam, float t, float partial) {
        mc.getMainRenderTarget().bindWrite(false);
        Matrix4f m = ps.last().pose();
        Vec3 o = base(run, partial).subtract(cam);
        Entity he = mc.level.getEntity(run.owner), it = mc.level.getEntity(run.target);
        FogRenderer.setupNoFog();
        Lighting.setupLevel(m);
        plain(false);
        if (inWorld(t)) {
            over(t);
            return;
        }
        // (nothing of the world hides the two of them)
        RenderSystem.depthMask(true);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        plain(false);
        if (t < LET + 2) {
            bones(HEAD_RAYS, RAYS1, RAYS1 + 3.4f, t);
            return;
        }
        if (t < 271) {
            shadows(mc, ps, m, run, cam, o, he, it, t, partial);
            return;
        }
        if (t < 280) {
            // one instant of the blow: the two of them white on black, a bar of light across
            tint(new float[]{0f, 0.004f, 0.02f}, 1);
            float k = ramp(271, 273.6f, t);
            Vec3 p = o.add(run.dir(0, 1.15, 0.9));
            float[] f = onScreen(m, p);
            screen(P_SPLASH, 0.25f + 0.2f * k, 12, 0, f[0], f[1], 0.85f, ONE, 0.9f);
            screen(P_SPIKES, t, 1.1f + 0.2f * k, 0, f[0] - 0.12f, f[1] + 0.1f, 0.34f, ONE, 1);
            screen(P_SPIKES, t + 30, 1.0f, 0, f[0] - 0.05f, f[1] - 0.50f, 0.22f, ONE, 1);
            someone(mc, ps, it, seen(it, partial, cam), partial, 40, 40, 40);
            someone(mc, ps, he, o, partial, 40, 40, 40);
            screen(P_LIGHT, 0, 0.03f, 3.5f, f[0], f[1], 2.6f, new float[]{0.55f, 0.85f, 1f}, 1);
            white(0.8f * (1 - ramp(271, 271.8f, t)) + ramp(273f, 273.8f, t) * 0.8f);
            return;
        }
        if (t >= RAYS2) {
            bones(CHEST_RAYS, RAYS2, RAYS2 + 3.6f, t);
            white(ramp(BLOW - 1.0f, BLOW - 0.3f, t));
            return;
        }
        // ---- the world gone dark round him: the arms wheel, the palms go to its chest
        float k = ramp(WHEEL, WHEEL + 2, t);
        screen(P_NIGHT, t, 0.84f * k, 0.3f, 0, 0, 1, ONE, 1);
        Vec3 p = o.add(0, 1.25, 0);
        float flash = 1 - ramp(WHEEL, WHEEL + 5, t), glow = 0.55f + 0.1f * Mth.sin(t * 0.9f);
        if (t < GATHERED) {
            light(m, p.add(run.dir(0, 0, -0.8)), 4.2, 0, 0, BLUE, 0.55f * k);
            board(m, P_RING, t, 0.86f, 0, p.add(run.dir(0, 0, -0.6)), 1.7 + 0.12 * (t - WHEEL), 0, false, ONE, 0.7f * k);
            board(m, P_RING, t, 0.86f, 0, p.add(run.dir(0, 0, -0.8)), 2.6 + 0.16 * (t - WHEEL), 0, false, ONE, 0.4f * k);
        } else {
            light(m, o.add(run.dir(0.4, 1.1, 0.8)), 2.6, 0, 0, BLUE, 0.5f);
            someone(mc, ps, it, seen(it, partial, cam), partial, 0.72f, 0.86f, 1.10f);
        }
        someone(mc, ps, he, o, partial, 1.0f, 1.06f, 1.18f);
        for (String hand : new String[]{"Hand_R", "Hand_L"}) {
            Vec3 f = o.add(v2(run, body(run, hand, v(0, -0.22, 0), partial, v(0.3, 1.2, 0.4))));
            light(m, f, 0.9, 0.10f, 0.6f, CYAN, glow * k);
        }
        // strokes of air where the arms went
        if (t < GATHERED) {
            float a = t - WHEEL;
            board(m, P_SWIRL, 0.35f + 0.03f * a, 2.2f, 0, p.add(run.dir(0, 0, 0.35)), 1.15, a * 0.5f, false, new float[]{0.6f, 0.8f, 1f}, 0.35f * k);
        }
        light(m, p.add(run.dir(0, 0.1, 0.4)), 4.6, 0.22f, 1.0f, CYAN, flash);
        tint(new float[]{0.80f, 0.94f, 1f}, 0.85f * (1 - ramp(WHEEL, WHEEL + 2.2f, t)));
        white(0.5f * wash(t, GATHERED, 1.2f));
    }

    /** Light and colour over the picture of the world. */
    private static void over(float t) {
        // (white a moment at every blow)
        float w = 0.65f * wash(t, LEAP, 1.6f) + 0.7f * wash(t, SLASH1, 1.6f) + 0.6f * wash(t, SLASH2, 1.6f) + 0.5f * wash(t, BACK, 1.4f) + 0.8f * wash(t, CLAW, 1.6f) + 0.5f * wash(t, KICK, 1.2f) + 0.7f * wash(t, 80, 2.2f)
                + 0.85f * wash(t, LET + 0.5f, 1.6f) + 0.35f * wash(t, 114, 1.4f) + wash(t, HAND, 3.2f) + 0.9f * wash(t, BURST, 2.4f) + 0.35f * wash(t, 183, 1) + 0.4f * wash(t, 191, 1) + 0.35f * wash(t, 197, 1) + 0.4f * wash(t, 203, 1)
                + 0.35f * wash(t, 207, 1) + 0.9f * wash(t, FACE, 1.8f) + 0.5f * wash(t, BELLY1, 1.3f) + 0.5f * wash(t, BELLY2, 1.3f) + 0.8f * wash(t, FREE, 1.6f) + wash(t, BLOW, 3f);
        // blue at the edges of the hard ones
        float b = 0.45f * wash(t, SLASH1, 5) + 0.45f * wash(t, SLASH2, 5) + 0.55f * wash(t, CLAW, 7) + 0.4f * wash(t, LET + 0.5f, 7) + 0.4f * wash(t, FACE, 6) + 0.35f * wash(t, BELLY1, 5) + 0.35f * wash(t, BELLY2, 4) + 0.3f * wash(t, BLOW, 8);
        tint(new float[]{0.05f, 0.30f, 1f}, 0.55f * b);
        // its fist coming at him: black and blue torn across the picture
        if (t >= 208.2f && t < 212.6f) screen(P_RUSH, ramp(208.2f, 212.6f, t), 3, 0, 0, 0.1f, 1, ONE, 0.95f);
        if (t >= DASH && t < DASH + 4) screen(P_RUSH, ramp(DASH, DASH + 4, t), 8, 0, 0, -0.2f, 1, ONE, 0.8f);
        // ---- the blast: white; then one colour after another over everything
        if (t >= BLAST - 1) {
            w += ramp(BLAST - 1, BLAST, t) * (1 - 0.60f * ramp(BLAST, BLAST + 1.5f, t) - 0.40f * ramp(BLAST + 1.5f, BLAST + 6, t));
            veil(t, 379.5f, 5.0f, new float[]{0.02f, 0.14f, 0.80f}, 0.72f);
            veil(t, SIGN_A, 4.2f, new float[]{0.03f, 0.62f, 0.95f}, 0.60f);
            veil(t, SIGN_B, 4.2f, new float[]{0.06f, 0.22f, 0.98f}, 0.62f);
            veil(t, 392.7f, 2.5f, new float[]{0.20f, 0.52f, 1f}, 0.72f);
            veil(t, SIGN_C, 20f, new float[]{0.16f, 0.36f, 0.85f}, 0.46f);
        }
        white(w);
    }

    /** A colour over everything: at once, then slowly off. */
    private static void veil(float t, float at, float life, float[] col, float k) {
        if (t >= at && t < at + life) tint(col, k * (1 - 0.35f * ramp(at, at + life * 0.5f, t) - 0.65f * ramp(at + life * 0.5f, at + life, t)));
    }

    /** A flash: full at 'at', gone 'long' ticks later. */
    private static float wash(float t, float at, float ticks) {
        return t < at ? 0 : 1 - ramp(at, at + ticks, t);
    }

    /** Through the skin: whole, turned over, struck, broken. */
    private static void bones(ResourceLocation tex, float from, float broken, float t) {
        picture(tex);
        float u = t - from, shiver = t < broken + 3 ? 0.03f * (1 - ramp(broken, broken + 3, t)) : 0, zoom = 1.04f + 0.004f * u + 0.10f * (1 - ramp(broken, broken + 2.5f, t)) * (t >= broken ? 1 : 0);
        float x = shiver * Mth.sin(t * 13), y = shiver * Mth.sin(t * 17 + 1);
        if (u < 1.8f) screen(P_XRAY, 0, 0, 1, x, y, zoom, ONE, 1);
        else if (t < broken) screen(P_XRAY, 0, 0, 2, x, y, zoom, ONE, 1);
        else screen(P_XRAY, 1 - ramp(broken, broken + 2.2f, t), 1, 0, x, y, zoom, ONE, 1);
        white(0.8f * wash(t, from, 0.9f) + 0.9f * wash(t, broken, 1.0f));
    }

    /** The claws in the dark: the two of them black on blue, the strokes of fire. */
    private static void shadows(Minecraft mc, PoseStack ps, Matrix4f m, Run run, Vec3 cam, Vec3 o, Entity he, Entity it, float t, float partial) {
        int n = 0;
        while (n < DARKS.length - 1 && t >= DARKS[n + 1][0]) n++;
        float age = t - DARKS[n][0];
        Vec3 p = o.add(run.dir(0, 1.1, 0.55));
        float[] f = onScreen(m, p), q = CURVES[n];
        float wide = 1.05f / (float) Math.max(1.5, p.length()) * RenderSystem.getProjectionMatrix().m11();
        screen(P_PAPER, t, 0.35f, 0, 0, 0, 1, ONE, 1);
        if (n == DARKS.length - 1) screen(P_BLOT, 0, 0.4f + 0.6f * ramp(0, 1.5f, age), 7, f[0] + 0.1f, f[1] + 0.1f, 1.7f * wide, ONE, 0.96f);
        // (one stroke behind them, one before)
        stroke(m, p.add(run.dir(0.6, 0, 0)), age, 5 - n % 2, n, q[0], q[1] * 1.45, q[2] > 0);
        someone(mc, ps, it, seen(it, partial, cam), partial, 0, 0, 0.012f);
        someone(mc, ps, he, o, partial, 0, 0, 0.012f);
        RenderSystem.disableDepthTest();
        if (n % 3 != 1) stroke(m, p.add(run.dir(-0.5, 0, 0)), age - 0.4f, 3, n + 9, q[0] + 2.6f, q[1] * 1.05, q[2] < 0);
        light(m, p, 1.6, 0, 0.3f, BLUE, 0.35f * (1 - ramp(0, 3, age)));
        RenderSystem.enableDepthTest();
        tint(CYAN, 0.30f * (1 - ramp(0, 0.6f, age)));
    }

    private static void stroke(Matrix4f m, Vec3 at, float age, float n, float seed, float rot, double size, boolean over) {
        if (age < 0) return;
        Vec3 f = at.normalize(), x0 = f.cross(UP).normalize(), y0 = x0.cross(f).normalize();
        double cs = Math.cos(rot), sn = Math.sin(rot);
        Vec3 sx = x0.scale(cs).add(y0.scale(sn)).scale(over ? -size : size), sy = y0.scale(cs).subtract(x0.scale(sn)).scale(size);
        // (its own middle lies beyond the two: the strokes pass over them)
        Vec3 c = at.subtract(sy.scale(0.45));
        draw(P_FIRECLAW, age + 0.5f, n, seed, b -> {
            p(b, m, c.subtract(sx).subtract(sy), -1, -1, ONE, 1);
            p(b, m, c.add(sx).subtract(sy), 1, -1, ONE, 1);
            p(b, m, c.add(sx).add(sy), 1, 1, ONE, 1);
            p(b, m, c.subtract(sx).add(sy), -1, 1, ONE, 1);
        });
    }

    /** From his frame to the world's axes. */
    private static Vec3 v2(Run run, Vec3 p) {
        return run.dir(p.x, p.y, p.z);
    }
}
