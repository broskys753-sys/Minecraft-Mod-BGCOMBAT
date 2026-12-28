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
 * 0.226: the key of Genos' first ability again while the one it threw up is still in the air (GenosRushSystem.more; the user's
 * wish): he goes down and loads himself, at OFF the thrusters throw him up to it, twice round, the right leg through it at HIT;
 * it goes down into the ground slantwise, away from him, he comes down on his feet (LAND). Till HIT it hangs where it was
 * (its last bit of rising done). He moves on his own client (client/fx/GenosRiseFx); the ticks are those of the clips
 * (tools/efanim/anims_genos_m1.py, S2_*). Damage: genosS1MorePercent; what would kill it waits for the ground, with what the
 * first part still owes it.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosRiseSystem {
    /** Phases on the SrBarrageMsg; the code of the key on the AbilityMsg. */
    public static final int START = 58, END = 59, MORE = 17;
    public static final int OFF = 10, HIT = 19, LAND = 33, LEN = 42;
    /** How far in front of him it is as he strikes. */
    public static final double NEAR = 1.25;
    /** It is thrown down with this (blocks a tick). */
    private static final double OUT = 0.95, DOWN = -1.15;

    private static final class Rise {
        LivingEntity target;
        Vec3 fwd, origin, from;
        double y, rest;
        float owed;
        int ticks;
    }

    private static final Map<LivingEntity, Rise> ACTIVE = new WeakHashMap<>();
    /** He is still on his way down: no harm from the fall. {entity, ticks left} */
    private static final Map<LivingEntity, Integer> SOFT = new WeakHashMap<>();

    private GenosRiseSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Rise> q : ACTIVE.entrySet()) if (q.getKey() == e && q.getValue().ticks < LAND || q.getValue().target == e && q.getValue().ticks <= HIT) return true;
        return false;
    }

    /** He comes down from somewhere: no harm from it. */
    static void soft(LivingEntity a) {
        SOFT.put(a, 80);
    }

    static boolean has(LivingEntity a, LivingEntity v) {
        Rise c = ACTIVE.get(a);
        return c != null && c.target == v;
    }

    /** speed = how fast it was going up; owed = what the first part has kept back. */
    static void begin(LivingEntity a, LivingEntity v, double top, float owed) {
        Rise c = new Rise();
        c.target = v;
        c.owed = owed;
        c.origin = a.position();
        c.from = v.position();
        Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
        c.fwd = d.lengthSqr() > 0.04 ? d.normalize() : Vec3.directionFromRotation(0, a.getYRot());
        c.y = v.getY();
        c.rest = top;
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        a.setYRot(yaw);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
        ACTIVE.put(a, c);
        if (v instanceof Mob m) MobControl.carry(m);
        SrRushSystem.stun(v, LEN);
        if (a instanceof ServerPlayer) NetworkManager.sendAction(a, CombatAction.GENOS_S1_MORE, -1);
        else CombatSystem.playAbilityReaction(a, CombatAction.GENOS_S1_MORE);
        CombatSystem.playAbilityReaction(v, CombatAction.GENOS_S1_STRUCK);
        NetworkManager.sendSrBarrage(a, START, GenosRushSystem.cooldownLeft(a), v.getId());
    }

    /** 0..1: how much of the way up he has done at tick t (the client's too). */
    public static double way(float t) {
        double u = Mth.clamp((t - OFF) / (HIT - 1.0 - OFF), 0, 1);
        return 1 - Math.pow(1 - u, 1.7);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        if (!SOFT.isEmpty() && SOFT.containsKey(a)) {
            a.fallDistance = 0;
            if (SOFT.merge(a, -1, Integer::sum) <= 0 || a.onGround()) SOFT.remove(a);
        }
        Rise c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        a.fallDistance = 0;
        boolean gone = t <= HIT && (!v.isAlive() || v.isRemoved() || v.level() != a.level());
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || gone || t >= LEN) {
            if (t <= HIT && v.isAlive() && !v.isRemoved()) drop(a, c, Vec3.ZERO);
            end(a);
            return;
        }
        CombatState s = CombatStates.get(a);
        if (t < LAND) {
            s.invulnerableUntil = a.level().getGameTime() + 3;
            if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
            a.clearFire();
        }
        if (!(a instanceof ServerPlayer)) fly(a, c, t);
        if (t > HIT) return;
        SrRushSystem.face(v, a);
        SrRushSystem.stun(v, 6);
        double y = Mth.lerp(1 - Math.exp(-t / 3.0), c.y, c.rest);
        SrRushSystem.put(v, SrRushSystem.free(v, c.from.x, y, c.from.z) ? new Vec3(c.from.x, y, c.from.z) : v.position());
        v.clearFire();
        if (t < HIT) return;
        // a ceiling, a ledge in between: he never got to it
        if (a.position().distanceTo(v.position()) > 3.6) {
            drop(a, c, Vec3.ZERO);
            return;
        }
        float dmg = v.getMaxHealth() * CombatConfig.get().genosS1MorePercent / 100f, can = Math.max(0f, v.getHealth() - 0.5f);
        if (dmg > can) {
            c.owed += dmg - can;
            dmg = can;
        }
        if (dmg > 0) SrRushSystem.hit(a, v, dmg);
        drop(a, c, new Vec3(c.fwd.x * OUT, DOWN, c.fwd.z * OUT));
    }

    /** Whoever is not a player is moved from here (the test run's husk). */
    private static void fly(LivingEntity a, Rise c, int t) {
        if (a instanceof Mob m) MobControl.carry(m);
        Vec3 to = c.target.position().subtract(c.fwd.scale(NEAR));
        if (t > OFF && t <= HIT) SrRushSystem.put(a, c.origin.lerp(to, way(t)));
        else if (t > HIT + 3) {
            double down = 0.12 * (t - HIT - 3);
            for (int i = 0; i < 8 && SrRushSystem.free(a, a.getX(), a.getY() - down / 8, a.getZ()); i++) SrRushSystem.put(a, a.position().add(0, -down / 8, 0));
        }
    }

    private static void drop(LivingEntity a, Rise c, Vec3 speed) {
        GenosRushSystem.flight(a, c.target, c.owed, speed);
    }

    private static void end(LivingEntity a) {
        ACTIVE.remove(a);
        SOFT.put(a, 80);
        GenosRushSystem.over(a);
        NetworkManager.sendSrBarrage(a, END, GenosRushSystem.cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Rise c = ACTIVE.remove(event.getEntity());
        if (c != null && c.target.isAlive() && c.ticks <= HIT) SrRushSystem.falling(c.target);
    }
}
