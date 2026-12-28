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
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.126: Gojo's third ability (C), made anew after the user's picture. The key goes down: his right arm straight out, a red sphere a
 * little smaller than the palm fills on it (whole at READY) and stays there as long as the key is held; he stands still and
 * looks about freely. The key comes up (release; before READY: at READY): the shot. The sphere leaves the hand LEAVE ticks
 * later for the point he is looking at, SPEED blocks a tick, up to REACH; whoever it meets is thrown away, a wall bursts it.
 * While he holds it he can be struck out of it (short cooldown). The sphere is moved here, tick by tick; the clients draw it
 * from where it left (client/fx/GojoShotFx). Damage: gojoS3DamagePercent of the target's life bar, half of it to those next to it.
 *
 * 0.162 (the user's wish): two of them. All of the above, the holding too, is now the one of his ultimate: it shakes the view of
 * him and of those near him (GojoShotFx.QUAKE), hurts more (gojoU3DamagePercent), throws farther, bursts wider. Without the
 * ultimate the shot goes off by itself one second after the key (AUTO), whatever the key does, and the sphere is a fifth smaller.
 * Both bend a little on their way to whoever was near the line of the shot (lock, steer); only so many degrees in all, so
 * neither ever chases anybody; the one of the ultimate far more.
 *
 * 0.163 (the user's wish): the one of the ultimate begins with a short film (ticks: FRAME the camera is there and his hand goes up
 * before his chin, DARK all behind him is black, SPHERE a small one off his hand, DRAW the arm goes out, AIM it is there and so is the
 * camera, FULL the sphere has its size). Nothing touches him till SPARE ticks after it; from then on any blow before the shot ends it.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GojoShotSystem {
    /** Phases on the SrBarrageMsg: the key down, over, let go. */
    public static final int START = 41, END = 42, FIRE = 43;
    /** AbilityMsg.ability: the key of the third ability has come up. */
    public static final int RELEASE = 12;
    public static final int READY = 12, LEAVE = 2, AFTER = 24;
    /** 0.162: without the ultimate the sphere leaves the hand by itself this long after the key. */
    public static final int AUTO = 20;
    /** 0.163: the film of the one of the ultimate (the same U3_* in tools/efanim/anims_gojo.py). */
    public static final int FRAME = 7, DARK = 17, SPHERE = 18, DRAW = 29, AIM = 50, FULL = 52, SPARE = 20;
    /** Blocks a tick (140 a second), how far it goes. */
    public static final double SPEED = 7, REACH = 77;
    /** What the ShotMsg says besides "whoever it struck" (an entity id): it leaves, it bursts on a block, it dies out. */
    public static final int LEAVES = -1, WALL = -2, OUT = -3;
    /** 0.162: where it is now and which way it goes (only when it may bend); it leaves, the one of the ultimate. */
    public static final int BENDS = -4, LEAVES_ULT = -5;
    /** How many blows it all is. */
    static final int ALL_BLOWS = 1;
    /** How near its way it catches you, how near the burst. */
    private static final double R = 0.35, SPLASH = 2.4, SPLASH_ULT = 4.0;
    /** 0.162, degrees: how far off the line somebody may be to be the one it bends to, how much it turns in a block, in all. */
    private static final double[] BEND = {6, 1.5, 9}, BEND_ULT = {18, 6, 32};
    /** How hard it throws: along the ground, up. */
    private static final double[] THROW = {1.35, 0.55}, THROW_ULT = {2.5, 0.75};

    private static final class Hold {
        int ticks, fired = -1;
        boolean let;
        /** The one of the ultimate (as it was when the key went down). */
        final boolean ult;
        /** Where he stands, as long as nothing may move him. */
        Vec3 at;

        Hold(boolean ult, Vec3 at) {
            this.ult = ult;
            this.at = at;
        }
    }

    private static final class Ball {
        int id;
        ServerLevel level;
        LivingEntity owner;
        Vec3 pos, dir;
        double gone;
        boolean ult;
        /** Whoever it bends to (null = nobody, or no more), whether there was one, how much it has turned. */
        LivingEntity target;
        boolean bends;
        double turned;
    }

    private static final Map<LivingEntity, Hold> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns();
    private static final List<Ball> BALLS = new ArrayList<>();
    private static int nextId;

    private GojoShotSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** 0.163: in the film of the one of the ultimate and a second after it: nothing hurts or moves him. */
    public static boolean safe(LivingEntity e) {
        if (ACTIVE.isEmpty()) return false;
        Hold c = ACTIVE.get(e);
        return c != null && c.ult && c.ticks < FULL + SPARE;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPush(LivingKnockBackEvent event) {
        if (safe(event.getEntity())) event.setCanceled(true);
    }

    /** 0.163: hurt after that, the sphere still on his hand: it comes to nothing. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHurt(LivingDamageEvent event) {
        LivingEntity a = event.getEntity();
        if (ACTIVE.isEmpty() || a.level().isClientSide || event.getAmount() <= 0f) return;
        Hold c = ACTIVE.get(a);
        if (c == null || !c.ult || c.fired >= 0) return;
        end(a, c);
        CombatStates.get(a).selfDirty = true;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    /** 0.136: its cooldown begins now (it was the end of the second ability: GojoRedSystem). */
    static void cool(LivingEntity a) {
        READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().gojoS3CooldownTicks));
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    // ================================================================== the key
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GOJO
                || !PlayerStateManager.canStartAbility(s.type(), PlayerStateManager.asked(s.type(), s.stateTicks, s.attack), s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        hold(player, SrUltimateSystem.isActive(player));
    }

    private static void hold(LivingEntity a, boolean ult) {
        ACTIVE.put(a, new Hold(ult, a.position()));
        if (!ult) NetworkManager.sendAction(a, CombatAction.GOJO_S3_CHARGE, -1);
        NetworkManager.sendSrBarrage(a, START, ult ? 1 : 0, -1); // (the "cooldown" says which of the two)
    }

    /** The key has come up. */
    public static void release(LivingEntity a) {
        Hold c = ACTIVE.get(a);
        if (c != null) c.let = true;
    }

    /** For the test run: 'a' (a mob) takes aim at 't'; release() lets go (of the one of the ultimate). */
    public static void act(LivingEntity a, LivingEntity t, boolean ult) {
        Vec3 d = t.position().add(0, t.getBbHeight() * 0.6, 0).subtract(a.getEyePosition());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        a.setYRot(yaw);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
        a.setXRot((float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG));
        hold(a, ult);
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
        if (a instanceof ServerPlayer p && CharacterSystem.of(p) != CharacterType.GOJO) {
            end(a, c);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        // (a player's own client keeps him there)
        if (safe(a)) {
            if (a.position().distanceToSqr(c.at) > 9) c.at = a.position();
            else if (!(a instanceof ServerPlayer)) a.setPos(c.at.x, a.getY(), c.at.z);
        }
        if (c.fired < 0) {
            if (c.ult && t == FRAME) NetworkManager.sendAction(a, CombatAction.GOJO_U3_FACE, -1);
            if (c.ult && t == DRAW) NetworkManager.sendAction(a, CombatAction.GOJO_U3_DRAW, -1);
            if (t == (c.ult ? FULL : READY) && !(c.ult && c.let)) NetworkManager.sendAction(a, CombatAction.GOJO_S3_HOLD, -1);
            if (c.ult ? !c.let || t < FULL : t < AUTO - LEAVE) return;
            c.fired = t;
            READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(CombatConfig.get().gojoS3CooldownTicks));
            NetworkManager.sendAction(a, CombatAction.GOJO_S3, -1);
            NetworkManager.sendSrBarrage(a, FIRE, cooldownLeft(a), -1);
            return;
        }
        if (t == c.fired + LEAVE) shoot(a, c.ult);
        if (t >= c.fired + AFTER) end(a, c);
    }

    private static void end(LivingEntity a, Hold c) {
        ACTIVE.remove(a);
        if (c.fired < 0) READY_AT.put(a, a.level().getGameTime() + MoveRules.ticks(c.ult ? CombatConfig.get().gojoS3CooldownTicks : CombatConfig.get().gojoS3MissCooldownTicks));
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
    private static void shoot(LivingEntity a, boolean ult) {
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
        b.ult = ult;
        lock(level, b);
        BALLS.add(b);
        NetworkManager.sendShot(a, b.id, ult ? LEAVES_ULT : LEAVES, from, b.dir);
    }

    /** 0.162: who it will bend to: the one nearest to its line, in sight, if near enough to it. */
    private static void lock(ServerLevel level, Ball b) {
        double best = (b.ult ? BEND_ULT : BEND)[0];
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(b.pos, b.pos.add(b.dir.scale(REACH))).inflate(REACH * Math.sin(best * Mth.DEG_TO_RAD)), v -> SrAirSystem.prey(v, b.owner))) {
            Vec3 to = heart(v).subtract(b.pos);
            double off = angle(b.dir, to);
            if (off >= best || to.length() > REACH || clip(level, b.pos, heart(v), b.owner).getType() != HitResult.Type.MISS) continue;
            best = off;
            b.target = v;
        }
        b.bends = b.target != null;
    }

    private static double angle(Vec3 a, Vec3 b) {
        return Math.acos(Mth.clamp(a.normalize().dot(b.normalize()), -1, 1)) * Mth.RAD_TO_DEG;
    }

    /** One block further: turned a little to them; once past them, or turned enough, straight on for good. */
    private static void steer(Ball b) {
        LivingEntity v = b.target;
        if (v == null) return;
        double[] k = b.ult ? BEND_ULT : BEND;
        Vec3 to = heart(v).subtract(b.pos);
        double off = v.isAlive() && !v.isRemoved() && v.level() == b.level && to.lengthSqr() > 0.25 ? angle(b.dir, to) : 180;
        if (off > 80 || b.turned >= k[2]) {
            b.target = null;
            return;
        }
        double turn = Math.min(off, Math.min(k[1], k[2] - b.turned));
        Vec3 side = to.subtract(b.dir.scale(to.dot(b.dir)));
        if (turn < 1e-3 || side.lengthSqr() < 1e-8) return;
        b.turned += turn;
        b.dir = b.dir.scale(Math.cos(turn * Mth.DEG_TO_RAD)).add(side.normalize().scale(Math.sin(turn * Mth.DEG_TO_RAD))).normalize();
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
        if (!b.bends) return go(level, b, SPEED);
        for (int i = 0; i < SPEED; i++) {
            steer(b);
            if (go(level, b, 1)) return true;
        }
        NetworkManager.sendShot(b.owner, b.id, BENDS, b.pos, b.dir);
        return false;
    }

    private static boolean go(ServerLevel level, Ball b, double far) {
        double step = Math.min(far, REACH - b.gone);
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
        double wide = b.ult ? SPLASH_ULT : SPLASH;
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(wide + 1), v -> v != hit && SrAirSystem.prey(v, b.owner)))
            if (v.getBoundingBox().distanceToSqr(at) < wide * wide) strike(b, v, heart(v).subtract(at), 0.5f);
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
        if (!v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * (b.ult ? CombatConfig.get().gojoU3DamagePercent : CombatConfig.get().gojoS3DamagePercent) / 100f * k)) return;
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
        double[] far = b.ult ? THROW_ULT : THROW;
        CombatSystem.setVelocity(v, flat.scale(far[0] * k * kb).add(0, far[1] * k * kb, 0));
    }
}
