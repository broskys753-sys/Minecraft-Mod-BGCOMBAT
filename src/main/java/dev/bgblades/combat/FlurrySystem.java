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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 4 - blade flurry (key G, the blade demon; it replaced the garden of blades). He throws both arms out and
 * the black filaments shoot out of his forearms at the body ahead (up to flurryRange); they bite, and he hauls it in
 * to just in front of him. Then six fast cuts, each wound up and struck - down across from the right, from the left,
 * flat from the right, from the left, a full turn with both blades out, both crossed high and torn down apart - and to
 * finish, both blades torn up together in one rising cut that throws it up and away. If that last cut kills, it splits
 * the body in two from below. It cannot be blocked. Server side; the clients get the phases through
 * {@link NetworkManager.FlurryMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class FlurrySystem {
    /** Phases sent to the clients (CUT carries the cut's number). */
    public static final int SHOOT = 0, LATCH = 1, MISS = 2, COMBO = 3, CUT = 4, FINISH = 5, FINAL_CUT = 6, SPLIT = 7, END = 8;
    /** Ticks of fl_combo at which the six cuts land. */
    public static final int[] CUTS = {3, 7, 11, 15, 20, 25};

    private static final class Flurry {
        final LivingEntity owner;
        LivingEntity target;
        int phase = SHOOT;
        int ticks;
        /** When the filaments reach it (ticks of SHOOT). */
        int reachAt = -1;
        Vec3 pullFrom;

        Flurry(LivingEntity owner) {
            this.owner = owner;
        }
    }

    private static final Map<LivingEntity, Flurry> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Flurry> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> NO_FALL_UNTIL = new WeakHashMap<>();

    private FlurrySystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static boolean isHeld(LivingEntity e) {
        return HELD.containsKey(e);
    }

    public static int phaseOf(LivingEntity e) {
        Flurry f = ACTIVE.get(e);
        return f == null ? -1 : f.phase;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    private static boolean taken(LivingEntity e) {
        return HELD.containsKey(e) || ImpaleSystem.isHeld(e) || TendrilSystem.isHeld(e) || RushSystem.isHeld(e)
                || CounterSystem.isHeld(e) || ShadowSlashSystem.isHeld(e) || SkySystem.isHeld(e) || ForestSystem.isHeld(e) || MkStrikeSystem.isHeld(e);
    }

    /** Asked for by the key: both arms (both filaments, both blades). */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || !LimbSystem.pairIntact(player, LimbSystem.ARM_R)
                || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Flurry(player));
        READY_AT.put(player, player.level().getGameTime() + cfg.flurryCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.FL_SHOOT, -1);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Flurry f = ACTIVE.get(e);
        if (f == null) return;
        CombatConfig cfg = CombatConfig.get();
        f.ticks++;
        LivingEntity a = f.owner;
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            finish(f);
            return;
        }
        if (f.target != null && (!f.target.isAlive() || f.target.isRemoved()) && f.phase != FINISH) {
            finish(f);
            return;
        }
        switch (f.phase) {
            case SHOOT -> {
                if (f.ticks == cfg.flurryShootTick) shoot(f, cfg);
                if (f.target != null && f.reachAt >= 0 && f.ticks >= f.reachAt) latch(f, cfg);
            }
            case MISS -> {
                if (f.ticks >= cfg.flurryMissTicks) finish(f);
            }
            case LATCH -> {
                // hauled in to just in front of him
                float k = Mth.clamp(f.ticks / (float) cfg.flurryPullTicks, 0f, 1f);
                k = k * k * (3f - 2f * k);
                Vec3 spot = front(a, cfg);
                hold(f.target, f.pullFrom.lerp(spot, k), a);
                if (f.ticks >= cfg.flurryPullTicks + 2) {
                    f.phase = COMBO;
                    f.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.FL_COMBO, -1);
                    NetworkManager.sendFlurry(a, f.target, COMBO, 0, cooldownLeft(a));
                }
            }
            case COMBO -> {
                hold(f.target, front(a, cfg), a);
                for (int i = 0; i < CUTS.length; i++) {
                    if (f.ticks != CUTS[i]) continue;
                    hurt(f.target, a, cfg.flurryCutDamage);
                    if (f.target.isAlive()) CombatSystem.playAbilityReaction(f.target, i % 2 == 0 ? CombatAction.HIT_REACT_1 : CombatAction.HIT_REACT_2);
                    NetworkManager.sendFlurry(a, f.target, CUT, i, cooldownLeft(a));
                }
                if (!f.target.isAlive()) {
                    finish(f);
                    return;
                }
                if (f.ticks >= 30) {
                    f.phase = FINISH;
                    f.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.FL_FINISH, -1);
                    NetworkManager.sendFlurry(a, f.target, FINISH, 0, cooldownLeft(a));
                }
            }
            case FINISH -> {
                if (f.ticks < cfg.flurryFinishHitTick && f.target != null) hold(f.target, front(a, cfg), a);
                if (f.ticks == cfg.flurryFinishHitTick && f.target != null) finalCut(f, cfg);
                if (f.ticks >= 16) finish(f);
            }
            default -> { }
        }
    }

    private static Vec3 look(LivingEntity a) {
        float yaw = a.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 front(LivingEntity a, CombatConfig cfg) {
        return a.position().add(look(a).scale(cfg.flurryHoldForward));
    }

    /** The filaments go: at the nearest body ahead in reach and in sight, or at nothing. */
    private static void shoot(Flurry f, CombatConfig cfg) {
        LivingEntity a = f.owner;
        Vec3 eye = a.getEyePosition(), lookV = a.getLookAngle();
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity t : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(cfg.flurryRange),
                t -> t != a && t.isAlive() && t.isAttackable() && !t.isSpectator() && !(t instanceof Player p && p.isCreative()))) {
            if (taken(t)) continue;
            Vec3 c = t.position().add(0, t.getBbHeight() * 0.55, 0);
            Vec3 d = c.subtract(eye);
            double dist = d.length();
            if (dist > cfg.flurryRange || dist < 0.1) continue;
            if (d.scale(1 / dist).dot(lookV) < cfg.flurryAimDot) continue;
            if (a.level().clip(new ClipContext(eye, c, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a)).getType() != HitResult.Type.MISS) continue;
            if (dist < bestD) {
                bestD = dist;
                best = t;
            }
        }
        if (best == null) {
            f.phase = MISS;
            f.ticks = 0;
            READY_AT.put(a, a.level().getGameTime() + cfg.flurryCooldownTicks / 3);
            NetworkManager.sendFlurry(a, null, MISS, 0, cooldownLeft(a));
            return;
        }
        f.target = best;
        f.reachAt = f.ticks + Math.max(1, (int) Math.ceil(bestD / cfg.flurryShootSpeed));
        NetworkManager.sendFlurry(a, best, SHOOT, f.reachAt - f.ticks, cooldownLeft(a));
    }

    /** The claws bite: stunned, held, hauled in. */
    private static void latch(Flurry f, CombatConfig cfg) {
        LivingEntity a = f.owner, t = f.target;
        f.phase = LATCH;
        f.ticks = 0;
        f.pullFrom = t.position();
        HELD.put(t, f);
        t.setNoGravity(true);
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, cfg.flurryPullTicks + 60);
        ts.selfDirty = true;
        hurt(t, a, cfg.flurryLatchDamage);
        if (t.isAlive()) CombatSystem.playAbilityReaction(t, CombatAction.HIT_REACT_1);
        NetworkManager.sendAction(a, CombatAction.FL_PULL, -1);
        NetworkManager.sendFlurry(a, t, LATCH, 0, cooldownLeft(a));
    }

    /** The rising cut: thrown up and away - or, if it kills, split in two from below. */
    private static void finalCut(Flurry f, CombatConfig cfg) {
        LivingEntity a = f.owner, t = f.target;
        HELD.remove(t);
        t.setNoGravity(false);
        hurt(t, a, cfg.flurryFinishDamage);
        if (!t.isAlive() || t.getHealth() <= 1.0f) {
            NetworkManager.sendFlurry(a, t, SPLIT, 0, cooldownLeft(a));
            if (t.isAlive()) t.kill();
            f.target = null;
            return;
        }
        NetworkManager.sendFlurry(a, t, FINAL_CUT, 0, cooldownLeft(a));
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.KNOCKDOWN, 60);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.fallOnLanding = true; ts.quietLanding = false;
        ts.fallTicks = 50;
        ts.selfDirty = true;
        CombatSystem.setVelocity(t, look(a).scale(cfg.flurryLaunchBack).add(0, cfg.flurryLaunchUp, 0));
        if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        CombatSystem.playAbilityReaction(t, CombatAction.BLAST_FLYING);
        NO_FALL_UNTIL.put(t, t.level().getGameTime() + 60);
        f.target = null;
    }

    private static void hold(LivingEntity t, Vec3 at, LivingEntity a) {
        if (t == null || !t.isAlive()) return;
        t.setDeltaMovement(Vec3.ZERO);
        t.fallDistance = 0;
        float yaw = a.getYRot() + 180f;
        if (t instanceof Mob mob) MobControl.hold(mob);
        if (t instanceof ServerPlayer sp) {
            if (sp.position().distanceToSqr(at) > 0.01) sp.connection.teleport(at.x, at.y, at.z, yaw, sp.getXRot());
        } else {
            t.moveTo(at.x, at.y, at.z, yaw, t.getXRot());
            t.setYHeadRot(yaw);
            t.setYBodyRot(yaw);
            t.hurtMarked = true;
        }
    }

    private static void hurt(LivingEntity t, LivingEntity a, float amount) {
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), amount);
    }

    private static void finish(Flurry f) {
        ACTIVE.remove(f.owner);
        if (f.target != null) {
            HELD.remove(f.target);
            f.target.setNoGravity(false);
            NO_FALL_UNTIL.put(f.target, f.target.level().getGameTime() + 40);
            if (f.target.isAlive()) {
                CombatState ts = CombatStates.get(f.target);
                if (ts.is(CombatStateType.HITSTUN)) ts.setType(CombatStateType.HITSTUN, 6);
                ts.selfDirty = true;
            }
        }
        NetworkManager.sendFlurry(f.owner, null, END, 0, cooldownLeft(f.owner));
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Long until = NO_FALL_UNTIL.get(e);
        if (HELD.containsKey(e) || (until != null && e.level().getGameTime() <= until)) event.setCanceled(true);
    }
}
