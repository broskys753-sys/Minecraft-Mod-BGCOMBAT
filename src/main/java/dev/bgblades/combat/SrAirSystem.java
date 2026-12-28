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
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Akaza's ability 4 (G, 0.76), after the user's videos "Video Project 15" and "16": spheres of energy thrown off his fists
 * along his eyes. On the ground five heavy ones, one a blow (tick = (frame - 3) / 1.5); in the air (jump + G) he is at once
 * RISE blocks up and throws ten small ones in a flurry (tick = (frame - 4) / 1.5), then comes down.
 * The aim is read again for every sphere: he is free to look about, only his feet are held. A sphere flies at most REACH
 * blocks and bends a little towards somebody near its way; it bursts on whatever it meets, and what stands close to a burst
 * on the ground is caught by it too.
 * (The move that was here before, SrDragonSystem, is put by: config srDragonsOnG.)
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SrAirSystem {
    /** Phases of SrBarrageMsg. */
    public static final int GROUND = 17, AIR = 18, STOP = 19, LANDED = 20;
    /** 0.79: the same while his ultimate runs: red spheres, bigger, more of them, worth more. */
    public static final int GROUND_ULT = 28, AIR_ULT = 29;
    public static final int[] BLOWS_ULT = {7, 13, 19, 25, 31, 37, 43, 49, 56}, FLURRY_ULT = new int[20];
    public static final int LEN_ULT = 79, LATER = 15;

    static {
        for (int i = 0; i < 20; i++) FLURRY_ULT[i] = 9 + 3 * (i / 2) + i % 2;
    }

    /** When the spheres leave his fists. */
    public static int[] shots(boolean air, boolean ult) {
        return air ? ult ? FLURRY_ULT : FLURRY : ult ? BLOWS_ULT : BLOWS;
    }

    public static int len(boolean ult) {
        return ult ? LEN_ULT : LEN;
    }

    /** When he lets himself fall. */
    public static int drop(boolean ult) {
        return ult ? DROP + LATER : DROP;
    }

    /** On the ground: when each sphere leaves the fist; the fists: right, left, right... */
    public static final int[] BLOWS = {7, 14, 21, 28, 35};
    public static final int LEN = 58;
    /** In the air: gone, up there; the flurry; down; the crouch he lands in. */
    public static final int UP = 2, DROP = 28, DOWN_LEN = 14, AIR_MAX = 110;
    public static final int[] FLURRY = {9, 10, 12, 13, 15, 16, 18, 19, 21, 22};
    public static final double RISE = 6, REACH = 25;
    /** Blocks a tick; half their size. */
    public static final double FAST_BIG = 1.5, FAST = 1.25;
    private static final double R_BIG = 0.62, R = 0.38, ULT = 1.65;
    /** The bending: how wide it looks for somebody (degrees), how much it turns a tick. */
    private static final double SEEK = 22, TURN = 3.6, LOSE = 50;
    /** How near a burst on the ground catches you. */
    private static final double SPLASH = 1.7, SPLASH_ULT = 2.7;

    private static final class Move {
        int ticks, landed = -1;
        boolean air, ult;
        /** 0.141: what its spheres have taken from each target so far (share of the life bar). */
        final Map<LivingEntity, Float> taken = new WeakHashMap<>();
    }

    private static final class Orb {
        int id, index;
        ServerLevel level;
        LivingEntity owner, target;
        boolean big, last, ult;
        Vec3 pos, dir;
        double speed, gone;
        float share;
        /** Of the move it belongs to, shared by all its spheres. */
        Map<LivingEntity, Float> taken;
    }

    private static final Map<LivingEntity, Move> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = MoveRules.cooldowns(), READY_ULT = MoveRules.cooldowns();
    private static final List<Orb> ORBS = new ArrayList<>();
    private static int nextId;

    private SrAirSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** How many blows the one under way has (the bar of the ultimate). */
    static int blows(LivingEntity e) {
        Move m = ACTIVE.get(e);
        return m == null ? BLOWS.length : shots(m.air, m.ult).length;
    }

    /** (The red ones have a cooldown of their own.) */
    private static int cooldownLeft(LivingEntity e, boolean ult) {
        Long at = (ult ? READY_ULT : READY_AT).get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        boolean ult = SrUltimateSystem.isActive(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || isBusy(player) || cooldownLeft(player, ult) > 0 || SrBarrageSystem.isBusy(player) || SrRushSystem.isBusy(player)
                || SrCompassSystem.isBusy(player) || SrDragonSystem.isBusy(player) || SrPunishSystem.isBusy(player) || SrRuinSystem.isBusy(player) || SrLegsSystem.isBusy(player) || SrNovaSystem.isBusy(player) || player.isPassenger() || player.isFallFlying()
                || CharacterSystem.of(player) != CharacterType.AKAZA || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Move m = new Move();
        m.air = !player.onGround();
        m.ult = ult;
        ACTIVE.put(player, m);
        (ult ? READY_ULT : READY_AT).put(player, player.level().getGameTime() + MoveRules.ticks(ult ? CombatConfig.get().srU4CooldownTicks : CombatConfig.get().srS5CooldownTicks));
        NetworkManager.sendAction(player, m.air ? ult ? CombatAction.SR_U4_AIR : CombatAction.SR_S5_AIR : ult ? CombatAction.SR_U4 : CombatAction.SR_S5, -1);
        NetworkManager.sendSrBarrage(player, m.air ? ult ? AIR_ULT : AIR : ult ? GROUND_ULT : GROUND, cooldownLeft(player, ult), -1);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Move m = ACTIVE.get(a);
        if (m == null) return;
        int t = ++m.ticks;
        if (!a.isAlive() || LimbSystem.isDowned(a) || a.isPassenger()) {
            end(a);
            return;
        }
        a.fallDistance = 0;
        int[] shots = shots(m.air, m.ult);
        if (!m.air) {
            for (int i = 0; i < shots.length; i++) if (shots[i] == t) shoot(a, m, i);
            if (t >= len(m.ult)) end(a);
            return;
        }
        if (t == UP && a instanceof ServerPlayer p) rise(p);
        for (int i = 0; i < shots.length; i++) if (shots[i] == t) shoot(a, m, i);
        if (t > drop(m.ult) + 1 && m.landed < 0 && (a.onGround() || a.isInWater())) {
            m.landed = t;
            NetworkManager.sendAction(a, CombatAction.SR_S5_LAND, -1);
            NetworkManager.sendSrBarrage(a, LANDED, cooldownLeft(a, m.ult), -1);
        }
        if (m.landed >= 0 ? t >= m.landed + DOWN_LEN : t >= AIR_MAX + (m.ult ? LATER : 0)) end(a);
    }

    /** RISE blocks over the ground he jumped off (over where he is, when there is none near), or as far as there is room. */
    private static void rise(ServerPlayer p) {
        BlockHitResult under = p.level().clip(new ClipContext(p.position(), p.position().add(0, -3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double base = under.getType() == HitResult.Type.MISS ? p.getY() : under.getLocation().y, up = 0, want = base + RISE - p.getY();
        while (up < want) {
            double next = Math.min(want, up + 0.25);
            if (!p.level().noCollision(p, p.getBoundingBox().move(0, next, 0).deflate(1e-3))) break;
            up = next;
        }
        // (his eyes are left alone: yaw and pitch go as "no change")
        p.connection.teleport(p.getX(), p.getY() + up, p.getZ(), p.getYRot(), p.getXRot(), EnumSet.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
        p.fallDistance = 0;
    }

    private static void end(LivingEntity a) {
        Move m = ACTIVE.remove(a);
        if (m != null && m.air && m.landed < 0) a.fallDistance = 0;
        MoveRules.over(m != null && m.ult ? READY_ULT : READY_AT, a);
        NetworkManager.sendSrBarrage(a, STOP, cooldownLeft(a, m != null && m.ult), -1);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        Move m = ACTIVE.get(event.getEntity());
        if (m != null && m.air) event.setCanceled(true);
    }

    // ================================================================== the spheres
    /** One leaves his fist for the point he is looking at. */
    private static void shoot(LivingEntity a, Move m, int i) {
        if (!(a.level() instanceof ServerLevel level)) return;
        CombatConfig cfg = CombatConfig.get();
        RandomSource r = level.random;
        Vec3 eye = a.getEyePosition(), look = a.getLookAngle(), side = Vec3.directionFromRotation(0, a.getYRot() + 90);
        double q = i % 2 == 0 ? 1 : -1;
        Orb o = new Orb();
        o.big = !m.air;
        o.ult = m.ult;
        o.index = i;
        int count = shots(m.air, m.ult).length;
        o.last = i == count - 1;
        o.speed = o.big ? FAST_BIG : FAST;
        Vec3 from = eye.add(0, o.big ? -0.30 : -0.45, 0).add(look.scale(m.ult ? 1.15 : 0.75)).add(side.scale(q * (o.big ? 0.18 : 0.30) * (m.ult ? 1.5 : 1)));
        if (m.air) from = from.add((r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.4);
        // a wall right in front of him: it starts on this side of it
        BlockHitResult near = level.clip(new ClipContext(eye, from, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        if (near.getType() != HitResult.Type.MISS) from = eye;
        // what is under the cross of his view
        Vec3 end = eye.add(look.scale(REACH));
        BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        double far = wall.getType() == HitResult.Type.MISS ? REACH : wall.getLocation().distanceTo(eye);
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().expandTowards(look.scale(far)).inflate(1), v -> prey(v, a))) {
            var hit = v.getBoundingBox().inflate(0.2).clip(eye, eye.add(look.scale(far)));
            if (hit.isPresent()) far = Math.min(far, hit.get().distanceTo(eye));
        }
        o.dir = eye.add(look.scale(Math.max(far, 3.0))).subtract(from).normalize();
        // the flurry is never twice in the same place
        if (m.air) o.dir = o.dir.add(r.nextGaussian() * 0.035, r.nextGaussian() * 0.025, r.nextGaussian() * 0.035).normalize();
        o.id = ++nextId;
        o.level = level;
        o.owner = a;
        o.pos = from;
        o.share = (m.ult ? cfg.srU4OrbPercent : cfg.srS5OrbPercent) / 100f; // (0.140: each sphere the same)
        o.taken = m.taken;
        ORBS.add(o);
        NetworkManager.sendSrOrb(a, o.id, (o.ult ? 64 : 0) + (o.big ? i : 32 + i), o.pos, o.dir.scale(o.speed));
    }

    static boolean prey(LivingEntity v, LivingEntity owner) {
        return v != owner && v.isAlive() && !v.isSpectator() && v.isPickable() && !(v instanceof net.minecraft.world.entity.player.Player p && p.isCreative())
                && !(v instanceof net.minecraft.world.entity.decoration.ArmorStand) && !v.isPassengerOfSameVehicle(owner) && !v.isAlliedTo(owner);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || ORBS.isEmpty()) return;
        List<Orb> mine = new ArrayList<>();
        for (Iterator<Orb> it = ORBS.iterator(); it.hasNext(); ) {
            Orb o = it.next();
            if (o.level == level) mine.add(o);
        }
        for (Orb o : mine) if (fly(level, o)) ORBS.remove(o);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ORBS.clear();
        ACTIVE.clear();
        READY_AT.clear();
        READY_ULT.clear();
    }

    private static Vec3 heart(LivingEntity v) {
        return v.position().add(0, v.getBbHeight() * 0.55, 0);
    }

    private static double angle(Vec3 a, Vec3 b) {
        return Math.toDegrees(Math.acos(Mth.clamp(a.dot(b), -1.0, 1.0)));
    }

    /** One tick of a sphere; true = it is gone. */
    private static boolean fly(ServerLevel level, Orb o) {
        double left = REACH - o.gone;
        // somebody near its way: it bends towards them, never sharply
        if (o.target != null && (!prey(o.target, o.owner) || o.target.level() != level || angle(o.dir, heart(o.target).subtract(o.pos).normalize()) > LOSE)) o.target = null;
        if (o.target == null) {
            double best = 1e9;
            for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(o.pos, o.pos.add(o.dir.scale(left))).inflate(3), v -> prey(v, o.owner))) {
                Vec3 d = heart(v).subtract(o.pos);
                double far = d.length(), off = angle(o.dir, d.normalize());
                if (far > left + 1 || off > SEEK || far + off * 0.3 >= best) continue;
                if (level.clip(new ClipContext(o.pos, heart(v), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, o.owner)).getType() != HitResult.Type.MISS) continue;
                best = far + off * 0.3;
                o.target = v;
            }
        }
        boolean turned = false;
        if (o.target != null) {
            Vec3 to = heart(o.target).subtract(o.pos).normalize();
            double off = angle(o.dir, to);
            if (off > 0.4) {
                double k = Math.min(1, TURN / off);
                o.dir = o.dir.scale(1 - k).add(to.scale(k)).normalize();
                turned = true;
            }
        }
        double step = Math.min(o.speed, left), size = (o.big ? R_BIG : R) * (o.ult ? ULT : 1), splash = o.ult ? SPLASH_ULT : SPLASH;
        Vec3 next = o.pos.add(o.dir.scale(step));
        BlockHitResult wall = level.clip(new ClipContext(o.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, o.owner));
        boolean block = wall.getType() != HitResult.Type.MISS;
        Vec3 end = block ? wall.getLocation() : next;
        if (block) GojoVoidSystem.struck(level, wall.getBlockPos(), end);
        LivingEntity hit = null;
        double first = 1e9;
        for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(o.pos, end).inflate(size + 0.5), v -> prey(v, o.owner))) {
            AABB box = v.getBoundingBox().inflate(size);
            double d = box.contains(o.pos) ? 0 : box.clip(o.pos, end).map(p -> p.distanceTo(o.pos)).orElse(1e9);
            if (d < first) {
                first = d;
                hit = v;
            }
        }
        if (hit != null) {
            Vec3 at = o.pos.add(o.dir.scale(first));
            // on the body, not in front of it
            at = at.lerp(heart(hit), 0.45);
            NetworkManager.sendSrOrb(o.owner, o.id, hit.getId() + 256, at, o.dir);
            strike(o, hit, 1f);
            return true;
        }
        if (block) {
            Vec3 n = Vec3.atLowerCornerOf(wall.getDirection().getNormal());
            NetworkManager.sendSrOrb(o.owner, o.id, -2, end, n);
            for (LivingEntity v : level.getEntitiesOfClass(LivingEntity.class, new AABB(end, end).inflate(splash + 1), v -> prey(v, o.owner)))
                if (v.getBoundingBox().distanceToSqr(end) < splash * splash) strike(o, v, 0.5f);
            return true;
        }
        o.pos = next;
        o.gone += step;
        if (o.gone >= REACH - 1e-3) {
            NetworkManager.sendSrOrb(o.owner, o.id, -3, next, o.dir);
            return true;
        }
        if (turned || o.level.getGameTime() % 4 == 0) NetworkManager.sendSrOrb(o.owner, o.id, -1, o.pos, o.dir.scale(o.speed));
        return false;
    }

    /** A sphere on somebody: hurt, bent by it, nailed there for the next one; the last of the five throws them off their feet. */
    private static void strike(Orb o, LivingEntity v, float k) {
        LivingEntity a = o.owner;
        CombatState vs = CombatStates.get(v);
        long now = v.level().getGameTime();
        if (now < vs.invulnerableUntil) return;
        Vec3 at = heart(v);
        if (BlockSystem.blocks(v, vs, v.position().subtract(o.dir.scale(2)))) {
            CharacterSystem.fought(a, v);
            NetworkManager.sendHit(a, v, BlockSystem.absorb(v, vs, o.big ? 2 : 1, now), at);
            return;
        }
        v.invulnerableTime = 0;
        float share = o.share * k;
        if (o.ult) share = Math.min(share, CombatConfig.get().srU4MaxPercent / 100f - o.taken.getOrDefault(v, 0f));
        if (share > 1e-4f) {
            if (!v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * share)) return;
            o.taken.merge(v, share, Float::sum);
        } // (0.141: past the limit it still bends and throws, it takes nothing more)
        Vec3 flat = o.dir.multiply(1, 0, 1);
        flat = flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, a.getYRot()) : flat.normalize();
        if (!v.isAlive() || vs.is(CombatStateType.KNOCKDOWN)) {
            if (!v.isAlive()) CombatSystem.setVelocity(v, flat.scale(0.5).add(0, 0.35, 0));
            return;
        }
        double kb = 1.0 - Mth.clamp(v.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        Vec3 look = v.position().subtract(flat);
        turn(v, look);
        if (o.last && k >= 1f) {
            SrRushSystem.falling(v);
            double far = o.ult ? 1.35 : 1;
            CombatSystem.setVelocity(v, flat.scale((o.big ? 0.95 : 0.45) * far * kb).add(0, (o.big ? 0.62 : 0.34) * far * kb, 0));
            CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
        } else {
            SrRushSystem.stun(v, o.big ? 15 : 14);
            CombatSystem.setVelocity(v, flat.scale((o.big ? 0.10 : 0.05) * kb));
            CombatSystem.playAbilityReaction(v, o.index % 2 == 0 ? CombatAction.SR_S5_V1 : CombatAction.SR_S5_V2);
        }
    }

    /** It faces what hit it (a player's eyes are his own). */
    private static void turn(LivingEntity v, Vec3 at) {
        if (v instanceof ServerPlayer) return;
        Vec3 d = at.subtract(v.position());
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        v.setYRot(yaw);
        v.setYBodyRot(yaw);
        v.setYHeadRot(yaw);
    }
}
