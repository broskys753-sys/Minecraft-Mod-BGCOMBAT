package dev.bgcombat.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.bgcombat.BGCombat;
import dev.bgcombat.combat.SlamSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Method;

/**
 * The Explosive Descent's cinematic, on the attacker's own client: a sequence of camera shots on the move's clock
 * (the camera is moved and aimed every frame from ComputeCameraAngles; Camera.setPosition through reflection),
 * letterbox bars, white flashes and the 2D cutscene (original art: a white fighter silhouette, a burning beast
 * behind it whose eyes light up). The HUD is hidden meanwhile.
 */
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CinematicCamera {
    private static final ResourceLocation BG = new ResourceLocation(BGCombat.MOD_ID, "textures/gui/cine_bg.png");
    private static final ResourceLocation BEAST = new ResourceLocation(BGCombat.MOD_ID, "textures/gui/cine_beast.png");
    private static final ResourceLocation EYES = new ResourceLocation(BGCombat.MOD_ID, "textures/gui/cine_eyes.png");
    private static final ResourceLocation FIGHTER = new ResourceLocation(BGCombat.MOD_ID, "textures/gui/cine_fighter.png");

    private static boolean active;
    private static long start;
    private static int attackerId = -1, targetId = -1;
    private static Vec3 a0 = Vec3.ZERO;
    private static float yaw;
    private static CameraType savedType;
    private static Method setPosition;
    private static boolean reflectFailed;
    /** Smoothed chase point (the flying target). */
    private static Vec3 chase;

    private CinematicCamera() {}

    public static boolean isActive() {
        return active;
    }

    public static void begin(long startTick, int attacker, int target, Vec3 origin, float facing) {
        Minecraft mc = Minecraft.getInstance();
        if (!active) savedType = mc.options.getCameraType();
        active = true;
        start = startTick;
        attackerId = attacker;
        targetId = target;
        a0 = origin;
        yaw = facing;
        chase = null;
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    public static void stop() {
        if (!active) return;
        active = false;
        Minecraft mc = Minecraft.getInstance();
        if (savedType != null) mc.options.setCameraType(savedType);
        savedType = null;
    }

    private static float time(float partial) {
        return (ClientSlam.ticks() - start) + partial;
    }

    // ================================================================== the shots
    private static Vec3 lerpPos(LivingEntity e, float partial) {
        return new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
    }

    private static double sm(double k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static Vec3 right(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    /** {camera position, point looked at} at time t. */
    private static Vec3[] shot(float t, LivingEntity att, LivingEntity tgt, float partial) {
        Vec3 A = lerpPos(att, partial);
        Vec3 T = tgt != null ? lerpPos(tgt, partial) : A.add(SlamSystem.fwd(yaw).scale(3));
        Vec3 F = SlamSystem.fwd(yaw);
        Vec3 R = right(F);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 d = new Vec3(T.x - A.x, 0, T.z - A.z);
        Vec3 D = d.lengthSqr() < 1e-4 ? F : d.normalize();
        Vec3 RD = right(D);
        if (t < 24) {
            double k = sm(t / 24.0);
            return new Vec3[]{A.add(up.scale(1.9 - 0.2 * k)).add(F.scale(-(3.4 - 0.9 * k))).add(R.scale(0.9)), A.add(F.scale(4)).add(up.scale(1.0))};
        }
        if (t < 44) {
            double k = sm((t - 24) / 20.0);
            return new Vec3[]{a0.add(F.scale(6.0 - 0.8 * k)).add(R.scale(4.0 - 7.0 * k)).add(up.scale(0.7 + 0.6 * k)), a0.add(up.scale(1.6 + 2.2 * k))};
        }
        if (t < SlamSystem.T_CATCH) {
            double k = sm((t - 44) / 12.0);
            return new Vec3[]{a0.add(F.scale(5.5)).add(R.scale(1.6)).add(up.scale(0.4)), a0.add(up.scale(4.2 + 0.6 * k))};
        }
        if (t < SlamSystem.T_BURST) {
            double k = (t - SlamSystem.T_CATCH) / 10.0;
            return new Vec3[]{A.add(up.scale(1.7)).add(F.scale(1.6 - 0.2 * k)).add(R.scale(1.7 - 0.3 * k)), A.add(F.scale(0.6)).add(up.scale(1.6))};
        }
        if (t < 74) {
            return new Vec3[]{a0.add(up.scale(4.0)).add(F.scale(-5.0)).add(R.scale(5.0)), a0.add(up.scale(2.0)).add(F.scale(2.5))};
        }
        if (t < 98) {
            if (chase == null) chase = T;
            chase = chase.lerp(T, 0.25);
            return new Vec3[]{chase.add(F.scale(-4.2)).add(up.scale(1.8)).add(R.scale(1.1)), chase.add(up.scale(0.7))};
        }
        if (t < SlamSystem.T_RUSH) {
            return new Vec3[]{T.add(R.scale(4.5)).add(up.scale(1.4)).add(F.scale(-0.6)), T.add(up.scale(0.9))};
        }
        if (t < SlamSystem.T_ARRIVE) {
            Vec3 toA = D.scale(-1);
            return new Vec3[]{T.add(up.scale(2.0)).add(toA.scale(-1.1)).add(right(toA).scale(0.7)), A.add(up.scale(1.2))};
        }
        if (t < SlamSystem.T_PUNCH) {
            double k = sm((t - SlamSystem.T_ARRIVE) / 23.0);
            return new Vec3[]{A.add(up.scale(1.55)).add(D.scale(1.9 - 0.5 * k)).add(RD.scale(0.75 - 0.2 * k)), A.add(up.scale(1.45)).add(D.scale(0.2))};
        }
        if (t < SlamSystem.T_CUT1) {
            Vec3 mid = A.lerp(T, 0.5);
            return new Vec3[]{mid.add(up.scale(1.5)).add(RD.scale(2.6)), mid.add(up.scale(1.45))};
        }
        if (t < SlamSystem.T_FINAL) {
            return new Vec3[]{T.add(up.scale(1.7)).add(D.scale(1.3)).add(RD.scale(0.35)), A.add(up.scale(1.5))};
        }
        Vec3[] wide = {A.add(up.scale(2.4)).add(D.scale(-3.0)).add(RD.scale(1.6)), T.add(up.scale(0.5))};
        if (t < 226) return wide;
        // back to the player's own view
        double k = sm((t - 226) / 14.0);
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 look = eye.add(mc.player.getViewVector(partial).scale(5));
        return new Vec3[]{wide[0].lerp(eye.add(mc.player.getViewVector(partial).scale(-4)).add(0, 0.3, 0), k), wide[1].lerp(look, k)};
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(attackerId) instanceof LivingEntity att)) {
            stop();
            return;
        }
        LivingEntity tgt = targetId >= 0 && mc.level.getEntity(targetId) instanceof LivingEntity l ? l : null;
        float partial = (float) event.getPartialTick();
        float t = time(partial);
        if (t >= SlamSystem.T_END) {
            stop();
            return;
        }
        Vec3[] s = shot(t, att, tgt, partial);
        Vec3 dir = s[1].subtract(s[0]);
        if (dir.lengthSqr() < 1e-6) return;
        dir = dir.normalize();
        float camYaw = (float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG);
        float camPitch = (float) (-Math.asin(Mth.clamp(dir.y, -1, 1)) * Mth.RAD_TO_DEG);
        if (setPos(event.getCamera(), s[0])) {
            event.setYaw(camYaw);
            event.setPitch(camPitch);
        }
    }

    private static boolean setPos(Camera camera, Vec3 p) {
        if (reflectFailed) return false;
        try {
            if (setPosition == null) {
                // Camera.setPosition(Vec3): the only void method of Camera taking just a Vec3 (any mappings)
                for (Method m : Camera.class.getDeclaredMethods()) {
                    if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == Vec3.class && m.getReturnType() == void.class) {
                        setPosition = m;
                        break;
                    }
                }
                if (setPosition == null) setPosition = ObfuscationReflectionHelper.findMethod(Camera.class, "m_90581_", Vec3.class);
                setPosition.setAccessible(true);
                BGCombat.LOGGER.info("Cinematic camera: moving the camera with {}", setPosition.getName());
            }
            setPosition.invoke(camera, p);
            return true;
        } catch (Throwable e) {
            reflectFailed = true;
            BGCombat.LOGGER.warn("Cinematic camera: cannot move the camera, keeping the normal one", e);
            return false;
        }
    }

    // ================================================================== screen: HUD hidden, bars, flashes, cutscene
    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (active && !event.getOverlay().id().getPath().equals("cinematic")) event.setCanceled(true);
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        if (!active) return;
        float t = time(partial);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // the cutscene
        if (t >= SlamSystem.T_CUT0 && t < SlamSystem.T_CUT1) {
            float c = t - SlamSystem.T_CUT0, len = SlamSystem.T_CUT1 - SlamSystem.T_CUT0;
            float fade = Mth.clamp(c / 3f, 0, 1) * Mth.clamp((len - c) / 4f, 0, 1);
            blit(g, BG, w, h, 1f, 1f);
            float beast = (float) sm((c - 4) / 22.0);
            blit(g, BEAST, w, h, beast * 0.95f, 1.05f + 0.15f * (1 - beast));
            float eyes = (float) sm((c - 30) / 6.0);
            if (eyes > 0) blit(g, EYES, w, h, eyes * (0.85f + 0.15f * Mth.sin(c * 1.7f)), 1.05f);
            float scale = 1.0f - 0.06f * (float) sm(c / len);
            blit(g, FIGHTER, w, h, 1f, scale);
            // darken in and out
            int a = (int) ((1 - fade) * 255);
            if (a > 0) g.fill(0, 0, w, h, a << 24);
        }
        // white flashes: the punch, the final blast (with speed lines)
        float flash = 0;
        if (t >= SlamSystem.T_PUNCH && t < SlamSystem.T_PUNCH + 4) flash = 0.75f * (1 - (t - SlamSystem.T_PUNCH) / 4f);
        if (t >= SlamSystem.T_FINAL && t < SlamSystem.T_FINAL + 9) flash = 1f - (t - SlamSystem.T_FINAL) / 9f;
        if (t >= SlamSystem.T_BURST && t < SlamSystem.T_BURST + 4) flash = 0.6f * (1 - (t - SlamSystem.T_BURST) / 4f);
        if (flash > 0) {
            g.fill(0, 0, w, h, ((int) (flash * 255) << 24) | 0xFFFFFF);
            if (t >= SlamSystem.T_FINAL) speedLines(g, w, h, flash);
        }
        // letterbox
        float bars = (float) (sm(t / 8.0) * sm((SlamSystem.T_END - t) / 8.0));
        int bh = (int) (h * 0.11f * bars);
        if (bh > 0) {
            g.fill(0, 0, w, bh, 0xFF000000);
            g.fill(0, h - bh, w, h, 0xFF000000);
        }
        RenderSystem.disableBlend();
    }

    private static void blit(GuiGraphics g, ResourceLocation tex, int w, int h, float alpha, float scale) {
        if (alpha <= 0.01f) return;
        RenderSystem.setShaderColor(1f, 1f, 1f, Mth.clamp(alpha, 0, 1));
        int bw = (int) (w * scale), bh = (int) (h * scale);
        int x = (w - bw) / 2, y = (h - bh) / 2;
        g.blit(tex, x, y, bw, bh, 0, 0, 512, 288, 512, 288);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void speedLines(GuiGraphics g, int w, int h, float a) {
        int cx = w / 2, cy = h / 2;
        int col = ((int) (a * 200) << 24);
        java.util.Random r = new java.util.Random(ClientSlam.ticks() * 31L);
        for (int i = 0; i < 46; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double r0 = Math.max(w, h) * (0.32 + r.nextDouble() * 0.2), r1 = Math.max(w, h) * 0.9;
            int x0 = (int) (cx + Math.cos(ang) * r0), y0 = (int) (cy + Math.sin(ang) * r0);
            int x1 = (int) (cx + Math.cos(ang) * r1), y1 = (int) (cy + Math.sin(ang) * r1);
            int steps = 14;
            for (int k = 0; k < steps; k++) {
                int px = x0 + (x1 - x0) * k / steps, py = y0 + (y1 - y0) * k / steps;
                g.fill(px, py, px + 3, py + 3, col);
            }
        }
    }
}
