package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.UnaryOperator;

/**
 * 0.242: the fourth (G) of Genos' ultimate, after the user's "Video Project 37" (30 fps, tick = frame / 1.5) and with the user's own sound, whole, from tick 0:
 * the arms spread (ARMS), brought together before his breast (JOIN), where they become one block with a row of lights at each end (BLOCKS); ten blades spring out of it (BLADES), nozzles (NOZZLES),
 * two great discs of fire in its middle (LIGHTS); the ground breaks open (QUAKE: from here on he cannot turn any more); the fire (FIRE): a cone REACH blocks long and 2 * WIDE across at its end,
 * once more brighter (SURGE), torn to shreds (FADE), out (OUT). Always level. It runs along the ground, up steps and over low things; a wall higher than CLIMB blocks stops it, no block is broken.
 * Damage: genosU4DamagePercent of the life bar for one who is in it from the beginning to the end. A stun breaks it off.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosFurnaceSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 73, END = 74, AIMED = 75;
    public static final int ARMS = 17, JOIN = 27, BLOCKS = 38, BLADES = 40, NOZZLES = 46, ENDS = 62, LIGHTS = 74, QUAKE = 85, FIRE = 92, SURGE = 191, FADE = 197, OUT = 212, LEN = 226;
    /** How long the cone is, half as wide as it is at its end (the user: 70, about 40 across), and where it begins. */
    public static final double REACH = 70, WIDE = 42, MOUTH = 7.0;
    /** How high it climbs over what stands in its way. */
    private static final int CLIMB = 3;
    /** Every so many ticks it hurts, till LAST; the weight of all the blows together. */
    private static final int EVERY = 5, LAST = 202;
    private static final float WHOLE = whole();
    private static final double PUSH = 0.30, THROW = 1.35, LIFT = 0.46;

    private static final class Run {
        int ticks;
        /** Which way: settled at QUAKE. */
        float yaw;
        final Set<LivingEntity> held = new HashSet<>();
    }

    private static final Map<LivingEntity, Run> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private GenosFurnaceSystem() {}

    private static float weight(int t) {
        return t < FIRE || t > LAST || (t - FIRE) % EVERY != 0 ? 0 : t == FIRE ? 4 : t >= SURGE && t < SURGE + EVERY ? 3 : 1;
    }

    private static float whole() {
        float all = 0;
        for (int t = FIRE; t <= LAST; t++) all += weight(t);
        return all;
    }

    /** Half as wide as it is so far from him (the same on both sides, and in ge_cone.fsh). */
    public static double wide(double d) {
        d = Math.max(0, d); // (0.05: opens fast at first, then goes on straight; the same in ge_cone.fsh)
        return Math.sqrt(MOUTH * MOUTH + d * (0.05 * d + (WIDE * WIDE - MOUTH * MOUTH) / REACH - 0.05 * REACH));
    }

    /** Where it begins: the block before his breast. */
    public static Vec3 mouth(Vec3 feet, Vec3 dir) {
        return feet.add(dir.scale(0.45)).add(0, 1.2, 0);
    }

    /**
     * How far it gets from 'from' on its way to 'to' (blocks), the same on both sides: along the ground, over what is no higher than CLIMB; a wall stops it, and the wall of a domain
     * (kept = GojoVoidSystem's, or GojoVoidFx's).
     */
    public static double flow(Level level, LivingEntity a, Vec3 from, Vec3 to, UnaryOperator<Vec3> kept) {
        double far = to.distanceTo(from), went = 0;
        if (far < 0.1) return far;
        Vec3 way = to.subtract(from).scale(1 / far), at = from;
        for (int i = 0; i < 40 && went < far; i++) {
            // (aiming at where it was going all the while: having climbed over something it comes down again behind it)
            Vec3 goal = from.add(way.scale(far));
            if (goal.distanceTo(at) < 0.05) break;
            BlockHitResult hit = level.clip(new ClipContext(at, goal, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
            Vec3 end = hit.getLocation();
            for (double d = 1; kept != null && d < end.distanceTo(at); d++) {
                Vec3 p = at.add(goal.subtract(at).normalize().scale(d));
                if (kept.apply(p).distanceToSqr(p) > 1e-6) return Math.min(far, p.distanceTo(from) - 1);
            }
            went = Math.max(went, end.subtract(from).dot(way));
            if (hit.getType() == HitResult.Type.MISS) return far;
            // up over it: the first free place above the block it has met
            BlockPos on = hit.getBlockPos();
            int up = 1;
            while (up <= CLIMB && !level.getBlockState(on.above(up)).getCollisionShape(level, on.above(up)).isEmpty()) up++;
            if (up > CLIMB) return Math.min(far, went);
            Vec3 flat = way.multiply(1, 0, 1);
            if (flat.lengthSqr() < 1e-4) return Math.min(far, went);
            Vec3 next = new Vec3(end.x, on.getY() + up + 0.15, end.z).add(flat.normalize().scale(0.6));
            BlockPos in = BlockPos.containing(next);
            if (!level.getBlockState(in).getCollisionShape(level, in).isEmpty()) next = next.add(0, 1, 0);
            at = next;
            went = Math.max(went, at.subtract(from).dot(way));
            // (it is under the ground there: along it, then)
            if (to.y < at.y) {
                to = new Vec3(to.x, at.y, to.z);
                Vec3 on2 = to.subtract(from);
                if (on2.lengthSqr() > 1) way = on2.normalize();
            }
        }
        return Math.min(far, went);
    }

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    private static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || GenosRushSystem.isBusy(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player) || !SrUltimateSystem.isActive(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GENOS || !PlayerStateManager.canStartAbility(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        begin(player);
    }

    private static void begin(LivingEntity a) {
        Run c = new Run();
        c.yaw = a.getYRot();
        ACTIVE.put(a, c);
        READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosU4CooldownTicks));
        NetworkManager.sendAction(a, CombatAction.GENOS_U4, -1);
        NetworkManager.sendSrBarrage(a, START, cooldownLeft(a), -1);
    }

    /** For the test run: 'a' (a mob) fires at 't'. */
    public static void act(LivingEntity a, LivingEntity t) {
        a.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, heart(t));
        a.setYBodyRot(a.getYRot());
        begin(a);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (ACTIVE.isEmpty() || a.level().isClientSide) return;
        Run c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        if (!a.isAlive() || a.isRemoved() || a.isPassenger() || LimbSystem.cannotFight(a) || CombatStates.get(a).type().isIncapacitated() || a instanceof ServerPlayer p && CharacterSystem.of(p) != CharacterType.GENOS) {
            end(a, c);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (t <= QUAKE) c.yaw = a.getYRot();
        if (t == QUAKE) NetworkManager.sendSrBarrage(a, AIMED, 0, -1); // (everybody sees it go the same way)
        float w = weight(t);
        if (w > 0 && a.level() instanceof ServerLevel level) burn(level, a, c, w, t);
        if (t == LAST + 2) release(a, c);
        if (t >= LEN) end(a, c);
    }

    private static void end(LivingEntity a, Run c) {
        ACTIVE.remove(a);
        release(a, c);
        if (c.ticks < FIRE) READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosU4MissCooldownTicks));
        else MoveRules.over(READY_AT, a);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        READY_AT.clear();
    }

    private static Vec3 heart(LivingEntity v) {
        return v.position().add(0, v.getBbHeight() * 0.55, 0);
    }

    private static Vec3 dir(Run c) {
        return Vec3.directionFromRotation(0, c.yaw);
    }

    /** One blow of the fire: on everybody in it. */
    private static void burn(ServerLevel level, LivingEntity a, Run c, float weight, int t) {
        Vec3 dir = dir(c), from = mouth(a.position(), dir);
        // (it takes a moment to get there)
        double far = Math.min(REACH, (t - FIRE + 1) * 12.0);
        for (double d = 1; d < far; d += 1) {
            Vec3 p = from.add(dir.scale(d));
            if (GojoVoidSystem.kept(level, from, p, 0.3).distanceToSqr(p) > 1e-6) {
                GojoVoidSystem.struck(level, BlockPos.containing(p), p);
                break;
            }
        }
        Set<LivingEntity> before = new HashSet<>(c.held);
        c.held.clear();
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(dir.scale(far))).inflate(WIDE + 1), v -> SrAirSystem.prey(v, a) && !SrUltimateSystem.safe(v) && !GenosRushSystem.filmed(v))) {
            Vec3 to = heart(v).subtract(from);
            double along = to.dot(dir), wide = wide(along);
            if (along < -0.3 || along > far) continue;
            if (v.getBoundingBox().distanceToSqr(from.add(dir.scale(along))) > wide * wide) continue;
            Vec3 heart = heart(v);
            if (flow(level, a, from, heart, p -> GojoVoidSystem.kept(level, from, p, 0.3)) < heart.distanceTo(from) - 1.2) continue;
            strike(a, c, v, weight, t);
        }
        // whoever has got out of it falls
        for (LivingEntity v : before) if (!c.held.contains(v)) drop(v, dir, 0.4);
    }

    private static void strike(LivingEntity a, Run c, LivingEntity v, float weight, int t) {
        Vec3 dir = dir(c);
        CombatState vs = CombatStates.get(v);
        long now = v.level().getGameTime();
        if (now < vs.invulnerableUntil) return;
        if (BlockSystem.blocks(v, vs, v.position().subtract(dir.scale(2)))) {
            CharacterSystem.fought(a, v);
            NetworkManager.sendHit(a, v, BlockSystem.absorb(v, vs, weight > 1 ? 2 : 1, now), heart(v));
            return;
        }
        v.invulnerableTime = 0;
        if (!v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * CombatConfig.get().genosU4DamagePercent / 100f * weight / WHOLE) || !v.isAlive()) return;
        c.held.add(v);
        if (vs.is(CombatStateType.KNOCKDOWN)) return;
        // held in it, driven back a little with every blow
        if (!vs.is(CombatStateType.HITSTUN) || t >= SURGE && weight > 1) CombatSystem.playAbilityReaction(v, CombatAction.STUN_BODY);
        vs.setType(CombatStateType.HITSTUN, EVERY + 4);
        vs.bufferedM1 = false;
        vs.blockHeld = false;
        vs.selfDirty = true;
        if (!(v instanceof ServerPlayer)) {
            float yaw = (float) (Mth.atan2(-dir.z, -dir.x) * Mth.RAD_TO_DEG) - 90f;
            v.setYRot(yaw);
            v.setYBodyRot(yaw);
            v.setYHeadRot(yaw);
        }
        CombatSystem.setVelocity(v, dir.scale(v.position().subtract(a.position()).dot(dir) > REACH - 5 ? 0 : PUSH * (weight > 1 ? 1.6 : 1) * free(v)) // (not driven out at the far end)
                .add(0, 0.05, 0));
    }

    private static double free(LivingEntity v) {
        return 1.0 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
    }

    private static void release(LivingEntity a, Run c) {
        for (LivingEntity v : c.held) drop(v, dir(c), c.ticks >= LAST ? 1 : 0.4);
        c.held.clear();
    }

    /** Let go: off its feet. */
    private static void drop(LivingEntity v, Vec3 dir, double k) {
        if (!v.isAlive() || v.isRemoved() || !CombatStates.get(v).is(CombatStateType.HITSTUN)) return;
        SrRushSystem.falling(v);
        CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
        CombatSystem.setVelocity(v, dir.multiply(1, 0, 1).normalize().scale(THROW * k * free(v)).add(0, LIFT * (0.5 + 0.5 * k), 0));
    }
}
