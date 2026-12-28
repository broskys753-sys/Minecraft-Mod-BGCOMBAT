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
 * 0.88: Gojo's second ability (X), in the seven parts the user wrote. One, two: a right and a left hook to the head (HOOK1,
 * HOOK2). Three: a quarter turn to his right, the head after the target, the left elbow (ELBOW): it skids six blocks back on its
 * feet and goes down on its right knee. Four (PART4): the right leg and arm drawn back, light-blue fire bursts round the hand
 * (BURST). Five (PART5): the target, outlined in the same blue, is drawn to him faster and faster, head and legs behind. Six
 * (PART6): he is in the stance of the user's picture by POSE, three ticks later the target comes into the picture (ENTER) and
 * half a second after that (SLOW) everything is slow; the background goes black (client). Seven (PUNCH): the lit fist (FIST), both stay as they are for half
 * a second, the blast (BOOM) sends it seven blocks back, still on its feet; it sinks on both knees (KNEEL) and stays there till FREE.
 * From RETURN to LEN the camera goes back. Where the two stand is in plan, read by the client too (client/fx/GojoPullFx).
 * Nobody in reach: only the first hook, a short cooldown. What would kill it waits for KNEEL.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GojoPullSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 36, END = 37, MISS = 38;
    /** 0.216: the same as START, but it will end in black lightning (BlackFlash). */
    public static final int BLACK = 54;
    public static final int HOOK1 = 6, HOOK2 = 13, ELBOW = 23, STOP = 38, PART4 = 47, BURST = 53, PART5 = 68, PULL = 74, PART6 = 86, POSE = 92, ENTER = 95, SLOW = 104, PUNCH = 144, FIST = 147, BOOM = 157,
            RETURN = 165, KNEEL = 175, LEN = 185, FREE = 197, MISS_LEN = 22;
    /** How many blows it all is. */
    static final int ALL_BLOWS = 4;
    private static final double REACH = 3.8, NEAR = 1.30;
    /** How far from him the elbow leaves it, the nearest it is before it comes into the picture, where it is then, where it is as he strikes, where the blast leaves it. */
    public static final double AWAY = 8.7, EDGE = 4.95, IN = 4.6, STRIKE = 1.6, GONE = 8.4;
    /** 0.97: out of the picture it never stands still: braked in BRAKE ticks (over BRAKED blocks), then drawn on this slowly (blocks a tick), no nearer than EDGE till POSE. */
    private static final double CREEP = 0.04, BRAKED = 0.5;
    private static final int BRAKE = 2;
    /** 0.213 (the user's wish): in his film it is drawn to him HASTE times as fast as in 0.200, in the slow motion LATE times; from one to the other little by little, from CALM on till SLOW. */
    private static final double HASTE = 1.2, LATE = 1.1;
    private static final int CALM = 84;
    /** The ticks the way of 0.200 is written in (plan). */
    private static final int PART6_0 = 88, POSE_0 = 95, ENTER_0 = 99, SLOW_0 = 109, PUNCH_0 = 153;

    /** Tick t of the film in the ticks of 0.200, from PULL (the same in both) to PUNCH (= PUNCH_0). */
    private static double way(double t) {
        double u = Mth.clamp((t - CALM) / (SLOW - CALM), 0, 1), smooth = (SLOW - CALM) * (u * u * u - u * u * u * u / 2) + Math.max(0, t - SLOW);
        return PULL + HASTE * (t - PULL) - (HASTE - LATE) * smooth;
    }

    /**
     * 0.213 (the user's wish): for the target and for all who look on (so for the server) it comes at one and the same speed all the way, no
     * slow motion: the speed it leaves the picture of the film with on the average (0.31 blocks a tick), so the fist comes DRAWN ticks after PULL.
     */
    public static double drawn(float w) {
        double k = w < ENTER ? (w - PULL) / PACE[1] : TO_ENTER + (w - ENTER) / PACE[2];
        return Mth.lerp(Mth.clamp(k / DRAWN, 0, 1), AWAY, STRIKE);
    }

    private static final int DRAWN = 23, TO_ENTER = 15;

    // ------------------------------------------------------------------ 0.136 (the user's wish): two clocks
    // From the pull on only he who does it sees the film at its own pace. For the one it is done to and for all who look on (so for the
    // server too) it goes faster: hardly any of the slow motion. The key of the third ability can still come till BOOM of the film, so the
    // target stays on its knees till the film has it there as well, and only then may it die; it is let go sooner than before too.

    /** How fast the clock of the world goes at tick w of the move (the clips as well: BGAnimations). */
    public static float pace(float w) {
        return pace(w, PACE_TILL, PACE);
    }

    private static final int[] PACE_TILL = {PULL, ENTER, PUNCH, FIST, BOOM, KNEEL};
    private static final float[] PACE = {1f, (ENTER - PULL) / (float) TO_ENTER, (PUNCH - ENTER) / (float) (DRAWN - TO_ENTER), 1f, 2f, 0.6f, 0.6f}; // (after the blast it slides on till about when the red variant can begin: no waiting in between)

    /** (never past the next part in one step: none of its beginnings is left out) */
    static float pace(float w, int[] till, float[] pace) {
        for (int i = 0; i < till.length; i++) if (w < till[i] - 0.05f) return Math.min(pace[i], till[i] - w);
        return pace[till.length];
    }

    /** Where the clock of the world is when that of the film shows 't'. */
    public static float world(int t) {
        return t <= PULL ? t : WORLD[Math.min(t, WORLD.length - 1)];
    }

    private static final float[] WORLD = clock(LEN + 40, PACE_TILL, PACE);

    static float[] clock(int len, int[] till, float[] pace) {
        float[] w = new float[len];
        for (int t = 1; t < len; t++) w[t] = w[t - 1] + pace(w[t - 1], till, pace);
        return w;
    }

    /** Did the clock pass tick k in this step? */
    public static boolean passed(float was, float w, int k) {
        return was < k - 0.05f && w >= k - 0.05f;
    }

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** Thrown off and slowing down: 0..1. */
    private static double skid(double t, double from, double to) {
        double u = 1 - Mth.clamp((t - from) / (to - from), 0, 1);
        return 1 - u * u;
    }

    /** At tick t (d0 = how far it was when the move began): {how far he has come, how far in front of him the target is, how high off the ground}. */
    public static double[] plan(double d0, float t) {
        double he = Math.max(0, d0 - NEAR) * ease(t, 0.8, HOOK1) + 0.18 * ease(t, 20.5, ELBOW) + 0.22 * ease(t, PUNCH, FIST);
        double d;
        if (t < HOOK1) d = Mth.lerp(ease(t, 0.8, HOOK1), d0, Math.min(d0, NEAR));
        else if (t < 20.5) d = NEAR;
        else if (t < ELBOW) d = NEAR - 0.18 * ease(t, 20.5, ELBOW);
        else if (t < PULL) d = Mth.lerp(skid(t, ELBOW, STOP), NEAR - 0.18, AWAY);
        else if (t < PUNCH) d = film(way(t));
        else if (t < BOOM) d = Mth.lerp(ease(t, PUNCH, FIST), STRIKE, 1.45);
        else d = Mth.lerp(skid(t, BOOM, KNEEL - 2), 1.45, GONE);
        return new double[]{he, d, 0.02 * ease(t, PULL, PULL + 5) * (1 - ease(t, FIST - 1, FIST))};
    }

    /** How far in front of him the film has it while it is drawn to him; t in the ticks of 0.200 (way). */
    private static double film(double t) {
        double d;
        if (t < POSE_0) {
            // faster and faster; out of the picture very slowly (0.97)
            double from = PART6_0 - 2, creep = EDGE + CREEP * (POSE_0 - Math.max(t, from));
            d = t < from ? AWAY - (AWAY - creep - BRAKED) * Math.pow((t - PULL) / (from - PULL), 2.2) : creep + BRAKED * (1 - skid(t, from, from + BRAKE));
        }
        // (then in it comes, and time slows down)
        else if (t < ENTER_0) d = EDGE - CREEP * (t - POSE_0) - (EDGE - IN - CREEP * (ENTER_0 - POSE_0)) * Math.pow((t - POSE_0) / (ENTER_0 - POSE_0), 2);
        else if (t < SLOW_0) d = IN - 0.18 * (t - ENTER_0);
        else if (t < SLOW_0 + 4) d = IN - 1.8 - 0.36 * skid(t, SLOW_0, SLOW_0 + 4);
        else d = Mth.lerp((t - SLOW_0 - 4) / (PUNCH_0 - SLOW_0 - 4), IN - 1.8 - 0.36, STRIKE);
        return d;
    }

    /** How far away it is (d as in plan) when something stopped it 'far' from him: pulled, it comes all the way from there. */
    public static double within(double d, double far, float t) {
        if (far >= AWAY || t < ELBOW) return d;
        return t >= PULL && t < PUNCH && far > STRIKE ? STRIKE + (d - STRIKE) * (far - STRIKE) / (AWAY - STRIKE) : Math.min(d, far);
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        return t == HOOK1 || t == HOOK2 ? 1f : t == ELBOW ? 1.8f : t == FIST ? 4.2f : 0f;
    }

    static final class Beat {
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY, wall = 99;
        float share, owed;
        boolean miss, killed, black, deadly;
        int ticks;
        /** 0.136: the red variant (GojoRedSystem): asked for; where it is played, once it runs; the tick it began at. */
        boolean red;
        GojoRedSystem.Frame frame;
        double rest;
        /** The tick the red variant began at for all but him (as soon as he asked for it; for him at the cut of his film). */
        int began;
        int cut;
    }

    static final Map<LivingEntity, Beat> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private GojoPullSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** In the film (not an empty swing): he, or the one he has. */
    static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Beat> q : ACTIVE.entrySet())
            if (!q.getValue().miss && (q.getKey() == e || q.getValue().target == e)) return true;
        return false;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || GojoComboSystem.isBusy(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GOJO
                || !PlayerStateManager.canStartAbility(s.type(), PlayerStateManager.asked(s.type(), s.stateTicks, s.attack), s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        Beat c = new Beat();
        c.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = player.position();
        LivingEntity t = c.target = SrRushSystem.find(player, c.fwd, REACH);
        if (t == null || !player.hasLineOfSight(t) || SrUltimateSystem.safe(t) || GojoCounterSystem.filmed(t) || filmed(t) || GojoComboSystem.filmed(t)) {
            ACTIVE.put(player, c);
            c.target = null;
            c.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.gojoS2MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.GOJO_S2_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.gojoS2CooldownTicks));
        begin(player, t, c);
    }

    /** For the test run: 'a' (a mob) does it to 't'. */
    public static void act(LivingEntity a, LivingEntity t) {
        Beat c = new Beat();
        c.fwd = Vec3.directionFromRotation(0, a.getYRot());
        c.origin = a.position();
        c.target = t;
        begin(a, t, c);
    }

    private static void begin(LivingEntity player, LivingEntity t, Beat c) {
        ACTIVE.put(player, c);
        Vec3 d = t.position().subtract(player.position()).multiply(1, 0, 1);
        if (d.lengthSqr() > 1e-3) c.fwd = d.normalize();
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        player.setYRot(yaw);
        player.setYBodyRot(yaw);
        player.setYHeadRot(yaw);
        c.d0 = d.length();
        c.baseY = t.getY();
        float total = 0;
        for (int k = 0; k <= LEN; k++) total += weight(k);
        c.share = t.getMaxHealth() * CombatConfig.get().gojoS2DamagePercent / 100f / total;
        AkazaM1.release(t);
        if (t instanceof Mob m) MobControl.carry(m); // (0.218: from the very first tick it neither turns nor walks nor flies on by itself)
        SrRushSystem.face(t, player);
        SrRushSystem.stun(t, KNEEL);
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m.getTarget() == player)) m.setTarget(null);
        NetworkManager.sendAction(player, CombatAction.GOJO_S2, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.GOJO_S2_VICTIM);
        c.deadly = t.getHealth() < c.share * total;
        c.black = BlackFlash.roll(player, c.deadly);
        NetworkManager.sendSrBarrage(player, c.black ? BLACK : START, cooldownLeft(player), t.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Beat c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        int kneel = c.frame != null ? c.cut + GojoRedSystem.KNEEL : KNEEL;
        boolean gone = !c.miss && t < kneel && (!v.isAlive() || v.isRemoved() || v.level() != a.level());
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || gone) {
            // stopped half way
            if (!c.miss && t < kneel && v.isAlive() && !v.isRemoved()) SrRushSystem.stun(v, 10);
            end(a, c);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (c.frame == null && t >= (c.miss ? MISS_LEN : LEN)) {
            end(a, c);
            return;
        }
        if (c.miss) return;
        CombatState s = CombatStates.get(a);
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.fallDistance = 0;
        a.clearFire();
        if (c.red && c.frame == null && (t == GojoRedSystem.CUT || t >= PUNCH - 3 && world(t) >= KNEEL - 0.05f)) {
            GojoRedSystem.begin(a, c);
            return;
        }
        if (c.frame != null) {
            if (GojoRedSystem.tick(a, c)) {
                // (0.136, the user's wish: both of them cool down from here on)
                READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().gojoS2CooldownTicks));
                end(a, c);
                GojoShotSystem.cool(a);
            }
            return;
        }
        if (c.killed && t == KNEEL + 1) CombatSystem.playAbilityReaction(v, CombatAction.GOJO_S2_DEAD);
        if (!v.isAlive() || v.isRemoved() || t > KNEEL) return;
        SrRushSystem.face(v, a);
        if (!(a instanceof ServerPlayer)) SrRushSystem.put(a, c.origin.add(c.fwd.scale(plan(c.d0, t)[0]))); // (a player walks on his own client)
        // (from here on by the clock of the world)
        float before = world(t - 1), w = Math.min(world(t), KNEEL);
        double[] pl = plan(c.d0, w);
        if (w >= PULL && w < PUNCH) pl[1] = drawn(w);
        // 0.218: he was still on the move as it began (on his own client he is somewhere else than here): the line goes through where he really is
        if (a instanceof ServerPlayer) {
            Vec3 off = a.position().subtract(c.origin);
            double on = off.dot(c.fwd);
            off = new Vec3(off.x - c.fwd.x * on, 0, off.z - c.fwd.z * on);
            c.origin = c.origin.add(off);
            if (t <= HOOK1 + 2) c.origin = c.origin.add(c.fwd.scale(on - pl[0]));
        }
        // from where he really is when something stopped him
        double along = a.position().subtract(c.origin).dot(c.fwd), he = Math.abs(pl[0] - along) > 0.8 ? along : pl[0];
        double was = v.position().subtract(c.origin).dot(c.fwd), to = he + (w < BOOM ? within(pl[1], c.wall - he, w) : pl[1]);
        boolean pulled = w >= PULL && w < BOOM;
        if (passed(before, w, BOOM)) BlackFlash.settle(a, c.deadly, c.black);
        if (passed(before, w, ELBOW) || passed(before, w, BOOM)) c.wall = 99;
        if (!pulled && to > was + 0.3 && w > ELBOW) {
            // sent off fast: a wall on the way stops it for good, it does not come out on the other side
            for (double x = was + 0.25; x < Math.min(to, c.wall); x += 0.25) if (!passes(c, v, x)) c.wall = x - 0.25;
        }
        to = Math.min(to, Math.max(c.wall, was < c.wall ? 0 : was));
        Vec3 at = c.origin.add(c.fwd.scale(to));
        if (pulled) c.baseY = Mth.lerp(0.12, c.baseY, a.getY());
        follow(c, v, at, pulled ? 3 : 1);
        double y = c.baseY + pl[2];
        if (SrRushSystem.free(v, at.x, y, at.z)) SrRushSystem.put(v, new Vec3(at.x, y, at.z));
        else SrRushSystem.put(v, v.position());
        v.clearFire();
        // (on its knees till the film has it there too)
        SrRushSystem.stun(v, t < KNEEL ? 6 : 1);
        float hard = 0;
        for (int k : new int[]{HOOK1, HOOK2, ELBOW, FIST}) if (passed(before, w, k)) hard += weight(k);
        if (hard > 0) {
            float dmg = hard * c.share, can = Math.max(0f, v.getHealth() - 0.5f);
            if (dmg > can) {
                c.owed += dmg - can;
                dmg = can;
            }
            if (dmg > 0) SrRushSystem.hit(a, v, dmg);
        }
        if (t == KNEEL && c.owed > 0) {
            SrRushSystem.hit(a, v, c.owed + 1f);
            c.killed = !v.isAlive();
        }
    }

    /** Could it be there, a step up or down allowed? */
    static boolean passes(Beat c, LivingEntity v, double x) {
        Vec3 p = c.origin.add(c.fwd.scale(x));
        for (double up = 0; up <= 1.01; up += 0.5) if (SrRushSystem.free(v, p.x, c.baseY + up, p.z)) return true;
        return false;
    }

    /** The ground it goes over: up a step, down with the slope. */
    static void follow(Beat c, LivingEntity v, Vec3 to, double most) {
        if (!SrRushSystem.free(v, to.x, c.baseY, to.z)) {
            for (double up = 0.125; up <= most + 0.01; up += 0.125) if (SrRushSystem.free(v, to.x, c.baseY + up, to.z)) {
                c.baseY += up;
                return;
            }
            return;
        }
        for (int i = 0; i < 6 && SrRushSystem.free(v, to.x, c.baseY - 0.125, to.z); i++) c.baseY -= 0.125;
    }

    private static void end(LivingEntity a, Beat c) {
        ACTIVE.remove(a);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Beat c = ACTIVE.remove(event.getEntity());
        if (c != null && !c.miss && c.target.isAlive() && c.ticks < (c.frame != null ? c.cut + GojoRedSystem.KNEEL : KNEEL)) SrRushSystem.stun(c.target, 10);
    }

    // ================================================================== nothing reaches the two of them
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        if (ACTIVE.isEmpty() || event.getEntity().level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !filmed(event.getEntity())) return;
        Beat own = event.getSource().getEntity() instanceof LivingEntity by ? ACTIVE.get(by) : null;
        if (own == null || own.target != event.getEntity()) event.setCanceled(true);
    }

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
