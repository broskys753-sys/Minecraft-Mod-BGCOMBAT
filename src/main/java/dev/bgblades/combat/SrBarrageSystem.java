package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Akaza's ability 1 (key Z) - 0.66: the combo of the user's reference video, blow by blow and at its speed. The ticks
 * are those of the clips sr_s1 / sr_s1_victim (tools/efanim/anims_akaza_combo.py); how far apart the two stand at every
 * moment (DIST) is measured on the video, and they travel forward together (ADVANCE). The client moves the player and
 * draws the target by the same tables (client/fx/SrComboFx), so both are smooth.
 * Nothing in reach: the first two blows into the air (sr_s1_miss) and a short cooldown. Damage: srS1DamagePercent of the
 * target's life bar for all of it; only the last blow can kill. The target ends on its feet, stunned, 4.5 blocks away (0.67).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrBarrageSystem {
    public static final int START = 0, END = 1, MISS = 2;
    /** The blows: left to the belly, right over the top, the flurry, the ram, the rising arm, the spinning kick, the kick
     * in the air, the leg whipped up, the backflip kick, the last right. */
    public static final int H1 = 5, H2 = 9, RUSH0 = 16, RUSH1 = 21, RAM = 22, RISE = 28, KICK1 = 35, KICK2 = 40, KICK3 = 45, FLIP = 49, FIN = 59,
            LEN = 78, MISS_LEN = 24;
    /** 0.142: the AbilityMsg of the same key pressed again: from ASK_FROM on, till GRACE ticks after the end; NEXT = the target
     *  has stopped sliding: he goes on (SrAfterSystem). */
    public static final int MORE = 14, ASK_FROM = 50, NEXT = 72, GRACE = 6;
    private static final double REACH = 3.6;
    /** The step in, from wherever he stood to arm's length. */
    private static final float STEP_IN = 3.6f;

    /** {tick, blocks}: from his centre to the target's. The video's, but never under 0.95: closer than that two block
     *  bodies would stand one inside the other. */
    private static final float[][] DIST = {{0, 1.0f}, {6, 1.0f}, {9, 0.95f}, {15, 0.95f}, {17, 1.0f}, {21, 1.1f}, {23, 1.15f}, {26, 1.15f}, {28, 1.15f}, {31, 1.3f},
            {32.5f, 1.6f}, {34.5f, 1.4f}, {36, 1.25f}, {41, 1.2f}, {42.5f, 1.45f}, {45, 1.6f}, {49, 1.65f}, {51, 1.6f}, {54, 1.7f}, {55.5f, 1.7f}, {58, 1.15f},
            {59, 1.15f}, {62, 1.25f}, {63.5f, 2.2f}, {65, 3.0f}, {67, 3.75f}, {69.5f, 4.3f}, {72, 4.5f}};
    /** {tick, blocks}: how far he has come forward (after the step in). */
    private static final float[][] ADVANCE = {{0, 0}, {4, 0}, {5, 0.15f}, {9, 0.3f}, {14, 0.3f}, {16, 0.45f}, {22, 1.1f}, {27, 1.35f}, {28, 1.5f}, {33, 1.6f}, {35, 2.1f},
            {40, 2.7f}, {44, 2.8f}, {49, 2.9f}, {54, 2.75f}, {56, 2.75f}, {59, 3.6f}, {62, 3.7f}};

    private static double at(float[][] k, float t) {
        if (t <= k[0][0]) return k[0][1];
        for (int i = 1; i < k.length; i++)
            if (t <= k[i][0]) return Mth.lerp((t - k[i - 1][0]) / (k[i][0] - k[i - 1][0]), k[i - 1][1], k[i][1]);
        return k[k.length - 1][1];
    }

    /** Where the two are at tick t, along the line between them from where he started (d0 = how far it was then):
     *  {how far he has come, how far it is from him}. */
    public static double[] plan(double d0, float t) {
        float u = Mth.clamp(t / STEP_IN, 0f, 1f);
        double in = u * u * (3 - 2 * u), first = DIST[0][1];
        double dist = t < STEP_IN ? Mth.lerp(in, d0, first) : at(DIST, t);
        return new double[]{Math.max(0, d0 - first) * in + at(ADVANCE, t), dist};
    }

    private static final class Barrage {
        int ticks;
        LivingEntity target;
        Vec3 fwd, origin;
        double d0;
        float share = 1f, owed;
        boolean miss, more;
    }

    private static final Map<LivingEntity, Barrage> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private SrBarrageSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e) || SrAfterSystem.isBusy(e);
    }

    static void over(LivingEntity e) {
        MoveRules.over(READY_AT, e);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || isBusy(player) || cooldownLeft(player) > 0 || SrRushSystem.isBusy(player) || SrCompassSystem.isBusy(player) || SrDragonSystem.isBusy(player) || SrAirSystem.isBusy(player)
                || CharacterSystem.of(player) != CharacterType.AKAZA || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Barrage b = new Barrage();
        b.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        b.target = find(player, b.fwd);
        ACTIVE.put(player, b);
        if (b.target == null) {
            b.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srS1MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.SR_S1_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        LivingEntity t = b.target;
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srS1CooldownTicks));
        Vec3 d = t.position().subtract(player.position()).multiply(1, 0, 1);
        if (d.lengthSqr() > 1e-3) b.fwd = d.normalize();
        float yaw = (float) (Math.atan2(-b.fwd.x, b.fwd.z) * 180 / Math.PI);
        player.setYRot(yaw);
        player.setYBodyRot(yaw);
        player.setYHeadRot(yaw);
        b.origin = player.position();
        b.d0 = d.length();
        // the move's share of its life bar, spread over the blows
        float total = 0;
        for (int k = 0; k <= FIN; k++) total += weight(k);
        b.share = t.getMaxHealth() * cfg.srS1DamagePercent / 100f / total;
        AkazaM1.release(t);
        face(t, player);
        stun(t, LEN);
        NetworkManager.sendAction(player, CombatAction.SR_S1, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.SR_S1_VICTIM); // one clip for the whole move, in step with his
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    /** Whoever has just had the whole combo, and till when he can still go on with it. */
    private record Last(java.lang.ref.WeakReference<LivingEntity> target, long until) {}

    private static final Map<LivingEntity, Last> LAST = new WeakHashMap<>();

    /** 0.142: the key again, at the end of the move: more of it comes as soon as it is over. */
    public static void more(ServerPlayer player) {
        Barrage b = ACTIVE.get(player);
        if (b != null) {
            // (the client may be a tick or two ahead)
            if (!b.miss && b.ticks >= ASK_FROM - 3) b.more = true;
            return;
        }
        Last q = LAST.remove(player);
        CombatState s = CombatStates.get(player);
        if (q == null || player.level().getGameTime() > q.until || isBusy(player) || !s.combatMode || !CombatSystem.canUseCombat(player, s) || SrUltimateSystem.busyWithMove(player)
                || CharacterSystem.of(player) != CharacterType.AKAZA || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) return;
        LivingEntity v = q.target.get();
        if (!SrAfterSystem.can(player, v)) return;
        s.blockHeld = false;
        s.bufferedM1 = false;
        SrAfterSystem.begin(player, v);
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        if (t >= RUSH0 && t <= RUSH1) return 0.3f;
        return switch (t) {
            case H1, H2, RAM, RISE, KICK1, KICK2, KICK3 -> 1f;
            case FLIP -> 1.4f;
            case FIN -> 2.4f;
            default -> 0f;
        };
    }

    /** The nearest living thing in front of him within reach (a 70 degree cone each side). */
    private static LivingEntity find(LivingEntity a, Vec3 fwd) {
        LivingEntity best = null;
        double bestD = 1e9;
        for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(a.blockPosition()).inflate(REACH + 1),
                v -> v != a && v.isAlive() && !v.isSpectator() && !GojoCounterSystem.filmed(v) && !GojoShotSystem.safe(v) && !GojoBlueSystem.safe(v) && !GojoPurpleSystem.safe(v))) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            double dist = d.length();
            if (dist > REACH || Math.abs(v.getY() - a.getY()) > 2) continue;
            if (dist > 0.3 && d.normalize().dot(fwd) < Math.cos(Math.toRadians(70))) continue;
            if (dist < bestD) {
                bestD = dist;
                best = v;
            }
        }
        return best != null && GojoCounterSystem.caught(best, a) ? null : best; // (0.92)
    }

    /** Turns e to look at the one punching it. */
    private static void face(LivingEntity e, LivingEntity at) {
        Vec3 d = at.position().subtract(e.position());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setYBodyRot(yaw);
        e.yBodyRotO = yaw;
        e.setYHeadRot(yaw);
        e.yHeadRotO = yaw;
    }

    private static void put(LivingEntity e, Vec3 at) {
        if (e instanceof ServerPlayer sp) sp.connection.teleport(at.x, at.y, at.z, sp.getYRot(), 0f);
        else {
            if (e instanceof Mob m) MobControl.hold(m);
            e.setPos(at.x, at.y, at.z);
        }
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = false;
        e.fallDistance = 0;
    }

    private static void stun(LivingEntity v, int ticks) {
        CombatState vs = CombatStates.get(v);
        vs.setType(CombatStateType.HITSTUN, ticks);
        vs.selfDirty = true;
    }

    private static void hit(LivingEntity a, LivingEntity v, float dmg) {
        v.invulnerableTime = 0;
        v.hurt(ModDamageTypes.punch(a), dmg);
        v.setDeltaMovement(Vec3.ZERO);
        v.hurtMarked = false;
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Barrage b = ACTIVE.get(a);
        if (b == null) return;
        int t = ++b.ticks;
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            end(a, b);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (b.miss) {
            if (t >= MISS_LEN) end(a, b);
            return;
        }
        LivingEntity v = b.target;
        if (b.more && t >= NEXT && SrAfterSystem.can(a, v)) {
            ACTIVE.remove(a);
            SrAfterSystem.begin(a, v);
            return;
        }
        if (t >= LEN) {
            LAST.put(a, new Last(new java.lang.ref.WeakReference<>(v), a.level().getGameTime() + GRACE + 3));
            end(a, b);
            return;
        }
        if (!v.isAlive() || v.isRemoved()) return; // nothing left to hit: he finishes into the air
        face(v, a);
        double[] pl = plan(b.d0, t);
        // from where he really is when something stopped him
        double along = a.position().subtract(b.origin).dot(b.fwd);
        Vec3 to = b.origin.add(b.fwd.scale((pl[0] - along > 0.8 ? along : pl[0]) + pl[1]));
        to = new Vec3(to.x, v.getY(), to.z);
        put(v, v.level().noCollision(v, v.getBoundingBox().move(to.subtract(v.position())).deflate(1e-3)) ? to : v.position());
        stun(v, t < FIN ? 6 : LEN - t + 6);
        float w = weight(t);
        if (w > 0) {
            // only the last blow kills: what the others may not take is added to it
            float dmg = w * b.share + (t == FIN ? b.owed : 0f);
            if (t < FIN) {
                float can = Math.max(0f, v.getHealth() - 0.5f);
                if (dmg > can) {
                    b.owed += dmg - can;
                    dmg = can;
                }
            }
            if (dmg > 0) hit(a, v, dmg);
        }
    }

    private static void end(LivingEntity a, Barrage b) {
        ACTIVE.remove(a);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }
}
