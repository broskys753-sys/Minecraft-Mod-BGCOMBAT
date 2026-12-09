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
 * Ability 3 - impale rush (key C, the blade demon): a stance, then a rush along the look at full speed for five
 * seconds, leaving a black trail. The forehead blade that runs into a body catches it: the body stays on the blade,
 * held in front of the face, hurt now and then, while the rush goes on. When the rush ends the head is whipped and
 * the body is thrown off forward. The client runs the movement (its own vanilla physics) and reports the catch; the
 * server checks it, holds the body and sends the phases to every client. Server side; see {@link NetworkManager.RushMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class RushSystem {
    /** Phases sent to the clients. */
    public static final int START = 0, RUN = 1, CATCH = 2, SHAKE = 3, THROW = 4, END = 5;

    private static final class Rush {
        final LivingEntity attacker;
        LivingEntity target;
        int phase = START;
        int ticks;
        /** Ticks the body has been on the blade. */
        int heldTicks;

        Rush(LivingEntity attacker) {
            this.attacker = attacker;
        }
    }

    private static final Map<LivingEntity, Rush> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Rush> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private RushSystem() {}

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

    /** Horizontal way the body is facing (the rush and the blade follow it). */
    private static Vec3 facing(LivingEntity a) {
        float yaw = a.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    // ================================================================== start
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player)
                || cooldownLeft(player) > 0 || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Rush(player));
        READY_AT.put(player, player.level().getGameTime() + cfg.rushCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.RUSH_STANCE, -1);
        NetworkManager.sendRush(player, null, START, cfg.rushCooldownTicks, facing(player), 0f);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Rush c = ACTIVE.get(e);
        if (c == null) return;
        CombatConfig cfg = CombatConfig.get();
        c.ticks++;
        LivingEntity a = c.attacker;
        CombatState as = CombatStates.get(a);
        if (!a.isAlive() || as.type().isIncapacitated() || LimbSystem.cannotFight(a)) {
            finish(c);
            return;
        }
        switch (c.phase) {
            case START -> {
                if (c.ticks >= cfg.rushStanceTicks) {
                    c.phase = RUN;
                    c.ticks = 0;
                    NetworkManager.sendRush(a, null, RUN, cooldownLeft(a), facing(a), 0f);
                }
            }
            case RUN -> {
                hold(c, cfg);
                if (c.ticks >= cfg.rushRunTicks) {
                    c.phase = SHAKE;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.RUSH_SHAKE, -1);
                    NetworkManager.sendRush(a, c.target, SHAKE, cooldownLeft(a), facing(a), 0f);
                }
            }
            case SHAKE -> {
                hold(c, cfg);
                if (c.ticks == cfg.rushThrowTick && c.target != null) throwIt(c, cfg);
                if (c.ticks >= cfg.rushShakeTicks) finish(c);
            }
            default -> finish(c);
        }
    }

    /** The client's blade has run into a body: the server checks it, then catches it. */
    public static void hit(ServerPlayer player, int targetId) {
        Rush c = ACTIVE.get(player);
        if (c == null || c.phase != RUN || c.target != null || targetId < 0) return;
        LivingEntity t = player.level().getEntity(targetId) instanceof LivingEntity le ? le : null;
        if (t == null || t == player || !t.isAlive() || t.isRemoved() || t.isSpectator() || !t.isAttackable()
                || (t instanceof Player p && p.isCreative()) || HELD.containsKey(t)
                || ImpaleSystem.isHeld(t) || TendrilSystem.isHeld(t)) return;
        // the client's blade met it a few ticks ago: the server's view of the run lags, so a little further is let in
        CombatConfig cfg = CombatConfig.get();
        if (t.distanceTo(player) > cfg.rushReach + 1.5 + cfg.rushSpeed * 10) return;
        if (CombatStates.get(t).is(CombatStateType.BLOCKING) && BlockSystem.isInFront(t, player.position())) return;
        catchIt(c, t);
    }

    private static void catchIt(Rush c, LivingEntity t) {
        CombatConfig cfg = CombatConfig.get();
        LivingEntity a = c.attacker;
        c.target = t;
        HELD.put(t, c);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.rushCatchDamage);
        if (!t.isAlive()) {
            finish(c);
            return;
        }
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, 20 * (cfg.rushRunTicks + cfg.rushShakeTicks + 20));
        ts.blockHeld = false;
        ts.bufferedM1 = false;
        ts.attack = null;
        ts.selfDirty = true;
        t.setNoGravity(true);
        if (t instanceof Mob mob) MobControl.hold(mob);
        CombatSystem.playReaction(t, CombatAction.RUSH_IMPALED);
        NetworkManager.sendRush(a, t, CATCH, cooldownLeft(a), facing(a), 0f);
    }

    /** Held on the blade: in front of the face, at chest height, turning with the body. */
    private static void hold(Rush c, CombatConfig cfg) {
        LivingEntity t = c.target;
        if (t == null) return;
        if (!t.isAlive() || t.isRemoved()) {
            finish(c);
            return;
        }
        LivingEntity a = c.attacker;
        Vec3 at = a.position().add(facing(a).scale(cfg.rushHoldForward)).add(0, cfg.rushHoldLift, 0);
        setHeld(t, at, a);
        c.heldTicks++;
        if (c.heldTicks % cfg.rushHoldEvery == 0) {
            t.invulnerableTime = 0;
            t.hurt(ModDamageTypes.punch(a), cfg.rushHoldDamage);
        }
        // a mob's own hurt animation would take over: the skewered loop again just after each hurt, and at the end
        // of every second loop (12 ticks a loop) so it never drops
        if (!(t instanceof Player) && (c.heldTicks % cfg.rushHoldEvery == 1 || c.heldTicks % 24 == 0))
            CombatSystem.playReaction(t, CombatAction.RUSH_IMPALED);
    }

    /** Puts the held body there (players too), facing the attacker. */
    private static void setHeld(LivingEntity t, Vec3 at, LivingEntity a) {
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

    /** The head whipped round: the body comes off the blade, thrown forward and knocked down where it lands. */
    private static void throwIt(Rush c, CombatConfig cfg) {
        LivingEntity a = c.attacker, t = c.target;
        HELD.remove(t);
        t.setNoGravity(false);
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
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.rushThrowDamage);
        if (!t.isAlive()) return;
        Vec3 way = facing(a);
        CombatSystem.setVelocity(t, way.scale(cfg.rushThrowForward).add(0, cfg.rushThrowUp, 0));
        if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        CombatSystem.playReaction(t, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(a, t, HitKind.FINISHER, t.position().add(0, t.getBbHeight() * 0.55, 0), CombatAction.BLAST_FLYING,
                CombatAction.RUSH_SHAKE, 0);
        NetworkManager.sendRush(a, t, THROW, cooldownLeft(a), way, 0f);
        c.target = null;
    }

    private static void finish(Rush c) {
        ACTIVE.remove(c.attacker);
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
        NetworkManager.sendRush(c.attacker, null, END, cooldownLeft(c.attacker), Vec3.ZERO, 0f);
    }

    /** Held on the blade: it cannot hit anybody. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getDirectEntity() instanceof LivingEntity src && HELD.containsKey(src)) event.setCanceled(true);
    }
}
