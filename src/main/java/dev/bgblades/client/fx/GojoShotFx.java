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
import dev.bgblades.client.CamLock;
import dev.bgblades.client.ShoulderCam;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.GojoShotSystem;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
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
import java.util.Random;

import static dev.bgblades.combat.GojoShotSystem.AIM;
import static dev.bgblades.combat.GojoShotSystem.DARK;
import static dev.bgblades.combat.GojoShotSystem.FRAME;
import static dev.bgblades.combat.GojoShotSystem.FULL;
import static dev.bgblades.combat.GojoShotSystem.SPHERE;
import static dev.bgblades.combat.GojoShotSystem.DRAW;
import static dev.bgblades.combat.GojoShotSystem.READY;
import static dev.bgblades.combat.GojoShotSystem.SPARE;

/**
 * 0.126: Gojo's third ability on the client (GojoShotSystem), all that is in the user's picture: the sphere of dark red glass off the
 * fingers of his outstretched right hand; long strokes of light swinging past it; strands
 * of paler glass running down from the hand to the ground, knotted and branching; amber sparks at the fingers; smoke at his
 * feet; the red light along the edges of his clothes (GuardFx.redden); the dark red behind it all. Every one of them comes, goes
 * and comes again, another each time, as long as the key is down. The shot: the red behind everybody rushes out of the point
 * he aims at (only for him), the white hot line of its way, the burst.
 * 0.162: all this, held as long as the key, is the one of the ultimate; it makes the view tremble. The other is a fifth smaller.
 * The way may be bent (GojoShotSystem.steer): the points the server sends, joined by a smooth line.
 * Nothing here is a stored picture: shapes from the clock of the frame, colours from the shader gojo_red.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GojoShotFx {
    static final int ORB = 0, STROKE = 1, GLASS = 2, PALE = 3, LIGHT = 4, AMBER = 5, SMOKE = 6, BEHIND = 7, BURST = 8, WAY = 9, FLECKS = 10, TWIN = 11, BLOT = 12, BLADE = 13, SOLID = 14;
    private static final float[] RED = {1f, 0.10f, 0.08f}, GOLD = {1f, 0.62f, 0.18f};
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** From the elbow to the end of the hand; between the hand and the sphere; how big the sphere is across (seen from behind a little less than his palm, which is nearer). */
    private static final double FOREARM = 0.35, GAP = 0.05, BALL = 0.31;
    /** How much of its card the sphere takes, the rest is its glow (the same 0.34 in gojo_red: ball, since 0.160 the sphere of the user's "Red.mp4"). */
    private static final double SHELL = 0.34;
    /** How long the red behind everybody lasts, the way it has flown, the burst. */
    static final float RUSH = 20, TRACE = 9, BLAST = 11;
    /** 0.162: the sphere without the ultimate, against the one of the ultimate; the burst of that one, against the other. */
    private static final double SMALL = 0.8, GREAT = 1.7;
    /** 0.167 (the user's wish): the sphere of the one without the ultimate, a little smaller than it was (SMALL: still what the film of the ultimate starts from). */
    private static final double NORMAL = 0.7;
    /** While the one of the ultimate is held whole: the view of him and of whoever is this near to him trembles, by about so many degrees. */
    private static final double QUAKE = 3;
    private static final float TREMBLE = 0.58f;
    /** 0.163: the strokes that swing round the one of the ultimate: how many, how fast (0.219: the other one has none, nor strands or threads; as it was: git tag c-gojo-filamenti). */
    private static final int STROKES = 16;
    private static final float FAST = 1.8f;
    /** 0.214 (the user's wish: "a little slower"): the pace of all that moves round the sphere of the ultimate: strokes, threads, strands, smoke. The sphere itself turns as before. */
    private static final float CALM = 0.72f;
    /** The film of the one of the ultimate: how high the middle of the picture is over the ground, how far off the camera stands, how wide it sees. */
    private static final double MIDDLE = 1.44, AWAY = 2.0, FOV = 38;
    /** 0.168: how much nearer the camera creeps all through the film: never quite still. */
    private static final double CLOSER = 0.22;
    /** The sphere before his chin, against the one without the ultimate: from so near it looks no bigger on the screen than that one does in his own eyes (the user's wish); it has its size again when the arm is out. */
    private static final double TINY = 0.32;

    static final class Run {
        final int owner;
        final float born;
        final boolean ult;
        /** When he let go, when it left the hand (the clock; -1 = not yet). */
        float let = -1, left = -1;
        boolean asked;
        /** The film is his (on his own screen): the view it began from, where he stood, where he looked. */
        boolean film;
        CameraType view;
        Vec3 at;
        float yaw;

        float t() {
            return clock - born;
        }

        Run(int owner, float born, boolean ult) {
            this.owner = owner;
            this.born = born;
            this.ult = ult;
        }
    }

    private static final class Ball {
        /** Its way so far, close together, and how far along it each point is. */
        final List<Vec3> path = new ArrayList<>();
        final List<Double> along = new ArrayList<>();
        /** Which way it goes at the last of them. */
        Vec3 dir;
        final Vec3 first;
        final float born, seed;
        boolean ult;
        /** Where and how it ends: known once the server says so; shown when it gets there. */
        Vec3 end, normal;
        int what = GojoShotSystem.LEAVES;
        double far = GojoShotSystem.REACH, guess = GojoShotSystem.REACH;
        float over = -1;

        /** How big its burst is. */
        double great() {
            return ult && !twin ? GREAT : 1;
        }

        /** The sphere of the red variant. */
        boolean twin;

        Ball(Vec3 from, Vec3 dir, float born, float seed) {
            path.add(from);
            along.add(0.0);
            this.dir = first = dir;
            this.born = born;
            this.seed = seed;
        }

        /** On to 'p', going 'to' there: a smooth bend from the way it had. */
        void on(Vec3 p, Vec3 to) {
            Vec3 a = path.get(path.size() - 1);
            double len = p.distanceTo(a);
            if (len < 1e-3) return;
            Vec3 m0 = dir.scale(len), m1 = to.scale(len);
            int n = Math.max(1, (int) Math.ceil(len));
            for (int i = 1; i <= n; i++) {
                double u = i / (double) n, u2 = u * u, u3 = u2 * u;
                Vec3 q = a.scale(2 * u3 - 3 * u2 + 1).add(m0.scale(u3 - 2 * u2 + u)).add(p.scale(3 * u2 - 2 * u3)).add(m1.scale(u3 - u2));
                along.add(known() + q.distanceTo(path.get(path.size() - 1)));
                path.add(q);
            }
            dir = to;
        }

        double known() {
            return along.get(along.size() - 1);
        }

        Vec3 at(double d) {
            int n = path.size() - 1;
            if (d >= known()) return path.get(n).add(dir.scale(d - known()));
            int i = 1;
            while (along.get(i) < d) i++;
            double a = along.get(i - 1), b = along.get(i);
            return path.get(i - 1).lerp(path.get(i), Mth.clamp((d - a) / Math.max(1e-6, b - a), 0, 1));
        }

        double gone(float time) {
            return Mth.clamp((time - born) * GojoShotSystem.SPEED, 0, end == null ? guess : far);
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();
    private static final Map<Integer, Ball> BALLS = new HashMap<>();
    private static ShaderInstance shader;
    private static boolean broken;
    private static int clock;

    private GojoShotFx() {}

    // ================================================================== who, when
    static boolean busy(int id) {
        return ALL.containsKey(id);
    }

    /** The view goes over his shoulder (ShoulderCam). */
    public static boolean aiming(Entity e) {
        Run c = ALL.get(e.getId());
        return c != null && (c.left < 0 || clock - c.left < 14);
    }

    /** Once a tick: true = the key has come up while he holds it: to be told to the server (once). */
    public static boolean letGo(LivingEntity e, boolean down) {
        Run c = ALL.get(e.getId());
        if (c == null || c.asked || down) return false;
        c.asked = true;
        return true;
    }

    static void start(ClientLevel level, int owner, boolean ult) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run run = new Run(owner, clock, ult);
        ALL.put(owner, run);
        run.at = a.position();
        Minecraft mc = Minecraft.getInstance();
        if (ult && a == mc.player && CombatConfig.get().cinematicCamera && mc.getCameraEntity() == a) {
            run.view = CamLock.typeBefore(mc);
            run.yaw = a.getYRot();
            AkazaFx.look(a.getYRot(), a.getXRot());
            run.film = true;
            CamLock.film(mc, partial -> camera(mc, run, mc.player, partial), AIM + 20);
        }
        if (ult) {
            GojoFx.sound(level, a.position(), SoundEvents.TRIDENT_RIPTIDE_1, 0.4f, 0.7f);
            return;
        }
        GojoFx.sound(level, a.position(), SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.6f, 1.3f);
        GojoFx.sound(level, a.position(), SoundEvents.WARDEN_SONIC_CHARGE, 0.4f, 1.6f);
    }

    static void fire(int owner) {
        Run c = ALL.get(owner);
        if (c != null) c.let = clock;
    }

    static void end(ClientLevel level, int owner) {
        Run c = ALL.remove(owner);
        if (c != null) cut(c);
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        // struck out of it (the clip of what struck him is already there, if there is one)
        CombatAction now = AnimationSystem.current(a);
        if (now == CombatAction.GOJO_S3_CHARGE || now == CombatAction.GOJO_S3_HOLD || now == CombatAction.GOJO_U3_FACE || now == CombatAction.GOJO_U3_DRAW) AnimationSystem.stopAction(a);
    }

    // ================================================================== 0.163: the film before the one of the ultimate
    private static void cut(Run c) {
        if (!c.film) return;
        c.film = false;
        AkazaFx.unlook();
        CamLock.stop(Minecraft.getInstance());
    }

    /** His own run while the camera is in the film. */
    private static Run filming() {
        Minecraft mc = Minecraft.getInstance();
        Run c = mc.player == null || ALL.isEmpty() ? null : ALL.get(mc.player.getId());
        return c != null && c.film && CamLock.filming() ? c : null;
    }

    /** 0.168 (the user's wish: all of it flows): evenly from 'from' to 'to', but it sets off in the first part 'a' of the way and comes to rest in the last part 'b'. */
    public static float glide(float from, float to, float t, float a, float b) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f), v = 1 / (1 - (a + b) / 2);
        return u < a ? v * u * u / (2 * a) : u <= 1 - b ? v * (u - a / 2) : 1 - v * (1 - u) * (1 - u) / (2 * b);
    }

    /** The camera comes to rest only while his hand is already on its way. */
    private static final int REST = FRAME + 3;

    /** How much of the way to the picture of him the camera has made. */
    private static float there(float t) {
        return t < DRAW ? glide(0, REST, t, 0.15f, 0.5f) : 1 - glide(DRAW, AIM, t, 0.30f, 0.45f);
    }

    /** The black behind him. */
    private static float black(float t) {
        return t < DRAW ? mix(FRAME, DARK, t) : 1 - mix(DRAW, DRAW + 11, t);
    }

    /** How much more light he has than the place gives him (FighterSkin). */
    public static float lit(Entity e) {
        if (ALL.isEmpty()) return 0;
        Run c = filming();
        return c == null || c.owner != e.getId() ? 0 : black(clock - c.born + Minecraft.getInstance().getFrameTime());
    }

    /** Round him by his right side, from the view he had to before him and back again: {where it stands, what it looks at}. */
    private static Vec3[] camera(Minecraft mc, Run c, LocalPlayer a, float partial) {
        float t = clock - c.born + partial, k = there(t);
        float[] home = CamLock.home(mc, c.view, partial);
        Vec3 eye = a.getEyePosition(partial), pivot = eye;
        float yaw = c.yaw, pitch = home[1];
        double r = home[2];
        if (t >= DRAW && c.view == CameraType.THIRD_PERSON_BACK) {
            // (back to the view of this ability, over his shoulder)
            Vec3[] s = ShoulderCam.settled(a, partial, eye.subtract(Vec3.directionFromRotation(home[1], home[0]).scale(r)));
            Vec3 d = s[1].subtract(s[0]).normalize();
            r = eye.subtract(s[0]).dot(d);
            pivot = s[0].add(d.scale(r));
            yaw += Mth.wrapDegrees((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG) - yaw);
            pitch = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
        } else if (c.view.isMirrored()) yaw -= 180;
        Vec3 way = Vec3.directionFromRotation(Mth.lerp(k, pitch, 0), Mth.lerp(k, yaw, c.yaw - 180));
        Vec3 mid = pivot.lerp(a.getPosition(partial).add(0, MIDDLE, 0), k), at = mid.subtract(way.scale(Mth.lerp(k, r, AWAY - CLOSER * glide(2, AIM, t, 0.3f, 0.3f))));
        if (at.distanceTo(eye) > 0.3) {
            var hit = mc.level.clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, a));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) at = eye.lerp(at, Math.max(0.1, (hit.getLocation().distanceTo(eye) - 0.2) / at.distanceTo(eye)));
        }
        return new Vec3[]{at, at.add(way.scale(4))};
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        Run c = filming();
        if (c != null && event.usedConfiguredFov()) event.setFOV(Mth.lerp(there((float) (clock - c.born + event.getPartialTick())), event.getFOV(), FOV));
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        if (!ALL.isEmpty() && filming() != null) event.setCanceled(true);
    }

    /** Not himself while the camera is still, or again, inside his head. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (ALL.isEmpty() || event.getEntity() != Minecraft.getInstance().player || filming() == null) return;
        if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(event.getEntity().getEyePosition(event.getPartialTick())) < 0.75) event.setCanceled(true);
    }

    /** Black over the picture at 'away' from the camera: first over the ground and the sky, then, with depth, over all that stands behind him. */
    private static void sheet(RenderLevelStageEvent event, float away, float a, boolean depth) {
        if (a <= 0.003f) return;
        Matrix4f proj = event.getProjectionMatrix(), view = pose.pose(), back = new Matrix4f(view).invert();
        SrComboFx.resync();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (depth) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
        RenderSystem.depthMask(depth && a > 0.99f); // (whole: nothing that is drawn later comes through)
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int[] e : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            Vector3f q = back.transformPosition(new Vector3f(e[0] * 1.4f * away / proj.m00(), e[1] * 1.4f * away / proj.m11(), -away));
            b.vertex(view, q.x, q.y, q.z).color(0f, 0f, 0f, a).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    /** Every frame: his body is turned where he looks. */
    static void face(ClientLevel level) {
        for (Run c : ALL.values()) if (level.getEntity(c.owner) instanceof LivingEntity a) {
            if (a == Minecraft.getInstance().player) {
                a.setYHeadRot(a.getYRot());
                a.yHeadRotO = a.yRotO;
            }
            a.setYBodyRot(a.getYHeadRot());
            a.yBodyRotO = a.yHeadRotO;
        }
    }

    private static float mix(float from, float to, float t) {
        float u = Mth.clamp((t - from) / (to - from), 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static boolean ownEyes(LivingEntity a) {
        Minecraft mc = Minecraft.getInstance();
        return a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson();
    }

    private static double size(boolean ult) {
        return ult ? 1 : NORMAL;
    }

    /** The middle of the sphere: off the fingers of the right hand, or, in his own eyes, a little to the right of what he looks at. */
    private static Vec3 palm(LivingEntity a, float partial) {
        Vec3 look = a.getViewVector(partial);
        if (ownEyes(a)) {
            Vec3 side = Vec3.directionFromRotation(0, a.getViewYRot(partial) + 90);
            return a.getEyePosition(partial).add(look.scale(0.85)).add(side.scale(0.34)).add(side.cross(look).normalize().scale(-0.24));
        }
        Vec3 e = AkazaFx.limb(a, 0, partial), h = AkazaFx.limb(a, 1, partial);
        if (e == null || h == null || h.distanceToSqr(e) < 1e-4) return a.getEyePosition(partial).add(look.scale(0.95)).add(0, -0.2, 0);
        // (a little beside the line of the arm: from behind the fist would hide it)
        Vec3 on = h.subtract(e).normalize(), side = Vec3.directionFromRotation(0, a.getViewYRot(partial) + 90);
        Run c = ALL.get(a.getId());
        return e.add(on.scale(FOREARM + GAP + BALL * size(c == null || c.ult) * 0.5 - 0.03)).add(side.scale(0.19)).add(side.cross(on).normalize().scale(0.08));
    }

    // ================================================================== the sphere on its way
    /** ShotMsg. */
    public static void onShot(int owner, int id, int what, Vec3 pos, Vec3 dir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (what == GojoShotSystem.LEAVES || what == GojoShotSystem.LEAVES_ULT) {
            Vec3 from = pos;
            if (mc.level.getEntity(owner) instanceof LivingEntity a) {
                Vec3 p = palm(a, 1f);
                if (p.distanceToSqr(pos) < 2.5) from = p;
                leave(mc.level, a, from, dir);
            }
            // (from the very hand, to where the server's goes)
            Vec3 to = pos.add(dir.scale(GojoShotSystem.REACH)).subtract(from).normalize();
            Ball b = new Ball(from, to, clock, mc.level.random.nextFloat());
            b.ult = what == GojoShotSystem.LEAVES_ULT;
            b.guess = ahead(mc.level, mc.level.getEntity(owner), from, to);
            BALLS.put(id, b);
            Run c = ALL.get(owner);
            if (c != null) c.left = clock;
            return;
        }
        Ball b = BALLS.get(id);
        if (b == null) return;
        if (what == GojoShotSystem.BENDS) {
            b.on(pos, dir);
            b.guess = b.known() + ahead(mc.level, mc.level.getEntity(owner), pos, dir);
            return;
        }
        b.what = what;
        b.end = pos;
        Vec3 last = pos.subtract(b.path.get(b.path.size() - 1));
        b.on(pos, last.lengthSqr() < 1e-6 ? b.dir : last.normalize());
        b.normal = what == GojoShotSystem.WALL ? dir : b.dir.scale(-1);
        b.far = b.known();
    }

    /** 0.136: the shot of the red variant of the second ability: off the hand, into what is 'far' ahead; returns the clock. */
    static float shoot(ClientLevel level, LivingEntity a, Vec3 from, Vec3 dir, double far) {
        leave(level, a, from, dir);
        Ball b = new Ball(from, dir, clock, level.random.nextFloat());
        b.what = GojoShotSystem.WALL;
        b.end = from.add(dir.scale(far));
        b.normal = dir.scale(-1);
        b.far = far;
        b.ult = true; // (the sphere as big as it was; its burst: burst)
        b.twin = true;
        BALLS.put(-1 - a.getId(), b);
        return clock;
    }

    /** The first thing on its way: it is not drawn past that while the word of the server is still coming. */
    private static double ahead(ClientLevel level, Entity owner, Vec3 from, Vec3 dir) {
        Vec3 end = from.add(dir.scale(GojoShotSystem.REACH));
        double far = owner == null ? GojoShotSystem.REACH : level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getLocation().distanceTo(from);
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(1), v -> v != owner && v.isAlive() && !v.isSpectator() && v.isPickable())) {
            var hit = v.getBoundingBox().inflate(0.35).clip(from, end);
            if (hit.isPresent()) far = Math.min(far, hit.get().distanceTo(from) + 0.2);
        }
        return far;
    }

    private static void leave(ClientLevel level, LivingEntity a, Vec3 p, Vec3 dir) {
        RandomSource r = level.random;
        float k = ownEyes(a) ? 0.5f : 1f;
        GojoFx.ring(p, dir, 0.3f * k, 3.6f * k, 0, 8, 0.95f, RED);
        GojoFx.ring(p.add(dir.scale(0.9)), dir, 0.3f * k, 2.4f * k, 1, 8, 0.8f, GojoFx.WHITE);
        GojoFx.ring(p.add(dir.scale(2.4)), dir, 0.3f, 1.7f, 1.5f, 8, 0.8f, RED);
        GojoFx.ring(a.position().add(0, 0.07, 0), UP, 0.6f, 4.8f, 0, 10, 0.8f, RED);
        Distortion.add(p, dir, 0.4f, 4.2f * k, GojoFx.real(), 9, 0.9f);
        for (int i = 0; i < 14; i++) {
            Vec3 o = dir.scale(-0.4).add(GojoFx.sph(r, 1.6)).normalize();
            GojoFx.Piece q = GojoFx.dart(p.add(o.scale(0.3)), o, GojoFx.SHARD, 0.3f * k, (0.7f + 0.6f * r.nextFloat()) * k, 0.3f, 0, 5 + r.nextInt(4), 1f);
            q.col = RED;
            q.vel = o.scale(0.22);
        }
        GojoFx.stones(level, a.position(), 22, 0.24);
        EffectsManager.shakeOnly(p, 1.0f, 8);
        GojoFx.sound(level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.55f);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.7f);
        GojoFx.sound(level, p, SoundEvents.TRIDENT_THROW, 1.0f, 0.7f);
    }

    private static void burst(ClientLevel level, Ball b) {
        if (b.what == GojoShotSystem.OUT) return;
        RandomSource r = level.random;
        Vec3 p = b.end;
        float k = (float) b.great();
        boolean great = k > 1;
        GojoFx.ring(p, b.dir, 0.5f * k, 6.0f * k, 0, great ? 11 : 9, 0.95f, RED);
        GojoFx.ring(p, b.normal, 0.4f * k, 3.8f * k, 1.2f, great ? 11 : 9, 0.8f, GojoFx.WHITE);
        if (great) GojoFx.ring(p, UP, 0.6f, 8.5f, 2, 12, 0.8f, RED);
        Distortion.add(p, b.normal, 0.8f * k, 6.0f * k, GojoFx.real(), 10, 1f);
        for (int i = 0; i < (great ? 34 : 20); i++) {
            Vec3 o = GojoFx.sph(r, 2).add(b.normal.scale(0.35)).normalize();
            float len = (0.6f + 0.9f * r.nextFloat()) * k;
            GojoFx.Piece q = GojoFx.dart(p.add(o.scale(0.6 * k)), o, GojoFx.SHARD, len * 0.6f, len * 1.4f, 0.34f * k, 0.5f * r.nextFloat(), 6 + r.nextInt(4), 1f);
            q.col = i % 4 == 0 ? GojoFx.WHITE : RED;
            q.vel = o.scale(0.26 * k);
        }
        for (int i = 0; i < (great ? 26 : 14); i++) spark(r, p, GojoFx.sph(r, 0.5 * k), 14);
        GojoFx.crumbs(r, p, b.dir.add(0, 0.4, 0), great ? 28 : 16, 0.22 * k, 0.06f * k);
        GojoFx.stones(level, p, great ? 40 : 24, 0.25 * k);
        EffectsManager.shakeOnly(p, great ? 1.9f : 1.3f, great ? 14 : 10);
        GojoFx.sound(level, p, SoundEvents.GENERIC_EXPLODE, great ? 2.0f : 1.4f, great ? 0.75f : 0.95f);
        GojoFx.sound(level, p, SoundEvents.GLASS_BREAK, 1.0f, 0.6f);
        if (b.what >= 0) GojoFx.thrown(b.what);
    }

    private static void spark(RandomSource r, Vec3 p, Vec3 vel, int life) {
        GojoFx.Piece s = GojoFx.add(p, GojoFx.BIT, 0.022f + 0.03f * r.nextFloat(), 0.008f, 0, life * (0.6f + 0.6f * r.nextFloat()), 1f, GOLD);
        s.vel = vel;
        s.fall = 0.002f;
        s.hold = 0.6f;
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            ALL.clear();
            BALLS.clear();
            noClouds(mc);
            return;
        }
        clock++;
        // (their shaders in good time: made at the first use they held up a few frames in the middle of the film)
        if (mc.player != null && dev.bgblades.client.ClientCharacters.of(mc.player) == dev.bgblades.combat.CharacterType.GOJO && ready()) GuardFx.prepare();
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            if (!(mc.level.getEntity(c.owner) instanceof LivingEntity a) || !a.isAlive()) {
                it.remove();
                cut(c);
            } else hold(mc, c, a, clock - (int) c.born);
        }
        for (Iterator<Ball> it = BALLS.values().iterator(); it.hasNext(); ) {
            Ball b = it.next();
            if (b.over < 0 && b.end != null && b.gone(clock) >= b.far - 1e-3) {
                b.over = b.born + (float) (b.far / GojoShotSystem.SPEED);
                burst(mc.level, b);
            }
            if (b.over >= 0 ? clock - b.over > BLAST + 1 : clock - b.born > 40) it.remove();
        }
        noClouds(mc);
    }

    /** The player's own choice of clouds while there are none. */
    private static CloudStatus clouds;

    /** They are drawn after everybody, over the red behind him: none as long as it is there. */
    private static void noClouds(Minecraft mc) {
        boolean none = mc.level != null && (red(mc) != null || filming() != null || GojoRedFx.red());
        if (none && clouds == null) {
            clouds = mc.options.cloudStatus().get();
            mc.options.cloudStatus().set(CloudStatus.OFF);
        } else if (!none && clouds != null) {
            mc.options.cloudStatus().set(clouds);
            clouds = null;
        }
    }

    /** His own run while there is red behind everybody (only on his screen). */
    private static Run red(Minecraft mc) {
        Run c = mc.player == null || mc.getCameraEntity() != mc.player || !CombatConfig.get().cinematicCamera ? null : ALL.get(mc.player.getId());
        return c == null || c.left >= 0 && clock - c.left >= RUSH ? null : c;
    }

    private static void hold(Minecraft mc, Run c, LivingEntity a, int t) {
        if (a == mc.player) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (c.ult && t < FULL + SPARE) stay(mc, c, a, t);
        boolean on = c.left < 0;
        GuardFx.redden(a, on && t > (c.ult ? AIM - 1 : 3), !on && clock - c.left <= 1);
        if (c.film && t == SPHERE + 7) {
            GuardFx.warm(a);
            Distortion.add(palm(a, 1f), a.getLookAngle(), 0.2f, 0.3f, GojoFx.real(), 2, 0.001f);
        }
        if (!on) return;
        RandomSource r = mc.level.random;
        Vec3 p = palm(a, 1f);
        float k = ownEyes(a) ? 0.4f : 1f;
        // 0.162: whole and held: he and those by him feel it
        if (c.ult && t >= FULL && c.let < 0 && mc.player != null && mc.player.distanceToSqr(a) <= QUAKE * QUAKE) EffectsManager.rumble(TREMBLE);
        if (c.ult && t == SPHERE) {
            GojoFx.sound(mc.level, p, SoundEvents.FIREWORK_ROCKET_BLAST, 0.5f, 1.5f);
            GojoFx.sound(mc.level, p, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.6f, 1.3f);
        }
        if (c.ult && t == AIM - 6) GojoFx.sound(mc.level, p, SoundEvents.WARDEN_SONIC_CHARGE, 0.4f, 1.6f);
        // the amber at his fingers and along the arm
        if (t > (c.ult ? AIM : 4)) for (int i = 0; i < 2; i++) {
            Vec3 at = p.subtract(a.getLookAngle().scale((0.12 + 0.35 * r.nextFloat()) * k)).add(GojoFx.sph(r, 0.14 * k));
            spark(r, at, GojoFx.sph(r, 0.05 * k).add(0, 0.018 * k, 0), 11);
        }
        int whole = c.ult ? FULL : READY;
        if (c.ult && t == AIM + 1) {
            // (the wave itself: wave)
            Distortion.add(p, a.getLookAngle(), 0.2f, 3.4f * k, GojoFx.real(), 9, 0.5f);
            GojoFx.sound(mc.level, p, SoundEvents.WARDEN_SONIC_BOOM, 0.35f, 1.9f);
            GojoFx.sound(mc.level, p, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9f, 0.8f);
        }
        if (!c.ult && t == whole) {
            // whole
            GojoFx.ring(p, a.getLookAngle(), 0.15f * k, 1.5f * k, 0, 7, 0.9f, RED);
            Distortion.add(p, a.getLookAngle(), 0.2f, 1.5f * k, GojoFx.real(), 7, 0.4f);
            GojoFx.sound(mc.level, p, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9f, 0.8f);
        }
        if (t > whole && (t - whole) % 22 == 0) {
            GojoFx.sound(mc.level, p, SoundEvents.AMETHYST_BLOCK_CHIME, 0.5f, 0.6f + 0.2f * r.nextFloat());
            GojoFx.sound(mc.level, p, SoundEvents.BEACON_AMBIENT, 0.5f, 1.6f);
        }
    }

    /** Nothing moves him: as the server has it (GojoShotSystem.safe). When the camera is back his eyes are his own again. */
    private static void stay(Minecraft mc, Run c, LivingEntity a, int t) {
        if (a.position().distanceToSqr(c.at) > 9) c.at = a.position();
        if (a == mc.player) {
            a.setPos(c.at.x, a.getY(), c.at.z);
            if (c.film && mc.getCameraEntity() != a) mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(a.getX(), a.getY(), a.getZ(), a.getYRot(), a.getXRot(), a.onGround()));
        }
        if (c.film && t >= AIM) cut(c);
    }

    // ================================================================== drawing
    private static boolean ready() {
        if (shader != null) return true;
        if (broken) return false;
        try {
            shader = new ShaderInstance(Minecraft.getInstance().getResourceManager(), new ResourceLocation(BGBlades.MOD_ID, "gojo_red"), DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] Gojo's red shader not loaded: {}", ex.toString());
        }
        return shader != null;
    }

    /** The batch of this frame. */
    private static BufferBuilder out;
    private static PoseStack.Pose pose;
    private static Vec3 cam;

    private static void begin() {
        out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void flush(float time, float x, float y, boolean depth) {
        SrComboFx.resync();
        RenderSystem.enableBlend();
        if (depth) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        shader.safeGetUniform("Ult").set(time % 4096f, x, y, 0f);
        BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        SrComboFx.resync();
    }

    /** q = from the camera. */
    private static void vertex(Vec3 q, double u, double v, int kind, float seed, float l, float force) {
        out.vertex(pose.pose(), (float) q.x, (float) q.y, (float) q.z).uv((float) u, (float) v).color(Mth.clamp(seed, 0f, 1f), Mth.clamp(l, 0f, 1f), kind / 16f, Mth.clamp(force, 0f, 1f)).endVertex();
    }

    /** Turned to the camera, 'near' blocks nearer to it than it is. */
    static void card(Vec3 at, double size, double near, int kind, float seed, float l, float force) {
        if (MEASURED && kind == SOLID) {
            traced = (float) size;
            sphere = at;
        }
        Vec3 q = at.subtract(cam), to = q.normalize();
        q = q.subtract(to.scale(Math.min(near, q.length() * 0.5)));
        Vec3 x = (Math.abs(to.y) < 0.98 ? to.cross(UP).normalize() : new Vec3(1, 0, 0)), y = x.cross(to).normalize().scale(size * 0.5);
        x = x.scale(size * 0.5);
        vertex(q.subtract(x).subtract(y), 0, 0, kind, seed, l, force);
        vertex(q.add(x).subtract(y), 1, 0, kind, seed, l, force);
        vertex(q.add(x).add(y), 1, 1, kind, seed, l, force);
        vertex(q.subtract(x).add(y), 0, 1, kind, seed, l, force);
    }

    @FunctionalInterface
    private interface Width {
        double at(double u);
    }

    /** A band through the points, its flat side to the camera. */
    private static void ribbon(List<Vec3> p, Width wide, int kind, float seed, float l, float force) {
        int n = p.size();
        if (n < 2 || force <= 0.01f) return;
        Vec3 a0 = null, b0 = null;
        for (int i = 0; i < n; i++) {
            Vec3 q = p.get(i).subtract(cam), along = p.get(Math.min(i + 1, n - 1)).subtract(p.get(Math.max(i - 1, 0))), side = along.cross(q);
            double u = i / (n - 1.0);
            side = side.lengthSqr() < 1e-10 ? Vec3.ZERO : side.normalize().scale(wide.at(u) * 0.5);
            Vec3 a = q.subtract(side), b = q.add(side);
            if (i > 0) {
                double w = (i - 1) / (n - 1.0);
                vertex(a0, w, 0, kind, seed, l, force);
                vertex(b0, w, 1, kind, seed, l, force);
                vertex(b, u, 1, kind, seed, l, force);
                vertex(a, u, 0, kind, seed, l, force);
            }
            a0 = a;
            b0 = b;
        }
    }

    private static Vec3 unit(Random r) {
        Vec3 v = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian());
        return v.lengthSqr() < 1e-4 ? UP : v.normalize();
    }

    /** The n-th turn of the i-th of its kind: always the same one while it lasts. */
    private static Random chance(int what, int i, int n) {
        Random r = new Random(what * 7919L + i * 104729L + n * 1299709L);
        r.nextInt();
        return r;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        boolean back = event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS;
        if (!back && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ALL.isEmpty() && BALLS.isEmpty() && !GojoRedFx.running()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !ready()) return;
        float partial = event.getPartialTick(), time = clock + partial;
        cam = event.getCamera().getPosition();
        pose = event.getPoseStack().last();
        Run own = filming();
        float dark = own == null ? 0 : black(time - own.born);
        // (twice over the ground: together as much as once over the rest; as it goes the camera looks down on the ground by his feet too: there almost only the first)
        if (dark > 0 && back) sheet(event, 10, dark >= 1 ? 1 : own.t() >= DRAW ? dark : 1 - Mth.sqrt(1 - dark), false);
        if (dark > 0 && !back) sheet(event, (float) Math.max(0.3, event.getPoseStack().last().pose().transformPosition(mc.player.getEyePosition(partial).subtract(cam).toVector3f()).z * -1 + 0.8), dark >= 1 ? 1 : own.t() >= DRAW ? dark * dark * dark * dark : 1 - Mth.sqrt(1 - dark), true);
        if (back) {
            Run c = red(mc);
            // (what he aims at)
            if (c != null) behind(event, time, c.left < 0 ? -1 : (time - c.left) / RUSH, 0.80f * (c.ult ? mix(AIM, AIM + 16, time - c.born) : mix(2, READY + 4, time - c.born)), mc.player.getEyePosition(partial).add(mc.player.getViewVector(partial).scale(40)));
            else GojoRedFx.behind(event, time, partial);
            return;
        }
        if (MEASURED) trace(mc, event, partial, dark);
        begin();
        for (Ball b : BALLS.values()) way(b, time);
        for (Run c : ALL.values()) if (mc.level.getEntity(c.owner) instanceof LivingEntity a) picture(c, a, time, partial);
        GojoRedFx.sphere(time, partial);
        for (Ball b : BALLS.values()) flying(b, time);
        flush(time, 0, 0, true);
    }

    /** For the test run (BGCOMBAT_AUTOTEST_TRACE=true): every frame of the film in numbers: how evenly all of it moves. */
    private static final boolean MEASURED = "true".equals(System.getenv("BGCOMBAT_AUTOTEST_TRACE"));
    private static float traced;

    private static void trace(Minecraft mc, RenderLevelStageEvent event, float partial, float dark) {
        Run c = ALL.get(mc.player.getId());
        if (c == null || !c.ult) return;
        float t = clock - c.born + partial;
        Vec3 base = mc.player.getPosition(partial), e = AkazaFx.limb(mc.player, 0, partial), h = AkazaFx.limb(mc.player, 1, partial), q = cam.subtract(base);
        var v = new Matrix4f(event.getPoseStack().last().pose()).invert().transformDirection(new Vector3f(0, 0, -1));
        if (e == null || h == null) return;
        h = h.subtract(base);
        Vec3[] face = GojoCounterFx.FACES.get(c.owner);
        Vec3 n = face == null ? Vec3.ZERO : face[1];
        BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "TRACE %.3f %d %.4f %.4f %.4f %.4f %.4f %.4f %.3f %.4f %.4f %.4f %.3f %.4f %.4f %.4f %.4f %.4f %.4f %.4f", t, System.nanoTime() / 1000, q.x, q.y, q.z, v.x, v.y, v.z, event.getProjectionMatrix().m11(), h.x, h.y, h.z, dark, traced, sphere == null ? 0 : sphere.x - base.x, sphere == null ? 0 : sphere.y - base.y, sphere == null ? 0 : sphere.z - base.z, n.x, n.y, n.z));
        traced = 0;
    }

    /** (where the sphere was drawn, for the trace) */
    private static Vec3 sphere;

    /** Over the ground and the sky, under everybody: dark red while he holds it, the rush of the shot. */
    static void behind(RenderLevelStageEvent event, float time, float shot, float held, Vec3 aim) {
        if (shot >= 1) return;
        // (by the matrices, not by the camera's vectors: ShoulderCam turns the view after those are made)
        Matrix4f proj = event.getProjectionMatrix(), view = pose.pose(), back = new Matrix4f(view).invert();
        float far = 18, wide = proj.m11() / proj.m00();
        // what he aims at, on the screen
        Vector3f d = view.transformPosition(aim.subtract(cam).toVector3f());
        float x = d.z > -0.1f ? 0 : d.x / -d.z * proj.m11(), y = d.z > -0.1f ? 0 : d.y / -d.z * proj.m11();
        begin();
        float force = shot < 0 ? held : 1f;
        for (int[] e : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            float px = e[0] * 1.3f * wide, py = e[1] * 1.3f;
            vertex(new Vec3(back.transformPosition(new Vector3f(px, py, -proj.m11()).mul(far / proj.m11()))), px, py, BEHIND, shot < 0 ? 0 : 1, Math.max(0, shot), force);
        }
        flush(time, x, y, false);
    }

    /** All of it round his hand; after the shot what is left lets go and fades. */
    private static void picture(Run c, LivingEntity a, float time, float partial) {
        if (c.ult && (c.film || time - c.born < AIM)) { // (the last frame before the tick that ends the film is still the film's)
            small(c, a, time - c.born, partial);
            return;
        }
        // (0.163: the one of the ultimate: his arm is out: the sphere grows almost at once, all the rest of it springs up round it)
        float t = c.ult ? time - c.born - AIM + READY - 2 : time - c.born, fade = c.left < 0 ? 1f : 1f - (time - c.left) / 6f, out = c.ult ? time - c.born - AIM : 99, on = c.ult ? mix(0, 14, out) : mix(1, READY, t);
        // (its own clock, the same as before in the moment the arm is out)
        if (c.ult) t = READY - 2 + (t - READY + 2) * CALM;
        boolean eyes = ownEyes(a);
        double k = eyes ? 0.42 : 1;
        Vec3 p = palm(a, partial), feet = a.getPosition(partial), f = a.getViewVector(partial), side = Vec3.directionFromRotation(0, a.getViewYRot(partial) + 90);
        if (c.left >= 0) {
            around(c, a, feet, f, side, time);
            if (fade <= 0) return;
        }
        double away = p.distanceTo(cam);
        if (c.ult) {
            // (what is drawn from here on flows more slowly: a batch with a time of its own)
            flush(time, 0, 0, true);
            begin();
        }
        if (!eyes) smoke(feet, t, on * Math.max(0, fade));
        // (the light goes on from the one it had in the film)
        if (c.ult) card(p, Mth.lerp(on, eyes ? 0.66 : 1.1, 2.3 * k * Math.max(1, swell(out))), 0, LIGHT, 0, 0, Mth.lerp(on, 0.45f, 0.60f) * fade);
        else card(p, 2.3 * k * on, 0, LIGHT, 0, 0, 0.60f * fade);
        card(p.subtract(f.scale(0.20 * k)), 0.95 * k * on, 0.12, AMBER, 0, 0, 0.55f * fade);
        if (!eyes) card(p.subtract(f.scale(0.50)), 0.7 * on, 0.15, AMBER, 0, 0, 0.35f * fade);
        if (c.ult) wave(p, f, out, k, fade);
        // (0.219, the user's wish: no filaments at all round the sphere without the ultimate: neither strokes, strands nor threads)
        if (c.ult) strokes(p, f, t, k, fade, out);
        if (c.ult && !eyes) strands(p, feet, f, side, t, fade);
        // last and drawn before the fist: it is what has to be seen (as big as where it really is)
        double near = eyes ? 0.02 : Math.min(0.40, away * 0.3);
        if (c.ult && c.left < 0) threads(p, t, (eyes ? 0.6 : 1) * size(true) * Math.max(1, swell(out)), near);
        if (c.ult) {
            flush(time * CALM, 0, 0, true);
            begin();
        }
        if (c.left < 0) card(p, BALL / SHELL * (1 - near / away) * (c.ult ? swell(out) : 0.12 + 0.88 * mix(1, READY, t)) * (eyes ? 0.6 : 1) * size(c.ult), near, SOLID, 0.3f, 0f, 1f);
    }

    /** A little off the fingers of the right hand (or 'none'). */
    private static Vec3 off(LivingEntity a, float partial, Vec3 none) {
        Vec3 e = AkazaFx.limb(a, 0, partial), h = AkazaFx.limb(a, 1, partial);
        if (e == null || h == null || h.distanceToSqr(e) < 1e-4) return none;
        return e.add(h.subtract(e).normalize().scale(FOREARM + 0.14)).add(Vec3.directionFromRotation(0, a.getViewYRot(partial)).scale(0.08));
    }

    /** 0.163: in the film: the sphere of the one without the ultimate, a little off the fingers of the hand before his chin; then along with the arm to where it is held. */
    private static void small(Run c, LivingEntity a, float t, float partial) {
        if (t < SPHERE) return;
        float grown = mix(SPHERE, SPHERE + 6, t), k = mix(DRAW, AIM, t);
        Vec3 p = palm(a, partial);
        p = off(a, partial, p).lerp(p, k);
        double s = Mth.lerp(k, TINY, 1);
        if (c.film && c.view.isFirstPerson() && filming() == c) {
            // (to where it is in his own eyes)
            Vec3 look = a.getViewVector(partial), side = Vec3.directionFromRotation(0, a.getViewYRot(partial) + 90);
            float w = mix(DRAW + 6, AIM, t);
            p = p.lerp(a.getEyePosition(partial).add(look.scale(0.85)).add(side.scale(0.34)).add(side.cross(look).normalize().scale(-0.24)), w);
            s *= 1 - 0.4 * w;
        }
        birth(p, t - SPHERE, BALL * SMALL * TINY * 0.5, 0.31f + 0.07f * (c.owner % 9));
        card(p, 1.1 * grown * s, 0, LIGHT, 0, 0, 0.45f);
        card(p, BALL / SHELL * (1 - 0.02 / Math.max(0.2, p.distanceTo(cam))) * SMALL * grown * s, 0.02, SOLID, 0.3f, 0f, 1f);
    }

    /** 0.165 (the user's wish): as the little sphere comes a little burst of red energy leaves it, BIRTH ticks long, measured by the sphere ('rad' = half its width). */
    private static final float BIRTH = 10;

    private static void birth(Vec3 p, float t, double rad, float seed) {
        float h = t / BIRTH;
        if (h <= 0 || h >= 1) return;
        float left = 1 - h, far = 1 - left * left * left;
        card(p, rad * (10 + 16 * far), 0, LIGHT, 0, 0, left * left);
        card(p, rad * (4 + 10 * far), 0, BURST, seed, h, left);
        Vec3 to = p.subtract(cam).normalize();
        for (int i = 0; i < 20; i++) {
            Random r = chance(11, i, (int) (seed * 1000));
            // (flat to the eye, more or less: from there one that comes at it would only be a dot)
            Vec3 o = unit(r);
            o = o.subtract(to.scale(o.dot(to) * 0.7)).normalize();
            boolean blade = i < 12;
            double speed = (blade ? 7.5 : 9.5) * (0.6 + 0.6 * r.nextDouble()), from = rad * (0.6 + speed * far), len = rad * (blade ? 4.2 : 1.3) * (0.6 + 0.6 * r.nextDouble()) * left, wide = rad * (blade ? 0.42 : 0.55) * left;
            List<Vec3> q = new ArrayList<>();
            for (int j = 0; j <= 6; j++) q.add(p.add(o.scale(from + len * j / 6)));
            ribbon(q, u -> wide, blade ? STROKE : BLOT, r.nextFloat(), 0, Math.min(1f, left * 1.8f));
        }
    }

    /** 0.128: crooked threads of pale flecks that run out of the ring of the sphere, fork, and come off it again; flat to the camera like the sphere. */
    static void threads(Vec3 p, float t, double k, double near) {
        Vec3 to = p.subtract(cam).normalize(), x = Math.abs(to.y) < 0.98 ? to.cross(UP).normalize() : new Vec3(1, 0, 0), y = x.cross(to);
        for (int i = 0; i < 7; i++) {
            float turn = 17 + 2.7f * (i % 4), at = t - READY + 3 - i * 1.9f;
            if (at < 0) continue;
            int n = (int) (at / turn);
            float h = at / turn - n, head = mix(0f, 0.35f, h), tail = mix(0.62f, 1f, h);
            Random r = chance(7, i, n);
            double way = i * Math.PI * 2 / 7 + (r.nextDouble() - 0.5) * 0.8;
            thread(p, x, y, to, near, way, BALL * 0.56 * k, (0.55 + 0.55 * r.nextDouble()) * k, head, tail, r, true, k);
        }
    }

    private static void thread(Vec3 p, Vec3 x, Vec3 y, Vec3 to, double near, double way, double out0, double len, float head, float tail, Random r, boolean fork, double k) {
        List<Vec3> q = new ArrayList<>();
        int all = 12, last = Math.round(head * all), first = Math.round(tail * all), at = fork ? 4 + r.nextInt(4) : -1;
        double u = Math.cos(way) * out0, v = Math.sin(way) * out0, bend = (r.nextDouble() - 0.5) * 0.5, step = len / all;
        for (int s = 0; s <= all; s++) {
            // (less and less before the fist the farther out it is)
            Vec3 o = p.add(x.scale(u)).add(y.scale(v)).subtract(to.scale(near * (1 - 0.6 * s / all)));
            if (s >= first && s <= last) q.add(o);
            if (s == at && last > at) {
                double side = r.nextBoolean() ? 0.9 : -0.9;
                Random b = new Random(r.nextLong());
                float grown = Math.min(1f, (last - at) / (float) (all - at));
                thread(p.add(x.scale(u)).add(y.scale(v)), x, y, to, near * (1 - 0.6 * s / all), way + side, 0, len * 0.5, grown, tail, b, false, k);
            }
            way += bend * 0.35 + (r.nextDouble() - 0.5) * 1.3;
            u += Math.cos(way) * step;
            v += Math.sin(way) * step;
            way -= (r.nextDouble() - 0.5) * 0.5;
        }
        double w = (fork ? 0.085 : 0.065) * k;
        if (q.size() > 1) ribbon(q, z -> w, FLECKS, r.nextFloat(), (float) ((q.size() - 1) * step / w / 64), 1f);
    }

    /** 0.136: the sphere that grew before his face, all round: blots of red and blades of white light leave it to every side, those behind it are drawn first. */
    static void twin(Vec3 p, float t, double rad, double near) {
        Vec3 to = p.subtract(cam).normalize();
        card(p, rad * 9, 0, LIGHT, 0, 0, 0.55f);
        shed(p, to, t, rad, true);
        card(p, 2 * rad / 0.34, near, TWIN, 0.3f, 1f, 1f);
        shed(p, to, t, rad, false);
    }

    private static void shed(Vec3 p, Vec3 to, float t, double rad, boolean behind) {
        for (int i = 0; i < 17; i++) {
            boolean red = i < 9;
            float turn = red ? 3.6f : 3.1f, at = t / turn + i * 0.37f + 5;
            int n = (int) at;
            float h = at - n;
            Random r = chance(red ? 8 : 9, i, n);
            Vec3 o = unit(r);
            // (seldom right at the eye: from there it would only be a dot)
            o = o.subtract(to.scale(o.dot(to) * 0.45)).normalize();
            if (o.dot(to) > 0 != behind) continue;
            double from, len, wide;
            if (red) {
                float grow = mix(0f, 0.18f, h);
                from = rad * (1.15 + 1.2 * h + 3.4 * h * h);
                len = rad * (1.0 + 1.5 * r.nextDouble()) * (0.7 + 0.8 * h) * grow;
                wide = rad * (0.30 + 0.42 * Math.pow(r.nextDouble(), 2)) * (0.8 + 0.6 * h) * grow;
            } else {
                from = rad * (0.80 + 1.9 * h * h);
                len = rad * (0.9 + 5.0 * h * (0.45 + 0.75 * r.nextDouble()));
                wide = len * (0.10 + 0.08 * r.nextDouble());
            }
            if (len < 0.01) continue;
            List<Vec3> q = new ArrayList<>();
            for (int s = 0; s <= 6; s++) q.add(p.add(o.scale(from + len * s / 6)));
            double w = wide;
            ribbon(q, u -> w, red ? BLOT : BLADE, r.nextFloat(), 0, red ? 1f - mix(0.80f, 1f, h) : 1f - 0.8f * h * h);
        }
    }

    /** 0.166 (the user's wish): the sphere of the ultimate, 'out' ticks after his arm is out, 1 = its own size: it swells well past it as the wave leaves it, then settles. */
    private static final double SWELL = 1.75;

    private static double swell(float out) {
        return out < 3 ? Mth.lerp(mix(0, 3, out), SMALL, SWELL) : Mth.lerp(mix(3, 13, out), SWELL, 1);
    }

    /** 0.163: as the sphere of the ultimate takes its size a slender wave of energy leaves it: one thin circle across his way, a fainter one lying over it. */
    private static void wave(Vec3 p, Vec3 f, float out, double k, float force) {
        for (int i = 0; i < 2; i++) {
            float h = (out - 0.3f - 1.2f * i) / 11f;
            if (h <= 0 || h >= 1) continue;
            Vec3 n = i == 0 ? f : f.cross(UP).cross(f).normalize(), x = Math.abs(n.y) < 0.95 ? n.cross(UP).normalize() : new Vec3(1, 0, 0), y = x.cross(n).normalize();
            double rad = (0.15 + (i == 0 ? 3.0 : 2.3) * (1 - Math.pow(1 - h, 2.6))) * k, w = (i == 0 ? 0.17 : 0.12) * k * (1 - 0.6 * h);
            float a = force * (i == 0 ? 1f : 0.7f) * (1 - h * h);
            int m = 72;
            for (int j = 0; j < m; j++) {
                Vec3[] q = new Vec3[4];
                double[] u = new double[2];
                for (int s = 0; s < 2; s++) {
                    double g = (j + s) * Math.PI * 2 / m;
                    Vec3 o = x.scale(Math.cos(g)).add(y.scale(Math.sin(g)));
                    // (never at the ends of the stroke, where it is drawn together)
                    u[s] = 0.68 + 0.14 * Math.sin(g * 2);
                    q[s * 2] = p.add(o.scale(rad - w)).subtract(cam);
                    q[s * 2 + 1] = p.add(o.scale(rad + w)).subtract(cam);
                }
                vertex(q[0], u[0], 0, STROKE, 0.37f + 0.3f * i, 0, a);
                vertex(q[1], u[0], 1, STROKE, 0.37f + 0.3f * i, 0, a);
                vertex(q[3], u[1], 1, STROKE, 0.37f + 0.3f * i, 0, a);
                vertex(q[2], u[1], 0, STROKE, 0.37f + 0.3f * i, 0, a);
            }
        }
    }

    /** Long exposures: each swings through on a flat ellipse that passes right by the sphere, its tail wiped off behind it. */
    private static void strokes(Vec3 p, Vec3 f, float t, double k, float all, float out) {
        for (int i = 0; i < STROKES; i++) {
            // (they are all there from the beginning)
            float turn = (15 + 2.3f * (i % 4)) / FAST, at = t + i * 2.4f;
            // (one after the other they unwind out of the sphere: thin, faint and close to it at first)
            float grown = mix(i * 0.7f, i * 0.7f + 9, out), force = all * grown;
            if (grown <= 0) continue;
            if (at < 0) continue;
            int n = (int) (at / turn);
            float h = at / turn - n, head = mix(0f, 0.50f, h), tail = mix(0.42f, 1f, h);
            if (head - tail < 0.06f) continue;
            Random r = chance(1, i, n);
            // mostly across his way, as in the picture
            Vec3 x = unit(r).add(f.cross(UP).scale(r.nextBoolean() ? 1.1 : -1.1)).normalize(), y = x.cross(unit(r)).normalize();
            double near = k * (0.2 + 0.8 * grown), rx = (1.0 + 1.6 * r.nextDouble()) * near, ry = (0.35 + 0.75 * r.nextDouble()) * near, a0 = r.nextDouble() * Math.PI * 2, by = a0 + 2.0 + 0.6 * r.nextDouble();
            double sweep = r.nextBoolean() ? 4.3 : -4.3;
            if (sweep < 0) by = a0 - 2.0 - 0.6 * r.nextDouble();
            Vec3 mid = p.add(unit(r).scale(0.16 * k)).subtract(x.scale(Math.cos(by) * rx)).subtract(y.scale(Math.sin(by) * ry));
            List<Vec3> q = new ArrayList<>();
            for (int s = 0; s <= 40; s++) {
                double g = a0 + sweep * (tail + (head - tail) * s / 40.0);
                q.add(mid.add(x.scale(Math.cos(g) * rx)).add(y.scale(Math.sin(g) * ry)));
            }
            double w = (0.20 + 0.18 * r.nextDouble()) * near;
            ribbon(q, u -> w * (0.35 + 0.65 * Math.sin(Math.PI * Math.min(1, 0.12 + 0.88 * u))), STROKE, r.nextFloat(), 0, force);
        }
    }

    /** Hooks of red glass: they shoot out, close round the sphere like claws, draw off. */
    static void hooks(Vec3 p, float t, double k, float force) {
        for (int i = 0; i < 4; i++) {
            float turn = 20 + 3 * (i % 3), at = t - 5 - i * 3.6f;
            if (at < 0) continue;
            int n = (int) (at / turn);
            float h = at / turn - n, head = mix(0f, 0.30f, h), tail = mix(0.66f, 1f, h);
            if (head - tail < 0.03f) continue;
            Random r = chance(2, i, n);
            Vec3 x = unit(r), y = x.cross(unit(r)).normalize(), z = x.cross(y);
            double r0 = (0.30 + 0.12 * r.nextDouble()) * k, open = (0.18 + 0.30 * r.nextDouble()) * k, a0 = r.nextDouble() * 6.28 + t * 0.03, sweep = 3.0 + 1.4 * r.nextDouble(), off = (r.nextDouble() - 0.5) * 0.24 * k;
            List<Vec3> q = new ArrayList<>();
            for (int s = 0; s <= 22; s++) {
                double u = tail + (head - tail) * s / 22.0, g = a0 + sweep * u, rad = r0 + open * u * u;
                q.add(p.add(x.scale(Math.cos(g) * rad)).add(y.scale(Math.sin(g) * rad)).add(z.scale(off * (1 - 2 * u))));
            }
            double w = (0.052 + 0.040 * r.nextDouble()) * k;
            ribbon(q, u -> w * Math.pow(Math.sin(Math.PI * Mth.clamp(0.03 + 0.94 * u, 0, 1)), 0.8), GLASS, r.nextFloat(), 0, force);
        }
    }

    /** Strands of pale glass running down from the hand to the ground by his feet, thick and thin, with a knot that throws out branches. */
    private static void strands(Vec3 p, Vec3 feet, Vec3 f, Vec3 side, float t, float force) {
        Vec3 flat = new Vec3(f.x, 0, f.z).normalize();
        for (int i = 0; i < 4; i++) {
            float turn = 46 + 5 * i, at = t - 6 - i * 9f;
            if (at < 0) continue;
            int n = (int) (at / turn);
            float h = at / turn - n, head = mix(0f, 0.24f, h), tail = mix(0.72f, 1f, h);
            if (head - tail < 0.02f) continue;
            Random r = chance(3, i, n);
            Vec3 from = p.subtract(f.scale(0.16 + 0.14 * r.nextDouble())).add(0, -0.07, 0);
            Vec3 to = feet.add(flat.scale(0.15 + 0.75 * r.nextDouble())).add(side.scale((r.nextDouble() - 0.35) * 0.8)).add(0, 0.03, 0);
            Vec3 pull = flat.scale(0.10 + 0.25 * r.nextDouble()).add(side.scale((r.nextDouble() - 0.5) * 0.5));
            double s1 = r.nextDouble() * 6.28, s2 = 5 + 4 * r.nextDouble(), knot = 0.50 + 0.22 * r.nextDouble(), w = 0.034 + 0.026 * r.nextDouble();
            float seed = r.nextFloat();
            java.util.function.DoubleFunction<Vec3> line = u -> from.lerp(to, u).add(pull.scale(Math.sin(Math.PI * u)))
                    .add(side.scale(0.045 * Math.sin(s1 + u * s2 + t * 0.05))).add(flat.scale(0.04 * Math.cos(s1 * 2 + u * s2 * 1.3 - t * 0.04)));
            List<Vec3> q = new ArrayList<>();
            for (int s = 0; s <= 28; s++) q.add(line.apply(tail + (head - tail) * s / 28.0));
            float hd = head, tl = tail;
            ribbon(q, u -> {
                double g = tl + (hd - tl) * u, d = (g - knot) / 0.05;
                return w * (0.55 + 0.45 * Math.sin(s1 + g * 21)) * Math.min(1, Math.min(u, 1 - u) * 9 + 0.12) + 0.075 * Math.exp(-d * d);
            }, PALE, seed, 0, force);
            // the branches of the knot
            float grown = mix(0.18f, 0.36f, h) * (1 - mix(0.72f, 0.90f, h));
            if (grown < 0.05f || head < knot) continue;
            Vec3 at0 = line.apply(knot);
            for (int b = 0; b < 4; b++) {
                double g = r.nextDouble() * 6.28, len = (0.28 + 0.34 * r.nextDouble()) * grown, bend = (r.nextDouble() - 0.5) * 0.24;
                Vec3 o = flat.scale(Math.cos(g)).add(side.scale(Math.sin(g))).add(0, (r.nextDouble() - 0.45) * 1.5, 0).normalize();
                List<Vec3> s = new ArrayList<>();
                for (int j = 0; j <= 10; j++) s.add(at0.add(o.scale(len * j / 10.0)).add(0, bend * j * j / 100.0 * grown, 0));
                ribbon(s, u -> 0.062 * Math.pow(1 - u, 1.5) + 0.004, PALE, (seed + 0.2f * b) % 1f, 0, force);
            }
        }
    }

    private static void smoke(Vec3 feet, float t, float force) {
        for (int i = 0; i < 12; i++) {
            float turn = 44 + 3 * (i % 5), at = t + i * 11f;
            int n = (int) (at / turn);
            float h = at / turn - n;
            Random r = chance(4, i, n);
            double g = i * 0.52 + r.nextDouble(), rad = 0.5 + 1.3 * r.nextDouble() + 0.4 * h;
            card(feet.add(Math.cos(g) * rad, 0.25 + 0.55 * h, Math.sin(g) * rad), 1.3 + 1.0 * h, 0, SMOKE, r.nextFloat(), 0, 0.75f * force * Mth.sin((float) Math.PI * h));
        }
    }

    /** The shot, in the world (everybody sees it): great strokes of red thrown round him and back past him. */
    private static void around(Run c, LivingEntity a, Vec3 feet, Vec3 f, Vec3 side, float time) {
        if (!ownEyes(a)) around(c.owner, c.left, feet, f, side, time);
    }

    static void around(int owner, float left, Vec3 feet, Vec3 f, Vec3 side, float time) {
        float h = (time - left) / 13f;
        if (h < 0 || h >= 1) return;
        Vec3 up = side.cross(f).normalize(), mid = feet.add(0, 1.25, 0);
        for (int i = 0; i < 9; i++) {
            Random r = chance(5, i, owner);
            float q = Mth.clamp(h * 1.25f - 0.03f * i, 0f, 1f), head = mix(0f, 0.45f, q), tail = mix(0.22f, 1f, q);
            if (head - tail < 0.02f) continue;
            double g = i * Math.PI * 2 / 9 + 0.5 * r.nextDouble(), rad = 0.9 + 1.5 * r.nextDouble(), len = 3.2 + 2.4 * r.nextDouble(), twist = 1.1 + 0.8 * r.nextDouble();
            List<Vec3> s = new ArrayList<>();
            for (int j = 0; j <= 30; j++) {
                double u = tail + (head - tail) * j / 30.0, w = g + twist * u, out = rad * (0.25 + 1.0 * u);
                s.add(mid.add(f.scale(1.5 - len * u)).add(side.scale(Math.cos(w) * out)).add(up.scale(Math.sin(w) * out)));
            }
            double w = i % 3 == 0 ? 0.13 : 0.30;
            ribbon(s, u -> w * Math.sin(Math.PI * Mth.clamp(0.05 + 0.9 * u, 0, 1)), i % 3 == 0 ? GLASS : STROKE, r.nextFloat(), 0, 1f);
        }
    }

    /** The line of its way, wiped off from behind, a thread of light wound round it. */
    private static void way(Ball b, float time) {
        double gone = b.gone(time);
        float since = b.over >= 0 ? time - b.over : 0, l = Mth.clamp(since / TRACE, 0f, 1f);
        if (gone < 0.05 || l >= 1) return;
        int n = Math.max(2, (int) (gone / (b.path.size() > 2 ? 0.7 : 1.5)));
        List<Vec3> q = new ArrayList<>();
        for (int i = 0; i <= n; i++) q.add(b.at(gone * i / n));
        ribbon(q, u -> 0.16 + 0.42 * Math.min(1, gone * u / 6), WAY, b.seed, l, 1f);
        Vec3 x = b.first.cross(Math.abs(b.first.y) < 0.9 ? UP : new Vec3(1, 0, 0)).normalize(), y = b.first.cross(x);
        double from = Math.max(0, gone - 26);
        for (int i = 0; i < 2; i++) {
            List<Vec3> s = new ArrayList<>();
            int m = Math.max(8, (int) ((gone - from) * 5));
            for (int j = 0; j <= m; j++) {
                double d = from + (gone - from) * j / m, g = d * 1.15 + i * Math.PI + b.seed * 6, rad = (0.30 + 0.45 * l) * Math.min(1, d / 2.5);
                s.add(b.at(d).add(x.scale(Math.cos(g) * rad)).add(y.scale(Math.sin(g) * rad)));
            }
            ribbon(s, u -> 0.20, STROKE, (b.seed + 0.4f * i) % 1f, 0, 1f - l);
        }
    }

    private static void flying(Ball b, float time) {
        if (b.over < 0 || time < b.over) {
            Vec3 p = b.at(b.gone(time));
            if (b.twin) {
                twin(p, time - b.born + 5, 0.19, 0.05);
                return;
            }
            card(p, 2.6, 0, LIGHT, 0, 0, 0.9f);
            card(p, BALL / SHELL * size(b.ult), 0.05, SOLID, 0.3f, 0f, 1f);
            return;
        }
        float l = (time - b.over) / BLAST;
        if (l >= 1 || b.what == GojoShotSystem.OUT) return;
        double k = b.great();
        card(b.end, 7.5 * k, 0.6, LIGHT, 0, 0, 0.9f * (1 - l));
        card(b.end, 5.2 * k, 0.8, BURST, b.seed, l, 1f);
        // glass thrown out of it, bent
        for (int i = 0; i < 11; i++) {
            Random r = chance(6, i, (int) (b.seed * 1000));
            float q = Mth.clamp(l * 1.3f - 0.02f * i, 0f, 1f), head = mix(0f, 0.6f, q), tail = mix(0.25f, 1f, q);
            if (head - tail < 0.02f) continue;
            Vec3 o = unit(r).add(b.normal.scale(0.4)).normalize(), turn = o.cross(unit(r)).normalize().scale(0.9 * k * r.nextDouble());
            double len = (1.9 + 1.5 * r.nextDouble()) * k, w = (0.10 + 0.10 * r.nextDouble()) * k;
            List<Vec3> s = new ArrayList<>();
            for (int j = 0; j <= 14; j++) {
                double u = tail + (head - tail) * j / 14.0;
                s.add(b.end.add(o.scale(len * u)).add(turn.scale(u * u)));
            }
            ribbon(s, u -> w * Math.sin(Math.PI * Mth.clamp(0.04 + 0.92 * u, 0, 1)), GLASS, r.nextFloat(), 0, 1f);
        }
    }

    /** For the test run's log. */
    public static String debug() {
        return "runs=" + ALL.size() + " balls=" + BALLS.size() + " shader=" + (shader != null) + " clock=" + clock + String.format(java.util.Locale.ROOT, " rumble=%.2f", EffectsManager.rumbling());
    }
}
