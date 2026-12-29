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
 * 0.229 (0.232: straight on, no way round it and no kick any more: the user's wish): the end of Genos' first ability, by itself after the last punch of the flurry (GenosRushSystem.FIN = 0 here): it is thrown
 * AWAY1 blocks; both arms behind him he gathers, off after it (PUSH), stops short of it (STOP), joins his open hands: one blast (FIRE); AWAY3 blocks, on its back (DOWN).
 * The key of his second ability once the blast is out (ask): when it is down the arm goes after it as well: GenosHurl (same class for both: Blaze.track.hurl).
 * Where both of them are, tick by tick, is worked out once, walls, steps and edges and all, and sent to the clients (Track): players
 * move themselves along it. The clips: tools/efanim/anims_genos_m1.py (S2_*, the same ticks). Only the end of it kills.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosBlazeSystem {
    /** Phase on the SrBarrageMsg: over (it begins with a TrackMsg). */
    public static final int END = 59;
    public static final int PUSH = 26, STOP = 33, FIRE = 40, LAST = 50, DOWN = 57, LEN = 76, STANDS = 101;
    /** 0.232: the key of his second ability during it (AbilityMsg); from which tick on, till which one the arm goes (the user: the whole of this first; pressed from the blast on). */
    public static final int ARM = 18, ARM_FROM = DOWN + 1, ARM_TILL = LEN - 2;
    /** How far it is thrown (blocks): the user's numbers. */
    public static final double AWAY1 = 7, AWAY3 = 12;
    /** How far from it he is as he stops (centre to centre, a man's width); how deep an edge has to be for them to stop at it. */
    private static final double BEFORE = 2.0, DEEP = 4;
    /** Shares of the whole damage (GenosRushSystem has given 30 and 17 hundredths): the blast; the rest as it comes down. */
    private static final float W_BLAST = 0.28f, W_END = 0.25f;

    /** x, y, z, yaw (degrees) of both of them, every tick from 0 on; fire = the way of the flame, of the throw (yaw); hurl = it is GenosHurl's. */
    public record Track(float[] his, float[] its, double x, double y, double z, float fire, boolean hurl) {
        public int len() {
            return hurl ? GenosHurl.LEN : LEN;
        }

        public int down() {
            return hurl ? GenosHurl.DOWN : DOWN;
        }

        private Vec3 at(float[] of, float t) {
            t = Mth.clamp(t, 0, len());
            int i = Math.min(len() - 1, (int) t);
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
            t = Mth.clamp(t, 0, of.length / 4 - 1);
            int i = Math.min(of.length / 4 - 2, (int) t);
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
    /** 0.232: who has pressed the key of his second, when. */
    private static final Map<LivingEntity, Long> ASKED = new WeakHashMap<>();

    private GenosBlazeSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Blaze> q : ACTIVE.entrySet()) if (q.getKey() == e && q.getValue().ticks < (q.getValue().track.hurl ? GenosHurl.HURL + 12 : LAST + 4) || q.getValue().target == e && q.getValue().ticks <= q.getValue().track.down()) return true;
        return false;
    }

    static boolean has(LivingEntity a, LivingEntity v) {
        Blaze c = ACTIVE.get(a);
        return c != null && c.target == v;
    }

    static void soft(LivingEntity a) {
        SOFT.put(a, 80);
    }

    /** 0.232: the key of his second ability: the arm goes after it (as soon as it can). */
    public static void ask(LivingEntity a) {
        Blaze c = ACTIVE.get(a);
        if (c != null && !c.track.hurl && c.ticks >= FIRE && c.ticks <= ARM_TILL) ASKED.put(a, a.level().getGameTime());
    }

    private static void hurl(LivingEntity a, LivingEntity v, Blaze c) {
        c.track = GenosHurl.track(a, v, c.track, c.ticks);
        c.ticks = 0;
        c.targetFlew = GojoCounterSystem.aloft(v, true);
        if (a instanceof ServerPlayer) NetworkManager.sendAction(a, CombatAction.GENOS_S1_HURL, -1);
        else CombatSystem.playAbilityReaction(a, CombatAction.GENOS_S1_HURL);
        CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_HURLED);
        NetworkManager.sendTrack(a, v, GenosRushSystem.cooldownLeft(a), c.track);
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
        ++c.ticks;
        LivingEntity v = c.target;
        Long asked = ASKED.get(a);
        if (asked != null && c.ticks >= ARM_FROM) {
            ASKED.remove(a);
            // (not if it is dead, or has fallen on over an edge)
            if (!c.track.hurl && v.isAlive() && !v.isRemoved() && v.level() == a.level() && v.position().distanceToSqr(c.track.its(DOWN)) < 6) hurl(a, v, c);
        }
        final int t = c.ticks, down = c.track.down();
        final boolean hurl = c.track.hurl;
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || t >= c.track.len() || t <= down && (!v.isAlive() || v.isRemoved() || v.level() != a.level())) {
            if (t < down && v.isAlive() && !v.isRemoved()) GenosRushSystem.flight(a, v, 0, Vec3.ZERO);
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
        if (t == down + 1 && c.killed) CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_DEAD);
        if (t > down) return;
        SrRushSystem.stun(v, 6);
        turn(v, c.track.itsYaw(t));
        if (!(v instanceof ServerPlayer p)) SrRushSystem.put(v, its);
        else if (t == down || p.position().distanceToSqr(its) > 12) p.connection.teleport(its.x, its.y, its.z, p.getYRot(), p.getXRot());
        v.setDeltaMovement(Vec3.ZERO);
        v.fallDistance = 0;
        if (hurl || t < FIRE) v.clearFire();
        float arm = v.getMaxHealth() * dev.bgblades.config.CombatConfig.get().genosS1ArmPercent / 100f;
        if (hurl && t == GenosHurl.GRIP) hurt(a, v, c, arm * GenosHurl.W_GRIP);
        if (hurl && t == GenosHurl.HURL) hurt(a, v, c, arm * GenosHurl.W_HURL);
        if (!hurl && t == FIRE + 1) hurt(a, v, c, c.whole * W_BLAST);
        if (t < down) return;
        if (c.targetFlew) GojoCounterSystem.aloft(v, false);
        c.targetFlew = false;
        float rest = (hurl ? arm * GenosHurl.W_END : c.whole * W_END) + c.owed;
        c.owed = 0;
        if (SrRushSystem.free(v, its.x, its.y - 0.4, its.z)) { // (over an edge: it falls on, and what kills it waits down there)
            hurt(a, v, c, rest);
            GenosRushSystem.flight(a, v, c.owed, c.track.its(down).subtract(c.track.its(down - 1)));
            c.owed = 0;
            return;
        }
        SrRushSystem.hit(a, v, rest >= v.getHealth() ? rest + 1 : rest);
        c.killed = !v.isAlive();
        if (!c.killed) SrCompassSystem.flatten(v, hurl ? GenosHurl.STANDS - down : STANDS - DOWN);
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
        ASKED.remove(a);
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
        if (c.ticks < c.track.down() && c.target.isAlive()) GenosRushSystem.flight(event.getEntity(), c.target, 0, Vec3.ZERO);
    }

    // ================================================================== where
    /** Somebody on his way: walls stop him, a step does not, he falls where there is no ground. */
    static final class Walker {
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

    static void note(float[] of, int t, Walker w, Vec3 o, float yaw) {
        of[t * 4] = (float) (w.x - o.x);
        of[t * 4 + 1] = (float) (w.y - o.y);
        of[t * 4 + 2] = (float) (w.z - o.z);
        of[t * 4 + 3] = yaw;
    }

    private static float yaw(Vec3 way) {
        return (float) (Math.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
    }

    static double slowing(double t, double from, double to, double pow) {
        return 1 - Math.pow(1 - Mth.clamp((t - from) / (to - from), 0, 1), pow);
    }

    static Track track(LivingEntity a, LivingEntity v, Vec3 fwd) {
        double wide = AkazaM1.wide(v), k = 1 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        Vec3 o = a.position();
        float[] his = new float[(LEN + 1) * 4], its = new float[(LEN + 1) * 4];
        Walker he = new Walker(a, o), it = new Walker(v, v.position());
        float yaw = yaw(fwd);
        // the punch
        Vec3 from = it.pos();
        it.vy = 0.30 * k;
        for (int t = 0; t <= FIRE; t++) {
            if (t > 0 && !it.stuck) {
                double d = AWAY1 * k * slowing(t, 0, 15, 1.7);
                it.go(from.x + fwd.x * d, from.z + fwd.z * d, true);
            }
            if (t > 0) it.fall(t > 7);
            note(its, t, it, o, yaw + 180);
        }
        // after it
        double far = it.pos().subtract(fwd.scale(BEFORE + wide)).subtract(o).dot(fwd);
        for (int t = 0; t <= LEN; t++) {
            double d = far * slowing(t, PUSH, STOP, 1.5);
            if (t > FIRE) d -= 1.1 * slowing(t, FIRE, LAST, 2.2); // (pushed back by it)
            he.stuck = false;
            if (t > PUSH) he.go(o.x + fwd.x * d, o.z + fwd.z * d, true);
            if (t > 0) he.fall(true);
            note(his, t, he, o, yaw);
        }
        // the flame
        from = it.pos();
        it.vy = 0.46 * k;
        it.stuck = false;
        for (int t = FIRE + 1; t <= LEN; t++) {
            if (!it.stuck && t <= DOWN) {
                double d = AWAY3 * k * slowing(t, FIRE, DOWN, 1.45);
                it.go(from.x + fwd.x * d, from.z + fwd.z * d, false);
            }
            it.fall(false);
            note(its, t, it, o, yaw + 180);
        }
        return new Track(his, its, o.x, o.y, o.z, yaw, false);
    }
}
