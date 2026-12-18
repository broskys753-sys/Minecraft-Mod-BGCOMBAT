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
 * 0.63: Seiran's ability 2 (key X) - the 0.59 barrage brought back as his second move (the user). Was ability 1: (asked by the user, anime style). The ticks are those of the clip sr_s1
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
public final class SrRushSystem {
    /** Phases on the SrBarrageMsg (the client tells the two moves apart by them). */
    public static final int START = 3, END = 4, MISS = 5;
    public static final int IMPACT = 12, RUSH0 = 18, RUSH1 = 80, LOAD0 = 82, KICK = 96, LEN = 112, MISS_LEN = 24;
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
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrBarrageSystem.isBusy(player)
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
            READY_AT.put(player, player.level().getGameTime() + cfg.srS2MissCooldownTicks);
            NetworkManager.sendAction(player, CombatAction.SR_S2_MISS, -1);
            NetworkManager.sendSrBarrage(player, MISS, cooldownLeft(player), -1);
            return;
        }
        LivingEntity t = b.target;
        READY_AT.put(player, player.level().getGameTime() + cfg.srS2CooldownTicks);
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
        float total = 3f + 31 * 0.4f + 4f; // 0.55: the hook, the barrage (odd ticks 19-79), the kick
        b.share = t.getMaxHealth() * cfg.srS2DamagePercent / 100f / total;
        if (!(t instanceof Player)) {
            b.hadGravity = !t.isNoGravity();
        }
        stun(t, LEN);
        NetworkManager.sendAction(player, CombatAction.SR_S2, -1);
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
        // held in front of him: pulled in, lifted half a block by the gut punch, hanging there to the kick
        if (t < KICK) face(v, a); // 0.54: always turned to him while held
        if (t < IMPACT) put(v, new Vec3(b.from.x, v.getY(), b.from.z));
        else if (t < KICK) {
            double u = Mth.clamp((t - IMPACT) / 4.0, 0, 1);
            Vec3 at = b.from.lerp(b.held, 1 - (1 - u) * (1 - u));
            put(v, at);
            // 0.56: stays on the ground (no setNoGravity)
        }
        if (t < KICK) stun(v, 6);
        // the blows
        if (t == IMPACT) {
            hit(a, v, 3f * b.share);
            CombatSystem.playAbilityReaction(v, CombatAction.SR_S1_HOOKED); // 0.55: the head snapped and the body bent to its left
        }
        if (t == RUSH0) CombatSystem.playAbilityReaction(v, CombatAction.SR_S1_HELD); // 0.55: rocked by the blows to the kick
        if (t > RUSH0 && t < RUSH1 && t % 2 == 1) {
            hit(a, v, 0.4f * b.share);
        }
        if (t == KICK) {
            if (!(v instanceof Player) && b.hadGravity) v.setNoGravity(false);
            hit(a, v, 4f * b.share);
            if (v.isAlive()) launch(a, v, b.fwd);
        }
        if (t >= LEN) end(a, b);
    }

    /** The kick: thrown away to his left, flying out of control, down where it lands. */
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
        // his left: the forward turned a quarter (right = (-fz, fx))
        Vec3 left = new Vec3(fwd.z, 0, -fwd.x).normalize();
        Vec3 dir = left.scale(0.85).add(fwd.scale(0.35)).normalize();
        CombatSystem.setVelocity(v, new Vec3(dir.x * cfg.srS2KickPush, cfg.srS2KickUp, dir.z * cfg.srS2KickPush));
        CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
    }

    private static void end(LivingEntity a, Barrage b) {
        ACTIVE.remove(a);
        if (b.target != null && !(b.target instanceof Player) && b.hadGravity && b.target.isNoGravity()) b.target.setNoGravity(false);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }
}
