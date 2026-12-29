package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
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

/**
 * 0.240: the third (C) of Genos' ultimate, after the user's "Video Project 34" (30 fps, tick = frame / 1.5) and with the user's own sound, whole, from tick 0:
 * he turns his left side to the target, the left arm straight out, its end becomes the mouth of a cannon (GUN), six blades spring out round it one after the other (OPEN),
 * light gathers (GATHER), the beam (FIRE) up to REACH blocks away, once more with all it has (AGAIN), thinner from THIN on, gone at OUT; the blades fold in again (FOLD).
 * He stands still and looks about freely; the beam follows his look, a little behind it. Blocks stop it, none is broken.
 * Damage: genosU3DamagePercent of the life bar for one who is in it from the beginning to the end, in PULSES, two of them (the first, the second surge) three times as strong.
 * A stun breaks it off.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosCannonSystem {
    /** Phases on the SrBarrageMsg. */
    public static final int START = 71, END = 72;
    public static final int TURN = 7, GUN = 9, OPEN = 12, GATHER = 17, FIRE = 21, AGAIN = 51, THIN = 86, OUT = 102, FOLD = 95, LEN = 117;
    public static final double REACH = 50;
    /** Every so many ticks it hurts, till LAST; the weight of all the blows together. */
    private static final int EVERY = 5, LAST = 96;
    private static final float WHOLE = whole();
    /** How near its middle it catches you: at his hand, at its end. */
    private static final double NEAR = 1.2, FAR = 3.0, GREAT = 1.7; // (GREAT: from the second surge on)
    private static final double PUSH = 0.42, THROW = 1.25, LIFT = 0.42;

    private static final class Run {
        int ticks;
        Vec3 dir;
        final Set<LivingEntity> held = new HashSet<>();
    }

    private static final Map<LivingEntity, Run> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();

    private GenosCannonSystem() {}

    private static float weight(int t) {
        return t < FIRE || t > LAST || (t - FIRE) % EVERY != 0 ? 0 : t == FIRE || t == AGAIN ? 3 : 1;
    }

    private static float whole() {
        float all = 0;
        for (int t = FIRE; t <= LAST; t++) all += weight(t);
        return all;
    }

    /** 0.241 (the user): never at the ground: straight on, to either side, up; whoever looks further down fires level (the same on both sides). */
    public static Vec3 look(LivingEntity a) {
        return Vec3.directionFromRotation(Math.min(0, a.getXRot()), a.getYRot());
    }

    /** One tick later: where the beam points, when he looks there (the same on both sides). */
    public static Vec3 follow(Vec3 dir, Vec3 look) {
        Vec3 d = dir.lerp(look, 0.45);
        return d.lengthSqr() < 1e-3 ? look : d.normalize();
    }

    /** Where it ends: the first block on its way. */
    public static BlockHitResult reach(Level level, LivingEntity a, Vec3 eye, Vec3 dir) {
        return level.clip(new ClipContext(eye, eye.add(dir.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
    }

    /** ... or the wall of a domain (kept = GojoVoidSystem's, or GojoVoidFx's). */
    public static Vec3 held(Vec3 eye, Vec3 end, java.util.function.UnaryOperator<Vec3> kept) {
        double far = end.distanceTo(eye);
        Vec3 dir = end.subtract(eye).normalize();
        for (double d = 0.5; d < far; d += 0.5) {
            Vec3 p = eye.add(dir.scale(d));
            if (kept.apply(p).distanceToSqr(p) > 1e-6) return eye.add(dir.scale(d - 0.5));
        }
        return end;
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
        c.dir = look(a);
        ACTIVE.put(a, c);
        READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosU3CooldownTicks));
        NetworkManager.sendAction(a, CombatAction.GENOS_U3, -1);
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
        c.dir = follow(c.dir, look(a));
        float w = weight(t);
        if (w > 0 && a.level() instanceof ServerLevel level) burn(level, a, c, w, t);
        if (t == LAST + 2) release(a, c);
        if (t >= LEN) end(a, c);
    }

    private static void end(LivingEntity a, Run c) {
        ACTIVE.remove(a);
        release(a, c);
        if (c.ticks < FIRE) READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosU3MissCooldownTicks));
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

    /** One blow of the beam: on everybody in it. */
    private static void burn(ServerLevel level, LivingEntity a, Run c, float weight, int t) {
        Vec3 eye = a.getEyePosition();
        BlockHitResult wall = reach(level, a, eye, c.dir);
        Vec3 end = held(eye, wall.getLocation(), p -> GojoVoidSystem.kept(level, eye, p, 0.3));
        if (wall.getType() != HitResult.Type.MISS || end != wall.getLocation()) GojoVoidSystem.struck(level, net.minecraft.core.BlockPos.containing(end), end);
        double far = end.distanceTo(eye);
        Set<LivingEntity> before = new HashSet<>(c.held);
        c.held.clear();
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(FAR * GREAT + 1), v -> SrAirSystem.prey(v, a))) {
            double along = Mth.clamp(heart(v).subtract(eye).dot(c.dir), 0, far);
            if (heart(v).subtract(eye).dot(c.dir) > far + 0.8) continue; // (it ends there, however wide it is)
            Vec3 p = eye.add(c.dir.scale(along)).add(0, -0.2, 0);
            double wide = Mth.lerp(along / REACH, NEAR, FAR) * (t >= AGAIN ? GREAT : 1);
            if (v.getBoundingBox().distanceToSqr(p) > wide * wide) continue;
            // (somebody just beyond the corner of a wall it goes past)
            if (level.clip(new ClipContext(eye.add(c.dir.scale(Math.max(0, along - 0.5))), heart(v), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a)).getType() != HitResult.Type.MISS) continue;
            strike(a, c, v, weight, t);
        }
        // whoever has got out of it falls
        for (LivingEntity v : before) if (!c.held.contains(v)) drop(v, c.dir, 0.4);
    }

    private static void strike(LivingEntity a, Run c, LivingEntity v, float weight, int t) {
        CombatState vs = CombatStates.get(v);
        long now = v.level().getGameTime();
        if (now < vs.invulnerableUntil) return;
        if (BlockSystem.blocks(v, vs, v.position().subtract(c.dir.scale(2)))) {
            CharacterSystem.fought(a, v);
            NetworkManager.sendHit(a, v, BlockSystem.absorb(v, vs, weight > 1 ? 2 : 1, now), heart(v));
            return;
        }
        v.invulnerableTime = 0;
        if (!v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * CombatConfig.get().genosU3DamagePercent / 100f * weight / WHOLE) || !v.isAlive()) return;
        c.held.add(v);
        if (vs.is(CombatStateType.KNOCKDOWN)) return;
        // held in it, driven back a little with every blow
        if (!vs.is(CombatStateType.HITSTUN) || t == AGAIN) CombatSystem.playAbilityReaction(v, CombatAction.STUN_BODY);
        vs.setType(CombatStateType.HITSTUN, EVERY + 4);
        vs.bufferedM1 = false;
        vs.blockHeld = false;
        vs.selfDirty = true;
        if (!(v instanceof ServerPlayer)) {
            float yaw = (float) (Mth.atan2(-c.dir.z, -c.dir.x) * Mth.RAD_TO_DEG) - 90f;
            v.setYRot(yaw);
            v.setYBodyRot(yaw);
            v.setYHeadRot(yaw);
        }
        Vec3 flat = flat(a, c.dir);
        CombatSystem.setVelocity(v, flat.scale(PUSH * (weight > 1 ? 1.6 : 1) * free(v)).add(0, 0.05, 0));
    }

    private static Vec3 flat(LivingEntity a, Vec3 dir) {
        Vec3 f = dir.multiply(1, 0, 1);
        return f.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, a.getYRot()) : f.normalize();
    }

    private static double free(LivingEntity v) {
        return 1.0 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
    }

    private static void release(LivingEntity a, Run c) {
        for (LivingEntity v : c.held) drop(v, flat(a, c.dir), c.ticks >= LAST ? 1 : 0.4);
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
