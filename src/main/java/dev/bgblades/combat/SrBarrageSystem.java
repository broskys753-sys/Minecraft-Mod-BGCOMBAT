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
 * Seiran's ability 1 (key Z) - the barrage (asked by the user, anime style). The ticks are those of the clip sr_s1
 * (tools/efanim/anims_seiran.py B_*):
 * <ul>
 * <li>a right punch into the gut, in slow motion (IMPACT): the target is lifted half a block and hangs there, stunned,
 * to the kick;</li>
 * <li>a barrage of fast punches into the chest, one every 2 ticks (RUSH0-RUSH1);</li>
 * <li>the left kick loaded in slow motion, then it throws the target away to his left, knocked down (KICK).</li>
 * </ul>
 * Nothing in reach: the gut punch into the air (sr_s1_miss) and a short cooldown. Damage: srS1DamagePercent of the
 * target's life bar for all of it.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrBarrageSystem {
    public static final int START = 0, END = 1, MISS = 2;
    /** 0.62 (the user's new combo): right punch P1, left punch P2, spinning kick in the air (JUMP-SPIN-LAND), the final
     * right swung out from the chest (KICK = the finish, it throws the target away). Each blow a STEP forward for him
     * and for the target. Old names kept for the client: IMPACT = P1, RUSH0/RUSH1 = from P1 to the finish. */
    public static final int P1 = 14, P2 = 29, JUMP = 38, SPIN = 47, LAND = 56, FIN = 70; // 0.64: slower
    public static final int IMPACT = P1, RUSH0 = P1, RUSH1 = FIN, LOAD0 = FIN - 8, KICK = FIN, LEN = 92, MISS_LEN = 24;
    /** How far each blow carries them both forward (blocks), over the 3 ticks up to it. */
    private static final double STEP = 0.75;
    /** How far the gut punch reaches (blocks), and where the target is put in front of him. */
    private static final double REACH = 3.6, HOLD_AT = 1.6, LIFT = 0.0; // 0.56: no longer lifted - held on the ground in front of him

    private static final class Barrage {
        int ticks;
        LivingEntity target;
        Vec3 fwd, from, held;
        float share = 1f;
        boolean miss;
        boolean hadGravity = true;
    }

    private static final Map<LivingEntity, Barrage> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private SrBarrageSystem() {}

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
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrRushSystem.isBusy(player)
                || CharacterSystem.of(player) != CharacterType.SEIRAN || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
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
            READY_AT.put(player, player.level().getGameTime() + cfg.srS1MissCooldownTicks);
            NetworkManager.sendAction(player, CombatAction.SR_S1_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        LivingEntity t = b.target;
        READY_AT.put(player, player.level().getGameTime() + cfg.srS1CooldownTicks);
        Vec3 d = t.position().subtract(player.position()).multiply(1, 0, 1);
        if (d.lengthSqr() > 1e-3) b.fwd = d.normalize();
        float yaw = (float) (Math.atan2(-b.fwd.x, b.fwd.z) * 180 / Math.PI);
        player.setYRot(yaw);
        player.setYBodyRot(yaw);
        player.setYHeadRot(yaw);
        // pulled in to just in front of his fist
        b.from = player.position().add(b.fwd.scale(HOLD_AT));
        b.from = new Vec3(b.from.x, t.getY(), b.from.z);
        b.held = b.from.add(0, LIFT, 0);
        // the damage: the move's share of its life bar, spread over the blows in the clip's proportions
        float total = 2f + 2f + 3f + 4f; // 0.62: right, left, the spinning kick, the finish
        b.share = t.getMaxHealth() * cfg.srS1DamagePercent / 100f / total;
        if (!(t instanceof Player)) {
            b.hadGravity = !t.isNoGravity();
        }
        stun(t, LEN);
        NetworkManager.sendAction(player, CombatAction.SR_S1, -1);
        NetworkManager.sendSrBarrage(player, START, cooldownLeft(player), t.getId());
    }

    /** The nearest living thing in front of him within reach (a 70 degree cone each side). */
    private static LivingEntity find(LivingEntity a, Vec3 fwd) {
        LivingEntity best = null;
        double bestD = 1e9;
        for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(a.blockPosition()).inflate(REACH + 1),
                v -> v != a && v.isAlive() && !v.isSpectator())) {
            Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
            double dist = d.length();
            if (dist > REACH || Math.abs(v.getY() - a.getY()) > 2) continue;
            if (dist > 0.3 && d.normalize().dot(fwd) < Math.cos(Math.toRadians(70))) continue;
            if (dist < bestD) {
                bestD = dist;
                best = v;
            }
        }
        return best;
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
        if (v == null || !v.isAlive()) {
            if (t >= LEN || t > KICK) end(a, b);
            else if (t < KICK && (v == null || !v.isAlive())) {
                // nothing left to hit: the kick still comes, into the air
                if (t < LOAD0) b.ticks = LOAD0;
            }
            return;
        }
        // 0.62: held in front of him, turned to him; carried forward a step with every blow, and he steps after it
        if (t < KICK) face(v, a);
        for (int hit : new int[]{P1, P2, SPIN, FIN}) {
            if (t > hit - 4 && t <= hit) {
                Vec3 d = b.fwd.scale(STEP / 4);
                b.from = b.from.add(d);
                Vec3 ap = a.position().add(d);
                if (a instanceof ServerPlayer sp) sp.connection.teleport(ap.x, ap.y, ap.z, sp.getYRot(), sp.getXRot());
                else a.setPos(ap.x, ap.y, ap.z);
            }
        }
        if (t < KICK) {
            put(v, new Vec3(b.from.x, v.getY(), b.from.z));
            stun(v, 6);
        }
        if (t == P1) {
            hit(a, v, 2f * b.share);
            CombatSystem.playAbilityReaction(v, CombatAction.SR_S1_HOOKED);
        }
        if (t == P1 + 3) CombatSystem.playAbilityReaction(v, CombatAction.SR_S1_HELD);
        if (t == P2) {
            hit(a, v, 2f * b.share);
            CombatSystem.playAbilityReaction(v, CombatAction.SR_S1_HOOKED_L); // 0.63: the first hook mirrored
        }
        if (t == P2 + 3) CombatSystem.playAbilityReaction(v, CombatAction.SR_S1_HELD);
        if (t == SPIN) {
            hit(a, v, 3f * b.share);
            CombatSystem.playAbilityReaction(v, CombatAction.STUN_HEAD_R);
        }
        if (t == KICK) {
            if (!(v instanceof Player) && b.hadGravity) v.setNoGravity(false);
            hit(a, v, 4f * b.share);
            if (v.isAlive()) launch(a, v, b.fwd);
        }
        if (t >= LEN) end(a, b);
    }

    /** The finish: thrown far away in front of him, flying out of control, down where it lands. */
    private static void launch(LivingEntity a, LivingEntity v, Vec3 fwd) {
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
        // straight away in front of him
        Vec3 dir = new Vec3(fwd.x, 0, fwd.z).normalize();
        CombatSystem.setVelocity(v, new Vec3(dir.x * cfg.srS1KickPush, cfg.srS1KickUp, dir.z * cfg.srS1KickPush));
        CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
    }

    private static void end(LivingEntity a, Barrage b) {
        ACTIVE.remove(a);
        if (b.target != null && !(b.target instanceof Player) && b.hadGravity && b.target.isNoGravity()) b.target.setNoGravity(false);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }
}
