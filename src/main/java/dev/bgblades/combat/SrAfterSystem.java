package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.142: what Akaza's ability 1 goes on with when its key is pressed again at its end (SrBarrageSystem.more): the user's
 * "Video Project 29" (tick = frame / 1.5). The ticks are those of the clips sr_s6 / sr_s6_victim
 * (tools/efanim/anims_akaza_after.py): the fire drawn onto the right fist, the dash, the fist into the belly (HIT) and held
 * there, the target thrown up and far away (THROW, LAND) while he leaps back over himself (DOWN) and rises.
 * Where the two are (plan) is the same for the server and for the clients (client/fx/SrAfterFx). Damage: srS1MorePercent of
 * the target's life bar on top of the first ability's own; only the landing can kill. While it runs SrBarrageSystem.isBusy is true.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrAfterSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 44, END = 45;
    public static final int DASH = 8, HIT = 13, THROW = 26, LAND = 40, DOWN = 41, LEN = 60, GETUP = 66, VLEN = 82;
    /** From his centre to the target's when the fist is in it. */
    public static final double NEAR = 1.36;
    /** Farther than this from him the target is not his any more. */
    static final double REACH = 7.5;

    /** {tick, blocks}: how far the target goes from where the fist met it; how high it is. */
    private static final double[][] AWAY = {{HIT, 0}, {14.5, 0.04}, {20, 0.12}, {THROW, 0.14}, {28, 1.2}, {31, 3.2}, {35, 6.2}, {38, 8.4}, {LAND, 9.6}},
            HIGH = {{HIT, 0}, {14, 0.10}, {22, 0.22}, {25, 0.16}, {THROW, 0.4}, {28, 1.7}, {30.5, 2.6}, {32.5, 2.8}, {35, 2.3}, {38, 0.9}, {LAND, 0}};

    private static double at(double[][] table, float t) {
        if (t <= table[0][0]) return table[0][1];
        for (int i = 1; i < table.length; i++) if (t < table[i][0]) return Mth.lerp((t - table[i - 1][0]) / (table[i][0] - table[i - 1][0]), table[i - 1][1], table[i][1]);
        return table[table.length - 1][1];
    }

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** How far forward he comes with the dash. */
    public static double in(double d0) {
        return Math.max(0, d0 - NEAR);
    }

    /** At tick t (d0 = how far it was when it began): {how far he has come from where he stood, how far the target is from
     *  there, how high off the ground it is}, all along the line between them. */
    public static double[] plan(double d0, float t) {
        double in = in(d0);
        return new double[]{in * ease(t, DASH, 12.6) + 0.12 * ease(t, 13, 20) - 3.0 * ease(t, 29.4, DOWN), Mth.lerp(ease(t, 0, 5), d0, in + NEAR) + at(AWAY, t), at(HIGH, t)};
    }

    /** How hard the blow of a tick is (0 = none): the fist, the throw, the ground. */
    private static float weight(int t) {
        return t == HIT ? 5f : t == THROW ? 2f : t == LAND ? 1f : 0f;
    }

    private static final class Run {
        int ticks;
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY;
        /** A wall in its way: it never gets farther than this. */
        double wall = 1e9;
        float share, owed;
        boolean killed;
    }

    private static final Map<LivingEntity, Run> ACTIVE = new WeakHashMap<>();

    private SrAfterSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** Whether he can still go on with that target. */
    static boolean can(LivingEntity a, LivingEntity v) {
        return v != null && v.isAlive() && !v.isRemoved() && v.level() == a.level() && Math.abs(v.getY() - a.getY()) < 2 && v.distanceTo(a) < REACH
                && a.isAlive() && !LimbSystem.isDowned(a) && !GojoCounterSystem.filmed(v) && !SrUltimateSystem.safe(v);
    }

    /** For the test run: whoever it is, on that target. */
    public static void act(LivingEntity a, LivingEntity v) {
        begin(a, v);
    }

    static void begin(LivingEntity a, LivingEntity v) {
        Run c = new Run();
        c.target = v;
        c.origin = a.position();
        Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
        c.fwd = d.lengthSqr() > 1e-3 ? d.normalize() : Vec3.directionFromRotation(0, a.getYRot());
        c.d0 = d.length();
        c.baseY = v.getY();
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        a.setYRot(yaw);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
        float total = 0;
        for (int k = 0; k <= LAND; k++) total += weight(k);
        c.share = v.getMaxHealth() * CombatConfig.get().srS1MorePercent / 100f / total;
        ACTIVE.put(a, c);
        AkazaM1.release(v);
        SrRushSystem.face(v, a);
        SrRushSystem.stun(v, LEN);
        NetworkManager.sendAction(a, CombatAction.SR_S6, -1);
        CombatSystem.playAbilityReaction(v, CombatAction.SR_S6_VICTIM);
        NetworkManager.sendSrBarrage(a, START, SrBarrageSystem.cooldownLeft(a), v.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Run c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        boolean gone = t < LAND && (!v.isAlive() || v.isRemoved() || v.level() != a.level());
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || gone || t >= LEN) {
            // stopped half way: the target falls from where it is
            if (t < LAND && v.isAlive() && !v.isRemoved()) SrRushSystem.falling(v);
            end(a);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        a.fallDistance = 0;
        if (c.killed && t == LAND + 1) CombatSystem.playAbilityReaction(v, CombatAction.SR_S6_DEAD);
        if (!v.isAlive() || v.isRemoved() || t > LAND) return;
        SrRushSystem.face(v, a);
        double[] pl = plan(c.d0, t);
        // something stopped him on his way in: the target is met where he is
        double short_ = t >= HIT && t < THROW ? Math.max(0, pl[0] - a.position().subtract(c.origin).dot(c.fwd) - 0.8) : 0;
        Vec3 to = c.origin.add(c.fwd.scale(Math.min(pl[1] - short_, c.wall)));
        follow(c, v, to, pl[2]);
        double y = c.baseY + pl[2];
        // a wall: it stays against it and comes down there
        if (SrRushSystem.free(v, to.x, y, to.z)) SrRushSystem.put(v, new Vec3(to.x, y, to.z));
        else {
            if (t > THROW) c.wall = Math.min(c.wall, v.position().subtract(c.origin).dot(c.fwd));
            SrRushSystem.put(v, SrRushSystem.free(v, v.getX(), y, v.getZ()) ? new Vec3(v.getX(), y, v.getZ()) : v.position());
        }
        if (t < LAND) SrRushSystem.stun(v, 6);
        else SrCompassSystem.flatten(v, VLEN - LAND);
        float w = weight(t);
        if (w <= 0) return;
        float dmg = w * c.share + (t == LAND ? c.owed : 0f);
        if (t < LAND) {
            // nobody dies in the air: what may not be taken yet is kept for the ground
            float can = Math.max(0f, v.getHealth() - 0.5f);
            if (dmg > can) {
                c.owed += dmg - can;
                dmg = can;
            }
        }
        if (dmg > 0) SrRushSystem.hit(a, v, dmg);
        c.killed = t == LAND && !v.isAlive();
    }

    /** The ground it is sent over: up a step, down with the slope. */
    private static void follow(Run c, LivingEntity v, Vec3 to, double high) {
        if (!SrRushSystem.free(v, to.x, c.baseY + high, to.z)) {
            if (high > 1.5) return; // (a ceiling)
            for (double up = 0.25; up <= 1.01; up += 0.25) if (SrRushSystem.free(v, to.x, c.baseY + high + up, to.z)) {
                c.baseY += up;
                return;
            }
            return;
        }
        for (int i = 0; i < 4 && SrRushSystem.free(v, to.x, c.baseY - 0.125, to.z); i++) c.baseY -= 0.125;
    }

    private static void end(LivingEntity a) {
        ACTIVE.remove(a);
        SrBarrageSystem.over(a);
        NetworkManager.sendSrBarrage(a, END, SrBarrageSystem.cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Run c = ACTIVE.remove(event.getEntity());
        if (c != null && c.target.isAlive() && c.ticks < LAND) SrRushSystem.falling(c.target);
    }
}
