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
 * 0.227: Genos' second ability (X), the user's five phases. First part, ticks from the key on: the right up from below (P1),
 * the left across from his left to his right (P2), the right loaded, out at the throat (SHOT). Second part, ticks from SHOT on:
 * the arm comes off and flies on, level, FAR blocks, the target by the throat; just before it gets there the thrusters of his
 * back and legs light (LIGHT), he goes after it slantwise, RISE blocks up (OFF), while the arm comes back dragging the target;
 * they meet in the air (MEET), he holds it up on his own arm (till DIVE) and slams it into the ground (SLAM).
 * Where everybody is in the second part = Frame, made here and sent to the clients (GrabMsg): players move themselves along it.
 * The clips: tools/efanim/anims_genos_grab.py (same ticks). Damage: genosS2DamagePercent; only the ground kills.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosGrabSystem {
    /** Phases on the SrBarrageMsg: the key (with whom he has), nobody any more, over. */
    public static final int START = 60, LOST = 61, END = 62;
    public static final int GO = 2, P1 = 6, P2 = 13, SHOT = 27, LEN1 = 46;
    public static final int LIGHT = 12, OFF = 17, MEET = 24, DIVE = 32, SLAM = 38, LEN2 = 58, STANDS = 82;
    public static final double FAR = 15, RISE = 5;
    /** From how far he takes it on; how far in front of him it is at SHOT (centre to centre). */
    private static final double REACH = 4.5, AT = 1.42;
    /** How high it hangs over the ground meanwhile. */
    private static final double HANGS = 0.35;
    /** {tick, how far in front of him it is} in the first part; {tick, how far the punches carry him}. */
    private static final double[][] DIST = {{P1, 1.12}, {P1 + 3, 1.3}, {P2 - 1, 1.3}, {P2, 1.16}, {P2 + 3, 1.42}, {SHOT, AT}}, ON = {{P1, 0}, {P2 - 2, 0}, {P2 + 1, 0.35}};
    /** Its throat against his fist (anims_genos_grab.py prints it): {tick, in front of him, up, to his right}. */
    private static final double[][] HOLD = {{MEET, 1.38, 0.07, 0.14}, {26, 1.24, 0, 0.15}, {27, 0.99, 0.08, 0.19}, {28, 0.77, 0.20, 0.25}, {29, 0.67, 0.21, 0.29}, {DIVE, 0.63, 0.21, 0.29},
            {33, 0.71, 0.10, 0.24}, {34, 0.71, -0.48, 0.23}, {35, 0.60, -0.50, 0.22}, {36, 0.53, -0.38, 0.22}, {37, 0.47, -0.26, 0.22}, {SLAM, 0.39, -0.13, 0.14}};
    /** What each blow is worth: the ground has the rest. */
    private static final float W1 = 0.15f, W2 = 0.15f, W3 = 0.20f;

    private GenosGrabSystem() {}

    private static double at(double[][] table, float t, int col) {
        if (t <= table[0][0]) return table[0][col];
        for (int i = 1; i < table.length; i++) if (t < table[i][0]) return Mth.lerp((t - table[i - 1][0]) / (table[i][0] - table[i - 1][0]), table[i - 1][col], table[i][col]);
        return table[table.length - 1][col];
    }

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** The first part at tick t (d0 = how far it was at first): {how far he has come, how far in front of him it is}. */
    public static double[] plan(double d0, float t, LivingEntity v) {
        double near = AkazaM1.wide(v), way = Math.max(0, d0 - DIST[0][1] - near), u = Mth.clamp((t - GO) / (P1 - GO), 0, 1);
        double he = way * (1 - Math.pow(1 - u, 1.4)) + at(ON, t, 1);
        return new double[]{he, t < P1 ? Math.max(d0 - he, DIST[0][1] + near) : at(DIST, t, 1) + near};
    }

    public static double empty() {
        return DIST[0][1] + 0.9;
    }

    /** x, y, z = his feet at SHOT; yaw = the way it goes; wide = how much wider than a man it is; far = how far the arm gets, over = how high it carries it; mid, rise = where the two meet, from
     *  where he stood; own, floor = the ground under him and under it there (from y). */
    public record Frame(double x, double y, double z, float yaw, float wide, float far, float over, float mid, float rise, float own, float floor) {
        public Vec3 fwd() {
            return Vec3.directionFromRotation(0, yaw);
        }

        private Vec3 at(double f, double up, double right) {
            Vec3 w = fwd();
            return new Vec3(x + w.x * f - w.z * right, y + up, z + w.z * f + w.x * right);
        }

        /** {ahead, up} */
        private double[] he(float t) {
            if (t <= OFF) return new double[]{0, 0};
            if (t <= MEET) {
                double u = 1 - Math.pow(1 - (t - OFF) / (MEET - OFF), 1.5);
                return new double[]{mid * u, rise * u};
            }
            double top = rise + 0.3 * ease(t, MEET, DIVE), on = mid + 0.4 * ease(t, MEET, DIVE);
            if (t <= DIVE) return new double[]{on, top};
            double u = Math.min(1, (t - DIVE) / (SLAM - DIVE));
            return new double[]{on + 1.1 * u, Mth.lerp(Math.pow(u, 1.8), top, own)};
        }

        /** Where he is (his feet) at tick t. */
        public Vec3 his(float t) {
            double[] p = he(t);
            return at(p[0], p[1], 0);
        }

        /** Where the one he has is. */
        public Vec3 its(float t) {
            double d0 = AT + wide;
            if (t <= OFF) {
                double u = Mth.clamp((t - 1) / (OFF - 1), 0, 1);
                return at(d0 + far * (1 - Math.pow(1 - u, 1.6)), over * ease(t, 0.5, 5), 0);
            }
            if (t < MEET) {
                double[] p = he(MEET);
                double u = Math.pow((t - OFF) / (MEET - OFF), 1.35);
                return at(Mth.lerp(u, d0 + far, p[0] + HOLD[0][1] + wide), Mth.lerp(u, over, p[1] + HOLD[0][2]), HOLD[0][3] * u);
            }
            double[] p = he(Math.min(t, SLAM));
            double down = ease(t, DIVE + 2, SLAM);
            return at(p[0] + GenosGrabSystem.at(HOLD, t, 1) + wide, t >= SLAM ? floor : Mth.lerp(down, p[1] + GenosGrabSystem.at(HOLD, t, 2), Math.max(floor, p[1] - 0.13)), GenosGrabSystem.at(HOLD, t, 3));
        }
    }

    private static final class Grab {
        LivingEntity target;
        Vec3 fwd, origin, spot;
        double d0, baseY;
        /** null till SHOT; ticks count from there again. */
        Frame frame;
        float whole, owed;
        int ticks;
        boolean flew, targetFlew, killed;
    }

    private static final Map<LivingEntity, Grab> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** Nothing else reaches the two of them (GenosRushSystem.filmed asks). */
    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Grab> q : ACTIVE.entrySet()) {
            Grab c = q.getValue();
            if (c.target != null && (q.getKey() == e && (c.frame == null || c.ticks < SLAM + 8) || c.target == e && (c.frame == null || c.ticks <= SLAM))) return true;
        }
        return false;
    }

    static boolean has(LivingEntity a, LivingEntity v) {
        Grab c = ACTIVE.get(a);
        return c != null && c.target == v;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    /** 0.233: his flight (GenosFlySystem) is the same ability: one cooldown. */
    static void cool(LivingEntity a, int ticks) {
        READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(ticks));
    }

    static void over(LivingEntity a) {
        MoveRules.over(READY_AT, a);
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || GenosRushSystem.isBusy(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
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
        Grab c = new Grab();
        c.fwd = Vec3.directionFromRotation(0, a.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = a.position();
        LivingEntity t = c.target = GenosRushSystem.find(a, c.fwd, REACH);
        if (t != null) {
            Vec3 d = t.position().subtract(a.position()).multiply(1, 0, 1);
            if (d.lengthSqr() > 1e-3) c.fwd = d.normalize();
            c.d0 = d.length();
            c.spot = t.position();
            c.baseY = t.getY();
            c.whole = t.getMaxHealth() * CombatConfig.get().genosS2DamagePercent / 100f;
            AkazaM1.release(t);
            for (Mob m : a.level().getEntitiesOfClass(Mob.class, a.getBoundingBox().inflate(24), m -> m.getTarget() == a)) m.setTarget(null);
        }
        turn(a, (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI));
        ACTIVE.put(a, c);
        READY_AT.put(a, a.level().getGameTime() + (t == null ? LEN1 + MoveRules.ticks(CombatConfig.get().genosS2MissCooldownTicks) : MoveRules.ticks(CombatConfig.get().genosS2CooldownTicks)));
        play(a, CombatAction.GENOS_S2);
        NetworkManager.sendSrBarrage(a, START, cooldownLeft(a), t == null ? -1 : t.getId());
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

    /** Nobody (any more): the rest of it into the air. */
    private static void lost(LivingEntity a, Grab c) {
        c.target = null;
        READY_AT.put(a, a.level().getGameTime() + LEN1 - c.ticks + MoveRules.ticks(CombatConfig.get().genosS2MissCooldownTicks));
        NetworkManager.sendSrBarrage(a, LOST, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Grab c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        CombatState s = CombatStates.get(a);
        boolean second = c.frame != null, over = t >= (second ? LEN2 : LEN1);
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || over || v == null && s.type().isIncapacitated()) {
            if (v != null && !over && (!second || t < SLAM)) drop(a, c);
            end(a, c, !second && t <= P1 && !over);
            return;
        }
        if (v != null && (!second || t < SLAM) && (!v.isAlive() || v.isRemoved() || v.level() != a.level())) {
            if (second) end(a, c, false);
            else lost(a, c);
            return;
        }
        if (v == null) {
            a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            return;
        }
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.fallDistance = 0;
        a.clearFire();
        if (second) second(a, v, c, t);
        else first(a, v, c, t);
    }

    private static void first(LivingEntity a, LivingEntity v, Grab c, int t) {
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        double[] pl = plan(c.d0, t, v);
        if (!(a instanceof ServerPlayer)) SrRushSystem.put(a, new Vec3(c.origin.x + c.fwd.x * pl[0], a.getY(), c.origin.z + c.fwd.z * pl[0]));
        double along = a.position().subtract(c.origin).dot(c.fwd);
        if (t == P1 + 2 && pl[0] - along > 1.6) {
            // a hole, a fence: he never got to it
            SrRushSystem.stun(v, 5);
            lost(a, c);
            return;
        }
        SrRushSystem.face(v, a);
        SrRushSystem.stun(v, 6);
        Vec3 to = t < P1 ? c.spot : c.origin.add(c.fwd.scale((Math.abs(pl[0] - along) > 1.2 && t > P1 + 2 ? along : pl[0]) + pl[1]));
        follow(c, v, to);
        SrRushSystem.put(v, GenosRushSystem.reach(v, to.x, c.baseY, to.z) ? new Vec3(to.x, c.baseY, to.z) : v.position());
        v.clearFire();
        if (t == P1) CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S2_HIT);
        if (t == P1 || t == P2) hurt(a, v, c, c.whole * (t == P1 ? W1 : W2));
        if (t != SHOT) return;
        // by the throat, and off
        hurt(a, v, c, c.whole * W3);
        c.frame = frame(a, v, c);
        c.ticks = 0;
        c.flew = GojoCounterSystem.aloft(a, true);
        c.targetFlew = GojoCounterSystem.aloft(v, true);
        play(a, CombatAction.GENOS_S2_PULL);
        CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S2_HELD);
        NetworkManager.sendGrab(a, v, cooldownLeft(a), c.frame);
    }

    private static void second(LivingEntity a, LivingEntity v, Grab c, int t) {
        a.setDeltaMovement(Vec3.ZERO);
        // (players move themselves; from here only if one is not where he should be)
        Vec3 his = c.frame.his(t), its = c.frame.its(t);
        if (t <= SLAM && (!(a instanceof ServerPlayer) || a.position().distanceToSqr(his) > 9)) SrRushSystem.put(a, his);
        if (t == SLAM && c.flew) {
            GojoCounterSystem.aloft(a, false);
            c.flew = false;
        }
        if (c.killed && t == SLAM + 1) CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_DEAD);
        if (t > SLAM || !v.isAlive()) return;
        SrRushSystem.stun(v, 6);
        turn(v, c.frame.yaw + 180);
        if (!(v instanceof ServerPlayer p)) SrRushSystem.put(v, SrRushSystem.free(v, its.x, its.y, its.z) || t == SLAM ? its : v.position());
        else if (t == SLAM || p.position().distanceToSqr(its) > 9 && SrRushSystem.free(p, its.x, its.y, its.z)) p.connection.teleport(its.x, its.y, its.z, p.getYRot(), p.getXRot());
        v.setDeltaMovement(Vec3.ZERO);
        v.fallDistance = 0;
        v.clearFire();
        if (t < SLAM) return;
        if (c.targetFlew) GojoCounterSystem.aloft(v, false);
        c.targetFlew = false;
        float rest = c.whole * (1 - W1 - W2 - W3) + c.owed;
        c.owed = 0;
        SrRushSystem.hit(a, v, rest >= v.getHealth() ? rest + 1 : rest);
        c.killed = !v.isAlive();
        if (c.killed) return;
        if (SrRushSystem.free(v, its.x, its.y - 0.3, its.z)) GenosRushSystem.flight(a, v, 0, new Vec3(0, -0.6, 0)); // (no ground there: it falls on)
        else SrCompassSystem.flatten(v, STANDS - SLAM);
    }

    /** What would kill it waits for the ground. */
    private static void hurt(LivingEntity a, LivingEntity v, Grab c, float dmg) {
        float can = Math.max(0f, v.getHealth() - 0.5f);
        c.owed += Math.max(0, dmg - can);
        if (Math.min(dmg, can) > 0) SrRushSystem.hit(a, v, Math.min(dmg, can));
    }

    // ================================================================== where
    /** How far it can be carried like this before something stops it. */
    private static double way(LivingEntity v, Frame f, double over) {
        double d = 0, from = AT + f.wide;
        for (; d + 0.25 <= FAR; d += 0.25) {
            Vec3 to = f.at(from + d + 0.25, over * Math.min(1, (d + 0.5) / 1.5), 0);
            if (!SrRushSystem.free(v, to.x, to.y, to.z)) break;
        }
        return d + 0.25 > FAR ? FAR : d;
    }

    private static Frame frame(LivingEntity a, LivingEntity v, Grab c) {
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI), wide = (float) AkazaM1.wide(v);
        Vec3 o = a.position();
        Frame f = new Frame(o.x, o.y, o.z, yaw, wide, 0, (float) HANGS, 0, 0, 0, 0);
        // level; a step in the way: a little higher
        double over = HANGS, far = way(v, f, over);
        for (double up : new double[]{HANGS + 0.5, HANGS + 1}) {
            if (far >= FAR) break;
            double w = way(v, f, up);
            if (w > far + 2) {
                far = w;
                over = up;
            }
        }
        // where they can meet: halfway, five up; under a roof lower, before a wall nearer
        // (with the wall at its back: a little backwards; never down on top of the wall, unless there is no other way)
        double want = far * 0.5;
        double[] mids = {want, want * 0.67, want * 0.33, 0, -0.6, -1.3};
        Frame best = null;
        search:
        for (int high = 0; high < 2; high++) for (double rise = RISE; rise >= 0; rise -= 0.5) for (double mid : mids) {
            Frame g = new Frame(o.x, o.y, o.z, yaw, wide, (float) far, (float) over, (float) mid, (float) rise, 0, 0);
            if (!clear(a, v, g) || high == 0 && ground(v, g.at(mid + 1.5 + HOLD[HOLD.length - 1][1] + wide, 0, HOLD[HOLD.length - 1][3]), rise + 0.1) > over + 0.9) continue;
            best = g;
            break search;
        }
        if (best == null) best = new Frame(o.x, o.y, o.z, yaw, wide, (float) far, (float) over, 0, 0, 0, 0);
        // the ground there
        double top = best.rise + 0.1;
        Vec3 his = best.at(best.mid + 1.5, 0, 0), its = best.at(best.mid + 1.5 + HOLD[HOLD.length - 1][1] + wide, 0, HOLD[HOLD.length - 1][3]);
        double floor = ground(v, its, top), own = Math.max(ground(a, his, top), floor - 1);
        return new Frame(o.x, o.y, o.z, yaw, wide, (float) far, (float) over, best.mid, best.rise, (float) own, (float) floor);
    }

    /** Neither of them runs into anything on the way to where they meet and over the place it goes down. */
    private static boolean clear(LivingEntity a, LivingEntity v, Frame f) {
        for (float t = OFF + 1; t <= DIVE; t++) {
            Vec3 his = f.his(t), its = f.its(t);
            if (!SrRushSystem.free(a, his.x, his.y, his.z) || !SrRushSystem.free(v, its.x, its.y, its.z)) return false;
        }
        Vec3 his = f.at(f.mid + 1.5, f.rise + 0.1, 0), its = f.at(f.mid + 1.9 + f.wide, f.rise + 0.1, 0.14);
        return SrRushSystem.free(a, his.x, his.y, his.z) && SrRushSystem.free(v, its.x, its.y, its.z);
    }

    /** From 'top' down (both from y); nothing within 24 blocks: so deep and no deeper. */
    private static double ground(LivingEntity e, Vec3 at, double top) {
        double y = top;
        for (double by : new double[]{0.25, 0.01}) while (y > top - 24 && SrRushSystem.free(e, at.x, at.y + y - by, at.z)) y -= by;
        return y;
    }

    /** The ground it is driven over: up a step, down with the slope. */
    private static void follow(Grab c, LivingEntity v, Vec3 to) {
        if (!SrRushSystem.free(v, to.x, c.baseY, to.z)) {
            for (double up = 0.25; up <= 1.01; up += 0.25) if (SrRushSystem.free(v, to.x, c.baseY + up, to.z)) {
                c.baseY += up;
                return;
            }
            return;
        }
        for (int i = 0; i < 4 && SrRushSystem.free(v, to.x, c.baseY - 0.125, to.z); i++) c.baseY -= 0.125;
    }

    // ================================================================== over
    /** Something has stopped him with it in his hand. */
    private static void drop(LivingEntity a, Grab c) {
        LivingEntity v = c.target;
        if (v.isAlive() && !v.isRemoved()) GenosRushSystem.flight(a, v, 0, Vec3.ZERO);
    }

    private static void grounded(LivingEntity a, Grab c) {
        if (c.flew) GojoCounterSystem.aloft(a, false);
        if (c.targetFlew) GojoCounterSystem.aloft(c.target, false);
        c.flew = c.targetFlew = false;
    }

    /** early = stopped before he struck: only the short cooldown. */
    private static void end(LivingEntity a, Grab c, boolean early) {
        ACTIVE.remove(a);
        grounded(a, c);
        GenosBlazeSystem.soft(a);
        if (early) READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosS2MissCooldownTicks));
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        for (Grab g : ACTIVE.values()) if (g.target == event.getEntity() && g.targetFlew) {
            GojoCounterSystem.aloft(g.target, false);
            g.targetFlew = false;
        }
        Grab c = ACTIVE.remove(event.getEntity());
        if (c == null) return;
        grounded(event.getEntity(), c);
        if (c.target != null && (c.frame == null || c.ticks < SLAM)) drop(event.getEntity(), c);
    }
}
