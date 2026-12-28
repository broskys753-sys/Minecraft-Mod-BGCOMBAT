package dev.bgblades.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.combat.GojoPullSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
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
import java.util.function.BiConsumer;

import static dev.bgblades.combat.GojoPullSystem.BOOM;
import static dev.bgblades.combat.GojoPullSystem.BURST;
import static dev.bgblades.combat.GojoPullSystem.ELBOW;
import static dev.bgblades.combat.GojoPullSystem.ENTER;
import static dev.bgblades.combat.GojoPullSystem.FIST;
import static dev.bgblades.combat.GojoPullSystem.HOOK1;
import static dev.bgblades.combat.GojoPullSystem.HOOK2;
import static dev.bgblades.combat.GojoPullSystem.KNEEL;
import static dev.bgblades.combat.GojoPullSystem.LEN;
import static dev.bgblades.combat.GojoPullSystem.MISS_LEN;
import static dev.bgblades.combat.GojoPullSystem.PART4;
import static dev.bgblades.combat.GojoPullSystem.PART5;
import static dev.bgblades.combat.GojoPullSystem.PART6;
import static dev.bgblades.combat.GojoPullSystem.PULL;
import static dev.bgblades.combat.GojoPullSystem.PUNCH;
import static dev.bgblades.combat.GojoPullSystem.RETURN;
import static dev.bgblades.combat.GojoPullSystem.SLOW;
import static dev.bgblades.combat.GojoPullSystem.STOP;

/**
 * 0.88: Gojo's second ability on the client (GojoPullSystem). For the one who does it, a film with hard cuts: from his right
 * side (parts one to three), low behind his right shoulder (four), beside the target, which leaves the picture (five), from
 * his right side again, in slow motion, all behind them going black (six), the same closer (seven), then back to the view it
 * was taken from as at the end of the first ability. The rest see it all in the world. Positions are in the pair's frame: x =
 * his right, y = up, z = forward (from his feet).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GojoPullFx {
    private static final float[] WHITE = GojoFx.WHITE, SKY = GojoFx.SKY, PALE = GojoFx.PALE;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** The black: from when, till when it is whole. */
    private static final float DARK0 = SLOW + 2, DARK1 = PUNCH - 2;

    private static final class Run {
        final int owner, target;
        final Vec3 origin, fwd;
        final double d0;
        final float yaw0;
        final CameraType view;
        /** Where something on its way stopped it. */
        double far = 99;
        /** t = the tick of the move this client is at: by the clock of the film for him who does it (own), by that of the world for all others (GojoPullSystem.world). real = ticks since it began. */
        int t, real;
        final boolean own;
        /** 0.216: it ends in black lightning, not in the blue blast. */
        boolean black;
        /** Where the film last had the target: how far from him, how high (the server has it elsewhere by then). */
        double last, y;
        /** 0.218: how far beside the line the target was as it began (gone by the first hook); how it was turned; how much higher than he it is, for the camera (now, a tick ago). */
        Vec3 beside = Vec3.ZERO;
        double high, highO;
        float time(float partial) {
            return own ? t + partial : Mth.lerp(partial, GojoPullSystem.world(real), GojoPullSystem.world(real + 1));
        }

        Run(int owner, int target, Vec3 origin, Vec3 fwd, double d0, float yaw0, CameraType view) {
            this.owner = owner;
            this.target = target;
            this.origin = origin;
            this.fwd = fwd;
            this.d0 = d0;
            this.yaw0 = yaw0;
            this.view = view;
            own = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getId() == owner;
        }

        Vec3 dir(double x, double y, double z) {
            return new Vec3(-fwd.z * x + fwd.x * z, y, fwd.x * x + fwd.z * z);
        }

        double away(float t) {
            double d = !own && t >= PULL && t < PUNCH ? GojoPullSystem.drawn(t) : GojoPullSystem.plan(d0, t)[1];
            return t < BOOM ? GojoPullSystem.within(d, far, t) : Math.min(d, far);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private GojoPullFx() {}

    // ================================================================== who, where
    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    /** For the test run: {the way of the film x, z; how far away it should have the target now; its tick}; null = not running. */
    public static double[] line(int owner) {
        Run c = ALL.get(owner);
        return c == null || c.target < 0 ? null : new double[]{c.fwd.x, c.fwd.z, c.away(c.time(0)), c.t};
    }

    public static boolean playing(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run != null && run.target >= 0;
    }

    /** His own run while the camera is in the film. */
    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run run = mc.player == null ? null : ALL.get(mc.player.getId());
        return run != null && run.target >= 0 && CamLock.filming() ? run : null;
    }

    /** How fast the clip of one of the two goes on this client (w = the tick it is at): as it is for him who does it, by the clock of the world for all others. */
    public static float clipPace(Entity e, boolean red, float w) {
        if (red) return GojoRedFx.clipPace(e, w);
        for (Run c : ALL.values()) if (c.target >= 0 && (c.owner == e.getId() || c.target == e.getId())) return c.own ? 1f : GojoPullSystem.pace(w);
        return 1f;
    }

    // The cry of the target comes when the world has it struck, long before the film does: kept back for him, heard when the blow is seen.
    private static final java.util.List<net.minecraft.client.resources.sounds.SoundInstance> KEPT = new java.util.ArrayList<>();
    private static boolean telling;

    /** Is this from the server too soon for the film? */
    private static int early() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return -1;
        Run c = ALL.get(mc.player.getId());
        return c != null && c.target >= 0 && c.t >= PULL && c.t < FIST - 1 ? c.target : GojoRedFx.early(mc.player.getId());
    }

    @SubscribeEvent
    public static void onSound(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
        net.minecraft.client.resources.sounds.SoundInstance s = event.getSound();
        if (s == null || telling || ALL.isEmpty() && !GojoRedFx.running()) return;
        int id = early();
        Minecraft mc = Minecraft.getInstance();
        if (id < 0 || mc.level == null || !(mc.level.getEntity(id) instanceof LivingEntity v)) return;
        // (its own voice: from the very place it is at)
        if (v.position().distanceToSqr(s.getX(), s.getY(), s.getZ()) > 0.04 || s instanceof net.minecraft.client.resources.sounds.TickableSoundInstance) return;
        KEPT.add(s);
        event.setSound(null);
    }

    static void tell() {
        telling = true;
        for (var s : KEPT) Minecraft.getInstance().getSoundManager().play(s);
        telling = false;
        KEPT.clear();
    }

    static void start(ClientLevel level, int owner, int target, boolean black, float yaw) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Minecraft mc = Minecraft.getInstance();
        Entity v = target < 0 ? null : level.getEntity(target);
        Vec3 fwd = AkazaFx.fwd(a);
        double d0 = 1.2;
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            // (0.218: the server says which way: worked out here, from where this client has the two, it was another one whenever they were on the move)
            fwd = Vec3.directionFromRotation(0, yaw);
            d0 = Math.max(0, d.dot(fwd));
        }
        Run run = new Run(owner, target, a.position(), fwd, d0, a.getYRot(), CamLock.typeBefore(mc));
        run.black = black;
        if (v != null) {
            run.beside = v.position().subtract(a.position()).multiply(1, 0, 1).subtract(fwd.scale(d0));
            run.last = d0;
            run.y = v.getY();
        }
        ALL.put(owner, run);
        if (target >= 0 && a == mc.player) GojoRedFx.ready(); // (loaded now, not as the red variant begins)
        if (target >= 0 && a == mc.player && CombatConfig.get().cinematicCamera) CamLock.film(mc, partial -> camera(mc, run, a, partial), LEN + 2);
    }

    static void end(int owner) {
        if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.getId() == owner) tell();
        Run run = ALL.remove(owner);
        Minecraft mc = Minecraft.getInstance();
        if (run != null) over(mc, run);
    }

    /** Where the last one handed over stood (the server has already put him elsewhere). */
    static Vec3 stood;

    /** 0.136: the red variant goes on from here (GojoRedFx takes the camera). The view the film was taken from. */
    /** How many ticks before the cut of his film the red variant began for this client. */
    static int early;

    static CameraType handOver(int owner) {
        Run run = ALL.remove(owner);
        early = run == null || run.own ? 0 : Mth.clamp(dev.bgblades.combat.GojoRedSystem.CUT - run.real, 0, 24);
        stood = run == null ? null : run.origin.add(run.fwd.scale(GojoPullSystem.plan(run.d0, run.t)[0]));
        Minecraft mc = Minecraft.getInstance();
        if (run != null && mc.level != null && mc.level.getEntity(run.target) instanceof LivingEntity v) GuardFx.letGo(v);
        return run == null ? CamLock.typeBefore(mc) : run.view;
    }

    /** 0.136: is it the moment for the key of the third ability (between the fist and the blue blast)? */
    public static boolean canTurnRed(LivingEntity e) {
        Run run = ALL.get(e.getId());
        return run != null && run.target >= 0 && run.t >= PUNCH && run.t <= BOOM;
    }

    private static void over(Minecraft mc, Run run) {
        if (mc.level != null && run.target >= 0 && mc.level.getEntity(run.target) instanceof LivingEntity v) GuardFx.letGo(v);
        if (mc.player == null || mc.player.getId() != run.owner) return;
        mc.player.setMaxUpStep(0.6f);
        if (run.target >= 0) CamLock.stop(mc);
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (c.target >= 0 && level.getEntity(c.target) instanceof LivingEntity v && v.isAlive()) v.hurtTime = 0;
    }

    // ================================================================== the camera
    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static Vec3 clear(Minecraft mc, Vec3 from, Vec3 at) {
        if (mc.level == null || mc.player == null || at.distanceToSqr(from) < 0.01) return at;
        HitResult hit = mc.level.clip(new ClipContext(from, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return at;
        Vec3 d = at.subtract(from);
        double l = d.length(), k = hit.getLocation().subtract(from).length() - 0.2;
        return from.add(d.scale(Math.max(0.1, k / l)));
    }

    /** Where the camera stands and what it looks at, in the pair's frame. */
    private static Vec3[] shot(Run c, float t, double high) {
        Vec3 by = Vec3.ZERO;
        for (int b : new int[]{HOOK1, HOOK2}) if (t >= b && t < b + 7) by = jolt(t - b, 0.05);
        if (t >= ELBOW && t < ELBOW + 8) by = jolt(t - ELBOW, 0.08);
        if (t >= BURST && t < BURST + 8) by = jolt(t - BURST, 0.035);
        if (t >= FIST && t < FIST + 9) by = jolt(t - FIST, 0.07);
        if (t >= BOOM && t < BOOM + 10) by = jolt(t - BOOM, 0.10);
        Vec3 at, look;
        if (t < PART4) {
            // from his right, square to the two of them, whole (as part one of the first ability); as the target slides off it draws back with it
            double d = c.away(t), z = 0.5 * d;
            // (0.218: sent up or down a slope: in the middle between the two of them, further off)
            at = new Vec3(Math.max(3.5 + 0.55 * mix(HOOK1, 26, t), (0.5 * d + 1.05) / 0.9) + 0.6 * Math.abs(high), 1.25 + high / 2, z);
            look = new Vec3(0, 1.0 + high / 2, z);
        } else if (t < PART5) {
            // low behind him on his right, up at the right shoulder; a slow push
            double u = (t - PART4) / (PART5 - PART4);
            at = new Vec3(2.86 - 0.12 * u, 0.38, -1.80 + 0.08 * u);
            look = new Vec3(0.02, 0.95, -0.20);
        } else if (t < PART6) {
            // beside the target, on its left (0.89), square to it: it is in the middle, whole; the camera does not go after it
            double z = c.far >= GojoPullSystem.AWAY ? GojoPullSystem.AWAY + 0.05 : c.far;
            // (0.218: as high as it is itself)
            at = new Vec3(3.15, 1.08 + high, z);
            look = new Vec3(0, 0.99 + high, z);
        } else if (t < PUNCH) {
            at = new Vec3(4.05, 1.25, 0.65);
            look = new Vec3(0, 1.0, 0.65);
        } else {
            at = new Vec3(2.95, 1.18, 0.86);
            look = new Vec3(0, 0.98, 0.86);
        }
        return new Vec3[]{at.add(by), look.add(by)};
    }

    private static Vec3 jolt(float q, double k) {
        double e = k * Math.exp(-0.55 * q);
        return new Vec3(e * 0.4 * Math.sin(q * 7.7), e * Math.sin(q * 5.3 + 1), e * Math.sin(q * 6.1 + 2));
    }

    /** The film, every frame: in from his own view, the shots, and back to that view (as in GojoComboFx.camera). */
    private static Vec3[] camera(Minecraft mc, Run run, LivingEntity a, float partial) {
        float t = run.t + partial;
        Vec3 feet = a.getPosition(partial), eye = a.getEyePosition(partial);
        float in = mix(0, 4.5f, t), out = Mth.clamp((t - RETURN) / (LEN - 1 - RETURN), 0f, 1f);
        double high = Mth.lerp(partial, run.highO, run.high);
        Vec3[] s = shot(run, Math.min(t, RETURN), high);
        Vec3 at = feet.add(run.dir(s[0].x, s[0].y, s[0].z)), look = feet.add(run.dir(s[1].x, s[1].y, s[1].z));
        float own = in < 1f ? 1f - in : out;
        if (own <= 0f) {
            at = clear(mc, t >= PART4 && t < PART5 ? feet.add(run.dir(0.2, 1.2, 0)) : t < PART6 && t >= PART5 ? feet.add(run.dir(0, 1.2 + high, Math.min(GojoPullSystem.AWAY, run.far))) : feet.add(run.dir(0, 1.3, 0.3)), at);
            return new Vec3[]{at, look};
        }
        Vec3 d = look.subtract(at).normalize();
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), pitch = (float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        double r = eye.subtract(at).dot(d);
        Vec3 left = at.subtract(eye.subtract(d.scale(r)));
        float[] home = CamLock.home(mc, run.view, partial);
        float y = yaw + Mth.wrapDegrees(home[0] - yaw) * own, p = Mth.lerp(own, pitch, home[1]);
        Vec3 way = Vec3.directionFromRotation(p, y);
        Vec3 pos = eye.subtract(way.scale(Mth.lerp(own, r, home[2]))).add(left.scale(1 - own));
        pos = clear(mc, eye, pos);
        return new Vec3[]{pos, pos.add(way.scale(4))};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run run = filming();
        if (run == null || !event.usedConfiguredFov()) return;
        float t = (float) (run.t + event.getPartialTick());
        double fov = t < PART4 ? 54 : t < PART5 ? 44 : t < PART6 ? 47 : t < PUNCH ? 54 : 52;
        if (t >= PART5 && t < PUNCH) {
            // (on a wider screen no more is seen at the sides: the target leaves and enters the picture on time)
            com.mojang.blaze3d.platform.Window w = Minecraft.getInstance().getWindow();
            double wide = w.getWidth() / (double) Math.max(1, w.getHeight()) / (16 / 9.0);
            if (wide > 1) fov = Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(fov / 2)) / wide));
        }
        float own = Math.max(1 - mix(0, 4.5f, t), Mth.clamp((t - RETURN) / (LEN - 1 - RETURN), 0f, 1f));
        event.setFOV(Mth.lerp(own, fov, event.getFOV()));
    }

    /** Nobody else is in the picture; and he is not either, when the camera is in his own eyes. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        Run run = filming();
        if (run == null) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = event.getEntity();
        if (e == mc.player) {
            if (run.view.isFirstPerson() && mc.gameRenderer.getMainCamera().getPosition().distanceTo(e.getEyePosition(event.getPartialTick())) < 0.8) event.setCanceled(true);
        } else if (e.getId() != run.target && run.t >= PART4 && run.t < RETURN) event.setCanceled(true);
    }

    // ================================================================== the black behind them
    private static float black(float t) {
        return t >= PUNCH ? 0f : Mth.clamp((t - DARK0) / (DARK1 - DARK0), 0f, 1f);
    }

    /** The player's own choice of clouds while there are none. */
    private static net.minecraft.client.CloudStatus clouds;

    /** The clouds are drawn after everybody, so the black cannot lie over them: there are none in the whole of part six (it begins and ends with a cut). */
    private static void clouds(Minecraft mc) {
        Run run = filming();
        boolean none = run != null && run.t >= PART6 - 1 && run.t < PUNCH - 1;
        if (none && clouds == null) {
            clouds = mc.options.cloudStatus().get();
            mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        } else if (!none && clouds != null) {
            mc.options.cloudStatus().set(clouds);
            clouds = null;
        }
    }

    /** Is there any of it? */
    private static boolean dark() {
        Run run = filming();
        return run != null && run.t >= DARK0 - 1 && run.t < PUNCH;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        // over the ground and the sky, under everybody
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS && dark()) sheet(event, 10);
    }

    private static void sheet(RenderLevelStageEvent event, float away) {
        float a = black(filming().t + event.getPartialTick());
        if (a <= 0.002f) return;
        Matrix4f m = event.getPoseStack().last().pose();
        Vector3f look = event.getCamera().getLookVector(), up = event.getCamera().getUpVector(), left = event.getCamera().getLeftVector();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int[] q : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            Vector3f p = new Vector3f(look).mul(away).add(new Vector3f(left).mul(q[0] * away * 4)).add(new Vector3f(up).mul(q[1] * away * 4));
            b.vertex(m, p.x, p.y, p.z).color(0f, 0f, 0f, a).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // ================================================================== the fire round his right hand
    private static float fire(float t) {
        return t < BURST || t >= BOOM ? 0f : Math.min(1f, 0.55f + (t - BURST) / 5f);
    }

    static boolean lit() {
        for (Run c : ALL.values()) if (c.target >= 0 && fire(c.t + 1) > 0) return true;
        return false;
    }

    /** Smaller while the camera is right by it. */
    static float size() {
        Run run = filming();
        return run != null && run.t >= PART4 && run.t < PART5 ? 0.62f : 1f;
    }

    static void fists(float partial, BiConsumer<LivingEntity, Float> each) {
        Minecraft mc = Minecraft.getInstance();
        for (Run c : ALL.values()) {
            float g = c.target < 0 ? 0 : fire(c.time(partial));
            if (g > 0 && mc.level != null && mc.level.getEntity(c.owner) instanceof LivingEntity a) each.accept(a, g);
        }
    }

    // ================================================================== the ticks
    /** How fast time goes for the effects. */
    private static float pace() {
        Run run = filming();
        if (run == null) return GojoRedFx.pace();
        return run.t >= SLOW && run.t < PUNCH ? 0.28f : run.t > FIST && run.t < BOOM ? 0.22f : 1f;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            clouds(mc);
            return;
        }
        Iterator<Run> it = ALL.values().iterator();
        while (it.hasNext()) {
            Run run = it.next();
            boolean miss = run.target < 0;
            float was = run.time(0);
            int from = run.t, t = ++run.real;
            if (!(mc.level.getEntity(run.owner) instanceof LivingEntity a) || !a.isAlive() || run.real > (miss ? MISS_LEN : LEN) + 4) {
                it.remove();
                over(mc, run);
                continue;
            }
            LivingEntity v = !miss && mc.level.getEntity(run.target) instanceof LivingEntity le ? le : null;
            if (!run.own && !miss) t = (int) (GojoPullSystem.world(t) + 0.05f);
            run.t = t;
            if (!miss) place(mc, run, a, v, t, was);
            if (v != null) GuardFx.pull(v, t >= PART5 + 1 && t < BOOM, t == PART5 + 2);
            // (in the world's clock several ticks of it may go by at once)
            for (int k = from + 1; k <= t; k++) {
                run.t = k;
                play(mc.level, run, a, v, k, miss);
            }
            run.t = t;
            if (run.own && t == FIST) tell();
        }
        clouds(mc);
        GojoFx.pace(pace());
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t, float before) {
        double along = a.position().subtract(c.origin).dot(c.fwd);
        if (a == mc.player) {
            a.setMaxUpStep(1.05f);
            double step = Mth.clamp(GojoPullSystem.plan(c.d0, t + 1)[0] - along, -0.5, 1.2);
            Vec3 d = c.fwd.scale(step);
            a.setDeltaMovement(d.x, Math.min(0, a.getDeltaMovement().y), d.z);
            // the way he looked before it began, by the time the camera is back
            if (t >= RETURN) {
                float to = (float) (Mth.atan2(c.fwd.z, c.fwd.x) * Mth.RAD_TO_DEG) - 90f;
                AkazaFx.lockYaw = to + Mth.wrapDegrees(c.yaw0 - to) * Mth.clamp((t - RETURN) / (float) (LEN - 2 - RETURN), 0f, 1f);
            }
            if (mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(
                    a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (v == null || v == mc.player || !v.isAlive() || t > KNEEL) return;
        v.hurtTime = 0;
        float w = c.time(0);
        if (GojoPullSystem.passed(before, w, ELBOW) || GojoPullSystem.passed(before, w, BOOM)) c.far = 99;
        turn(c, v, t);
        // (0.218: from the beginning: before, till PULL, the server and this client each drew it their own way)
        if (c.own) {
            film(mc, c, a, v, t);
            c.highO = c.high;
            if (t < PULL) c.high = Mth.lerp(0.35, c.high, c.y - a.getY());
            return;
        }
        double was = v.position().subtract(a.position()).dot(c.fwd), now = c.away(w);
        c.last = now;
        c.y = v.getY();
        // sent off, something in its way: it stays before it
        if (w > ELBOW && w < PULL || w > BOOM)
            for (double x = was + 0.25; x < now; x += 0.25) if (!passes(mc, c, a, v, x)) {
                c.far = now = Math.max(was, x - 0.25);
                break;
            }
        Vec3 to = a.position().add(c.dir(0, 0, now)).add(c.beside.scale(1 - mix(0, HOOK1 - 1, t)));
        Vec3 by = new Vec3(to.x - v.getX(), 0, to.z - v.getZ());
        if (by.horizontalDistanceSqr() < 9 && mc.level.noCollision(v, v.getBoundingBox().move(by).deflate(1e-3))) v.setPos(to.x, v.getY(), to.z);
    }

    /** 0.218: turned to him along the line, body and head, whatever it did before and wherever it is moved (the game turns a body the way it goes). */
    private static void turn(Run c, LivingEntity v, int t) {
        float to = (float) (Mth.atan2(-c.fwd.z, -c.fwd.x) * Mth.RAD_TO_DEG) - 90f, k = t >= 4 ? 1f : 1f / (5 - t);
        float body = v.yBodyRotO + Mth.wrapDegrees(to - v.yBodyRotO) * k, head = v.yHeadRotO + Mth.wrapDegrees(to - v.yHeadRotO) * k;
        v.setYRot(body);
        v.setYBodyRot(body);
        v.setYHeadRot(head);
        v.lerpHeadTo(head, 1);
        if (t > 4) v.yRotO = v.yBodyRotO = v.yHeadRotO = body;
    }

    /** The target where the film has it, whatever the server says. */
    private static void film(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        double now = c.away(t);
        if (t > BOOM || t > ELBOW && t < PULL) for (double x = c.last + 0.25; x < now; x += 0.25) {
            Vec3 p = a.position().add(c.dir(0, 0, x));
            if (Double.isNaN(ground(mc, v, p, c.y))) {
                c.far = now = Math.max(c.last, x - 0.25);
                break;
            }
        }
        Vec3 to = a.position().add(c.dir(0, 0, now)).add(c.beside.scale(1 - mix(0, HOOK1 - 1, t)));
        double y = ground(mc, v, to, c.y);
        if (!Double.isNaN(y)) c.y = y;
        c.last = now;
        hold(v, new Vec3(to.x, c.y + GojoPullSystem.plan(c.d0, t)[2], to.z));
    }

    /** Put there, and what the server has said of its place forgotten. */
    static void hold(LivingEntity v, Vec3 at) {
        v.setPos(at.x, at.y, at.z);
        v.lerpTo(at.x, at.y, at.z, v.getYRot(), v.getXRot(), 1, false);
    }

    /** The ground at p, looked for from the height y: a step up, or down with the slope; NaN = no room there. */
    static double ground(Minecraft mc, LivingEntity v, Vec3 p, double y) {
        net.minecraft.world.phys.AABB box = v.getBoundingBox().move(p.x - v.getX(), -v.getY(), p.z - v.getZ()).deflate(1e-3);
        for (double up = 0; up <= 1.01; up += 0.125) if (mc.level.noCollision(v, box.move(0, y + up, 0))) {
            double at = y + up;
            if (up == 0) for (int i = 0; i < 6 && mc.level.noCollision(v, box.move(0, at - 0.125, 0)); i++) at -= 0.125;
            return at;
        }
        return Double.NaN;
    }

    private static boolean passes(Minecraft mc, Run c, LivingEntity a, LivingEntity v, double x) {
        Vec3 to = a.position().add(c.dir(0, 0, x));
        for (double up = 0; up <= 1.01; up += 0.5) if (mc.level.noCollision(v, v.getBoundingBox().move(to.x - v.getX(), up, to.z - v.getZ()).deflate(1e-3))) return true;
        return false;
    }

    private static Vec3 at(Run c, LivingEntity a, double x, double y, double z) {
        return a.position().add(c.dir(x, y, z));
    }

    // ================================================================== what is seen
    private static void play(ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t, boolean miss) {
        RandomSource r = level.random;
        double d = miss ? 1.2 : c.away(t);
        boolean own = filming() == c;
        if (t == 1) {
            GojoFx.ring(a.position().add(0, 0.07, 0), UP, 0.5f, 2.2f, 0, 7, 0.55f, WHITE);
            GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.75f);
        }
        for (int b : new int[]{HOOK1, HOOK2}) {
            double s = b == HOOK1 ? 1 : -1;
            if (t == b - 1) {
                // the fist's way round, from outside to in
                GojoFx.sweep(at(c, a, 0, 1.36, 0.1), c.dir(s, 0, 0), c.fwd, UP, 0.92f, 1.08f, -0.35f, 2.1f, 0.32f, 0, 1.4f, 5, 0.85f);
                GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, b == HOOK1 ? 1.25f : 1.4f);
            }
            if (t == b && !miss) {
                Vec3 p = at(c, a, 0.16 * s, 1.52, d - 0.24);
                GojoFx.punch(level, a, p, c.dir(-0.9 * s, 0.05, 0.35).normalize(), 0.95f);
                GojoFx.stones(level, a.position(), 6, 0.1);
            }
        }
        if (miss) return;
        if (t == 15 || t == 19) GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_WEAK, 0.7f, t == 15 ? 0.8f : 1.3f);
        if (t == 17) for (int i = 0; i < 6; i++) {
            // the foot turning on the ground
            double g = i * Math.PI / 3;
            GojoFx.puff(r, a.position().add(Math.cos(g) * 0.3, 0.07, Math.sin(g) * 0.3), new Vec3(-Math.sin(g) * 0.05, 0.008, Math.cos(g) * 0.05), 0.4f, 8, 0.4f);
        }
        if (t == ELBOW - 1) GojoFx.sweep(at(c, a, 0, 1.42, 0.1), c.dir(0.95, 0, -0.1), c.fwd, UP, 0.62f, 0.86f, 0f, 1.75f, 0.30f, 0, 1.3f, 4.5f, 0.8f);
        if (t == ELBOW) {
            Vec3 p = at(c, a, 0, 1.52, d - 0.22);
            GojoFx.punch(level, a, p, c.fwd, 1.45f);
            GojoFx.ring(at(c, a, 0, 1.5, d + 0.5), c.fwd, 0.5f, 3.8f, 0.5f, 9, 0.85f, WHITE);
            for (int i = 0; i < 12; i++) {
                Vec3 o = c.dir(r.nextGaussian() * 0.3, r.nextGaussian() * 0.3, 1);
                GojoFx.dart(p.add(o.scale(0.5)), o, GojoFx.STREAK, 0.6f, 2.0f, 0.05f, 0.2f, 6, 0.85f).vel = o.scale(0.12);
            }
            GojoFx.stones(level, a.position(), 16, 0.18);
            EffectsManager.shakeOnly(p, 0.8f, 8);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.35f);
            GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 0.6f);
        }
        if (v != null && (t > ELBOW + 1 && t < STOP || t > BOOM + 1 && t < KNEEL - 3)) skid(level, c.fwd, v, t < STOP ? 1 - (t - ELBOW) / (float) (STOP - ELBOW) : 1 - (t - BOOM) / (float) (KNEEL - 2 - BOOM), t, r);
        if (v != null && (t == 42 || t == KNEEL)) {
            // the knee comes down
            for (int i = 0; i < 8; i++) {
                double g = i * Math.PI / 4;
                GojoFx.puff(r, v.position().add(Math.cos(g) * 0.3, 0.07, Math.sin(g) * 0.3), new Vec3(Math.cos(g) * 0.04, 0.01, Math.sin(g) * 0.04), 0.45f, 10, 0.45f);
            }
            GojoFx.sound(level, v.position(), SoundEvents.PLAYER_SMALL_FALL, 0.9f, 0.7f);
        }
        Vec3 fist = AkazaFx.limb(a, 1, 1f);
        if (fist == null) fist = at(c, a, 0.4, 0.8, -0.6);
        if (t == PART4 + 1) GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 0.6f);
        if (t == BURST) {
            // a small burst of light blue: the hand is lit
            blast(level, fist, UP, 0.40f, r);
            GojoFx.stones(level, a.position(), 10, 0.12);
            GojoFx.sound(level, fist, SoundEvents.FIRECHARGE_USE, 0.7f, 1.4f);
            GojoFx.sound(level, fist, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 1.2f);
            GojoFx.sound(level, fist, SoundEvents.GENERIC_EXPLODE, 0.3f, 1.9f);
        }
        if (t > BURST && t < BOOM) {
            boolean slow = t >= SLOW && own;
            if (!slow || t % 3 == 0) {
                Vec3 o = GojoFx.sph(r, 1).normalize();
                GojoFlame.lick(fist.add(o.scale(0.18)).add(0, 0.14, 0), o.scale(0.02).add(0, 0.05 + 0.03 * r.nextDouble(), 0), 0.16f + 0.16f * r.nextFloat(), r.nextFloat(), 5 + r.nextInt(4));
            }
            if (t % (slow ? 9 : 3) == 0) {
                GojoFx.Piece s = GojoFx.add(fist.add(GojoFx.sph(r, 0.5)), GojoFx.BIT, 0.05f, 0.02f, 0, 9, 0.9f, SKY);
                s.vel = GojoFx.sph(r, 0.05).add(0, 0.05, 0);
            }
            if (t % 16 == 0 && t < ENTER) GojoFx.sound(level, fist, SoundEvents.FIRE_AMBIENT, 0.8f, 1.5f);
            if (t % 14 == 0 && t < PART6) GojoFx.sound(level, fist, SoundEvents.ELYTRA_FLYING, 0.10f, 1.9f);
        }
        if (v != null && t == PART5 + 2) {
            GojoFx.add(v.position().add(0, 0.8, 0), GojoFx.GLOW, 1.4f, 2.8f, 0, 8, 0.5f, SKY).light = true;
            GojoFx.sound(level, v.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.7f);
            GojoFx.sound(level, v.position(), SoundEvents.BEACON_ACTIVATE, 0.5f, 1.8f);
        }
        if (v != null && t >= PULL && t < SLOW) {
            // drawn along: the dust it leaves, the air going past it
            Vec3 p = v.position();
            float k = Math.min(1f, (t - PULL) / 8f);
            if (t == PULL + 1) GojoFx.ring(p.add(0, 0.07, 0), UP, 0.4f, 2.4f, 0, 9, 0.6f, PALE);
            GojoFx.puff(r, p.add(c.dir(r.nextGaussian() * 0.15, 0.08, 0.35)), c.dir(0, 0.012, 0.02), 0.45f + 0.3f * k, 9, 0.4f);
            for (int i = 0; i < 1 + 2 * k; i++) {
                Vec3 q = p.add(c.dir(r.nextGaussian() * 0.45, 0.25 + r.nextDouble() * 1.2, 0.5 + r.nextDouble() * 0.6));
                GojoFx.dart(q, c.fwd.scale(-1), GojoFx.STREAK, 0.3f, 0.7f + 0.9f * k, 0.05f, 0, 5, 0.65f).vel = c.fwd.scale(-0.10 * k);
            }
            if (t == PULL) GojoFx.sound(level, p, SoundEvents.TRIDENT_RIPTIDE_1, 0.6f, 0.8f);
        }
        if (t == SLOW && own) {
            // time slows down
            GojoFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.7f, 0.5f);
            GojoFx.sound(level, a.position(), SoundEvents.BEACON_DEACTIVATE, 0.8f, 0.5f);
        }
        if (own && t > SLOW && t < PUNCH - 4 && (t - SLOW) % 14 == 6) GojoFx.sound(level, a.position(), SoundEvents.WARDEN_HEARTBEAT, 1.0f, 0.65f);
        if (v != null && t >= SLOW && t < PUNCH && t % 5 == 0) {
            Vec3 q = v.position().add(c.dir(r.nextGaussian() * 0.4, 0.3 + r.nextDouble() * 1.0, 0.6 + r.nextDouble() * 0.5));
            GojoFx.dart(q, c.fwd.scale(-1), GojoFx.STREAK, 0.5f, 1.1f, 0.04f, 0, 6, 0.5f).vel = c.fwd.scale(-0.05);
        }
        if (t == PUNCH + 1) {
            GojoFx.sweep(at(c, a, 0.1, 1.1, 0.2), c.dir(0.5, 0.1, -0.85), c.fwd, UP, 0.75f, 1.0f, 0f, 2.4f, 0.34f, 0, 1.4f, 5, 0.9f);
            GojoFx.sound(level, a.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
        }
        if (t == FIST) {
            Vec3 p = at(c, a, 0, 1.02, d - 0.2);
            GojoFx.punch(level, a, p, c.fwd, 1.1f);
            GojoFx.stones(level, a.position(), 14, 0.16);
            EffectsManager.shakeOnly(p, 0.6f, 8);
            GojoFx.sound(level, p, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.5f);
            GojoFx.sound(level, p, SoundEvents.ANVIL_LAND, 0.25f, 0.6f);
        }
        if (t > FIST + 1 && t < BOOM && t % 2 == 0) {
            // it gathers in the fist
            Vec3 p = at(c, a, 0, 1.02, d - 0.25), o = GojoFx.sph(r, 1).normalize();
            GojoFx.dart(p.add(o.scale(0.9)), o, GojoFx.SHARD, 0.3f, 0.12f, 0.18f, 0, 2.2f, 0.9f).vel = o.scale(-0.28);
        }
        // (his sound begins with a tenth of a second of nothing)
        if (t == BOOM - 2 && c.black) SrFilmSound.alone(dev.bgblades.registry.ModSounds.GOJO_BLACK_FLASH.get(), c.owner, c.target);
        if (t == BOOM && c.black) {
            GojoFlame.putOut(fist, 2);
            BlackFlashFx.add(fist, a.getY(), r.nextLong());
            GojoFx.stones(level, a.position(), 34, 0.26);
            Distortion.add(fist, c.fwd, 0.8f, 6f, GojoFx.real(), 11, 1f);
            EffectsManager.shakeOnly(fist, 1.2f, 11);
        }
        if (t == BOOM && !c.black) {
            Vec3 p = at(c, a, 0, 1.02, 1.25);
            blast(level, p, c.fwd, 1.45f, r);
            GojoFx.ring(at(c, a, 0, 1.05, 1.9), c.fwd, 0.8f, 5.4f, 0.8f, 11, 0.9f, SKY);
            GojoFx.ring(a.position().add(0, 0.08, 0), UP, 0.8f, 6.0f, 0, 11, 0.7f, PALE);
            for (int i = 0; i < 24; i++) {
                Vec3 o = c.dir(r.nextGaussian() * 0.35, r.nextGaussian() * 0.35, 1).normalize();
                GojoFx.Piece s = GojoFx.dart(p.add(o.scale(0.6)), o, GojoFx.STREAK, 0.8f, 3.0f, 0.06f, 0.2f * r.nextFloat(), 8, 0.9f);
                s.vel = o.scale(0.22);
                if (i % 3 != 0) s.col = SKY;
            }
            GojoFx.stones(level, a.position(), 34, 0.26);
            Distortion.add(p, c.fwd, 0.8f, 6f, GojoFx.real(), 11, 1f);
            EffectsManager.shakeOnly(p, 1.2f, 11);
            GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 1.1f, 1.0f);
            GojoFx.sound(level, p, SoundEvents.FIRECHARGE_USE, 1.0f, 0.7f);
            GojoFx.sound(level, p, SoundEvents.TRIDENT_THUNDER, 0.35f, 1.7f);
        }
        if (t > BOOM && t < BOOM + 9 && v != null && !c.black) {
            // blue fire torn off along with it
            for (int i = 0; i < 2; i++) {
                Vec3 q = v.position().add(c.dir(r.nextGaussian() * 0.3, 0.6 + r.nextDouble() * 0.7, -0.35));
                GojoFlame.lick(q, c.dir(0, 0.03, 0.05), 0.24f + 0.22f * r.nextFloat(), r.nextFloat(), 6 + r.nextInt(4));
            }
        }
    }

    /** A burst of light-blue fire, its shock wave across 'way'. */
    private static void blast(ClientLevel level, Vec3 p, Vec3 way, float k, RandomSource r) {
        GojoFx.add(p, GojoFx.GLOW, 1.8f * k, 4.6f * k, 0, 8, 0.9f, SKY).light = true;
        GojoFx.add(p, GojoFx.GLOW, 1.0f * k, 2.4f * k, 0, 5, 0.9f, PALE).light = true;
        GojoFx.add(p, GojoFx.STAR, 1.0f * k, 2.4f * k, 0, 5, 1f, PALE);
        GojoFx.add(p, GojoFx.STAR, 0.8f * k, 3.4f * k, 0.6f, 7, 0.85f, SKY);
        GojoFx.ring(p, way, 0.4f * k, 3.2f * k, 0.2f, 8, 0.95f, SKY);
        GojoFx.ring(p, way, 0.3f * k, 2.2f * k, 1.0f, 8, 0.7f, WHITE);
        Distortion.add(p, way, 0.4f * k, 3.2f * k, GojoFx.real(), 8, 0.8f);
        for (int i = 0; i < 22; i++) {
            Vec3 o = GojoFx.sph(r, 1).normalize();
            double s = (0.06 + 0.13 * r.nextDouble()) * k;
            GojoFlame.lick(p.add(o.scale(0.22 * k)), o.scale(s).add(0, 0.02, 0), (0.26f + 0.30f * r.nextFloat()) * k, r.nextFloat(), 6 + r.nextInt(6));
        }
        for (int i = 0; i < 14; i++) {
            Vec3 o = GojoFx.sph(r, 1).normalize();
            GojoFx.Piece s = GojoFx.dart(p.add(o.scale(0.35 * k)), o, GojoFx.SHARD, 0.4f * k, (0.7f + 0.6f * r.nextFloat()) * k, 0.30f, 0.3f, 6, 0.95f);
            s.vel = o.scale(0.16 * k);
            s.col = i % 2 == 0 ? SKY : PALE;
        }
        for (int i = 0; i < 16; i++) {
            GojoFx.Piece s = GojoFx.add(p, GojoFx.BIT, 0.08f * k + 0.02f, 0.02f, 0, 10 + r.nextInt(8), 1f, SKY);
            s.vel = GojoFx.sph(r, 0.4 * k);
            s.fall = 0.004f;
            s.hold = 0.6f;
        }
    }

    /** Skidding on its feet: the ground torn up on the outer side of each of them. */
    static void skid(ClientLevel level, Vec3 fwd, LivingEntity v, float k, int t, RandomSource r) {
        BlockState under = AkazaFx.groundAt(level, v.position());
        for (int s = -1; s <= 1; s += 2) {
            // (it faces him: its right foot is on his left)
            Vec3 foot = AkazaFx.limb(v, s < 0 ? 5 : 7, 1f), out = new Vec3(-fwd.z * s, 0, fwd.x * s);
            if (foot == null || foot.distanceToSqr(v.position()) > 2) foot = v.position().add(out.scale(0.3));
            Vec3 p = new Vec3(foot.x, v.getY() + 0.08, foot.z).add(out.scale(0.16));
            if (!under.isAir()) for (int i = 0; i < 3 + 7 * k; i++)
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), p.x + r.nextGaussian() * 0.05, p.y, p.z + r.nextGaussian() * 0.05,
                        out.x * (0.10 + 0.16 * r.nextDouble()) * 2 + fwd.x * 0.15 * k, 0.12 + 0.28 * r.nextDouble() * (0.4 + k), out.z * (0.10 + 0.16 * r.nextDouble()) * 2 + fwd.z * 0.15 * k);
            GojoFx.puff(r, p, out.scale(0.05 + 0.03 * k).add(0, 0.015, 0), 0.35f + 0.35f * k, 9, 0.45f);
            if (t % 2 == 0) GojoFx.crumbs(r, p, out.add(0, 0.9, 0).normalize(), 2, 0.12 + 0.08 * k, 0.05f);
        }
        if (t % 2 == 0) GojoFx.sound(level, v.position(), under.isAir() ? SoundEvents.GRAVEL_HIT : under.getSoundType().getBreakSound(), 0.5f * k + 0.15f, 0.8f + 0.3f * r.nextFloat());
    }

    /** No HUD in the film; back as the camera leaves. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Run run = filming();
        if (run != null && run.t + event.getPartialTick() < RETURN + 8) event.setCanceled(true);
    }
}
