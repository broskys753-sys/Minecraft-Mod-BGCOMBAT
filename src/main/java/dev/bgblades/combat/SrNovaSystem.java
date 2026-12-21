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
 * 0.80: the third ability of Seiran's ultimate (C while it runs), after the user's three videos of one move ("Video Project
 * 26", "23", "23 (1)", tick = seconds * 20, the parts at 0, PART2, PART3). Part one: the stamp (STAMP) that opens the snow
 * crystal round him, red, then blue; the room of blue fog; the red copies of him rising out of its hexagons; the open palm.
 * Part two: the blows thrown into the air with the copies, the fireworks, the seal, the white, the burst of light. Part
 * three: the target is struck by shots of light from every side (HITS), the white, he holds his fist out, and the target is
 * thrown away along the ground (LAUNCH) and goes down on its back (LAND), where it lies till GETUP. The target keeps its
 * feet on the ground the whole time, outside the crystal (shoved out past its edge by the stamp): the attack is from
 * afar. Where the two stand is in plan, read by the client too (client/fx/SrNovaFx). Nobody in reach: the stamp and two
 * blows into the air, a short cooldown. Damage: srU3DamagePercent of the target's life bar; what would kill it waits for
 * the landing.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrNovaSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 30, END = 31, MISS = 32;
    public static final int STAMP = 4, DUST = 24, ANKLES = 32, TOP = 48, TO_BLUE = 58, PILLARS = 92, EYES = 102, ARM = 108, STANCE = 116, ROOM = 126, COPIES = 134,
            PALM = 174, PART2 = 188, SMILE = 243, SEAL = 262, WHITE = 264, BURST = 268, PART3 = 274, BLANK = 308, FIST = 318, LAUNCH = 336, LAND = 344,
            LEN = 360, GETUP = 376, VLEN = 392, MISS_LEN = 30;
    /** The blows into the air (0.82: one every 3 ticks, never a pause; tick, and what: 0 straight, 1 hook, 2 from below, 3 from above, 4 the arm swept wide; arm: 1 right). */
    public static final int[][] BLOWS = {{190, 4, 1}, {193, 0, 0}, {196, 0, 1}, {199, 0, 0}, {202, 0, 1}, {205, 0, 0}, {208, 0, 1}, {211, 0, 0}, {214, 1, 1}, {217, 1, 0}, {220, 2, 1}, {223, 3, 0},
            {226, 4, 1}, {229, 0, 0}, {232, 0, 1}, {235, 0, 0}, {238, 0, 1}, {241, 0, 0}, {244, 1, 1}, {247, 1, 0}, {250, 2, 1}, {253, 3, 0}, {256, 0, 1}, {259, 0, 0}};
    public static final int[] HITS = new int[26];
    /** How far the target is sent: at least OUT (past the crystal, CRYSTAL wide), at most FAR; then THROWN further. */
    public static final double CRYSTAL = 8.5, OUT = 10.0, FAR = 13.0, THROWN = 5.0;
    private static final double REACH = 15.0;

    static {
        for (int i = 0; i < HITS.length; i++) HITS[i] = 280 + i;
    }

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** At tick t (d0 = how far it was when the move began): {how far he has come (never: he stays in the middle), how far
     *  in front of him the target is, how high off the ground it is (always 0: it keeps its feet)}. */
    public static double[] plan(double d0, float t) {
        double d1 = Mth.clamp(d0, OUT, FAR), u = t < STAMP ? 0 : Mth.clamp((t - STAMP) / 6.0, 0, 1);
        double v = Mth.clamp((t - LAUNCH) / (LAND + 4 - LAUNCH), 0, 1);
        double d = Mth.lerp(1 - (1 - u) * (1 - u), d0, d1) + THROWN * (1 - (1 - v) * (1 - v));
        return new double[]{0, d, 0};
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        if (t == LAUNCH) return 8f;
        for (int b : HITS) if (b == t) return 1f;
        return 0f;
    }

    private static final class Nova {
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY;
        float share, owed;
        boolean miss, killed;
        int ticks;
    }

    private static final Map<LivingEntity, Nova> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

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
                || CharacterSystem.of(player) != CharacterType.SEIRAN || !SrUltimateSystem.isActive(player)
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
        if (t == null || !player.hasLineOfSight(t) || SrUltimateSystem.isBusy(t) || filmed(t)) {
            ACTIVE.put(player, c);
            c.target = null;
            c.miss = true;
            READY_AT.put(player, player.level().getGameTime() + cfg.srU3MissCooldownTicks);
            NetworkManager.sendAction(player, CombatAction.SR_U5_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        ACTIVE.put(player, c);
        READY_AT.put(player, player.level().getGameTime() + cfg.srU3CooldownTicks);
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
        SeiranM1.release(t);
        SrRushSystem.face(t, player);
        SrRushSystem.stun(t, LEN);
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
        if (!v.isAlive() || v.isRemoved() || t > LAND) return;
        SrRushSystem.face(v, a);
        double[] pl = plan(c.d0, t);
        Vec3 to = c.origin.add(c.fwd.scale(pl[1]));
        follow(c, v, to, 0);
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
    private static void follow(Nova c, LivingEntity v, Vec3 to, double high) {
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

    private static void end(LivingEntity a, Nova c) {
        ACTIVE.remove(a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Nova c = ACTIVE.remove(event.getEntity());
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
