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
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.228: Genos' third ability (C; the user's description). The key goes down: the right arm straight out, the hand opens, in the orange circle of its palm a ball of fire
 * gathers (whole at READY) and stays there as long as the key is held; he stands still and looks about freely. The key comes up (before READY: at READY): the shot. The ball
 * leaves the hand LEAVE ticks later for the point he is looking at, straight, SPEED blocks a tick, up to REACH; it bursts on whoever or whatever it meets. On a block it leaves
 * soot (drawn by the clients alone, no block is changed: client/fx/GenosShotFx). Struck while he holds it, he loses it (short cooldown).
 * Damage: genosS3DamagePercent of the target's life bar, half of it to those within SPLASH of the burst.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosShotSystem {
    /** Phases on the SrBarrageMsg: the key down, over, let go (the key itself: GojoShotSystem.RELEASE). */
    public static final int START = 63, END = 64, FIRE = 65;
    public static final int READY = 24, LEAVE = 2, AFTER = 24;
    public static final double SPEED = 2.4, REACH = 72;
    /** 0.246 (the user's wish): the key pressed in the air: his thrusters lift him to RISE blocks over the ground and hold him there, still, looking about freely; so long after the shot he comes down again. */
    public static final double RISE = 2;
    public static final int LOWER = 11;
    /** His balls are numbered from here on (the ShotMsg is Gojo's too: LEAVES, WALL, OUT as in GojoShotSystem). */
    public static final int IDS = 1_000_000;
    /** How near its way it catches you, how near the burst; how hard it throws: along the ground, up. */
    private static final double R = 0.4, SPLASH = 3.0, THROW = 1.15, LIFT = 0.45;

    private static final class Hold {
        int ticks, fired = -1;
        boolean let, air, flew;
        double top, vy;
    }

    private static final class Ball {
        int id;
        ServerLevel level;
        LivingEntity owner;
        Vec3 pos, dir;
        double gone;
    }

    private static final Map<LivingEntity, Hold> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();
    private static final List<Ball> BALLS = new ArrayList<>();
    private static int nextId;

    private GenosShotSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    private static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    // ================================================================== the key
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || GenosRushSystem.isBusy(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
                || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GENOS || !PlayerStateManager.canStartAbility(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        hold(player, !player.onGround());
    }

    private static void hold(LivingEntity a, boolean air) {
        Hold c = new Hold();
        c.air = air;
        if (air) {
            c.top = top(a);
            c.flew = GojoCounterSystem.aloft(a, true);
        }
        ACTIVE.put(a, c);
        NetworkManager.sendAction(a, CombatAction.GENOS_S3_CHARGE, -1);
        NetworkManager.sendSrBarrage(a, START, air ? 1 : 0, -1);
    }

    // ================================================================== held up there (the client asks too)
    /** How high his feet go: RISE over what is below him; already higher than that: no further; never into a roof. */
    public static double top(LivingEntity a) {
        double y = a.getY(), g = GenosFlySystem.ground(a, a.getX(), a.getZ(), y + 0.3);
        return Math.max(y, Math.min(Double.isNaN(g) ? y : g + RISE, GenosFlySystem.ceiling(a, RISE + 1) - 0.05));
    }

    /** How fast up or down in the next tick: vy = in this one, fired = ticks since the key came up (-1: not yet). */
    public static double climb(LivingEntity a, double vy, double top, int fired) {
        if (fired >= LOWER) return Math.max(-0.24, Math.min(vy, 0) - 0.045);
        return Mth.lerp(0.5, vy, Mth.clamp((top - a.getY()) * 0.34, -0.3, 0.42));
    }

    /** The key has come up. */
    public static void release(LivingEntity a) {
        Hold c = ACTIVE.get(a);
        if (c != null) c.let = true;
    }

    /** For the test run: 'a' (a mob) takes aim at 't'; release() lets go. */
    public static void act(LivingEntity a, LivingEntity t) {
        a.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, heart(t));
        a.setYBodyRot(a.getYRot());
        hold(a, !a.onGround());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (ACTIVE.isEmpty() || a.level().isClientSide) return;
        Hold c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        if (!a.isAlive() || a.isRemoved() || a.isPassenger() || LimbSystem.cannotFight(a) || CombatStates.get(a).type().isIncapacitated() || a instanceof ServerPlayer p && CharacterSystem.of(p) != CharacterType.GENOS) {
            end(a, c);
            return;
        }
        if (c.air) {
            a.fallDistance = 0;
            if (!(a instanceof ServerPlayer)) {
                c.vy = climb(a, c.vy, c.top, c.fired < 0 ? -1 : t - c.fired);
                a.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, c.vy, 0));
                a.setDeltaMovement(Vec3.ZERO);
            }
        } else a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (c.fired < 0) {
            if (t == READY && !c.let) NetworkManager.sendAction(a, CombatAction.GENOS_S3_HOLD, -1);
            if (!c.let || t < READY) return;
            c.fired = t;
            READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosS3CooldownTicks));
            NetworkManager.sendAction(a, CombatAction.GENOS_S3, -1);
            NetworkManager.sendSrBarrage(a, FIRE, cooldownLeft(a), -1);
            return;
        }
        if (t == c.fired + LEAVE) shoot(a);
        if (t >= c.fired + AFTER && (!c.air || a.onGround() || t >= c.fired + AFTER + 80)) end(a, c);
    }

    private static void end(LivingEntity a, Hold c) {
        ACTIVE.remove(a);
        if (c.flew) GojoCounterSystem.aloft(a, false);
        if (c.air) GenosBlazeSystem.soft(a);
        if (c.fired < 0) READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().genosS3MissCooldownTicks));
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Hold c = ACTIVE.remove(event.getEntity());
        if (c != null && c.flew) GojoCounterSystem.aloft(event.getEntity(), false);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        READY_AT.clear();
        BALLS.clear();
    }

    // ================================================================== the ball
    /** Off the palm, for what is under the cross of his view. */
    private static void shoot(LivingEntity a) {
        if (!(a.level() instanceof ServerLevel level)) return;
        Vec3 eye = a.getEyePosition(), look = a.getLookAngle(), side = Vec3.directionFromRotation(0, a.getYRot() + 90);
        Vec3 from = eye.add(0, -0.25, 0).add(look.scale(1.2)).add(side.scale(0.2));
        // a wall right in front of him: it starts on this side of it
        if (clip(level, eye, from, a).getType() != HitResult.Type.MISS) from = eye;
        BlockHitResult wall = clip(level, eye, eye.add(look.scale(REACH)), a);
        double far = wall.getType() == HitResult.Type.MISS ? REACH : wall.getLocation().distanceTo(eye);
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().expandTowards(look.scale(far)).inflate(1), v -> SrAirSystem.prey(v, a))) {
            var hit = v.getBoundingBox().inflate(0.2).clip(eye, eye.add(look.scale(far)));
            if (hit.isPresent()) far = Math.min(far, hit.get().distanceTo(eye));
        }
        Ball b = new Ball();
        b.id = IDS + nextId++;
        b.level = level;
        b.owner = a;
        b.pos = from;
        b.dir = eye.add(look.scale(Math.max(far, 1.6))).subtract(from).normalize();
        BALLS.add(b);
        NetworkManager.sendShot(a, b.id, GojoShotSystem.LEAVES, from, b.dir);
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
            GojoVoidSystem.struck(level, wall.getBlockPos(), end);
            NetworkManager.sendShot(b.owner, b.id, GojoShotSystem.WALL, end, Vec3.atLowerCornerOf(wall.getDirection().getNormal()));
            burst(level, b, end, null);
            return true;
        }
        b.pos = next;
        b.gone += step;
        if (b.gone < REACH - 1e-3) return false;
        NetworkManager.sendShot(b.owner, b.id, GojoShotSystem.OUT, next, b.dir);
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
        SrUltimateSystem.landing = 2; // (0.234: it may land long after the move is over)
        boolean hurt = v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * CombatConfig.get().genosS3DamagePercent / 100f * k);
        SrUltimateSystem.landing = -1;
        if (!hurt) return;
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
        CombatSystem.setVelocity(v, flat.scale(THROW * k * kb).add(0, LIFT * k * kb, 0));
    }
}
