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
 * 0.85: Gojo's first ability (Z). Phase one: his right fist in the stomach (HIT): the target is stunned, bent over with a hand
 * on it, and he hops back a little. Phase two (from PART2) is the user's "Mossa1.mp4" (30 frames a second, tick = PART2 +
 * (frame - 2) / 1.5): he comes on and beats it with nineteen blows (BLOWS), and with a last one (FIN) knocks it away to his
 * left, where it falls (LAND). From RETURN to LEN the camera goes back to where it was. Where the two stand is in plan, read by
 * the client too (client/fx/GojoComboFx). 0.199 (the user's wish): the nineteen blows come 1.2 times as fast as in the video (quick). Nobody in reach: only the first punch, a short cooldown. Damage: gojoS1DamagePercent
 * of the target's life bar; what would kill it waits for the fall.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GojoComboSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 33, END = 34, MISS = 35;
    /** Which of them are of the right hand; the rest of the left. */
    public static final int[] BLOWS = {33, 40, 43, 46, 48, 51, 53, 57, 59, 65, 67, 72, 76, 78, 80, 83, 88, 93, 101};
    public static final String ARMS = "RRLRLLRLRLRLRLRLRLL";
    public static final int HIT = 6, PART2 = 26, FIN = 112, LAND = 126, RETURN = 121, LEN = 143, GETUP = 149, VLEN = 165, MISS_LEN = 24;
    /** How many blows it all is. */
    static final int ALL_BLOWS = BLOWS.length + 2;
    private static final double REACH = 3.8, NEAR = 1.30;
    /** {tick, how far from him the target is}, {.., how far to his right}, {.., how high}. */
    private static final double[][] DIST = {{HIT, NEAR}, {12, NEAR}, {18, 2.15}, {PART2, 2.15}, {31, 1.32}, {FIN, 1.32}, {LAND, 3.1}, {LAND + 4, 3.3}},
            SIDE = {{FIN, 0}, {LAND, -3.0}, {LAND + 4, -3.4}},
            HIGH = {{FIN, 0}, {FIN + 2, 0.45}, {FIN + 5, 0.95}, {FIN + 8, 1.0}, {FIN + 11, 0.6}, {LAND, 0}};

    /** The tick of the move for a tick of the video's own pace (the first blow at 33, the nineteenth at 114, the last one at 125): anims_gojo.S1_NOW is the same. */
    public static float quick(float t) {
        return t <= 33 ? t : t < 114 ? 33 + (t - 33) * 68 / 81f : t - 13;
    }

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
     *  far to his right, how high off the ground}. */
    public static double[] plan(double d0, float t) {
        // (up to it, a hop back, on to it again)
        double he = Math.max(0, d0 - NEAR) * ease(t, 0.8, HIT) - 0.85 * ease(t, 12, 18) + 0.92 * ease(t, PART2, 31);
        return new double[]{he, t < HIT ? Mth.lerp(ease(t, 0.8, HIT), d0, Math.min(d0, NEAR)) : at(DIST, t), at(SIDE, t), at(HIGH, t)};
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        if (t == HIT) return 3f;
        if (t == FIN) return 6f;
        for (int b : BLOWS) if (b == t) return 1f;
        return 0f;
    }

    private static final class Beat {
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY;
        float share, owed;
        boolean miss, killed;
        int ticks;
    }

    private static final Map<LivingEntity, Beat> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private GojoComboSystem() {}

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
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || GojoPullSystem.isBusy(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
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
        if (t == null || !player.hasLineOfSight(t) || SrUltimateSystem.safe(t) || GojoCounterSystem.filmed(t) || filmed(t) || GojoPullSystem.filmed(t)) {
            ACTIVE.put(player, c);
            c.target = null;
            c.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.gojoS1MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.GOJO_S1_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        ACTIVE.put(player, c);
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.gojoS1CooldownTicks));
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
        c.share = t.getMaxHealth() * cfg.gojoS1DamagePercent / 100f / total;
        AkazaM1.release(t);
        SrRushSystem.face(t, player);
        SrRushSystem.stun(t, LAND);
        for (Mob m : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24), m -> m.getTarget() == player)) m.setTarget(null);
        NetworkManager.sendAction(player, CombatAction.GOJO_S1, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.GOJO_S1_VICTIM);
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Beat c = ACTIVE.get(a);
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
        if (c.killed && t == LAND + 1) CombatSystem.playAbilityReaction(v, CombatAction.GOJO_S1_DEAD);
        if (!v.isAlive() || v.isRemoved() || t > LAND) return;
        SrRushSystem.face(v, a);
        double[] pl = plan(c.d0, t);
        // from where he really is when something stopped him
        double along = a.position().subtract(c.origin).dot(c.fwd);
        Vec3 to = c.origin.add(c.fwd.scale((Math.abs(pl[0] - along) > 0.8 ? along : pl[0]) + pl[1])).add(new Vec3(-c.fwd.z, 0, c.fwd.x).scale(pl[2]));
        follow(c, v, to, pl[3]);
        double y = c.baseY + pl[3];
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
    private static void follow(Beat c, LivingEntity v, Vec3 to, double high) {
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

    private static void end(LivingEntity a, Beat c) {
        ACTIVE.remove(a);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Beat c = ACTIVE.remove(event.getEntity());
        if (c != null && !c.miss && c.target.isAlive() && c.ticks < LAND) SrRushSystem.falling(c.target);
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
