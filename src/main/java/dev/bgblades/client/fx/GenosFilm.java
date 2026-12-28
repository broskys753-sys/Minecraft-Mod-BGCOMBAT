package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import dev.bgblades.client.CamLock;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 0.230: the film of a move of Genos', for the one who does it (cinematicCamera): one shot after another, each cut to or eased into, from how he looked at it before and back to that.
 * The shots: GenosBlazeFx, GenosDropFx; the zoom, the tilt, the bars, the lines of speed: CineCam.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
final class GenosFilm {
    /** Tick of the move -> {where the camera is, what it looks at}. */
    interface Shot {
        Vec3[] at(float t);
    }

    /** From this tick on; so long to ease into it from the one before (0 = a cut). */
    record Cut(float from, float ease, Shot shot) {}

    private static final int BACK = 12;

    private static boolean on;
    private static int clock, out;
    private static Cut[] cuts;
    private static CameraType view;
    /** How much of its distance a shot keeps before a wall: at once nearer, slowly back. */
    private static double kept;
    private static float before;

    private GenosFilm() {}

    static boolean active() {
        return on && CamLock.filming();
    }

    /** back = the tick from which it goes back to how he looks at it himself. */
    static void start(LivingEntity a, int back, Cut... shots) {
        Minecraft mc = Minecraft.getInstance();
        if (!mine(a)) return;
        view = CamLock.typeBefore(mc);
        cuts = shots;
        clock = 0;
        out = back;
        kept = 1;
        before = 0;
        on = true;
        CamLock.film(mc, GenosFilm::picture, back + BACK + 20);
    }

    /** Whether there is a film for him at all. */
    static boolean mine(LivingEntity a) {
        Minecraft mc = Minecraft.getInstance();
        return a == mc.player && mc.level != null && CombatConfig.get().cinematicCamera && (mc.getCameraEntity() == a || active() || GenosCam.active());
    }

    static void stop(int owner) {
        Minecraft mc = Minecraft.getInstance();
        if (!on || mc.player == null || mc.player.getId() != owner) return;
        if (active()) CamLock.stop(mc);
        on = false;
    }

    /** How much of the way from what it looks at to the camera is free, 0..1: the worst of these. */
    static double room(Vec3[]... shots) {
        double least = 1;
        for (Vec3[] s : shots) least = Math.min(least, free(s[1], s[0]));
        return least;
    }

    private static double free(Vec3 from, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        double far = to.distanceTo(from);
        if (far < 0.1) return 1;
        Vec3 way = to.subtract(from).scale(1 / far);
        HitResult hit = mc.level.clip(new ClipContext(from, to.add(way.scale(0.35)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? 1 : Mth.clamp((hit.getLocation().distanceTo(from) - 0.35) / far, 0.06, 1);
    }

    static float smooth(float u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * u * (u * (6 * u - 15) + 10);
    }

    private static Vec3[] picture(float partial) {
        Minecraft mc = Minecraft.getInstance();
        float t = clock + partial, dt = Mth.clamp(t - before, 0, 2);
        before = t;
        float[] h = CamLock.home(mc, view, partial);
        Vec3 way = Vec3.directionFromRotation(h[1], h[0]), eye = mc.player.getEyePosition(partial);
        // (not out through the back of his head)
        Vec3[] home = {eye.subtract(way.scale(view.isFirstPerson() ? 1.7 : h[2])), eye.add(way.scale(3))};
        int i = 0;
        while (i < cuts.length - 1 && t >= cuts[i + 1].from) i++;
        Cut c = cuts[i];
        Vec3[] now = c.shot.at(t);
        if (c.ease > 0 && t < c.from + c.ease) now = mix(i == 0 ? home : cuts[i - 1].shot.at(t), now, smooth((t - c.from) / c.ease));
        else if (c.ease == 0 && t - c.from < 1) kept = 1;
        now = mix(now, home, smooth((t - out) / BACK));
        double free = free(now[1], now[0]);
        kept = free < kept ? free : kept + (free - kept) * (1 - Math.exp(-0.3 * dt));
        return new Vec3[]{now[1].lerp(now[0], kept), now[1]};
    }

    private static Vec3[] mix(Vec3[] a, Vec3[] b, float w) {
        return new Vec3[]{a[0].lerp(b[0], w), a[1].lerp(b[1], w)};
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused() || !on) return;
        if (!active() || mc.player == null) {
            on = false;
            return;
        }
        if (++clock >= out + BACK) stop(mc.player.getId());
    }

    /** For the test run's log. */
    static String debug() {
        if (!active()) return "";
        Entity c = Minecraft.getInstance().getCameraEntity();
        return c == null ? "" : String.format(java.util.Locale.ROOT, " film t=%d %.2f,%.2f,%.2f yaw=%.0f kept=%.2f", clock, c.getX(), c.getEyeY(), c.getZ(), c.getYRot(), kept);
    }
}
