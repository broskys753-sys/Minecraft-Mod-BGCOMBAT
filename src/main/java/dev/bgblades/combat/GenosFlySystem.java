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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 0.233, the user's wish: the key of Genos' second pressed in the air: his thrusters carry him about, HIGH blocks over the ground, for FLY ticks, wherever the player looks; the key again (or the end of
 * that time) = the blast of his first ability out of both hands, where the player looks at that very moment, at everybody in the cone; which throws him back and over: a somersault backwards, down on his feet.
 * Ticks: up till UP; he flies; from the key on: FIRE the blast, LET the top of his way back: down from there. While he flies he can be struck (a stun ends it); from the key till a little after the blast nothing reaches him.
 * A player moves himself on his own client, by the same steer().
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GenosFlySystem {
    /** Phases on the SrBarrageMsg: off the ground; the hands go together; over. */
    public static final int START = 67, GATHER = 68, END = 69;
    /** The key again (AbilityMsg); the blast on the ShotMsg (at = where from, dir = where to). */
    public static final int AGAIN = 19, BLAST = -7;
    public static final int UP = 10, FLY = 140, FIRE = 9, LET = 18, FALL = 160;
    public static final double HIGH = 6, SPEED = 0.95, REACH = 14.5;
    /** 0.246 (the user's wish): nothing pressed: he hangs there; forwards: SPEED; sprinting: DART; sideways and back: ASIDE. */
    public static final double DART = 1.45, ASIDE = 0.5;
    /** The cone: how wide where it begins, how much more with every block. */
    private static final double MOUTH = 0.9, SPREAD = 0.34;

    private static final class Flight {
        int ticks, gather = -1;
        boolean asked, flew;
        LivingEntity target;
        Vec3 v = Vec3.ZERO, dir, was;
        /** 0.246: how fast he goes the way he looks (smoothed), the clip that goes with it, since when. */
        double ahead = SPEED * 0.5;
        CombatAction about;
        int since;
    }

    private static final Map<LivingEntity, Flight> ACTIVE = new WeakHashMap<>();

    private GenosFlySystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    static boolean filmed(LivingEntity e) {
        Flight c = ACTIVE.get(e);
        return c != null && c.gather >= 0 && c.ticks < c.gather + FIRE + 6;
    }

    // ================================================================== the key
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || GenosRushSystem.isBusy(player) || GenosGrabSystem.cooldownLeft(player) > 0 || SrUltimateSystem.isBusy(player)
                || player.onGround() || player.isPassenger() || CharacterSystem.of(player) != CharacterType.GENOS || !PlayerStateManager.canStartAbility(s.type(), s.stateTicks, s.attack) || !room(player)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        if (s.is(CombatStateType.ATTACKING)) s.setType(CombatStateType.IDLE, -1);
        act(player, null);
    }

    /** (For the test run too: a mob does it, always looking at 't'.) */
    public static void act(LivingEntity a, LivingEntity t) {
        Flight c = new Flight();
        c.target = t;
        c.flew = GojoCounterSystem.aloft(a, true);
        ACTIVE.put(a, c);
        play(a, CombatAction.GENOS_FLY_OFF);
        NetworkManager.sendSrBarrage(a, START, 0, -1);
    }

    /** The same key again. */
    public static void again(LivingEntity a) {
        Flight c = ACTIVE.get(a);
        if (c != null) c.asked = true;
    }

    private static void play(LivingEntity a, CombatAction what) {
        if (a instanceof ServerPlayer) NetworkManager.sendAction(a, what, -1);
        else CombatSystem.playAbilityReaction(a, what);
    }

    /** Under a low roof there is no flying. */
    private static boolean room(LivingEntity a) {
        double y = a.getY(), g = ground(a, a.getX(), a.getZ(), y + 0.5);
        return Double.isNaN(g) || ceiling(a, 4) + a.getBbHeight() - g > 4.2;
    }

    // ================================================================== how he flies (the client asks too)
    /** The top of what is below there, water too (NaN = nothing for a long way, or it is inside a block). */
    static double ground(LivingEntity a, double x, double z, double from) {
        BlockHitResult hit = a.level().clip(new ClipContext(new Vec3(x, from, z), new Vec3(x, from - 48, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, a));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? Double.NaN : hit.getLocation().y;
    }

    /** How high his feet can go here, at most so much more. */
    static double ceiling(LivingEntity a, double more) {
        Vec3 head = a.position().add(0, a.getBbHeight() * 0.9, 0);
        BlockHitResult hit = a.level().clip(new ClipContext(head, head.add(0, more, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        return hit.getType() == HitResult.Type.MISS ? a.getY() + more : hit.getLocation().y - a.getBbHeight();
    }

    /** How fast he goes in the next tick: v = in this one, t = since he is off, since = ticks since the key (-1: not yet), dir = the way of the blast (null: not yet),
     *  want = where he wants to go and how fast (0.246: along the ground, blocks a tick). */
    public static Vec3 steer(LivingEntity a, Vec3 v, Vec3 look, int t, int since, Vec3 dir, Vec3 want) {
        if (since >= LET) return new Vec3(v.x * 0.95, Math.max(-0.95, v.y - 0.05), v.z * 0.95); // down
        if (since >= FIRE && dir != null) { // the recoil: back and up, over himself
            Vec3 back = Vec3.directionFromRotation(0, a.getYRot()).scale(-1);
            if (dir.horizontalDistance() > 0.2) back = dir.multiply(-1, 0, -1).normalize();
            double rise = 0.42 - 0.18 * Math.max(0, dir.y) + 0.10 * Math.max(0, -dir.y);
            return (since == FIRE ? back.scale(0.34 + 0.18 * dir.horizontalDistance()) : new Vec3(v.x * 0.95, 0, v.z * 0.95)).add(0, rise * (LET - since) / (LET - FIRE), 0);
        }
        double wish = want.horizontalDistance();
        Vec3 flat = wish < 1e-3 ? Vec3.directionFromRotation(0, a.getYRot()) : want.multiply(1 / wish, 0, 1 / wish);
        // (looking down he goes slower and slower: he can take aim at what is below)
        double way = look.horizontalDistance(), fast = since >= 0 ? 0 : wish * Mth.clamp((way - 0.17) / 0.5, 0, 1) * Mth.clamp((t - 3) / 8.0, 0, 1), soft = since >= 0 ? 0.22 : wish < 1e-3 ? 0.20 : 0.24;
        double x = Mth.lerp(soft, v.x, flat.x * fast), z = Mth.lerp(soft, v.z, flat.z * fast);
        double top = ceiling(a, 9), from = Math.min(a.getY() + 7, top + 0.5), g = ground(a, a.getX(), a.getZ(), a.getY() + 0.5);
        // (over what lies ahead of him, too)
        if (fast > 0.1) for (int i = 2; i <= (fast > SPEED + 0.1 ? 18 : 12); i += 2) {
            double q = ground(a, a.getX() + flat.x * i, a.getZ() + flat.z * i, from);
            if (!Double.isNaN(q) && (Double.isNaN(g) || q > g)) g = q;
        }
        // (0.246: hanging there with nothing below for a long way he does not sink)
        double up = Double.isNaN(g) ? wish < 1e-3 ? 0 : -0.15 : Math.min(g + HIGH, top - 0.05) - a.getY(), most = t < UP + 4 ? 0.95 : 0.5;
        double y = Mth.lerp(0.45, v.y, Mth.clamp(up * 0.24, -0.34, most));
        return new Vec3(x, y, z);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (ACTIVE.isEmpty() || a.level().isClientSide) return;
        Flight c = ACTIVE.get(a);
        if (c == null) return;
        int t = ++c.ticks, since = c.gather < 0 ? -1 : t - c.gather;
        CombatState s = CombatStates.get(a);
        if (since >= 0 && since < FIRE + 6) {
            s.invulnerableUntil = a.level().getGameTime() + 2;
            if (s.type().isIncapacitated()) s.setType(CombatStateType.IDLE, -1);
        }
        if (!a.isAlive() || a.isRemoved() || a.isPassenger() || LimbSystem.cannotFight(a) || s.type().isIncapacitated() || a instanceof ServerPlayer p && CharacterSystem.of(p) != CharacterType.GENOS) {
            end(a, c, t < UP);
            return;
        }
        a.fallDistance = 0;
        if (!(a instanceof ServerPlayer)) {
            if (c.target != null && since < FIRE) a.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, heart(c.target));
            a.setYBodyRot(a.getYRot());
            a.setYHeadRot(a.getYRot());
            c.v = steer(a, c.v, a.getLookAngle(), t, since, c.dir, Vec3.directionFromRotation(0, a.getYRot()).scale(SPEED));
            a.move(MoverType.SELF, c.v);
            a.setDeltaMovement(Vec3.ZERO);
        }
        if (since < 0) {
            about(a, c, t);
            if (t < UP + 2 || !c.asked && t < UP + FLY) return;
            c.gather = t;
            GenosGrabSystem.cool(a, CombatConfig.get().genosS2CooldownTicks);
            play(a, CombatAction.GENOS_FLY_BLAST);
            NetworkManager.sendSrBarrage(a, GATHER, GenosGrabSystem.cooldownLeft(a), -1);
            return;
        }
        if (since == FIRE) {
            c.dir = a.getLookAngle();
            NetworkManager.sendShot(a, BLAST, 0, from(a, c.dir), c.dir);
        }
        if (since == FIRE + 1) blast(a, c.dir);
        if (since > LET && a.onGround() || since > LET + FALL) end(a, c, false);
    }

    /** 0.246: which of the three clips: by how fast he really goes the way he looks (a player moves himself: seen from where he is every tick). */
    private static void about(LivingEntity a, Flight c, int t) {
        Vec3 at = a.position(), d = c.was == null ? Vec3.ZERO : at.subtract(c.was);
        c.was = at;
        c.ahead = Mth.lerp(0.4, c.ahead, d.horizontalDistance() > 4 ? c.ahead : d.dot(Vec3.directionFromRotation(0, a.getYRot())));
        if (t < UP + 2 || c.about != null && t - c.since < 5) return;
        double less = c.about == CombatAction.GENOS_FLY_DART ? 0.14 : 0, low = c.about == null || c.about == CombatAction.GENOS_FLY_IDLE ? 0.32 : 0.20;
        CombatAction now = c.ahead > (SPEED + DART) / 2 - less ? CombatAction.GENOS_FLY_DART : c.ahead > low ? CombatAction.GENOS_FLY : CombatAction.GENOS_FLY_IDLE;
        if (now == c.about) return;
        c.about = now;
        c.since = t;
        play(a, now);
    }

    // ================================================================== the blast
    private static Vec3 from(LivingEntity a, Vec3 dir) {
        return a.getEyePosition().add(0, -0.35, 0).add(dir.scale(0.5));
    }

    private static Vec3 heart(LivingEntity v) {
        return v.position().add(0, v.getBbHeight() * 0.55, 0);
    }

    private static boolean clear(LivingEntity a, Vec3 from, Vec3 to) {
        return a.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a)).getType() == HitResult.Type.MISS;
    }

    /** Everybody in the cone, not behind a wall. */
    private static void blast(LivingEntity a, Vec3 dir) {
        Vec3 from = from(a, dir);
        for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(dir.scale(REACH))).inflate(REACH * SPREAD + 2), v -> SrAirSystem.prey(v, a) && !SrUltimateSystem.safe(v) && !GenosRushSystem.filmed(v))) {
            Vec3 d = heart(v).subtract(from);
            double on = d.dot(dir), off = d.subtract(dir.scale(on)).length() - v.getBbWidth() / 2;
            if (on < -0.6 || on > REACH + 0.6 || off > MOUTH + Math.max(0, on) * SPREAD) continue;
            if (!clear(a, from, heart(v)) && !clear(a, from, v.getEyePosition())) continue;
            strike(a, v, from, dir);
        }
    }

    private static void strike(LivingEntity a, LivingEntity v, Vec3 from, Vec3 dir) {
        CombatState vs = CombatStates.get(v);
        long now = v.level().getGameTime();
        if (now < vs.invulnerableUntil) return;
        if (BlockSystem.blocks(v, vs, a.position())) {
            CharacterSystem.fought(a, v);
            NetworkManager.sendHit(a, v, BlockSystem.absorb(v, vs, 3, now), heart(v));
            return;
        }
        v.invulnerableTime = 0;
        if (!v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * CombatConfig.get().genosS2FlyPercent / 100f) || !v.isAlive()) return;
        // away from him, the way the flame runs
        Vec3 flat = v.position().subtract(from).multiply(1, 0, 1);
        flat = flat.lengthSqr() < 0.04 ? dir.multiply(1, 0, 1) : flat.normalize().add(dir.multiply(1, 0, 1));
        flat = flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, a.getYRot()) : flat.normalize();
        double kb = 1.0 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        if (!(v instanceof ServerPlayer)) { // (it faces what threw it)
            float yaw = (float) (Mth.atan2(-flat.z, -flat.x) * Mth.RAD_TO_DEG) - 90f;
            v.setYRot(yaw);
            v.setYBodyRot(yaw);
            v.setYHeadRot(yaw);
        }
        GenosRushSystem.flight(a, v, 0, flat.scale(1.1 * kb).add(0, 0.30 + 0.25 * kb, 0));
        CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
    }

    // ================================================================== over
    /** early = stopped on his way up: only the short cooldown. */
    private static void end(LivingEntity a, Flight c, boolean early) {
        ACTIVE.remove(a);
        if (c.flew) GojoCounterSystem.aloft(a, false);
        GenosBlazeSystem.soft(a);
        if (c.gather < 0) GenosGrabSystem.cool(a, early ? CombatConfig.get().genosS2MissCooldownTicks : CombatConfig.get().genosS2CooldownTicks);
        GenosGrabSystem.over(a);
        if (c.gather >= 0 && a.isAlive() && a.onGround() && !CombatStates.get(a).type().isIncapacitated()) play(a, CombatAction.GENOS_FLY_LAND);
        NetworkManager.sendSrBarrage(a, END, GenosGrabSystem.cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Flight c = ACTIVE.remove(event.getEntity());
        if (c != null && c.flew) GojoCounterSystem.aloft(event.getEntity(), false);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }
}
