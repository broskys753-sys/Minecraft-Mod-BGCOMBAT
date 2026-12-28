package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.229: how Genos' first ability ends, by itself (the user's description; it takes the place of the punch upwards and the kick in the air of 0.226).
 * Tick 0 = the last punch of GenosRushSystem lands: the target is thrown AWAY1 blocks back; he goes round it, laid flat and turning like a
 * disc (the user's video), along a half moon that ends behind it (SPIN0-SPIN1); up out of the last turn, the right leg round into
 * its back (KICK): AWAY2 blocks on; low, the arms behind him, the thrusters throw him after it (PUSH), he stops right before it
 * (STOP), joins his open hands: the flame (FIRE-LAST), a cone; AWAY3 blocks, on its back (DOWN).
 * Where both of them are, tick by tick, is worked out here once, walls, steps and edges and all, and sent to the clients (Track): players
 * move themselves along it. The clips: tools/efanim/anims_genos_m1.py (S2_*, the same ticks). Only the end of it kills.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosBlazeSystem {
    /** Phase on the SrBarrageMsg: over (it begins with a TrackMsg). */
    public static final int END = 59;
    public static final int SPIN0 = 10, SPIN1 = 34, KICK = 50, LOOSE = 58, PUSH = 76, STOP = 83, FIRE = 90, LAST = 100, DOWN = 107, LEN = 126, STANDS = 151;
    /* 0.230: slower; from SPIN1 to LOOSE it is slow motion: the leg comes round, is in its back at KICK, goes on through it, and at LOOSE it is flung away. The flame is one blast (FIRE). */
    /** How far it is thrown (blocks): the user's numbers. */
    public static final double AWAY1 = 7, AWAY2 = 10, AWAY3 = 12;
    /** How far from it he is (centre to centre, a man's width): at the punch, the kick, the flame. */
    private static final double AT = 1.75, BEHIND = 1.32, BEFORE = 2.0;
    /** How far out the half moon bulges; how deep an edge has to be for them to stop at it. */
    private static final double BULGE = 4.4, DEEP = 4;
    /** Shares of the whole damage (GenosRushSystem has given 30 and 17 hundredths): the kick, the blast; the rest as it comes down. */
    private static final float W_KICK = 0.15f, W_BLAST = 0.16f, W_END = 0.22f;

    /** x, y, z, yaw (degrees) of both of them, every tick from 0 to LEN; fire = the way of the flame (yaw). */
    public record Track(float[] his, float[] its, double x, double y, double z, float fire) {
        private Vec3 at(float[] of, float t) {
            t = Mth.clamp(t, 0, LEN);
            int i = Math.min(LEN - 1, (int) t);
            float u = t - i;
            return new Vec3(x + Mth.lerp(u, of[i * 4], of[i * 4 + 4]), y + Mth.lerp(u, of[i * 4 + 1], of[i * 4 + 5]), z + Mth.lerp(u, of[i * 4 + 2], of[i * 4 + 6]));
        }

        public Vec3 his(float t) {
            return at(his, t);
        }

        public Vec3 its(float t) {
            return at(its, t);
        }

        private static float yaw(float[] of, float t) {
            t = Mth.clamp(t, 0, LEN);
            int i = Math.min(LEN - 1, (int) t);
            return Mth.lerp(t - i, of[i * 4 + 3], of[i * 4 + 7]);
        }

        /** (Not wrapped: it runs on.) */
        public float hisYaw(float t) {
            return yaw(his, t);
        }

        public float itsYaw(float t) {
            return yaw(its, t);
        }

        public Vec3 way() {
            return Vec3.directionFromRotation(0, fire);
        }
    }

    private static final class Blaze {
        LivingEntity target;
        Track track;
        float whole, owed;
        int ticks;
        boolean flew, targetFlew, killed;
    }

    private static final Map<LivingEntity, Blaze> ACTIVE = new WeakHashMap<>();
    /** He comes down from somewhere: no harm from the fall. {entity, ticks left} */
    private static final Map<LivingEntity, Integer> SOFT = new WeakHashMap<>();

    private GenosBlazeSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Blaze> q : ACTIVE.entrySet()) if (q.getKey() == e && q.getValue().ticks < LAST + 4 || q.getValue().target == e && q.getValue().ticks <= DOWN) return true;
        return false;
    }

    static boolean has(LivingEntity a, LivingEntity v) {
        Blaze c = ACTIVE.get(a);
        return c != null && c.target == v;
    }

    static void soft(LivingEntity a) {
        SOFT.put(a, 80);
    }

    /** The last punch has landed. whole = the damage of the entire move; owed = what of it has been kept back so far. */
    static void begin(LivingEntity a, LivingEntity v, Vec3 fwd, float whole, float owed) {
        Blaze c = new Blaze();
        c.target = v;
        c.whole = whole;
        c.owed = owed;
        c.track = track(a, v, fwd);
        ACTIVE.put(a, c);
        c.flew = GojoCounterSystem.aloft(a, true);
        c.targetFlew = GojoCounterSystem.aloft(v, true);
        if (a instanceof ServerPlayer) NetworkManager.sendAction(a, CombatAction.GENOS_S1_BLAZE, -1);
        else CombatSystem.playAbilityReaction(a, CombatAction.GENOS_S1_BLAZE);
        CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_BLAZED);
        NetworkManager.sendTrack(a, v, GenosRushSystem.cooldownLeft(a), c.track);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Integer left = SOFT.isEmpty() ? null : SOFT.get(a);
        if (left != null) {
            a.fallDistance = 0;
            if (left <= 0 || a.onGround() && left < 77) SOFT.remove(a);
            else SOFT.put(a, left - 1);
        }
        Blaze c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || t >= LEN || t <= DOWN && (!v.isAlive() || v.isRemoved() || v.level() != a.level())) {
            if (t < DOWN && v.isAlive() && !v.isRemoved()) GenosRushSystem.flight(a, v, 0, Vec3.ZERO);
            end(a, c);
            return;
        }
        CombatState s = CombatStates.get(a);
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.fallDistance = 0;
        a.clearFire();
        a.setDeltaMovement(Vec3.ZERO);
        // (players move themselves; from here only if one is not where he should be)
        Vec3 his = c.track.his(t), its = c.track.its(t);
        if (!(a instanceof ServerPlayer)) turn(a, c.track.hisYaw(t));
        if (!(a instanceof ServerPlayer) || a.position().distanceToSqr(his) > 12) SrRushSystem.put(a, his);
        if (t == DOWN + 1 && c.killed) CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_DEAD);
        if (t > DOWN) return;
        SrRushSystem.stun(v, 6);
        turn(v, c.track.itsYaw(t));
        if (!(v instanceof ServerPlayer p)) SrRushSystem.put(v, its);
        else if (t == DOWN || p.position().distanceToSqr(its) > 12) p.connection.teleport(its.x, its.y, its.z, p.getYRot(), p.getXRot());
        v.setDeltaMovement(Vec3.ZERO);
        v.fallDistance = 0;
        if (t < FIRE) v.clearFire();
        if (t == KICK) hurt(a, v, c, c.whole * W_KICK);
        if (t == FIRE + 1) hurt(a, v, c, c.whole * W_BLAST);
        if (t < DOWN) return;
        if (c.targetFlew) GojoCounterSystem.aloft(v, false);
        c.targetFlew = false;
        float rest = c.whole * W_END + c.owed;
        c.owed = 0;
        if (SrRushSystem.free(v, its.x, its.y - 0.4, its.z)) { // (over an edge: it falls on, and what kills it waits down there)
            hurt(a, v, c, rest);
            GenosRushSystem.flight(a, v, c.owed, c.track.its(DOWN).subtract(c.track.its(DOWN - 1)));
            c.owed = 0;
            return;
        }
        SrRushSystem.hit(a, v, rest >= v.getHealth() ? rest + 1 : rest);
        c.killed = !v.isAlive();
        if (!c.killed) SrCompassSystem.flatten(v, STANDS - DOWN);
    }

    /** What would kill it waits. */
    private static void hurt(LivingEntity a, LivingEntity v, Blaze c, float dmg) {
        float can = Math.max(0f, v.getHealth() - 0.5f);
        c.owed += Math.max(0, dmg - can);
        if (Math.min(dmg, can) > 0) SrRushSystem.hit(a, v, Math.min(dmg, can));
    }

    private static void turn(LivingEntity e, float yaw) {
        yaw = Mth.wrapDegrees(yaw);
        e.setYRot(yaw);
        e.setYBodyRot(yaw);
        e.setYHeadRot(yaw);
    }

    private static void end(LivingEntity a, Blaze c) {
        ACTIVE.remove(a);
        grounded(a, c);
        soft(a);
        GenosRushSystem.over(a);
        NetworkManager.sendSrBarrage(a, END, GenosRushSystem.cooldownLeft(a), -1);
    }

    private static void grounded(LivingEntity a, Blaze c) {
        if (c.flew) GojoCounterSystem.aloft(a, false);
        if (c.targetFlew) GojoCounterSystem.aloft(c.target, false);
        c.flew = c.targetFlew = false;
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        for (Blaze g : ACTIVE.values()) if (g.target == event.getEntity() && g.targetFlew) {
            GojoCounterSystem.aloft(g.target, false);
            g.targetFlew = false;
        }
        Blaze c = ACTIVE.remove(event.getEntity());
        if (c == null) return;
        grounded(event.getEntity(), c);
        if (c.ticks < DOWN && c.target.isAlive()) GenosRushSystem.flight(event.getEntity(), c.target, 0, Vec3.ZERO);
    }

    // ================================================================== where
    /** Somebody on his way: walls stop him, a step does not, he falls where there is no ground. */
    private static final class Walker {
        final LivingEntity e;
        double x, y, z, vy;
        /** Something was in the way. */
        boolean stuck;

        Walker(LivingEntity e, Vec3 at) {
            this.e = e;
            x = at.x;
            y = at.y;
            z = at.z;
        }

        Walker copy() {
            Walker w = new Walker(e, pos());
            w.vy = vy;
            return w;
        }

        Vec3 pos() {
            return new Vec3(x, y, z);
        }

        /** How far down the ground is there (24 = none). */
        double drop(double px, double py, double pz) {
            double d = 0;
            for (double by : new double[]{0.5, 0.0625}) while (d < 24 && SrRushSystem.free(e, px, py - d - by, pz)) d += by;
            return d;
        }

        /** To that place, in small steps; edge = not over a deep one. */
        void go(double tx, double tz, boolean edge) {
            double dx = tx - x, dz = tz - z;
            int n = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) / 0.25));
            for (int i = 0; i < n; i++) {
                double nx = x + dx / n, nz = z + dz / n, up = 0;
                while (up <= 1.01 && !SrRushSystem.free(e, nx, y + up, nz)) up += 0.125;
                if (up > 1.01 || edge && drop(nx, y + up, nz) > DEEP) {
                    stuck = true;
                    return;
                }
                x = nx;
                z = nz;
                y += up;
                if (up > 0) vy = Math.max(vy, 0);
            }
        }

        /** One tick of falling (glue = he keeps to the ground, down a step too). */
        void fall(boolean glue) {
            double d = drop(x, y, z);
            if (vy <= 0 && (d < 0.07 || glue && d <= 1.1)) {
                y -= d;
                vy = 0;
                return;
            }
            if (vy > 0 && !SrRushSystem.free(e, x, y + vy, z)) vy = 0;
            if (vy < 0 && d <= -vy) {
                y -= d;
                vy = 0;
                return;
            }
            y += vy;
            vy -= 0.09;
        }
    }

    private static void note(float[] of, int t, Walker w, Vec3 o, float yaw) {
        of[t * 4] = (float) (w.x - o.x);
        of[t * 4 + 1] = (float) (w.y - o.y);
        of[t * 4 + 2] = (float) (w.z - o.z);
        of[t * 4 + 3] = yaw;
    }

    private static float yaw(Vec3 way) {
        return (float) (Math.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
    }

    private static double slowing(double t, double from, double to, double pow) {
        return 1 - Math.pow(1 - Mth.clamp((t - from) / (to - from), 0, 1), pow);
    }

    /** Round it: from 'from' to 'to', bulging to one side (+1 = his right). */
    private static Vec3 moon(Vec3 from, Vec3 to, int side, double bulge, double t) {
        double s = Mth.clamp((t - SPIN0) / (SPIN1 - SPIN0), 0, 1), u = s - 0.5 * Math.sin(2 * Math.PI * s) / (2 * Math.PI);
        Vec3 way = to.subtract(from).multiply(1, 0, 1), rt = new Vec3(-way.z, 0, way.x);
        if (rt.lengthSqr() > 1e-6) rt = rt.normalize();
        return from.lerp(to, (1 - Math.cos(Math.PI * u)) / 2).add(rt.scale(side * bulge * Math.sin(Math.PI * u)));
    }

    /** Whether he gets there like that. */
    private static boolean round(Walker he, Vec3 to, int side, double bulge) {
        Walker w = he.copy();
        Vec3 from = he.pos();
        for (int t = SPIN0 + 1; t <= SPIN1; t++) {
            Vec3 p = moon(from, to, side, bulge, t);
            w.go(p.x, p.z, true);
            if (w.stuck) return false;
            w.fall(true);
        }
        return Math.abs(w.y - to.y) < 1.6;
    }

    static Track track(LivingEntity a, LivingEntity v, Vec3 fwd) {
        double wide = AkazaM1.wide(v), k = 1 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        Vec3 o = a.position();
        float[] his = new float[(LEN + 1) * 4], its = new float[(LEN + 1) * 4];
        Walker he = new Walker(a, o), it = new Walker(v, v.position());
        float yaw0 = yaw(fwd);
        // the punch
        Vec3 from = it.pos();
        it.vy = 0.30 * k;
        for (int t = 0; t <= KICK; t++) {
            if (t > 0 && !it.stuck) {
                double d = AWAY1 * k * slowing(t, 0, 15, 1.7);
                it.go(from.x + fwd.x * d, from.z + fwd.z * d, true);
            }
            if (t > 0) it.fall(t > 7);
            note(its, t, it, o, yaw0 + 180);
        }
        // half round it: right behind it if there is room, else as far round as he gets
        Vec3 mark = it.pos(), end = null;
        int side = 1;
        double bulge = 0;
        search:
        for (int off : new int[]{0, 25, -25, 50, -50, 80, -80, 115, -115}) {
            double g = off * Mth.DEG_TO_RAD, c = Math.cos(g), n = Math.sin(g);
            Vec3 out = new Vec3(fwd.x * c - fwd.z * n, 0, fwd.z * c + fwd.x * n);
            Vec3 to = mark.add(out.scale(BEHIND + wide));
            if (!SrRushSystem.free(a, to.x, to.y + 0.02, to.z) && !SrRushSystem.free(a, to.x, to.y + 1.02, to.z)) continue;
            for (double b : Math.abs(off) < 80 ? new double[]{BULGE, 3.0, 2.0} : new double[]{BULGE, 3.0, 2.0, 1.1, 0.5}) for (int s : off > 0 ? new int[]{-1, 1} : new int[]{1, -1}) {
                // (never through it)
                if (!round(he, to, s, b)) continue;
                end = to;
                side = s;
                bulge = b;
                break search;
            }
        }
        // (no way round: straight up to it)
        if (end == null) end = mark.subtract(fwd.scale(BEHIND + wide));
        Vec3 start = he.pos();
        for (int t = 0; t <= SPIN1; t++) {
            if (t > SPIN0) {
                Vec3 p = moon(start, end, side, bulge, t);
                he.go(p.x, p.z, true);
            }
            if (t > 0) he.fall(true);
            note(his, t, he, o, yaw0);
        }
        Vec3 way = mark.subtract(he.pos()).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? fwd : way.normalize();
        float yaw1 = yaw(way), turn = -side * Mth.positiveModulo(side * (yaw0 - yaw1), 360f); // (always towards it)
        if (Math.abs(turn) > 330) turn += side * 360;
        for (int t = SPIN0; t <= SPIN1; t++) his[t * 4 + 3] = yaw0 + turn * (t - SPIN0) / (SPIN1 - SPIN0);
        yaw1 = yaw0 + turn;
        for (int t = SPIN1 + 1; t <= PUSH; t++) {
            he.fall(true);
            note(his, t, he, o, yaw1);
        }
        // the kick; it turns round as it flies, and sees him come
        from = it.pos();
        it.stuck = false;
        float back = Mth.wrapDegrees(yaw1 - yaw0);
        for (int t = KICK + 1; t <= FIRE; t++) {
            if (t == LOOSE + 1) it.vy = 0.34 * k;
            if (!it.stuck) { // (0.230: first only pushed along by the leg, slowly)
                double slow = 0.55 * k * Math.min(1, (t - KICK) / (double) (LOOSE - KICK)), d = slow + (AWAY2 * k - 0.55 * k) * slowing(t, LOOSE, LOOSE + 12, 1.6);
                it.go(from.x + way.x * d, from.z + way.z * d, true);
            }
            if (t > LOOSE) it.fall(t > LOOSE + 7);
            else if (SrRushSystem.free(v, it.x, it.y + 0.02 * k, it.z)) it.y += 0.02 * k;
            note(its, t, it, o, yaw0 + 180 + back * (float) Mth.clamp((t - LOOSE - 1) / 9.0, 0, 1));
        }
        // after it
        Vec3 there = it.pos().subtract(way.scale(BEFORE + wide)), here = he.pos();
        double far = there.subtract(here).dot(way);
        for (int t = PUSH + 1; t <= LEN; t++) {
            double d = far * slowing(t, PUSH, STOP, 1.5);
            if (t > FIRE) d -= 1.1 * slowing(t, FIRE, LAST, 2.2); // (pushed back by it)
            he.stuck = false;
            he.go(here.x + way.x * d, here.z + way.z * d, true);
            he.fall(true);
            note(his, t, he, o, yaw1);
        }
        // the flame
        from = it.pos();
        it.vy = 0.46 * k;
        it.stuck = false;
        for (int t = FIRE + 1; t <= LEN; t++) {
            if (!it.stuck && t <= DOWN) {
                double d = AWAY3 * k * slowing(t, FIRE, DOWN, 1.45);
                it.go(from.x + way.x * d, from.z + way.z * d, false);
            }
            it.fall(false);
            note(its, t, it, o, yaw0 + 180 + back);
        }
        return new Track(his, its, o.x, o.y, o.z, yaw1);
    }
}
