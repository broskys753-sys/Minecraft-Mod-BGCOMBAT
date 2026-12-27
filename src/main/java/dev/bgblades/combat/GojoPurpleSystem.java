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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 0.190: the last ability of Gojo's ultimate, the purple sphere (the user's "Purple.mp4"). His hands joined, a blue sphere is there to his
 * left and a red one to his right; they run together before him (MOVE...MEET) and become the purple one, which grows till FULL and stays
 * before his eyes wherever he looks. HOLD ticks later, or with the key again (AGAIN), it leaves: straight on, over the ground, through
 * everything. Whoever it meets is hurt and thrown out of its way, once; who would not live through it is left with only the legs, which
 * stand till it is past them and then fall over backwards. After FAR blocks it shrinks, and hurts less with every block, till GONE.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GojoPurpleSystem {
    /** Phases of SrBarrageMsg: it begins; it leaves; over; LEGS (of the one struck): 0 they stand there, 1 they fall, 2 nothing of it any more. */
    public static final int START = 50, FIRE = 51, END = 52, LEGS = 53;
    /** AbilityMsg: the key again. */
    public static final int AGAIN = 16;
    /** The two are there, they set off, they touch, the purple one has all its size, how long he may hold it, what follows. MOVE, MEET, FULL, AFTER as in anims_gojo.py (PURPLE_*). */
    public static final int THERE = 3, MOVE = 3, MEET = 19, FULL = 39, HOLD = 20, AFTER = 18;
    /** The two: how far before him, how far to either side, how big; the purple one: how far before his eyes, how big. */
    public static final double NEAR = 2, SIDE = 3, SMALL = 1.1, AHEAD = 6.2, GREAT = 3.6;
    /** Blocks a tick; so far it goes as it is; so many more till nothing of it is left. */
    public static final double SPEED = 1.5, FAR = 65, FADE = 16, GONE = FAR + FADE;
    /** The legs: on the ground, dead (LEGS_DOWN in anims_gojo.py). */
    public static final int DOWN = 34, DEAD = DOWN + 20;
    /** ShotMsg: it leaves, it is gone. */
    public static final int LEAVES = -8, OUT = -9;
    /** How high over the ground the middle of it stays: the two, the purple one. */
    private static final double OVER_SMALL = 1.15, OVER = 2.9;

    private static final class Move {
        int ticks, fired = -1;
        boolean again;
        Vec3 at, off;
    }

    private static final class Ball {
        int id;
        ServerLevel level;
        LivingEntity owner;
        Vec3 pos, dir;
        double gone;
        final Set<LivingEntity> met = new HashSet<>();
        boolean over;
    }

    /** What is left of somebody. */
    private static final class Rest {
        LivingEntity v, by;
        Ball ball;
        int falls = -1;
        boolean dead;
    }

    private static final Map<LivingEntity, Move> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    private static final List<Ball> BALLS = new ArrayList<>();
    private static final List<Rest> RESTS = new ArrayList<>();
    private static int nextId;
    /** The sphere that is striking just now; whoever it would have killed; the last blow at what is left of somebody. */
    private static Ball striking;
    private static boolean lethal, killing;

    private GojoPurpleSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** Till the sphere is whole nothing hurts or moves him; and nothing touches the legs somebody is reduced to. */
    public static boolean safe(LivingEntity e) {
        if (killing) return false;
        if (rests(e)) return true;
        Move c = ACTIVE.isEmpty() ? null : ACTIVE.get(e);
        return c != null && c.ticks < FULL;
    }

    /** Only the legs are left of them. */
    public static boolean rests(LivingEntity e) {
        for (Rest r : RESTS) if (r.v == e) return true;
        return false;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPush(LivingKnockBackEvent event) {
        if (safe(event.getEntity())) event.setCanceled(true);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    // ================================================================== where it is (the server and every client)
    /** 0 as the two touch, 1 when it has all its size: at once, slower at the end. */
    public static double grown(double t) {
        double u = 1 - Mth.clamp((t - MEET) / (FULL - MEET), 0, 1);
        return 1 - u * u;
    }

    /** How much of their way the two have come: slowly at first, faster and faster the nearer they are (0.193); his arms keep the same pace (0.194; _Paced in anims_gojo.py). */
    public static double nearing(double t) {
        double u = Mth.clamp((t - MOVE) / (MEET - MOVE), 0, 1);
        return u * (0.15 + 0.85 * u * u);
    }

    /** How far before his eyes the middle of it all is. */
    public static double ahead(double t) {
        return t < MEET ? NEAR : AHEAD; // (the purple one is where it belongs from its first moment: 0.191, the user's wish)
    }

    public static double radius(double t) {
        return Mth.lerp(grown(t), SMALL * 1.26, GREAT);
    }

    /** From his eyes to where the middle of it belongs: where he looks, but not into the ground. */
    public static Vec3 want(Entity a, Vec3 look, double t) {
        double far = ahead(t), over = t < MEET ? OVER_SMALL : OVER;
        Vec3 eye = a.getEyePosition(), off = look.normalize().scale(far), flat = Vec3.directionFromRotation(0, a.getYRot());
        double y = Math.max(off.y, -far * 0.8), low = ground(a.level(), a, eye.add(level(y, off, flat, far)), eye.y + 0.5) + over - eye.y;
        return level(Mth.clamp(Math.max(y, low), -far, far * 0.98), off, flat, far);
    }

    private static Vec3 level(double y, Vec3 off, Vec3 flat, double far) {
        Vec3 on = off.multiply(1, 0, 1);
        on = on.lengthSqr() < 1e-4 ? flat : on.normalize();
        return on.scale(Math.sqrt(Math.max(0, far * far - y * y))).add(0, y, 0);
    }

    /** The ground under p, looked for from 'top' down; very low = none. */
    private static double ground(Level level, Entity a, Vec3 p, double top) {
        Vec3 from = new Vec3(p.x, Math.max(p.y, top), p.z);
        BlockPos b = BlockPos.containing(from);
        if (!level.getBlockState(b).getCollisionShape(level, b).isEmpty()) return -1e6;
        var hit = level.clip(new ClipContext(from, from.add(0, -9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        return hit.getType() == HitResult.Type.MISS ? -1e6 : hit.getLocation().y;
    }

    /** A tick later: it swings after his eyes, always as far off as it should be. */
    public static Vec3 follow(Vec3 off, Vec3 want, int t) {
        if (t == MEET) return want;
        Vec3 n = off.normalize().lerp(want.normalize(), 0.45);
        return n.lengthSqr() < 0.05 ? want : n.normalize().scale(want.length());
    }

    /** A tick of its way: straight on through everything, but over the ground, up and down with it. */
    public static Vec3 step(Level level, Entity a, Vec3 pos, Vec3 dir, double gone) {
        Vec3 p = pos.add(dir.scale(SPEED));
        double floor = ground(level, a, p, p.y), low = floor + Mth.lerp(size(gone), 1.0, OVER);
        if (p.y < low) return p.add(0, Math.min(low - p.y, 0.9), 0);
        // (what is left of it sinks with its size, if it was running along the ground: or it would pass over the heads)
        return gone > FAR && p.y < floor + OVER + 0.4 ? p.add(0, Math.max(low - p.y, -0.5), 0) : p;
    }

    /** What is left of its size after so many blocks: less and less from FAR on. */
    public static double size(double gone) {
        double u = Mth.clamp((gone - FAR) / FADE, 0, 1);
        return 1 - Math.pow(u, 1.35);
    }

    /** What it takes (% of a life bar) after so many blocks: from FAR on less with every whole block. */
    private static float percent(double gone) {
        return CombatConfig.get().gojoU4DamagePercent * (float) (1 - Math.floor(Mth.clamp(gone - FAR, 0, FADE)) / FADE);
    }

    // ================================================================== the key
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player) || !SrUltimateSystem.isActive(player)
                || !player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GOJO
                || !PlayerStateManager.canStartAbility(s.type(), PlayerStateManager.asked(s.type(), s.stateTicks, s.attack), s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        act(player);
    }

    /** (Also for the test run: a mob does it.) */
    public static void act(LivingEntity a) {
        Move c = new Move();
        c.at = a.position();
        c.off = want(a, a.getLookAngle(), 0);
        ACTIVE.put(a, c);
        NetworkManager.sendAction(a, CombatAction.GOJO_U4, -1);
        NetworkManager.sendSrBarrage(a, START, 0, -1);
    }

    /** The key again: off with it (as soon as it is whole). */
    public static void again(LivingEntity a) {
        Move c = ACTIVE.get(a);
        if (c != null && c.ticks > MEET) c.again = true;
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (ACTIVE.isEmpty() || a.level().isClientSide) return;
        Move c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks;
        if (!a.isAlive() || a.isRemoved() || a.isPassenger() || LimbSystem.cannotFight(a) || CombatStates.get(a).type().isIncapacitated()
                || a instanceof ServerPlayer p && CharacterSystem.of(p) != CharacterType.GOJO) {
            end(a, c);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (a.position().distanceToSqr(c.at) > 9) c.at = a.position();
        else if (!(a instanceof ServerPlayer)) a.setPos(c.at.x, a.getY(), c.at.z);
        if (c.fired >= 0) {
            if (t >= c.fired + AFTER) end(a, c);
            return;
        }
        c.off = follow(c.off, want(a, a.getLookAngle(), t), t);
        if (t == FULL + 10) NetworkManager.sendAction(a, CombatAction.GOJO_U4_HOLD, -1);
        if (t >= FULL + HOLD || c.again && t >= FULL + 1) fire(a, c);
    }

    private static void fire(LivingEntity a, Move c) {
        c.fired = c.ticks;
        READY_AT.put(a, a.level().getGameTime() + CombatConfig.get().gojoU4CooldownTicks);
        NetworkManager.sendAction(a, CombatAction.GOJO_U4_END, -1);
        NetworkManager.sendSrBarrage(a, FIRE, cooldownLeft(a), -1);
        if (!(a.level() instanceof ServerLevel level)) return;
        Ball b = new Ball();
        b.id = ++nextId;
        b.level = level;
        b.owner = a;
        b.pos = a.getEyePosition().add(c.off);
        // where he looks; not into the ground it is already on
        Vec3 look = a.getLookAngle(), flat = Vec3.directionFromRotation(0, a.getYRot());
        b.dir = look.y < 0 && c.off.y > look.y * AHEAD + 0.05 ? flat : look;
        BALLS.add(b);
        NetworkManager.sendShot(a, b.id, LEAVES, b.pos, b.dir);
        strike(b, b.pos, b.pos);
    }

    private static void end(LivingEntity a, Move c) {
        ACTIVE.remove(a);
        if (c.fired < 0) READY_AT.put(a, a.level().getGameTime() + CombatConfig.get().gojoU4CooldownTicks);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    // ================================================================== on its way
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || BALLS.isEmpty() && RESTS.isEmpty()) return;
        for (Ball b : new ArrayList<>(BALLS)) if (b.level == level && fly(b)) {
            b.over = true;
            BALLS.remove(b);
            NetworkManager.sendShot(b.owner, b.id, OUT, b.pos, b.dir);
        }
        for (Rest r : new ArrayList<>(RESTS)) if (r.v.level() == level && fall(r)) RESTS.remove(r);
    }

    private static boolean fly(Ball b) {
        Vec3 from = b.pos;
        b.pos = step(b.level, b.owner, from, b.dir, b.gone);
        b.gone += SPEED;
        if (b.gone >= GONE) return true;
        // the wall of a domain stops it, from either side
        double front = GREAT * size(b.gone) * 0.7;
        Vec3 wall = GojoVoidSystem.wall(b.level, from.add(b.dir.scale(front)), b.pos.add(b.dir.scale(front)));
        strike(b, from, b.pos);
        if (wall == null) return false;
        GojoVoidSystem.struck(b.level, BlockPos.containing(wall), wall);
        return true;
    }

    private static boolean takes(Ball b, LivingEntity v) {
        return !b.met.contains(v) && SrAirSystem.prey(v, b.owner) && GojoVoidSystem.holds(b.owner) == GojoVoidSystem.holds(v) && !SrUltimateSystem.safe(v)
                && !GojoCounterSystem.filmed(v) && !GojoPullSystem.filmed(v) && !GojoComboSystem.filmed(v);
    }

    /** Whoever it has run over between the two points. */
    private static void strike(Ball b, Vec3 from, Vec3 to) {
        double r = GREAT * size(b.gone) * 0.96;
        for (LivingEntity v : b.level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(r + 0.5), v -> takes(b, v))) {
            AABB box = v.getBoundingBox();
            double best = 1e9;
            for (int i = 0; i <= 4; i++) {
                Vec3 p = from.lerp(to, i / 4.0);
                best = Math.min(best, p.distanceTo(new Vec3(Mth.clamp(p.x, box.minX, box.maxX), Mth.clamp(p.y, box.minY, box.maxY), Mth.clamp(p.z, box.minZ, box.maxZ))));
            }
            if (best > r) continue;
            b.met.add(v); // (never twice)
            meet(b, v);
        }
    }

    private static void meet(Ball b, LivingEntity v) {
        float percent = percent(b.gone);
        if (percent <= 0) return;
        striking = b;
        lethal = false;
        boolean hurt;
        try {
            v.invulnerableTime = 0;
            hurt = v.hurt(ModDamageTypes.punch(b.owner), v.getMaxHealth() * percent / 100f);
        } finally {
            striking = null;
        }
        if (lethal) {
            reduce(b, v);
            return;
        }
        if (!hurt || !v.isAlive()) return;
        // out of its way, to the side they are on, faster than it comes on
        Vec3 way = b.dir.multiply(1, 0, 1), off = v.position().subtract(b.pos).multiply(1, 0, 1);
        way = way.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, b.owner.getYRot()) : way.normalize();
        Vec3 side = new Vec3(-way.z, 0, way.x);
        double on = off.dot(side);
        side = side.scale(Math.abs(on) < 0.15 ? (v.getId() & 1) * 2 - 1 : Math.signum(on));
        double hold = 1.0 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        if (!(v instanceof ServerPlayer)) SrRushSystem.face(v, b.owner);
        SrRushSystem.falling(v);
        CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
        CombatSystem.setVelocity(v, side.scale(1.25 * hold).add(way.scale(0.9 * hold)).add(0, 0.62 * hold, 0));
    }

    /** It would have been their death: that comes later, when the legs have fallen. (After armour and all: what is really taken.) */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        if (striking == null || event.getAmount() < event.getEntity().getHealth()) return;
        lethal = true;
        event.setCanceled(true);
    }

    // ================================================================== only the legs
    private static void reduce(Ball b, LivingEntity v) {
        Rest r = new Rest();
        r.v = v;
        r.by = b.owner;
        r.ball = b;
        AkazaM1.release(v);
        if (v instanceof Mob m) {
            MobControl.carry(m);
            m.setTarget(null);
        }
        v.stopRiding();
        v.setHealth(Math.min(v.getHealth(), 0.5f));
        v.clearFire();
        RESTS.add(r);
        still(v);
        CombatSystem.playAbilityReaction(v, CombatAction.GOJO_U4_STAND);
        NetworkManager.sendSrBarrage(v, LEGS, 0, -1);
    }

    private static void still(LivingEntity v) {
        SrRushSystem.stun(v, 12);
        double down = v.onGround() ? 0 : -0.35;
        if (v instanceof Mob) {
            if (!v.onGround()) v.move(MoverType.SELF, new Vec3(0, down, 0));
            v.setDeltaMovement(Vec3.ZERO);
        } else v.setDeltaMovement(0, Math.min(0, v.getDeltaMovement().y), 0);
        v.fallDistance = 0;
    }

    /** A tick of it; true = over. */
    private static boolean fall(Rest r) {
        LivingEntity v = r.v;
        if (r.dead) {
            CombatSystem.playAbilityReaction(v, CombatAction.GOJO_U4_DEAD); // (in place of the way they die by themselves)
            return true;
        }
        if (!v.isAlive() || v.isRemoved()) return true;
        if (v.tickCount % 4 == 0 || !v.onGround()) still(v);
        if (r.falls < 0) {
            // till all of the sphere is past them
            Vec3 way = r.ball.dir.multiply(1, 0, 1).normalize();
            if (!r.ball.over && r.ball.pos.subtract(v.position()).dot(way) < GREAT * size(r.ball.gone) + v.getBbWidth()) return false;
            r.falls = 0;
            CombatSystem.playAbilityReaction(v, CombatAction.GOJO_U4_LEGS);
            NetworkManager.sendSrBarrage(v, LEGS, 1, -1);
            return false;
        }
        if (++r.falls < DEAD) return false;
        return !finish(r);
    }

    /** True = dead. */
    private static boolean finish(Rest r) {
        killing = true;
        try {
            r.v.invulnerableTime = 0;
            r.v.hurt(ModDamageTypes.punch(r.by), Float.MAX_VALUE);
        } finally {
            killing = false;
        }
        r.dead = !r.v.isAlive();
        // (saved by something of their own: whole again)
        if (!r.dead) NetworkManager.sendSrBarrage(r.v, LEGS, 2, -1);
        return r.dead;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttacked(LivingAttackEvent event) {
        LivingEntity v = event.getEntity();
        if (killing || v.level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (rests(v) || !ACTIVE.isEmpty() && safe(v)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (!RESTS.isEmpty() && rests(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity());
        for (Iterator<Rest> it = RESTS.iterator(); it.hasNext(); ) {
            Rest r = it.next();
            if (r.v != event.getEntity()) continue;
            it.remove();
            if (r.v.isAlive()) finish(r);
        }
    }

    /** Nobody is saved with half a heart and no body. */
    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        for (Rest r : new ArrayList<>(RESTS)) if (r.v.isAlive() && !r.v.isRemoved()) finish(r);
        RESTS.clear();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        READY_AT.clear();
        BALLS.clear();
        RESTS.clear();
    }

    /** For the test run's log. */
    public static String debug(LivingEntity a) {
        Move c = ACTIVE.get(a);
        StringBuilder s = new StringBuilder(c == null ? "-" : String.format(java.util.Locale.ROOT, "t=%d fired=%d off=%.2f,%.2f,%.2f", c.ticks, c.fired, c.off.x, c.off.y, c.off.z));
        for (Ball b : BALLS) s.append(String.format(java.util.Locale.ROOT, " ball gone=%.1f size=%.2f at=%.1f,%.1f,%.1f met=%d", b.gone, size(b.gone), b.pos.x, b.pos.y, b.pos.z, b.met.size()));
        for (Rest r : RESTS) s.append(" legs=").append(r.falls);
        return s.toString();
    }
}
