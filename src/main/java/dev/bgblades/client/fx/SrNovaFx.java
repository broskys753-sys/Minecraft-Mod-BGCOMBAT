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
 * the foot over a red floor; his face; his bust among pillars of light; the crystal seen from before him, columns of red and cyan energy standing
 * on its hexagons (0.105) in the room of blue fog, out of which come the red copies of him; the hand that opens and closes, the eye; the blows into the air without a rest in a storm of balls of light,
 * splinters, great rings and beams (0.105); the seal with their black shapes; the white; from behind and above him, the target
 * far off among the fireworks; struck once more; the shots of light on it, head on, from the side, then a rush of light that turns white; his face
 * in the night of blue flames; the target falling out of the air, he on one knee under a rain of blue glitter. What stands behind them and hangs in the
 * air is worked out by the shader sr_nova (Mark, screen). The one who does it and (0.106) the one it is done to see it as a film (CamLock.film); the others see the room, the crystal,
 * the copies and what hangs in the air. Positions are in the pair's frame: x = his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrNovaFx {
    private static final ResourceLocation FLAKE = SeiranFx.tex("sr_compass"), FLAKE_HOT = SeiranFx.tex("sr_compass_hot"),
            FOG = SeiranFx.tex("sr_nova_fog"), FLOOR = SeiranFx.tex("sr_nova_floor");
    private static final float[] BLUE = {0.10f, 0.35f, 1f}, CYAN = {0.30f, 0.85f, 1f}, BLOOD = {0.55f, 0.02f, 0.05f}, EMBER = {1f, 0.10f, 0.12f};
    private static final Vec3 X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1), UP = new Vec3(0, 1, 0);
    private static final float DIM = 0.38f, FLAKE_SIZE = (float) (CRYSTAL * 2), WALL_R = 18f, WALL_H = 15f, COLUMN_LIFE = 17f;
    /** What the shader draws (its 'kind'). */
    private static final int RED_ROOM = 0, PILLARS = 1, COLUMN = 2, SEAL_SUN = 3, SPEED = 4, RUSH_OF_LIGHT = 5, BALL = 6, RING = 7, GLARE = 8, FIREWORK = 9, NIGHT = 10, BEAM = 11, PILLAR = 12;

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
        /** 0.106: where his right fist, left fist, right foot and left foot have been in the last moments (from his feet): {x, y, z, when}. */
        final List<List<double[]>> ways = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());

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

    /** The move is being done to him. */
    public static boolean holds(LivingEntity e) {
        for (Run run : ALL.values()) if (run.target == e.getId() && run.t <= LEN) return true;
        return false;
    }

    public static boolean playing(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run != null && run.target >= 0;
    }

    /** The move he does, or that is done to him (0.106), or null. */
    private static Run of(int id) {
        Run own = ALL.get(id);
        if (own != null) return own;
        for (Run run : ALL.values()) if (run.target == id) return run;
        return null;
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
        if (target >= 0 && (a == mc.player || v == mc.player) && CombatConfig.get().cinematicCamera)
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
        if (run == null || mc.player == null || mc.player.getId() != owner && mc.player.getId() != run.target) return;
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

    static boolean filming() {
        return film() != null;
    }

    /** The film that is being shown to this player, or null. */
    private static Run film() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : of(mc.player.getId());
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
        else if (t < 60.7f) s = v(-0.1, 1.15, 2.45 + 0.02 * (t - 53), -0.05, 1.12, 0.3);                                // the volley at the camera
        else if (t < 66) s = v(1.5, 1.05, 2.9, -0.1, 1.15, 0.5);                                                          // from his right, before him
        else if (t < 71) s = v(-1.7, 0.45, 2.6, 0.05, 1.30, 0.4);                                                         // from below, on his left
        else if (t < 76.7f) s = v(3.4, 1.35, 0.9, 0.0, 1.10, 0.75);                                                       // from the side
        else if (t < 82) s = between(v(3.9, 1.75, -6.6, 0.1, 1.0, 0.3), v(1.0, 1.5, -6.2, 0.2, 1.0, 0.3), (t - 76.7f) / 5.3f);  // past a copy, from far behind
        else if (t < 88.4f) s = v(0.75 - 0.05 * (t - 82), 1.0, -2.3, 0.15, 1.10, 0.5);                                    // near behind him
        else if (t < 94) s = v(-0.8, 0.95, -2.5, 0.0, 1.20, 0.4);
        else if (t < 97) s = v(-0.95, 1.45, 1.55, 0.02, 1.32, 0.3);                                                       // his face behind the fists
        else if (t < 102.2f) s = v(-3.3, 1.25, 1.0, 0.0, 1.10, 0.8);                                                      // from his left
        else if (t < 106) s = v(0.2, 2.9, 3.1, 0.0, 0.95, 0.4);                                                           // from above
        else if (t < SEAL - 0.1f) s = v(1.05, 0.80, 3.1, -0.1, 1.20, 0.2);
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
            s[1] = new Vec3(s[1].x, s[1].y, s[1].z + 1.5 * k);
        }
        Vec3 by = shake(t, STAMP, 0.10f, 0.35f).add(shake(t, FIRST, 0.05f, 0.5f)).add(shake(t, 66, 0.06f, 0.4f)).add(shake(t, 89, 0.08f, 0.35f)).add(shake(t, KICKS[0] + 1, 0.10f, 0.35f)).add(shake(t, KICKS[1] + 1, 0.10f, 0.35f))
                .add(shake(t, 110, 0.10f, 0.3f)).add(shake(t, BURST, 0.16f, 0.2f)).add(shake(t, LAST, 0.12f, 0.3f));
        for (int q : HITS) if (t >= q && t < q + 3) by = by.add(shake(t, q, 0.045f, 0.7f));
        return new Vec3[]{s[0].add(by), s[1].add(by)};
    }

    /** The picture tilted, as the video holds it (degrees). */
    private static float roll(float t) {
        if (t >= 6 && t < 8.7f) return -10;
        if (t >= 44.3f && t < 52.7f) return 8;
        if (t >= 60.7f && t < 66) return 7;
        if (t >= 66 && t < 71) return -9;
        if (t >= 76.7f && t < 94) return -8;
        if (t >= 94 && t < 97) return 8;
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
        double fov = t < 6 ? 40 : t < 16.7f ? 46 : t < PALM - 0.3f ? 56 : t < EYE - 0.3f ? 50 : t < 52.7f ? 40 : t < 76.7f ? 54 : t < 82 ? 40 : t < 94 ? 54 : t < 97 ? 46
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
        // the fist sweeping past the camera
        float sweep = mix(52.4f, 53, t) * (1 - mix(53.6f, 54.6f, t));
        if (sweep > 0.01f) {
            float k = mix(52.4f, 54.4f, t);
            g.fill(0, 0, w, h, (int) (sweep * 200) << 24 | 0xDDF0FF);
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
                float al = miss ? mix(STAMP - 0.5f, STAMP + 1, t) * (1 - mix(18, 26, t)) : mix(ROOM - 0.6f, ROOM - 0.3f, t) * (1 - mix(LEN - 3, LEN, t)); // (0.106: it stays to the very end)
                // (not in the shots of the target being struck: there it is out of the film)
                if (film == c && t >= PART3 - 0.4f && t < SMILE - 0.5f) al = 0;
                float size = FLAKE_SIZE;
                flake(buffers, pose, o, c.fwd, FLAKE, al, 0.10f, 0.24f, 0.60f, size);
                float lines = miss || al <= 0 ? 0 : Math.max((0.93f + 0.07f * (float) Math.sin(t * 0.4)) * al, mix(ROOM - 0.6f, ROOM, t) * (1 - mix(ROOM + 2, ROOM + 7, t)));
                if (lines > 0.03f) flake(buffers, pose, o.add(0, 0.01, 0), c.fwd, FLAKE_HOT, lines, 0.80f, 0.98f, 1f, size);
            }
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !ready()) return;
        float time = clock + partial;
        MARKS.removeIf(q -> time >= q.born + q.life || q.born - time > 60);
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Run c : ALL.values()) if (c.target >= 0) columns(out, pose, c, cam, c.t + partial);
        for (int layer = 0; layer < 2; layer++) for (Mark q : MARKS) if (time >= q.born && (q.kind == FIREWORK) == (layer == 0)) draw(out, pose, cam, q, (time - q.born) / q.life);
        flush(out, time, 0, 0, true);
        for (Run c : ALL.values()) if (mc.level.getEntity(c.owner) instanceof LivingEntity a) follow(c, a, c.t + partial, time, partial);
        SrPunchFx.dashes(pose, cam, partial);
        if (film != null && film.t + partial >= SEAL - 0.1f && film.t + partial < WHITE) shapes(mc, event, film, cam, film.t + partial, partial);
    }

    /** How long the light hangs on behind a fist, in ticks. */
    private static final double HANGS = 2.8;

    /** 0.106: strokes of light drawn along the way his fists (and the foot of the axe kick) really go, frame by frame; the copies' too. */
    private static void follow(Run c, LivingEntity a, float t, float time, float partial) {
        if (t < STAMP + 1 || c.target >= 0 && t >= PART3) return;
        Vec3 feet = a.getPosition(partial);
        boolean many = c.target >= 0 && t >= FIRST - 1 && t < WHITE, hot = SeiranFx.hot(c.owner);
        for (int k = 0; k < 4; k++) {
            List<double[]> way = c.ways.get(k);
            Vec3 p = k < 2 ? SeiranFx.limb(a, 2 * k + 1, partial) : sole(a, k == 2, partial);
            if (p == null || p.distanceToSqr(feet) > 16) continue;
            p = p.subtract(feet);
            if (way.isEmpty() || time > way.get(way.size() - 1)[3] + 0.02) way.add(new double[]{p.x, p.y, p.z, time});
            way.removeIf(q -> time - q[3] > HANGS || q[3] > time + 1);
            if (way.size() < 3 || k == 2 && (t < KICKS[1] - 1.5f || t > KICKS[1] + 3.5f && t < 107.5f || t > 117) || k == 3 && (t < KICKS[0] - 1.5f || t > KICKS[0] + 3.5f)) continue;
            List<Vec3> line = smooth(way);
            double len = 0;
            for (int i = 1; i < line.size(); i++) len += line.get(i).distanceTo(line.get(i - 1));
            float force = (float) Mth.clamp((len - 0.45) / 0.5, 0, 1);
            if (force <= 0.02f) continue;
            float w = k > 1 ? 1.0f : 0.72f, seed = 0.17f + 0.31f * k;
            for (int i = many ? 5 : -1; i >= -1; i--) {
                Vec3 o = i < 0 ? feet : feet.add(c.dir(HEX_X[i], 0, HEX_Z[i]));
                SrPunchFx.trail(line.stream().map(o::add).toList(), w, (seed + 0.13f * (i + 1)) % 1f, force, hot);
            }
        }
    }

    /** A curve through the points (Catmull-Rom). */
    private static List<Vec3> smooth(List<double[]> q) {
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i + 1 < q.size(); i++) {
            double[] a = q.get(Math.max(i - 1, 0)), b = q.get(i), d = q.get(i + 1), e = q.get(Math.min(i + 2, q.size() - 1));
            for (int s = 0; s < 4; s++) {
                double u = s / 4.0, u2 = u * u, u3 = u2 * u;
                double[] p = new double[3];
                for (int n = 0; n < 3; n++) p[n] = 0.5 * (2 * b[n] + (d[n] - a[n]) * u + (2 * a[n] - 5 * b[n] + 4 * d[n] - e[n]) * u2 + (3 * b[n] - a[n] - 3 * d[n] + e[n]) * u3);
                out.add(new Vec3(p[0], p[1], p[2]));
            }
        }
        double[] z = q.get(q.size() - 1);
        out.add(new Vec3(z[0], z[1], z[2]));
        return out;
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

    /** When the column of hexagon i shoots up. */
    private static float columnAt(int i) {
        int k = 0;
        for (int q = 0; q < ORDER.length; q++) if (ORDER[q] == i) k = q;
        return ROOM - 0.9f + 0.45f * k;
    }

    /** The columns of energy on the six hexagons of the crystal, each a hexagon itself, one inside the other; the far sides first. */
    private static void columns(BufferBuilder out, PoseStack.Pose ps, Run c, Vec3 cam, float t) {
        if (t < ROOM - 1 || t > ROOM + COLUMN_LIFE + 4) return;
        record Side(Vec3 a, Vec3 b, double u0, double u1, float l, float seed, double far) {}
        List<Side> sides = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            float l = (t - columnAt(i)) / COLUMN_LIFE;
            if (l <= 0 || l >= 1) continue;
            for (int in = 0; in < 2; in++) {
                double w = in == 0 ? 1.22 : 0.72;
                for (int k = 0; k < 6; k++) {
                    double g0 = Math.PI / 3 * k, g1 = Math.PI / 3 * (k + 1);
                    Vec3 a = c.at(HEX_X[i] + Math.cos(g0) * w, 0.05, HEX_Z[i] + Math.sin(g0) * w).subtract(cam), b = c.at(HEX_X[i] + Math.cos(g1) * w, 0.05, HEX_Z[i] + Math.sin(g1) * w).subtract(cam);
                    sides.add(new Side(a, b, k * w, (k + 1) * w, l, (i * 2 + in + 1) / 16f, a.add(b).horizontalDistanceSqr()));
                }
            }
        }
        sides.sort((x, y) -> Double.compare(y.far, x.far));
        for (Side q : sides) {
            vertex(out, ps, q.a, q.u0, 0, COLUMN, q.seed, q.l, 1);
            vertex(out, ps, q.b, q.u1, 0, COLUMN, q.seed, q.l, 1);
            vertex(out, ps, q.b.add(0, 13, 0), q.u1, 13, COLUMN, q.seed, q.l, 1);
            vertex(out, ps, q.a.add(0, 13, 0), q.u0, 13, COLUMN, q.seed, q.l, 1);
        }
    }

    private static void draw(BufferBuilder out, PoseStack.Pose ps, Vec3 cam, Mark q, float l) {
        if (q.kind == BEAM) {
            Vec3 a = q.p.subtract(cam), b = q.x.subtract(cam), side = b.subtract(a).cross(a.add(b));
            if (side.lengthSqr() < 1e-9) return;
            // (never a wall of white right before the camera)
            Vec3 along = b.subtract(a);
            double near = a.add(along.scale(Mth.clamp(-a.dot(along) / along.lengthSqr(), 0, 1))).length();
            side = side.normalize().scale(Math.min(q.s1, 0.24 * near) * 0.5);
            vertex(out, ps, a.subtract(side), 0, -1, BEAM, q.seed, l, q.force);
            vertex(out, ps, b.subtract(side), 1, -1, BEAM, q.seed, l, q.force);
            vertex(out, ps, b.add(side), 1, 1, BEAM, q.seed, l, q.force);
            vertex(out, ps, a.add(side), 0, 1, BEAM, q.seed, l, q.force);
            return;
        }
        Vec3 m = q.p.subtract(cam), x = q.x, y = q.y;
        double size = Mth.lerp(1 - Math.pow(1 - l, 3), q.s0, q.s1);
        // (0.106: nor bands across the picture from what is right before it)
        if (q.kind == GLARE && m.length() < 2.6 || q.kind == RING && y != null && Math.abs(y.y) + Math.abs(x.y) > 0.01 && Math.abs(m.length() - size) < 1.3) return;
        if (q.kind == PILLAR) {
            // upright, its foot on the ground, turned to the eye round itself: s0 = half as wide, s1 = as high
            Vec3 side = new Vec3(-m.z, 0, m.x).normalize().scale(q.s0);
            vertex(out, ps, m.subtract(side), -1, -1, PILLAR, q.seed, l, q.force);
            vertex(out, ps, m.add(side), 1, -1, PILLAR, q.seed, l, q.force);
            vertex(out, ps, m.add(side).add(0, q.s1, 0), 1, 1, PILLAR, q.seed, l, q.force);
            vertex(out, ps, m.subtract(side).add(0, q.s1, 0), -1, 1, PILLAR, q.seed, l, q.force);
            return;
        }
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
                if (!miss && mc.player != null && (mc.player.getId() == run.owner || mc.player.getId() == run.target)) CamLock.stop(mc);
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
        if (v == null || !v.isAlive() || t > LEN) return;
        v.hurtTime = 0;
        double[] now = SrNovaSystem.plan(c.d0, t);
        Vec3 to = c.origin.add(c.fwd.scale(now[1]));
        c.baseY = SrNovaSystem.follow(v, to, c.baseY);
        if (v == mc.player) {
            // 0.106: he sees the film too: his own client moves him along the plan (the server only if he is not where he should be)
            Vec3 at = SrNovaSystem.where(v, to, c.baseY + now[2]);
            v.setPos(at.x, at.y, at.z);
            v.setDeltaMovement(Vec3.ZERO);
            v.setOnGround(now[2] < 0.01);
            v.fallDistance = 0;
            // (while the camera is not the player the game does not send where he is)
            if (mc.getCameraEntity() != v) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(at.x, at.y, at.z, v.getYRot(), v.getXRot(), v.onGround()));
            return;
        }
        Vec3 by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 16 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, t >= WHITE - 1 ? c.baseY + now[2] : v.getY(), to.z);
    }

    /** Where a fist of his is now (right = 1, left = 3 in SeiranFx.limb), moved to where copy i stands (i < 0 = his own). */
    private static Vec3 fist(Run c, LivingEntity a, boolean right, int i) {
        Vec3 f = SeiranFx.limb(a, right ? 1 : 3, 1f);
        if (f == null || f.distanceToSqr(a.position()) > 9) f = a.position().add(c.dir(right ? 0.3 : -0.3, 1.3, 0.5));
        return i < 0 ? f : f.add(c.dir(HEX_X[i], 0, HEX_Z[i]));
    }

    /** 0.106: the sole of a foot. (SeiranFx.limb 5 and 7 lie the other way from the knee, up along the thigh: right only for a leg that stands straight.) */
    private static Vec3 sole(LivingEntity a, boolean right, float partial) {
        Vec3 knee = SeiranFx.limb(a, right ? 4 : 6, partial), up = SeiranFx.limb(a, right ? 5 : 7, partial);
        return knee == null || up == null ? null : knee.subtract(up.subtract(knee).scale(0.5));
    }

    private static Vec3 foot(Run c, LivingEntity a, boolean right) {
        Vec3 f = sole(a, right, 1f);
        if (f == null || f.distanceToSqr(a.position()) > 9) f = a.position().add(c.dir(right ? 0.35 : -0.35, 0.1, 0));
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

    /** A blow into the air lands, driven along 'way': the ball of light, a ring thrown open square to the blow, a glare now and then. */
    private static void land(ClientLevel level, LivingEntity a, Vec3 p, Vec3 way, double size, RandomSource r, boolean loud) {
        mark(BALL, p, size * 0.8, size, 0, 11, r.nextFloat(), 1f);
        Vec3 x = way.cross(UP);
        x = x.lengthSqr() < 1e-3 ? X : x.normalize();
        MARKS.add(new Mark(RING, p, x, way.cross(x).normalize(), (float) (size * 0.4), (float) (size * 1.1), clock + 0.4f, 8, r.nextFloat(), 1f));
        if (r.nextFloat() < 0.4f) mark(GLARE, p, 1.4, 2.6, 0.5f, 6, r.nextFloat(), 0.9f);
        if (!loud) return;
        SrComboFx.blow(level, a, 0.45f, 1.0f + 0.25f * r.nextFloat(), size > 1.2);
        SeiranFx.sound(level, p, r.nextBoolean() ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.7f, 0.8f + 0.4f * r.nextFloat());
    }

    /** Which way his forearm drives the fist. */
    private static Vec3 driven(Run c, LivingEntity a, boolean right) {
        Vec3 e = SeiranFx.limb(a, right ? 0 : 2, 1f), f = SeiranFx.limb(a, right ? 1 : 3, 1f);
        Vec3 d = e == null || f == null ? c.fwd : f.subtract(e);
        return d.lengthSqr() < 1e-4 ? c.fwd : d.normalize().add(c.fwd.scale(0.35)).normalize();
    }

    private static void pillar(Vec3 foot, double wide, double high, float delay, float life, RandomSource r) {
        MARKS.add(new Mark(PILLAR, foot, null, null, (float) wide, (float) high, clock + delay, life, r.nextFloat(), 1f));
    }

    /** Would something this big at p hide him from the camera of the film? */
    private static boolean hides(Run c, Vec3 p, double size) {
        if (film() != c) return false;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), way = c.at(0, 1.1, 0.4).subtract(eye);
        double k = p.subtract(eye).dot(way) / way.lengthSqr();
        return k > -0.2 && k < 1.05 && p.distanceTo(eye.add(way.scale(Math.max(k, 0)))) < 0.45 * size + 0.35 || p.distanceTo(eye) < size;
    }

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
        if (t >= ROOM - 1 && t < PALM - 4) {
            if (t == ROOM - 1) for (int i = 0; i < 6; i++) {
                // out of the little circles beyond the hexagons
                double w = Math.PI / 3 * i, far = 0.81 * CRYSTAL;
                pillar(c.at(Math.cos(w) * far, 0.05, Math.sin(w) * far), 0.16, 9, 0.35f * i, 16, r);
            }
            for (int i = 0; i < 2; i++) {
                double w = r.nextDouble() * Math.PI * 2, far = 1.6 + 7 * r.nextDouble();
                pillar(c.at(Math.cos(w) * far, 0.05, Math.sin(w) * far), 0.05 + 0.07 * r.nextDouble(), 1.5 + 5 * r.nextDouble(), 0, 7 + 5 * r.nextFloat(), r);
            }
        }
        for (int i = 0; i < 6; i++) if (t == Math.round(columnAt(i))) {
            // a column breaks out of its hexagon
            Vec3 o = c.at(HEX_X[i], 0.1, HEX_Z[i]);
            card(o.add(0, 0.4, 0), 1.0f, 2.6f, GLOW, 0f, 6f, 0.9f, CYAN, 0, 0, true);
            MARKS.add(new Mark(RING, o, X, Z, 0.9f, 2.4f, clock, 9, 0.3f, 1f));
            SeiranFx.sound(level, o, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.6f, 0.6f + 0.05f * i);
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
        if (t == FALL) {
            // 0.106: the light left in it bursts and flings it away
            Vec3 p = chest.subtract(c.fwd.scale(0.5));
            SrPunchFx.outline(SeiranFx.hot(c.owner), c.origin.y);
            SrPunchFx.impact(p, 7.0, c.dir(0, 0.35, 1), 40, 0f);
            SrPunchFx.outline(false, -1e9);
            mark(BALL, p, 1.3, 2.0, 0, 8, r.nextFloat(), 1f);
            for (int i = 0; i < 3; i++) MARKS.add(new Mark(RING, p.add(c.fwd.scale(0.9 * i)), c.dir(1, 0, 0), UP, 0.6f, 2.8f - 0.6f * i, clock + 0.8f * i, 10, 0.3f * i, 1f));
            SrComboFx.blow(level, a, 1.5f, 0.7f, true);
            SeiranFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.8f, 1.2f);
            EffectsManager.shakeOnly(a.position(), 0.6f, 7);
        }
        if (t > LAND && t < LEN && v != null) DustFx.burst(level, v.position().add(0, 0.1, 0), c.dir(0.5 * r.nextGaussian(), 0.4, -0.6), SeiranFx.groundAt(level, v.position()), 6);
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

    /** The second part: a blow every 2 ticks without a rest, his own and the copies', and round them a storm of light that grows till the seal. */
    private static void blows(ClientLevel level, Run c, LivingEntity a, int t, RandomSource r) {
        // (what hung before the camera goes when the picture changes)
        if (t == 61 || t == 66 || t == 71 || t == 77 || t == 82 || t == 94 || t == 97 || t == 102 || t == 106) MARKS.removeIf(q -> q.kind == BEAM || q.kind != FIREWORK && hides(c, q.p, 1.4));
        if (t == FIRST) {
            mark(FIREWORK, c.at(0, 1.35, -0.7), 1.6, 2.3, 0, 6, 0.6f, 1f);
            SrComboFx.blow(level, a, 1.0f, 0.8f, true);
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.6f);
        }
        float storm = Mth.clamp((t - FIRST) / 30f, 0f, 1f);
        SrPunchFx.outline(SeiranFx.hot(c.owner), c.origin.y);
        for (int q = 0; q < KICKS.length; q++) if (t == KICKS[q] + 1) {
            // a kick among the punches, the copies' too: a stroke on out of the foot along the leg, the burst on it
            Vec3 knee = SeiranFx.limb(a, q == 0 ? 6 : 4, 1f), foot = foot(c, a, q != 0), way = knee == null ? c.fwd : foot.subtract(knee);
            way = way.lengthSqr() < 1e-4 ? c.fwd : way.normalize();
            for (int i = 5; i >= -1; i--) {
                Vec3 f = foot.add(i < 0 ? Vec3.ZERO : c.dir(HEX_X[i], 0, HEX_Z[i])), p = f.add(way.scale(0.9));
                if (hides(c, p, 1.0)) continue;
                SrPunchFx.thrust(f.subtract(way.scale(0.7)), f.add(way.scale(2.3)), i < 0 ? 1.5 : 1.2, 0f, 6f);
                SrPunchFx.impact(p, i < 0 ? 4.4 : 3.0, way, i < 0 ? 22 : 7, 0.3f);
                if (i < 0) land(level, a, p.add(way.scale(0.5)), way, 1.3, r, true);
            }
            SeiranFx.sound(level, foot, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
            SeiranFx.sound(level, foot, SoundEvents.WARDEN_SONIC_BOOM, 0.35f, 1.8f);
        }
        boolean kicking = false;
        for (int k : KICKS) kicking |= Math.abs(t - 1 - k) <= 1;
        if (!kicking && t <= PUNCH_END + 1 && (t - FIRST) % 2 == 1 || t == FIRST) {
            // (the fist is there a tick after its key) everything goes the way the arm goes: a stroke on out of the fist, what it lands on at its end
            int n = (t - FIRST + 1) / 2;
            boolean right = (t == FIRST ? 0 : (t - FIRST - 1) / 2) % 2 == 0;
            Vec3 f = fist(c, a, right, -1), way = driven(c, a, right), p = f.add(way.scale(1.3));
            double size = 1.15 + 0.5 * r.nextDouble();
            boolean hidden = hides(c, p, size);
            if (!hidden) {
                SrPunchFx.thrust(f.subtract(way.scale(0.55)), f.add(way.scale(1.9)), 1.0 + 0.3 * r.nextDouble(), 0f, 5f);
                SrPunchFx.impact(p, 2.6 + 0.9 * r.nextDouble(), way, 9, 0.4f);
                land(level, a, p.add(way.scale(0.3)), way, size * 0.8, r, true);
            } else {
                // (right between him and the camera: small, on the knuckles)
                SrPunchFx.impact(f.add(way.scale(0.15)), 0.9, way, 9, 0f);
                SrComboFx.blow(level, a, 0.45f, 1.0f + 0.25f * r.nextFloat(), true);
            }
            if (n % 2 == 0) SeiranFx.sound(level, f, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.8f + 0.4f * r.nextFloat());
            // the copies strike with him
            for (int k = 0; k < (storm < 0.4f ? 3 : 4); k++) {
                int i = (n + k * 2 + k / 3) % 6;
                Vec3 g = fist(c, a, right, i), q = g.add(way.scale(1.2));
                double big = 0.9 + 0.5 * r.nextDouble();
                if (hides(c, q, big)) continue;
                SrPunchFx.thrust(g.subtract(way.scale(0.5)), g.add(way.scale(1.7)), 0.95, 0f, 5f);
                SrPunchFx.impact(q, 2.4 + 0.8 * r.nextDouble(), way, 5, 0.4f);
                if (k < 2) land(level, a, q.add(way.scale(0.3)), way, big * 0.8, r, false);
            }
        }
        // ---- the storm: the blows landing everywhere round him, thrown outwards from him
        for (int k = 0; k < 2; k++) {
            Vec3 p = around(c, r, 2.6, 7), way = p.subtract(c.at(0, 1.2, 0)).normalize();
            double big = 0.9 + 1.0 * r.nextDouble();
            if (k > 0 && r.nextFloat() > storm || hides(c, p, big)) continue;
            if (r.nextInt(3) == 0) SrPunchFx.impact(p, 2.0 + 1.6 * r.nextDouble(), way, 6, 0f);
            else mark(BALL, p, big * 0.8, big, r.nextFloat(), 10, r.nextFloat(), 1f);
        }
        if (t % 3 == 0) mark(GLARE, around(c, r, 2, 5), 1.6, 3.0, 0, 6, r.nextFloat(), 0.9f);
        if (t % 4 == 0) {
            Vec3 p = around(c, r, 4, 7.5);
            if (!hides(c, p, 2)) mark(FIREWORK, p, 1.0, 1.6 + 1.2 * r.nextDouble(), 0, 12, r.nextFloat(), 0.85f);
        }
        if (t % 6 == 0) MARKS.add(new Mark(RING, c.at(0, 0.12, 0), X, Z, 1.2f, 7.5f, clock, 12, 0.5f * r.nextFloat(), 1f));
        if (t == 111) {
            // the axe kick comes down (its stroke follows the foot: follow)
            for (int i = 5; i >= -1; i--) {
                Vec3 f = foot(c, a, true).add(i < 0 ? Vec3.ZERO : c.dir(HEX_X[i], 0, HEX_Z[i]));
                if (!hides(c, f, 0.8)) SrPunchFx.impact(f, i < 0 ? 3.4 : 2.6, c.dir(0, 0.6, 1), i < 0 ? 18 : 6, 0f);
            }
            SeiranFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.5f);
        }
        SrPunchFx.outline(false, -1e9);
    }

    /** Somewhere round him, from 'near' to 'far' blocks off. */
    private static Vec3 around(Run c, RandomSource r, double near, double far) {
        double w = r.nextDouble() * Math.PI * 2, d = near + (far - near) * r.nextDouble();
        return c.at(Math.cos(w) * d, 0.4 + 3.0 * r.nextDouble(), Math.sin(w) * d);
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
        if (t == 14 || t == 19) land(level, a, fist(c, a, t == 14, -1).add(c.fwd.scale(1.1)), c.fwd, 0.9, r, true);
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
