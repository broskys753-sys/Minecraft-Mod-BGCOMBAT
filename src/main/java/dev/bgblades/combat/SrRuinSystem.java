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
 * 0.77: the first ability of Akaza's ultimate (Z while it runs), in two halves. The first is the series of twelve blows of
 * his old ability 4 (SrDragonSystem: the same ticks, the same walk). The second is the user's "Video Project 17" (30 frames
 * a second, tick = 66 + frame / 1.5): a sphere of light grows between his hands (SPHERE), it bursts (PART), his arms are
 * flung wide with the light on his fists (WIDE), his face (FACE), his eye (EYE), and both fists go into its belly together
 * (HIT): it stands on the ground, doubled up over them, while everything holds its breath. The light winds in on him (NIGHT),
 * a star (NOVA), and the blast (BLAST) throws it sixteen blocks away (LAND), where it lies till GETUP.
 * Where the two stand is in plan, read by the client too (client/fx/SrRuinFx). Nobody in reach: the first two blows and a
 * short cooldown. Damage: srU1DamagePercent of the target's life bar; what would kill it waits for the landing.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrRuinSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 22, END = 23, MISS = 24;
    public static final int[] BLOWS = SrDragonSystem.BLOWS;
    public static final int SPHERE = 66, PART = 75, WIDE = 78, FACE = 84, EYE = 93, INK = 95, HIT = 98, NIGHT = 126, NOVA = 131, NEGATIVE = 137, BLAST = 141, WHITE = 158, BACK = 168, LAND = 160, LEN = 198, GETUP = 196, VLEN = 212, MISS_LEN = 24;
    private static final double REACH = 4.0;
    /** Blocks gained with every blow. */
    private static final double STEP = 0.75;
    /** How far from him the blast throws it (0.109, the user's request: further than the 6.6 of the video). */
    private static final double FLUNG = 16.0;
    /** {tick, how far from him the target is} after the series. */
    private static final double[][] DIST = {{60, 1.12}, {64, 2.2}, {95.6, 2.2}, {97.8, 1.55}, {125, 1.55}, {141, 1.55}, {160, FLUNG}};

    private static double at(double[][] table, float t) {
        if (t <= table[0][0]) return table[0][1];
        for (int i = 1; i < table.length; i++) if (t < table[i][0]) return Mth.lerp((t - table[i - 1][0]) / (table[i][0] - table[i - 1][0]), table[i - 1][1], table[i][1]);
        return table[table.length - 1][1];
    }

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** At tick t (d0 = how far it was when the move began): {how far he has come, how far in front of him the target is, how
     *  high off the ground it is}. */
    public static double[] plan(double d0, float t) {
        double near = Math.min(d0, DIST[0][1]), he = Math.max(0, d0 - DIST[0][1]) * ease(t, 3.5, 7.5);
        for (int b : BLOWS) he += STEP * ease(t, b - 2.4, b + 0.4);
        // the step into the two fists; then he leans on, hardly moving
        he += 0.65 * Mth.clamp((t - 95.6) / 2.2, 0, 1) + 0.35 * Mth.clamp((t - HIT) / 27, 0, 1);
        double d = t < BLOWS[BLOWS.length - 1] ? Mth.lerp(ease(t, 3.5, 7.5), d0, Math.max(DIST[0][1], near)) : at(DIST, t);
        double u = Mth.clamp((t - BLAST) / (LAND - BLAST), 0, 1);
        return new double[]{he, d, 3.2 * 4 * u * (1 - u)};
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        if (t == HIT) return 5f;
        if (t == BLAST) return 8f;
        for (int b : BLOWS) if (b == t) return 1f;
        return 0f;
    }

    private static final class Ruin {
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY;
        float share, owed;
        boolean miss, killed;
        int ticks;
    }

    private static final Map<LivingEntity, Ruin> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private SrRuinSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** In the film (not an empty swing): he, or the one he has. */
    private static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Ruin> q : ACTIVE.entrySet())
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
                || SrRushSystem.isBusy(player) || SrCompassSystem.isBusy(player) || SrDragonSystem.isBusy(player) || SrAirSystem.isBusy(player) || SrPunishSystem.isBusy(player) || SrLegsSystem.isBusy(player) || SrNovaSystem.isBusy(player) || !player.onGround() || player.isPassenger()
                || CharacterSystem.of(player) != CharacterType.AKAZA || !SrUltimateSystem.isActive(player)
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Ruin c = new Ruin();
        c.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = player.position();
        LivingEntity t = c.target = SrRushSystem.find(player, c.fwd, REACH);
        if (t == null || !player.hasLineOfSight(t) || SrUltimateSystem.safe(t) || filmed(t)) {
            ACTIVE.put(player, c);
            c.target = null;
            c.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srU1MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.SR_S4_MISS, -1);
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
        NetworkManager.sendAction(player, CombatAction.SR_U2, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.SR_U2_VICTIM);
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Ruin c = ACTIVE.get(a);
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
        if (c.killed && t == LAND + 1) CombatSystem.playAbilityReaction(v, CombatAction.SR_U2_DEAD);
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
    private static void follow(Ruin c, LivingEntity v, Vec3 to, double high) {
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

    private static void end(LivingEntity a, Ruin c) {
        ACTIVE.remove(a);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Ruin c = ACTIVE.remove(event.getEntity());
        if (c != null && !c.miss && c.target.isAlive() && c.ticks < LAND) SrRushSystem.falling(c.target);
    }

    // ================================================================== nothing reaches the two of them
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        if (ACTIVE.isEmpty() || event.getEntity().level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !filmed(event.getEntity())) return;
        Ruin own = event.getSource().getEntity() instanceof LivingEntity by ? ACTIVE.get(by) : null;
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
