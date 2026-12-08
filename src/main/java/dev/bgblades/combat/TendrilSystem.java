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
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Ability 2 - Tendrils (key X, transformed): the arms thrust forward and black filaments shoot out of them along the
 * look. A body they reach within tendrilRange is pierced by their tips and stunned (no AI, no moves); nearer than
 * the range, it is pushed out to it. Held there tendrilHoldTicks, then the attacker turns round, still holding the
 * filaments, and swings the body over its head along a half circle round itself - always tendrilRange away, up in
 * the air too - and slams it into the ground in front of it. Server side; the clients follow through
 * {@link NetworkManager.TendrilMsg} (the filaments) and the usual action / hit messages.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class TendrilSystem {
    /** Phases sent to the clients. */
    public static final int CAST = 0, MISS = 1, PIERCE = 2, SLAM = 3, IMPACT = 4, END = 5,
    /** Smashed through a wall on the way (position, number of blocks): effects only. */
    SMASH = 6,
    /** The final: jerked in (YANK), the slow-motion kick (KICK), the arms ripped off (TEAR), back to normal speed,
     *  flying (RELEASE). */
    YANK = 7, KICK = 8, TEAR = 9, RELEASE = 10;

    private static final class Tendril {
        final LivingEntity attacker;
        LivingEntity target;
        int phase = CAST;
        int ticks;
        /** Where the filaments start (the chest) and which way they go, fixed when cast. */
        Vec3 origin, dir;
        double length;
        /** Pierced: the horizontal way from the attacker to the body, the radius now and the one it is pushed to. */
        Vec3 flat;
        double radius, goal, height;
        boolean pushed;
        int heldTicks;
        int broken;
        /** The move would kill: the final instead of the slam. */
        boolean lethal;
        double yankFrom;

        Tendril(LivingEntity attacker) {
            this.attacker = attacker;
        }
    }

    private static final Map<LivingEntity, Tendril> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Tendril> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private TendrilSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static boolean isHeld(LivingEntity e) {
        return HELD.containsKey(e);
    }

    /** Test hook: the ability ready again at once. */
    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    private static boolean armsOk(LivingEntity e) {
        LimbSystem.Limbs l = LimbSystem.get(e);
        return l == null || l.cut[LimbSystem.ARM_R] == LimbSystem.INTACT || l.cut[LimbSystem.ARM_L] == LimbSystem.INTACT;
    }

    // ================================================================== start
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || !armsOk(player) || ACTIVE.containsKey(player)
                || cooldownLeft(player) > 0 || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Tendril td = new Tendril(player);
        td.origin = player.position().add(0, player.getBbHeight() * 0.72, 0);
        td.dir = player.getLookAngle().normalize();
        ACTIVE.put(player, td);
        READY_AT.put(player, player.level().getGameTime() + cfg.tendrilCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.TENDRIL_CAST, -1);
        NetworkManager.sendTendril(player, null, CAST, cfg.tendrilCooldownTicks, td.dir, 0f);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Tendril td = ACTIVE.get(e);
        if (td == null) return;
        CombatConfig cfg = CombatConfig.get();
        td.ticks++;
        LivingEntity a = td.attacker;
        Vec3 v = a.getDeltaMovement();
        a.setDeltaMovement(0, Math.min(0, v.y), 0);

        CombatState as = CombatStates.get(a);
        if (!a.isAlive() || as.type().isIncapacitated() || LimbSystem.cannotFight(a) || !armsOk(a)) {
            finish(td, true);
            return;
        }
        switch (td.phase) {
            case CAST -> {
                if (td.ticks < cfg.tendrilStartup) return;
                extend(td, cfg);
            }
            case MISS -> {
                if (td.ticks >= cfg.tendrilRetractTicks + cfg.tendrilRecovery) finish(td, false);
            }
            case PIERCE -> {
                LivingEntity t = td.target;
                if (t == null || !t.isAlive() || t.isRemoved()) {
                    finish(td, true);
                    return;
                }
                if (td.lethal) {
                    place(t, a.position().add(td.flat.scale(td.radius)).add(0, td.height, 0), a);
                    if (td.ticks >= cfg.tendrilFinalStun) {
                        td.phase = YANK;
                        td.ticks = 0;
                        td.yankFrom = td.radius;
                        NetworkManager.sendAction(a, CombatAction.TENDRIL_YANK, -1);
                        NetworkManager.sendTendril(a, t, YANK, cooldownLeft(a), td.flat, (float) td.radius);
                    }
                    return;
                }
                if (!td.pushed) {
                    // pushed out along the filaments until it is at the full range (or a wall stops it)
                    double next = Math.min(td.goal, td.radius + cfg.tendrilPushSpeed);
                    Vec3 at = a.position().add(td.flat.scale(next)).add(0, td.height, 0);
                    if (fits(t, at)) {
                        td.radius = next;
                        place(t, at, a);
                    } else {
                        td.goal = td.radius;
                    }
                    if (td.radius >= td.goal - 1e-3) td.pushed = true;
                } else {
                    td.heldTicks++;
                    place(t, a.position().add(td.flat.scale(td.radius)).add(0, td.height, 0), a);
                    if (td.heldTicks >= cfg.tendrilHoldTicks) {
                        td.phase = SLAM;
                        td.ticks = 0;
                        NetworkManager.sendAction(a, CombatAction.TENDRIL_SLAM, -1);
                        NetworkManager.sendTendril(a, t, SLAM, cooldownLeft(a), td.flat, (float) td.radius);
                    }
                }
                if (!(t instanceof Player) && td.ticks % 20 == 10) CombatSystem.playReaction(t, CombatAction.TENDRIL_STUNNED);
            }
            case SLAM -> {
                LivingEntity t = td.target;
                if (t == null || !t.isAlive() || t.isRemoved()) {
                    finish(td, true);
                    return;
                }
                float u = Math.min(1f, td.ticks / (float) Math.max(1, cfg.tendrilSlamTicks));
                Vec3 at = arc(td, u);
                if (!fits(t, at)) {
                    // something in the way (a wall, a building, a ceiling): smashed through if it can be,
                    // otherwise the body is slammed into it
                    boolean ground = at.y - a.getY() < 1.0; // down at the landing: that is the ground, not a wall
                    if (ground || !smash(td, t, at, cfg)) {
                        impact(td, t, cfg);
                        return;
                    }
                }
                place(t, at, a);
                if (u >= 1f) impact(td, t, cfg);
            }
            case YANK -> {
                LivingEntity t = td.target;
                if (t == null || !t.isAlive() || t.isRemoved()) {
                    finish(td, true);
                    return;
                }
                // pulled in hard: slow off, fast at the end, a little off the ground
                float u = Math.min(1f, td.ticks / (float) Math.max(1, cfg.tendrilYankTicks));
                double r = td.yankFrom + (KICK_REACH - td.yankFrom) * u * u;
                Vec3 at = a.position().add(td.flat.scale(r)).add(0, td.height * (1 - u) + 0.25 * Math.sin(Math.PI * u), 0);
                if (fits(t, at)) place(t, at, a);
                td.radius = r;
                if (u >= 1f) {
                    td.phase = KICK;
                    td.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.TENDRIL_KICK, -1);
                    NetworkManager.sendTendril(a, t, KICK, cooldownLeft(a), td.flat, (float) td.radius);
                }
            }
            case KICK, TEAR -> {
                LivingEntity t = td.target;
                if (t == null || t.isRemoved()) {
                    finish(td, false);
                    return;
                }
                // slow motion: the body barely moves - before the foot lands it hangs there, after it drifts away
                int after = td.ticks - cfg.tendrilKickContact;
                double r = KICK_REACH + (after > 0 ? 0.07 * after : 0);
                double up = after > 0 ? 0.022 * after : 0;
                Vec3 at = a.position().add(td.flat.scale(r)).add(0, up, 0);
                if (fits(t, at)) place(t, at, a);
                if (td.ticks == cfg.tendrilKickContact) rip(td, t);
                if (td.ticks >= cfg.tendrilKickTicks) release(td, t, cfg);
            }
            case RELEASE -> {
                LivingEntity t = td.target;
                // dead once it is down (or after a while)
                if (t != null && t.isAlive() && ((td.ticks > 3 && t.onGround()) || td.ticks > 40)) kill(td, t);
                boolean done = t == null || !t.isAlive();
                if (done && td.ticks >= cfg.tendrilRetractTicks + cfg.tendrilRecovery) finish(td, false);
            }
            case IMPACT -> {
                if (td.ticks >= cfg.tendrilRetractTicks + cfg.tendrilRecovery) finish(td, false);
            }
            default -> finish(td, false);
        }
    }

    /** How the swing speeds up: slow off the ground, fast into it. */
    public static float ease(float u) {
        return u * u * (1.7f - 0.7f * u);
    }

    /**
     * On the half circle round the attacker: angle 0 = where it was held (in front), PI/2 = right over the
     * attacker's head, PI = on the ground on the other side. Always the same distance away.
     */
    private static Vec3 arc(Tendril td, float u) {
        double r = Math.sqrt(td.radius * td.radius + td.height * td.height);
        double th0 = Math.atan2(td.height, td.radius);
        double th = th0 + (Math.PI - th0) * ease(u);
        return td.attacker.position().add(td.flat.scale(r * Math.cos(th))).add(0, r * Math.sin(th), 0);
    }

    /** The filaments fly on: the first block or body along the way stops them. */
    private static void extend(Tendril td, CombatConfig cfg) {
        LivingEntity a = td.attacker;
        double from = td.length, to = Math.min(cfg.tendrilRange, td.length + cfg.tendrilSpeed);
        Vec3 p0 = td.origin.add(td.dir.scale(from)), p1 = td.origin.add(td.dir.scale(to));
        BlockHitResult bh = a.level().clip(new ClipContext(p0, p1, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        double blockAt = bh.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : from + bh.getLocation().distanceTo(p0);
        LivingEntity best = null;
        double bestAt = Double.MAX_VALUE;
        AABB box = new AABB(p0, p1).inflate(1.0);
        for (LivingEntity e : a.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != a && e.isAlive() && !e.isSpectator()
                && e.isAttackable() && !(e instanceof ArmorStand) && !(e instanceof Player p && p.isCreative())
                && !HELD.containsKey(e) && !ImpaleSystem.isHeld(e))) {
            Optional<Vec3> hit = e.getBoundingBox().inflate(0.6).clip(p0, p1); // forgiving: the filaments wave
            if (hit.isEmpty()) continue;
            double d = from + hit.get().distanceTo(p0);
            if (d < bestAt) {
                bestAt = d;
                best = e;
            }
        }
        if (best != null && bestAt <= blockAt) {
            pierce(td, best, cfg);
            return;
        }
        if (blockAt != Double.MAX_VALUE || to >= cfg.tendrilRange - 1e-6) {
            td.length = Math.min(to, blockAt);
            td.phase = MISS;
            td.ticks = 0;
            NetworkManager.sendAction(a, CombatAction.TENDRIL_RETRACT, -1);
            NetworkManager.sendTendril(a, null, MISS, cooldownLeft(a), td.dir, (float) td.length);
            return;
        }
        td.length = to;
    }

    private static void pierce(Tendril td, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = td.attacker;
        CombatState ts = CombatStates.get(t);
        if (ts.is(CombatStateType.BLOCKING) && BlockSystem.isInFront(t, a.position())) {
            // the guard turns the tips away: nothing caught
            if (ts.guard > 0) ts.guard = Math.max(0f, ts.guard - cfg.tendrilGuardDamage);
            NetworkManager.sendHit(a, t, HitKind.BLOCKED, t.position().add(0, t.getBbHeight() * 0.6, 0), null, CombatAction.TENDRIL_CAST, 0);
            td.length = t.distanceTo(a);
            td.phase = MISS;
            td.ticks = 0;
            NetworkManager.sendAction(a, CombatAction.TENDRIL_RETRACT, -1);
            NetworkManager.sendTendril(a, null, MISS, cooldownLeft(a), td.dir, (float) td.length);
            return;
        }
        td.target = t;
        td.phase = PIERCE;
        td.ticks = 0;
        HELD.put(t, td);
        Vec3 flat = new Vec3(t.getX() - a.getX(), 0, t.getZ() - a.getZ());
        double d = flat.length();
        if (d < 0.3) {
            flat = new Vec3(td.dir.x, 0, td.dir.z);
            if (flat.lengthSqr() < 1e-6) flat = new Vec3(0, 0, 1);
            d = 0.3;
        }
        td.flat = flat.normalize();
        td.radius = d;
        td.goal = Math.max(d, cfg.tendrilRange);
        td.height = t.getY() - a.getY();
        td.pushed = td.radius >= td.goal - 1e-3;
        // would the whole move (pierce + slam) kill it? Then the final instead of the slam
        td.lethal = cfg.tendrilFinalEnabled && t.getHealth() <= cfg.tendrilDamage + cfg.tendrilSlamDamage;
        t.invulnerableTime = 0;
        float first = td.lethal ? Math.min(cfg.tendrilDamage, Math.max(0f, t.getHealth() - 1f)) : cfg.tendrilDamage;
        if (first > 0) t.hurt(ModDamageTypes.punch(a), first);
        if (!t.isAlive()) {
            finish(td, true);
            return;
        }
        // stunned on the filaments: no attacks, no moves, its own animations overridden
        int hold = 20 * 6;
        ts.setType(CombatStateType.HITSTUN, hold);
        ts.blockHeld = false;
        ts.bufferedM1 = false;
        ts.attack = null;
        ts.selfDirty = true;
        t.setNoGravity(true);
        if (t instanceof Mob mob) MobControl.hold(mob);
        place(t, t.position(), a);
        CombatSystem.playReaction(t, CombatAction.TENDRIL_STUNNED);
        NetworkManager.sendAction(a, CombatAction.TENDRIL_HOLD, -1);
        NetworkManager.sendTendril(a, t, PIERCE, cooldownLeft(a), td.flat, (float) td.goal);
    }

    /**
     * The blocks the body would go through at 'at' are broken (dropping nothing), if all of them can be: not too
     * hard, the attacker allowed to break them, within the budget of the swing. False if it has to stop there.
     */
    private static boolean smash(Tendril td, LivingEntity t, Vec3 at, CombatConfig cfg) {
        if (!cfg.tendrilBreakBlocks || !(td.attacker instanceof ServerPlayer sp) || !sp.mayBuild()) return false;
        if (!(t.level() instanceof net.minecraft.server.level.ServerLevel level)) return false;
        AABB box = t.getBoundingBox().move(at.subtract(t.position())).inflate(0.35);
        java.util.List<net.minecraft.core.BlockPos> hit = new java.util.ArrayList<>();
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(
                Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            var st = level.getBlockState(p);
            if (st.isAir() || st.getCollisionShape(level, p).isEmpty()) continue;
            float hard = st.getDestroySpeed(level, p);
            if (hard < 0 || hard > cfg.tendrilBreakMaxHardness || !level.mayInteract(sp, p)) return false;
            hit.add(p.immutable());
        }
        if (hit.isEmpty()) return true;
        if (td.broken + hit.size() > cfg.tendrilBreakBudget) return false;
        for (net.minecraft.core.BlockPos p : hit) {
            if (net.minecraftforge.common.ForgeHooks.onBlockBreakEvent(level, sp.gameMode.getGameModeForPlayer(), sp, p) < 0) return false;
        }
        for (net.minecraft.core.BlockPos p : hit) level.destroyBlock(p, false, sp);
        td.broken += hit.size();
        NetworkManager.sendTendril(td.attacker, t, SMASH, cooldownLeft(td.attacker), at, hit.size());
        return fits(t, at);
    }

    /** How far in front the body is pulled to, for the kick. */
    private static final double KICK_REACH = 1.45;

    /** The foot lands: the filaments rip both arms off (one flies each way), the body folds round the kick. */
    private static void rip(Tendril td, LivingEntity t) {
        LivingEntity a = td.attacker;
        td.phase = TEAR;
        // the clients take the arms (they fly them along the filaments) before the cut reaches them
        NetworkManager.sendTendril(a, t, TEAR, cooldownLeft(a), td.flat, (float) td.radius);
        LimbSystem.forceCut(t, LimbSystem.ARM_R, LimbSystem.GONE);
        LimbSystem.forceCut(t, LimbSystem.ARM_L, LimbSystem.GONE);
        CombatSystem.playReaction(t, CombatAction.TENDRIL_KICKED);
    }

    /** Back to normal speed: it flies off the foot, knocked down; it dies when it lands. */
    private static void release(Tendril td, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = td.attacker;
        td.phase = RELEASE;
        td.ticks = 0;
        HELD.remove(t);
        t.setNoGravity(false);
        NetworkManager.sendTendril(a, t, RELEASE, cooldownLeft(a), td.flat, (float) td.radius);
        NetworkManager.sendAction(a, CombatAction.TENDRIL_RETRACT, -1);
        if (!t.isAlive()) return;
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.KNOCKDOWN, 60);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.fallOnLanding = true;
        ts.fallTicks = 60;
        ts.selfDirty = true;
        Vec3 vel = td.flat.scale(cfg.tendrilKickHorizontal).add(0, cfg.tendrilKickVertical, 0);
        CombatSystem.setVelocity(t, vel);
        if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        CombatSystem.playReaction(t, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(a, t, HitKind.FINISHER, t.position().add(0, t.getBbHeight() * 0.55, 0), CombatAction.BLAST_FLYING,
                CombatAction.TENDRIL_KICK, 0);
    }

    private static void kill(Tendril td, LivingEntity t) {
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(td.attacker), 10000f);
        if (t.isAlive()) t.hurt(t.damageSources().genericKill(), Float.MAX_VALUE);
    }

    private static boolean fits(LivingEntity t, Vec3 at) {
        AABB box = t.getBoundingBox().move(at.subtract(t.position())).deflate(0.05);
        return t.level().noCollision(t, box);
    }

    /** Moves the held body (players too), facing the attacker, no fall damage building up. */
    private static void place(LivingEntity t, Vec3 at, LivingEntity a) {
        Vec3 to = a.position().subtract(at);
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        t.setDeltaMovement(Vec3.ZERO);
        t.fallDistance = 0;
        if (t instanceof ServerPlayer sp) {
            sp.connection.teleport(at.x, at.y, at.z, yaw, sp.getXRot());
        } else {
            t.moveTo(at.x, at.y, at.z, yaw, t.getXRot());
            t.setYHeadRot(yaw);
            t.setYBodyRot(yaw);
            t.hurtMarked = true;
        }
    }

    /** Slammed into the ground: damage, knocked down on the spot, the ground breaks. */
    private static void impact(Tendril td, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = td.attacker;
        HELD.remove(t);
        t.setNoGravity(false);
        // down onto the ground under it (it may have been stopped in the air by something)
        Vec3 p = t.position();
        BlockHitResult down = t.level().clip(new ClipContext(p.add(0, 0.5, 0), p.add(0, -12, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, t));
        if (down.getType() != HitResult.Type.MISS && fits(t, down.getLocation())) place(t, down.getLocation(), a);
        td.phase = IMPACT;
        td.ticks = 0;
        NetworkManager.sendTendril(a, t, IMPACT, cooldownLeft(a), t.position(), (float) td.radius);
        NetworkManager.sendAction(a, CombatAction.TENDRIL_RETRACT, -1);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.tendrilSlamDamage);
        if (!t.isAlive()) return;
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.KNOCKDOWN, cfg.tendrilKnockdownTicks);
        ts.knockdownX = t.getX();
        ts.knockdownZ = t.getZ();
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        ts.attack = null;
        ts.selfDirty = true;
        CombatSystem.setVelocity(t, new Vec3(0, -0.4, 0));
        if (t instanceof Mob mob) mob.getNavigation().stop();
        CombatSystem.playKnockdown(t);
        NetworkManager.sendHit(a, t, HitKind.KNOCKDOWN, t.position().add(0, 0.3, 0), null, CombatAction.TENDRIL_SLAM, 0);
    }

    private static void finish(Tendril td, boolean dropped) {
        ACTIVE.remove(td.attacker);
        LivingEntity t = td.target;
        if (t != null && HELD.get(t) == td) {
            HELD.remove(t);
            t.setNoGravity(false);
            if (dropped && t.isAlive()) {
                CombatState ts = CombatStates.get(t);
                ts.setType(CombatStateType.HITSTUN, 10);
                ts.selfDirty = true;
            }
        }
        NetworkManager.sendTendril(td.attacker, t, END, cooldownLeft(td.attacker), Vec3.ZERO, 0f);
    }

    /** Held on the filaments: it cannot hit anybody. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getDirectEntity() instanceof LivingEntity src && HELD.containsKey(src)) event.setCanceled(true);
    }
}
