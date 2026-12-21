package dev.bgblades.client;

import dev.bgblades.BGBlades;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The camera of the abilities, in third person: an invisible stand placed every frame. It can go round him as the shot
 * of the move says (beginOrbit, CineCam), or stand and look where a film tells it to (film); then it goes back to him.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class CamLock {
    private static final double DISTANCE = 4.0;
    /** Never longer than this (ticks), whatever happens to the END message. */
    private static final int MAX_TICKS = 200;

    private static ArmorStand cam;
    private static Entity prev;
    private static CameraType prevType;
    private static float yaw, pitch;
    private static boolean front;
    private static int age;
    /** A fixed shot (the counter's cut): where the camera stands, what it looks at, for how long; whether the lock
     *  was taken only for it (then it ends with it). */
    private static Vec3 shotAt, shotLook;
    /** A shot that moves: asked every frame where the camera stands and what it looks at (0.68). */
    private static java.util.function.Function<Float, Vec3[]> film;
    private static int shotTicks;
    private static boolean shotOnly;

    /** 0.65: Seiran's abilities: the camera goes round him as the shot says (CineCam), round a point that follows him
     *  softly; its yaw eases to orbitYaw (toward the target). */
    private static boolean orbit;
    private static float orbitYaw;
    private static Vec3 focus;
    private static long focusAt;

    private CamLock() {}

    /** With his own eye height: the game eases the camera's height from one entity's to the next, a jolt at the end of every film (0.85). */
    private static ArmorStand stand(Minecraft mc) {
        return new ArmorStand(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ()) {
            @Override
            protected float getStandingEyeHeight(net.minecraft.world.entity.Pose pose, net.minecraft.world.entity.EntityDimensions size) {
                return 1.62f;
            }
        };
    }

    public static boolean active() {
        return cam != null;
    }

    /** The move started (his own client): lock the camera's angle as it is now, if he is in third person. */
    public static void begin(Minecraft mc) {
        if (cam != null || mc.player == null || mc.level == null) return;
        CameraType type = mc.options.getCameraType();
        if (type.isFirstPerson() || mc.getCameraEntity() != mc.player) return;
        front = type.isMirrored();
        yaw = mc.player.getViewYRot(1f);
        pitch = mc.player.getViewXRot(1f);
        prev = mc.getCameraEntity();
        prevType = type;
        cam = stand(mc);
        cam.setInvisible(true);
        cam.noPhysics = true;
        age = 0;
        place(mc, 1f);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(cam);
    }

    /** The same, with the camera moved round him by the move's shot. Third person from behind only. */
    public static void beginOrbit(Minecraft mc, float towards) {
        if (cam != null || mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK
                || !dev.bgblades.config.CombatConfig.get().cinematicCamera) return;
        orbit = true;
        orbitYaw = towards;
        focus = null;
        begin(mc);
        if (cam == null) orbit = false;
    }

    /** The end of a move that took the camera with beginOrbit (nobody else's lock is touched). */
    public static void stopOrbit(Minecraft mc) {
        if (orbit) stop(mc);
    }

    /** A cut to a fixed shot for a few ticks (any camera mode), then back to how it was. */
    public static void cinema(Minecraft mc, Vec3 at, Vec3 look, int ticks) {
        if (mc.player == null || mc.level == null) return;
        if (cam == null) {
            begin(mc);
            if (cam == null) {
                // first person: take the camera anyway, just for the shot
                yaw = mc.player.getViewYRot(1f);
                pitch = mc.player.getViewXRot(1f);
                front = false;
                prev = mc.getCameraEntity();
                prevType = mc.options.getCameraType();
                cam = stand(mc);
                cam.setInvisible(true);
                cam.noPhysics = true;
                age = 0;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.setCameraEntity(cam);
            }
            shotOnly = true;
        }
        film = null;
        shotAt = at;
        shotLook = look;
        shotTicks = ticks;
        place(mc, 1f);
    }

    /** The same with a camera that moves: 'shot' gives {where it stands, what it looks at} every frame. */
    public static void film(Minecraft mc, java.util.function.Function<Float, Vec3[]> shot, int ticks) {
        Vec3[] s = shot.apply(0f);
        cinema(mc, s[0], s[1], ticks);
        film = shot;
    }

    /** The view a film took the camera from (the one now if there is none). */
    public static CameraType typeBefore(Minecraft mc) {
        return cam != null && prevType != null ? prevType : mc.options.getCameraType();
    }

    /** 0.85: how the game itself would look at him now in that view: {yaw, pitch} of the camera and how far behind his eyes it is. */
    public static float[] home(Minecraft mc, CameraType type, float partial) {
        float y = mc.player.getViewYRot(partial), p = mc.player.getViewXRot(partial);
        if (type.isFirstPerson()) return new float[]{y, p, 0f};
        if (type.isMirrored()) {
            y += 180f;
            p = -p;
        }
        Vec3 eye = mc.player.getEyePosition(partial), want = eye.subtract(Vec3.directionFromRotation(p, y).scale(DISTANCE));
        HitResult hit = mc.level.clip(new ClipContext(eye, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return new float[]{y, p, hit.getType() == HitResult.Type.MISS ? (float) DISTANCE : (float) Math.max(0.3, hit.getLocation().distanceTo(eye) - 0.2)};
    }

    /** Whether one of those is running. */
    public static boolean filming() {
        return cam != null && film != null && shotTicks > 0;
    }

    /** The move is over: the camera back to normal. */
    public static void stop(Minecraft mc) {
        if (cam == null) return;
        if (mc.getCameraEntity() == cam) mc.setCameraEntity(prev != null && !prev.isRemoved() ? prev : mc.player);
        if (prevType != null) mc.options.setCameraType(prevType);
        cam = null;
        prev = null;
        orbit = false;
        focus = null;
        shotTicks = 0;
        shotOnly = false;
        film = null;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !Minecraft.getInstance().isPaused()) tick(Minecraft.getInstance());
    }

    private static void tick(Minecraft mc) {
        if (cam == null) return;
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || ++age > MAX_TICKS && shotTicks <= 0 || mc.getCameraEntity() != cam) {
            stop(mc);
            return;
        }
        if (shotTicks > 0 && --shotTicks == 0 && shotOnly) stop(mc);
    }

    /** Behind (or, in the front view, in front of) his eyes along the locked angle, pulled in before a wall. */
    private static void place(Minecraft mc, float partial) {
        if (cam == null || mc.player == null || mc.level == null) return;
        if (shotTicks > 0 && shotAt != null) {
            if (film != null) {
                Vec3[] s = film.apply(partial);
                shotAt = s[0];
                shotLook = s[1];
            }
            Vec3 d = shotLook.subtract(shotAt);
            float sy = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            float sp = (float) (-Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
            double y0 = shotAt.y - cam.getEyeHeight();
            cam.setPos(shotAt.x, y0, shotAt.z);
            cam.xo = cam.xOld = shotAt.x;
            cam.yo = cam.yOld = y0;
            cam.zo = cam.zOld = shotAt.z;
            cam.setYRot(sy);
            cam.yRotO = sy;
            cam.setYHeadRot(sy);
            cam.yHeadRotO = sy;
            cam.setXRot(sp);
            cam.xRotO = sp;
            return;
        }
        Vec3 eye = mc.player.getEyePosition(partial);
        float yaw = CamLock.yaw, pitch = CamLock.pitch;
        double distance = DISTANCE;
        if (orbit) {
            long now = System.nanoTime();
            float dt = focus == null ? 0f : Math.min(4f, (now - focusAt) / 5.0e7f);
            focusAt = now;
            yaw += Mth.wrapDegrees(orbitYaw - yaw) * (1f - (float) Math.exp(-0.35f * dt));
            CamLock.yaw = yaw;
            // round a point between him and his target, the more so the more it is seen from the side
            float turn = CineCam.orbitTurn(), aside = Math.min(1f, Math.abs(turn) / 40f);
            Vec3 aim = eye.add(Vec3.directionFromRotation(0, orbitYaw).scale(0.9 * aside)).add(0, -0.25 * aside, 0);
            focus = focus == null || focus.distanceToSqr(aim) > 36 ? aim : focus.lerp(aim, 1 - Math.exp(-0.6 * dt));
            // never through a wall between him and that point
            if (mc.level.clip(new ClipContext(eye, focus, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType()
                    == HitResult.Type.MISS) eye = focus;
            yaw += turn;
            pitch = Mth.clamp(pitch + CineCam.orbitRise(), -60f, 80f);
            distance *= CineCam.orbitDist();
        }
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        Vec3 want = front ? eye.add(look.scale(distance)) : eye.subtract(look.scale(distance));
        HitResult hit = mc.level.clip(new ClipContext(eye, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        Vec3 at = want;
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3 d = want.subtract(eye);
            double len = hit.getLocation().distanceTo(eye);
            at = eye.add(d.normalize().scale(Math.max(0.3, len - 0.2)));
        }
        float cy = front ? yaw + 180f : yaw, cp = front ? -pitch : pitch;
        double y = at.y - cam.getEyeHeight();
        cam.setPos(at.x, y, at.z);
        cam.xo = cam.xOld = at.x;
        cam.yo = cam.yOld = y;
        cam.zo = cam.zOld = at.z;
        cam.setYRot(cy);
        cam.yRotO = cy;
        cam.setYHeadRot(cy);
        cam.yHeadRotO = cy;
        cam.setXRot(cp);
        cam.xRotO = cp;
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        CineCam.frame(event.renderTickTime);
        if (cam == null) return;
        place(Minecraft.getInstance(), event.renderTickTime);
    }

    /** His own name is not written over him while the camera is off him. */
    @SubscribeEvent
    public static void onNameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        if (cam != null && event.getEntity() == Minecraft.getInstance().player) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    /** No first-person hand while the stand is the camera. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (cam != null) event.setCanceled(true);
    }
}
