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
 * The third ability of Akaza's ultimate (C while it runs). 0.104: after the user's "Video Project 19", copied to the letter (tick = 2 + frame / 1.5).
 * The stamp (STAMP); his bust among the pillars of light; the crystal on the floor, the red copies of him (ROOM); the hand that opens and
 * closes, the eye (PALM, EYE); the blows into the air, one every 2 ticks without a rest (FIRST to PUNCH_END); the axe kick; the seal (SEAL) and the white; the target,
 * up in the air ahead of him, among the fireworks (BURST), struck once more (LAST) and then by shots of light from every side (HITS) till all is white;
 * his face (SMILE); the light left in the target bursts and flings it far away (FALL; 0.106) on its back (LAND), it slides on and lies there till GETUP. The stamp shoves it out past the edge of
 * the crystal: the attack is from afar. Where the two stand is in plan, read by the client too (client/fx/SrNovaFx). Nobody in reach: the
 * stamp and two blows into the air, a short cooldown. Damage: srU3DamagePercent of the target's life bar; what would kill it waits for the landing.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrNovaSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 30, END = 31, MISS = 32;
    public static final int STAMP = 5, ROOM = 17, COPIES = 29, PALM = 37, EYE = 49, FIRST = 54, PUNCH_END = 108, SEAL = 114, WHITE = 117, BURST = 121, LAST = 146,
            PART3 = 149, BLANK = 192, SMILE = 197, FALL = 214, LAND = 226, LEN = 230, GETUP = 248, VLEN = 264, MISS_LEN = 30;
    /** 0.106: the two kicks that break the volley: the left foot, then the right (the two punches round each are left out). */
    public static final int[] KICKS = {73, 99};
    /** The shots of light on the target, as the video counts them (from 6 to 31). */
    public static final int[] HITS = {150, 154, 157, 161, 163, 166, 169, 173, 175, 177, 179, 181, 182, 183, 184, 185, 186, 187, 188, 189, 190, 191, 192};
    /** How far the target is sent: at least OUT (past the crystal, CRYSTAL wide), at most FAR; how high it hangs; how near him it comes down. */
    public static final double CRYSTAL = 9.6, OUT = 10.0, FAR = 13.0, HIGH = 4.6, NEAR = 7.0;
    /** 0.106: how far from him it is flung at the end, and how far it slides on its back from there. */
    public static final double FLUNG = 18.0, SLIDE = 1.5;
    private static final double REACH = 15.0;

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** At tick t (d0 = how far it was when the move began): {how far he has come (never: he stays in the middle), how far
     *  in front of him the target is, how high off the ground it is}. It goes up, and comes nearer, while all is white. */
    public static double[] plan(double d0, float t) {
        double d1 = Mth.clamp(d0, OUT, FAR), u = t < STAMP ? 0 : Mth.clamp((t - STAMP) / 6.0, 0, 1);
        double d = Mth.lerp(ease(t, SMILE - 6, SMILE), Mth.lerp(1 - (1 - u) * (1 - u), d0, d1), NEAR), v = Mth.clamp((t - FALL) / (double) (LAND - FALL), 0, 1);
        double on = 1 - Mth.clamp((t - LAND) / (double) (LEN - LAND), 0, 1);
        d += (FLUNG - NEAR) * (1 - Math.pow(1 - v, 1.25)) + SLIDE * (1 - on * on);
        return new double[]{0, d, HIGH * ease(t, WHITE - 1, BURST - 1) * (1 - v * v) + 1.3 * Math.sin(Math.PI * v)};
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        if (t == BURST || t == LAST) return 3f;
        if (t == LAND) return 5f;
        for (int b : HITS) if (b == t) return 1f;
        return 0f;
    }

    private static final class Nova {
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY;
        float share, owed;
        boolean miss, killed, flew;
        int ticks;
    }

    private static final Map<LivingEntity, Nova> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private SrNovaSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** In the film (not an empty swing): he, or the one he has. */
    private static boolean filmed(LivingEntity e) {
        for (Map.Entry<LivingEntity, Nova> q : ACTIVE.entrySet())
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
                || SrRushSystem.isBusy(player) || SrCompassSystem.isBusy(player) || SrDragonSystem.isBusy(player) || SrAirSystem.isBusy(player) || SrPunishSystem.isBusy(player) || SrRuinSystem.isBusy(player) || SrLegsSystem.isBusy(player) || !player.onGround() || player.isPassenger()
                || CharacterSystem.of(player) != CharacterType.AKAZA || !SrUltimateSystem.isActive(player)
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Nova c = new Nova();
        c.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = player.position();
        LivingEntity t = c.target = SrRushSystem.find(player, c.fwd, REACH);
        if (t == null || !player.hasLineOfSight(t) || SrUltimateSystem.safe(t) || filmed(t)) {
            ACTIVE.put(player, c);
            c.target = null;
            c.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srU3MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.SR_U5_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        begin(player, t, c);
    }

    /** 0.106: the move done by whoever, to whoever (the tests: how it is for the player it is done to). */
    public static void act(LivingEntity a, LivingEntity t) {
        Nova c = new Nova();
        c.fwd = Vec3.directionFromRotation(0, a.getYRot());
        c.origin = a.position();
        c.target = t;
        begin(a, t, c);
    }

    private static void begin(LivingEntity player, LivingEntity t, Nova c) {
        CombatConfig cfg = CombatConfig.get();
        ACTIVE.put(player, c);
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srU3CooldownTicks));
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
        c.share = t.getMaxHealth() * cfg.srU3DamagePercent / 100f / total;
        AkazaM1.release(t);
        SrRushSystem.face(t, player);
        SrRushSystem.stun(t, LEN);
        c.flew = GojoCounterSystem.aloft(t, true);
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m.getTarget() == player)) m.setTarget(null);
        NetworkManager.sendAction(player, CombatAction.SR_U5, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.SR_U5_VICTIM);
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Nova c = ACTIVE.get(a);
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
        // 0.82: as in the activation of the ultimate: the stamp throws everybody else away, then nobody comes near
        if (t >= STAMP) {
            double r = CombatConfig.get().ultRepelRadius;
            SrUltimateSystem.repel(a, t == STAMP ? r : r * 0.6, t == STAMP, v);
        }
        CombatState s = CombatStates.get(a);
        s.invulnerableUntil = a.level().getGameTime() + 3;
        if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        a.fallDistance = 0;
        a.clearFire();
        if (c.killed && t == LAND + 1) CombatSystem.playAbilityReaction(v, CombatAction.SR_U5_DEAD);
        if (!v.isAlive() || v.isRemoved()) return;
        ServerPlayer p = v instanceof ServerPlayer sp ? sp : null;
        // (a player's own client turns him: it sees the film too)
        if (p == null) SrRushSystem.face(v, a);
        double[] pl = plan(c.d0, t);
        Vec3 to = c.origin.add(c.fwd.scale(pl[1]));
        c.baseY = follow(v, to, c.baseY);
        to = where(v, to, c.baseY + pl[2]);
        // (0.106: a player moves himself along the plan, on his own client; put there only if he is not where he should be)
        if (p == null) SrRushSystem.put(v, to);
        else {
            if (t == LAND || p.position().distanceToSqr(to) > 9) p.connection.teleport(to.x, to.y, to.z, p.getYRot(), p.getXRot());
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
        }
        v.clearFire();
        if (t < LAND) SrRushSystem.stun(v, 6);
        else SrCompassSystem.flatten(v, VLEN - t);
        float w = weight(t);
        if (w > 0) {
            float dmg = w * c.share, can = Math.max(0f, v.getHealth() - 0.5f);
            if (dmg > can) {
                c.owed += dmg - can;
                dmg = can;
            }
            if (dmg > 0) SrRushSystem.hit(a, v, dmg);
        }
        if (t == LAND) grounded(c);
        if (t == LAND && c.owed > 0) {
            SrRushSystem.hit(a, v, c.owed + 1f);
            c.killed = !v.isAlive();
        }
    }

    /** The height of the ground it is sent over (read by its own client too): up a step, down with the slope. */
    public static double follow(LivingEntity v, Vec3 to, double baseY) {
        if (!SrRushSystem.free(v, to.x, baseY, to.z)) {
            for (double up = 0.25; up <= 1.01; up += 0.25) if (SrRushSystem.free(v, to.x, baseY + up, to.z)) return baseY + up;
            return baseY;
        }
        for (int i = 0; i < 8 && SrRushSystem.free(v, to.x, baseY - 0.125, to.z); i++) baseY -= 0.125;
        return baseY;
    }

    /** Where it can be: a wall: it stays against it; a ceiling: under it. */
    public static Vec3 where(LivingEntity v, Vec3 to, double y) {
        if (SrRushSystem.free(v, to.x, y, to.z)) return new Vec3(to.x, y, to.z);
        return SrRushSystem.free(v, v.getX(), y, v.getZ()) ? new Vec3(v.getX(), y, v.getZ()) : v.position();
    }

    private static void grounded(Nova c) {
        if (c.flew) GojoCounterSystem.aloft(c.target, false);
        c.flew = false;
    }

    private static void end(LivingEntity a, Nova c) {
        ACTIVE.remove(a);
        grounded(c);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Nova c = ACTIVE.remove(event.getEntity());
        if (c != null) grounded(c);
        for (Nova q : ACTIVE.values()) if (q.target == event.getEntity()) grounded(q);
        if (c != null && !c.miss && c.target.isAlive() && c.ticks < LAND) SrRushSystem.falling(c.target);
    }

    // ================================================================== nothing reaches the two of them
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        if (ACTIVE.isEmpty() || event.getEntity().level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !filmed(event.getEntity())) return;
        Nova own = event.getSource().getEntity() instanceof LivingEntity by ? ACTIVE.get(by) : null;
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
