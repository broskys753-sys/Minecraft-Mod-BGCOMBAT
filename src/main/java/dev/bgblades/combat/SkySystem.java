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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 2 - sky skewer (key X, the blade demon; it replaced the tendrils). A rising kick sends the body in front
 * of him skyBlocksUp blocks straight up, stunned and tumbling; a moment after it hangs there he leaps at it and runs
 * it through with the right blade, carrying it skyRiseBlocks higher; there he spins on the spot, very fast, wrapped
 * in a black storm, for skySpinTicks; then he flings it at the ground the way he is looking - hard and fast - and
 * where it hits the ground breaks. It cannot be blocked. Server side; the owner's client drives his own leap and
 * rise; the clients get the phases through {@link NetworkManager.SkyMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SkySystem {
    /** Phases sent to the clients. */
    public static final int KICK = 0, LAUNCH = 1, HANG = 2, LEAP = 3, SKEWER = 4, SPIN = 5, THROW = 6, IMPACT = 7, LAND = 8,
            MISS = 9, END = 10,
    /**
     * The final (the slam would kill, both legs whole): just after the throw, still in the air, two filaments shot
     * into the falling body haul it back up to his feet (F_PULL), he draws his knees up (F_CHARGE) and drives both
     * feet down into it (F_STOMP), and it hits the ground (F_IMPACT).
     */
            F_PULL = 11, F_CHARGE = 12, F_STOMP = 13, F_IMPACT = 14,
    /** The final's film: the charge and the feet going into it in slow motion (F_CHARGE, F_STOMP), then at full speed it
     * is sent down (F_RELEASE). */
            F_RELEASE = 15;

    private static final class Sky {
        final LivingEntity owner;
        LivingEntity target;
        int phase = KICK;
        int ticks;
        Vec3 launchFrom = Vec3.ZERO;
        /** Ticks since it was kicked up (it keeps rising while he leaps at it). */
        int air;
        /** He could fly before (creative): left as it was at the end. */
        boolean couldFly;
        boolean flightGiven;
        /** The final: the body thrown, and where the filaments caught it. */
        boolean fin;
        /** Decided at the kick: the whole move would kill it - it is kept alive (at 1) in the air for the final. */
        boolean lethal;
        LivingEntity finTarget;
        Vec3 finFrom;

        Sky(LivingEntity owner) {
            this.owner = owner;
        }
    }

    /** A body flung at the ground: where it hits, the ground breaks. */
    private static final class Thrown {
        final LivingEntity by;
        final boolean fin;
        int ticks;
        /** The final's fall, run exactly (the same sum as the clients'): from where, to what ground, landing when. */
        Vec3 from;
        double groundY;
        int landTick;

        Thrown(LivingEntity by) {
            this(by, false);
        }

        Thrown(LivingEntity by, boolean fin) {
            this.by = by;
            this.fin = fin;
        }
    }

    private static final Map<LivingEntity, Sky> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Sky> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Thrown> THROWN = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    /** No fall damage for the owner until he is back on the ground (and a moment). */
    private static final Map<LivingEntity, Long> NO_FALL_UNTIL = new WeakHashMap<>();

    private SkySystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static boolean isHeld(LivingEntity e) {
        return HELD.containsKey(e);
    }

    public static int phaseOf(LivingEntity e) {
        Sky c = ACTIVE.get(e);
        return c == null ? -1 : c.phase;
    }

    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    private static Vec3 facing(LivingEntity a) {
        float yaw = a.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 right(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    /** The spin's angle (radians) after t ticks of it: one turn every skySpinTurnTicks, to the left seen from above. */
    public static double spinAngle(float t, CombatConfig cfg) {
        return t / Math.max(1f, cfg.skySpinTurnTicks) * Math.PI * 2.0;
    }

    /** On its way up from the kick: fast at first, slowing to the top (skyBlocksUp over skyLaunchTicks), then hanging. */
    private static Vec3 airSpot(Sky c, CombatConfig cfg) {
        float k = Mth.clamp(c.air / (float) cfg.skyLaunchTicks, 0f, 1f);
        float up = 1f - (1f - k) * (1f - k);
        return c.launchFrom.add(0, cfg.skyBlocksUp * up, 0);
    }

    /** Height of the hips over the feet: the spin's pivot (the animations turn round the root joint, there). */
    public static final double PIVOT = 0.764;

    /**
     * Where the body on the blade has its feet: ahead, a little to the right, the arm's height - turned with him head
     * over heels round the side (X) axis through his hips by spin (a forward somersault: ahead goes down, then
     * behind, then up). Its own animation turns it round its own hips at the same rate, so it stays on the blade.
     */
    public static Vec3 bladeSpot(Vec3 owner, Vec3 f, double spin, CombatConfig cfg) {
        double c = Math.cos(spin), s = Math.sin(spin);
        double fwd = cfg.skyHoldForward * c + cfg.skyHoldLift * s;
        double up = cfg.skyHoldLift * c - cfg.skyHoldForward * s;
        return owner.add(f.scale(fwd)).add(right(f).scale(cfg.skyHoldRight)).add(0, up, 0);
    }

    /** Point at angle ang of the spin's wheel (0 = straight up, growing the way it turns: up, ahead, down, behind). */
    public static Vec3 wheel(Vec3 f, double ang) {
        return new Vec3(f.x * Math.sin(ang), Math.cos(ang), f.z * Math.sin(ang));
    }

    // ================================================================== start
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        // both arms: the kick, then the right blade through it and the left for the throw
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || !LimbSystem.pairIntact(player, LimbSystem.ARM_R)
                || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG)) || !player.onGround()) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Sky(player));
        READY_AT.put(player, player.level().getGameTime() + cfg.skyCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.SKY_KICK, -1);
        NetworkManager.sendSky(player, null, KICK, cfg.skyCooldownTicks);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        CombatConfig cfg = CombatConfig.get();
        Thrown th = THROWN.get(e);
        if (th != null) tickThrown(e, th, cfg);
        Sky c = ACTIVE.get(e);
        if (c == null) return;
        c.ticks++;
        LivingEntity a = c.owner;
        a.fallDistance = 0;
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            finish(c);
            return;
        }
        switch (c.phase) {
            case KICK -> {
                if (CombatStates.get(a).type().isIncapacitated()) {
                    finish(c);
                    return;
                }
                if (c.ticks == cfg.skyKickHitTick) kick(c, cfg);
                else if (c.ticks > cfg.skyKickHitTick && c.target == null && c.ticks >= cfg.skyKickTicks) finish(c);
            }
            case MISS -> {
                if (c.ticks >= cfg.skyKickTicks - cfg.skyKickHitTick) finish(c);
            }
            case LAUNCH -> {
                if (!alive(c.target)) {
                    finish(c);
                    return;
                }
                // straight up, fast at first and slowing to the top
                c.air++;
                setHeld(c.target, airSpot(c, cfg), a, false);
                // into position under it, then a moment's wait
                if (c.ticks == cfg.skyReadyTick) NetworkManager.sendAction(a, CombatAction.SKY_READY, -1);
                if (c.ticks >= cfg.skyLeapDelay) {
                    // then he hurls himself at it
                    giveFlight(c);
                    next(c, LEAP);
                    NetworkManager.sendAction(a, CombatAction.SKY_LEAP, -1);
                    NetworkManager.sendSky(a, c.target, LEAP, cooldownLeft(a));
                }
            }
            case HANG -> {
                if (!alive(c.target)) {
                    finish(c);
                    return;
                }
                setHeld(c.target, c.launchFrom.add(0, cfg.skyBlocksUp, 0), a, false);
                if (c.ticks >= cfg.skyHangTicks) {
                    giveFlight(c);
                    next(c, LEAP);
                    NetworkManager.sendAction(a, CombatAction.SKY_LEAP, -1);
                    NetworkManager.sendSky(a, c.target, LEAP, cooldownLeft(a));
                }
            }
            case LEAP -> {
                if (!alive(c.target)) {
                    finish(c);
                    return;
                }
                LivingEntity t = c.target;
                c.air++;
                setHeld(t, airSpot(c, cfg), a, false);
                if (a.distanceTo(t) <= cfg.skyReach || c.ticks >= cfg.skyLeapMaxTicks) skewer(c, cfg);
            }
            case SKEWER, SPIN -> {
                if (!alive(c.target)) {
                    finish(c);
                    return;
                }
                double spin = c.phase == SPIN ? spinAngle(c.ticks, cfg) : 0.0;
                // facing him all the way round (the turn is head over heels, not round)
                setHeld(c.target, bladeSpot(a.position(), facing(a), spin, cfg), a.getYRot() + 180f);
                if (c.phase == SKEWER && c.ticks >= cfg.skyRiseTicks) {
                    next(c, SPIN);
                    NetworkManager.sendAction(a, CombatAction.SKY_SPIN, -1);
                    NetworkManager.sendSky(a, c.target, SPIN, cooldownLeft(a));
                    CombatSystem.playAbilityReaction(c.target, CombatAction.SKY_WHIRLED);
                } else if (c.phase == SPIN) {
                    if (c.ticks % cfg.skySpinHurtEvery == 0) hurtKept(c, c.target, a, cfg.skySpinDamage);
                    if (c.ticks >= cfg.skySpinTicks) fling(c, cfg);
                }
            }
            case F_PULL -> {
                LivingEntity t = c.target;
                if (!alive(t)) {
                    c.fin = false;
                    next(c, THROW);
                    return;
                }
                // hauled up on the filaments to just under his feet
                float k = Mth.clamp(c.ticks / (float) cfg.skyFinalPullTicks, 0f, 1f);
                k = k * k * (3f - 2f * k);
                setHeld(t, c.finFrom.lerp(underFeet(a, t, 0), k), a.getYRot() + 180f);
                if (c.ticks >= cfg.skyFinalPullTicks) {
                    // the film starts: slow motion
                    next(c, F_CHARGE);
                    NetworkManager.sendAction(a, CombatAction.SKY_F_CHARGE_SLOW, -1);
                    NetworkManager.sendSky(a, t, F_CHARGE, cooldownLeft(a));
                    CombatSystem.playAbilityReaction(t, CombatAction.SKY_F_STRUNG_SLOW);
                }
            }
            case F_CHARGE -> {
                LivingEntity t = c.target;
                if (!alive(t)) {
                    c.fin = false;
                    next(c, THROW);
                    return;
                }
                // the knees drawn up: it comes up with the feet
                float k = Mth.clamp(c.ticks / (float) cfg.skyFinalChargeTicks, 0f, 1f);
                setHeld(t, underFeet(a, t, 0.55 * k), a.getYRot() + 180f);
                if (c.ticks >= cfg.skyFinalChargeTicks) stomp(c, cfg);
            }
            case F_STOMP -> {
                LivingEntity t = c.target;
                if (!alive(t)) {
                    c.fin = false;
                    next(c, THROW);
                    return;
                }
                // the feet going into it, slowly: it is pushed down a block
                float k = Mth.clamp(c.ticks / (float) cfg.skyFinalContactTicks, 0f, 1f);
                setHeld(t, underFeet(a, t, 0.55 - 1.0 * k), a.getYRot() + 180f);
                if (c.ticks >= cfg.skyFinalContactTicks) release(c, cfg);
            }
            case THROW, F_RELEASE -> {
                if (c.phase == THROW && c.fin && c.ticks >= cfg.skyFinalPullDelay) {
                    finalPull(c, cfg);
                    return;
                }
                // falling back down: done when he is on the ground again
                if (a.onGround() && c.ticks > 3) {
                    next(c, LAND);
                    NetworkManager.sendAction(a, CombatAction.SKY_LAND, -1);
                    NetworkManager.sendSky(a, null, LAND, cooldownLeft(a));
                } else if (c.ticks > 100) finish(c);
            }
            case LAND -> {
                if (c.ticks >= cfg.skyLandTicks) finish(c);
            }
            default -> finish(c);
        }
    }

    private static void next(Sky c, int phase) {
        c.phase = phase;
        c.ticks = 0;
    }

    private static boolean alive(LivingEntity e) {
        return e != null && e.isAlive() && !e.isRemoved();
    }

    /** A hurt of the move before the slam: if the move is lethal, it never takes the body below 1 (the final kills it). */
    private static void hurtKept(Sky c, LivingEntity t, LivingEntity a, float amount) {
        if (c.lethal) {
            float room = t.getHealth() + t.getAbsorptionAmount() - 1f;
            if (room <= 0f) {
                // nothing left to take: the blow lands, it is kept at 1
                t.invulnerableTime = 0;
                t.hurt(ModDamageTypes.punch(a), 0.0001f);
                if (t.getHealth() < 1f) t.setHealth(1f);
                return;
            }
            amount = Math.min(amount, room);
        }
        hurt(t, a, amount);
        if (c.lethal && t.isAlive() && t.getHealth() < 1f) t.setHealth(1f);
    }

    private static void hurt(LivingEntity t, LivingEntity a, float amount) {
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), amount);
    }

    /** The rising kick lands: the nearest body in front of him, sent straight up. */
    private static void kick(Sky c, CombatConfig cfg) {
        LivingEntity a = c.owner;
        Vec3 f = facing(a);
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(cfg.skyKickRange + 1),
                e -> e != a && e.isAlive() && e.isAttackable() && !e.isSpectator() && !(e instanceof Player p && p.isCreative()))) {
            Vec3 d = e.position().subtract(a.position());
            double dist = Math.sqrt(d.x * d.x + d.z * d.z);
            if (dist > cfg.skyKickRange || Math.abs(d.y) > 1.6) continue;
            if (dist > 0.3 && (d.x * f.x + d.z * f.z) / dist < 0.45) continue;
            if (isTaken(e)) continue;
            if (dist < bestD) {
                bestD = dist;
                best = e;
            }
        }
        if (best == null) {
            next(c, MISS);
            NetworkManager.sendSky(a, null, MISS, cooldownLeft(a));
            // a miss costs less
            READY_AT.put(a, a.level().getGameTime() + cfg.skyCooldownTicks / 3);
            return;
        }
        LivingEntity t = best;
        c.target = t;
        HELD.put(t, c);
        c.launchFrom = t.position().add(f.scale(0.4));
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, 20 * 12);
        ts.fallOnLanding = false;
        ts.knockdownOnLand = false;
        ts.blockHeld = false;
        ts.attack = null;
        ts.selfDirty = true;
        t.setNoGravity(true);
        if (t instanceof Mob mob) MobControl.hold(mob);
        // would the whole move (the kick, the skewer, the spin's hurts, the slam) kill it? then the final: nothing
        // before the slam may kill it (it is kept at 1), so it dies only at the end of the final, on the ground
        int spinHurts = cfg.skySpinTicks / Math.max(1, cfg.skySpinHurtEvery);
        c.lethal = cfg.skyFinal && LimbSystem.pairIntact(a, LimbSystem.LEG_R)
                && t.getHealth() + t.getAbsorptionAmount() <= cfg.skyKickDamage + cfg.skySkewerDamage + cfg.skySpinDamage * spinHurts + cfg.skySlamDamage;
        hurtKept(c, t, a, cfg.skyKickDamage);
        if (alive(t)) CombatSystem.playAbilityReaction(t, CombatAction.SKY_TUMBLE);
        next(c, LAUNCH);
        NetworkManager.sendSky(a, t, LAUNCH, cooldownLeft(a));
    }

    private static boolean isTaken(LivingEntity e) {
        return HELD.containsKey(e) || ImpaleSystem.isHeld(e) || TendrilSystem.isHeld(e) || RushSystem.isHeld(e) || CounterSystem.isHeld(e) || ShadowSlashSystem.isHeld(e) || ForestSystem.isHeld(e) || FlurrySystem.isHeld(e) || MkStrikeSystem.isHeld(e);
    }

    /** He reached it: run through on the right blade (if the leap fell short, he is set there). */
    private static void skewer(Sky c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        if (a.distanceTo(t) > cfg.skyReach + 0.5 && a instanceof ServerPlayer sp) {
            Vec3 to = t.position().subtract(a.position());
            Vec3 flat = new Vec3(to.x, 0, to.z);
            flat = flat.lengthSqr() < 1e-4 ? facing(a) : flat.normalize();
            Vec3 at = t.position().subtract(flat.scale(cfg.skyHoldForward)).subtract(0, cfg.skyHoldLift, 0);
            float yaw = (float) (Mth.atan2(flat.z, flat.x) * Mth.RAD_TO_DEG) - 90f;
            sp.connection.teleport(at.x, at.y, at.z, yaw, sp.getXRot());
        }
        hurtKept(c, t, a, cfg.skySkewerDamage);
        next(c, SKEWER);
        NetworkManager.sendAction(a, CombatAction.SKY_SKEWER, -1);
        NetworkManager.sendSky(a, t, SKEWER, cooldownLeft(a));
        if (alive(t)) CombatSystem.playAbilityReaction(t, CombatAction.RUSH_IMPALED);
    }

    /** Off the blade, flung at the ground the way he looks: hard and fast. */
    private static void fling(Sky c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        // the final: the slam would kill it, and he has both legs to stomp with
        c.fin = cfg.skyFinal && LimbSystem.pairIntact(a, LimbSystem.LEG_R)
                && (c.lethal || t.getHealth() + t.getAbsorptionAmount() <= cfg.skySlamDamage);
        c.finTarget = t;
        HELD.remove(t);
        c.target = null;
        t.setNoGravity(false);
        // always straight down under him: what sideways speed it takes to land right below his feet
        double drop = Math.max(1.0, t.getY() - groundBelow(t));
        double fallTicks = Math.max(2.0, drop / cfg.skyThrowDown);
        Vec3 toUnder = new Vec3(a.getX() - t.getX(), 0, a.getZ() - t.getZ());
        Vec3 v = toUnder.scale(1.3 / fallTicks).add(0, -cfg.skyThrowDown, 0);
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.KNOCKDOWN, 80);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.fallOnLanding = true; ts.quietLanding = false;
        ts.fallTicks = 60;
        ts.selfDirty = true;
        CombatSystem.setVelocity(t, v);
        if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        CombatSystem.playAbilityReaction(t, CombatAction.BLAST_FLYING);
        THROWN.put(t, new Thrown(a));
        next(c, THROW);
        NetworkManager.sendAction(a, CombatAction.SKY_THROW, -1);
        NetworkManager.sendSky(a, t, THROW, cooldownLeft(a));
    }

    /** The ground's height under a body (up to 64 blocks down). */
    private static double groundBelow(LivingEntity t) {
        net.minecraft.core.BlockPos.MutableBlockPos b = new net.minecraft.core.BlockPos.MutableBlockPos();
        int x = Mth.floor(t.getX()), z = Mth.floor(t.getZ()), y0 = Mth.floor(t.getY());
        for (int y = y0; y > y0 - 64; y--) {
            b.set(x, y, z);
            if (!t.level().getBlockState(b).getCollisionShape(t.level(), b).isEmpty()) return y + 1;
        }
        return t.getY() - 10;
    }

    /**
     * Lying flat on its back just under his feet (the final): its hips a little behind his, the body along his
     * facing (its head ahead of him), the body's underside 1 block under his soles; raised by lift.
     */
    private static Vec3 underFeet(LivingEntity a, LivingEntity t, double lift) {
        return a.position().add(facing(a).scale(-0.1)).add(0, -PIVOT - 0.35 + lift, 0);
    }

    /** The final: two filaments into the falling body, and it is hauled back up. */
    private static void finalPull(Sky c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.finTarget;
        if (!alive(t)) {
            c.fin = false;
            return;
        }
        THROWN.remove(t);
        HELD.put(t, c);
        c.target = t;
        c.finFrom = t.position();
        t.setNoGravity(true);
        t.setDeltaMovement(Vec3.ZERO);
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, cfg.skyFinalPullTicks + cfg.skyFinalChargeTicks + 40);
        ts.selfDirty = true;
        next(c, F_PULL);
        NetworkManager.sendAction(a, CombatAction.SKY_F_PULL, -1);
        NetworkManager.sendSky(a, t, F_PULL, cooldownLeft(a));
        CombatSystem.playAbilityReaction(t, CombatAction.SKY_F_STRUNG);
    }

    /** Both feet driven down into it, in slow motion: still held, pushed down. */
    private static void stomp(Sky c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        next(c, F_STOMP);
        NetworkManager.sendAction(a, CombatAction.SKY_F_STOMP_SLOW, -1);
        NetworkManager.sendSky(a, t, F_STOMP, cooldownLeft(a));
    }

    /** The slow motion ends: sent straight at the ground, hard. */
    private static void release(Sky c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        HELD.remove(t);
        c.target = null;
        t.setNoGravity(false);
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.KNOCKDOWN, 80);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.fallOnLanding = true; ts.quietLanding = false;
        ts.fallTicks = 60;
        ts.selfDirty = true;
        CombatSystem.playAbilityReaction(t, CombatAction.SKY_F_STRUNG);
        // the fall is run here tick by tick (not left to physics): it lands on the very tick the clients see it land,
        // and dies there
        Thrown th = new Thrown(a, true);
        th.from = underFeet(a, t, 0.55 - 1.0);
        th.groundY = groundBelow(t);
        th.landTick = Math.max(1, (int) Math.ceil((th.from.y - th.groundY) / cfg.skyFinalStompSpeed));
        t.setNoGravity(true);
        THROWN.put(t, th);
        next(c, F_RELEASE);
        NetworkManager.sendSky(a, t, F_RELEASE, cooldownLeft(a));
    }

    /** A body flung down: kept fast on the way, and where it hits the ground, the ground breaks. */
    private static void tickThrown(LivingEntity t, Thrown th, CombatConfig cfg) {
        th.ticks++;
        t.fallDistance = 0;
        if (th.fin && th.from != null) {
            double y = Math.max(th.groundY, th.from.y - cfg.skyFinalStompSpeed * th.ticks);
            if (t instanceof ServerPlayer sp) sp.connection.teleport(th.from.x, y, th.from.z, sp.getYRot(), sp.getXRot());
            else {
                t.moveTo(th.from.x, y, th.from.z, t.getYRot(), t.getXRot());
                t.hurtMarked = true;
            }
            t.setDeltaMovement(Vec3.ZERO);
            if (th.ticks < th.landTick && t.isAlive()) return;
            // smashed into the ground: dead on the spot
            THROWN.remove(t);
            t.setNoGravity(false);
            if (!t.isAlive()) return;
            NetworkManager.sendSky(th.by, t, F_IMPACT, cooldownLeft(th.by));
            CombatStates.get(t).invulnerableUntil = 0;
            t.invulnerableTime = 0;
            hurt(t, th.by, Math.max(cfg.skySlamDamage, t.getHealth() + t.getAbsorptionAmount() + 100f));
            if (t.isAlive()) t.kill();
            return;
        }
        if (t.onGround() || t.verticalCollision || th.ticks > 60 || !t.isAlive()) {
            THROWN.remove(t);
            if (!t.isAlive()) return;
            if (th.fin) {
                // the final: smashed into the ground
                NetworkManager.sendSky(th.by, t, F_IMPACT, cooldownLeft(th.by));
                hurt(t, th.by, Math.max(cfg.skySlamDamage, t.getHealth() + t.getAbsorptionAmount() + 100f));
                if (t.isAlive()) t.kill();
                return;
            }
            hurt(t, th.by, cfg.skySlamDamage);
            NetworkManager.sendSky(th.by, t, IMPACT, cooldownLeft(th.by));
            if (t.isAlive()) CombatSystem.playKnockdown(t);
        } else if (th.ticks < 30) {
            // nothing slows it down on the way
            Vec3 v = t.getDeltaMovement();
            double down = th.fin ? cfg.skyFinalStompSpeed : cfg.skyThrowDown;
            if (v.y > -down) t.setDeltaMovement(v.x, Math.min(v.y, -down * 0.9), v.z);
            t.hurtMarked = true;
        }
    }

    private static void setHeld(LivingEntity t, Vec3 at, float yaw) {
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

    private static void setHeld(LivingEntity t, Vec3 at, LivingEntity a, boolean faceOwner) {
        t.setDeltaMovement(Vec3.ZERO);
        t.fallDistance = 0;
        float yaw;
        if (faceOwner) {
            Vec3 to = a.position().subtract(at);
            yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        } else yaw = t.getYRot();
        if (t instanceof ServerPlayer sp) {
            sp.connection.teleport(at.x, at.y, at.z, yaw, sp.getXRot());
        } else {
            t.moveTo(at.x, at.y, at.z, yaw, t.getXRot());
            t.setYHeadRot(yaw);
            t.setYBodyRot(yaw);
            t.hurtMarked = true;
        }
    }

    /** Up in the air for a long while: the server must not take him for a flyer and throw him out. */
    private static void giveFlight(Sky c) {
        if (c.owner instanceof ServerPlayer sp && !c.flightGiven) {
            c.couldFly = sp.getAbilities().mayfly;
            sp.getAbilities().mayfly = true;
            sp.onUpdateAbilities();
            c.flightGiven = true;
        }
    }

    private static void finish(Sky c) {
        ACTIVE.remove(c.owner);
        LivingEntity t = c.target;
        if (t != null && HELD.get(t) == c) {
            HELD.remove(t);
            t.setNoGravity(false);
            if (t.isAlive()) {
                CombatState ts = CombatStates.get(t);
                ts.setType(CombatStateType.HITSTUN, 8);
                ts.selfDirty = true;
            }
        }
        if (c.flightGiven && c.owner instanceof ServerPlayer sp) {
            sp.getAbilities().mayfly = c.couldFly || sp.isCreative() || sp.isSpectator();
            sp.getAbilities().flying = sp.getAbilities().flying && sp.getAbilities().mayfly;
            sp.onUpdateAbilities();
        }
        NO_FALL_UNTIL.put(c.owner, c.owner.level().getGameTime() + 40);
        NetworkManager.sendSky(c.owner, null, END, cooldownLeft(c.owner));
    }

    /** No fall damage for him from the move, nor for the body flung down (its landing is the slam). */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Long until = NO_FALL_UNTIL.get(e);
        if (ACTIVE.containsKey(e) || HELD.containsKey(e) || THROWN.containsKey(e)
                || (until != null && e.level().getGameTime() <= until)) event.setCanceled(true);
    }
}
