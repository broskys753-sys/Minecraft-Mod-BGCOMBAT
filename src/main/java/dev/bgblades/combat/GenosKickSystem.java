package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.243: the second of Genos' ultimate (X while it runs), after the user's video (30 frames a second: tick = frame / 1.5): coiled; an explosion behind him (GO) throws him up to REACH blocks, the right leg
 * first, into the head of his target (HIT); that blow in slow motion till FAST; both legs round its neck (GRIP), another explosion under them (BLAST) takes the two of them up. The way it goes is the
 * user's drawing: straight along the ground to the target; from there an arc up and BACK the way he came (BLAST to DROP: a quarter of an ellipse, upright at first, level at the top); then straight down (SLAM). Nobody there: he flies the same way and lands on his feet.
 * Where the two are = Frame, made at GO and sent to the clients (KickMsg): players move themselves along it. The clips: tools/efanim/anims_genos_kick.py (same ticks). Only the ground kills.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosKickSystem {
    /** Phases on the SrBarrageMsg: the key; over. (In between: KickMsg.) */
    public static final int START = 76, END = 77;
    public static final int GO = 7, HIT = 10, FAST = 31, GRIP = 37, BLAST = 42, TOP = 48, DROP = 56, SLAM = 63, LEN = 107, STANDS = 131;
    /** Nobody there (0.244, the user's second video): so long he flies at most, first stretched out, from TURN on the leg first; so long he stands after it;
     *  so long before it his feet come down (he slides the last of it). */
    public static final int FLIES = 30, TURN = 19, STAND = 15, EARLY = 4;
    public static final double REACH = 16, RISE = 9;
    /** Then: blocks a tick; how high over the ground; how near somebody has to be to be caught on the way (three ticks of flight). */
    private static final double SPEED = 1.5, OVER = 0.55, NEAR = 6.5;
    private static final float[] NONE = {};
    /** What the kick is worth: the ground has the rest. */
    private static final float KICK = 0.35f;
    /** From HIT on, every tick: he against the one he has: {ahead, up, to the right} (anims_genos_kick.py prints it). */
    private static final double[][] ON = {
            {-0.93, 0.78, 0.16}, {-0.82, 0.69, -0.36}, {-0.82, 0.66, -0.38}, {-0.83, 0.65, -0.39}, {-0.83, 0.64, -0.40}, {-0.83, 0.63, -0.41}, {-0.84, 0.62, -0.42}, {-0.84, 0.61, -0.44}, {-0.84, 0.60, -0.45},
            {-0.84, 0.59, -0.46}, {-0.84, 0.58, -0.47}, {-0.84, 0.57, -0.48}, {-0.84, 0.56, -0.49}, {-0.84, 0.55, -0.51}, {-0.84, 0.53, -0.52}, {-0.84, 0.52, -0.53}, {-0.83, 0.51, -0.54}, {-0.83, 0.50, -0.55},
            {-0.83, 0.48, -0.56}, {-0.82, 0.47, -0.57}, {-0.82, 0.46, -0.58}, {-0.81, 0.44, -0.59}, {-0.85, 0.43, -0.58}, {-0.87, 0.44, -0.47}, {-0.78, 0.46, -0.30}, {-0.60, 0.46, -0.20}, {-0.44, 0.59, -0.09},
            {-0.39, 0.66, -0.00}, {-0.39, 0.66, 0.00}, {-0.39, 0.66, 0.00}, {-0.39, 0.66, 0.00}, {-0.39, 0.66, 0.00}, {-0.42, 0.65, 0.00}, {-0.47, 0.60, 0.00}, {-0.55, 0.53, 0.00}, {-0.61, 0.45, 0.00},
            {-0.67, 0.37, 0.00}, {-0.71, 0.28, 0.00}, {-0.75, 0.18, 0.00}, {-0.77, 0.08, 0.00}, {-0.78, -0.02, 0.00}, {-0.78, -0.13, 0.00}, {-0.77, -0.24, 0.00}, {-0.75, -0.33, 0.00}, {-0.73, -0.41, 0.00},
            {-0.70, -0.49, 0.00}, {-0.56, -0.69, 0.00}, {-0.37, -0.85, 0.00}, {-0.15, -0.95, 0.00}, {0.25, -0.98, 0.00}, {0.61, -0.84, 0.00}, {0.87, -0.55, 0.00}, {1.03, -0.06, 0.00}, {0.64, 0.20, 0.00}};

    private GenosKickSystem() {}

    /** Even, the last quarter of it slower and slower till he stands. */
    private static double far(double u) {
        double k = Math.max(0, u - 0.75);
        return (u - k * k / 0.5) / 0.875;
    }

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** x, y, z = his feet as he sets off; yaw = which way; caught = he has somebody; d = how far off it stands (nobody: how far he goes); dy = how much higher; wide, tall = how much wider, taller than a man;
     *  push = how far the kick carries it; rise = how high they go; on = how far back the arc goes (less than 0); own, floor = the ground there under him, under it (from y);
     *  way = nobody: how high he is, tick by tick from GO on (from y). */
    public record Frame(double x, double y, double z, float yaw, boolean caught, float d, float dy, float wide, float tall, float push, float rise, float on, float own, float floor, float[] way) {
        public Frame(double x, double y, double z, float yaw, boolean caught, float d, float dy, float wide, float tall, float push, float rise, float on, float own, float floor) {
            this(x, y, z, yaw, caught, d, dy, wide, tall, push, rise, on, own, floor, NONE);
        }

        public Frame along(float[] heights) {
            return new Frame(x, y, z, yaw, caught, d, dy, wide, tall, push, rise, on, own, floor, heights);
        }

        /** Nobody: the tick he is on his feet again. */
        public int down() {
            return GO + Math.max(1, way.length - 1);
        }

        public Vec3 fwd() {
            return Vec3.directionFromRotation(0, yaw);
        }

        public Vec3 at(double f, double up, double right) {
            Vec3 w = fwd();
            return new Vec3(x + w.x * f - w.z * right, y + up, z + w.z * f + w.x * right);
        }

        /** {ahead, up} */
        private double[] it(float t) {
            double low = Math.min(0.62, rise), slow = Math.min(0.35, push);
            double f = d + slow * Mth.clamp((t - HIT) / (FAST - HIT), 0, 1) + (push - slow) * ease(t, FAST, GRIP);
            double up = dy + 0.35 * low * Mth.clamp((t - HIT) / (FAST - HIT), 0, 1) + 0.45 * low * ease(t, FAST, GRIP) + 0.2 * low * ease(t, GRIP, BLAST);
            if (t <= BLAST) return new double[]{f, up};
            // (quick at first, hanging at the top)
            double u = Mth.clamp((t - BLAST) / (DROP - 1.0 - BLAST), 0, 1), turn = Math.PI / 2 * (1 - Math.pow(1 - u, 1.9));
            f += on * (1 - Math.cos(turn));
            up += (dy + rise - up) * Math.sin(turn);
            if (t <= DROP) return new double[]{f, up};
            return new double[]{f, Mth.lerp(Math.pow(Math.min(1, (t - DROP) / (SLAM - DROP)), 1.6), up, floor)};
        }

        /** Where the one he has is (its feet, were it standing) at tick t. */
        public Vec3 its(float t) {
            double[] p = it(Mth.clamp(t, HIT, SLAM));
            return t >= SLAM ? at(p[0], floor, 0) : at(p[0], p[1], 0);
        }

        /** Where he is. */
        public Vec3 his(float t) {
            if (t <= GO) return at(0, 0, 0);
            if (!caught) {
                if (way.length < 2) return at(0, 0, 0);
                float n = Math.min(t - GO, way.length - 1);
                int i = Math.min(way.length - 2, (int) n);
                return at(d * far(n / (way.length - 1)), Mth.lerp(n - i, way[i], way[i + 1]), 0);
            }
            if (t < HIT) return at(0, 0, 0).lerp(his(HIT), (t - GO) / (HIT - GO));
            float n = Math.min(t, SLAM) - HIT;
            int i = Math.min(ON.length - 2, (int) n);
            double u = n - i, big = 1 - Mth.clamp((t - DROP) / (SLAM - DROP), 0, 1), f = Mth.lerp(u, ON[i][0], ON[i + 1][0]) - wide * big, up = Mth.lerp(u, ON[i][1], ON[i + 1][1]) + tall * big, right = Mth.lerp(u, ON[i][2], ON[i + 1][2]);
            double[] p = it(Math.min(t, SLAM));
            // (then he gets up off it, a step on)
            return at(p[0] + f + 0.85 * ease(t, SLAM + 11, SLAM + 19), t >= SLAM ? own : p[1] + up, right);
        }
    }

    private static final class Kick {
        LivingEntity target;
        Frame frame;
        float whole, owed;
        int ticks;
        boolean flew, targetFlew, killed;
    }

    private static final Map<LivingEntity, Kick> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    static boolean has(LivingEntity a, LivingEntity v) {
        Kick c = ACTIVE.get(a);
        return c != null && c.target == v;
    }

    /** Nothing else reaches the two of them (GenosRushSystem.filmed asks). */
    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Kick> q : ACTIVE.entrySet()) {
            Kick c = q.getValue();
            if (c.target != null && (q.getKey() == e && c.ticks < SLAM + 14 || c.target == e && c.ticks <= SLAM)) return true;
        }
        return false;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || GenosRushSystem.isBusy(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player) || !SrUltimateSystem.isActive(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GENOS
                || !PlayerStateManager.canStartAbility(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        act(player);
    }

    /** (Also the test run's: a husk does it to the player.) */
    public static void act(LivingEntity a) {
        ACTIVE.put(a, new Kick());
        cool(a, CombatConfig.get().genosU2CooldownTicks);
        play(a, CombatAction.GENOS_U2);
        NetworkManager.sendSrBarrage(a, START, cooldownLeft(a), -1);
    }

    private static void cool(LivingEntity a, int ticks) {
        READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(ticks));
    }

    private static void play(LivingEntity a, CombatAction action) {
        if (a instanceof ServerPlayer) NetworkManager.sendAction(a, action, -1);
        else CombatSystem.playAbilityReaction(a, action);
    }

    private static void turn(LivingEntity e, float yaw) {
        e.setYRot(yaw);
        e.setYBodyRot(yaw);
        e.setYHeadRot(yaw);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Kick c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        CombatState s = CombatStates.get(a);
        boolean has = v != null, over = t >= (c.frame == null || has ? LEN : c.frame.down() + STAND);
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || over || !has && s.type().isIncapacitated()) {
            if (has && t < SLAM) drop(a, c);
            end(a, c, t <= GO && !over);
            return;
        }
        if (has && t < SLAM && (!v.isAlive() || v.isRemoved() || v.level() != a.level())) {
            end(a, c, false);
            return;
        }
        a.setDeltaMovement(0, c.frame == null || !has && t > c.frame.down() ? Math.min(0, a.getDeltaMovement().y) : 0, 0);
        a.fallDistance = 0;
        if (t < GO) return;
        if (t == GO) {
            go(a, c, Vec3.directionFromRotation(0, a.getYRot()).multiply(1, 0, 1).normalize(), REACH);
            return;
        }
        // (0.244: whoever is in his way is hit)
        if (!has && t < c.frame.down() - EARLY && meet(a, c)) return;
        Vec3 his = c.frame.his(t);
        if (!has) {
            if (t <= c.frame.down() && (!(a instanceof ServerPlayer) || a.position().distanceToSqr(his) > 49)) SrRushSystem.put(a, his);
            if (t == Math.max(GO + 1, c.frame.down() - EARLY)) play(a, CombatAction.GENOS_U2_DOWN);
            if (t == c.frame.down() && c.flew) c.flew = GojoCounterSystem.aloft(a, false);
            return;
        }
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.clearFire();
        // (players move themselves; from here only if one is not where he should be)
        if (t <= SLAM && (!(a instanceof ServerPlayer) || a.position().distanceToSqr(his) > (t < HIT + 2 ? 49 : 9))) SrRushSystem.put(a, his);
        else if (!(a instanceof ServerPlayer) && t < SLAM + 20) SrRushSystem.put(a, his);
        if (t == SLAM && c.flew) {
            GojoCounterSystem.aloft(a, false);
            c.flew = false;
        }
        victim(a, v, c, t);
    }

    /** 0.244: nobody was near enough when he set off; now somebody is, right before him: from here on it is as if he had set off three ticks from it. */
    private static boolean meet(LivingEntity a, Kick c) {
        Vec3 f = c.frame.fwd();
        LivingEntity v = GenosRushSystem.find(a, f, NEAR);
        if (v == null) return false;
        Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
        double on = d.dot(f);
        if (on < 0.2 || d.subtract(f.scale(on)).length() > 1.3 + v.getBbWidth() / 2) return false;
        c.ticks = GO;
        cool(a, CombatConfig.get().genosU2CooldownTicks);
        go(a, c, f, NEAR);
        return true;
    }

    /** The explosion throws him: from here on he has it, or nobody (yet). */
    private static void go(LivingEntity a, Kick c, Vec3 f, double reach) {
        LivingEntity v = GenosRushSystem.find(a, f, reach);
        if (v != null) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            if (Math.abs(v.getY() - a.getY()) > 6 || reach == REACH && d.length() > 3 && d.normalize().dot(f) < Math.cos(Math.toRadians(28))) v = null;
            else if (d.lengthSqr() > 1e-3) f = d.normalize();
        }
        float yaw = (float) (Math.atan2(-f.x, f.z) * 180 / Math.PI);
        turn(a, yaw);
        c.target = v;
        c.frame = v == null ? empty(a, yaw) : frame(a, v, yaw);
        c.flew |= GojoCounterSystem.aloft(a, true);
        if (v == null) {
            READY_AT.put(a, a.level().getGameTime() + c.frame.down() + STAND - GO + MoveRules.ticks(CombatConfig.get().genosU2MissCooldownTicks));
            play(a, CombatAction.GENOS_U2_MISS);
        } else {
            c.whole = v.getMaxHealth() * CombatConfig.get().genosU2DamagePercent / 100f;
            AkazaM1.release(v);
            for (Mob m : a.level().getEntitiesOfClass(Mob.class, a.getBoundingBox().inflate(24), m -> m.getTarget() == a)) m.setTarget(null);
            c.targetFlew = GojoCounterSystem.aloft(v, true);
            SrRushSystem.stun(v, 6);
        }
        NetworkManager.sendKick(a, v == null ? -1 : v.getId(), cooldownLeft(a), c.frame);
    }

    private static void victim(LivingEntity a, LivingEntity v, Kick c, int t) {
        if (c.killed && t == SLAM + 1) CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_DEAD);
        if (t > SLAM || !v.isAlive()) return;
        SrRushSystem.stun(v, 6);
        turn(v, c.frame.yaw + 180);
        Vec3 its = t < HIT ? c.frame.its(HIT) : c.frame.its(t);
        if (!(v instanceof ServerPlayer p)) SrRushSystem.put(v, SrRushSystem.free(v, its.x, its.y, its.z) || t == SLAM ? its : v.position());
        else if (t == SLAM || p.position().distanceToSqr(its) > 9 && SrRushSystem.free(p, its.x, its.y, its.z)) p.connection.teleport(its.x, its.y, its.z, p.getYRot(), p.getXRot());
        v.setDeltaMovement(Vec3.ZERO);
        v.fallDistance = 0;
        v.clearFire();
        if (t == HIT) {
            CombatSystem.playAbilityReaction(v, CombatAction.GENOS_U2_VICTIM);
            // (what would kill it waits for the ground)
            float dmg = c.whole * KICK, can = Math.max(0f, v.getHealth() - 0.5f);
            c.owed = Math.max(0, dmg - can);
            if (Math.min(dmg, can) > 0) SrRushSystem.hit(a, v, Math.min(dmg, can));
        }
        if (t < SLAM) return;
        if (c.targetFlew) GojoCounterSystem.aloft(v, false);
        c.targetFlew = false;
        float rest = c.whole * (1 - KICK) + c.owed;
        SrRushSystem.hit(a, v, rest >= v.getHealth() ? rest + 1 : rest);
        c.killed = !v.isAlive();
        if (c.killed) return;
        if (SrRushSystem.free(v, its.x, its.y - 0.3, its.z)) GenosRushSystem.flight(a, v, 0, new Vec3(0, -0.6, 0)); // (no ground there: it falls on)
        else SrCompassSystem.flatten(v, STANDS - SLAM);
    }

    // ================================================================== where
    /** Nobody: straight on low over the ground, up over steps and slopes and down again after them, till he has flown long enough or something too high (or the wall of a domain) stops him. */
    private static Frame empty(LivingEntity a, float yaw) {
        Vec3 o = a.position();
        double most = SPEED * FLIES, step = 0.25;
        Frame f = new Frame(o.x, o.y, o.z, yaw, false, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        java.util.List<Double> up = new java.util.ArrayList<>();
        up.add(0.0);
        double y = 0, floor = 0;
        for (double d = step; d <= most + 1e-6; d += step) {
            Vec3 to = f.at(d, y, 0);
            if (GojoVoidSystem.kept(a.level(), o.add(0, 1, 0), to.add(0, 1, 0), 0.6).distanceToSqr(to.add(0, 1, 0)) > 1e-6) break;
            double want = Math.min(OVER, d * 0.5), at = Math.max(y - 0.15, Math.min(y + 0.15, floor + want));
            while (at < floor + 1.35 && !SrRushSystem.free(a, to.x, o.y + at, to.z)) at += 0.05;
            if (!SrRushSystem.free(a, to.x, o.y + at, to.z)) break;
            floor = low(a, to, o.y, at);
            y = at;
            up.add(y);
        }
        // (he rises before a step, not in it)
        for (int i = up.size() - 2; i > 0; i--) {
            double at = Math.max(up.get(i), up.get(i + 1) - 0.25);
            Vec3 to = f.at(i * step, at, 0);
            if (SrRushSystem.free(a, to.x, to.y, to.z)) up.set(i, at);
        }
        // (no corners in it)
        for (int k = 0; k < 6; k++) for (int i = 1; i < up.size() - 1; i++) {
            double at = (up.get(i - 1) + 2 * up.get(i) + up.get(i + 1)) / 4;
            Vec3 to = f.at(i * step, at, 0);
            if (SrRushSystem.free(a, to.x, to.y, to.z)) up.set(i, at);
        }
        double d = (up.size() - 1) * step, end = low(a, f.at(d, 0, 0), o.y, y);
        int n = Math.max(3, (int) Math.ceil(d / SPEED));
        float[] way = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            double q = far(i / (double) n) * (up.size() - 1);
            int k = Math.min(up.size() - 1, (int) q);
            way[i] = (float) (double) Mth.lerp(q - k, up.get(k), up.get(Math.min(up.size() - 1, k + 1)));
        }
        // (down over the last ticks, never into what is under him)
        if (y - end < 2.5) for (int i = Math.max(1, n - EARLY - 1); i <= n; i++) {
            double u = (i - (n - EARLY - 2.0)) / (EARLY + 2), at = Mth.lerp(u * u * (3 - 2 * u), way[i], end);
            Vec3 to = f.at(d * far(i / (double) n), at, 0);
            while (at < way[i] && !SrRushSystem.free(a, to.x, o.y + at, to.z)) at += 0.05;
            way[i] = (float) at;
        }
        return new Frame(o.x, o.y, o.z, yaw, false, (float) d, 0, 0, 0, 0, 0, 0, way[n], 0, way);
    }

    /** What he flies over: the ground, or water; both from 'base'. */
    private static double low(LivingEntity a, Vec3 at, double base, double top) {
        double y = top;
        while (y > top - 4 && SrRushSystem.free(a, at.x, base + y - 0.05, at.z) && a.level().getFluidState(net.minecraft.core.BlockPos.containing(at.x, base + y - 0.05, at.z)).isEmpty()) y -= 0.05;
        return y;
    }

    private static Frame frame(LivingEntity a, LivingEntity v, float yaw) {
        Vec3 o = a.position();
        float d = (float) v.position().subtract(o).multiply(1, 0, 1).length(), dy = (float) (v.getY() - o.y), wide = (float) AkazaM1.wide(v), high = v.getBbHeight() - 1.88f, tall = Math.abs(high) < 0.15f ? 0 : Mth.clamp(high * 0.8f, -1.1f, 2.4f);
        // (as far as there is room for each part of it, one after the other)
        float push = 0, rise = 0, on = 0, floor = dy;
        for (float p : new float[]{2.2f, 1.4f, 0.7f, 0}) {
            push = p;
            if (clear(a, v, new Frame(o.x, o.y, o.z, yaw, true, d, dy, wide, tall, p, 0.62f, 0, 0, dy), HIT, BLAST)) break;
        }
        // (the arc: as high and as far back as there is room for, nearly back to where he set off; the ground under its end, never on top of a wall)
        float back = Mth.clamp(0.85f * (d + push), 7, 13), best = -1;
        for (float r = (float) RISE; r >= 0.5f; r -= 0.5f) for (float q = 1; q > -0.01f; q -= 0.125f) {
            float worth = r / (float) RISE + 1.6f * q;
            if (worth <= best) continue;
            Frame g = new Frame(o.x, o.y, o.z, yaw, true, d, dy, wide, tall, push, r, -back * q, 0, dy);
            if (!clear(a, v, g, BLAST, DROP)) continue;
            double at = ground(v, g.its(SLAM), o.y, dy + r);
            if (at > dy + 1.3 && q > 0.01f || !clear(a, v, new Frame(o.x, o.y, o.z, yaw, true, d, dy, wide, tall, push, r, -back * q, 0, (float) at), DROP, SLAM - 2)) continue;
            best = worth;
            rise = r;
            on = -back * q;
            floor = (float) at;
        }
        if (best < 0) floor = (float) ground(v, new Frame(o.x, o.y, o.z, yaw, true, d, dy, wide, tall, push, 0, 0, 0, dy).its(SLAM), o.y, dy + 0.62);
        Frame g = new Frame(o.x, o.y, o.z, yaw, true, d, dy, wide, tall, push, rise, on, floor, floor);
        double own = Math.max(ground(a, g.his(SLAM), o.y, floor + 1.1), floor - 1);
        return new Frame(o.x, o.y, o.z, yaw, true, d, dy, wide, tall, push, rise, on, (float) own, floor);
    }

    private static boolean clear(LivingEntity a, LivingEntity v, Frame f, int from, int to) {
        for (int t = from; t <= to; t++) {
            Vec3 its = f.its(t), his = f.his(t);
            if (!SrRushSystem.free(v, its.x, its.y, its.z) || t > BLAST && !SrRushSystem.free(a, his.x, his.y, his.z)) return false;
        }
        return true;
    }

    /** From 'top' down (both from his feet); nothing within 24 blocks: so deep and no deeper. */
    private static double ground(LivingEntity e, Vec3 at, double base, double top) {
        double y = top;
        for (double by : new double[]{0.25, 0.01}) while (y > top - 24 && SrRushSystem.free(e, at.x, base + y - by, at.z)) y -= by;
        return y;
    }

    // ================================================================== over
    /** Something has stopped him with it on his legs. */
    private static void drop(LivingEntity a, Kick c) {
        if (c.target.isAlive() && !c.target.isRemoved()) GenosRushSystem.flight(a, c.target, 0, Vec3.ZERO);
    }

    private static void grounded(LivingEntity a, Kick c) {
        if (c.flew) GojoCounterSystem.aloft(a, false);
        if (c.targetFlew) GojoCounterSystem.aloft(c.target, false);
        c.flew = c.targetFlew = false;
    }

    /** early = stopped before he set off: only the short cooldown. */
    private static void end(LivingEntity a, Kick c, boolean early) {
        ACTIVE.remove(a);
        grounded(a, c);
        GenosBlazeSystem.soft(a);
        if (early) cool(a, CombatConfig.get().genosU2MissCooldownTicks);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        for (Kick g : ACTIVE.values()) if (g.target == event.getEntity() && g.targetFlew) {
            GojoCounterSystem.aloft(g.target, false);
            g.targetFlew = false;
        }
        Kick c = ACTIVE.remove(event.getEntity());
        if (c == null) return;
        grounded(event.getEntity(), c);
        if (c.target != null && c.ticks < SLAM) drop(event.getEntity(), c);
    }
}
