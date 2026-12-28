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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Akaza's ability 3 (key C) - 0.69: the move of the user's fourth reference video. The ticks are those of the clips sr_s3 /
 * sr_s3_victim (tools/efanim/anims_akaza_compass.py): on one leg, the foot stamped down (STOMP) - a circle of light opens
 * on the ground and its blast reaches the target three blocks away -, sunk low, the dash (DASH), over it, the heel driven
 * down on its back (HIT): the target is flattened there and stays there till GETUP, long after he has
 * flipped away backwards and is on guard again (LEN).
 * Where the two stand is measured on the video (plan), the same tables on the client (client/fx/SrCompassFx). Nobody in
 * reach: the stamp alone and a short cooldown. Damage: srS3DamagePercent of the target's life bar, a quarter of it by the
 * blast; only the heel kills, and whoever it kills stays as it lies.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrCompassSystem {
    /** Phases on the SrBarrageMsg (the client tells the three moves apart by them). */
    public static final int START = 6, END = 7, MISS = 8;
    public static final int STOMP = 6, BLAST = 7, DASH = 22, OVER = 34, HIT = 39, FLIP = 50, TIP = 61, LEN = 74, GETUP = 94, VLEN = 110, MISS_LEN = 26;
    private static final double REACH = 5.0;
    /** How far apart the blast leaves them at least; how far he is from it when the heel comes down; how far the flip
     *  takes him back. */
    private static final double APART = 3.0, OVER_IT = 1.05, BACK = 1.75;

    private static double ease(float t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** At tick t, along the line between them from where he started (d0 = how far it was then): {how far he has come, how
     *  far from that same start the target is}. */
    public static double[] plan(double d0, float t) {
        double far = Math.max(d0 + 0.25, APART), target = Mth.lerp(ease(t, BLAST - 0.5, BLAST + 4), d0, far), way = far - OVER_IT;
        double he = way * (0.26 * ease(t, DASH - 0.5, DASH + 2) + 0.12 * Mth.clamp((t - DASH - 2) / (OVER - DASH - 2.0), 0, 1) + 0.62 * ease(t, OVER - 0.8, HIT - 0.8))
                - BACK * ease(t, FLIP, FLIP + 7.5);
        return new double[]{he, target};
    }

    private static final class Compass {
        LivingEntity target;
        Vec3 fwd, origin;
        double d0;
        float share, owed;
        boolean miss, killed;
        int ticks;
    }

    private static final Map<LivingEntity, Compass> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private SrCompassSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrBarrageSystem.isBusy(player)
                || SrRushSystem.isBusy(player) || SrDragonSystem.isBusy(player) || SrAirSystem.isBusy(player) || SrNovaSystem.isBusy(player) || SrLegsSystem.isBusy(player) || SrRuinSystem.isBusy(player) || SrPunishSystem.isBusy(player) || !player.onGround() || CharacterSystem.of(player) != CharacterType.AKAZA
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Compass c = new Compass();
        c.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = player.position();
        LivingEntity t = c.target = SrRushSystem.find(player, c.fwd, REACH);
        ACTIVE.put(player, c);
        if (t == null || !player.hasLineOfSight(t)) {
            c.target = null;
            c.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srS3MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.SR_S3_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srS3CooldownTicks));
        Vec3 d = t.position().subtract(player.position()).multiply(1, 0, 1);
        if (d.lengthSqr() > 1e-3) c.fwd = d.normalize();
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        player.setYRot(yaw);
        player.setYBodyRot(yaw);
        player.setYHeadRot(yaw);
        c.d0 = d.length();
        c.share = t.getMaxHealth() * cfg.srS3DamagePercent / 100f;
        AkazaM1.release(t);
        SrRushSystem.face(t, player);
        SrRushSystem.stun(t, LEN);
        NetworkManager.sendAction(player, CombatAction.SR_S3, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.SR_S3_VICTIM); // one clip to the moment it is up again
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Compass c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            if (!c.miss && t < HIT && c.target.isAlive()) {
                // stopped before the heel: the target comes to
                SrRushSystem.stun(c.target, 12);
                CombatSystem.playAbilityReaction(c.target, CombatAction.STUN_HEAD_R);
            }
            end(a, c);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (t >= (c.miss ? MISS_LEN : LEN)) {
            end(a, c);
            return;
        }
        if (c.miss) return;
        LivingEntity v = c.target;
        if (c.killed && t == HIT + 1) CombatSystem.playAbilityReaction(v, CombatAction.SR_S3_DEAD);
        if (!v.isAlive() || v.isRemoved() || t > LEN - 2) return;
        if (t <= HIT) {
            SrRushSystem.face(v, a);
            Vec3 to = c.origin.add(c.fwd.scale(plan(c.d0, t)[1]));
            // a wall behind it: it stays against it
            SrRushSystem.put(v, SrRushSystem.free(v, to.x, v.getY(), to.z) ? new Vec3(to.x, v.getY(), to.z) : v.position());
            if (t < HIT) SrRushSystem.stun(v, 6);
            else flatten(v, VLEN - HIT);
        }
        float w = t == BLAST ? 0.25f : t == HIT ? 0.75f : 0f;
        if (w <= 0) return;
        float dmg = w * c.share;
        if (t == HIT) {
            dmg += c.owed;
            c.killed = dmg >= v.getHealth();
        } else {
            float can = Math.max(0f, v.getHealth() - 0.5f);
            c.owed = Math.max(0f, dmg - can);
            dmg = Math.min(dmg, can);
        }
        if (dmg > 0) SrRushSystem.hit(a, v, dmg);
        if (v.isAlive()) c.killed = false;
    }

    /** Down where the heel came down, till its clip has it up again: nothing moves it, nothing can be added to the blow. */
    static void flatten(LivingEntity v, int ticks) {
        CombatState ts = CombatStates.get(v);
        ts.setType(CombatStateType.KNOCKDOWN, ticks);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.fallOnLanding = false;
        ts.hoverTicks = 0;
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        ts.selfDirty = true;
    }

    private static void end(LivingEntity a, Compass c) {
        ACTIVE.remove(a);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }
}
