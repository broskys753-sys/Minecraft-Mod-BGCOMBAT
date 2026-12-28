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
 * 0.74: the first ability of Akaza's ultimate - the key of ability 1 (Z) while the ultimate runs. The user's second film for
 * it, whole: the ticks are those of the clips sr_u1 / sr_u1_victim (tools/efanim/anims_akaza_claws.py) and of client/fx/SrPunishFx.
 * The leap over (LEAP), the two claws that nail it to the ground (SLASH1, SLASH2), torn at, the leap back and the dash, the claw
 * from under (CLAW), the kick held against its jaw (KICK - LET) that sends it away, the light in the hand and the burst, the
 * fists turned aside, FACE, BELLY1, BELLY2, the claws of the dark (DARK), THROW, the palms (PALMS - FREE), the palms again (BLOW)
 * and, after the long stillness, the blast (BLAST); the target lies on its back from LAND to GETUP.
 * Where the two stand is in plan, read by the client too. Nothing reaches either of them while it lasts. Damage:
 * srU1DamagePercent of the target's life bar, most of it with the last two; only LAND kills.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrPunishSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 14, END = 15, MISS = 16;
    public static final int LEAP = 4, SLASH1 = 17, SLASH2 = 24, BACK = 38, BACKED = 41, DASH = 53, CLAW = 61, KICK = 76, LET = 108, HAND = 141, BURST = 157, FACE = 214, BELLY1 = 221, BELLY2 = 228, THROW = 272,
            PALMS = 283, FREE = 290, WHEEL = 296, THRUST = 310, BLOW = 323, BLAST = 369, LAND = 385, LEN = 430, GETUP = 452, VLEN = 468, MISS_LEN = 30;
    public static final int[] DARK = {234, 238, 242, 246, 252, 256, 262, 266};
    private static final double REACH = 7.5;
    /** {tick, how far he is past the place the target stood in}, once he is over it. */
    private static final double[][] PAST = {{15.8, -1.15}, {25.5, -1.15}, {28, -0.45}, {37.6, -0.45}, {BACKED, -4.6}, {DASH, -4.6}, {55.6, -0.95}, {72, -0.95}, {75.5, -0.58}, {126, -0.58}, {140, 1.0}, {176, 1.0}, {182, 3.1}, {190, 3.1},
            {192, 3.3}, {202, 3.3}, {204, 3.5}, {213, 3.5}, {216, 3.8}, {220, 3.8}, {222, 3.95}, {227, 3.95}, {229, 4.1}, {277, 4.1}, {282.6, 6.65}, {301, 6.65}, {306, 8.95}, {LEN, 8.95}};
    /** {tick, how far from him the target is}. */
    private static final double[][] DIST = {{15.8, 1.15}, {25.5, 1.15}, {28, 0.45}, {37.6, 0.45}, {BACKED, 4.6}, {DASH, 4.6}, {55.6, 0.95}, {72, 0.95}, {75.5, 0.58}, {LET, 0.58}, {114, 5.0}, {126, 5.0}, {140, 3.2}, {176, 3.2}, {182, 1.1},
            {THROW - 0.4, 1.1}, {277, 3.6}, {282.6, 1.05}, {FREE - 0.4, 1.05}, {295, 3.4}, {301, 3.4}, {306, 1.1}, {BLOW - 0.4, 1.1}, {327, 2.1}, {BLAST - 1, 2.3}, {LAND - 1, 9.0}};
    /** {tick, how high off the ground the target is}. */
    private static final double[][] HIGH = {{LET, 0}, {109.5, 0.8}, {112, 0.5}, {114, 0}, {115.5, 0.25}, {117, 0}, {THROW, 0}, {274, 0.6}, {278, 0}, {FREE, 0}, {291.6, 0.45}, {294.6, 0}, {BLOW - 0.3, 0}, {326, 0.45}, {BLAST, 0.45},
            {375, 1.7}, {LAND - 1, 0}};

    private static double at(double[][] table, double t) {
        if (t <= table[0][0]) return table[0][1];
        for (int i = 1; i < table.length; i++) if (t <= table[i][0]) {
            double u = (t - table[i - 1][0]) / (table[i][0] - table[i - 1][0]);
            return Mth.lerp(u * u * (3 - 2 * u), table[i - 1][1], table[i][1]);
        }
        return table[table.length - 1][1];
    }

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** At tick t (d0 = how far it was when the move began): {how far he has come, how far in front of him the target is, how
     *  high off the ground it is}. */
    public static double[] plan(double d0, float t) {
        if (t < PAST[0][0]) {
            double come = (d0 + PAST[0][1]) * ease(t, LEAP, PAST[0][0]);
            return new double[]{come, d0 - come, 0};
        }
        return new double[]{d0 + at(PAST, t), at(DIST, t), at(HIGH, t)};
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        for (int k : DARK) if (k == t) return 0.6f;
        return switch (t) {
            case SLASH1, SLASH2, CLAW, KICK, THROW, FREE -> 2f;
            case 29, 31, 33, 35 -> 0.4f;
            case FACE -> 1.5f;
            case 191, 203, LET, BELLY1, BELLY2 -> 1f;
            case 250, 260 -> 0.6f;
            case BLOW -> 3f;
            case BLAST -> 8f;
            default -> 0f;
        };
    }

    private static final class Punish {
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY;
        float share, owed;
        boolean miss, killed;
        int ticks;
    }

    private static final Map<LivingEntity, Punish> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private SrPunishSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** In the film (not an empty swing): he, or the one he has. */
    private static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Punish> q : ACTIVE.entrySet())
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
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrBarrageSystem.isBusy(player)
                || SrRushSystem.isBusy(player) || SrCompassSystem.isBusy(player) || SrDragonSystem.isBusy(player) || SrAirSystem.isBusy(player) || SrRuinSystem.isBusy(player) || SrLegsSystem.isBusy(player) || SrNovaSystem.isBusy(player) || !player.onGround() || player.isPassenger()
                || CharacterSystem.of(player) != CharacterType.AKAZA || !SrUltimateSystem.isActive(player)
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Punish c = new Punish();
        c.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = player.position();
        LivingEntity t = c.target = SrRushSystem.find(player, c.fwd, REACH);
        if (t == null || !player.hasLineOfSight(t) || SrUltimateSystem.safe(t) || filmed(t)) {
            ACTIVE.put(player, c);
            c.target = null;
            c.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srU1MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.SR_U1_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        ACTIVE.put(player, c);
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srU1CooldownTicks));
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
        c.share = t.getMaxHealth() * cfg.srU1DamagePercent / 100f / total;
        AkazaM1.release(t);
        SrRushSystem.face(t, player);
        SrRushSystem.stun(t, LEN);
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m.getTarget() == player)) m.setTarget(null);
        NetworkManager.sendAction(player, CombatAction.SR_U1, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.SR_U1_VICTIM);
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Punish c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        boolean gone = !c.miss && t < LAND && (!v.isAlive() || v.isRemoved() || v.level() != a.level());
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a) || gone) {
            // stopped half way: the target falls from where it is
            if (!c.miss && t < LAND && v.isAlive() && !v.isRemoved()) SrRushSystem.falling(v);
            end(a, c);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (t >= (c.miss ? MISS_LEN : LEN)) {
            end(a, c);
            return;
        }
        if (c.miss) return;
        CombatState s = CombatStates.get(a);
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.fallDistance = 0;
        a.clearFire();
        if (c.killed && t == LAND + 1) CombatSystem.playAbilityReaction(v, CombatAction.SR_U1_DEAD);
        if (!v.isAlive() || v.isRemoved() || t > LAND) return;
        SrRushSystem.face(v, a);
        double[] pl = plan(c.d0, t);
        // from where he really is when something stopped him
        double along = a.position().subtract(c.origin).dot(c.fwd);
        Vec3 to = c.origin.add(c.fwd.scale((pl[0] - along > 0.8 ? along : pl[0]) + pl[1]));
        follow(c, v, to, pl[2]);
        double y = c.baseY + pl[2];
        // a wall: it stays against it; a ceiling: under it
        if (SrRushSystem.free(v, to.x, y, to.z)) SrRushSystem.put(v, new Vec3(to.x, y, to.z));
        else SrRushSystem.put(v, SrRushSystem.free(v, v.getX(), y, v.getZ()) ? new Vec3(v.getX(), y, v.getZ()) : v.position());
        v.clearFire();
        if (t < LAND) SrRushSystem.stun(v, 6);
        else SrCompassSystem.flatten(v, VLEN - LAND);
        float w = weight(t);
        if (w > 0) {
            float dmg = w * c.share, can = Math.max(0f, v.getHealth() - 0.5f);
            if (dmg > can) {
                c.owed += dmg - can;
                dmg = can;
            }
            if (dmg > 0) SrRushSystem.hit(a, v, dmg);
        }
        if (t == LAND && c.owed > 0) {
            SrRushSystem.hit(a, v, c.owed + 1f);
            c.killed = !v.isAlive();
        }
    }

    /** The ground it is sent over: up a step, down with the slope. */
    private static void follow(Punish c, LivingEntity v, Vec3 to, double high) {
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

    private static void end(LivingEntity a, Punish c) {
        ACTIVE.remove(a);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Punish c = ACTIVE.remove(event.getEntity());
        if (c != null && !c.miss && c.target.isAlive() && c.ticks < LAND) SrRushSystem.falling(c.target);
    }

    // ================================================================== nothing reaches the two of them
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        if (ACTIVE.isEmpty() || event.getEntity().level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !filmed(event.getEntity())) return;
        Punish own = event.getSource().getEntity() instanceof LivingEntity by ? ACTIVE.get(by) : null;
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
