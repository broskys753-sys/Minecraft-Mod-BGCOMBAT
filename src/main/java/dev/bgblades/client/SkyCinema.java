package dev.bgblades.client;

import dev.bgblades.BGBlades;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The sky skewer's final as a film, for the one who kicks (and the one kicked, if a player): from the side and from
 * below, with black bars, the knees drawn up and the feet going into the body lying on the filaments - in slow
 * motion, the camera creeping closer; then a white flash, full speed, and the view whips down after the body to the
 * ground as it hits; a moment on the crater, and back.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SkyCinema {
    private static ArmorStand cam;
    private static Entity prev;
    private static CameraType prevType;
    private static int ownerId = -1, targetId = -1;
    private static long ticks, start, releaseAt = -1, impactAt = -1;
    private static Vec3 anchor, fwd;
    private static Vec3 lookNow;

    private SkyCinema() {}

    public static boolean active() {
        return cam != null;
    }

    static void begin(Minecraft mc, Entity owner, Entity target) {
        if (cam != null || mc.level == null) return;
        ownerId = owner.getId();
        targetId = target == null ? -1 : target.getId();
        start = ticks;
        releaseAt = -1;
        impactAt = -1;
        anchor = owner.position();
        float yaw = owner.getYRot() * Mth.DEG_TO_RAD;
        fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        lookNow = anchor.add(0, -0.15, 0);
        prev = mc.getCameraEntity();
        prevType = mc.options.getCameraType();
        cam = new ArmorStand(mc.level, anchor.x, anchor.y, anchor.z);
        cam.setInvisible(true);
        place(mc, 0f);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(cam);
    }

    static void released() {
        if (cam != null && releaseAt < 0) releaseAt = ticks;
    }

    static void impacted() {
        if (cam != null && impactAt < 0) impactAt = ticks;
    }

    static void stop(Minecraft mc) {
        if (cam == null) return;
        if (mc.getCameraEntity() == cam) mc.setCameraEntity(prev != null && !prev.isRemoved() ? prev : mc.player);
        if (prevType != null) mc.options.setCameraType(prevType);
        cam = null;
        prev = null;
    }

    static void tick(Minecraft mc) {
        ticks++;
        if (cam == null) return;
        // the film keeps the camera (whatever took it away meanwhile)
        if (mc.getCameraEntity() != cam && mc.player != null) {
            Entity now = mc.getCameraEntity();
            if (now != null && now != prev) prev = now;
            mc.setCameraEntity(cam);
        }
        if (mc.level == null || mc.player == null || ticks - start > 20L * 6
                || (impactAt >= 0 && ticks - impactAt > 16) || (releaseAt >= 0 && impactAt < 0 && ticks - releaseAt > 40)) stop(mc);
    }

    /** From the side and below, creeping closer through the slow motion; after the release, the look follows the body down. */
    private static void place(Minecraft mc, float partial) {
        if (cam == null || mc.level == null) return;
        float age = ticks - start + partial;
        float k = Mth.clamp(age / 30f, 0f, 1f);
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 eye = anchor.add(right.scale(5.0 - 1.2 * k)).add(fwd.scale(1.2 - 0.9 * k)).add(0, -1.6 + 0.3 * k, 0);
        Vec3 want = anchor.add(0, -0.15, 0);
        Entity t = targetId >= 0 ? mc.level.getEntity(targetId) : null;
        if (releaseAt >= 0 && t != null) want = t.getPosition(partial).add(0, 0.6, 0);
        // the look whips after it fast once it goes, smooth before
        float blend = releaseAt >= 0 ? 0.55f : 0.25f;
        lookNow = lookNow.lerp(want, blend);
        Vec3 d = lookNow.subtract(eye);
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        double y = eye.y - cam.getEyeHeight();
        cam.setPos(eye.x, y, eye.z);
        cam.xo = cam.xOld = eye.x;
        cam.yo = cam.yOld = y;
        cam.zo = cam.zOld = eye.z;
        cam.setYRot(yaw);
        cam.yRotO = yaw;
        cam.setYHeadRot(yaw);
        cam.yHeadRotO = yaw;
        cam.setXRot(pitch);
        cam.xRotO = pitch;
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START && cam != null) place(Minecraft.getInstance(), event.renderTickTime);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (cam != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (cam != null) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onNameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        if (cam != null) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    /** The black bars, and the white flash when the slow motion breaks. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGui(RenderGuiEvent.Post event) {
        if (cam == null) return;
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float partial = event.getPartialTick();
        float in = Mth.clamp((ticks - start + partial) / 4f, 0f, 1f);
        int bar = Math.round(h * 0.11f * in);
        if (impactAt >= 0) bar = Math.round(bar * Mth.clamp(1f - (ticks - impactAt + partial - 10f) / 6f, 0f, 1f));
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        if (releaseAt >= 0) {
            float f = 1f - (ticks - releaseAt + partial) / 4f;
            if (f > 0f) g.fill(0, 0, w, h, ((int) (Mth.clamp(f, 0f, 1f) * 200) << 24) | 0xFFFFFF);
        }
    }

    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        stop(mc);
    }
}
