package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.SrNovaSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static dev.bgblades.client.fx.SrComboFx.*;
import static dev.bgblades.combat.SrNovaSystem.*;

/**
 * 0.80: the third ability of Seiran's ultimate on the client (SrNovaSystem), copied shot by shot from the user's three
 * videos of the move ("Video Project 26", "23", "23 (1)"). Part one, between black bars: his foot comes down in red fire,
 * dust, the dark; his ankles glowing red, the red fire rising; the red snow crystal seen from above as the camera climbs,
 * turning blue as it dives back; the pillars of light; his eyes; the forearm before his face; sunk on guard; the room of blue
 * fog (the user's wish) with the crystal on its floor and his red copies coming up out of its hexagons in red smoke (drawn
 * with his own model, so they move as he does); his open palm, all red. Part two: the blows thrown into the air by him and
 * the copies, with great thin rings and fireworks, the wide sweeps, his smile, the seal, the white, the burst of light.
 * Part three: the target, outside the crystal and on its feet, struck by shots of light from every side; the white; back in
 * the world he holds his fist out; the target is thrown away along the ground. Blue fire with the red edge of the
 * ultimate. The one who does it sees it as a film (CamLock.film); the others see the room, the crystal, the copies.
 * Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrNovaFx {
    private static final ResourceLocation RAY = SeiranFx.tex("sr_ray"), CORONA = SeiranFx.tex("sr_corona"), BLAZE = SeiranFx.tex("sr_blaze"), RAYS = SeiranFx.tex("sr_screenrays"),
            GLOW_TEX = SeiranFx.tex("sr_glow"), FLAKE = SeiranFx.tex("sr_compass"), FLAKE_HOT = SeiranFx.tex("sr_compass_hot"), FOG = SeiranFx.tex("sr_nova_fog"),
            FLOOR = SeiranFx.tex("sr_nova_floor"),
            TUNNEL = SeiranFx.tex("sr_nova_tunnel"), STREAKS = SeiranFx.tex("sr_nova_streaks"), BOKEH = SeiranFx.tex("sr_nova_bokeh");
    private static final float[] BLUE = {0.10f, 0.35f, 1f}, CYAN = {0.30f, 0.85f, 1f}, BLOOD = {0.55f, 0.02f, 0.05f}, EMBER = {1f, 0.10f, 0.12f}, ASH = {0.72f, 0.70f, 0.74f}, ASH_WHITE = {0.9f, 0.95f, 1f};
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final float FLAKE_SIZE = (float) (CRYSTAL * 2), WALL_R = 18f, WALL_H = 15f;
    /** The six hexagons of the crystal (pair frame), and the order the copies come up in: behind first, in front last. */
    private static final double[] HEX_X = new double[6], HEX_Z = new double[6];
    private static final int[] ORDER = {1, 2, 0, 3, 4, 5};

    static {
        double r = 0.565 * CRYSTAL;
        for (int i = 0; i < 6; i++) {
            double th = Math.toRadians(60 * i);
            HEX_X[i] = r * Math.cos(th);
            HEX_Z[i] = -r * Math.sin(th);
        }
    }

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0;
        final BlockState ground;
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

        Vec3 at(double x, double y, double z) {
            return origin.add(dir(x, y, z));
        }
    }

    /** A shot of light along a curve a -> c -> b, from born for life ticks. */
    private record Shot(Vec3 a, Vec3 c, Vec3 b, float born, float life, float size, float seed, boolean hot) {
        float k(float time) {
            return Mth.clamp((time - born) / life, 0f, 1f);
        }

        Vec3 at(float u) {
            double v = 1 - u;
            return a.scale(v * v).add(c.scale(2 * u * v)).add(b.scale(u * u));
        }

        Vec3 dir(float u) {
            Vec3 d = c.subtract(a).scale(1 - u).add(b.subtract(c).scale(u));
            return d.lengthSqr() < 1e-6 ? UP : d.normalize();
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static final List<Shot> SHOTS = new ArrayList<>();
    private static boolean drawing;

    private SrNovaFx() {}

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
        double d0 = OUT;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            d0 = d.length();
            if (d0 > 0.03) fwd = d.normalize();
        }
        Run run = new Run(owner, target, a.position(), fwd, d0, SeiranFx.groundAt(level, a.position()));
        ALL.put(owner, run);
        if (target >= 0 && a == mc.player && CombatConfig.get().cinematicCamera)
            CamLock.film(mc, partial -> {
                float t = run.t + partial;
                Vec3 b = a.getPosition(partial);
                Vec3[] s = shot(t, SrNovaSystem.plan(run.d0, t)[1]);
                Vec3 look = b.add(run.dir(s[1].x, s[1].y, s[1].z));
                return new Vec3[]{clear(mc, b.add(0, 1.2, 0), b.add(run.dir(s[0].x, s[0].y, s[0].z))), look};
            }, LEN);
    }

    static void end(int owner) {
        Run run = ALL.remove(owner);
        Minecraft mc = Minecraft.getInstance();
        if (run == null || mc.player == null || mc.player.getId() != owner) return;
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
        return new Vec3(q * Math.sin(t * 7.3 + 2), q * Math.sin(t * 12.7 + 1), q * Math.sin(t * 9.1));
    }

    private static Vec3[] v(double x, double y, double z, double lx, double ly, double lz) {
        return new Vec3[]{new Vec3(x, y, z), new Vec3(lx, ly, lz)};
    }

    /** {where the camera stands, what it looks at} at tick t, d = how far ahead the target is: the videos' cuts. */
    private static Vec3[] shot(float t, double d) {
        Vec3[] s;
        // ---- part one
        if (t < ANKLES) s = v(1.9 - 0.006 * t, 0.55, 0.9, 0.15, 0.2, 0.05);                     // beside his right foot
        else if (t < TOP) s = v(0.15, 0.16, 1.05 - 0.004 * (t - ANKLES), 0.1, 0.32, 0);               // before his feet, low
        else if (t < 78) s = v(0, 3.0 + 16.0 * mix(TOP, TOP + 9, t) + 0.06 * (t - TOP), -0.2, 0, 0, 0);   // over the crystal, climbing
        else if (t < 88) s = v(0, 4.0 + 16.6 * (1 - mix(78, 88, t)), -0.3, 0, 0, 0);                      // diving back down into it
        else if (t < EYES) s = v(0, 4.0 - 0.22 * (t - 88), -0.3, 0, 0, 0);                                 // through it, among the streaks
        else if (t < ARM) s = v(0.05, 1.5, 0.78, 0, 1.48, 0);                                          // his eyes
        else if (t < STANCE) s = v(-0.3, 1.32, 1.75, 0.05, 1.4, 0);                                    // the forearm before his face
        else if (t < ROOM) s = v(0, 0.95, 3.1 - 0.04 * (t - STANCE), 0, 1.0, 0);                       // sunk on guard
        else if (t < PALM) s = v(0, 2.3, 9.8 - 0.02 * (t - ROOM), 0, 1.1, 0);                       // the room from before him
        else if (t < PART2) s = v(0.12, 1.4, 1.65, 0, 1.3, 0);                                         // the open palm
        // ---- part two
        else if (t < 194) s = v(1.0, 1.3, 0.95, 0.3, 1.35, 0.5);
        else if (t < 196) s = v(0.55, 1.4, 1.5, 0.15, 1.35, 0.6);
        else if (t < 201) s = v(0.2, 1.55, 1.3, 0.04, 1.5, 0);
        else if (t < 212) s = v(1.7, 1.35, 1.7, 0, 1.3, 0.8);
        else if (t < 224) {
            double g = Math.toRadians(30 + 7.5 * (t - 212));
            s = v(2.6 * Math.cos(g), 0.7, 2.6 * Math.sin(g), 0, 1.25, 0.2);
        } else if (t < 230) s = v(-1.8, 1.2, 1.0, 0, 1.2, 0.5);
        else if (t < 238) s = v(1.5, 1.3, 1.8, 0, 1.25, 0.6);
        else if (t < 246) s = v(2.5, 0.6, 2.5, 0, 1.4, 0);
        else if (t < SEAL) s = v(-1.6, 1.35, 1.8, 0, 1.3, 0.8);
        else if (t < PART3) s = v(0.4, 1.3, 2.6, 0, 1.25, 0.4);
        // ---- part three
        else if (t < BLANK) s = v(1.3 + 0.15 * Math.sin(t * 0.3), 1.45, d - 1.9, 0, 1.0, d);           // on the target
        else if (t < LAUNCH) s = v(-0.5, 1.25, 1.55, 0.1, 1.38, 0.2);                                  // he holds his fist out
        else s = v(1.4, 2.4, -3.2, 0, 0.9, d + 1);                                                     // the target thrown away
        Vec3 by = shake(t, STAMP, 0.10f, 0.35f).add(shake(t, TO_BLUE, 0.12f, 0.3f)).add(shake(t, BURST, 0.2f, 0.25f)).add(shake(t, LAUNCH, 0.22f, 0.3f));
        if (t >= HITS[0] && t < BLANK) by = by.add(new Vec3(0.04 * Math.sin(t * 17.1), 0.04 * Math.sin(t * 13.3), 0));
        return new Vec3[]{s[0].add(by), s[1].add(by)};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        if (run == null || run.target < 0 || !CamLock.filming() || !event.usedConfiguredFov()) return;
        float t = run.t + (float) event.getPartialTick();
        event.setFOV(t >= ROOM && t < PALM ? 72 : t >= TOP && t < EYES ? 62 : t >= LAUNCH ? 66 : 54);
    }

    /** Over the world, under the HUD: the bars, the red, the black, the flashes, the seal, the rays. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        if (run == null || run.target < 0 || !CombatConfig.get().cinematicCamera || !CamLock.filming()) return;
        float t = run.t + event.getPartialTick();
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        // the red of part one (the foot, the ankles, the crystal from above), the palm, a moment of part two
        float red = Math.max(Math.max(0.55f * (1 - mix(TO_BLUE - 2, TO_BLUE, t)), 0.75f * mix(PALM - 0.5f, PALM, t) * (1 - mix(PART2 - 0.5f, PART2, t))),
                0f);
        if (red > 0.01f) {
            g.fill(0, 0, w, h, (int) (red * 110) << 24);
            g.fill(0, 0, w, h, (int) (red * 150) << 24 | 0xC8000A);
        }
        float black = mix(DUST + 3, DUST + 4, t) * (1 - mix(ANKLES - 1, ANKLES, t));
        if (black > 0.01f) g.fill(0, 0, w, h, (int) (black * 255) << 24);
        // the red that floods up from his foot, torn into upright tongues, then the red disc seen from above
        float scarlet = mix(41, 42, t) * (1 - mix(TOP, TOP + 2, t));
        if (scarlet > 0.01f) g.fill(0, 0, w, h, (int) (scarlet * 215) << 24 | 0xE0000C);
        float torn = mix(43, 44, t) * (1 - mix(46.5f, 47.5f, t));
        if (torn > 0.01f) full(g, STREAKS, w, h, 90, t * 30, 1f, 0.05f, 0.06f, torn, false);
        // the dive into the crystal: upright blue streaks rushing past
        float dive = mix(86, 89, t) * (1 - mix(EYES - 1, EYES, t));
        if (dive > 0.01f) full(g, STREAKS, w, h, 90, t * 40, 1f, 1f, 1f, dive * 0.82f, false);
        // the rays: the burst of light, then the shots going through the picture
        float rays = Math.max(mix(BURST - 0.5f, BURST, t) * (1 - mix(PART3, PART3 + 2, t)), mix(PART3, PART3 + 2, t) * (1 - mix(BLANK - 4, BLANK, t)) * 0.3f);
        if (rays > 0.01f) {
            float size = (float) Math.hypot(w, h) * (1.15f + 0.08f * (float) Math.sin(t * 2.1));
            blit(g, RAYS, w / 2f, h * 0.5f, size, t < PART3 ? (t - BURST) * 4 : 0, 1f, 1f, 1f, rays, true);
            if (t < PART3) blit(g, GLOW_TEX, w / 2f, h / 2f, h * 1.4f, 0, 0.85f, 0.95f, 1f, rays, true);
        }
        // the seal: the black, a red ring, its middle cyan
        float seal = mix(SEAL - 0.5f, SEAL, t) * (1 - mix(WHITE - 0.3f, WHITE, t));
        if (seal > 0.01f) {
            g.fill(0, 0, w, h, (int) (seal * 255) << 24);
            float grow = 0.75f + 0.1f * (t - SEAL);
            blit(g, CORONA, w / 2f, h / 2f, h * grow * 1.2f, t * 9, 1f, 0.08f, 0.12f, seal, true);
            blit(g, GLOW_TEX, w / 2f, h / 2f, h * grow * 1.1f, 0, 0.25f, 0.9f, 1f, seal, true);
            blit(g, CORONA, w / 2f, h / 2f, h * grow * 0.75f, -t * 13, 0.3f, 0.5f, 1f, seal, true);
        }
        float white = Math.max(Math.max(mix(DUST - 2, DUST, t) * (1 - mix(DUST + 1, DUST + 3, t)) * 0.55f, 0.35f * mix(TO_BLUE + 2, TO_BLUE + 3, t) * (1 - mix(TO_BLUE + 3, TO_BLUE + 6, t))),
                Math.max(Math.max(mix(199.5f, 200, t) * (1 - mix(200.5f, 202, t)), mix(WHITE - 0.3f, WHITE, t) * (1 - mix(BURST, BURST + 2, t))),
                        mix(BLANK - 4, BLANK, t) * (1 - mix(FIST - 2, FIST, t))));
        if (white > 0.01f) g.fill(0, 0, w, h, (int) (white * 255) << 24 | 0xF6FAFF);
        // the black bars of part one
        float bars = 1 - mix(PART2 - 0.5f, PART2, t);
        if (bars > 0.01f) {
            int b = (int) (h * 0.115f * bars);
            g.fill(0, 0, w, b, 0xFF000000);
            g.fill(0, h - b, w, h, 0xFF000000);
        }
        SrUltFx.line(g, mc, t, ROOM + 4, ROOM + 30, "film.bgblades.sr_u3", w, h);
    }

    /** A texture over the whole screen, turned by angle degrees, run along by scroll pixels. */
    private static void full(GuiGraphics g, ResourceLocation tex, int w, int h, float angle, float scroll, float r, float gr, float b, float a, boolean add) {
        g.flush();
        RenderSystem.enableBlend();
        if (add) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        g.setColor(r, gr, b, a);
        g.pose().pushPose();
        g.pose().translate(w / 2f, h / 2f, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        int s = (int) (Math.hypot(w, h) * 1.05);
        g.blit(tex, -s / 2, -s / 2, s, s, scroll % 512, 0, 512, 512, 512, 512);
        g.pose().popPose();
        g.flush();
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void blit(GuiGraphics g, ResourceLocation tex, float x, float y, float size, float spin, float r, float gr, float b, float a, boolean add) {
        g.flush();
        RenderSystem.enableBlend();
        if (add) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        g.setColor(r, gr, b, a);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(spin));
        int s = Math.round(size);
        g.blit(tex, -s / 2, -s / 2, 0, 0, s, s, s, s);
        g.pose().popPose();
        g.flush();
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    // ================================================================== the room, the crystal, the copies, the shots
    /** How far up out of the floor copy i is (0 = under it, 1 = standing on it). */
    private static float risen(int i, float t) {
        int k = 0;
        for (int q = 0; q < ORDER.length; q++) if (ORDER[q] == i) k = q;
        float from = COPIES + 6 * k;
        return mix(from, from + 6, t) * (1 - mix(BLANK - 2, BLANK + 2, t));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (ALL.isEmpty() && SHOTS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        PoseStack.Pose pose = event.getPoseStack().last();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            Run c = mc.player == null ? null : ALL.get(mc.player.getId());
            if (c != null && c.target >= 0 && CombatConfig.get().cinematicCamera && CamLock.filming()) backdrop(event, c.t + partial);
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            for (Run c : ALL.values()) {
                float t = c.t + partial;
                boolean miss = c.target < 0;
                if (!miss && mc.level.getEntity(c.owner) instanceof LivingEntity a) copies(mc, event.getPoseStack(), c, a, cam, t, partial);
                if (!miss) room(buffers, pose, cam, c, mix(STAMP - 2, STAMP, t) * (1 - mix(PART3 - 1, PART3, t)), t);
                // the crystal (as in the video, from above): a red disc that closes into a red six-pointed star, white sparks
                // run over it and it turns into the blue crystal, its hexagons alight
                Vec3 o = c.origin.subtract(cam);
                float al = miss ? mix(STAMP - 0.5f, STAMP + 1, t) * (1 - mix(18, 26, t)) : mix(TOP - 1, TOP + 3, t) * (1 - mix(PART3 - 1, PART3, t));
                float grow = miss ? 1 : 0.3f + 0.7f * mix(TOP, TOP + 6, t);
                float white = miss ? 1 : mix(TO_BLUE - 4, TO_BLUE, t);
                float r = 1f, gr = Mth.lerp(white, 0.10f, 1f), b = Mth.lerp(white, 0.12f, 1f);
                if (!miss) {
                    // seen from above the crystal lies in the dark, as in the video
                    float under = mix(TOP - 1, TOP, t) * (1 - mix(EYES - 1, EYES, t));
                    if (under > 0.02f) flake(buffers, pose, o.add(0, 0.015, 0), c.fwd, FLOOR, under, 0.06f, 0.06f, 0.09f, 90f);
                    float disc = mix(TOP - 1, TOP + 0.5f, t) * (1 - mix(TOP + 2, TOP + 6, t));
                    if (disc > 0.02f) {
                        float size = FLAKE_SIZE * (2.4f - 1.5f * mix(TOP, TOP + 4, t));
                        flake(buffers, pose, o.add(0, 0.02, 0), c.fwd, CLOUD, disc * 0.95f, 0.75f, 0.02f, 0.04f, size);
                        flake(buffers, pose, o.add(0, 0.03, 0), c.fwd, CLOUD, disc * 0.8f, 0.95f, 0.05f, 0.05f, size * 0.7f);
                    }
                    float body = mix(TOP + 1, TOP + 3, t) * (1 - mix(TO_BLUE - 3, TO_BLUE, t));
                    if (body > 0.02f) flake(buffers, pose, o.add(0, 0.04, 0), c.fwd, FLAKE, body * 0.9f, 0.6f, 0.02f, 0.03f, FLAKE_SIZE * grow * 1.06f);
                }
                flake(buffers, pose, o, c.fwd, FLAKE, al * (0.85f + 0.15f * (float) Math.sin(t * 0.4)), r, gr, b, FLAKE_SIZE * grow);
                float lines = Math.max(mix(TO_BLUE, TO_BLUE + 2, t) * (1 - mix(TO_BLUE + 6, TO_BLUE + 14, t)), miss ? 0 : 0.35f * mix(ROOM, ROOM + 2, t) * (1 - mix(PART3 - 1, PART3, t)));
                if (lines > 0.02f) flake(buffers, pose, o.add(0, 0.01, 0), c.fwd, FLAKE_HOT, lines, 1f, 1f, 1f, FLAKE_SIZE * grow);
            }
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !SrFlame.ready()) return;
        float time = now() + partial;
        SHOTS.removeIf(s -> time - s.born() > s.life() + 1 || s.born() - time > 40);
        if (SHOTS.isEmpty()) return;
        resync();
        SrFlame.begin(pose);
        for (Shot s : SHOTS) shotOf(cam, s, time);
        SrFlame.lit = SrFlame.redLit = false;
        SrFlame.end(time);
        resync();
    }

    /** The crystal on the floor round him, tinted. */
    private static void flake(MultiBufferSource.BufferSource buffers, PoseStack.Pose pose, Vec3 o, Vec3 fwd, ResourceLocation tex, float al, float r, float g, float b, float size) {
        if (al < 0.03f) return;
        RenderType type = RenderType.entityTranslucentEmissive(tex);
        double h = size / 2;
        Vec3 p = o.add(0, 0.06, 0), x = new Vec3(-fwd.z * h, 0, fwd.x * h), z = new Vec3(fwd.x * h, 0, fwd.z * h);
        VertexConsumer vc = buffers.getBuffer(type);
        SeiranFx.v(vc, pose.pose(), pose.normal(), p.subtract(x).subtract(z), 0f, 1f, r, g, b, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), p.subtract(x).add(z), 0f, 0f, r, g, b, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), p.add(x).add(z), 1f, 0f, r, g, b, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), p.add(x).subtract(z), 1f, 1f, r, g, b, al);
        buffers.endBatch(type);
    }

    /** Part three, for the one who does it: behind everything (drawn over the ground, under the bodies) the burst of speed
     *  lines of the third video, the diagonal rush that turns white, and behind him holding his fist out the dark with blue lights. */
    private static void backdrop(RenderLevelStageEvent event, float t) {
        float tunnel = mix(PART3 - 1, PART3, t) * (1 - mix(BLANK, BLANK + 1, t));
        float rush = mix(286, 292, t) * (1 - mix(BLANK, BLANK + 1, t));
        float dark = mix(FIST - 3, FIST - 1, t) * (1 - mix(LAUNCH - 0.5f, LAUNCH + 0.5f, t));
        if (tunnel < 0.01f && dark < 0.01f) return;
        org.joml.Matrix4f m = event.getPoseStack().last().pose();
        org.joml.Vector3f look = event.getCamera().getLookVector(), up = event.getCamera().getUpVector(), left = event.getCamera().getLeftVector();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
        if (tunnel > 0.01f) {
            float spin = t * 0.6f, zoom = 1f + 0.05f * (float) Math.sin(t * 1.3);
            plane(m, look, up, left, TUNNEL, 40 * zoom, spin, 0, 1f, 1f, 1f, tunnel, false);
            float bright = mix(296, BLANK, t);
            if (rush > 0.01f) plane(m, look, up, left, STREAKS, 60, -35, t * 0.12f, 1f, 1f, 1f, rush * (0.85f + 0.15f * bright), false);
            if (bright > 0.01f) plane(m, look, up, left, STREAKS, 60, -35, t * 0.2f + 0.37f, 1f, 1f, 1f, bright, true);
        }
        if (dark > 0.01f) plane(m, look, up, left, BOKEH, 18, 0, t * 0.002f, 1f, 1f, 1f, dark, false);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    /** A square of side 2·half, 18 blocks before the camera and square to it, turned by spin degrees, u run along by du. */
    private static void plane(org.joml.Matrix4f m, org.joml.Vector3f look, org.joml.Vector3f up, org.joml.Vector3f left, ResourceLocation tex, float half, float spin,
                              float du, float r, float g, float b, float a, boolean add) {
        if (add) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0, tex);
        double q = Math.toRadians(spin), cs = Math.cos(q), sn = Math.sin(q);
        org.joml.Vector3f x = new org.joml.Vector3f(left).mul((float) cs).add(new org.joml.Vector3f(up).mul((float) sn)).mul(half);
        org.joml.Vector3f y = new org.joml.Vector3f(up).mul((float) cs).sub(new org.joml.Vector3f(left).mul((float) sn)).mul(half);
        org.joml.Vector3f c = new org.joml.Vector3f(look).mul(18f);
        com.mojang.blaze3d.vertex.BufferBuilder bb = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        bb.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
        float[][] k = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        for (float[] e : k) {
            float px = c.x + x.x * e[0] + y.x * e[1], py = c.y + x.y * e[0] + y.y * e[1], pz = c.z + x.z * e[0] + y.z * e[1];
            bb.vertex(m, px, py, pz).uv(e[2] + du, e[3]).color(r, g, b, a).endVertex();
        }
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(bb.end());
    }

    /** The room of blue fog round him and its dark floor. Seen only from inside, in the film. */
    private static void room(MultiBufferSource.BufferSource buffers, PoseStack.Pose pose, Vec3 cam, Run c, float al, float t) {
        if (al < 0.05f || !CombatConfig.get().cinematicCamera || cam.subtract(c.origin).horizontalDistance() > WALL_R - 1 || cam.y > c.origin.y + WALL_H - 1) return;
        Vec3 o = c.origin.subtract(cam);
        int n = 48;
        float drift = t * 0.0009f;
        RenderType wall = RenderType.entityTranslucent(FOG);
        VertexConsumer vc = buffers.getBuffer(wall);
        Vec3 up = new Vec3(0, WALL_H, 0), top = o.add(0, WALL_H + 3, 0);
        for (int i = 0; i < n; i++) {
            double g0 = Math.PI * 2 * i / n, g1 = Math.PI * 2 * (i + 1) / n;
            Vec3 a = o.add(Math.cos(g0) * WALL_R, -0.6, Math.sin(g0) * WALL_R), b = o.add(Math.cos(g1) * WALL_R, -0.6, Math.sin(g1) * WALL_R);
            float u0 = 2f * i / n + drift, u1 = 2f * (i + 1) / n + drift;
            SeiranFx.v(vc, pose.pose(), pose.normal(), a, u0, 0.995f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b, u1, 0.995f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b.add(up), u1, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), a.add(up), u0, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), a.add(up), 0.5f, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b.add(up), 0.5f, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), top, 0.5f, 0.005f, 1f, 1f, 1f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), top, 0.5f, 0.005f, 1f, 1f, 1f, al);
        }
        buffers.endBatch(wall);
        RenderType floor = RenderType.entityTranslucentEmissive(FLOOR);
        vc = buffers.getBuffer(floor);
        Vec3 f = o.add(0, 0.03, 0), dx = c.dir(WALL_R, 0, 0), dz = c.dir(0, 0, WALL_R);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.subtract(dx).subtract(dz), 0f, 1f, 1f, 1f, 1f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.subtract(dx).add(dz), 0f, 0f, 1f, 1f, 1f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.add(dx).add(dz), 1f, 0f, 1f, 1f, 1f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.add(dx).subtract(dz), 1f, 1f, 1f, 1f, 1f, al);
        buffers.endBatch(floor);
    }

    /** The six copies: his own model where each hexagon is, all red, rising out of the floor and going back into it. */
    private static void copies(Minecraft mc, PoseStack ps, Run c, LivingEntity a, Vec3 cam, float t, float partial) {
        if (a.isRemoved() || a.isInvisible()) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        Vec3 base = a.getPosition(partial);
        int hurt = a.hurtTime;
        a.hurtTime = 0;
        d.setRenderShadow(false);
        drawing = true;
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        try {
            for (int i = 0; i < 6; i++) {
                float up = risen(i, t);
                if (up <= 0.01f) continue;
                float beat = 0.85f + 0.15f * (float) Math.sin(t * 0.9 + i);
                RenderSystem.setShaderColor(1.9f * beat, 0.10f, 0.12f, 1f);
                Vec3 p = base.add(c.dir(HEX_X[i], -2.1 * (1 - up), HEX_Z[i])).subtract(cam);
                d.render(a, p.x, p.y, p.z, Mth.lerp(partial, a.yRotO, a.getYRot()), partial, ps, buffers, LightTexture.FULL_BRIGHT);
                buffers.endBatch();
            }
        } finally {
            drawing = false;
            d.setRenderShadow(mc.options.entityShadows().get());
            a.hurtTime = hurt;
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.disableCull();
        }
    }

    /** No name over the copies. */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (drawing) event.setResult(Event.Result.DENY);
    }

    /** One shot of light: its wake behind it along the way it came, the ball itself. */
    private static void shotOf(Vec3 cam, Shot s, float time) {
        if (time < s.born()) return;
        float u = s.k(time), fade = 1 - mix(0.9f, 1.04f, u);
        if (fade <= 0.01f) return;
        Vec3 p = s.at(u), f = s.dir(u), tail = s.at(Math.max(0f, u - 0.3f));
        float size = s.size() * Mth.clamp(0.4f + (time - s.born()) * 0.3f, 0f, 1f);
        float al = (float) Mth.clamp((p.distanceTo(cam) - 0.6 * size) / 1.2, 0, 1) * fade;
        if (al < 0.02f) return;
        SrFlame.lit = s.hot();
        SrFlame.redLit = false;
        Vec3 view = p.subtract(cam).normalize();
        float side = Mth.clamp((1f - (float) Math.abs(view.dot(f))) * 6f, 0f, 1f);
        SrFlame.beam(cam, tail, p.add(f.scale(size * 0.12)), size * 0.9f, 0.1f, SrFlame.WAKE, s.seed(), al * side);
        SrFlame.ball(cam, p, f, size, s.seed(), al);
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            SHOTS.clear();
            return;
        }
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            int t = ++run.t;
            boolean miss = run.target < 0;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || t > (miss ? MISS_LEN : LEN) + 4) {
                it.remove();
                if (!miss && mc.player != null && mc.player.getId() == run.owner) CamLock.stop(mc);
                continue;
            }
            SeiranFx.heat(run.owner);
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (!miss) place(mc, run, v, t);
            if (miss) missed(mc.level, run, a, t);
            else play(mc.level, run, a, v, t);
            SrFlame.hot = false;
            SrFlame.red = false;
        }
    }

    /** The target where the plan has it (it is the server's to move; this only keeps the picture smooth). */
    private static void place(Minecraft mc, Run c, LivingEntity v, int t) {
        if (v == null || v == mc.player || !v.isAlive() || t > LAND + 4) return;
        v.hurtTime = 0;
        double[] now = SrNovaSystem.plan(c.d0, t);
        Vec3 to = c.origin.add(c.fwd.scale(now[1]));
        Vec3 by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, v.getY(), to.z);
    }

    /** A great thin ring of light in a plane of its own round p. */
    private static void ring(Vec3 p, float r0, float r1, RandomSource rnd, float delay, float life) {
        Vec3 n = new Vec3(rnd.nextGaussian(), rnd.nextGaussian() * 0.6, rnd.nextGaussian()).normalize(), x = n.cross(UP);
        if (x.lengthSqr() < 1e-3) x = X;
        x = x.normalize();
        Vec3 y = n.cross(x).normalize();
        ARCS.add(new Arc(p, x, y, r0, r1, rnd.nextFloat() * 6.28f, 6.2832f, 0.14f + 0.08f * rnd.nextFloat(), 0f, WISP, PLAIN, 1f, now() + delay, life, false));
    }

    /** Where a fist of his is now (right = 1, left = 3 in SeiranFx.limb), moved to where copy i stands (i < 0 = his own). */
    private static Vec3 fist(Run c, LivingEntity a, boolean right, int i) {
        Vec3 f = SeiranFx.limb(a, right ? 1 : 3, 1f);
        if (f == null || f.distanceToSqr(a.position()) > 9) f = a.position().add(c.dir(right ? 0.3 : -0.3, 1.3, 0.5));
        return i < 0 ? f : f.add(c.dir(HEX_X[i], 0, HEX_Z[i]));
    }

    private static Vec3 foot(Run c, LivingEntity a, boolean right) {
        Vec3 f = SeiranFx.limb(a, right ? 5 : 7, 1f);
        if (f == null || f.distanceToSqr(a.position()) > 4) f = a.position().add(c.dir(right ? 0.35 : -0.35, 0.1, 0));
        return f;
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        double d = SrNovaSystem.plan(c.d0, t)[1];
        Vec3 chest = v != null ? v.position().add(0, v.getBbHeight() * 0.6, 0) : c.at(0, 1.2, d);
        Vec3 rf = foot(c, a, true);
        // ---- part one: the foot in red fire, the dust, the ankles, the red fire rising
        if (t == STAMP) stamp(level, c, a, rf, r);
        if (t > STAMP && t < DUST) {
            SrFlame.red = true;
            if (t % 2 == 0) SrFlame.tuft(rf.add(r.nextGaussian() * 0.25, 0.1 + 0.2 * r.nextDouble(), r.nextGaussian() * 0.25), new Vec3(0, 0.05, 0), 0.3f, 0, 6, r);
            SrFlame.red = false;
            if (t % 3 == 0) SeiranFx.fleck(r, rf.add(r.nextGaussian() * 0.4, 0.2 * r.nextDouble(), r.nextGaussian() * 0.4));
        }
        if (t == DUST) {
            for (int k = 0; k < 7; k++)
                CARDS.add(new Card(rf.add(r.nextGaussian() * 0.5, 0.2 + 0.5 * r.nextDouble(), r.nextGaussian() * 0.5), null, 1.0f, 2.6f, 0f, CLOUD, ASH, 0.8f, r.nextFloat() * 6.28f, now() + 0.3f * k, 10f, false));
            DustFx.burst(level, rf, UP, c.ground, 6);
        }
        if (t >= ANKLES && t < TOP) {
            for (boolean right : new boolean[]{true, false}) {
                Vec3 ank = foot(c, a, right).add(0, 0.16, 0);
                card(ank, 0.35f, 0.5f, GLOW, 0f, 2f, 0.9f, EMBER, 0, 0, true);
                if (t % 2 == 0) {
                    SrFlame.red = true;
                    SrFlame.tuft(ank.add(r.nextGaussian() * 0.3, 0, r.nextGaussian() * 0.3), new Vec3(0, 0.09, 0), 0.4f + 0.2f * r.nextFloat(), 0, 8, r);
                    SrFlame.red = false;
                }
            }
            if (t == ANKLES) SeiranFx.sound(level, a.position(), SoundEvents.FIRECHARGE_USE, 0.8f, 0.5f);
        }
        if (t == 44) {
            card(c.at(0, 0.5, 0), 1.5f, 5f, GLOW, 0f, 6f, 1f, EMBER, 0, 0, true);
            SrFlame.red = true;
            SrFlame.tufts(r, c.at(0, 0.3, 0), UP, 16, 1.0f);
            SrFlame.red = false;
            SeiranFx.sound(level, a.position(), SoundEvents.GENERIC_EXPLODE, 0.6f, 0.6f);
        }
        // ---- the crystal, red from above, then blue
        if (t >= TOP && t < TO_BLUE && t % 3 == 0) {
            SrFlame.red = true;
            for (int i = 0; i < 2; i++) {
                double w = Math.PI / 2 + Math.PI / 3 * r.nextInt(6), far = CRYSTAL * (0.2 + 0.7 * r.nextDouble());
                SrFlame.tuft(c.at(Math.cos(w) * far, 0.1, Math.sin(w) * far), new Vec3(0, 0.04, 0), 0.5f, 0, 8, r);
            }
            SrFlame.red = false;
        }
        if (t == TO_BLUE) {
            for (int i = 0; i < 3; i++) SrAirFx.piece(SrFlame.HOOP, c.at(0, 0.08 + 0.04 * i, 0), UP, 1.0f, (3.5f + 2.5f * i), r, i, 9, 1f, -1);
            card(c.at(0, 0.4, 0), 3f, 10f, GLOW, 0f, 8f, 0.9f, CYAN, 0, 0, true);
            SeiranFx.sound(level, a.position(), SoundEvents.BEACON_ACTIVATE, 1.0f, 1.2f);
            SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.6f);
        }
        // white and blue sparks running over the red star, more and more, till it is all crystal
        if (t >= TOP + 2 && t < TO_BLUE + 4) {
            int n = 2 + (t - TOP - 2);
            for (int i = 0; i < n; i++) {
                double w = Math.PI / 3 * r.nextInt(6) + r.nextGaussian() * 0.12, far = CRYSTAL * (0.1 + 0.85 * r.nextDouble());
                Vec3 p = c.at(Math.cos(w) * far, 0.12, Math.sin(w) * far);
                card(p, 0.25f, 0.7f + 0.5f * r.nextFloat(), GLOW, 0f, 4f + r.nextInt(4), 0.9f, r.nextFloat() < 0.6f ? CYAN : ASH_WHITE, 0, 0, true);
            }
        }
        // the hexagons alight as the camera dives at them
        if (t >= 76 && t < 96)
            for (int i = 0; i < 6; i++) card(c.at(HEX_X[i], 0.15, HEX_Z[i]), 1.2f, 2.2f + 0.12f * (t - 76), GLOW, 0f, 2f, 0.85f, CYAN, 0, 0, true);
        if (t == PILLARS) {
            for (int i = 0; i < 10; i++) {
                double w = Math.PI * 2 * i / 10 + 0.2, far = 1.6 + 1.6 * (i % 2);
                PhotonFx.lightColumn(c.at(Math.cos(w) * far, 0, Math.sin(w) * far), i % 2 == 0);
            }
            SeiranFx.sound(level, a.position(), SoundEvents.BEACON_POWER_SELECT, 0.9f, 1.3f);
        }
        if (t > PILLARS && t < STANCE) {
            for (int i = 0; i < 3; i++) {
                double w = r.nextDouble() * Math.PI * 2, far = 0.8 + 2.6 * r.nextDouble();
                Vec3 p = c.at(Math.cos(w) * far, 0, Math.sin(w) * far);
                BOLTS.add(new Bolt(p, p.add(0, 2.5 + 4 * r.nextDouble(), 0), 0.25f + 0.35f * r.nextFloat(), RAY, now(), 4f));
            }
        }
        if (t >= EYES && t < ARM) {
            Vec3 eye = a.getEyePosition().add(c.dir(0, -0.12, 0.27));
            for (int s = -1; s <= 1; s += 2) card(eye.add(c.dir(0.11 * s, 0, 0)), 0.12f, 0.2f, GLOW, 0f, 2f, 1f, CYAN, 0, 0, true);
            if (t == EYES) SeiranFx.sound(level, eye, SoundEvents.ENDER_EYE_DEATH, 0.7f, 1.6f);
        }
        if (t >= ARM && t < STANCE && t % 2 == 0) card(c.at(0, 1.5, -1.2), 3f, 4f, GLOW, 0f, 3f, 0.6f, CYAN, 0, 0, true);
        if (t >= STANCE && t < ROOM) {
            // the red and cyan fire behind him
            for (int i = 0; i < 2; i++) {
                double x = r.nextGaussian() * 3;
                SrFlame.red = r.nextBoolean();
                SrFlame.tuft(c.at(x, 0.4 + 2.5 * r.nextDouble(), -2.5 - r.nextDouble()), new Vec3(0, 0.1, 0), 1.0f + 0.6f * r.nextFloat(), 0, 9, r);
                SrFlame.red = false;
            }
            if (t == STANCE) SeiranFx.sound(level, a.position(), SoundEvents.FIRECHARGE_USE, 0.8f, 0.7f);
        }
        // ---- the room: the floor breathing light, the copies in red smoke
        if (t == ROOM) {
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.7f, 0.6f);
            card(c.at(0, 0.4, 0), 2.0f, 7.0f, GLOW, 0f, 6f, 0.8f, CYAN, 0, 0, true);
        }
        if (t >= ROOM && t < BLANK && t % 3 == 0) {
            // fog drifting low over the floor
            double w = r.nextDouble() * Math.PI * 2, far = 3 + 9 * r.nextDouble();
            CARDS.add(new Card(c.at(Math.cos(w) * far, 0.6 + r.nextDouble(), Math.sin(w) * far), null, 2.5f, 4.0f, 0f, CLOUD, BLUE, 0.35f, r.nextFloat() * 6.28f, now(), 24f, false));
        }
        for (int q = 0; q < ORDER.length; q++) {
            int i = ORDER[q], from = COPIES + 6 * q;
            Vec3 o = c.at(HEX_X[i], 0, HEX_Z[i]);
            // 0.82: a column of blue energy stands on the hexagon first, the copy comes up out of it
            if (t >= from - PILLAR && t < from + 2) column(level, o, t - (from - PILLAR), r);
            if (t == from) rise(level, c, o, r);
            if (t > from && t < BLANK && (t < PART2 || (t + q) % 2 == 0)) smoke(c, o, r, t < PART2 ? 1.25f : 1.0f);
        }
        if (t >= PALM && t < PART2) card(fist(c, a, true, -1).add(c.dir(0, 0, 0.1)), 0.5f, 0.8f, GLOW, 0f, 2f, 0.7f, EMBER, 0, 0, true);
        // ---- part two: the blows into the air, by him and the copies
        for (int[] b : BLOWS) {
            if (t == b[0] - 1) SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.0f + 0.4f * r.nextFloat());
            if (t == b[0]) blow(level, c, a, b[1], b[2] == 1, r);
        }
        if (t == 200) SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.6f);
        if (t >= SEAL && t < BURST) {
            Vec3 o = fist(c, a, true, -1);
            for (int i = 0; i < 2; i++) {
                Vec3 from = o.add(SeiranFx.sph(r, 1.4 + r.nextDouble()));
                BOLTS.add(new Bolt(from, o.add(from.subtract(o).scale(0.2)), 0.16f, RAY, now(), 3f));
            }
            if (t == SEAL) SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_CHARGE, 0.9f, 1.2f);
        }
        if (t == BURST) burst(level, c, a, r);
        // ---- part three: the shots of light on the target, from every side
        if (v != null) {
            for (int i = 0; i < HITS.length; i++) {
                int life = 3 + i % 2;
                if (t == HITS[i] - life) {
                    Vec3 aim = chest.add(c.dir(r.nextGaussian() * 0.25, r.nextGaussian() * 0.35, 0));
                    Vec3 w = SeiranFx.sph(r, 1).normalize();
                    if (w.y < -0.2) w = new Vec3(w.x, -w.y, w.z);
                    Vec3 from = aim.add(w.scale(7 + 3 * r.nextDouble()));
                    Vec3 mid = from.lerp(aim, 0.5).add(SeiranFx.sph(r, 1.2));
                    SHOTS.add(new Shot(from, mid, aim, now(), life, 0.45f + 0.2f * r.nextFloat(), r.nextFloat(), SrFlame.hot));
                    // the streaks that run past it
                    Vec3 s = SeiranFx.sph(r, 1).normalize();
                    BOLTS.add(new Bolt(chest.add(s.scale(6)), chest.subtract(s.scale(6)), 0.25f + 0.25f * r.nextFloat(), i % 2 == 0 ? RUSH : RUSH_B, now(), 3f));
                }
                if (t == HITS[i]) struck(level, c, a, chest, i, r);
            }
            if (t >= FIST && t < LAUNCH) {
                Vec3 f = fist(c, a, true, -1);
                card(f, 0.7f, 1.1f, GLOW, 0f, 2f, 0.5f + 0.02f * (t - FIST), CYAN, 0, 0, true);
                if (t % 2 == 0) PhotonFx.blueEmbers(c.at(r.nextGaussian() * 2, 0.3 + 2 * r.nextDouble(), r.nextGaussian() * 2 + 1), 0.6f);
            }
            if (t == LAUNCH) launch(level, c, a, chest, r);
            // blue glitter hanging in the air over everything, as the third video ends
            if (t >= LAUNCH - 2 && t < LEN)
                for (int i = 0; i < 6; i++) {
                    Vec3 p = c.at(r.nextGaussian() * 5, 0.3 + 3.5 * r.nextDouble(), d * r.nextDouble() - 1);
                    card(p, 0.06f, 0.12f, GLOW, 0f, 10f + r.nextInt(8), 0.9f, r.nextBoolean() ? CYAN : BLUE, 0, 0, true);
                }
            if (t > LAUNCH && t < LAND) DustFx.burst(level, v.position().add(0, 0.1, 0), c.fwd.add(0, 0.4, 0), SeiranFx.groundAt(level, v.position()), 2);
            if (t == LAND) {
                BlockState under = SeiranFx.groundAt(level, v.position());
                for (int i = 0; i < 8; i++) {
                    double w = Math.PI * 2 * i / 8;
                    DustFx.burst(level, v.position().add(Math.cos(w) * 0.6, 0.1, Math.sin(w) * 0.6), new Vec3(Math.cos(w), 0.3, Math.sin(w)), under, 2);
                }
                EffectsManager.shakeOnly(v.position(), 0.6f, 6);
                SeiranFx.sound(level, v.position(), SoundEvents.PLAYER_BIG_FALL, 1.0f, 0.7f);
            }
        }
    }

    /** Nobody in reach: the stamp and the crystal for a moment, two blows into the air. */
    private static void missed(ClientLevel level, Run c, LivingEntity a, int t) {
        RandomSource r = level.random;
        if (t == STAMP) stamp(level, c, a, foot(c, a, true), r);
        if (t == 14 || t == 19) {
            Vec3 f = fist(c, a, t == 14, -1);
            firework(level, f.add(c.fwd.scale(2.0)).add(0, 0.3, 0), r, true, false);
            SrComboFx.blow(level, a, 0.35f, 1.2f, false);
        }
    }

    /** 4: the foot comes down in red fire: the floor splits, the red bursts out under it. */
    private static void stamp(ClientLevel level, Run c, LivingEntity a, Vec3 foot, RandomSource r) {
        SrFlame.red = true;
        SrFlame.tufts(r, foot.add(0, 0.1, 0), UP, 14, 0.8f);
        SrAirFx.piece(SrFlame.HOOP, foot.add(0, 0.05, 0), UP, 0.5f, 2.6f, r, 0, 8, 1f, -1);
        SrFlame.red = false;
        card(foot.add(0, 0.2, 0), 0.8f, 2.6f, GLOW, 0f, 5f, 1f, EMBER, 0, 0, true);
        for (int i = 0; i < 4; i++) CARDS.add(new Card(foot.add(r.nextGaussian() * 0.4, 0.2 + 0.3 * r.nextDouble(), r.nextGaussian() * 0.4), null, 0.6f, 1.6f, 0f, INK, PLAIN, 0.9f, r.nextFloat() * 6.28f, now() + 0.3f * i, 8f, false));
        for (int i = 0; i < 16; i++) {
            double w = Math.PI * 2 * i / 16;
            DustFx.burst(level, c.origin.add(Math.cos(w) * 1.2, 0.05, Math.sin(w) * 1.2), new Vec3(Math.cos(w), 0.15, Math.sin(w)), c.ground, 2);
        }
        Distortion.add(foot, UP, 1.0f, 5f, now(), 10, 0.8f);
        SrComboFx.blow(level, a, 1.0f, 0.6f, true);
        EffectsManager.shakeOnly(foot, 0.5f, 6);
        SeiranFx.sound(level, foot, SoundEvents.PLAYER_BIG_FALL, 1.0f, 0.5f);
        SeiranFx.sound(level, foot, SoundEvents.GENERIC_EXPLODE, 0.6f, 0.7f);
    }

    /** How many ticks the column of blue energy stands on a hexagon before its copy comes up. */
    private static final int PILLAR = 6;

    /** 0.82: the column of blue energy on a hexagon, k ticks after it went up (the copy comes up at k = PILLAR). */
    private static void column(ClientLevel level, Vec3 o, int k, RandomSource r) {
        if (k == 0) {
            PhotonFx.lightColumn(o, false);
            SrAirFx.piece(SrFlame.COLUMN, o, UP, 3.2f, 4.6f, r, 0f, PILLAR + 6, 1f, -1);
            SrAirFx.piece(SrFlame.HOOP, o.add(0, 0.05, 0), UP, 0.6f, 2.2f, r, 0f, 7, 0.9f, -1);
            card(o.add(0, 0.3, 0), 1.0f, 2.6f, GLOW, 0f, 5f, 0.9f, CYAN, 0, 0, true);
            SeiranFx.sound(level, o, SoundEvents.BEACON_POWER_SELECT, 0.6f, 1.6f);
        }
        // the light running up it, the glow at its foot
        float tall = 7f + 3f * r.nextFloat();
        for (int i = 0; i < 2; i++) {
            Vec3 p = o.add(r.nextGaussian() * 0.25, 0, r.nextGaussian() * 0.25);
            BOLTS.add(new Bolt(p, p.add(0, tall, 0), 0.35f + 0.35f * r.nextFloat(), i == 0 ? RAY : RUSH, now(), 3f));
        }
        card(o.add(0, 0.2 + 1.5 * r.nextDouble(), 0), 0.6f, 1.2f + 0.15f * k, GLOW, 0f, 2f, 0.7f, k % 2 == 0 ? CYAN : BLUE, 0, 0, true);
        if (k % 2 == 1) SrFlame.tuft(o.add(r.nextGaussian() * 0.3, 0.2 + 2.5 * r.nextDouble(), r.nextGaussian() * 0.3), new Vec3(0, 0.14, 0), 0.4f, 0, 6, r);
    }

    /** A copy comes up out of its hexagon: red fire and smoke, the hexagon flashing. */
    private static void rise(ClientLevel level, Run c, Vec3 o, RandomSource r) {
        SrFlame.red = true;
        SrFlame.tufts(r, o.add(0, 0.2, 0), UP, 10, 0.7f);
        SrAirFx.piece(SrFlame.HOOP, o.add(0, 0.06, 0), UP, 0.6f, 1.6f, r, 0, 8, 1f, -1);
        SrFlame.red = false;
        card(o.add(0, 0.2, 0), 0.8f, 2.4f, GLOW, 0f, 5f, 0.8f, EMBER, 0, 0, true);
        SeiranFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.5f, 0.6f);
        SeiranFx.sound(level, o, SoundEvents.SOUL_ESCAPE, 0.9f, 0.8f);
    }

    /** The red smoke round a copy (round it and behind it: it stays seen through it), and its red fire. */
    private static void smoke(Run c, Vec3 o, RandomSource r, float k) {
        double w = r.nextDouble() * Math.PI * 2;
        Vec3 p = o.add(c.dir(Math.cos(w) * 0.7, 0.3 + 1.6 * r.nextDouble(), -0.5 + Math.sin(w) * 0.5));
        CARDS.add(new Card(p, null, 0.8f * k, 1.7f * k, 0f, CLOUD, BLOOD, 0.3f, r.nextFloat() * 6.28f, now(), 14f + r.nextInt(6), false));
        SrFlame.red = true;
        SrFlame.tuft(o.add(r.nextGaussian() * 0.35, 0.2 + 1.5 * r.nextDouble(), r.nextGaussian() * 0.35), new Vec3(0, 0.05, 0), 0.35f, 0, 7, r);
        SrFlame.red = false;
    }

    /** One blow into the air, by him and the copies: the light at the fist, rings, a firework where it goes. */
    private static void blow(ClientLevel level, Run c, LivingEntity a, int kind, boolean right, RandomSource r) {
        Vec3 f = fist(c, a, right, -1);
        if (kind == 4) {
            // the arm swept wide: a great stroke of light right across the air
            Vec3 o = c.at(0, 1.35, 0.25);
            slash(o, c.dir(right ? -1 : 1, 0.05, 0.2), c.fwd, 2.4f, -40, 210, 1.2f, 6, 0f, 6f);
            slash(o.add(0, 0.2, 0), c.dir(right ? -1 : 1, 0.1, 0.1), c.fwd, 3.4f, -30, 190, 0.8f, 10, 0.3f, 6f);
            for (int i = 0; i < 3; i++)
                BOLTS.add(new Bolt(c.at(-5, 1.1 + 0.15 * i, 2.5), c.at(5, 1.5 + 0.1 * i, 1.5), 0.6f, i % 2 == 0 ? RUSH : RUSH_B, now() + 0.15f * i, 6f));
            Distortion.add(c.at(0, 1.4, 1.5), c.fwd, 1.2f, 6f, now(), 12, 1f);
            SrComboFx.blow(level, a, 1.0f, 0.75f, true);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.6f);
            return;
        }
        Vec3 ahead = f.add(c.fwd.scale(1.6 + 1.6 * r.nextDouble())).add(c.dir(r.nextGaussian() * 0.8, r.nextGaussian() * 0.6, 0));
        SrM1Fx.burst(level, f.add(c.fwd.scale(0.4)), 0.45f, r);
        for (int q = 0; q < 2; q++) ring(f.add(c.fwd.scale(0.6 + 0.8 * q)), 0.8f + 0.7f * q, 1.6f + 1.0f * q, r, 0.3f * q, 8f + 3 * q);
        firework(level, ahead, r, true, r.nextFloat() < 0.15f);
        BOLTS.add(new Bolt(f, f.add(c.fwd.scale(3.5)), 0.4f, right ? RUSH : RUSH_B, now(), 2.6f));
        darts(r, f, c.fwd, 8, 1.2);
        // the copies throw theirs too
        for (int i = 0; i < 6; i++) {
            if (risen(i, c.t) < 0.9f || r.nextFloat() < 0.4f) continue;
            Vec3 g = fist(c, a, right, i);
            firework(level, g.add(c.fwd.scale(1.5 + 1.5 * r.nextDouble())).add(0, 0.3, 0), r, false, r.nextFloat() < 0.3f);
        }
        if (kind != 0) ring(f, 1.6f, 3.2f, r, 0f, 10f);
        SrComboFx.blow(level, a, 0.45f, 1.1f + 0.2f * r.nextFloat(), kind != 0);
    }

    /** One firework: rays of light every way, a glow, sparks; blue, or red. */
    private static void firework(ClientLevel level, Vec3 p, RandomSource r, boolean loud, boolean red) {
        float len = 1.4f + 1.6f * r.nextFloat();
        for (int i = 0; i < 12; i++) {
            Vec3 w = SeiranFx.sph(r, 1).normalize();
            BOLTS.add(new Bolt(p.add(w.scale(0.2)), p.add(w.scale(len * (0.7 + 0.5 * r.nextDouble()))), 0.08f + 0.08f * r.nextFloat(), i % 3 == 0 ? RAY : i % 2 == 0 ? RUSH : RUSH_B, now(), 5f));
        }
        card(p, 0.8f, 2.2f + len * 0.4f, GLOW, 0f, 5f, 0.85f, red ? EMBER : CYAN, 0, 0, true);
        SrFlame.red = red;
        SrAirFx.piece(SrFlame.STAR, p, SeiranFx.sph(r, 1), 0.6f, 1.6f + len * 0.3f, r, 0, 6, 1f, -1);
        SrFlame.red = false;
        darts(r, p, SeiranFx.sph(r, 1), 8, 3.0);
        if (loud) SeiranFx.sound(level, p, r.nextBoolean() ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.7f, 0.8f + 0.4f * r.nextFloat());
    }

    /** 268: the great straight: a burst of light out before him. */
    private static void burst(ClientLevel level, Run c, LivingEntity a, RandomSource r) {
        Vec3 o = fist(c, a, true, -1).add(c.fwd.scale(1.5));
        SrM1Fx.burst(level, o, 1.4f, r);
        card(o, 3.0f, 9.0f, GLOW, 0f, 10f, 1f, CYAN, 0, 0, true);
        card(o, 2.0f, 5.0f, CORONA, 0f, 9f, 1f, PLAIN, r.nextFloat() * 360, 0, false);
        for (int i = 0; i < 24; i++) {
            Vec3 w = SeiranFx.sph(r, 1).normalize();
            BOLTS.add(new Bolt(o.add(w.scale(0.5)), o.add(w.scale(5 + 5 * r.nextDouble())), 0.25f + 0.2f * r.nextFloat(), i % 3 == 0 ? RAY : i % 2 == 0 ? RUSH : RUSH_B, now(), 6f));
        }
        for (int i = 0; i < 4; i++) ring(o, 1.5f + 0.8f * i, 3.0f + 1.2f * i, r, 0.4f * i, 12f);
        PhotonFx.lightBurst(o);
        Distortion.add(o, c.fwd, 1.6f, 8f, now(), 14, 1f);
        SrComboFx.blow(level, a, 1.6f, 0.6f, true);
        SeiranFx.sound(level, o, SoundEvents.WARDEN_SONIC_BOOM, 0.8f, 1.1f);
        SeiranFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0f, 0.7f);
    }

    /** A shot of light lands on the target. */
    private static void struck(ClientLevel level, Run c, LivingEntity a, Vec3 chest, int i, RandomSource r) {
        Vec3 p = chest.add(c.dir(r.nextGaussian() * 0.25, r.nextGaussian() * 0.35, -0.1));
        SrM1Fx.burst(level, p, 0.16f + 0.03f * (i % 3), r);
        darts(r, p, SeiranFx.sph(r, 1), 6, 1.2);
        card(p, 0.3f, 0.9f, GLOW, 0f, 2f, 0.9f, ASH_WHITE, 0, 0, true);
        if (i % 4 == 0) ring(p, 0.6f, 1.4f, r, 0f, 6f);
        SrComboFx.blow(level, a, 0.3f, 1.15f + 0.01f * i, false);
        if (i % 2 == 0) SeiranFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.7f, 1.0f + 0.4f * r.nextFloat());
    }

    /** 336: the last of it goes off: the target is thrown away along the ground. */
    private static void launch(ClientLevel level, Run c, LivingEntity a, Vec3 chest, RandomSource r) {
        SrM1Fx.burst(level, chest, 1.3f, r);
        card(chest, 2.5f, 6.0f, GLOW, 0f, 9f, 0.9f, CYAN, 0, 0, true);
        for (int i = 0; i < 12; i++) {
            double w = Math.PI * 2 * i / 12 + r.nextDouble() * 0.3;
            fan(chest, c.dir(Math.cos(w), Math.sin(w) + 0.2, 0.8), 1.8f + 0.9f * r.nextFloat(), 1.0f, 0.12f * (i % 3), 5f, i % 2 == 0 ? SHARDS : SHARDS_B);
        }
        darts(r, chest, c.fwd, 30, 2.0);
        PhotonFx.blueImpact(chest, 1.4f);
        Distortion.add(chest, c.fwd, 1.4f, 7f, now(), 14, 1f);
        SrComboFx.blow(level, a, 1.4f, 0.6f, true);
        SeiranFx.sound(level, chest, SoundEvents.GENERIC_EXPLODE, 0.8f, 0.9f);
        SeiranFx.sound(level, chest, SoundEvents.WARDEN_SONIC_BOOM, 0.6f, 1.3f);
    }
}
