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
 * Akaza's ability 4 (key G) - 0.71: the move of the user's three reference videos. The ticks are those of the clips sr_s4 /
 * sr_s4_victim (tools/efanim/anims_akaza_dragon.py): twelve quick blows (BLOWS) that walk the target nine blocks back, the
 * thirteenth sunk into its belly and held there (HEAVY) while the light gathers, the drill in the air with the dragons
 * round the two of them (SPIN0 - SPIN1), the uppercut off the ground (UPPER) that sends it high up, the blast under it
 * (BLAST); it comes down on its back beside him (LAND) and lies there
 * till GETUP.
 * Where the two stand is in plan, read by the client too (client/fx/SrDragonFx). Nobody in reach: the first two blows and a
 * short cooldown. Damage: srS4DamagePercent of the target's life bar; what would kill it waits for the landing.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrDragonSystem {
    /** Phases on the SrBarrageMsg (the client tells the four moves apart by them). */
    public static final int START = 9, END = 10, MISS = 11;
    public static final int[] BLOWS = {8, 16, 21, 25, 29, 35, 38, 43, 48, 52, 56, 60};
    public static final int HEAVY = 66, GATHER = 84, SPIN0 = 91, SPIN1 = 107, UPPER = 111, BLAST = 113, LAND = 138, LEN = 140, GETUP = 172, VLEN = 188, MISS_LEN = 24;
    private static final double REACH = 4.0;
    /** Blocks gained with every blow; how high the uppercut sends it. */
    private static final double STEP = 0.75, HIGH = 9.0;
    /** {tick, how far from him the target is}. */
    private static final double[][] DIST = {{7, 1.12}, {60, 1.12}, {66, 1.25}, {91, 1.25}, {93, 1.4}, {107, 1.4}, {110, 1.0}, {120, 1.2}, {138, 1.6}};

    private static double ease(double t, double from, double to) {
        double u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** At tick t (d0 = how far it was when the move began): {how far he has come, how far in front of him the target is, how
     *  high off the ground it is}. */
    public static double[] plan(double d0, float t) {
        double he = Math.max(0, d0 - DIST[0][1]) * ease(t, 3.5, 7.5);
        for (int b : BLOWS) he += STEP * ease(t, b - 2.4, b + 0.4);
        he += 0.3 * ease(t, HEAVY - 2, HEAVY + 0.4);
        double d = Mth.lerp(ease(t, 3.5, 7.5), d0, Math.max(DIST[0][1], Math.min(d0, DIST[0][1])));
        for (int i = 1; i < DIST.length; i++) if (t > DIST[i - 1][0]) d = Mth.lerp(ease(t, DIST[i - 1][0], DIST[i][0]), DIST[i - 1][1], DIST[i][1]);
        double u = Mth.clamp((t - UPPER) / (LAND - UPPER), 0, 1);
        return new double[]{he, d, HIGH * 4 * u * (1 - u)};
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        if (t == HEAVY) return 3f;
        if (t == UPPER) return 5f;
        if (t > SPIN0 + 1 && t < SPIN1 && t % 3 == 0) return 0.5f;
        for (int b : BLOWS) if (b == t) return 1f;
        return 0f;
    }

    private static final class Dragon {
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY;
        float share, owed;
        boolean miss, killed;
        int ticks;
    }

    private static final Map<LivingEntity, Dragon> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private SrDragonSystem() {}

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
                || SrRushSystem.isBusy(player) || SrCompassSystem.isBusy(player) || SrAirSystem.isBusy(player) || !player.onGround() || CharacterSystem.of(player) != CharacterType.AKAZA
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Dragon c = new Dragon();
        c.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        c.origin = player.position();
        LivingEntity t = c.target = SrRushSystem.find(player, c.fwd, REACH);
        ACTIVE.put(player, c);
        if (t == null || !player.hasLineOfSight(t)) {
            c.target = null;
            c.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srS4MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.SR_S4_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srS4CooldownTicks));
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
        c.share = t.getMaxHealth() * cfg.srS4DamagePercent / 100f / total;
        AkazaM1.release(t);
        SrRushSystem.face(t, player);
        SrRushSystem.stun(t, LEN);
        NetworkManager.sendAction(player, CombatAction.SR_S4, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.SR_S4_VICTIM); // one clip to the moment it is up again
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Dragon c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        LivingEntity v = c.target;
        if (!a.isAlive() || a.isRemoved() || LimbSystem.isDowned(a)) {
            // stopped half way: the target comes to, or falls from where it is
            if (!c.miss && t < LAND && v.isAlive()) {
                if (t < UPPER) {
                    SrRushSystem.stun(v, 12);
                    CombatSystem.playAbilityReaction(v, CombatAction.STUN_HEAD_R);
                } else SrRushSystem.falling(v);
            }
            end(a, c);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (t >= (c.miss ? MISS_LEN : LEN)) {
            end(a, c);
            return;
        }
        if (c.killed && t == LAND + 1) CombatSystem.playAbilityReaction(v, CombatAction.SR_S4_DEAD);
        if (c.miss || !v.isAlive() || v.isRemoved() || t > LAND) return;
        SrRushSystem.face(v, a);
        double[] pl = plan(c.d0, t);
        // from where he really is when something stopped him
        double along = a.position().subtract(c.origin).dot(c.fwd);
        Vec3 to = c.origin.add(c.fwd.scale((pl[0] - along > 0.8 ? along : pl[0]) + pl[1]));
        if (t <= UPPER || t > UPPER + 12) follow(c, v, to, pl[2]);
        double y = c.baseY + pl[2];
        // a wall: it stays against it; a ceiling: under it
        if (SrRushSystem.free(v, to.x, y, to.z)) SrRushSystem.put(v, new Vec3(to.x, y, to.z));
        else SrRushSystem.put(v, SrRushSystem.free(v, v.getX(), y, v.getZ()) ? new Vec3(v.getX(), y, v.getZ()) : v.position());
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

    /** The ground it is walked over: up a step, down with the slope. */
    private static void follow(Dragon c, LivingEntity v, Vec3 to, double high) {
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

    private static void end(LivingEntity a, Dragon c) {
        ACTIVE.remove(a);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }
}
