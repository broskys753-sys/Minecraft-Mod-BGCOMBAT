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
    static final float SHOT_B = 20f, SHOT_C = 38f, BLEND = 3f;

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
        return CombatConfig.get().counterFinalCutTick - 28f;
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
        // each shot drifts a little while it lasts
        float shotAge = i == 0 ? age : i == 1 ? age - SHOT_B : i == 2 ? age - SHOT_C : sinceCut;
        Vec3 eye = now[0].add(fwd.scale(Math.min(shotAge, 30f) * (i == 3 ? -0.02 : 0.008)));
        Vec3 look = now[1];
        // the first ticks of a shot come quickly from the last one
        if (i > 0 && shotAge < BLEND) {
            Vec3[] was = shot(i - 1);
            float k = shotAge / BLEND;
            k = k * k * (3 - 2 * k);
            eye = was[0].lerp(eye, k);
            look = was[1].lerp(look, k);
        }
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
        float in = Mth.clamp(k / 3f, 0f, 1f);
        float out = Mth.clamp((len - k) / 2f, 0f, 1f);
        float a = Math.min(in, out);
        if (a <= 0f) return;
        // the picture fills the screen (cover), the skull in the middle
        float scale = Math.max(w / (float) TW, h / (float) TH);
        int pw = Math.round(TW * scale), ph = Math.round(TH * scale);
        int px = (w - pw) / 2, py = (h - ph) / 2;
        // the blade: from off the right edge to its place, slowly (ease out) through most of the shot
        float p = Mth.clamp((k - 2f) / (len - 8f), 0f, 1f);
        p = 1f - (1f - p) * (1f - p);
        int bladeX = Math.round((1f - p) * pw * 0.75f);
        // the bone gives as the blade reaches the back of the skull: cracks open, the picture shudders
        float crack = Mth.clamp((p - 0.35f) / 0.5f, 0f, 1f);
        int shake = crack > 0f && crack < 1f ? Math.round((float) Math.sin((k) * 9.0) * 3f * scale * (1f - crack * 0.5f)) : 0;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, a);
        g.blit(BG, px, py, pw, ph, 0, 0, TW, TH, TW, TH);
        g.blit(SKULL, px + shake, py, pw, ph, 0, 0, TW, TH, TW, TH);
        if (crack > 0f) {
            RenderSystem.setShaderColor(1f, 1f, 1f, a * crack);
            g.blit(CRACKS, px + shake, py, pw, ph, 0, 0, TW, TH, TW, TH);
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, a);
        g.blit(BLADE, px + shake + bladeX, py, pw, ph, 0, 0, TW, TH, TW, TH);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
        // a white flash when it comes on and when it goes
        float flash = Math.max(1f - k / 2f, 1f - (len - k) / 2f);
        if (flash > 0f) g.fill(0, 0, w, h, ((int) (Mth.clamp(flash, 0f, 1f) * 200) << 24) | 0xFFFFFF);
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
