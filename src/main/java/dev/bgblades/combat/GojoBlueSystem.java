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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 0.188: the second ability of Gojo's ultimate, the blue sphere. A small sphere is born between his hands ("HandsAnimation.mp4"), his arm
 * goes out (the user's picture) and it leaves the hand (LEAVE), grows huge and stays AHEAD blocks in front of his eyes, wherever he looks.
 * From OPEN on it draws everybody within REACH of its middle into its white heart; for LAST ticks, or till he presses the key again (AGAIN).
 * Then it shrinks (SHRINK ticks) and bursts: a wave as far as WAVE blocks, which hurts only whoever it still had.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class GojoBlueSystem {
    /** Phases of SrBarrageMsg: it begins; it shrinks; it bursts; over (or struck out of it: it goes out by itself). */
    public static final int START = 46, CLOSE = 47, BURST = 48, END = 49;
    /** AbilityMsg: the key again. */
    public static final int AGAIN = 15;
    /** The sphere is off the hand, draws everybody in (he can be struck from here on), how long, how long it shrinks, what follows the burst. LEAVE as in anims_gojo.py (BLUE_LEAVE, BLUE_AFTER). */
    public static final int LEAVE = 40, OPEN = 50, LAST = 160, SHRINK = 10, AFTER = 16;
    /** How far in front of his eyes; from how far off its middle it draws, and inside a domain (0.189); how big its white heart is; how far the wave goes. */
    public static final double AHEAD = 10, REACH = 10, REACH_VOID = 15, CORE = 1.5, WAVE = 15;
    /** The middle of it stays this high over the ground, however low he looks. */
    private static final double OVER = 2.5;
    /** 0.189: from how far off it draws. */
    private static double reach(LivingEntity a) {
        return GojoVoidSystem.holds(a) ? REACH_VOID : REACH;
    }

    /** A sphere has them. */
    public static boolean holds(LivingEntity v) {
        for (Move c : ACTIVE.values()) if (c.prey.containsKey(v)) return true;
        return false;
    }

    /** The burst throws whoever it had: outwards, up. */
    private static final double OUT = 1.15, UP = 0.5;

    private static final class Move {
        int ticks, closing = -1;
        Vec3 at, off;
        /** Whoever it has: since how many ticks. */
        final Map<LivingEntity, Integer> prey = new HashMap<>();
        /** The players among them who were let fly for it (GojoCounterSystem.aloft). */
        final Set<LivingEntity> aloft = new HashSet<>();

        void down(LivingEntity v) {
            if (aloft.remove(v) && !((Player) v).isCreative()) GojoCounterSystem.aloft(v, false);
        }
    }

    private static final Map<LivingEntity, Move> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private GojoBlueSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** Till the sphere is there nothing hurts or moves him. */
    public static boolean safe(LivingEntity e) {
        Move c = ACTIVE.isEmpty() ? null : ACTIVE.get(e);
        return c != null && c.ticks < OPEN;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPush(LivingKnockBackEvent event) {
        if (safe(event.getEntity())) event.setCanceled(true);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    // ================================================================== where it is, who is drawn (the server and every client)
    /** From his eyes to where the middle of it belongs. */
    public static Vec3 want(Entity a, Vec3 look) {
        Vec3 eye = a.getEyePosition(), off = look.normalize().scale(AHEAD);
        // (straight up or down there is no way ahead: the one his head is turned)
        Vec3 flat = Vec3.directionFromRotation(0, a.getYRot());
        double y = Math.max(off.y, -AHEAD * 0.8), low = ground(a, eye.add(level(y, off, flat)), eye.y) + OVER - eye.y;
        return level(Mth.clamp(Math.max(y, low), -AHEAD, AHEAD), off, flat);
    }

    /** AHEAD blocks away, y of them up. */
    private static Vec3 level(double y, Vec3 off, Vec3 flat) {
        Vec3 on = off.multiply(1, 0, 1);
        on = on.lengthSqr() < 1e-4 ? flat : on.normalize();
        return on.scale(Math.sqrt(Math.max(0, AHEAD * AHEAD - y * y))).add(0, y, 0);
    }

    private static double ground(Entity a, Vec3 p, double top) {
        Level level = a.level();
        Vec3 from = new Vec3(p.x, Math.max(p.y, top) + 0.5, p.z);
        // (inside a wall there is none)
        if (!level.getBlockState(net.minecraft.core.BlockPos.containing(from)).getCollisionShape(level, net.minecraft.core.BlockPos.containing(from)).isEmpty()) return -1e6;
        var hit = level.clip(new ClipContext(from, from.add(0, -9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        return hit.getType() == HitResult.Type.MISS ? -1e6 : hit.getLocation().y;
    }

    /** A tick later: it swings after his eyes, always as far off. */
    public static Vec3 follow(Vec3 off, Vec3 want) {
        Vec3 n = off.lerp(want, 0.45);
        return n.lengthSqr() < 0.5 ? want : n.normalize().scale(AHEAD);
    }

    /** What it does in a tick to a body whose middle is at 'body', drawn from 'reach' blocks off: hardly at first, stronger and stronger the nearer it is (0.196), a little round it; in the heart it is held. */
    public static Vec3 pull(Vec3 body, Vec3 mid, double reach) {
        Vec3 d = mid.subtract(body);
        double far = d.length();
        if (far < 0.05) return Vec3.ZERO;
        double v = Math.min(far * 0.5, 0.09 + 0.90 * Math.pow(Mth.clamp(1 - far / (reach + 1), 0, 1), 1.5));
        return d.scale(v / far).add(new Vec3(-d.z, 0, d.x).scale(Math.min(0.16, v * 0.45) * Mth.clamp((far - 0.8) / 2, 0, 1) / far));
    }

    public static Vec3 middle(Entity e) {
        return e.position().add(0, e.getBbHeight() * 0.5, 0);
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
        c.off = want(a, a.getLookAngle());
        ACTIVE.put(a, c);
        NetworkManager.sendAction(a, CombatAction.GOJO_U2, -1);
        NetworkManager.sendSrBarrage(a, START, 0, -1);
    }

    /** The key again: enough. */
    public static void again(LivingEntity a) {
        Move c = ACTIVE.get(a);
        if (c != null && c.closing < 0 && c.ticks >= OPEN) close(a, c);
    }

    private static void close(LivingEntity a, Move c) {
        c.closing = c.ticks;
        NetworkManager.sendSrBarrage(a, CLOSE, 0, -1);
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
        c.off = follow(c.off, want(a, a.getLookAngle()));
        if (t == OPEN) NetworkManager.sendAction(a, CombatAction.GOJO_U2_HOLD, -1);
        if (t < OPEN) return;
        if (c.closing < 0 && t >= OPEN + LAST) close(a, c);
        int gone = c.closing < 0 ? -1 : t - c.closing;
        if (gone <= SHRINK) draw(a, c, a.getEyePosition().add(c.off));
        if (gone == SHRINK - 2) NetworkManager.sendAction(a, CombatAction.GOJO_U2_END, -1);
        if (gone == SHRINK) burst(a, c, a.getEyePosition().add(c.off));
        if (gone >= SHRINK + AFTER - 2) end(a, c);
    }

    private static boolean takes(LivingEntity a, LivingEntity v) {
        // (0.189: not through the wall of a domain)
        return SrAirSystem.prey(v, a) && GojoVoidSystem.holds(a) == GojoVoidSystem.holds(v) && !SrUltimateSystem.safe(v) && !GojoCounterSystem.filmed(v) && !GojoPullSystem.filmed(v) && !GojoComboSystem.filmed(v);
    }

    /** One tick of it: everybody near is drawn in and worn down. */
    private static void draw(LivingEntity a, Move c, Vec3 mid) {
        double reach = reach(a);
        for (Iterator<Map.Entry<LivingEntity, Integer>> it = c.prey.entrySet().iterator(); it.hasNext(); ) {
            LivingEntity v = it.next().getKey();
            if (v.isAlive() && !v.isRemoved() && v.level() == a.level() && takes(a, v) && middle(v).distanceTo(mid) <= reach + 1) continue;
            it.remove();
            release(c, v);
        }
        for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(mid, mid).inflate(reach + 1), v -> !c.prey.containsKey(v) && takes(a, v)))
            if (near(v, mid) <= reach) {
                c.prey.put(v, 0);
                AkazaM1.release(v);
                CombatSystem.playAbilityReaction(v, CombatAction.GOJO_U2_VICTIM);
            }
        CombatConfig cfg = CombatConfig.get();
        for (Map.Entry<LivingEntity, Integer> q : c.prey.entrySet()) {
            LivingEntity v = q.getKey();
            int since = q.getValue() + 1;
            q.setValue(since);
            CombatState s = CombatStates.get(v);
            if (!s.is(CombatStateType.HITSTUN) || s.stateTicks > 20) {
                s.setType(CombatStateType.HITSTUN, 40);
                s.blockHeld = false;
                s.bufferedM1 = false;
                s.selfDirty = true;
            }
            v.fallDistance = 0;
            // (a player's own client does it to him: GojoBlueFx.pull)
            if (!(v instanceof Player)) {
                Vec3 by = pull(middle(v), mid, reach);
                if (v instanceof Mob m) MobControl.carry(m);
                v.move(MoverType.SELF, by);
                v.setDeltaMovement(by);
                v.hasImpulse = true;
            } else if (since == 1 && GojoCounterSystem.aloft(v, true)) c.aloft.add(v);
            // twice a second half of what a second takes
            if (since % 10 == 0) hurt(a, v, (middle(v).distanceTo(mid) <= CORE ? cfg.gojoU2CorePercent : cfg.gojoU2PullPercent) / 2);
        }
    }

    /** From the nearest part of a body to the middle of it. */
    private static double near(LivingEntity v, Vec3 mid) {
        AABB b = v.getBoundingBox();
        return mid.distanceTo(new Vec3(Mth.clamp(mid.x, b.minX, b.maxX), Mth.clamp(mid.y, b.minY, b.maxY), Mth.clamp(mid.z, b.minZ, b.maxZ)));
    }

    private static void hurt(LivingEntity a, LivingEntity v, float percent) {
        v.invulnerableTime = 0;
        v.hurt(ModDamageTypes.punch(a), v.getMaxHealth() * percent / 100f);
    }

    /** It has no hold on them any more, and nothing has struck them. */
    private static void release(Move c, LivingEntity v) {
        c.down(v);
        if (!v.isAlive() || v.isRemoved()) return;
        CombatState s = CombatStates.get(v);
        if (s.is(CombatStateType.HITSTUN)) s.setType(CombatStateType.HITSTUN, 6);
        s.selfDirty = true;
        CombatSystem.playAbilityReaction(v, CombatAction.STUN_BODY);
    }

    private static void burst(LivingEntity a, Move c, Vec3 mid) {
        NetworkManager.sendSrBarrage(a, BURST, 0, -1);
        for (LivingEntity v : c.prey.keySet()) {
            c.down(v);
            if (!v.isAlive()) continue;
            hurt(a, v, CombatConfig.get().gojoU2BurstPercent);
            if (!v.isAlive()) continue;
            Vec3 d = middle(v).subtract(mid).multiply(1, 0, 1);
            // (from the very middle: away from him, each a little to another side)
            if (d.length() < 0.35) d = c.off.multiply(1, 0, 1).normalize().yRot((float) ((v.getId() % 7 - 3) * 0.3));
            CombatSystem.setVelocity(v, d.normalize().scale(OUT).add(0, UP, 0));
            SrRushSystem.falling(v);
            CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
        }
        c.prey.clear();
    }

    private static void end(LivingEntity a, Move c) {
        ACTIVE.remove(a);
        for (LivingEntity v : c.prey.keySet()) release(c, v);
        READY_AT.put(a, a.level().getGameTime() + CombatConfig.get().gojoU2CooldownTicks);
        NetworkManager.sendSrBarrage(a, END, cooldownLeft(a), -1);
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        Move c = ACTIVE.remove(event.getEntity());
        if (c != null) for (LivingEntity v : c.prey.keySet()) release(c, v);
        for (Move m : ACTIVE.values()) if (m.prey.remove(event.getEntity()) != null) m.down(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
        READY_AT.clear();
    }

    /** For the test run's log. */
    public static String debug(LivingEntity a) {
        Move c = ACTIVE.get(a);
        return c == null ? "-" : String.format(java.util.Locale.ROOT, "t=%d closing=%d off=%.2f,%.2f,%.2f prey=%d", c.ticks, c.closing, c.off.x, c.off.y, c.off.z, c.prey.size());
    }
}
