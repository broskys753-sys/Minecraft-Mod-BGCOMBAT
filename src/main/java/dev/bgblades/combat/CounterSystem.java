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
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 4 - counter attack (key G, the blade demon). The right blade is drawn into the forearm and the demon
 * stands still in a waiting stance. Whoever strikes him within counterWindowTicks of the press (from the press, the
 * drawing-in included) does not hurt him: he is at once in front of the attacker, catches it by the face with the
 * right hand and lifts it half a block off the ground; a moment later the right blade bursts out of the forearm
 * through the hold and the arm throws the body far away. Nobody strikes: the blade comes back out. Server side; the
 * clients get the phases through {@link NetworkManager.CounterMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class CounterSystem {
    /** Phases sent to the clients. */
    public static final int SHEATHE = 0, STANCE = 1, GRAB = 2, BURST = 3, PUSH = 4, REARM = 5, END = 6;
    /** The final (the burst would kill): held by the face through the cinematic (F_GRAB), the head off (F_CUT), the end (F_END). */
    public static final int F_GRAB = 7, F_CUT = 8, F_END = 9;

    private static final class Counter {
        final LivingEntity owner;
        LivingEntity target;
        int phase = SHEATHE;
        /** Ticks in this phase, and since the press. */
        int ticks, total;
        /** The burst would kill: the final instead (nothing before the cut may kill it). */
        boolean fin;

        Counter(LivingEntity owner) {
            this.owner = owner;
        }
    }

    private static final Map<LivingEntity, Counter> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Counter> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private CounterSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static boolean isHeld(LivingEntity e) {
        return HELD.containsKey(e);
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

    // ================================================================== start
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        // the counter holds by the face with the right hand: it needs that arm
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || !LimbSystem.limbIntact(player, LimbSystem.ARM_R) || ACTIVE.containsKey(player)
                || cooldownLeft(player) > 0 || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Counter(player));
        READY_AT.put(player, player.level().getGameTime() + cfg.counterCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.COUNTER_SHEATHE, -1);
        NetworkManager.sendCounter(player, null, SHEATHE, cfg.counterCooldownTicks);
    }

    /**
     * The hook every hit on 'victim' goes through first (M1s, sweeping hits, vanilla and mob attacks): if the victim
     * is waiting with the counter, the hit does not land (true) and the counter goes off on the attacker.
     */
    public static boolean tryCounter(LivingEntity victim, LivingEntity attacker) {
        if (victim == null || attacker == null || attacker == victim || victim.level().isClientSide) return false;
        Counter c = ACTIVE.get(victim);
        if (c == null || (c.phase != SHEATHE && c.phase != STANCE)) return false;
        CombatConfig cfg = CombatConfig.get();
        if (c.total > cfg.counterWindowTicks || !attacker.isAlive() || attacker.isRemoved()) return false;
        if (attacker.distanceToSqr(victim) > cfg.counterMaxRange * cfg.counterMaxRange) return false;
        if (HELD.containsKey(attacker) || RushSystem.isHeld(attacker) || ImpaleSystem.isHeld(attacker) || TendrilSystem.isHeld(attacker) || SkySystem.isHeld(attacker) || ShadowSlashSystem.isHeld(attacker)) return false;
        grab(c, attacker, cfg);
        return true;
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Counter c = ACTIVE.get(e);
        if (c == null) return;
        CombatConfig cfg = CombatConfig.get();
        c.ticks++;
        c.total++;
        LivingEntity a = c.owner;
        if (!a.isAlive() || LimbSystem.cannotFight(a)
                || (CombatStates.get(a).type().isIncapacitated() && c.phase != GRAB && c.phase != BURST)) {
            finish(c);
            return;
        }
        // standing still the whole time
        Vec3 v = a.getDeltaMovement();
        if (!(a instanceof Player)) a.setDeltaMovement(0, Math.min(v.y, 0), 0);
        switch (c.phase) {
            case SHEATHE, STANCE -> {
                if (c.phase == SHEATHE && c.ticks >= cfg.counterSheatheTicks) {
                    c.phase = STANCE;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.COUNTER_STANCE, -1);
                    NetworkManager.sendCounter(a, null, STANCE, cooldownLeft(a));
                }
                if (c.total > cfg.counterWindowTicks) {
                    // nobody struck: the blade back out
                    c.phase = REARM;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.COUNTER_REARM, -1);
                    NetworkManager.sendCounter(a, null, REARM, cooldownLeft(a));
                }
            }
            case GRAB -> {
                hold(c, cfg);
                if (ACTIVE.get(a) != c) return;
                if (c.fin) {
                    if (c.ticks >= cfg.counterFinalCutTick) behead(c);
                } else if (c.ticks >= cfg.counterHoldTicks) {
                    c.phase = BURST;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.COUNTER_BURST, -1);
                    NetworkManager.sendCounter(a, c.target, BURST, cooldownLeft(a));
                }
            }
            case BURST -> {
                if (c.target != null && c.ticks < cfg.counterBurstTick) hold(c, cfg);
                if (ACTIVE.get(a) != c) return;
                if (c.ticks == cfg.counterBurstTick && c.target != null) push(c, cfg);
                if (c.ticks >= cfg.counterBurstTicks) finish(c);
            }
            case REARM -> {
                if (c.ticks >= cfg.counterRearmTicks) finish(c);
            }
            case F_END -> {
                if (c.ticks >= cfg.counterFinalEndTicks) finish(c);
            }
            default -> finish(c);
        }
    }

    // ================================================================== the counter
    /** The blow came: in front of the attacker at once, the attacker caught by the face and lifted. */
    private static void grab(Counter c, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = c.owner;
        // in front of the attacker, on the side it struck from, facing it
        Vec3 from = new Vec3(a.getX() - t.getX(), 0, a.getZ() - t.getZ());
        if (from.lengthSqr() < 1e-4) from = facing(t);
        from = from.normalize();
        Vec3 spot = t.position().add(from.scale(cfg.counterHoldForward));
        float yaw = (float) (Mth.atan2(-from.z, -from.x) * Mth.RAD_TO_DEG) - 90f;
        if (a instanceof ServerPlayer sp) {
            sp.connection.teleport(spot.x, t.getY(), spot.z, yaw, 0f);
        } else {
            a.moveTo(spot.x, t.getY(), spot.z, yaw, 0f);
            a.setYHeadRot(yaw);
            a.setYBodyRot(yaw);
        }
        a.setYRot(yaw);
        a.setDeltaMovement(Vec3.ZERO);
        CombatState as = CombatStates.get(a);
        as.invulnerableUntil = Math.max(as.invulnerableUntil, a.level().getGameTime() + 4);

        c.phase = GRAB;
        c.ticks = 0;
        c.target = t;
        // would the grab and the burst kill it? then the final
        c.fin = cfg.counterFinalEnabled && t.getHealth() <= cfg.counterGrabDamage + cfg.counterBurstDamage;
        HELD.put(t, c);
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, 20 * 10);
        ts.fallOnLanding = false;
        ts.knockdownOnLand = false;
        ts.blockHeld = false;
        ts.attack = null;
        ts.selfDirty = true;
        t.setNoGravity(true);
        if (t instanceof Mob mob) MobControl.hold(mob);
        t.invulnerableTime = 0;
        float grabDamage = c.fin ? Math.min(cfg.counterGrabDamage, Math.max(0f, t.getHealth() - 1f)) : cfg.counterGrabDamage;
        if (grabDamage > 0f) t.hurt(ModDamageTypes.punch(a), grabDamage);
        CombatSystem.playReaction(t, CombatAction.COUNTER_GRABBED);
        NetworkManager.sendAction(a, CombatAction.COUNTER_GRAB, -1);
        NetworkManager.sendCounter(a, t, c.fin ? F_GRAB : GRAB, cooldownLeft(a));
        hold(c, cfg);
    }

    /** Held by the face in the right hand: in front and a little to the right, half a block off the ground. */
    private static void hold(Counter c, CombatConfig cfg) {
        LivingEntity t = c.target, a = c.owner;
        if (t == null) return;
        if (!t.isAlive() || t.isRemoved()) {
            finish(c);
            return;
        }
        Vec3 f = facing(a), right = new Vec3(-f.z, 0, f.x);
        Vec3 at = a.position().add(f.scale(cfg.counterHoldForward)).add(right.scale(cfg.counterHoldRight)).add(0, cfg.counterHoldLift, 0);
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
            // a mob's own hurt animation would take over the held one
            if (c.phase == GRAB && c.ticks % 12 == 6) CombatSystem.playReaction(t, CombatAction.COUNTER_GRABBED);
        }
    }

    /** The blade bursts out of the forearm through the hold: the body thrown far away, knocked down where it lands. */
    private static void push(Counter c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        HELD.remove(t);
        c.target = null;
        t.setNoGravity(false);
        NetworkManager.sendCounter(a, t, PUSH, cooldownLeft(a));
        if (!t.isAlive()) return;
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.KNOCKDOWN, 60);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.fallOnLanding = true; ts.quietLanding = false;
        ts.fallTicks = 60;
        ts.selfDirty = true;
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.counterBurstDamage);
        if (!t.isAlive()) return;
        CombatSystem.setVelocity(t, facing(a).scale(cfg.counterPushForward).add(0, cfg.counterPushUp, 0));
        if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        CombatSystem.playReaction(t, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(a, t, HitKind.FINISHER, t.position().add(0, t.getBbHeight() * 0.8, 0), CombatAction.BLAST_FLYING,
                CombatAction.COUNTER_BURST, 0);
    }

    /** The final's cut: the blade through the skull, the head off - the clients put the head and the body down. */
    private static void behead(Counter c) {
        LivingEntity a = c.owner, t = c.target;
        HELD.remove(t);
        c.target = null;
        t.setNoGravity(false);
        NetworkManager.sendCounter(a, t, F_CUT, cooldownLeft(a));
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), 10000f);
        if (t.isAlive()) t.hurt(t.damageSources().genericKill(), Float.MAX_VALUE);
        c.phase = F_END;
        c.ticks = 0;
        NetworkManager.sendAction(a, CombatAction.COUNTER_FEND, -1);
        NetworkManager.sendCounter(a, null, F_END, cooldownLeft(a));
    }

    private static void finish(Counter c) {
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
        NetworkManager.sendCounter(c.owner, null, END, cooldownLeft(c.owner));
    }

    /** Held by the face: it cannot hit anybody. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getDirectEntity() instanceof LivingEntity src && HELD.containsKey(src)) event.setCanceled(true);
    }
}
