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
 * 0.227, the user's wish: in what follows the last punch of Genos' first ability (0.229) and in his second the view goes to their side, both
 * of them always in the picture however far apart, and comes back to how he looked before. Only for the one who does it;
 * off with cinematicCamera. One straight swing out and one back, from any view; never through a wall.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
final class GenosCam {
    /** How long it takes to get there and back (ticks). */
    private static final int IN = 8, BACK = 10;
    /** How far round from behind him (degrees), how much from above. */
    private static final float ROUND = 78, ABOVE = 9;
    private static final double NEAREST = 4.6, FARTHEST = 14;

    private static boolean on;
    private static int target, clock, out;
    /** +1 = from his right. */
    private static int side;
    private static float yaw, round;
    /** Walls on both sides: from behind him instead, a little aside. */
    private static boolean tight;
    private static CameraType view;
    /** What it looks at and from how far, eased; the last place the other one was seen at. */
    private static Vec3 focus, last;
    private static double away, margin;

    private static float before;

    private GenosCam() {}

    static boolean active() {
        return on && CamLock.filming();
    }

    /** out = after how many ticks it starts back. */
    static void start(LivingEntity a, int id, Vec3 fwd, int back) {
        start(a, id, fwd, back, 1, 0);
    }

    /** like = the side it takes if both have room (+1 = his right); more = that much more of the place round them (blocks). */
    static void start(LivingEntity a, int id, Vec3 fwd, int back, int like, double more) {
        Minecraft mc = Minecraft.getInstance();
        if (a != mc.player || id < 0 || mc.level == null || !CombatConfig.get().cinematicCamera || mc.getCameraEntity() != a && !active()) return;
        view = CamLock.typeBefore(mc);
        target = id;
        margin = 1.5 + more;
        clock = 0;
        out = back;
        yaw = (float) (Mth.atan2(-fwd.x, fwd.z) * Mth.RAD_TO_DEG);
        focus = last = null;
        before = 0;
        // the side with more room (his right, if there is no difference: his right arm, his right leg)
        Vec3 mid = a.position().add(fwd.scale(4)).add(0, 1.8, 0);
        round = ROUND;
        side = room(mc, mid, like) + 1.5 >= room(mc, mid, -like) ? like : -like;
        tight = room(mc, mid, side) < 5.5;
        if (tight) round = 20;
        on = true;
        CamLock.film(mc, GenosCam::shot, 260);
    }

    private static double room(Minecraft mc, Vec3 from, int s) {
        return free(mc, from, dir(s), 9);
    }

    /** From what it looks at to the camera. */
    private static Vec3 dir(int s) {
        return Vec3.directionFromRotation(ABOVE, yaw - s * round).scale(-1);
    }

    private static double free(Minecraft mc, Vec3 from, Vec3 way, double far) {
        HitResult hit = mc.level.clip(new ClipContext(from, from.add(way.scale(far + 0.3)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? far : Math.max(0.4, hit.getLocation().distanceTo(from) - 0.3);
    }

    /** The way back begins in so many ticks. */
    static void back(LivingEntity a, int in) {
        if (on && a == Minecraft.getInstance().player) out = clock + in;
    }

    static void stop(int owner) {
        Minecraft mc = Minecraft.getInstance();
        if (!on || mc.player == null || mc.player.getId() != owner) return;
        if (active()) CamLock.stop(mc);
        on = false;
    }

    private static float smooth(float u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * u * (u * (6 * u - 15) + 10);
    }

    private static Vec3[] shot(float partial) {
        Minecraft mc = Minecraft.getInstance();
        LivingEntity a = mc.player;
        float t = clock + partial, dt = Mth.clamp(t - before, 0, 2);
        before = t;
        Vec3 his = a.getPosition(partial), its = last == null ? his : last;
        Entity v = mc.level.getEntity(target);
        if (v != null) its = last = v.getPosition(partial);
        // both of them in the picture
        Vec3 mid = his.lerp(its, 0.5).add(0, 1.05, 0);
        double tall = Math.tan(35 * Mth.DEG_TO_RAD), wide = tall * mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
        double apart = Math.max((his.subtract(its).horizontalDistance() / 2 + margin) / (wide * 0.72), (Math.abs(his.y - its.y) / 2 + 1.9) / (tall * 0.88));
        if (tight) {
            mid = new Vec3(Mth.lerp(0.2, his.x, its.x), mid.y, Mth.lerp(0.2, his.z, its.z));
            apart = (Math.abs(his.y - its.y) / 2 + 1.9) / (tall * 0.88);
        }
        apart = Mth.clamp(apart, NEAREST, FARTHEST);
        focus = focus == null ? mid : focus.lerp(mid, 1 - Math.exp(-0.75 * dt));
        away = clock == 0 && partial == 0 || away == 0 ? apart : away + (apart - away) * (1 - Math.exp(-(apart > away ? 0.55 : 0.22) * dt));
        float w = smooth(t / IN) * (1 - smooth((t - out) / BACK));
        // from how he would look at it now to that, round him (never through him)
        float[] home = CamLock.home(mc, view, partial);
        float y = home[0] + Mth.wrapDegrees(yaw - side * round - home[0]) * w, p = Mth.lerp(w, home[1], ABOVE);
        Vec3 look = a.getEyePosition(partial).lerp(focus, w), way = Vec3.directionFromRotation(p, y);
        double d = Mth.lerp(w, home[2], away);
        if (view.isFirstPerson()) d = Math.max(d, 1.7); // (not out through the back of his head)
        if (w > 0) d = Math.min(d, free(mc, look, way.scale(-1), d));
        return new Vec3[]{look.subtract(way.scale(d)), look.add(way.scale(4))};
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
        return c == null ? "" : String.format(java.util.Locale.ROOT, " cam t=%d side=%d %.2f,%.2f,%.2f yaw=%.0f away=%.1f", clock, side, c.getX(), c.getEyeY(), c.getZ(), c.getYRot(), away);
    }
}
