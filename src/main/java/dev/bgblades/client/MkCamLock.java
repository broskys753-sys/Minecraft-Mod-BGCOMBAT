package dev.bgblades.client;

import dev.bgblades.BGBlades;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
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
 * Malakor's ability 1, in third person: for the whole move the camera keeps the angle (yaw and pitch) it had the
 * moment he started it - however he is turned and placed (the teleports behind the target, on its shoulders, the
 * fall) - while it still follows him: it stays at the usual third-person distance from his eyes, along that fixed
 * angle (pulled in where a wall is in the way). An invisible stand is the camera meanwhile, placed every frame.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class MkCamLock {
    private static final double DISTANCE = 4.0;
    /** Never longer than this (ticks), whatever happens to the END message. */
    private static final int MAX_TICKS = 200;

    private static ArmorStand cam;
    private static Entity prev;
    private static CameraType prevType;
    private static float yaw, pitch;
    private static boolean front;
    private static int age;

    private MkCamLock() {}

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
        cam = new ArmorStand(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ());
        cam.setInvisible(true);
        cam.noPhysics = true;
        age = 0;
        place(mc, 1f);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(cam);
    }

    /** The move is over: the camera back to normal. */
    public static void stop(Minecraft mc) {
        if (cam == null) return;
        if (mc.getCameraEntity() == cam) mc.setCameraEntity(prev != null && !prev.isRemoved() ? prev : mc.player);
        if (prevType != null) mc.options.setCameraType(prevType);
        cam = null;
        prev = null;
    }

    static void tick(Minecraft mc) {
        if (cam == null) return;
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || ++age > MAX_TICKS || mc.getCameraEntity() != cam) stop(mc);
    }

    /** Behind (or, in the front view, in front of) his eyes along the locked angle, pulled in before a wall. */
    private static void place(Minecraft mc, float partial) {
        if (cam == null || mc.player == null || mc.level == null) return;
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        Vec3 want = front ? eye.add(look.scale(DISTANCE)) : eye.subtract(look.scale(DISTANCE));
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
        // the eye gouge's turn, drawn in step on both bodies (before the camera follows him)
        ClientMkStrike.syncFrame(event.renderTickTime);
        if (cam == null) return;
        place(Minecraft.getInstance(), event.renderTickTime);
    }

    /** No first-person hand while the stand is the camera. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (cam != null) event.setCanceled(true);
    }
}
