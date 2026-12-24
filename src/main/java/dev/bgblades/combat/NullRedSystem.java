package dev.bgblades.combat;

import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 0.136: the red variant of Null's second ability (NullPullSystem), in the three parts the user wrote. Asked for with the key of
 * the third ability between the fist and the blue blast, never while the ultimate runs. As soon as the target has left the
 * picture (CUT) he is on its way, off the ground, head down, facing its back, the right hand before the lower half of his face. One:
 * it slides to him; three blocks away (SLOW) time slows down, two blocks away (BALL) a tiny red sphere is on his hand. Two (FILM):
 * his face, as in the user's video. Three (SHOT): the first picture again; the red (HIT) sends it back over the way the blast had sent it, on its
 * feet, down on its knees (KNEEL) till FREE; he comes down slowly (DOWN) a block farther back. From RETURN to LEN the camera goes
 * back. Then both abilities cool down. All ticks here are counted from CUT.
 */
public final class NullRedSystem {
    /** AbilityMsg.ability: the key of the third ability during the second. */
    public static final int ASK = 13;
    /** The tick of NullPullSystem it begins at. */
    public static final int CUT = NullPullSystem.BOOM + 4;
    public static final int SLOW = 8, BALL = 22, FILM = 32, SHOT = 83, HIT = 88, KNEEL = HIT + 18, DOWN = HIT + 20, RETURN = DOWN + 4, UP = DOWN + 9, LEN = RETURN + 26, FREE = LEN + 20;
    /** How far from him it is at the cut, how near it is struck, how far the red sends it (as far as the blast), how far back he comes down. */
    public static final double FROM = 6.5, NEAR = 1.7, GONE = NullPullSystem.GONE - 1.45, BACK = 1.0;

    /** Where it is played. x, y, z = the ground under him; yaw = the way the blast sent it; gap = how far away it is at the cut, itsY = its height
     *  there; back, backY = how far behind him he comes down and how high the ground is there. */
    public record Frame(double x, double y, double z, float yaw, float gap, double itsY, float back, double backY) {
        public Vec3 fwd() {
            return Vec3.directionFromRotation(0, yaw);
        }

        /** Him at tick e. */
        public Vec3 his(float e) {
            float u = Mth.clamp((e - HIT - 3) / (DOWN - HIT - 3f), 0, 1), k = u * u * (3 - 2 * u);
            return new Vec3(x, Mth.lerp(k, y, backY), z).add(fwd().scale(back * k));
        }

        /** How far from where he hung it is (it is always on the side the blast came from). */
        public double its(float e) {
            return Math.min(NullRedSystem.gap(e), e < HIT ? gap : 99);
        }
    }

    /** The clock of the world (NullPullSystem.pace), from the cut on: the long look at his face is nothing to anybody else. */
    private static final int[] PACE_TILL = {SLOW, FILM, SHOT, KNEEL};
    private static final float[] PACE = {1f, 3f, 8.5f, 1f, 0.63f};
    private static final float[] WORLD = NullPullSystem.clock(LEN + 40, PACE_TILL, PACE);

    public static float pace(float w) {
        return NullPullSystem.pace(w, PACE_TILL, PACE);
    }

    /** How fast the clip of the target goes once it is down, for all but him: with the world's clock so far ahead it would be up again long before FREE. */
    public static float kneels(int early) {
        return (LEN - KNEEL) / (float) (LEN + early - down());
    }

    private static int down() {
        int e = 0;
        while (WORLD[e] < KNEEL - 0.05f) e++;
        return e;
    }

    public static float world(int e) {
        return WORLD[Mth.clamp(e, 0, WORLD.length - 1)];
    }

    /** In the world the target already lies where the X left it, 'rest' before him: it does not go back for the film, but waits there till the film passes that place. */
    public static double its(Frame f, float w, double rest) {
        return w < HIT ? Math.min(f.its(w), Mth.clamp(rest, NEAR, Math.max(NEAR, f.gap()))) : f.its(w);
    }

    private NullRedSystem() {}

    private static double skid(double t, double from, double to) {
        double u = 1 - Mth.clamp((t - from) / (to - from), 0, 1);
        return 1 - u * u;
    }

    private static double gap(float e) {
        if (e < SLOW) {
            double u = Math.max(0, e) / SLOW;
            return Mth.lerp(u * (1.25 - 0.25 * u), FROM, 3);
        }
        if (e < BALL) return 3 - 0.25 * skid(e, SLOW, SLOW + 3) - 0.75 * (e - SLOW) / (BALL - SLOW);
        if (e < HIT) return Mth.lerp(Mth.clamp((e - BALL) / (FILM - BALL), 0, 1), 2, NEAR);
        return NEAR + GONE * skid(e, HIT, KNEEL - 2);
    }

    /** The key was pressed: is it the moment for it? */
    public static void request(ServerPlayer p) {
        NullPullSystem.Beat c = NullPullSystem.ACTIVE.get(p);
        // (a few ticks more on both sides: the word of the client is on its way)
        if (c == null || c.miss || c.frame != null || c.ticks < NullPullSystem.PUNCH - 3 || c.ticks >= CUT || SrUltimateSystem.isActive(p) || NullShotSystem.cooldownLeft(p) > 0) return;
        c.red = true;
    }

    /** For the test run: whoever does the second ability now goes on with this. */
    public static void act(LivingEntity a) {
        NullPullSystem.Beat c = NullPullSystem.ACTIVE.get(a);
        if (c != null && !c.miss) c.red = true;
    }

    /** As soon as he has asked for it (at the latest at CUT): finds the room; it begins for all but him. */
    static void begin(LivingEntity a, NullPullSystem.Beat c) {
        LivingEntity v = c.target;
        // where the film has it now (in the world it has long come to rest)
        double[] pl = NullPullSystem.plan(c.d0, CUT - 1);
        double along = a.position().subtract(c.origin).dot(c.fwd), he = Math.abs(pl[0] - along) > 0.8 ? along : pl[0];
        double at = Math.min(he + pl[1], v.position().subtract(c.origin).dot(c.fwd)), most = FROM + BACK, hi = at, lo = at;
        // the way it goes on; with something on it all of it is played nearer (nobody sees it: the picture is another one)
        while (hi < at + most && NullPullSystem.passes(c, v, hi + 0.25)) hi += 0.25;
        while (lo > hi - most && NullPullSystem.passes(c, v, lo - 0.25)) lo -= 0.25;
        double room = hi - lo, back = Math.min(BACK, Math.max(0, room - 2.5)), his = hi - back, its = Math.max(lo, his - FROM);
        Vec3 h = c.origin.add(c.fwd.scale(his)), b = c.origin.add(c.fwd.scale(hi)), i = c.origin.add(c.fwd.scale(its));
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        double hy = floor(v, h, c.baseY), iy = floor(v, i, c.baseY);
        c.frame = new Frame(h.x, hy, h.z, yaw, (float) (his - its), iy, (float) back, floor(v, b, hy));
        c.cut = CUT;
        c.began = c.ticks;
        c.wall = 99;
        c.rest = his - v.position().subtract(c.origin).dot(c.fwd);
        Vec3 lies = c.origin.add(c.fwd.scale(his - its(c.frame, 0, c.rest)));
        c.baseY = floor(v, lies, c.baseY);
        SrRushSystem.put(v, new Vec3(lies.x, c.baseY, lies.z));
        turn(v, yaw + 180);
        SrRushSystem.stun(v, 6);
        for (ServerPlayer p : ((net.minecraft.server.level.ServerLevel) a.level()).players()) if (p != a && p.distanceToSqr(a) < 160 * 160) show(p, a, c);
        if (!(a instanceof ServerPlayer)) {
            turn(a, yaw + 180);
            SrRushSystem.put(a, c.frame.his(0));
        } else if (c.ticks == CUT) film(a, c);
    }

    /** His film has come to the cut: now he is there for himself as well. */
    private static void film(LivingEntity a, NullPullSystem.Beat c) {
        if (!(a instanceof ServerPlayer p)) return;
        turn(a, c.frame.yaw() + 180);
        SrRushSystem.put(a, c.frame.his(0));
        show(p, a, c);
    }

    private static void show(ServerPlayer to, LivingEntity a, NullPullSystem.Beat c) {
        NetworkManager.sendActionTo(to, a, CombatAction.NULL_S2_RED);
        NetworkManager.sendActionTo(to, c.target, CombatAction.NULL_S2_RED_VICTIM);
        NetworkManager.sendRedTo(to, a, c.target, c.frame);
    }

    static void turn(LivingEntity e, float yaw) {
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setYBodyRot(yaw);
        e.yBodyRotO = yaw;
        e.setYHeadRot(yaw);
        e.yHeadRotO = yaw;
    }

    /** The ground at that place, looked for from a height near it. */
    private static double floor(LivingEntity v, Vec3 p, double y) {
        double up = 0;
        while (up < 3 && !SrRushSystem.free(v, p.x, y + up, p.z)) up += 0.125;
        y += up >= 3 ? 0 : up;
        for (int i = 0; i < 48 && SrRushSystem.free(v, p.x, y - 0.125, p.z); i++) y -= 0.125;
        return y;
    }

    /** One tick of it, from NullPullSystem; true = it is over. */
    static boolean tick(LivingEntity a, NullPullSystem.Beat c) {
        // (e: by his film, which may not have come to it yet; i: since it began for the rest)
        int e = c.ticks - c.cut, i = c.ticks - c.began;
        if (e == 0) film(a, c);
        LivingEntity v = c.target;
        Vec3 his = c.frame.his(Math.max(0, e));
        float yaw = c.frame.yaw();
        // (a player moves on his own client)
        if (!(a instanceof ServerPlayer) || e >= 0 && a.position().distanceToSqr(his) > 9 || e == DOWN && a.position().distanceToSqr(his) > 0.25) {
            turn(a, yaw + 180);
            SrRushSystem.put(a, his);
        }
        if (c.killed && e == KNEEL + 1) CombatSystem.playAbilityReaction(v, CombatAction.NULL_S2_DEAD);
        if (e >= LEN) return true;
        // (his client keeps to the short stun it has till that is over: told again until it takes the long one)
        if (e > RETURN && e <= RETURN + 10) CombatStates.get(v).selfDirty = true;
        if (!v.isAlive() || v.isRemoved() || e > RETURN) return false;
        float before = world(i - 1), w = Math.min(world(i), KNEEL);
        turn(v, yaw + 180); // (its back to him all through: the user's wish)
        Vec3 base = new Vec3(c.frame.x(), 0, c.frame.z()), way = c.frame.fwd().scale(-1);
        double was = v.position().subtract(base).multiply(1, 0, 1).dot(way), to = its(c.frame, w, c.rest);
        boolean hit = NullPullSystem.passed(before, w, HIT);
        if (hit) c.wall = 99;
        if (w >= HIT && to > was) {
            for (double x = was + 0.25; x < Math.min(to, c.wall); x += 0.25) if (!passes(c, v, base.add(way.scale(x)))) c.wall = x - 0.25;
            to = Math.min(to, Math.max(c.wall, was));
        }
        Vec3 at = base.add(way.scale(to));
        NullPullSystem.follow(c, v, at, 1);
        if (SrRushSystem.free(v, at.x, c.baseY, at.z)) SrRushSystem.put(v, new Vec3(at.x, c.baseY, at.z));
        else SrRushSystem.put(v, v.position());
        v.clearFire();
        // (0.137, the user's wish: it stays there on its knees a second longer than the film lasts, and cannot move)
        SrRushSystem.stun(v, e < RETURN ? 6 : FREE - RETURN);
        if (e == RETURN) SeiranM1.pin(v);
        if (hit) {
            float dmg = v.getMaxHealth() * CombatConfig.get().nullS3DamagePercent / 100f, can = Math.max(0f, v.getHealth() - 0.5f);
            c.owed += Math.max(0, dmg - can);
            if (Math.min(dmg, can) > 0) SrRushSystem.hit(a, v, Math.min(dmg, can));
        }
        if (e == KNEEL && c.owed > 0) {
            SrRushSystem.hit(a, v, c.owed + 1f);
            c.killed = !v.isAlive();
        }
        return false;
    }

    private static boolean passes(NullPullSystem.Beat c, LivingEntity v, Vec3 p) {
        for (double up = 0; up <= 1.01; up += 0.5) if (SrRushSystem.free(v, p.x, c.baseY + up, p.z)) return true;
        return false;
    }
}
