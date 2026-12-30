package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.GojoShotFx;
import dev.bgblades.client.fx.SrAirFx;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Method;

/**
 * 0.76: while Akaza throws his spheres (ability 4) the view from behind goes over his right shoulder, so that he does not
 * hide what he aims at. It is turned just enough for the cross to stay on the very point his own eyes are on. Third person
 * from behind only, with cinematicCamera; he keeps his mouse all the time.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ShoulderCam {
    private static final double RIGHT = 1.65, UP = 0.50, REACH = 25, LONG = 77;
    private static Method place;
    private static boolean broken;
    private static float on;
    private static double far = 10;
    /** 0.126: for Gojo's third it also goes near, to see what he has on his hand. */
    private static boolean near;
    private static long last;

    private ShoulderCam() {}

    /** Gojo's third, 0.228: and Genos'. */
    private static boolean shoots(LocalPlayer p) {
        return GojoShotFx.aiming(p) || dev.bgblades.client.fx.GenosShotFx.aiming(p) || dev.bgblades.client.fx.GenosCannonFx.aiming(p);
    }

    /** 0.233: Genos in the air: over his shoulder, from as far as ever: all of him has to be seen. */
    private static boolean flies(LocalPlayer p) {
        return dev.bgblades.client.fx.GenosFlyFx.aiming(p);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        if (p == null || broken) return;
        boolean wanted = (SrAirFx.aiming(p) || shoots(p) || flies(p)) && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK && mc.getCameraEntity() == p && CombatConfig.get().cinematicCamera;
        if (wanted) near = shoots(p);
        on = Mth.clamp(on + (wanted ? dt / 0.25f : -dt / 0.4f), 0f, 1f);
        if (on <= 0f || mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK || mc.getCameraEntity() != p) return;
        float partial = (float) event.getPartialTick(), w = on * on * (3 - 2 * on);
        Camera cam = event.getCamera();
        Vec3[] s = view(p, partial, cam.getPosition(), w, 1 - Math.exp(-dt * 7));
        Vec3 aim = s[1], to = s[0];
        try {
            if (place == null) place = ObfuscationReflectionHelper.findMethod(Camera.class, "m_90581_", Vec3.class);
            place.invoke(cam, to);
        } catch (Throwable ex) {
            broken = true;
            BGBlades.LOGGER.warn("[bgblades] shoulder view not available: {}", ex.toString());
            return;
        }
        Vec3 v = aim.subtract(to);
        float yaw = (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90f, pitch = (float) -(Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG);
        event.setYaw(event.getYaw() + Mth.wrapDegrees(yaw - event.getYaw()) * w);
        event.setPitch(event.getPitch() + (pitch - event.getPitch()) * w);
    }

    /** 0.163: where a film has to end for the view over his shoulder to go on from there: {where it stands, what it looks at}; it is there at once when the film is over. */
    public static Vec3[] settled(LocalPlayer p, float partial, Vec3 from) {
        on = 1f;
        near = true;
        return view(p, partial, from, 1f, 1);
    }

    /** From 'from', behind him, 'w' of the way over his shoulder: {where it stands, what it looks at}. */
    private static Vec3[] view(LocalPlayer p, float partial, Vec3 from, float w, double soft) {
        Vec3 eye = p.getEyePosition(partial), look = p.getViewVector(partial);
        // how far off the point he looks at is: followed softly, so that the view does not jump from one thing to the next
        double reach = shoots(p) || flies(p) ? LONG : REACH, d = reach;
        HitResult wall = p.level().clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (wall.getType() != HitResult.Type.MISS) d = wall.getLocation().distanceTo(eye);
        for (LivingEntity v : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().expandTowards(look.scale(d)).inflate(1), v -> v != p && v.isAlive())) {
            var hit = v.getBoundingBox().inflate(0.3).clip(eye, eye.add(look.scale(d)));
            if (hit.isPresent()) d = Math.min(d, hit.get().distanceTo(eye));
        }
        far += (Math.max(4, d) - far) * soft;
        Vec3 aim = eye.add(look.scale(far));
        Vec3 right = Vec3.directionFromRotation(0, p.getViewYRot(partial) + 90);
        Vec3 to = near ? from.add(eye.subtract(from).scale(0.42 * w)).add(right.scale(1.85 * w)).add(0, 0.10 * w, 0) : from.add(right.scale(RIGHT * w)).add(0, UP * w, 0);
        // never through a wall
        HitResult side = p.level().clip(new ClipContext(from, to.add(right.scale(0.2)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
        if (side.getType() != HitResult.Type.MISS) to = from.lerp(to, Math.max(0, (side.getLocation().distanceTo(from) - 0.2) / Math.max(0.01, to.distanceTo(from))));
        return new Vec3[]{to, aim};
    }
}
