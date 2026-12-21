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
import dev.bgblades.combat.SrUltimateSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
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
import java.util.Random;

/**
 * 0.72: Seiran's ultimate called up, after the user's reference film (tick = frame / 1.5). For the one who does it the
 * whole film is shot in a dark room of its own: once the world is drawn the screen is wiped and the ground, the crystal,
 * the light and he himself are drawn again with nothing else there (so it is the same on any ground, in any place). The
 * cuts: the hand, the foot coming down and the violet torn up round it, from straight above the flash and the red crystal
 * that writes itself, down in front of him as it turns white and blue, close over the lines, along an arm to his feet, his
 * face behind the open palm. Everybody else (and he, without cinematicCamera) sees the crystal and the light in the world.
 * Everything is drawn by one shader, sr_ult (its modes: see there). Frame: x = his right, y = up, z = forward.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrUltFx {
    /** The crystal, middle to tip. */
    private static final double R = 8;
    /** The cuts. */
    private static final float DARK = 4.4f, FOOT = 6.4f, ABOVE = 24.6f, TILT = 98f, FRONT = 103.5f, LINES = 148f, FACE = 329f, CUT = 404f, FADE = 432f;
    private static final int CRYSTAL = 0, CURTAIN = 1, LIGHT = 2, TORN = 3, GROUND = 4, DUSK = 5;
    private static ShaderInstance shader;
    private static boolean broken, plain;

    private static final class Run {
        final int owner;
        final Vec3 origin, fwd;
        int t;

        Run(int owner, Vec3 origin, Vec3 fwd) {
            this.owner = owner;
            this.origin = origin;
            this.fwd = fwd;
        }

        Vec3 dir(double x, double y, double z) {
            return new Vec3(-fwd.z * x + fwd.x * z, y, fwd.x * x + fwd.z * z);
        }
    }

    private static final Map<Integer, Run> RUNS = new HashMap<>();

    private SrUltFx() {}

    /** The shader, loaded the first time it is needed. */
    static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_ult"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] ultimate shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    // ================================================================== the film
    static void start(ClientLevel level, int owner) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Run run = new Run(owner, a.position(), Vec3.directionFromRotation(0, a.getYRot()).multiply(1, 0, 1).normalize());
        RUNS.put(owner, run);
        if (ready() && a == mc.player && !broken && CombatConfig.get().cinematicCamera)
            CamLock.film(mc, partial -> {
                Vec3[] s = shot(run.t + partial);
                return new Vec3[]{run.origin.add(run.dir(s[0].x, s[0].y, s[0].z)), run.origin.add(run.dir(s[1].x, s[1].y, s[1].z))};
            }, (int) CUT + 1);
    }

    static void end(int owner) {
        Run run = RUNS.get(owner);
        if (run == null || run.t >= CUT - 10) return; // (it dies away by itself)
        RUNS.remove(owner);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == owner) CamLock.stop(mc);
    }

    /** He is calling it up. */
    public static boolean playing(LivingEntity e) {
        Run run = RUNS.get(e.getId());
        return run != null && run.t < SrUltimateSystem.LEN;
    }

    /** The film being shown to this player, or null. */
    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : RUNS.get(mc.player.getId());
        return run != null && run.t < CUT && CamLock.filming() ? run : null;
    }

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

    /** {where the camera stands, what it looks at}, in his frame. */
    static Vec3[] shot(float t) {
        if (t < FOOT) return move(v(0.58, 0.96, 1.05), v(0.36, 0.94, 0), v(0.58, 0.96, 1.02), v(0.36, 0.94, 0), ramp(0, DARK, t));
        if (t < ABOVE) {
            // the ground shakes as the foot lands and again as the light breaks out
            double q = Math.exp(-Math.max(0, t - 8) * 0.7) * (t >= 8 ? 1 : 0) + 0.5 * Math.exp(-Math.max(0, t - 18) * 0.3) * (t >= 18 ? 1 : 0);
            Vec3 by = v(0.030 * q * Math.sin(t * 9), 0.035 * q * Math.sin(t * 13 + 1), 0);
            return new Vec3[]{v(0.50, 0.17, 1.62).add(by), v(0.10, 0.235, 0.25).add(by)};
        }
        if (t < FRONT) {
            // straight down on him; then down in an arc to the front
            float k = mix(TILT - 0.6f, FRONT, t);
            double g = Math.toRadians(90 - 80 * k), d = Mth.lerp(k, 18.2, 5.4);
            return new Vec3[]{v(0, Mth.lerp(k, 0.0, 0.35) + Math.sin(g) * d, Math.cos(g) * d + 0.02), v(0, 0.85 * k, 0)};
        }
        if (t < LINES) return move(v(0, 1.28, 5.4), v(0, 0.85, 0), v(0, 1.22, 5.0), v(0, 0.87, 0), ramp(FRONT, LINES, t));
        if (t < 180) return move(v(2.2, 0.80, 4.8), v(1.5, 0, 4.0), v(-0.5, 0.70, 4.5), v(-0.9, 0, 3.6), ramp(LINES, 180, t));
        if (t < 197) return move(v(-2.6, 0.75, 4.1), v(-2.25, 0, 3.3), v(-3.0, 0.65, 3.8), v(-2.5, 0, 3.0), ramp(180, 197, t));
        if (t < 226) return move(v(-5.0, 0.75, 1.6), v(-4.2, 0, 1.75), v(-5.0, 0.50, 3.4), v(-4.1, 0, 2.7), ramp(197, 226, t));
        // the hexagon on the tip of the arm to his right, in front
        Vec3 h = v(5.71, 0, 3.30);
        if (t < 242) return move(h.add(1.35, 0.45, 1.30), h.add(0.1, 0, 0.1), h.add(1.15, 0.62, 0.95), h, ramp(226, 242, t));
        if (t < 286) {
            float k = ramp(242, 286, t), out = mix(275, 286, t);
            double g = Math.toRadians(70 - 120 * k);
            Vec3 c = h.add(v(-0.9, 0, -0.5).scale(1 - mix(242, 262, t)));
            return new Vec3[]{c.add(Math.cos(g) * 1.25, 1.75 - 0.4 * k - 0.5 * out, Math.sin(g) * 1.25), c.add(v(1.1, 0, 1.15).scale(out))};
        }
        if (t < 304) return move(v(0, 1.35, 8.15), v(0, 0, 6.85), v(0, 0.95, 7.25), v(0, 0, 5.75), ramp(286, 304, t));
        if (t < FACE) {
            float k = ramp(304, FACE, t);
            return move(v(0, 0.95, 7.25), v(0, 0, 5.75), v(0, 0.36, 3.5), v(0, 0.04, 1.6), (float) Math.sin(k * Math.PI / 2));
        }
        return move(v(0.02, 1.20, 2.35), v(0.06, 1.12, 0), v(0.02, 1.22, 2.02), v(0.06, 1.18, 0), ramp(FACE, CUT, t));
    }

    static float fov(float t) {
        return t < FOOT ? 32 : t < ABOVE ? 30 : t < TILT ? 50 : t < FRONT ? Mth.lerp(mix(TILT, FRONT, t), 50, 38) : t < LINES ? 38 : t < 242 ? 34 : t < FACE ? 42 : 36;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run run = filming();
        if (run != null && event.usedConfiguredFov()) event.setFOV(fov(run.t + (float) event.getPartialTick()));
    }

    /** No HUD over the film; its two lines of text; a breath of light on the way back to the world. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : RUNS.get(mc.player.getId());
        if (run == null || !CombatConfig.get().cinematicCamera) return;
        GuiGraphics g = event.getGuiGraphics();
        float t = run.t + event.getPartialTick();
        int w = g.guiWidth(), h = g.guiHeight();
        float flash = t < CUT ? ramp(CUT - 5, CUT - 0.5f, t) : 1 - ramp(CUT, CUT + 12, t);
        if (filming() != null) {
            event.setCanceled(true);
            line(g, mc, t, 33, 67, "film.bgblades.sr_ult_1", w, h);
            line(g, mc, t, 102, LINES, "film.bgblades.sr_ult_2", w, h);
        }
        if (flash > 0.01f && t > CUT - 6) g.fill(0, 0, w, h, (int) (flash * 255) << 24 | 0xBFEFFF);
    }

    static void line(GuiGraphics g, Minecraft mc, float t, float from, float to, String key, int w, int h) {
        float a = Math.min(ramp(from, from + 2, t), 1 - ramp(to - 1, to, t));
        if (a < 0.05f) return;
        Component text = Component.translatable(key).withStyle(ChatFormatting.ITALIC);
        int al = (int) (a * 255) << 24, x = -mc.font.width(text) / 2;
        g.pose().pushPose();
        g.pose().translate(w / 2f, h * 0.90f, 0);
        for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) g.drawString(mc.font, text, x + o[0], o[1], al, false);
        g.drawString(mc.font, text, x, 0, al | 0xFFFFFF, false);
        g.pose().popPose();
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            RUNS.clear();
            return;
        }
        Run shown = filming();
        if (shown != null || plain) SrComboFx.plainTarget(plain = shown != null);
        Iterator<Run> it = RUNS.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            SrFlame.hot = true;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > FADE) {
                it.remove();
                if (t < CUT && mc.player != null && mc.player.getId() == run.owner) CamLock.stop(mc);
                continue;
            }
            if (a == mc.player && t < SrUltimateSystem.LEN) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            play(mc.level, run, a, t);
        }
    }

    private static void play(ClientLevel level, Run run, LivingEntity a, int t) {
        Vec3 o = run.origin;
        boolean film = run == filming();
        switch (t) {
            case 1 -> SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_CHARGE, 0.5f, 0.7f);
            case SrUltimateSystem.STOMP -> {
                SeiranFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 1.0f, 0.75f);
                SeiranFx.sound(level, o, SoundEvents.ANVIL_LAND, 0.35f, 0.5f);
                SrCompassFx.lumps(SeiranFx.groundAt(level, o), o, 22, 0.10f, 0.30f, 0.22, 0.46, 0.030, 34, level.random);
                Distortion.add(o.add(0, 0.5, 0), new Vec3(0, 1, 0), 1.5f, 24f, SrComboFx.now(), 14, 1f);
                if (!film) EffectsManager.shakeOnly(o, 1.2f, 10);
            }
            case 17 -> {
                SeiranFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.9f, 0.6f);
                SeiranFx.sound(level, o, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.0f, 0.6f);
            }
            case 25 -> {
                SeiranFx.sound(level, o, SoundEvents.BEACON_ACTIVATE, 1.2f, 1.7f);
                SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.5f);
            }
            case 35 -> SeiranFx.sound(level, o, SoundEvents.BLAZE_SHOOT, 0.9f, 0.5f);
            case 50, 51, 52, 53, 54, 56, 57, 58 -> SeiranFx.sound(level, o, SoundEvents.AMETHYST_CLUSTER_HIT, 1.0f, 0.6f + (t - 50) * 0.09f);
            case 60 -> SeiranFx.sound(level, o, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 0.6f);
            case 80 -> SeiranFx.sound(level, o, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.7f);
            case 94 -> SeiranFx.sound(level, o, SoundEvents.TRIDENT_RIPTIDE_3, 0.8f, 0.7f);
            case 98 -> {
                SeiranFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 1.0f, 0.9f);
                SeiranFx.sound(level, o, SoundEvents.TRIDENT_THUNDER, 0.8f, 1.3f);
                SeiranFx.sound(level, o, SoundEvents.BEACON_POWER_SELECT, 1.2f, 0.8f);
            }
            case 120, 190, 250, 320 -> SeiranFx.sound(level, o, SoundEvents.BEACON_AMBIENT, 1.2f, 0.8f);
            case 148, 180, 197, 226, 242, 286 -> SeiranFx.sound(level, o, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.6f);
            case 329, 352, 375 -> SeiranFx.sound(level, o, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 0.8f);
            case 403 -> {
                SeiranFx.sound(level, o, SoundEvents.BEACON_POWER_SELECT, 1.0f, 1.4f);
                SeiranFx.sound(level, o, SoundEvents.TRIDENT_RIPTIDE_2, 0.6f, 1.1f);
            }
            default -> {
            }
        }
        // the world's own share of it (Photon), for those who are not shown the film
        if (film) return;
        var r = level.random;
        if (t > 98 && t < 396 && t % 3 == 0) PhotonFx.lightCurtain(o, 5.5f, 1.5f);
        if (t == 99) PhotonFx.lightBurst(o.add(0, 0.2, 0));
        if (t > 98 && t < 410 && t % 2 == 0) {
            double g = r.nextDouble() * Math.PI * 2, q = 0.8 + r.nextDouble() * 6;
            SeiranFx.fleck(r, o.add(Math.cos(g) * q, 0.1 + r.nextDouble() * 1.2, Math.sin(g) * q));
        }
    }

    // ================================================================== drawing
    private interface Shape {
        void build(BufferBuilder b);
    }

    private static void draw(int mode, float t, float z, float w, Shape s) {
        SrComboFx.resync(); // (a wrong idea of the blending left by Photon's shaders)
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

    /** c = its middle (seen from the camera), x and y its half sides; its uv run from -e to e. */
    private static void plane(BufferBuilder b, Matrix4f m, Vec3 c, Vec3 x, Vec3 y, float e, float[] col, float k) {
        p(b, m, c.subtract(x).subtract(y), -e, -e, col, k);
        p(b, m, c.add(x).subtract(y), e, -e, col, k);
        p(b, m, c.add(x).add(y), e, e, col, k);
        p(b, m, c.subtract(x).add(y), -e, e, col, k);
    }

    private static final float[] WHITE = {1, 1, 1}, CYAN = {0.05f, 0.55f, 1f}, BLUE = {0.02f, 0.22f, 1f}, VIOLET = {0.85f, 0.03f, 0.95f}, RED = {1f, 0.02f, 0.02f}, MAGENTA = {1f, 0.0f, 0.62f};

    /** A light facing the camera. */
    private static void light(Matrix4f m, Vec3 at, double size, float core, float streak, float[] col, float k) {
        if (k <= 0.004f) return;
        Vec3 n = at.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : at.normalize(), x = Math.abs(n.y) > 0.98 ? new Vec3(1, 0, 0) : n.cross(new Vec3(0, 1, 0)).normalize(), y = x.cross(n).normalize();
        draw(LIGHT, 0, core, streak, b -> plane(b, m, at, x.scale(size), y.scale(size), 1, col, k));
    }

    /** Light standing up out of the ground round o (seen from the camera): 'from' .. 'to' degrees from behind him. */
    private static void curtain(Matrix4f m, Run run, Vec3 o, double radius, double high, float from, float to, float t, float seed, float white, float[] col, float k) {
        if (k <= 0.004f) return;
        int n = 36;
        boolean round = to - from > 359;
        draw(CURTAIN, t, seed, white, b -> {
            for (int i = 0; i < n; i++) {
                float s0 = i / (float) n, s1 = (i + 1) / (float) n;
                double g0 = Math.toRadians(Mth.lerp(s0, from, to)), g1 = Math.toRadians(Mth.lerp(s1, from, to));
                Vec3 p0 = o.add(run.dir(Math.sin(g0) * radius, 0, -Math.cos(g0) * radius)), p1 = o.add(run.dir(Math.sin(g1) * radius, 0, -Math.cos(g1) * radius)), up = new Vec3(0, high, 0);
                float k0 = round ? k : k * Math.min(1, 5 * Math.min(s0, 1 - s0)), k1 = round ? k : k * Math.min(1, 5 * Math.min(s1, 1 - s1));
                // (round: the noise has to meet itself, so it is run there and back)
                float u0 = (round ? Math.abs(s0 - 0.5f) * 2 : s0) * (float) radius * 1.1f + seed * 5, u1 = (round ? Math.abs(s1 - 0.5f) * 2 : s1) * (float) radius * 1.1f + seed * 5;
                p(b, m, p0, u0, 0, col, k0);
                p(b, m, p1, u1, 0, col, k1);
                p(b, m, p1.add(up), u1, 1, col, k1);
                p(b, m, p0.add(up), u0, 1, col, k0);
            }
        });
    }

    private static void crystal(Matrix4f m, Run run, Vec3 o, float t, boolean world, float k) {
        float e = world ? 1.35f : 3f;
        draw(CRYSTAL, t, world ? 1 : 0, 0, b -> plane(b, m, o, run.dir(R * e, 0, 0), run.dir(0, 0, R * e), e, WHITE, k));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        boolean last = event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!last && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RUNS.isEmpty() || shader == null || broken) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        Run film = filming();
        PoseStack ps = event.getPoseStack();
        if (last) {
            // (that stage comes without the turn of the camera)
            ps = new PoseStack();
            ps.mulPose(Axis.XP.rotationDegrees(event.getCamera().getXRot()));
            ps.mulPose(Axis.YP.rotationDegrees(event.getCamera().getYRot() + 180f));
        }
        try {
            if (last) {
                if (film != null && mc.player != null) room(mc, ps, film, cam, film.t + event.getPartialTick(), event.getPartialTick());
            } else if (film == null) {
                RenderSystem.enableBlend();
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
                for (Run run : RUNS.values()) world(ps.last().pose(), run, run.origin.subtract(cam), run.t + event.getPartialTick());
            }
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] ultimate film disabled", ex);
            CamLock.stop(mc);
        } finally {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            SrComboFx.resync();
        }
    }

    /** What the others see: the same crystal and light, on the ground where he stands. */
    private static void world(Matrix4f m, Run run, Vec3 o, float t) {
        float out = 1 - mix(CUT, FADE - 2, t), white = ramp(97.5f, 99f, t) * (1 - ramp(101, 112, t));
        if (t > 34) crystal(m, run, o.add(0, 0.06, 0), Math.min(t, CUT), true, out);
        flash(m, o.add(0, 0.8, 0), t, 0.45);
        if (t > 98) {
            float k = ramp(98, 101, t) * (1 - mix(CUT - 4, FADE - 8, t));
            curtain(m, run, o, 3.6, 3.4, 0, 360, t, 0.3f, 0.7f, CYAN, 0.8f * k);
            curtain(m, run, o, 6.6, 2.4, 0, 360, t, 1.7f, 0.35f, BLUE, 0.7f * k);
        }
        light(m, o.add(0, 0.8, 0), 5, 0.25f, 1.2f, VIOLET, white);
    }

    /** The flash after the stamp: white in violet and blue, sinking to a red ember. */
    private static void flash(Matrix4f m, Vec3 at, float t, double size) {
        float up = ramp(24.8f, 26f, t), down = ramp(26.4f, 28.2f, t);
        light(m, at, 38 * size, 0.0f, 0.8f, BLUE, up * (1 - down));
        light(m, at, 24 * size, 0.10f, 1.0f, MAGENTA, up * (1 - down));
        light(m, at, 13 * size, 0.07f, 1.4f * (1 - ramp(30, 32, t)), BLUE, 0.8f * ramp(26.4f, 27.4f, t) * (1 - ramp(28.5f, 32, t)));
    }

    // ================================================================== the dark room
    /** He himself, under a light of one colour. */
    private static void he(Minecraft mc, PoseStack ps, Run run, Vec3 cam, float partial, float r, float g, float b) {
        LivingEntity a = mc.player;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        Vec3 p = run.origin.subtract(cam);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(r, g, b, 1f);
        int hurt = a.hurtTime;
        a.hurtTime = 0;
        d.setRenderShadow(false);
        try {
            d.render(a, p.x, p.y, p.z, Mth.lerp(partial, a.yRotO, a.getYRot()), partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            d.setRenderShadow(mc.options.entityShadows().get());
            a.hurtTime = hurt;
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
    }

    /** 0.73: its foot and its crystal again, in the film of another move (SrPunishFx): at 'origin', as at tick t of this one. */
    static void scene(Minecraft mc, PoseStack ps, Vec3 origin, Vec3 fwd, Vec3 cam, float t, float partial) {
        room(mc, ps, new Run(mc.player.getId(), origin, fwd), cam, t, partial);
    }

    private static void room(Minecraft mc, PoseStack ps, Run run, Vec3 cam, float t, float partial) {
        mc.getMainRenderTarget().bindWrite(false);
        RenderSystem.depthMask(true);
        RenderSystem.clearColor(0f, 0f, 0f, 1f);
        RenderSystem.clear(16640, Minecraft.ON_OSX);
        FogRenderer.setupNoFog();
        Lighting.setupLevel(ps.last().pose());
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        Matrix4f m = ps.last().pose();
        Vec3 o = run.origin.subtract(cam);
        if (t < DARK) {
            float k = 1 - ramp(DARK - 1.2f, DARK, t);
            he(mc, ps, run, cam, partial, 0.72f * k, 0.82f * k, 0.98f * k);
        } else if (t < FOOT) {
            return;
        } else if (t < ABOVE) {
            foot(mc, ps, m, run, cam, o, t, partial);
        } else if (t < TILT) {
            float lit = ramp(24.6f, 25.6f, t) * (1 - ramp(28, 35, t));
            if (t < 36) draw(GROUND, t, 0.10f * lit, 4 + 5 * lit, b -> plane(b, m, o, run.dir(20, 0, 0), run.dir(0, 0, 20), 20, new float[]{0.26f, 0.34f, 0.30f}, 1 - ramp(31, 36, t)));
            else crystal(m, run, o, t, false, 1);
            // he is a shape against what burns under him
            float ember = ramp(31.5f, 33.5f, t) * (1 - ramp(38, 42, t)), pink = ramp(27, 29, t) * (1 - ramp(31.5f, 34, t));
            Vec3 x = run.dir(1, 0, 0), z = run.dir(0, 0, 1), low = o.add(0, 0.05, 0);
            if (pink > 0) draw(LIGHT, t, 0.16f, 0.7f, b -> plane(b, m, low, x.scale(6), z.scale(6), 1, VIOLET, pink));
            if (ember > 0) draw(LIGHT, t, 0.17f, 0, b -> plane(b, m, low, x.scale(4.2), z.scale(4.2), 1, RED, ember));
            he(mc, ps, run, cam, partial, 0.05f, 0.03f, 0.05f);
            RenderSystem.disableDepthTest();
            flash(m, o.add(0, 1.5, 0), t, 1);
            RenderSystem.enableDepthTest();
        } else if (t < FACE) {
            stage(mc, ps, m, run, cam, o, t, partial);
        } else portrait(mc, ps, m, run, cam, o, t, partial);
    }

    private static void foot(Minecraft mc, PoseStack ps, Matrix4f m, Run run, Vec3 cam, Vec3 o, float t, float partial) {
        float fire = ramp(17, 19, t) * (0.86f + 0.14f * Mth.sin(t * 2.3f));
        Vec3 at = o.add(run.dir(0.125, 0, 0.30));
        draw(GROUND, t, fire, 3.4f, b -> plane(b, m, at, run.dir(5, 0, 0), run.dir(0, 0, 5), 5, new float[]{0.30f, 0.32f, 0.38f}, 1));
        if (fire > 0) {
            Vec3 c = o.add(run.dir(0.10, -0.02, -1.35)), x = run.dir(-3.4, 0, 0), up = new Vec3(0, 2.6, 0);
            draw(TORN, t, 0, 0, b -> {
                p(b, m, c.subtract(x), -1.5f, 0, WHITE, fire);
                p(b, m, c.add(x), 1.5f, 0, WHITE, fire);
                p(b, m, c.add(x).add(up), 1.5f, 1.15f, WHITE, fire);
                p(b, m, c.subtract(x).add(up), -1.5f, 1.15f, WHITE, fire);
            });
        }
        // lumps of ground, thrown up and hanging
        BlockState rock = Blocks.BLACKSTONE.defaultBlockState();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Random r = new Random(72);
        RenderSystem.depthMask(true);
        RenderSystem.setShaderColor(0.24f + 0.5f * fire, 0.24f + 0.05f * fire, 0.28f + 0.5f * fire, 1f);
        for (int i = 0; i < 26; i++) {
            double g = r.nextDouble() * Math.PI * 2, q = 0.35 + r.nextDouble() * 1.2, v0 = 0.05 + r.nextDouble() * 0.10;
            float size = 0.025f + 0.055f * r.nextFloat(), spin = (r.nextFloat() - 0.5f) * 26, rot = r.nextFloat() * 360;
            Vector3f axis = new Vector3f(r.nextFloat() - 0.5f, r.nextFloat() + 0.1f, r.nextFloat() - 0.5f).normalize();
            float age = t - (i < 12 ? 8 : 17);
            if (age < 0) continue;
            double y = i < 12 ? v0 * 1.5 * age - 0.013 * age * age : 0.9 * v0 * 10 * (1 - Math.exp(-age * 0.22));
            if (y < 0) continue;
            Vec3 p = at.add(run.dir(Math.cos(g) * (q + 0.02 * age), y, Math.sin(g) * (q + 0.02 * age) - 0.25));
            ps.pushPose();
            ps.translate(p.x, p.y, p.z);
            ps.mulPose(Axis.of(axis).rotationDegrees(rot + spin * age));
            ps.scale(size, size * 0.7f, size * 0.85f);
            ps.translate(-0.5, -0.5, -0.5);
            mc.getBlockRenderer().renderSingleBlock(rock, ps, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        buffers.endBatch();
        he(mc, ps, run, cam, partial, 0.70f + 0.30f * fire, 0.74f - 0.08f * fire, 0.85f + 0.15f * fire);
        // dust off the ground as it lands; then the light from below
        float puff = ramp(8, 8.6f, t) * (1 - ramp(9, 15, t));
        for (int i = 0; i < 8; i++) {
            double g = Math.PI * 2 * i / 8 + 0.3, q = 0.35 + 0.09 * (t - 8);
            light(m, at.add(run.dir(Math.cos(g) * q * 1.4, 0.10 + 0.02 * (t - 8), Math.sin(g) * q - 0.2)), 0.5 + 0.05 * (t - 8), 0, 0, new float[]{0.30f, 0.33f, 0.38f}, 0.45f * puff);
        }
        light(m, at.add(run.dir(0, 0.02, 0.35)), 0.9, 0.06f, 0.5f, VIOLET, 0.75f * fire);
    }

    /** The crystal lit: from above to the front, then close over its lines. */
    private static void stage(Minecraft mc, PoseStack ps, Matrix4f m, Run run, Vec3 cam, Vec3 o, float t, float partial) {
        crystal(m, run, o, t, false, 1);
        float hot = ramp(98, 100, t) * (1 - ramp(103, 111, t)), on = ramp(98.5f, 102, t);
        boolean near = t >= LINES;
        float[] col = {Mth.lerp(hot, 0.03f, 0.9f), Mth.lerp(hot, 0.48f, 0.15f), 1f};
        float dim = !near ? 1f : t > 304 ? 0.45f : 0f;
        curtain(m, run, o, 5.6, 4.6, -125, 125, t, 1.7f, 0.2f, new float[]{Mth.lerp(hot, 0.01f, 0.5f), 0.20f, 0.95f}, 0.75f * on * dim);
        curtain(m, run, o, 2.9, 3.3, -115, 115, t, 0.3f, 0.75f, col, on * dim);
        float red = ramp(97, 98.5f, t) * (1 - ramp(101, 106, t));
        light(m, o.add(run.dir(0, 2.2, -3)), 12, 0, 0, RED, 0.8f * red);
        float k = 1 - 0.45f * ramp(108, 118, t);
        if (!near || t > 304) he(mc, ps, run, cam, partial, 0.50f * k + 0.45f * hot, 0.98f * k + 0.1f, 1.0f);
        if (!near) {
            // (lying along the ground: his head and arms stay clear of it)
            Vec3 wide = run.dir(1, 0, 0), tall = new Vec3(0, 1, 0), low = o.add(run.dir(0, 0.15, 0.6));
            draw(LIGHT, t, 0.30f, 0.9f, b -> plane(b, m, low, wide.scale(6.5), tall.scale(2.1), 1, MAGENTA, 0.9f * hot));
            draw(LIGHT, t, 0.34f, 0.6f, b -> plane(b, m, low, wide.scale(4.2), tall.scale(1.25), 1, CYAN, 0.8f * hot));
            draw(LIGHT, t, 0.0f, 0.4f, b -> plane(b, m, low, wide.scale(4.6), tall.scale(1.1), 1, CYAN, 0.75f * on));
            // splinters of light
            Random r = new Random(9);
            for (int i = 0; i < 18; i++) {
                double g = r.nextDouble() * Math.PI * 2, s = 0.20 + 0.16 * r.nextDouble(), up = 0.10 + 0.22 * r.nextDouble(), len = 0.22 + 0.35 * r.nextDouble();
                float age = t - 101.5f - r.nextFloat() * 2;
                if (age < 0 || age > 13) continue;
                double run1 = s * 6 * (1 - Math.exp(-age / 6));
                Vec3 d = run.dir(Math.cos(g) * s, up - 0.010 * age, Math.sin(g) * s).normalize(), at = o.add(run.dir(Math.cos(g) * (0.7 + run1), 0.15 + up * age * 0.75 - 0.008 * age * age, Math.sin(g) * (0.7 + run1)));
                Vec3 side = d.cross(at.normalize()).normalize().scale(0.035);
                float a = 1 - ramp(8, 13, age);
                draw(LIGHT, t, 0.5f, 0, b -> plane(b, m, at, d.scale(len), side, 1, CYAN, a));
            }
        }
        // motes
        if (near && t < 304) return;
        Random r = new Random(31);
        for (int i = 0; i < 46; i++) {
            double g = r.nextDouble() * Math.PI * 2, q = 0.8 + r.nextDouble() * 6.4;
            float life = 36 + 30 * r.nextFloat(), age = (t + r.nextFloat() * 70) % life, a = Mth.sin(Mth.PI * age / life) * on;
            light(m, o.add(run.dir(Math.cos(g) * q, 0.05 + 0.028 * age, Math.sin(g) * q)), 0.045 + 0.03 * r.nextDouble(), 0.35f, 0, CYAN, a);
        }
    }

    private static void portrait(Minecraft mc, PoseStack ps, Matrix4f m, Run run, Vec3 cam, Vec3 o, float t, float partial) {
        RenderSystem.disableDepthTest();
        Vec3 c = o.add(run.dir(0, 1.2, -5)), x = run.dir(-7, 0, 0), up = new Vec3(0, 3.6, 0);
        draw(DUSK, t, 0, 0, b -> {
            p(b, m, c.subtract(x).subtract(up), 0, 0, WHITE, 1);
            p(b, m, c.add(x).subtract(up), 1, 0, WHITE, 1);
            p(b, m, c.add(x).add(up), 1, 1, WHITE, 1);
            p(b, m, c.subtract(x).add(up), 0, 1, WHITE, 1);
        });
        float pulse = 0.92f + 0.08f * Mth.sin(t * 0.13f);
        // the crystal's light, behind him and from below: strongest under the raised hand
        curtain(m, run, o.add(0, -1.4, 0), 3.4, 3.8, -70, 70, t * 0.6f, 0.9f, 0.05f, BLUE, 0.55f * pulse);
        light(m, o.add(run.dir(0.66, 0.35, -0.9)), 1.9, 0, 0, CYAN, pulse);
        light(m, o.add(run.dir(0.70, 0.15, -0.9)), 1.0, 0.2f, 0, CYAN, 0.6f * pulse);
        light(m, o.add(run.dir(0.50, 0.75, -0.9)), 0.95, 0, 0, CYAN, 0.45f * pulse);
        light(m, o.add(run.dir(-0.75, 0.75, -0.9)), 1.2, 0, 0, BLUE, 0.8f * pulse);
        light(m, o.add(run.dir(0, 1.3, -1.2)), 1.7, 0, 0, BLUE, 0.35f);
        RenderSystem.enableDepthTest();
        he(mc, ps, run, cam, partial, 0.46f, 0.80f, 1.0f);
        // the light from the ground on his arm and chest
        light(m, o.add(run.dir(0.36, 0.62, 0.75)), 0.55, 0, 0, CYAN, 0.28f * pulse);
        light(m, o.add(run.dir(-0.10, 0.45, 0.65)), 0.75, 0, 0, CYAN, 0.30f * pulse);
        Random r = new Random(5);
        for (int i = 0; i < 16; i++) {
            float life = 50 + 40 * r.nextFloat(), age = (t + r.nextFloat() * 90) % life;
            light(m, o.add(run.dir((r.nextDouble() - 0.5) * 2.4, 0.2 + 0.018 * age + r.nextDouble() * 0.6, (r.nextDouble() - 0.6) * 1.6)), 0.012 + 0.012 * r.nextDouble(), 0.4f, 0, CYAN, 0.8f * Mth.sin(Mth.PI * age / life));
        }
    }
}
