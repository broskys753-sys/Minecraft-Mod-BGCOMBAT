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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.126: Null's third ability (C), made anew after the user's picture. The key goes down: his right arm straight out, a red sphere a
 * little smaller than the palm fills on it (whole at READY) and stays there as long as the key is held; he stands still and
 * looks about freely. The key comes up (release; before READY: at READY): the shot. The sphere leaves the hand LEAVE ticks
 * later for the point he is looking at, SPEED blocks a tick, up to REACH; whoever it meets is thrown away, a wall bursts it.
 * While he holds it he can be struck out of it (short cooldown). The sphere is moved here, tick by tick; the clients draw it
 * from where it left (client/fx/NullShotFx). Damage: nullS3DamagePercent of the target's life bar, half of it to those next to it.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class NullShotSystem {
    /** Phases on the SrBarrageMsg: the key down, over, let go. */
    public static final int START = 41, END = 42, FIRE = 43;
    /** AbilityMsg.ability: the key of the third ability has come up. */
    public static final int RELEASE = 12;
    public static final int READY = 12, LEAVE = 2, AFTER = 24;
    /** Blocks a tick (140 a second), how far it goes. */
    public static final double SPEED = 7, REACH = 77;
    /** What the ShotMsg says besides "whoever it struck" (an entity id): it leaves, it bursts on a block, it dies out. */
    public static final int LEAVES = -1, WALL = -2, OUT = -3;
    /** How many blows it all is. */
    static final int ALL_BLOWS = 1;
    /** How near its way it catches you, how near the burst. */
    private static final double R = 0.35, SPLASH = 2.4;

    private static final class Hold {
        int ticks, fired = -1;
        boolean let;
    }

    private static final class Ball {
        int id;
        ServerLevel level;
        LivingEntity owner;
        Vec3 pos, dir;
        double gone;
    }

    private static final Map<LivingEntity, Hold> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    private static final List<Ball> BALLS = new ArrayList<>();
    private static int nextId;

    private NullShotSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    /** 0.136: its cooldown begins now (it was the end of the second ability: NullRedSystem). */
    static void cool(LivingEntity a) {
        READY_AT.put(a, a.level().getGameTime() + CombatConfig.get().nullS3CooldownTicks);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    // ================================================================== the key
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.NULL
                || !PlayerStateManager.canStartAbility(s.type(), PlayerStateManager.asked(s.type(), s.stateTicks, s.attack), s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        hold(player);
    }

    private static void hold(LivingEntity a) {
        ACTIVE.put(a, new Hold());
        NetworkManager.sendAction(a, CombatAction.NULL_S3_CHARGE, -1);
        NetworkManager.sendSrBarrage(a, START, 0, -1);
    }

    /** The key has come up. */
    public static void release(LivingEntity a) {
        Hold c = ACTIVE.get(a);
        if (c != null) c.let = true;
    }

    /** For the test run: 'a' (a mob) takes aim at 't'; release() lets go. */
    public static void act(LivingEntity a, LivingEntity t) {
        Vec3 d = t.position().add(0, t.getBbHeight() * 0.6, 0).subtract(a.getEyePosition());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        a.setYRot(yaw);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
        a.setXRot((float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
        hold(a);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Hold c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        // (once it is on its way the arm may be struck down: the sphere is gone from it)
        if (!a.isAlive() || a.isRemoved() || a.isPassenger() || LimbSystem.cannotFight(a) || CombatStates.get(a).type().isIncapacitated()) {
            end(a, c);
            return;
        }
        if (a instanceof ServerPlayer p && CharacterSystem.of(p) != CharacterType.NULL) {
            end(a, c);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (c.fired < 0) {
            if (t == READY && !c.let) NetworkManager.sendAction(a, CombatAction.NULL_S3_HOLD, -1);
            if (!c.let || t < READY) return;
            c.fired = t;
            READY_AT.put(a, a.level().getGameTime() + CombatConfig.get().nullS3CooldownTicks);
            NetworkManager.sendAction(a, CombatAction.NULL_S3, -1);
            NetworkManager.sendSrBarrage(a, FIRE, cooldownLeft(a), -1);
            return;
        }
        if (t == c.fired + LEAVE) shoot(a);
        if (t >= c.fired + AFTER) end(a, c);
    }

    private static void end(LivingEntity a, Hold c) {
        ACTIVE.remove(a);
        if (c.fired < 0) READY_AT.put(a, a.level().getGameTime() + CombatConfig.get().nullS3MissCooldownTicks);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        READY_AT.clear();
        BALLS.clear();
    }

    // ================================================================== the sphere
    /** Off the hand, for what is under the cross of his view. */
    private static void shoot(LivingEntity a) {
        if (!(a.level() instanceof ServerLevel level)) return;
        Vec3 eye = a.getEyePosition(), look = a.getLookAngle(), side = Vec3.directionFromRotation(0, a.getYRot() + 90);
        Vec3 from = eye.add(0, -0.22, 0).add(look.scale(0.95)).add(side.scale(0.12));
        // a wall right in front of him: it starts on this side of it
        if (clip(level, eye, from, a).getType() != HitResult.Type.MISS) from = eye;
        BlockHitResult wall = clip(level, eye, eye.add(look.scale(REACH)), a);
        double far = wall.getType() == HitResult.Type.MISS ? REACH : wall.getLocation().distanceTo(eye);
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().expandTowards(look.scale(far)).inflate(1), v -> SrAirSystem.prey(v, a))) {
            var hit = v.getBoundingBox().inflate(0.2).clip(eye, eye.add(look.scale(far)));
            if (hit.isPresent()) far = Math.min(far, hit.get().distanceTo(eye));
        }
        Ball b = new Ball();
        b.id = ++nextId;
        b.level = level;
        b.owner = a;
        b.pos = from;
        b.dir = eye.add(look.scale(Math.max(far, 2.0))).subtract(from).normalize();
        BALLS.add(b);
        NetworkManager.sendShot(a, b.id, LEAVES, from, b.dir);
    }

    private static BlockHitResult clip(ServerLevel level, Vec3 a, Vec3 b, LivingEntity by) {
        return level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by));
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || BALLS.isEmpty() || !(event.level instanceof ServerLevel level)) return;
        for (Ball b : new ArrayList<>(BALLS)) if (b.level == level && fly(level, b)) BALLS.remove(b);
    }

    /** One tick of its way, all of it looked through; true = it is gone. */
    private static boolean fly(ServerLevel level, Ball b) {
        double step = Math.min(SPEED, REACH - b.gone);
        Vec3 next = b.pos.add(b.dir.scale(step));
        BlockHitResult wall = clip(level, b.pos, next, b.owner);
        boolean block = wall.getType() != HitResult.Type.MISS;
        Vec3 end = block ? wall.getLocation() : next;
        LivingEntity hit = null;
        double first = 1e9;
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(b.pos, end).inflate(R + 0.5), v -> SrAirSystem.prey(v, b.owner))) {
            AABB box = v.getBoundingBox().inflate(R);
            double d = box.contains(b.pos) ? 0 : box.clip(b.pos, end).map(p -> p.distanceTo(b.pos)).orElse(1e9);
            if (d < first) {
                first = d;
                hit = v;
            }
        }
        if (hit != null) {
            Vec3 at = b.pos.add(b.dir.scale(first)).lerp(heart(hit), 0.4);
            NetworkManager.sendShot(b.owner, b.id, hit.getId(), at, b.dir);
            burst(level, b, at, hit);
            return true;
        }
        if (block) {
            NullVoidSystem.struck(level, wall.getBlockPos(), end);
            NetworkManager.sendShot(b.owner, b.id, WALL, end, Vec3.atLowerCornerOf(wall.getDirection().getNormal()));
            burst(level, b, end, null);
            return true;
        }
        b.pos = next;
        b.gone += step;
        if (b.gone < REACH - 1e-3) return false;
        NetworkManager.sendShot(b.owner, b.id, OUT, next, b.dir);
        return true;
    }

    private static Vec3 heart(LivingEntity v) {
        return v.position().add(0, v.getBbHeight() * 0.55, 0);
    }

    private static void burst(ServerLevel level, Ball b, Vec3 at, LivingEntity hit) {
        if (hit != null) strike(b, hit, b.dir, 1f);
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(SPLASH + 1), v -> v != hit && SrAirSystem.prey(v, b.owner)))
            if (v.getBoundingBox().distanceToSqr(at) < SPLASH * SPLASH) strike(b, v, heart(v).subtract(at), 0.5f);
    }

    /** Struck: hurt and off their feet, 'way' = the way they go; k = 1 the one it met, less = somebody by the burst. */
    private static void strike(Ball b, LivingEntity v, Vec3 way, float k) {
        LivingEntity a = b.owner;
        CombatState vs = CombatStates.get(v);
        long now = v.level().getGameTime();
        if (now < vs.invulnerableUntil) return;
        if (BlockSystem.blocks(v, vs, v.position().subtract(b.dir.scale(2)))) {
            CharacterSystem.fought(a, v);
            NetworkManager.sendHit(a, v, BlockSystem.absorb(v, vs, 2, now), heart(v));
            return;
        }
        v.invulnerableTime = 0;
        if (!v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * CombatConfig.get().nullS3DamagePercent / 100f * k)) return;
        Vec3 flat = way.multiply(1, 0, 1);
        flat = flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, a.getYRot()) : flat.normalize();
        double kb = 1.0 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        if (v.isAlive() && !vs.is(CombatStateType.KNOCKDOWN)) {
            // (it faces what threw it)
            if (!(v instanceof ServerPlayer)) {
                float yaw = (float) (Mth.atan2(-flat.z, -flat.x) * Mth.RAD_TO_DEG) - 90f;
                v.setYRot(yaw);
                v.setYBodyRot(yaw);
                v.setYHeadRot(yaw);
            }
            SrRushSystem.falling(v);
            CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
        }
        CombatSystem.setVelocity(v, flat.scale(1.35 * k * kb).add(0, 0.55 * k * kb, 0));
    }
}
