package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * 0.113: Seiran's snow crystal on the ground, the same in all his moves that open it (C and G, his own and the ultimate's). The shape is the user's picture:
 * six long arms and six short ones, a hexagon with a sign in it and a ring at the end of each. It is born as in their "Video Project 28" (30 frames a second:
 * 'speed' 1.5 frames a tick is the video's own): violet flash, red smoke in a star, crimson lines, hexagons lit, red light, torn white, blue. Everything is worked
 * out by the shader sr_flake for the frame it is; here are only the pieces it is drawn on: the ground, the flash, the light, the splinters and prisms.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrFlakeFx {
    /** Frames of the video a tick; the frames the lines are torn white at, and all is blue. */
    public static final float REAL = 1.5f, WHITE = 26, BLUE = 31;
    /** Where the hexagons of the short arms, and the rings at their tips, are (1 = the tips of the long ones). */
    static final double INNER = 0.461, INNER_TIP = 0.660;
    private static final int GROUND = 0, FLASH = 1, FLARE = 2, LIGHT = 3, SPLINTER = 4, PRISM = 5;
    private static final ResourceLocation SIGNS = SeiranFx.tex("sr_flake_signs");

    private static final class Flake {
        final int owner;
        final Vec3 p, ahead, right;
        final double size;
        final float speed, seed;
        int t, closed = -1, fade;

        Flake(int owner, Vec3 p, Vec3 fwd, double size, float speed) {
            this.owner = owner;
            this.p = p;
            this.ahead = fwd;
            this.right = new Vec3(-fwd.z, 0, fwd.x);
            this.size = size;
            this.speed = speed;
            this.seed = (float) (Math.random() * 0.99);
        }

        float force(float partial) {
            return closed < 0 ? 1f : Mth.clamp(1f - (t + partial - closed) / fade, 0f, 1f);
        }
    }

    private static final List<Flake> ALL = new ArrayList<>();
    private static ShaderInstance shader;
    private static boolean broken;

    private SrFlakeFx() {}

    /** It begins to open round p, an arm of it towards fwd; size = from the middle to the tips. */
    static void open(int owner, Vec3 p, Vec3 fwd, double size, float speed) {
        close(owner, 4);
        if (ALL.size() < 24) ALL.add(new Flake(owner, p, fwd.multiply(1, 0, 1).normalize(), size, speed));
    }

    /** It goes out, in so many ticks. */
    static void close(int owner, int ticks) {
        for (Flake f : ALL) if (f.owner == owner && f.closed < 0) {
            f.closed = f.t;
            f.fade = ticks;
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            return;
        }
        ready(); // (when the world opens: compiled at the first use it holds the picture up)
        for (Iterator<Flake> it = ALL.iterator(); it.hasNext(); ) {
            Flake f = it.next();
            float was = f.t * f.speed, now = ++f.t * f.speed;
            // (nothing keeps one open longer than the longest move)
            if (f.closed >= 0 && f.t - f.closed >= f.fade || f.t > 400) {
                it.remove();
                continue;
            }
            if (f.closed < 0) sounds(mc.level, f, was, now);
        }
    }

    private static void sounds(ClientLevel level, Flake f, float was, float now) {
        if (f.t == 1) SeiranFx.sound(level, f.p, SoundEvents.WARDEN_SONIC_CHARGE, 0.5f, 1.7f);
        if (was < 3 && now >= 3) SeiranFx.sound(level, f.p, SoundEvents.FIRECHARGE_USE, 0.7f, 0.5f);
        if (was < 12 && now >= 12) SeiranFx.sound(level, f.p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.6f);
        if (was < 13.5f && now >= 13.5f) SeiranFx.sound(level, f.p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.8f);
        if (was < 21 && now >= 21) SeiranFx.sound(level, f.p, SoundEvents.BEACON_POWER_SELECT, 0.5f, 0.7f);
        if (was < WHITE && now >= WHITE) {
            SeiranFx.sound(level, f.p, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0f, 0.6f);
            SeiranFx.sound(level, f.p, SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
            EffectsManager.shakeOnly(f.p, 0.35f, 5);
        }
    }

    // ================================================================== drawing
    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_flake"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] flake shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    /** (After the others at the same stage: the dark floors of C and of the Supernova lie under it.) */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(RenderLevelStageEvent event) {
        boolean ground = event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (ALL.isEmpty() || !ground && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !ready()) return;
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack.Pose ps = event.getPoseStack().last();
        for (Flake f : ALL) {
            float force = f.force(partial), t = f.t + partial, frame = t * f.speed;
            if (force <= 0.01f || SrNovaFx.hidesFlake(f.owner, partial) || f.p.distanceToSqr(cam) > 128 * 128) continue;
            BufferBuilder out = Tesselator.getInstance().getBuilder();
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            if (ground) {
                // (the sign six o'clock towards fwd, as he has it before him in the video)
                double e = 1.36;
                Vec3 o = f.p.subtract(cam).add(0, 0.06, 0), x = f.right.scale(-f.size * e), y = f.ahead.scale(-f.size * e);
                quad(out, ps, o, x, y, -e, e, -e, e, GROUND, f.seed, force);
            } else air(out, ps, cam, f, frame, force);
            flush(out, t, frame);
        }
    }

    private static void air(BufferBuilder out, PoseStack.Pose ps, Vec3 cam, Flake f, float frame, float force) {
        Vec3 heart = f.p.add(0, 1.0, 0), m = heart.subtract(cam), flat = new Vec3(m.x, 0, m.z);
        double far = m.length();
        Vec3 view = far < 1e-3 ? new Vec3(0, 0, 1) : m.scale(1 / far), side = flat.lengthSqr() < 1e-4 ? f.right : new Vec3(-m.z, 0, m.x).normalize(), up = side.cross(view).normalize();
        // behind him, so that he stands dark against it; not for who is inside it
        Vec3 back = m.add(view.scale(0.9));
        float seen = force * (float) Mth.clamp((far - 1.6) / 1.6, 0, 1);
        if (frame >= 20 && seen > 0.01f) {
            double w = f.size * 1.15;
            Vec3 upright = new Vec3(0, 1, 0).lerp(up, Math.abs(view.y)).normalize();
            quad(out, ps, back, side.scale(w), upright.scale(w * 0.62), -1, 1, -1, 1, LIGHT, f.seed, seen);
        }
        if (frame < 6 && seen > 0.01f) {
            quad(out, ps, back, side.scale(f.size * 0.47), up.scale(f.size * 0.47), -1, 1, -1, 1, FLASH, f.seed, seen);
            quad(out, ps, m, side.scale(f.size * 1.2), up.scale(f.size * 0.30), -1, 1, -1, 1, FLARE, f.seed, seen);
        }
        float a = Mth.clamp(frame - (WHITE - 0.5f), 0f, 1f);
        if (a <= 0) return;
        Random r = new Random((long) (f.seed * 1e6));
        // the little prisms that shoot up off the lines
        float high = Mth.clamp((frame - WHITE) / 1.5f, 0f, 1f) * Mth.clamp((52 - frame) / 14f, 0f, 1f);
        for (int i = 0; i < 12; i++) {
            double g = Math.toRadians(30 * (i / 2) + (i % 2 == 0 ? 12 : -9) + 30 * (i % 3)), q = f.size * (0.40 + 0.38 * r.nextDouble()), w = 0.09 + 0.09 * r.nextDouble(), h = (0.30 + 0.45 * r.nextDouble()) * high;
            if (h <= 0.02) continue;
            Vec3 p = f.p.add(f.right.scale(Math.cos(g) * q)).add(f.ahead.scale(Math.sin(g) * q)).subtract(cam).add(0, 0.06, 0);
            quad(out, ps, p, side.scale(w), new Vec3(0, h, 0), -1, 1, 0, 1, PRISM, f.seed, force * a * (float) Mth.clamp((p.length() - 2.2) / 1.2, 0, 1));
        }
        // the splinters: thrown out by the white, then hanging there, hardly moving
        float go = 1 - (float) Math.exp(-(frame - WHITE + 1) * 0.55), left = Mth.clamp((96 - frame) / 40f, 0f, 1f);
        for (int i = 0; i < 34; i++) {
            double g = Math.PI * 2 * (i + r.nextDouble()) / 34, out0 = f.size * (0.22 + 0.72 * r.nextDouble()), h = 0.25 + 1.9 * r.nextDouble() * r.nextDouble(), lean = 0.5 + 0.7 * r.nextDouble(), len = 0.10 + 0.42 * Math.pow(r.nextDouble(), 2.2);
            Vec3 o = f.right.scale(Math.cos(g)).add(f.ahead.scale(Math.sin(g)));
            Vec3 p = f.p.add(o.scale(out0 * go)).add(0, 0.1 + h * go + 0.0035 * (frame - WHITE) * r.nextDouble(), 0).subtract(cam), d = o.scale(Math.cos(lean)).add(0, Math.sin(lean), 0), thick = d.cross(p);
            if (thick.lengthSqr() < 1e-6 || p.length() < 0.9) continue;
            quad(out, ps, p, d.scale(len), thick.normalize().scale(0.022 + 0.09 * len), -1, 1, -1, 1, SPLINTER, f.seed, force * a * left);
        }
    }

    /** x, y = half its sides, for uv 1 (y from y0: a piece standing on p). */
    private static void quad(BufferBuilder out, PoseStack.Pose ps, Vec3 p, Vec3 x, Vec3 y, double u0, double u1, double v0, double v1, int kind, float seed, float force) {
        double low = v0 < 0 ? -1 : 0;
        vertex(out, ps, p.subtract(x).add(y.scale(low)), u0, v0, kind, seed, force);
        vertex(out, ps, p.add(x).add(y.scale(low)), u1, v0, kind, seed, force);
        vertex(out, ps, p.add(x).add(y), u1, v1, kind, seed, force);
        vertex(out, ps, p.subtract(x).add(y), u0, v1, kind, seed, force);
    }

    private static void vertex(BufferBuilder out, PoseStack.Pose ps, Vec3 p, double u, double v, int kind, float seed, float force) {
        out.vertex(ps.pose(), (float) p.x, (float) p.y, (float) p.z).uv((float) u, (float) v).color(seed, 0f, kind / 16f, Mth.clamp(force, 0f, 1f)).endVertex();
    }

    private static void flush(BufferBuilder out, float time, float frame) {
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        Minecraft.getInstance().getTextureManager().getTexture(SIGNS).setFilter(true, false);
        RenderSystem.setShaderTexture(0, SIGNS);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Ult").set(time, frame, 0f, 0f);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }
}
