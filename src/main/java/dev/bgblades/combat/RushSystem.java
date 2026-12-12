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
    /**
     * The final (the rush would kill): after the throw the left blade drawn in (F_SHEATHE), the dash to the body
     * (F_DASH), held up by the throat (F_GRAB), the right blade's rising cut (F_SLASH; F_CUT = through it, cut in two),
     * the left blade out again (F_REARM).
     */
    public static final int F_SHEATHE = 6, F_DASH = 7, F_GRAB = 8, F_SLASH = 9, F_CUT = 10, F_REARM = 11;

    private static final class Rush {
        final LivingEntity attacker;
        LivingEntity target;
        int phase = START;
        int ticks;
        /** Ticks the body has been on the blade (or held by the throat). */
        int heldTicks;
        /** The whole rush would kill it: the final after the throw, and nothing before it may kill. */
        boolean lethal;
        /** Thrown off and waiting for the final. */
        LivingEntity victim;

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
        // the one ability left with no arms: the arms are not needed for it
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s, false) || ACTIVE.containsKey(player)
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
        if (!a.isAlive() || as.type().isIncapacitated() || LimbSystem.isDowned(a)) {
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
                if (c.ticks >= cfg.rushShakeTicks) {
                    if (alive(c.victim)) {
                        c.phase = F_SHEATHE;
                        c.ticks = 0;
                        NetworkManager.sendAction(a, CombatAction.RUSH_SHEATHE, -1);
                        NetworkManager.sendRush(a, c.victim, F_SHEATHE, cooldownLeft(a), facing(a), 0f);
                    } else finish(c);
                }
            }
            case F_SHEATHE -> {
                if (!alive(c.victim)) finish(c);
                else if (c.ticks >= cfg.rushFinalSheatheTicks) {
                    c.phase = F_DASH;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.RUSH_FDASH, -1);
                    NetworkManager.sendRush(a, c.victim, F_DASH, cooldownLeft(a), facing(a), 0f);
                }
            }
            case F_DASH -> {
                LivingEntity v = c.victim;
                if (!alive(v)) finish(c);
                else {
                    double dx = v.getX() - a.getX(), dz = v.getZ() - a.getZ();
                    if (dx * dx + dz * dz <= cfg.rushFinalGrabReach * cfg.rushFinalGrabReach || c.ticks >= cfg.rushFinalDashMax) grab(c, cfg);
                }
            }
            case F_GRAB -> {
                holdNeck(c, cfg);
                if (ACTIVE.get(a) != c) return;
                if (c.target != null && c.ticks >= cfg.rushFinalHoldTicks) {
                    c.phase = F_SLASH;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.RUSH_UPCUT, -1);
                    NetworkManager.sendRush(a, c.target, F_SLASH, cooldownLeft(a), facing(a), 0f);
                }
            }
            case F_SLASH -> {
                if (c.target != null) holdNeck(c, cfg);
                if (ACTIVE.get(a) != c) return;
                if (c.ticks == cfg.rushFinalCutTick && c.target != null) cutInTwo(c);
                if (c.ticks >= cfg.rushFinalSlashTicks) {
                    c.phase = F_REARM;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.RUSH_REARM, -1);
                    NetworkManager.sendRush(a, null, F_REARM, cooldownLeft(a), facing(a), 0f);
                }
            }
            case F_REARM -> {
                if (c.ticks >= cfg.rushFinalRearmTicks) finish(c);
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
                || ImpaleSystem.isHeld(t) || TendrilSystem.isHeld(t) || ShadowSlashSystem.isHeld(t) || ForestSystem.isHeld(t) || FlurrySystem.isHeld(t)) return;
        // the client's blade met it a few ticks ago: the server's view of the run lags, so a little further is let in
        CombatConfig cfg = CombatConfig.get();
        if (t.distanceTo(player) > cfg.rushReach + 1.5 + cfg.rushSpeed * 10) return;
        // no guard stops it (the rush cannot be blocked)
        catchIt(c, t);
    }

    private static void catchIt(Rush c, LivingEntity t) {
        CombatConfig cfg = CombatConfig.get();
        LivingEntity a = c.attacker;
        c.target = t;
        HELD.put(t, c);
        // would the whole rush (the catch, the hurts on the blade still to come, the throw) kill it? then the final
        // (it stays on the blade for the rest of the run and the shake up to the throw, hurt every rushHoldEvery ticks)
        int hurtsLeft = (Math.max(0, cfg.rushRunTicks - c.ticks) + cfg.rushThrowTick) / Math.max(1, cfg.rushHoldEvery);
        // (the final needs both arms: one blade drawn in, the other cuts)
        c.lethal = cfg.rushFinalEnabled && LimbSystem.pairIntact(a, LimbSystem.ARM_R) && t.getHealth() <= cfg.rushCatchDamage + cfg.rushHoldDamage * hurtsLeft + cfg.rushThrowDamage;
        t.invulnerableTime = 0;
        hurt(c, t, cfg.rushCatchDamage);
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
            hurt(c, t, cfg.rushHoldDamage);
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
        ts.fallOnLanding = true; ts.quietLanding = false;
        ts.fallTicks = 60;
        ts.selfDirty = true;
        t.invulnerableTime = 0;
        hurt(c, t, cfg.rushThrowDamage);
        if (!t.isAlive()) return;
        Vec3 way = facing(a);
        // the final follows: thrown a little less far, to be fetched back by the throat
        double far = c.lethal ? cfg.rushFinalThrowForward : cfg.rushThrowForward;
        CombatSystem.setVelocity(t, way.scale(far).add(0, cfg.rushThrowUp, 0));
        if (c.lethal) c.victim = t;
        if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        CombatSystem.playReaction(t, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(a, t, HitKind.FINISHER, t.position().add(0, t.getBbHeight() * 0.55, 0), CombatAction.BLAST_FLYING,
                CombatAction.RUSH_SHAKE, 0);
        NetworkManager.sendRush(a, t, THROW, cooldownLeft(a), way, 0f);
        c.target = null;
    }

    private static boolean alive(LivingEntity e) {
        return e != null && e.isAlive() && !e.isRemoved();
    }

    /** The rush's damage; when the final is coming, never the killing blow (that is the cut). */
    private static void hurt(Rush c, LivingEntity t, float amount) {
        if (c.lethal) amount = Math.min(amount, Math.max(0f, t.getHealth() - 1f));
        if (amount > 0f) t.hurt(ModDamageTypes.punch(c.attacker), amount);
    }

    /** The dash has reached the body (or run out of time: the runner set down in front of it): held by the throat. */
    private static void grab(Rush c, CombatConfig cfg) {
        LivingEntity a = c.attacker, t = c.victim;
        c.victim = null;
        Vec3 to = new Vec3(t.getX() - a.getX(), 0, t.getZ() - a.getZ());
        if (to.lengthSqr() > cfg.rushFinalGrabReach * cfg.rushFinalGrabReach && a instanceof ServerPlayer sp) {
            Vec3 at = t.position().subtract(to.normalize().scale(0.95));
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
            sp.connection.teleport(at.x, t.getY(), at.z, yaw, sp.getXRot());
        }
        c.phase = F_GRAB;
        c.ticks = 0;
        c.heldTicks = 0;
        c.target = t;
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
        CombatSystem.playReaction(t, CombatAction.IMPALED);
        NetworkManager.sendAction(a, CombatAction.RUSH_GRAB, -1);
        NetworkManager.sendRush(a, t, F_GRAB, cooldownLeft(a), facing(a), 0f);
        holdNeck(c, cfg);
    }

    /** Held up by the throat in the left hand: in front and a little to the left, half a block off the ground. */
    private static void holdNeck(Rush c, CombatConfig cfg) {
        LivingEntity t = c.target;
        if (t == null) return;
        if (!t.isAlive() || t.isRemoved()) {
            finish(c);
            return;
        }
        LivingEntity a = c.attacker;
        Vec3 f = facing(a), left = new Vec3(f.z, 0, -f.x);
        setHeld(t, a.position().add(f.scale(cfg.rushFinalHoldForward)).add(left.scale(0.22)).add(0, cfg.rushFinalHoldLift, 0), a);
        c.heldTicks++;
        if (!(t instanceof Player) && c.heldTicks % 20 == 10) CombatSystem.playReaction(t, CombatAction.IMPALED);
    }

    /** The rising cut goes through it: cut in two from the crotch to the head - dead. */
    private static void cutInTwo(Rush c) {
        LivingEntity a = c.attacker, t = c.target;
        HELD.remove(t);
        c.target = null;
        t.setNoGravity(false);
        // the clients replace the body with its two halves before it dies
        NetworkManager.sendRush(a, t, F_CUT, cooldownLeft(a), facing(a), 0f);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), 10000f);
        if (t.isAlive()) t.hurt(t.damageSources().genericKill(), Float.MAX_VALUE);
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
