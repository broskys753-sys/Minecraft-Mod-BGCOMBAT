package dev.bgblades.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.SrNovaSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
 * The third ability of Seiran's ultimate on the client (SrNovaSystem). 0.104: the user's "Video Project 19" copied shot by shot (tick = 2 + frame / 1.5):
 * the foot over a red floor; his face; his bust among pillars of light; the crystal seen from before him, torn red and cyan curtains drawn up off
 * the room of blue fog, the red copies of him in their smoke; the hand that opens and closes, the eye; the blows and kicks into the air with balls of
 * light, splinters, great rings and beams; the smile; the seal with their black shapes; the white; from behind and above him, the target
 * far off among the fireworks; struck once more; the shots of light on it, head on, from the side, then a rush of light that turns white; his face
 * in the night of blue flames; the target falling out of the air, he on one knee under a rain of blue glitter. What stands behind them and hangs in the
 * air is worked out by the shader sr_nova (Mark, screen). The one who does it sees it as a film (CamLock.film); the others see the room, the crystal,
 * the copies and what hangs in the air. Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrNovaFx {
    private static final ResourceLocation FLAKE = SeiranFx.tex("sr_compass"), FLAKE_HOT = SeiranFx.tex("sr_compass_hot"),
            FOG = SeiranFx.tex("sr_nova_fog"), FLOOR = SeiranFx.tex("sr_nova_floor");
    private static final float[] BLUE = {0.10f, 0.35f, 1f}, CYAN = {0.30f, 0.85f, 1f}, BLOOD = {0.55f, 0.02f, 0.05f}, EMBER = {1f, 0.10f, 0.12f};
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final float DIM = 0.38f, FLAKE_SIZE = (float) (CRYSTAL * 2), WALL_R = 18f, WALL_H = 15f;
    /** What the shader draws (its 'kind'). */
    private static final int RED_ROOM = 0, PILLARS = 1, CURTAIN = 2, SEAL_SUN = 3, SPEED = 4, RUSH_OF_LIGHT = 5, BALL = 6, RING = 7, GLARE = 8, FIREWORK = 9, NIGHT = 10, BEAM = 11;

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
        /** The height of the ground the target stood on. */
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

        Vec3 at(double x, double y, double z) {
            return origin.add(dir(x, y, z));
        }
    }

    /** A picture hung in the world. x, y = its half sides at full size (null: turned to the eye); it opens from s0 to s1. The beam: from p to x, s1 wide. */
    private record Mark(int kind, Vec3 p, Vec3 x, Vec3 y, float s0, float s1, float born, float life, float seed, float force) {}

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static final List<Mark> MARKS = new ArrayList<>();
    /** Its own clock: the level's is put right by the server now and then, which makes things jump. */
    private static int clock;
    private static boolean drawing, broken;
    private static ShaderInstance shader;
    /** The player's own choice of clouds while there are none. */
    private static CloudStatus clouds;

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
        run.baseY = v != null ? v.getY() : a.getY();
        ALL.put(owner, run);
        if (target >= 0 && a == mc.player && CombatConfig.get().cinematicCamera)
            CamLock.film(mc, partial -> {
                float t = run.t + partial;
                Vec3 b = a.getPosition(partial);
                Vec3[] s = shot(t, SrNovaSystem.plan(run.d0, t)[1]);
                Vec3 look = b.add(run.dir(s[1].x, s[1].y, s[1].z));
                Vec3 at = b.add(run.dir(s[0].x, s[0].y, s[0].z));
                // (what stands in the way there is hidden while the pictures lie behind them)
                return new Vec3[]{t < ROOM || t >= WHITE && t < FALL ? at : clear(mc, b.add(0, 1.2, 0), at), look};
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

    /** The film that is being shown to this player, or null. */
    private static Run film() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        return run != null && run.target >= 0 && CombatConfig.get().cinematicCamera && CamLock.filming() ? run : null;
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

    /** From one place to another between two ticks. */
    private static Vec3[] between(Vec3[] a, Vec3[] b, float k) {
        return new Vec3[]{a[0].lerp(b[0], k), a[1].lerp(b[1], k)};
    }

    /** {where the camera stands, what it looks at} at tick t, d = how far ahead the target is: the video's cuts. */
    private static Vec3[] shot(float t, double d) {
        Vec3[] s;
        double h = HIGH;
        if (t < 6) s = v(0.28, 0.42, 1.25, 0.16, 0.36, 0.2);                                                               // the foot
        else if (t < 8.7f) s = between(v(0.02, 1.50, 0.78, 0.0, 1.46, 0.1), v(0.25, 1.50, 1.15, -0.04, 1.40, 0.1), mix(6, 7.4f, t)); // his face, from the brow back
        else if (t < 16.7f) s = v(0.05, 1.42, 1.95 + 0.012 * (t - 8.7), 0.0, 1.30, 0);                                    // his bust among the pillars
        else if (t < PALM - 0.3f) s = between(v(0, 1.0, 2.4, 0, 1.0, 0), v(0, 1.05, 6.6 - 0.012 * (t - 18), 0, 1.45, 0), mix(16.7f, 18.4f, t)); // the crystal, from before him
        else if (t < 44.3f) s = v(1.22, 1.42, 0.62 + 0.02 * (t - 37), 0.2, 1.24, 0.60 + 0.02 * (t - 37));                  // the hand, from his right
        else if (t < EYE - 0.3f) s = v(0.22 - 0.02 * (t - 44), 1.28, 1.30, 0.14, 1.30, 0);                               // the fist, his face behind it
        else if (t < 52.7f) s = v(-0.16, 1.42, 0.92 - 0.02 * (t - 49), -0.16, 1.36, 0);                                     // the eye
        else if (t < 60.7f) s = v(-0.22, 1.20, 1.75 + 0.02 * (t - 53), -0.20, 1.22, 0);                                        // three blows at the camera
        else if (t < 64.7f) s = v(0.25, 1.35, 2.15, -0.42, 1.22, 0);                                                      // the left out to his side
        else if (t < 68.5f) s = v(-0.1, 0.95, 2.9, -0.45, 0.95, 0);                                                       // the low kick
        else if (t < 72.2f) s = v(0.35, 0.55, 2.75, -0.40, 1.25, 0);                                                      // the high one, from below
        else if (t < 76.7f) s = v(-0.1, 1.05, 3.0, -0.35, 1.10, 0);                                                       // his back; bent over
        else if (t < 82) s = between(v(3.55, 1.45, -4.7, 0.1, 1.0, 0.3), v(1.0, 1.35, -5.4, 0.2, 1.0, 0.3), (t - 76.7f) / 5.3f);  // past a copy, from far behind
        else if (t < 88.4f) s = v(0.75 - 0.05 * (t - 82), 1.0, -2.15, 0.15, 1.10, 0.5);                                   // near behind him
        else if (t < GRIN) s = v(-0.5, 0.95, -2.3, 0.0, 1.25, 0.3);                                                     // the arms swung wide
        else if (t < 97) s = v(-0.72, 1.34, 0.88, -0.02, 1.42, 0.18);                                                       // the smile, from his left
        else if (t < 99) s = v(-0.62, 1.15, 0.35, 0.0, 1.15, 0.1);
        else if (t < 102.2f) s = v(3.1, 1.30, 0.75, 0.0, 1.15, 1.05);                                                     // the straight, from his right
        else if (t < 104.3f) s = v(1.35, 0.95, 0.75, 0.0, 0.95, 0.35);                                                    // the knee
        else if (t < 108) s = v(3.0, 1.0, 0.9, 0.0, 1.05, 0.2);                                                           // head over heels
        else if (t < SEAL - 0.1f) s = v(0.95, 0.80, 2.9, -0.1, 1.25, 0.1);
        else if (t < SEAL + 3) s = v(1.2, 1.0, 6.4, -0.3, 1.45, 0.1);                                                   // the axe kick, from below
        else if (t < 144.6f) {                                                                                             // behind and above him, the target far ahead
            double k = 0.012 * (t - BURST);
            s = v(-0.5, 4.5 - k, -4.4 + k, 0.35, 2.45, 4.7);
        } else if (t < PART3) s = v(-0.75, 1.45, -1.15, 0.12, 2.85, 3.4);                                                 // over his shoulder as he strikes
        else if (t < 160.7f) s = v(0.15 * Math.sin(t * 0.5), h + 1.25, d - 2.35, 0, h + 1.0, d);                           // the target from before
        else if (t < 172) s = v(1.35, h + 1.55, d - 2.1, -0.05, h + 0.55, d + 0.1);                                      // rolled over, from above
        else if (t < SMILE - 0.5f) s = v(2.6, h + 1.05, d - 0.7, 0, h + 0.95, d);                                        // from the side
        else if (t < FALL - 0.5f) s = v(-0.12, 1.16, 1.62 - 0.003 * (t - SMILE), -0.02, 1.30, 0.3);                      // his face
        else {                                                                                                             // from behind him, the target coming down
            float k = mix(FALL + 3, LAND, t);
            s = v(-1.35, 2.75 - 0.35 * k, -3.3 - 1.0 * k, -0.95 + 0.15 * k, 2.30 - 0.75 * k, 3.5);
        }
        Vec3 by = shake(t, STAMP, 0.10f, 0.35f).add(shake(t, FIRST, 0.05f, 0.5f)).add(shake(t, 66, 0.06f, 0.4f)).add(shake(t, 89, 0.08f, 0.35f)).add(shake(t, 100, 0.08f, 0.35f))
                .add(shake(t, 110, 0.10f, 0.3f)).add(shake(t, BURST, 0.16f, 0.2f)).add(shake(t, LAST, 0.12f, 0.3f));
        for (int q : HITS) if (t >= q && t < q + 3) by = by.add(shake(t, q, 0.045f, 0.7f));
        return new Vec3[]{s[0].add(by), s[1].add(by)};
    }

    /** The picture tilted, as the video holds it (degrees). */
    private static float roll(float t) {
        if (t >= 6 && t < 8.7f) return -10;
        if (t >= 44.3f && t < 52.7f) return 8;
        if (t >= 64.7f && t < 72.2f) return -7;
        if (t >= 76.7f && t < GRIN) return -8;
        if (t >= 102.2f && t < SEAL) return -8;
        if (t >= BURST - 1 && t < 144.6f) return 22;
        if (t >= 144.6f && t < PART3) return -10;
        if (t >= 160.7f && t < 172) return 24;
        if (t >= SMILE - 0.5f && t < FALL - 0.5f) return 7;
        return 0;
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        Run run = film();
        if (run != null) event.setRoll(event.getRoll() + roll(run.t + (float) event.getPartialTick()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run run = film();
        if (run == null || !event.usedConfiguredFov()) return;
        float t = run.t + (float) event.getPartialTick();
        double fov = t < 6 ? 40 : t < 16.7f ? 46 : t < PALM - 0.3f ? 56 : t < EYE - 0.3f ? 50 : t < 52.7f ? 40 : t < 76.7f ? 54 : t < 82 ? 40 : t < GRIN ? 54 : t < 97 ? 42
                : t < SEAL + 3 ? 54 : t < 144.6f ? 62 : t < PART3 ? 58 : t < SMILE - 0.5f ? 54 : t < FALL - 0.5f ? 46 : 58;
        event.setFOV(fov);
    }

    @SubscribeEvent
    public static void onCross(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre event) {
        if (film() != null && event.getOverlay().id().equals(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.CROSSHAIR.id())) event.setCanceled(true);
    }

    /** Over the world, under the HUD: the red of the first moments, the flashes, what sweeps past the camera, the white. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Run run = film();
        if (run == null) return;
        float t = run.t + event.getPartialTick();
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float red = 0.42f * (1 - mix(8.2f, 8.7f, t));
        if (red > 0.01f) g.fill(0, 0, w, h, (int) (red * 255) << 24 | 0xD00006);
        // the bust drowned in the light of the pillars
        float pale = 0.20f * mix(12, 14.5f, t) * (1 - mix(16.4f, 16.8f, t));
        if (pale > 0.01f) g.fill(0, 0, w, h, (int) (pale * 255) << 24 | 0x9CC4FF);
        // the fist, the cloth, sweeping past the camera
        float sweep = Math.max(mix(52.4f, 53, t) * (1 - mix(53.6f, 54.6f, t)), 0.85f * mix(97, 97.6f, t) * (1 - mix(98.7f, 99.2f, t)));
        if (sweep > 0.01f) {
            boolean eye = t < 60;
            float k = eye ? mix(52.4f, 54.4f, t) : mix(97, 99.2f, t);
            g.fill(0, 0, w, h, (int) (sweep * 200) << 24 | (eye ? 0xDDF0FF : 0x2A55A8));
            for (int i = 0; i < 9; i++) {
                // bands of it rushing by
                float q = (i * 0.37f) % 1f;
                int x = (int) (w * (1.3f - 1.9f * k + (q - 0.5f) * 1.6f)), wide = (int) (w * (0.05f + 0.16f * ((i * 0.61f) % 1f)));
                g.fillGradient(x, 0, x + wide, h, (int) (sweep * 230) << 24 | (i % 3 == 0 ? 0xF4FBFF : i % 3 == 1 ? 0x58A8F0 : 0x18285C), (int) (sweep * 150) << 24 | (i % 2 == 0 ? 0x9CD8FF : 0x203878));
            }
        }
        float white = Math.max(Math.max(mix(16.2f, 16.6f, t) * (1 - mix(16.8f, 18, t)) * 0.6f, 0.45f * mix(FIRST - 0.4f, FIRST, t) * (1 - mix(FIRST, FIRST + 1.6f, t))),
                Math.max(mix(WHITE - 0.5f, WHITE - 0.2f, t) * (1 - mix(BURST - 0.6f, BURST + 3, t)), mix(183, BLANK, t) * (1 - mix(SMILE - 1, SMILE + 1, t))));
        white = Math.max(white, 0.8f * mix(FALL - 0.8f, FALL - 0.4f, t) * (1 - mix(FALL - 0.4f, FALL + 1.2f, t)));
        if (white > 0.01f) g.fill(0, 0, w, h, (int) (white * 255) << 24 | 0xF8FCFF);
        SrUltFx.line(g, mc, t, ROOM + 2, ROOM + 18, "film.bgblades.sr_u3", w, h);
    }

    // ================================================================== the room, the crystal, the copies
    /** How far up out of the floor copy i is (0 = under it, 1 = standing on it). */
    private static float risen(int i, float t) {
        int k = 0;
        for (int q = 0; q < ORDER.length; q++) if (ORDER[q] == i) k = q;
        float from = COPIES + 1.2f * k;
        return mix(from, from + 5, t) * (1 - mix(PART3 - 2, PART3, t));
    }

    /** Nobody else is in the picture; the target is not either while he is alone in the room. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        Run run = film();
        if (run == null) return;
        int id = event.getEntity().getId();
        if (id == run.owner ? run.t >= PART3 && run.t < BLANK : id != run.target || run.t < WHITE - 1) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (ALL.isEmpty() && MARKS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        PoseStack.Pose pose = event.getPoseStack().last();
        Run film = film();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            if (film != null && ready()) behind(event, film, film.t + partial, partial);
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            for (Run c : ALL.values()) {
                float t = c.t + partial;
                boolean miss = c.target < 0;
                if (!miss && mc.level.getEntity(c.owner) instanceof LivingEntity a) copies(mc, event.getPoseStack(), c, a, cam, t, partial);
                if (!miss) room(buffers, pose, cam, c, mix(ROOM - 0.6f, ROOM - 0.3f, t) * (1 - mix(WHITE - 0.5f, WHITE, t)), t);
                Vec3 o = c.origin.subtract(cam);
                float end = miss ? 0 : mix(FALL - 0.6f, FALL - 0.4f, t) * (1 - mix(FALL + 1, FALL + 6, t));
                float al = miss ? mix(STAMP - 0.5f, STAMP + 1, t) * (1 - mix(18, 26, t)) : Math.max(mix(ROOM - 0.6f, ROOM - 0.3f, t) * (1 - mix(PART3 - 0.6f, PART3 - 0.1f, t)), end);
                float size = FLAKE_SIZE * (end > 0 ? 0.55f : 1f);
                flake(buffers, pose, o, c.fwd, FLAKE, al, 0.10f, 0.24f, 0.60f, size);
                float lines = miss ? 0 : Math.max((0.93f + 0.07f * (float) Math.sin(t * 0.4)) * al, mix(ROOM - 0.6f, ROOM, t) * (1 - mix(ROOM + 2, ROOM + 7, t)));
                if (lines > 0.03f) flake(buffers, pose, o.add(0, 0.01, 0), c.fwd, FLAKE_HOT, lines, 0.80f, 0.98f, 1f, size);
            }
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !ready()) return;
        float time = clock + partial;
        MARKS.removeIf(q -> time >= q.born + q.life || q.born - time > 60);
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        if (film != null) curtain(out, pose, film, cam, film.t + partial);
        for (int layer = 0; layer < 2; layer++) for (Mark q : MARKS) if (time >= q.born && (q.kind == FIREWORK) == (layer == 0)) draw(out, pose, cam, q, (time - q.born) / q.life);
        flush(out, time, 0, 0, true);
        if (film != null && film.t + partial >= SEAL - 0.1f && film.t + partial < WHITE) shapes(mc, event, film, cam, film.t + partial, partial);
    }

    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "sr_nova"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] nova shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    private static void flush(BufferBuilder out, float time, float cx, float cy, boolean depth) {
        resync();
        RenderSystem.enableBlend();
        if (depth) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Ult").set(time % 4096f, cx, cy, 0f);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        resync();
    }

    private static void vertex(BufferBuilder out, PoseStack.Pose ps, Vec3 p, double u, double v, int kind, float seed, float l, float force) {
        out.vertex(ps.pose(), (float) p.x, (float) p.y, (float) p.z).uv((float) u, (float) v).color(seed, Mth.clamp(l, 0f, 1f), kind / 16f, Mth.clamp(force, 0f, 1f)).endVertex();
    }

    /** Over the ground and the sky, under everybody (AFTER_CUTOUT_BLOCKS, without the depth): what the video has behind them. */
    private static void behind(RenderLevelStageEvent event, Run c, float t, float partial) {
        Vec3 aim = c.at(0, HIGH + 1.0, SrNovaSystem.plan(c.d0, t)[1]);
        if (t < 8.7f) screen(event, RED_ROOM, 0, 0, 1, t, null);
        else if (t < 16.7f) screen(event, PILLARS, (t - 8.7f) / 8f, 0, 1, t, null);
        else if (t >= BURST - 1 && t < PART3) screen(event, SPEED, 0.75f * (1 - mix(BURST, BURST + 8, t)), 0.2f, 1, t * 0.35f, aim);
        else if (t >= PART3 && t < 172) {
            screen(event, SPEED, 0, 0.8f, 1, t, aim);
            float over = 0.75f * mix(160, 164, t);
            if (over > 0.01f) screen(event, RUSH_OF_LIGHT, 0, 0, over, t, null);
        } else if (t >= 172 && t < SMILE - 0.5f) screen(event, RUSH_OF_LIGHT, 0.95f * mix(174, BLANK, t), 0, 1, t, null);
        else if (t >= SMILE - 0.5f && t < FALL - 0.5f) screen(event, NIGHT, 0, 0, 1, t, null);
    }

    /** A picture over the whole screen (and well past it: the camera may be tilted); 'middle' = the place its lines come from, or null. */
    private static void screen(RenderLevelStageEvent event, int kind, float l, float seed, float force, float time, Vec3 middle) {
        org.joml.Matrix4f proj = event.getProjectionMatrix();
        double far = 18, up = far / proj.m11(), wide = proj.m11() / proj.m00();
        Vec3 look = new Vec3(event.getCamera().getLookVector()), u = new Vec3(event.getCamera().getUpVector()), r = new Vec3(event.getCamera().getLeftVector()).scale(-1);
        float cx = 0, cy = 0;
        if (middle != null) {
            Vec3 d = middle.subtract(event.getCamera().getPosition());
            double z = d.dot(look);
            if (z > 0.1) {
                cx = (float) (d.dot(r) / z * proj.m11());
                cy = (float) (d.dot(u) / z * proj.m11());
            }
        }
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int[] e : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            double px = e[0] * 1.8 * wide, py = e[1] * 1.8;
            vertex(out, event.getPoseStack().last(), look.scale(far).add(r.scale(px * up)).add(u.scale(py * up)), px, py, kind, seed, l, force);
        }
        flush(out, time, cx, cy, false);
    }

    /** The torn curtain hanging round the room, drawn up. */
    private static void curtain(BufferBuilder out, PoseStack.Pose ps, Run c, Vec3 cam, float t) {
        if (t < ROOM - 0.3f || t > 31) return;
        float l = Mth.clamp((t - ROOM) / 13.5f, 0f, 1f);
        Vec3 o = c.origin.subtract(cam);
        for (double[] ring : new double[][]{{10.5, 0}, {6.2, 31}}) {
            // (the nearer one only behind him and at the sides: the camera stands before him)
            int n = 48;
            for (int i = 0; i < n; i++) {
                double g0 = Math.PI * 2 * i / n, g1 = Math.PI * 2 * (i + 1) / n;
                if (ring[1] > 0 && Math.sin((g0 + g1) / 2) > 0.15) continue;
                Vec3 a = o.add(c.dir(Math.cos(g0) * ring[0], 0.02, Math.sin(g0) * ring[0])), b = o.add(c.dir(Math.cos(g1) * ring[0], 0.02, Math.sin(g1) * ring[0]));
                double u0 = g0 * ring[0] + ring[1], u1 = g1 * ring[0] + ring[1];
                float k = Math.min(1f, l * (ring[1] > 0 ? 1.25f : 1f));
                vertex(out, ps, a, u0, 0, CURTAIN, 0, k, 1);
                vertex(out, ps, b, u1, 0, CURTAIN, 0, k, 1);
                vertex(out, ps, b.add(0, 11, 0), u1, 11, CURTAIN, 0, k, 1);
                vertex(out, ps, a.add(0, 11, 0), u0, 11, CURTAIN, 0, k, 1);
            }
        }
    }

    private static void draw(BufferBuilder out, PoseStack.Pose ps, Vec3 cam, Mark q, float l) {
        if (q.kind == BEAM) {
            Vec3 a = q.p.subtract(cam), b = q.x.subtract(cam), side = b.subtract(a).cross(a.add(b));
            if (side.lengthSqr() < 1e-9) return;
            side = side.normalize().scale(q.s1 * 0.5);
            vertex(out, ps, a.subtract(side), 0, -1, BEAM, q.seed, l, q.force);
            vertex(out, ps, b.subtract(side), 1, -1, BEAM, q.seed, l, q.force);
            vertex(out, ps, b.add(side), 1, 1, BEAM, q.seed, l, q.force);
            vertex(out, ps, a.add(side), 0, 1, BEAM, q.seed, l, q.force);
            return;
        }
        Vec3 m = q.p.subtract(cam), x = q.x, y = q.y;
        double size = Mth.lerp(1 - Math.pow(1 - l, 3), q.s0, q.s1);
        if (x == null) {
            // turned to the eye, never more than most of the picture, and in front of the body it lands on
            Vec3 view = m.normalize();
            x = view.cross(new Vec3(0, 1, 0.001)).normalize();
            y = x.cross(view).normalize();
            if (q.kind == BALL) size = Math.min(size, m.length() * 0.62);
            double near = q.kind == BALL || q.kind == GLARE ? 1 - Math.min(0.5 / m.length(), 0.3) : 1;
            m = m.scale(near);
            size *= near;
        }
        x = x.scale(size);
        y = y.scale(size);
        vertex(out, ps, m.subtract(x).subtract(y), -1, -1, q.kind, q.seed, l, q.force);
        vertex(out, ps, m.add(x).subtract(y), 1, -1, q.kind, q.seed, l, q.force);
        vertex(out, ps, m.add(x).add(y), 1, 1, q.kind, q.seed, l, q.force);
        vertex(out, ps, m.subtract(x).add(y), -1, 1, q.kind, q.seed, l, q.force);
    }

    /** The seal over everything, and on it, black, he and the copy behind him. */
    private static void shapes(Minecraft mc, RenderLevelStageEvent event, Run c, Vec3 cam, float t, float partial) {
        screen(event, SEAL_SUN, (t - SEAL) / 3f, 0, 1, t, null);
        if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a)) return;
        Vec3 base = a.getPosition(partial).subtract(cam);
        RenderSystem.disableDepthTest();
        body(mc, event.getPoseStack(), a, base, partial, 0, 0, 0);
        body(mc, event.getPoseStack(), a, base.add(c.dir(-1.3, -0.35, 0.5)), partial, 0, 0, 0);
    }

    /** His model once more at p, under a light of one colour. */
    private static void body(Minecraft mc, PoseStack ps, LivingEntity a, Vec3 p, float partial, float r, float g, float b) {
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        int hurt = a.hurtTime;
        a.hurtTime = 0;
        d.setRenderShadow(false);
        drawing = true;
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(r, g, b, 1f);
        try {
            d.render(a, p.x, p.y, p.z, Mth.lerp(partial, a.yRotO, a.getYRot()), partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            drawing = false;
            d.setRenderShadow(mc.options.entityShadows().get());
            a.hurtTime = hurt;
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            RenderSystem.disableCull();
        }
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
            SeiranFx.v(vc, pose.pose(), pose.normal(), a, u0, 0.995f, DIM, DIM, DIM * 1.25f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b, u1, 0.995f, DIM, DIM, DIM * 1.25f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b.add(up), u1, 0.005f, DIM, DIM, DIM * 1.25f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), a.add(up), u0, 0.005f, DIM, DIM, DIM * 1.25f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), a.add(up), 0.5f, 0.005f, DIM, DIM, DIM * 1.25f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), b.add(up), 0.5f, 0.005f, DIM, DIM, DIM * 1.25f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), top, 0.5f, 0.005f, DIM, DIM, DIM * 1.25f, al);
            SeiranFx.v(vc, pose.pose(), pose.normal(), top, 0.5f, 0.005f, DIM, DIM, DIM * 1.25f, al);
        }
        buffers.endBatch(wall);
        RenderType floor = RenderType.entityTranslucentEmissive(FLOOR);
        vc = buffers.getBuffer(floor);
        Vec3 f = o.add(0, 0.03, 0), dx = c.dir(WALL_R, 0, 0), dz = c.dir(0, 0, WALL_R);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.subtract(dx).subtract(dz), 0f, 1f, DIM, DIM, DIM * 1.25f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.subtract(dx).add(dz), 0f, 0f, DIM, DIM, DIM * 1.25f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.add(dx).add(dz), 1f, 0f, DIM, DIM, DIM * 1.25f, al);
        SeiranFx.v(vc, pose.pose(), pose.normal(), f.add(dx).subtract(dz), 1f, 1f, DIM, DIM, DIM * 1.25f, al);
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
                RenderSystem.setShaderColor(0.72f * beat, 0.02f, 0.05f, 1f);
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

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START) {
            if (!mc.isPaused()) clock = (clock + 1) % 100000;
            return;
        }
        noClouds(mc);
        if (mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            MARKS.clear();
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
            SrPunchFx.brush(() -> {
                if (miss) missed(mc.level, run, a, t);
                else play(mc.level, run, a, v, t);
            });
            SrFlame.hot = false;
            SrFlame.red = false;
        }
    }

    /** The clouds are drawn after everybody: none during the film. */
    private static void noClouds(Minecraft mc) {
        boolean none = film() != null;
        if (none && clouds == null) {
            clouds = mc.options.cloudStatus().get();
            mc.options.cloudStatus().set(CloudStatus.OFF);
        } else if (!none && clouds != null) {
            mc.options.cloudStatus().set(clouds);
            clouds = null;
        }
    }

    /** The target where the plan has it (it is the server's to move; this only keeps the picture smooth). */
    private static void place(Minecraft mc, Run c, LivingEntity v, int t) {
        if (v == null || v == mc.player || !v.isAlive() || t > LAND + 4) return;
        v.hurtTime = 0;
        double[] now = SrNovaSystem.plan(c.d0, t);
        Vec3 to = c.origin.add(c.fwd.scale(now[1]));
        Vec3 by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, t >= WHITE - 1 && t <= LAND ? c.baseY + now[2] : v.getY(), to.z);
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

    // ================================================================== what hangs in the air
    private static void mark(int kind, Vec3 p, double s0, double s1, float delay, float life, float seed, float force) {
        MARKS.add(new Mark(kind, p, null, null, (float) s0, (float) s1, clock + delay, life, seed, force));
    }

    /** A great thin ring in a plane of its own round p. */
    private static void ring(Vec3 p, double size, RandomSource r, float delay, float life) {
        Vec3 n = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.6, r.nextGaussian()).normalize(), x = n.cross(UP);
        if (x.lengthSqr() < 1e-3) x = X;
        x = x.normalize();
        MARKS.add(new Mark(RING, p, x, n.cross(x).normalize(), (float) (size * 0.55), (float) size, clock + delay, life, r.nextFloat(), 1f));
    }

    private static void beam(Vec3 from, Vec3 to, double wide, float delay, float life, RandomSource r) {
        MARKS.add(new Mark(BEAM, from, to, null, 0, (float) wide, clock + delay, life, r.nextFloat(), 1f));
    }

    /** A thin splinter of light. */
    private static void shard(Vec3 from, Vec3 to, float wide, float life) {
        MARKS.add(new Mark(BEAM, from, to, null, 0, wide * 0.55f, clock, life, (float) Math.random(), 0.9f));
    }

    /** What still hangs before the camera when the picture changes. */
    private static void clear() {
        MARKS.removeIf(q -> q.kind != FIREWORK);
    }

    /** A blow into the air lands: the ball of light and its splinters, rings round it, a glare now and then. */
    private static void land(ClientLevel level, LivingEntity a, Vec3 p, double size, RandomSource r, boolean loud) {
        mark(BALL, p, size * 0.8, size, 0, 11, r.nextFloat(), 1f);
        ring(p, size * (0.9 + 0.4 * r.nextFloat()), r, 0.4f, 12);
        if (r.nextFloat() < 0.35f) ring(p, size * (1.4 + 0.5 * r.nextFloat()), r, 1.2f, 14);
        if (r.nextFloat() < 0.4f) mark(GLARE, p.add(SeiranFx.sph(r, 0.8)), 1.4, 2.6, 0.5f, 6, r.nextFloat(), 0.9f);
        if (!loud) return;
        SrComboFx.blow(level, a, 0.45f, 1.0f + 0.25f * r.nextFloat(), size > 1.2);
        SeiranFx.sound(level, p, r.nextBoolean() ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.7f, 0.8f + 0.4f * r.nextFloat());
    }

    /** The great blows of the second part: {tick, x, y, z, how big} where they land (his frame). */
    private static final double[][] LANDS = {{57, 1.5, 1.7, -1.6, 0.9}, {59, -1.7, 1.5, -1.8, 1.0}, {60, -2.6, 1.6, -2.2, 0.9}, {62, -1.55, 1.42, 0.1, 1.15}, {64, -2.4, 0.6, 0.4, 0.8}, {66, -2.0, 1.35, 0.3, 0.9},
            {68, -2.3, 0.7, 0.2, 0.7}, {71, -1.75, 2.35, 0.2, 0.9}, {73, -0.9, 1.8, 0.3, 1.25}, {75, -1.0, 2.0, 0.2, 1.15}, {76, 1.6, 0.9, 0.2, 0.7}, {78, 1.8, 1.8, 1.8, 0.9}, {80, -1.6, 1.4, 1.6, 1.1},
            {82, 1.5, 1.3, 1.4, 0.9}, {83, -1.5, 1.2, 1.4, 1.2}, {84, 1.7, 1.6, 1.8, 0.8}, {85, -1.7, 1.5, 1.6, 1.1}, {86, 1.4, 1.3, 1.5, 1.0}, {87, -1.8, 1.0, 1.4, 1.0}, {88, 1.6, 1.5, 1.7, 0.8},
            {89, -2.4, 2.5, 1.2, 1.4}, {91, 1.9, 1.3, 1.2, 0.8}, {93, -1.4, 1.6, 1.5, 0.8}, {100, 0.0, 1.32, 1.75, 1.45}, {101, 0.2, 1.6, 2.3, 1.0}, {104, -0.8, 1.6, 2.2, 1.1}, {105, 0.3, 1.0, 1.4, 0.9},
            {106, -0.6, 2.2, 1.0, 0.9}, {107, 0.2, 0.9, -1.2, 0.8}, {109, -1.0, 2.4, 0.2, 1.0}, {110, 2.0, 2.3, -1.6, 0.9}, {111, -2.4, 1.9, -1.4, 1.1}, {112, 1.7, 0.4, -0.2, 0.7}, {113, 2.2, 1.7, -1.6, 1.0}};

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        double[] pl = SrNovaSystem.plan(c.d0, t);
        double d = pl[1];
        Vec3 chest = v != null ? v.position().add(0, v.getBbHeight() * 0.55, 0) : c.at(0, 1.1 + pl[2], d);
        if (t == STAMP) stamp(level, c, a, foot(c, a, true), r);
        if (t == 9 || t == 13) SeiranFx.sound(level, a.position(), SoundEvents.BEACON_POWER_SELECT, 0.9f, t == 9 ? 0.8f : 1.3f);
        // ---- the room: the curtains go up, light rains, the copies come up in their smoke
        if (t == ROOM) {
            SeiranFx.sound(level, a.position(), SoundEvents.BEACON_ACTIVATE, 1.0f, 1.1f);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.7f, 0.6f);
            card(c.at(0, 0.4, 0), 2.0f, 7.0f, GLOW, 0f, 8f, 0.8f, CYAN, 0, 0, true);
        }
        if (t >= ROOM && t < PALM + 8) for (int i = 0; i < 3; i++) {
            // a splinter of light falling, or rising off the lines of the crystal
            double w = r.nextDouble() * Math.PI * 2, far = 1.5 + 6 * r.nextDouble();
            Vec3 p = c.at(Math.cos(w) * far, i == 0 ? 3 + 4 * r.nextDouble() : 0.05, Math.sin(w) * far);
            shard(p, p.add(0, 0.5 + 0.9 * r.nextDouble(), 0), 0.12f, 5f);
            if (i == 0) card(c.at(Math.cos(w) * far, 0.2 + 0.8 * r.nextDouble(), Math.sin(w) * far), 0.10f, 0.05f, GLOW, 0f, 12f, 0.9f, r.nextFloat() < 0.4f ? EMBER : CYAN, 0, 0, true);
        }
        for (int q = 0; q < ORDER.length; q++) {
            int i = ORDER[q], from = COPIES + Math.round(1.2f * q);
            Vec3 o = c.at(HEX_X[i], 0, HEX_Z[i]);
            if (t == from) rise(level, c, o, r);
            if (t > from && t < SEAL && (t < 60 || (t + q) % 2 == 0)) smoke(c, o, r, t < 60 ? 1.35f : 1.0f);
        }
        // ---- the hand: threads of light drawn past it, the fist closing on blue fire; the eye
        if (t >= PALM + 1 && t < 44 && t % 2 == 0) {
            Vec3 o = c.at(-0.3 - 0.4 * r.nextDouble(), 0.9 + 0.5 * r.nextDouble(), 1.1 + 0.4 * r.nextDouble());
            arc(o, c.dir(0, 0.3, 1).normalize(), UP, 1.0 + 0.5 * r.nextDouble(), r);
        }
        if (t == 44) {
            Vec3 f = fist(c, a, true, -1);
            card(f.add(c.dir(0, 0, -0.7)), 0.4f, 1.1f, GLOW, 0f, 5f, 0.5f, CYAN, 0, 0, true);
            SeiranFx.sound(level, f, SoundEvents.FIRECHARGE_USE, 0.8f, 0.7f);
        }
        if (t >= 44 && t < 53) {
            for (int i = 0; i < 2; i++) SrFlame.tuft(c.at(r.nextGaussian() * 0.9, 0.9 + 1.1 * r.nextDouble(), -0.6 - 0.5 * r.nextDouble()), new Vec3(0, 0.08, 0), 0.8f, 0, 8, r);
            card(c.at(r.nextGaussian() * 0.8, 1.5 + 0.4 * r.nextGaussian(), -0.9), 0.9f, 1.5f, GLOW, 0f, 4f, 0.55f, CYAN, 0, 0, true);
        }
        if (t >= EYE && t < 53) {
            Vec3 h = a.getEyePosition().add(c.dir(0, -0.30, 0.34));
            for (int s = -1; s <= 1; s += 2) card(h.add(c.dir(0.12 * s, 0, 0)), 0.10f, 0.16f, GLOW, 0f, 2f, 0.9f, CYAN, 0, 0, true);
            // threads of light drawn into it
            Vec3 e = h.add(c.dir(0.12, 0, 0)), from = e.add(c.dir(0.5 + 0.5 * r.nextDouble(), r.nextGaussian() * 0.5, 0.1));
            shard(from, e, 0.05f, 3f);
            if (t == EYE) SeiranFx.sound(level, h, SoundEvents.ENDER_EYE_DEATH, 0.8f, 1.5f);
        }
        if (t >= FIRST && t < WHITE) blows(level, c, a, t, r);
        // ---- the seal, the white, the burst
        if (t == SEAL) {
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.9f, 1.3f);
            SeiranFx.sound(level, a.position(), SoundEvents.BELL_RESONATE, 0.8f, 1.6f);
        }
        if (t == BURST) {
            Vec3 f = fist(c, a, true, -1);
            beam(f, chest, 1.1, 0, 6, r);
            for (int i = 0; i < 5; i++) ring(f.lerp(chest, 0.15 + 0.17 * i), 1.0 + 0.35 * i, r, 0.6f * i, 16);
            PhotonFx.lightBurst(f);
            SrComboFx.blow(level, a, 1.6f, 0.6f, true);
            SeiranFx.sound(level, f, SoundEvents.WARDEN_SONIC_BOOM, 0.8f, 1.1f);
            SeiranFx.sound(level, f, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0f, 0.7f);
            // the fireworks that go on hanging there: one of rose to the left, a white one to the right, others lower down
            double[][] q = {{-4.6, 3.6, 7.5, 2.4, 0.2}, {4.4, 5.2, 7.0, 3.0, 0.6}, {-4.8, 0.9, 5.0, 2.2, 0.9}, {2.2, 7.8, 9.0, 2.4, 0.5}, {-3.0, 7.0, 9.5, 2.6, 0.8}, {0.6, 0.8, 5.5, 1.7, 0.6}, {6.5, 3.0, 8.5, 2.6, 0.85}};
            for (double[] e : q) mark(FIREWORK, c.at(e[0], e[1], e[2]), e[3] * 0.85, e[3], 0, 30 + 4 * r.nextFloat(), (float) e[4], 0.95f);
        }
        if (t > BURST && t < PART3) {
            if (t % 6 == 0) {
                Vec3 p = c.at(r.nextGaussian() * 4.5, 3.5 + 2.6 * r.nextGaussian(), d * (0.5 + 0.4 * r.nextDouble()));
                mark(FIREWORK, p, 0.8, 1.8 + r.nextFloat(), 0, 15, r.nextFloat(), 0.9f);
                SeiranFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, 0.8f, 0.8f + 0.4f * r.nextFloat());
            }
            for (int i = 0; i < 3; i++) {
                Vec3 p = c.at(r.nextGaussian() * 3.5, 3 + 2.2 * r.nextGaussian(), 1 + d * r.nextDouble()), way = p.subtract(chest).normalize();
                shard(p, p.add(way.scale(0.8)), 0.16f, 5f);
            }
        }
        if (t == LAST) {
            Vec3 f = fist(c, a, true, -1);
            mark(BALL, f.add(chest.subtract(f).normalize().scale(0.8)), 0.8, 1.15, 0, 9, r.nextFloat(), 1f);
            mark(BALL, chest, 1.4, 1.9, 0, 3, r.nextFloat(), 1f);
            mark(FIREWORK, c.at(4.2, 5.8, 8.5), 2.2, 3.2, 0, 16, 0.2f, 1f);
            mark(FIREWORK, c.at(-4.8, 6.2, 9.0), 2.2, 3.4, 0, 16, 0.9f, 1f);
            SrComboFx.blow(level, a, 1.3f, 0.7f, true);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.4f);
        }
        for (int i = 0; i < HITS.length; i++) if (t == HITS[i] - 1) shotOfLight(c, chest, t, i, r);
        for (int i = 0; i < HITS.length; i++) if (t == HITS[i]) struck(level, a, chest, i, r);
        // ---- his face; the glitter in the air, the glow he kneels in; the target comes down
        if (t == SMILE) SeiranFx.sound(level, a.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 0.6f);
        if (t == FALL - 1) for (int i = 0; i < 170; i++) glitter(c, d, r, 6 + 14 * r.nextFloat());
        if (t >= FALL && t < LAND) for (int i = 0; i < 16; i++) glitter(c, d, r, 8);
        if (t >= FALL - 1 && t < FALL + 6) {
            Vec3 o = a.position();
            card(o.add(0, 0.5, 0), 1.6f, 2.6f, GLOW, 0f, 4f, 0.5f - 0.06f * (t - FALL), CYAN, 0, 0, true);
            for (int i = 0; i < 3; i++) {
                double w = r.nextDouble() * Math.PI * 2;
                Vec3 p = o.add(Math.cos(w) * 1.1, 0.05, Math.sin(w) * 1.1);
                shard(p, p.add(0, 0.7 + 0.8 * r.nextDouble(), 0), 0.16f, 5f);
            }
        }
        if (t == LAND && v != null) {
            BlockState under = SeiranFx.groundAt(level, v.position());
            for (int i = 0; i < 8; i++) {
                double w = Math.PI * 2 * i / 8;
                DustFx.burst(level, v.position().add(Math.cos(w) * 0.6, 0.1, Math.sin(w) * 0.6), new Vec3(Math.cos(w), 0.3, Math.sin(w)), under, 2);
            }
            EffectsManager.shakeOnly(v.position(), 0.5f, 6);
            SeiranFx.sound(level, v.position(), SoundEvents.PLAYER_BIG_FALL, 1.0f, 0.7f);
        }
    }

    /** A thread of light bending past. */
    private static void arc(Vec3 o, Vec3 x, Vec3 y, double size, RandomSource r) {
        MARKS.add(new Mark(RING, o, x, y, (float) (size * 0.9), (float) size, clock, 9, 0.6f * r.nextFloat(), 0.8f));
    }

    private static void glitter(Run c, double d, RandomSource r, float life) {
        Vec3 p = c.at(r.nextGaussian() * 4.5, 0.2 + 5.5 * r.nextDouble(), -1.5 + (d + 4) * r.nextDouble());
        card(p, 0.17f, 0.07f, GLOW, 0f, life, 1f, r.nextInt(3) == 0 ? CYAN : BLUE, 0, 0, true);
    }

    /** The second part: his blows and kicks, thrown into the air with the copies'. */
    private static void blows(ClientLevel level, Run c, LivingEntity a, int t, RandomSource r) {
        if (t == 61 || t == 69 || t == 77 || t == GRIN || t == 99 || t == 102 || t == 108) clear();
        for (double[] q : LANDS) if (t == (int) q[0]) land(level, a, c.at(q[1], q[2], q[3]), q[4] * 1.45, r, true);
        if (t == FIRST) {
            mark(FIREWORK, c.at(0, 1.35, -0.7), 1.6, 2.3, 0, 6, 0.6f, 1f);
            SrComboFx.blow(level, a, 1.0f, 0.8f, true);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.6f);
        }
        if (t >= FIRST && t < 61) for (int i = 0; i < 3; i++) {
            // splinters flying past the camera
            Vec3 p = c.at((r.nextBoolean() ? -1 : 1) * (0.7 + 0.8 * r.nextDouble()), 1.3 + 0.5 * r.nextGaussian(), -0.4);
            shard(p, p.add(p.subtract(c.at(0, 1.3, -0.4)).add(c.dir(0, 0, 0.8)).normalize().scale(0.9)), 0.22f, 3f);
        }
        if (t == 66) {
            beam(c.at(1.9, 0.35, 0.55), c.at(-2.3, 1.45, 0.35), 0.75, 0, 7, r);
            beam(c.at(1.7, 0.75, 0.35), c.at(-2.0, 1.60, 0.25), 0.22, 0.5f, 7, r);
        }
        if (t == 71) {
            beam(c.at(-1.95, 2.9, 0.5), c.at(-1.35, -0.1, 0.7), 0.55, 0, 7, r);
            beam(c.at(-2.35, 2.8, 0.3), c.at(-1.95, 0.0, 0.5), 0.30, 0.6f, 7, r);
        }
        // the heel over his back: a great stroke falling away from it
        if (t == 75) SrPunchFx.swing(c.at(-0.6, 0.2, 0.3), UP, c.dir(-1, 0, 0), 1.9, 8, 92, 0.9, 0f, 9f);
        if (t == 89) beam(c.at(-3.8, 3.3, 1.0), c.at(3.0, 0.2, 0.0), 1.25, 0, 8, r);
        if (t == 90) beam(c.at(-3.6, 2.9, 0.9), c.at(3.0, 0.5, 0.0), 0.30, 0, 6, r);
        if (t == 90 || t == 91) {
            boolean right = t == 90;
            Vec3 x = c.dir(right ? 1 : -1, 0.1, 0);
            SrPunchFx.swing(c.at(0, 1.35, 0.1), c.dir(right ? -0.3 : 0.3, 0, 1).normalize(), x.normalize(), 1.2, -40, 150, 0.55, 0f, 3f);
        }
        if (t == 93) beam(c.at(-3.8, 2.3, 0.9), c.at(3.8, 0.9, 0.3), 1.15, 0, 5, r);
        if (t == 104) beam(c.at(0.4, 1.0, -2.6), c.at(0.4, 1.25, 1.2), 0.65, 0, 7, r);
        if (t == 105) SrPunchFx.swing(c.at(-0.1, 1.0, 0.2), UP, Z(c), 1.5, -20, 140, 0.7, 0f, 3f);
        if (t == 110) {
            SrPunchFx.swing(c.at(-0.55, 0.7, -0.1), UP, Z(c), 1.8, -12, 112, 0.6, 0f, 3.5f);
            beam(c.at(-0.5, 3.0, -0.4), c.at(-1.3, 0.0, 0.3), 0.75, 0, 5, r);
            beam(c.at(-0.9, 2.9, -0.5), c.at(-1.8, 0.0, 0.1), 0.35, 0.5f, 5, r);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.5f);
        }
        if (t == 66 || t == 71 || t == 75 || t == 89 || t == 93 || t == 105 || t == 110) SeiranFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.7f + 0.3f * r.nextFloat());
        // further off, more and more of them: the copies' own
        if (t > 60 && r.nextFloat() < 0.22f) {
            int i = r.nextInt(6);
            land(level, a, c.at(HEX_X[i] * 0.85 + r.nextGaussian(), 1.2 + 1.6 * r.nextDouble(), HEX_Z[i] * 0.85 + r.nextGaussian()), 1.1 + 0.7 * r.nextFloat(), r, false);
        }
        if (t > 60 && t % 5 == 0) {
            double w = r.nextDouble() * Math.PI * 2;
            ring(c.at(Math.cos(w) * 2.2, 1.6, Math.sin(w) * 2.2), 1.2 + 1.2 * r.nextFloat(), r, 0, 13);
            shard(c.at(Math.cos(w) * 1.6, 0.5, Math.sin(w) * 1.6), c.at(Math.cos(w) * 2.3, 0.5 + 2 * r.nextDouble(), Math.sin(w) * 2.3), 0.15f, 4f);
        }
    }

    private static Vec3 Z(Run c) {
        return c.dir(0, 0, 1);
    }

    /** Beams on their way to the target: first from below and before it, one by one; from above in sheaves; then all slanting down one way. */
    private static void shotOfLight(Run c, Vec3 chest, int t, int i, RandomSource r) {
        Vec3 aim = chest.add(c.dir(0.28 * r.nextGaussian(), 0.30 * r.nextGaussian(), 0));
        if (t < 160) {
            double side = i % 2 == 0 ? 1 : -1;
            beam(aim.add(c.dir(side * (3.2 + r.nextDouble()), -0.5 + 0.5 * r.nextGaussian(), -1.5)), aim, 0.75, 0, 6, r);
            beam(aim.add(c.dir(-side * (2.4 + r.nextDouble()), -1.6, -1.6)), aim.add(c.dir(-side * 0.6, -0.5, 0)), 0.45, 0.8f, 5, r);
            if (i % 2 == 1) beam(aim.add(c.dir(0.2, -2.6, -1.6)), aim.add(0, -0.9, 0), 0.5, 1.4f, 5, r);
        } else if (t < 172) {
            for (int k = 0; k < 4; k++) {
                Vec3 o = chest.add(c.dir(r.nextGaussian() * 1.1, r.nextGaussian() * 0.5, r.nextGaussian() * 1.1));
                beam(o.add(c.dir(-0.6, 4.0, 1.4)), o.add(c.dir(0.3, -1.6, -0.6)), 0.18 + 0.30 * r.nextDouble(), 0.7f * k, 6, r);
            }
        } else {
            for (int k = 0; k < 5; k++) {
                Vec3 o = chest.add(c.dir(0.5 + r.nextGaussian() * 0.5, r.nextGaussian() * 1.1, 0));
                beam(o.add(c.dir(0.2, 2.8, -4.2)), o.add(c.dir(-0.2, -2.2, 3.4)), 0.20 + 0.35 * r.nextDouble(), 0.4f * k, 5, r);
            }
        }
    }

    /** One of them lands. */
    private static void struck(ClientLevel level, LivingEntity a, Vec3 chest, int i, RandomSource r) {
        Vec3 p = chest.add(r.nextGaussian() * 0.22, r.nextGaussian() * 0.28, r.nextGaussian() * 0.22);
        mark(GLARE, p, 0.6, 1.1, 0, 5, r.nextFloat(), 1f);
        mark(FIREWORK, p, 0.7, 1.5, 0, 6, 0.6f, 0.8f);
        for (int k = 0; k < 6; k++) {
            Vec3 w = SeiranFx.sph(r, 1);
            shard(p.add(w.scale(0.25)), p.add(w.scale(0.7 + 0.5 * r.nextDouble())), 0.10f, 4f);
        }
        SrComboFx.blow(level, a, 0.35f, 1.0f + 0.02f * i, false);
        if (i < 12 || i % 2 == 0) SeiranFx.sound(level, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.8f, 0.9f + 0.4f * r.nextFloat());
    }

    /** Nobody in reach: the stamp and the crystal for a moment, two blows into the air. */
    private static void missed(ClientLevel level, Run c, LivingEntity a, int t) {
        RandomSource r = level.random;
        if (t == STAMP) stamp(level, c, a, foot(c, a, true), r);
        if (t == 14 || t == 19) land(level, a, fist(c, a, t == 14, -1).add(c.fwd.scale(1.1)), 0.9, r, true);
    }

    /** 5: the foot comes down in red fire: the floor splits, the red bursts out under it. */
    private static void stamp(ClientLevel level, Run c, LivingEntity a, Vec3 foot, RandomSource r) {
        SeiranFx.sound(level, foot, SoundEvents.PLAYER_BIG_FALL, 1.0f, 0.5f);
        SeiranFx.sound(level, foot, SoundEvents.GENERIC_EXPLODE, 0.6f, 0.7f);
        // (in the film the next picture is his face: nothing may be left hanging in front of it)
        if (film() == c) return;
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
    }

    /** A copy comes up out of its hexagon: red fire and smoke, the hexagon flashing. */
    private static void rise(ClientLevel level, Run c, Vec3 o, RandomSource r) {
        SrFlame.red = true;
        SrFlame.tufts(r, o.add(0, 0.2, 0), UP, 10, 0.7f);
        SrFlame.red = false;
        card(o.add(0, 0.2, 0), 0.8f, 2.4f, GLOW, 0f, 5f, 0.8f, EMBER, 0, 0, true);
        SeiranFx.sound(level, o, SoundEvents.FIRECHARGE_USE, 0.5f, 0.6f);
        SeiranFx.sound(level, o, SoundEvents.SOUL_ESCAPE, 0.9f, 0.8f);
    }

    /** The red smoke round a copy (round it and behind it: it stays seen through it), and its red fire. */
    private static void smoke(Run c, Vec3 o, RandomSource r, float k) {
        double w = r.nextDouble() * Math.PI * 2;
        Vec3 p = o.add(c.dir(Math.cos(w) * 0.7, 0.3 + 1.6 * r.nextDouble(), -0.5 + Math.sin(w) * 0.5));
        CARDS.add(new Card(p, null, 0.8f * k, 1.7f * k, 0f, CLOUD, BLOOD, 0.42f, r.nextFloat() * 6.28f, now(), 14f + r.nextInt(6), false));
    }
}
