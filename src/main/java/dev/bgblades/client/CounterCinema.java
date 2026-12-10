package dev.bgblades.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.bgblades.BGBlades;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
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
 * The counter's final as a film, for the one who countered (and the white flash for the one countered too):
 * <ol>
 *   <li>a white flash as the blow is caught;</li>
 *   <li>a low shot from the left, both of them in profile against the sky, the body held up by the face;</li>
 *   <li>close on both faces;</li>
 *   <li>close on the held face, from beside the demon's head;</li>
 *   <li>the blade coming out through the skull in slow motion, seen as an x-ray: the blade crossing the skull, the
 *       bone cracking round where it goes in and comes out;</li>
 *   <li>the head flying off and the body dropping, seen wide from the left.</li>
 * </ol>
 * Black bars top and bottom the whole time; the hud and the hand are hidden. Times are in ticks after the grab;
 * the cut is at counterFinalCutTick.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class CounterCinema {
    private static final ResourceLocation BG = new ResourceLocation(BGBlades.MOD_ID, "textures/gui/xray_bg.png");
    private static final ResourceLocation SKULL = new ResourceLocation(BGBlades.MOD_ID, "textures/gui/xray_skull.png");
    private static final ResourceLocation BLADE = new ResourceLocation(BGBlades.MOD_ID, "textures/gui/xray_blade.png");
    private static final ResourceLocation CRACKS = new ResourceLocation(BGBlades.MOD_ID, "textures/gui/xray_cracks.png");
    private static final int TW = 512, TH = 288;

    /** The shots, in ticks after the grab. */
    static final float SHOT_B = 18f, SHOT_C = 32f, BLEND = 9f;

    private static ArmorStand cam;
    private static Entity prev;
    private static CameraType prevType;
    private static int ownerId = -1, targetId = -1;
    private static long ticks, start = -1, flashAt = -1, cutAt = -1;
    private static Vec3 base, fwd, left;
    private static Vec3 targetFace;

    private CounterCinema() {}

    /** First moment the x-ray shows, in ticks after the grab. */
    static float xrayStart() {
        return CombatConfig.get().counterFinalCutTick - 38f;
    }

    /** 0..1 -> 0..1, flat at both ends (no start nor stop is ever sudden). */
    private static float ease(float k) {
        k = Mth.clamp(k, 0f, 1f);
        return k * k * k * (k * (k * 6f - 15f) + 10f);
    }

    public static boolean active() {
        return cam != null;
    }

    /** The blow was caught (and the final follows): the white flash, and the film for the one who countered. */
    static void begin(Minecraft mc, Entity owner, Entity target, boolean film) {
        flashAt = ticks;
        if (!film || mc.level == null || cam != null) return;
        ownerId = owner.getId();
        targetId = target.getId();
        start = ticks;
        cutAt = -1;
        base = owner.position();
        Vec3 to = new Vec3(target.getX() - owner.getX(), 0, target.getZ() - owner.getZ());
        fwd = to.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, owner.getYRot()) : to.normalize();
        left = new Vec3(fwd.z, 0, -fwd.x);
        targetFace = target.position().add(0, target.getEyeHeight(), 0);
        prev = mc.getCameraEntity();
        prevType = mc.options.getCameraType();
        cam = new ArmorStand(mc.level, base.x, base.y, base.z);
        cam.setInvisible(true);
        place(mc, 0f);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(cam);
    }

    /** The head is off: the wide shot to finish. */
    static void cut() {
        cutAt = ticks;
    }

    static void stop(Minecraft mc) {
        if (cam == null) return;
        if (mc.getCameraEntity() == cam) mc.setCameraEntity(prev != null && !prev.isRemoved() ? prev : mc.player);
        if (prevType != null) mc.options.setCameraType(prevType);
        cam = null;
        prev = null;
        start = -1;
    }

    static void tick(Minecraft mc) {
        ticks++;
        if (cam == null) return;
        float endAfterCut = CombatConfig.get().counterFinalEndTicks;
        if (mc.player == null || mc.level == null || ticks - start > CombatConfig.get().counterFinalCutTick + 60
                || (cutAt >= 0 && ticks - cutAt > endAfterCut)) stop(mc);
    }

    // ================================================================== the camera
    private static Vec3[] shot(int i) {
        Vec3 face = base.add(0, 1.62, 0);
        Vec3 mid = face.lerp(targetFace, 0.5);
        return switch (i) {
            // 1: low on the left, looking up at both of them
            case 0 -> new Vec3[]{base.add(fwd.scale(0.4)).add(left.scale(3.1)).add(0, 0.3, 0), mid.add(0, 0.1, 0)};
            // 2: close on both faces, from the left
            case 1 -> new Vec3[]{mid.add(left.scale(1.25)).add(fwd.scale(-0.05)).add(0, 0.02, 0), mid};
            // 3: close on the held face, from behind the demon's right shoulder (his head is turned to the left, the
            // forehead blade with it: nothing in the way on this side)
            case 2 -> new Vec3[]{targetFace.add(fwd.scale(-1.25)).add(left.scale(-0.85)).add(0, 0.05, 0), targetFace.add(0, -0.05, 0)};
            // 4: wide from the left, the head flying and the body falling
            default -> new Vec3[]{base.add(left.scale(4.4)).add(fwd.scale(1.5)).add(0, 1.4, 0), base.add(fwd.scale(1.4)).add(0, 0.7, 0)};
        };
    }

    /** The slow move inside each shot, eased over its length: rising and pushing in, sliding, pushing in, pulling back. */
    private static Vec3 drift(Vec3 eye, int shot, float shotAge) {
        return switch (shot) {
            case 0 -> eye.add(left.scale(-0.45 * ease(shotAge / SHOT_B))).add(0, 0.18 * ease(shotAge / SHOT_B), 0);
            case 1 -> eye.add(fwd.scale(0.22 * ease(shotAge / (SHOT_C - SHOT_B))));
            case 2 -> eye.add(fwd.scale(0.35 * ease(shotAge / 50f)));
            default -> eye.add(left.scale(0.9 * ease(shotAge / 30f))).add(0, 0.35 * ease(shotAge / 30f), 0);
        };
    }

    private static int shotAt(float age, float sinceCut) {
        if (sinceCut >= 0) return 3;
        return age < SHOT_B ? 0 : age < SHOT_C ? 1 : 2;
    }

    private static void place(Minecraft mc, float partial) {
        if (cam == null) return;
        Entity t = mc.level == null ? null : mc.level.getEntity(targetId);
        if (t != null && cutAt < 0) targetFace = t.getPosition(partial).add(0, t.getEyeHeight(), 0);
        float age = ticks - start + partial;
        float sinceCut = cutAt < 0 ? -1f : ticks - cutAt + partial;
        int i = shotAt(age, sinceCut);
        Vec3[] now = shot(i);
        float shotAge = i == 0 ? age : i == 1 ? age - SHOT_B : i == 2 ? age - SHOT_C : sinceCut;
        Vec3 eye = drift(now[0], i, shotAge);
        Vec3 look = now[1];
        // each shot glides out of the last one (it keeps drifting while it does), never a cut
        if (i > 0 && shotAge < BLEND) {
            Vec3[] was = shot(i - 1);
            float prevAge = i == 1 ? age : i == 2 ? age - SHOT_B : age - SHOT_C;
            float k = ease(shotAge / BLEND);
            eye = drift(was[0], i - 1, prevAge).lerp(eye, k);
            look = was[1].lerp(look, k);
        }
        // a breath of hand-held life on the aim, slow and small
        double breath = (ticks + partial) * 0.05;
        look = look.add(Math.sin(breath * 1.3) * 0.012, Math.sin(breath * 1.7 + 1.0) * 0.010, Math.cos(breath * 1.1) * 0.012);
        Vec3 d = look.subtract(eye);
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
        if (event.phase != TickEvent.Phase.START || cam == null) return;
        place(Minecraft.getInstance(), event.renderTickTime);
    }

    // ================================================================== the screen
    /** During the film: no hud. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (cam != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (cam != null) event.setCanceled(true);
    }

    /** No name tags over their heads in the film. */
    @SubscribeEvent
    public static void onNameTag(net.minecraftforge.client.event.RenderNameTagEvent event) {
        if (cam != null) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        GuiGraphics g = event.getGuiGraphics();
        float partial = event.getPartialTick();
        int w = g.guiWidth(), h = g.guiHeight();
        if (cam != null) {
            float age = ticks - start + partial;
            float x0 = xrayStart(), x1 = CombatConfig.get().counterFinalCutTick;
            if (cutAt < 0 && age >= x0 - 1f) xray(g, w, h, age - x0, x1 - x0);
            // the black bars of the film
            int bar = Math.round(h * 0.11f);
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        // the white flash: full at once, gone in six ticks
        if (flashAt >= 0) {
            float a = 1f - (ticks - flashAt + partial) / 6f;
            if (a <= 0f) flashAt = -1;
            else g.fill(0, 0, w, h, ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | 0xFFFFFF);
        }
    }

    /**
     * The x-ray: k ticks since it came on, of len. The picture comes in with a flash; the blade slides in slowly from
     * the right (the hand) across the skull and out of the back of it; the cracks open as it goes through; the whole
     * thing shudders when the bone gives; a white flash as it ends.
     */
    private static void xray(GuiGraphics g, int w, int h, float k, float len) {
        // in and out softly; the whole of it eased, drawn at sub-pixel positions (slow moves never step)
        float a = Math.min(ease(k / 4f), ease((len - k) / 3f));
        if (a <= 0f) return;
        float pAll = Mth.clamp(k / len, 0f, 1f);
        // the blade: from off the right edge (the hand side), slowly, faster through the middle, settling at its place
        float p = ease(Mth.clamp((k - 2f) / (len - 9f), 0f, 1f));
        float bladeX = (1f - p) * TW * 0.78f;
        // the bone gives as it goes through: the cracks open with it, the picture shudders and settles
        float crack = ease((p - 0.3f) / 0.55f);
        float hit = (float) Math.sin(Math.PI * Mth.clamp((p - 0.3f) / 0.6f, 0f, 1f));
        double tt = k * 0.9;
        float shX = (float) (Math.sin(tt * 2.3) + 0.6 * Math.sin(tt * 5.1 + 1.3)) * 1.6f * hit;
        float shY = (float) (Math.cos(tt * 2.9 + 0.4) + 0.5 * Math.sin(tt * 4.3)) * 1.1f * hit;
        // a slow push in on the skull for the whole of it
        float cover = Math.max(w / (float) TW, h / (float) TH);
        float sc = cover * (1.0f + 0.12f * ease(pAll));
        float px = (w - TW * sc) / 2f, py = (h - TH * sc) / 2f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(px, py, 0);
        pose.scale(sc, sc, 1f);
        RenderSystem.setShaderColor(1f, 1f, 1f, a);
        g.blit(BG, 0, 0, TW, TH, 0, 0, TW, TH, TW, TH);
        pose.translate(shX, shY, 0);
        g.blit(SKULL, 0, 0, TW, TH, 0, 0, TW, TH, TW, TH);
        if (crack > 0f) {
            RenderSystem.setShaderColor(1f, 1f, 1f, a * crack);
            g.blit(CRACKS, 0, 0, TW, TH, 0, 0, TW, TH, TW, TH);
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, a);
        pose.pushPose();
        pose.translate(bladeX, 0, 0);
        g.blit(BLADE, 0, 0, TW, TH, 0, 0, TW, TH, TW, TH);
        pose.popPose();
        pose.popPose();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
        // a soft white bloom when it comes on and when it goes
        float flash = Math.max(1f - ease(k / 3f), 1f - ease((len - k) / 3f));
        if (flash > 0.004f) g.fill(0, 0, w, h, ((int) (Mth.clamp(flash, 0f, 1f) * 190) << 24) | 0xFFFFFF);
    }

    /** Test log. */
    public static String debug() {
        return "cinema=" + (cam != null) + " start=" + start + " cutAt=" + cutAt + " ticks=" + ticks;
    }

    public static void clear() {
        stop(Minecraft.getInstance());
        flashAt = -1;
    }
}
