package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.92, done again in 0.94: Gojo's fourth ability (G), a counter. The stance (SET, held till WINDOW): nobody strikes him in it, he
 * goes back to idle (IDLE), open to anything, and can do nothing for a moment more (LOCK). Somebody strikes: the blow does nothing
 * and, a tick later, the film begins (ticks from there). One: all black (BLACK, gone at SHOWN). Two ("Counter-Video1.mp4"): he hangs
 * in the air behind whoever struck, which stands on the ground all along; out of its eyes the camera is torn back (ZOOM). Three
 * (TURN): it looks behind it, over its right shoulder. Four ("Counter-Video2.mp4", tick = KICK + frame / 1.5): in the air at its side,
 * he turns to the left with his right leg in it (HIT), takes it round on the leg and lets go (FLING): it flies off, SWEEP degrees to
 * the left, into the ground seven blocks away (LAND). Five (DROP): straight down (DOWN), up again (UP), the camera back (LEN). Where
 * the two are: Frame, the same for the client (client/fx/GojoCounterFx). What would kill it waits for LAND.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GojoCounterSystem {
    /** Phases on the SrBarrageMsg: the stance, the end of either; the film has its own message (CounterMsg). */
    public static final int STANCE = 39, END = 40;
    public static final int SET = 4, WINDOW = 14, IDLE = 20, LOCK = 24;
    public static final int BLACK = 6, SHOWN = 10, ZOOM = 20, TURN = 44, TURNED = 63, KICK = 68, HIT = 79, FLING = 86, LAND = 97, DROP = 101, DOWN = 103, UP = 114, LEN = 138,
            GETUP = 126, VLEN = 142;
    static final int ALL_BLOWS = 2;
    /** How far behind it he is, how far from him it is as the leg takes it and as it is let go of, and where it falls. */
    public static final double BEHIND = 1.5, INTO = 0.42, HELD = 1.15, THROWN = 7.3;
    /** Behind it he hangs so far to his right, so far ahead, so high: as high as he kicks (the user's wish). The other one never leaves its feet till it is struck. */
    public static final double ASIDE = 0.50, AHEAD = 0.30, STRIKE = 0.62, OVER = STRIKE;
    /** How far to the left the leg takes it. He faces that way from the start of the film (the clip has him turned back). */
    public static final float SWEEP = 125;
    /** Where the leg is on its way round: tick, degrees. */
    private static final float[][] ROUND = {{HIT, 0}, {HIT + 2.3f, 24}, {HIT + 5, 62}, {HIT + 6, 100}, {FLING, SWEEP}};
    /** How much lower he hangs, under a ceiling. */
    private static final double[] LOW = {0, 0.3};
    /** Nobody further than this is reached. */
    private static final double RANGE = 40;

    private GojoCounterSystem() {}

    /** x, z = where he is; y = the ground under the one he counters; yaw = the way it has its back to him; low = how much lower than OVER
     *  he has to hang; wide = how much wider than a man it is; far = how far from him it falls; floor / own = the ground there, and under him. */
    public record Frame(double x, double y, double z, float yaw, float low, float wide, float far, float floor, float own) {
        public Vec3 fwd() {
            return Vec3.directionFromRotation(0, yaw);
        }

        /** x = to his right, y = over the ground, z = in front of him. */
        public Vec3 at(double r, double up, double f) {
            Vec3 w = fwd();
            return new Vec3(x - w.z * r + w.x * f, y + up, z + w.x * r + w.z * f);
        }

        /** Where he stands (his feet) at tick t. */
        public Vec3 his(float t) {
            if (t < KICK) return at(ASIDE, OVER - low, AHEAD);
            double up = STRIKE + 0.15 * ease(t, FLING, LAND);
            if (t > DROP) up = Mth.lerp(Math.min(1, Math.pow((t - DROP) / (DOWN - DROP), 1.4)), up, own);
            return at(0, up, Mth.lerp(ease(t, KICK + 9, HIT), 0.10, INTO));
        }

        /** The way he faces, all through. */
        public float hisYaw() {
            return yaw - SWEEP;
        }

        /** How far round to the left the one on his leg is. */
        public static float round(float t) {
            if (t <= HIT) return 0;
            for (int i = 1; i < ROUND.length; i++)
                if (t <= ROUND[i][0]) return Mth.lerp((t - ROUND[i - 1][0]) / (ROUND[i][0] - ROUND[i - 1][0]), ROUND[i - 1][1], ROUND[i][1]);
            return SWEEP;
        }

        public float itsYaw(float t) {
            return yaw - round(t);
        }

        /** r blocks away from him, a degrees to the left, as he kicks. */
        public Vec3 off(double a, double up, double r) {
            double g = a * Mth.DEG_TO_RAD;
            return at(-Math.sin(g) * r, up, INTO + Math.cos(g) * r);
        }

        /** Where the other is (its feet) at tick t. */
        public Vec3 its(float t) {
            double d = BEHIND + wide;
            if (t < HIT) return at(0, 0, d);
            if (t < FLING) return off(round(t), 0.5 * ease(t, HIT - 0.5, HIT + 2), Mth.lerp(ease(t, HIT, HIT + 2.3), d - INTO, HELD + wide));
            // let go of: up a little, and down on its face
            double u = Mth.clamp((t - FLING) / (LAND - FLING), 0, 1);
            return off(SWEEP, Mth.lerp(u * u, 0.5, floor) + 1.6 * u * (1 - u), Mth.lerp(1 - Math.pow(1 - u, 1.4), HELD + wide, far));
        }
    }

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    private static final class Counter {
        /** The stance, till somebody strikes: by; then the film: target. */
        LivingEntity by, target;
        Frame frame;
        float whole, owed;
        boolean killed, flew, targetFlew;
        int ticks;
    }

    private static final Map<LivingEntity, Counter> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** In the film: he, or the one he has. */
    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Counter> q : ACTIVE.entrySet())
            if (q.getValue().target != null && (q.getKey() == e || q.getValue().target == e)) return true;
        return false;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || !player.onGround() || player.isPassenger()
                || CharacterSystem.of(player) != CharacterType.GOJO || !PlayerStateManager.canStartAbility(s.type(), PlayerStateManager.asked(s.type(), s.stateTicks, s.attack), s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        ACTIVE.put(player, new Counter());
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(CombatConfig.get().gojoS4MissCooldownTicks));
        NetworkManager.sendAction(player, CombatAction.GOJO_S4, -1);
        NetworkManager.sendSrBarrage(player, STANCE, cooldownLeft(player), -1);
    }

    // ================================================================== somebody strikes
    /** 'by' goes for him (a blow, an ability that would take hold of him): true = he is waiting for just that. */
    static boolean caught(LivingEntity e, LivingEntity by) {
        Counter c = ACTIVE.get(e);
        if (c == null || c.target != null || c.by == null && c.ticks > WINDOW) return false;
        if (c.by != null) return true; // (the tick between the blow and the film)
        if (by == null || by == e || !by.isAlive() || by.isRemoved() || by.level() != e.level() || by.distanceTo(e) > RANGE || by.getBbHeight() > 5 || by.isMultipartEntity()
                || by instanceof Player p && (p.isSpectator() || p.isSleeping()) || filmed(by) || GojoComboSystem.filmed(by) || GenosRushSystem.filmed(by) || GojoPullSystem.filmed(by) || SrUltimateSystem.isBusy(by)) return false;
        c.by = by;
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        LivingEntity e = event.getEntity();
        if (ACTIVE.isEmpty() || e.level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        LivingEntity by = event.getSource().getEntity() instanceof LivingEntity l ? l : null;
        if (filmed(e)) {
            Counter own = by == null ? null : ACTIVE.get(by);
            if (own == null || own.target != e) event.setCanceled(true);
        } else if (by != null && !event.getSource().is(DamageTypeTags.IS_EXPLOSION) && caught(e, by)) {
            CharacterSystem.fought(by, e);
            event.setCanceled(true);
        }
    }

    private static void begin(LivingEntity a, Counter c) {
        LivingEntity v = c.target = c.by;
        CombatConfig cfg = CombatConfig.get();
        c.ticks = 0;
        c.frame = frame(a, v);
        c.whole = v.getMaxHealth() * cfg.gojoS4DamagePercent / 100f;
        READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(cfg.gojoS4CooldownTicks));
        if (v.isPassenger()) v.stopRiding();
        if (v.isVehicle()) v.ejectPassengers();
        // what it was doing is over
        CombatState vs = CombatStates.get(v);
        vs.blockHeld = false;
        vs.bufferedM1 = false;
        AkazaM1.release(v);
        SrRushSystem.stun(v, LAND);
        // (told first: his client keeps the way he looks before the server turns him)
        NetworkManager.sendCounter(a, v, cooldownLeft(a), c.frame);
        // its back to him
        turn(v, c.frame.yaw);
        turn(a, c.frame.hisYaw());
        c.flew = aloft(a, true);
        c.targetFlew = aloft(v, true);
        SrRushSystem.put(a, c.frame.his(0));
        SrRushSystem.put(v, c.frame.its(0));
        for (Mob m : a.level().getEntitiesOfClass(Mob.class, a.getBoundingBox().inflate(24), m -> m.getTarget() == a)) m.setTarget(null);
        NetworkManager.sendAction(a, CombatAction.GOJO_S4_HIT, -1);
        CombatSystem.playAbilityReaction(v, CombatAction.GOJO_S4_VICTIM);
    }

    /** For the test run: 'by' has struck 'a' in his stance (a may be a mob: so the film can be seen from the side of a player it is done to). */
    public static void act(LivingEntity a, LivingEntity by) {
        Counter c = new Counter();
        c.by = by;
        ACTIVE.put(a, c);
    }

    private static void turn(LivingEntity e, float yaw) {
        yaw = Mth.wrapDegrees(yaw);
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setYBodyRot(yaw);
        e.yBodyRotO = yaw;
        e.setYHeadRot(yaw);
        e.yHeadRotO = yaw;
    }

    /** A server that does not allow flight throws out whoever hangs in the air for long: not while the film holds him there. (Never told to the client.) */
    static boolean aloft(LivingEntity e, boolean on) {
        if (!(e instanceof ServerPlayer p) || on && p.getAbilities().mayfly) return false;
        p.getAbilities().mayfly = on;
        return on;
    }

    private static void grounded(LivingEntity a, Counter c) {
        if (c.flew) aloft(a, false);
        if (c.targetFlew) aloft(c.target, false);
        c.flew = c.targetFlew = false;
    }

    // ================================================================== where
    private static boolean free(Level level, LivingEntity e, Vec3 at, double more) {
        AABB b = e.getBoundingBox().move(at.subtract(e.position()));
        return level.noCollision(e, b.inflate(more, 0, more).deflate(1e-3));
    }

    /** The ground under a point (its y), at most 24 blocks down. */
    private static double ground(Level level, LivingEntity e, Vec3 at) {
        for (double d = 0; d < 24; d += 0.0625) if (!free(level, e, at.add(0, -d - 0.0625, 0), 0)) return at.y - d;
        return at.y - 24;
    }

    /** Behind the one that struck, over the ground; if he cannot be right behind it, it is turned till he can. */
    private static Frame frame(LivingEntity a, LivingEntity v) {
        Level level = a.level();
        Vec3 d = a.position().subtract(v.position()).multiply(1, 0, 1);
        if (d.lengthSqr() < 1e-3) d = Vec3.directionFromRotation(0, v.getYRot());
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), wide = (float) Mth.clamp((v.getBbWidth() - 0.6) * 0.5, 0, 1.2);
        double g = ground(level, v, v.position());
        Vec3 p = new Vec3(v.getX(), g, v.getZ());
        // (first where it can fly far enough, then where there is room at all)
        for (double fly : new double[]{THROWN - 1.5, 3.5, 0})
            for (double room : new double[]{0.6, 0})
                for (float side : new float[]{0, 45, -45, 90, -90, 135, -135, 180})
                    for (double low : LOW) {
                        Frame f = frame(level, a, v, p, yaw + side, (float) low, wide, room, fly);
                        if (f != null) return f;
                    }
        // no room behind it at all: from where he is
        Vec3 o = a.position();
        float back = yaw + 180;
        return new Frame(o.x, o.y, o.z, back, 0, wide, (float) reach(level, v, new Frame(o.x, o.y, o.z, back, 0, wide, (float) THROWN, 0, 0)), 0, 0);
    }

    private static Frame frame(Level level, LivingEntity a, LivingEntity v, Vec3 p, float yaw, float low, float wide, double room, double fly) {
        Vec3 o = p.subtract(Vec3.directionFromRotation(0, yaw).scale(BEHIND + wide));
        Frame f = new Frame(o.x, p.y, o.z, yaw, low, wide, (float) THROWN, 0, 0);
        if (!free(level, a, f.his(0), room) || !free(level, a, f.his(KICK), room) || !free(level, a, f.his(HIT), 0)) return null;
        double far = reach(level, v, f);
        if (far < fly) return null;
        double own = ground(level, a, f.his(HIT)) - p.y, floor = ground(level, v, f.off(SWEEP, 0.3, far)) - p.y;
        return new Frame(o.x, p.y, o.z, yaw, low, wide, (float) far, (float) floor, (float) own);
    }

    /** How far it can be thrown before something is in its way. */
    private static double reach(Level level, LivingEntity v, Frame f) {
        double r = HELD + f.wide;
        for (; r + 0.25 <= THROWN + f.wide; r += 0.25) {
            // (a slope or a step up is no wall)
            Vec3 at = f.off(SWEEP, 0.3, r + 0.25);
            if (!free(level, v, at, 0) && !free(level, v, at.add(0, 0.9, 0), 0)) break;
        }
        return r;
    }

    // ================================================================== the ticks
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Counter c = ACTIVE.get(a);
        if (c == null) return;
        CombatState s = CombatStates.get(a);
        if (c.target == null) {
            if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a)) {
                end(a, c);
                return;
            }
            if (c.by != null) {
                if (c.by.isAlive() && !c.by.isRemoved() && c.by.level() == a.level() && !filmed(c.by)) begin(a, c);
                else end(a, c);
                return;
            }
            if (++c.ticks >= LOCK || c.ticks > WINDOW && s.type().isIncapacitated()) end(a, c);
            else a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            return;
        }
        int t = ++c.ticks;
        LivingEntity v = c.target;
        boolean gone = t < LAND && (!v.isAlive() || v.isRemoved() || v.level() != a.level());
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || gone || t >= LEN) {
            if (t < LAND && v.isAlive() && !v.isRemoved()) SrRushSystem.stun(v, 10);
            end(a, c);
            return;
        }
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.fallDistance = 0;
        a.clearFire();
        a.setDeltaMovement(Vec3.ZERO);
        // (he moves himself, on his own client; here only if he is not where he should be)
        Vec3 his = c.frame.his(t);
        if (!(a instanceof ServerPlayer) || a.position().distanceToSqr(his) > 9) SrRushSystem.put(a, his);
        if (c.killed && t == LAND + 1) CombatSystem.playAbilityReaction(v, CombatAction.GOJO_S4_DEAD);
        if (!v.isAlive() || v.isRemoved() || t > LAND) return;
        turn(v, c.frame.itsYaw(t));
        Vec3 its = c.frame.its(t);
        // (0.96: a player sees the film too and moves himself, as he does; put there only if he is not where he should be)
        if (!(v instanceof ServerPlayer p)) SrRushSystem.put(v, SrRushSystem.free(v, its.x, its.y, its.z) || t >= LAND - 1 ? its : v.position());
        else if (t == LAND || p.position().distanceToSqr(its) > 9 && SrRushSystem.free(p, its.x, its.y, its.z)) p.connection.teleport(its.x, its.y, its.z, p.getYRot(), p.getXRot());
        v.setDeltaMovement(Vec3.ZERO);
        v.fallDistance = 0;
        v.clearFire();
        if (t < LAND) SrRushSystem.stun(v, 6);
        if (t == HIT) {
            float dmg = c.whole * 0.75f, can = Math.max(0f, v.getHealth() - 0.5f);
            c.owed = c.whole - Math.min(dmg, can);
            if (Math.min(dmg, can) > 0) SrRushSystem.hit(a, v, Math.min(dmg, can));
        }
        if (t == LAND) {
            if (c.targetFlew) aloft(v, false);
            c.targetFlew = false;
            SrRushSystem.hit(a, v, c.owed);
            c.killed = !v.isAlive();
            if (!c.killed) SrCompassSystem.flatten(v, VLEN - LAND);
        }
    }

    private static void end(LivingEntity a, Counter c) {
        ACTIVE.remove(a);
        if (c.target != null) grounded(a, c);
        // (stopped half way: he is not left hanging up there)
        if (c.target != null && c.ticks < DOWN && a.isAlive() && !a.isRemoved()) SrRushSystem.put(a, c.frame.his(DOWN));
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        // (the one he has leaves: it is let go of before it is saved)
        for (Counter c : ACTIVE.values()) if (c.target == event.getEntity() && c.targetFlew) {
            aloft(c.target, false);
            c.targetFlew = false;
        }
        Counter c = ACTIVE.remove(event.getEntity());
        if (c == null || c.target == null) return;
        grounded(event.getEntity(), c);
        if (c.target.isAlive() && c.ticks < LAND) SrRushSystem.stun(c.target, 10);
    }

    // ================================================================== nothing reaches the two of them
    @SubscribeEvent
    public static void onTargeted(LivingChangeTargetEvent event) {
        if (!ACTIVE.isEmpty() && event.getNewTarget() != null && filmed(event.getNewTarget())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        MobEffect e = event.getEffectInstance().getEffect();
        if (!ACTIVE.isEmpty() && !e.isBeneficial() && filmed(event.getEntity())) event.setResult(Event.Result.DENY);
    }
}
