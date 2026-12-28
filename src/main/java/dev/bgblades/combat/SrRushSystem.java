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
 * Akaza's ability 2 (key X) - 0.68: the move of the user's third reference video. The ticks are those of the clips sr_s2 /
 * sr_s2_victim (tools/efanim/anims_akaza_rush.py): a look (the close up, 0-10), the fist thrown out (THROW), the dash in,
 * a barrage longer than the video's (RUSH0-RUSH1, two blows every three ticks), wound right round, the last left (FIN) that
 * shoots the target flat through the air to 8 blocks away (LAND), the aura.
 * Where the two stand at every moment is measured on the video (DIST, HIGH, ADVANCE); the client moves them by the same
 * tables (client/fx/SrRushFx). Nothing in reach: a few blows into the air and a short cooldown. Damage: srS2DamagePercent of
 * the target's life bar for all of it; whoever it kills dies where it lands.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrRushSystem {
    /** Phases on the SrBarrageMsg (the client tells the two moves apart by them). */
    public static final int START = 3, END = 4, MISS = 5;
    public static final int THROW = 11, RUSH0 = 15, RUSH1 = 37, FIN = 45, LAND = 59, LEN = 72, MISS_LEN = 24;
    private static final double REACH = 3.6;
    /** The dash in: from where he stood to arm's length. */
    private static final float DASH0 = 11.8f, DASH1 = 14.6f;

    /** {tick, blocks}: from his centre to the target's, once he is in. */
    private static final float[][] DIST = {{0, 1.25f}, {RUSH0, 1.25f}, {18, 1.4f}, {22, 1.55f}, {RUSH1, 1.6f}, {40, 1.75f}, {42, 1.6f}, {43.5f, 1.3f}, {FIN, 1.1f},
            {46, 1.6f}, {47, 2.5f}, {50, 4.7f}, {54, 6.6f}, {LAND, 8f}};
    /** {tick, blocks}: how high the target is. */
    private static final float[][] HIGH = {{FIN, 0}, {47, 0.45f}, {50, 0.95f}, {54, 0.85f}, {57, 0.45f}, {LAND, 0}};
    /** {tick, blocks}: how far he has come forward (after the dash). */
    private static final float[][] ADVANCE = {{0, 0}, {RUSH0, 0}, {RUSH1, 0.5f}, {42, 0.5f}, {FIN, 1.05f}, {48, 1.2f}};

    private static double at(float[][] k, float t) {
        if (t <= k[0][0]) return k[0][1];
        for (int i = 1; i < k.length; i++)
            if (t <= k[i][0]) return Mth.lerp((t - k[i - 1][0]) / (k[i][0] - k[i - 1][0]), k[i - 1][1], k[i][1]);
        return k[k.length - 1][1];
    }

    /** At tick t, along the line between them from where he started (d0 = how far it was then): {how far he has come, how
     *  far the target is from him, how high it is}. */
    public static double[] plan(double d0, float t) {
        float u = Mth.clamp((t - DASH0) / (DASH1 - DASH0), 0f, 1f);
        double in = u * u * (3 - 2 * u), first = DIST[0][1];
        // too near to begin with: the target is edged back while he looks at it
        double far = d0 >= first ? d0 : Mth.lerp(Mth.clamp(t / 6f, 0f, 1f), d0, first);
        return new double[]{Math.max(0, d0 - first) * in + at(ADVANCE, t), t < DASH1 ? Mth.lerp(in, far, first) : at(DIST, t), at(HIGH, t)};
    }

    private static final class Barrage {
        int ticks;
        LivingEntity target;
        Vec3 fwd, origin;
        double d0, baseY;
        float share = 1f, owed;
        boolean miss;
    }

    private static final Map<LivingEntity, Barrage> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private SrRushSystem() {}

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
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrBarrageSystem.isBusy(player) || SrCompassSystem.isBusy(player) || SrDragonSystem.isBusy(player) || SrAirSystem.isBusy(player)
                || CharacterSystem.of(player) != CharacterType.AKAZA || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Barrage b = new Barrage();
        b.fwd = Vec3.directionFromRotation(0, player.getYRot()).multiply(1, 0, 1).normalize();
        b.target = find(player, b.fwd, REACH);
        ACTIVE.put(player, b);
        if (b.target == null) {
            b.miss = true;
            READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srS2MissCooldownTicks));
            NetworkManager.sendAction(player, CombatAction.SR_S2_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        LivingEntity t = b.target;
        READY_AT.put(player, player.level().getGameTime() + MoveRules.ticks(cfg.srS2CooldownTicks));
        Vec3 d = t.position().subtract(player.position()).multiply(1, 0, 1);
        if (d.lengthSqr() > 1e-3) b.fwd = d.normalize();
        float yaw = (float) (Math.atan2(-b.fwd.x, b.fwd.z) * 180 / Math.PI);
        player.setYRot(yaw);
        player.setYBodyRot(yaw);
        player.setYHeadRot(yaw);
        b.origin = player.position();
        b.d0 = d.length();
        b.baseY = t.getY();
        // the move's share of its life bar, spread over the blows
        float total = 0;
        for (int k = 0; k <= FIN; k++) total += weight(k);
        b.share = t.getMaxHealth() * cfg.srS2DamagePercent / 100f / total;
        AkazaM1.release(t);
        face(t, player);
        stun(t, LEN);
        NetworkManager.sendAction(player, CombatAction.SR_S2, -1);
        CombatSystem.playAbilityReaction(t, CombatAction.SR_S2_VICTIM); // one clip for the whole move, in step with his
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    /** How hard the blow of a tick is (0 = none). */
    private static float weight(int t) {
        return t == FIN ? 4f : t >= RUSH0 && t < RUSH1 && (t - RUSH0) % 3 < 2 ? 0.6f : 0f;
    }

    /** The nearest living thing in front of him within reach (a 70 degree cone each side). */
    static LivingEntity find(LivingEntity a, Vec3 fwd, double reach) {
        LivingEntity best = null;
        double bestD = 1e9;
        for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(a.blockPosition()).inflate(reach + 1),
                v -> v != a && v.isAlive() && !v.isSpectator() && !GenosRushSystem.filmed(v) && !GojoCounterSystem.filmed(v) && !GojoShotSystem.safe(v) && !GojoBlueSystem.safe(v) && !GojoPurpleSystem.safe(v))) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            double dist = d.length();
            if (dist > reach || Math.abs(v.getY() - a.getY()) > 2) continue;
            if (dist > 0.3 && d.normalize().dot(fwd) < Math.cos(Math.toRadians(70))) continue;
            if (dist < bestD) {
                bestD = dist;
                best = v;
            }
        }
        // 0.92: Gojo was waiting for just that: whoever would take hold of him takes hold of nobody
        return best != null && GojoCounterSystem.caught(best, a) ? null : best;
    }

    /** Turns e to look at the one punching it. */
    static void face(LivingEntity e, LivingEntity at) {
        Vec3 d = at.position().subtract(e.position());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setYBodyRot(yaw);
        e.yBodyRotO = yaw;
        e.setYHeadRot(yaw);
        e.yHeadRotO = yaw;
    }

    static void put(LivingEntity e, Vec3 at) {
        if (e instanceof ServerPlayer sp) sp.connection.teleport(at.x, at.y, at.z, sp.getYRot(), 0f);
        else {
            if (e instanceof Mob m) MobControl.hold(m);
            e.setPos(at.x, at.y, at.z);
        }
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = false;
        e.fallDistance = 0;
    }

    static void stun(LivingEntity v, int ticks) {
        CombatState vs = CombatStates.get(v);
        vs.setType(CombatStateType.HITSTUN, ticks);
        vs.selfDirty = true;
    }

    static void hit(LivingEntity a, LivingEntity v, float dmg) {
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
        if (t >= LEN) {
            end(a, b);
            return;
        }
        LivingEntity v = b.target;
        if (!v.isAlive() || v.isRemoved() || t > LAND) return; // nothing left to hit: he finishes into the air
        face(v, a);
        double[] pl = plan(b.d0, t);
        // from where he really is when something stopped him
        double along = a.position().subtract(b.origin).dot(b.fwd);
        Vec3 to = b.origin.add(b.fwd.scale((pl[0] - along > 0.8 ? along : pl[0]) + pl[1]));
        double y = t > FIN ? b.baseY + pl[2] : v.getY();
        if (t > FIN && !free(v, to.x, y, to.z) && free(v, to.x, y + 1, to.z)) {
            b.baseY += 1; // the ground rises: over it
            y += 1;
        }
        // a wall: it stays against it and comes down there
        if (free(v, to.x, y, to.z)) put(v, new Vec3(to.x, y, to.z));
        else put(v, free(v, v.getX(), y, v.getZ()) ? new Vec3(v.getX(), y, v.getZ()) : v.position());
        if (t < LAND - 3) stun(v, 6);
        else if (t == LAND - 3) falling(v);
        float w = weight(t);
        if (w > 0) {
            // nobody dies standing: what the blows may not take is kept for the moment it lands
            float dmg = w * b.share, can = Math.max(0f, v.getHealth() - 0.5f);
            if (dmg > can) {
                b.owed += dmg - can;
                dmg = can;
            }
            if (dmg > 0) hit(a, v, dmg);
        }
        if (t == LAND && b.owed > 0) hit(a, v, b.owed + 1f);
    }

    static boolean free(LivingEntity v, double x, double y, double z) {
        return v.level().noCollision(v, v.getBoundingBox().move(x - v.getX(), y - v.getY(), z - v.getZ()).deflate(1e-3));
    }

    /** About to land: down where it touches the ground (CombatSystem.tickReactions), then up again. */
    static void falling(LivingEntity v) {
        CombatConfig cfg = CombatConfig.get();
        CombatState ts = CombatStates.get(v);
        ts.setType(CombatStateType.KNOCKDOWN, cfg.blastKnockdownTicks);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        ts.fallOnLanding = true;
        ts.quietLanding = false;
        ts.fallTicks = cfg.blastKnockdownTicks;
        ts.selfDirty = true;
    }

    private static void end(LivingEntity a, Barrage b) {
        ACTIVE.remove(a);
        MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }
}
