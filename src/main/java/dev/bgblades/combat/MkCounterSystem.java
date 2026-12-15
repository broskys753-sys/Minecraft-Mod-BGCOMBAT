package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Malakor's ability 4 - the counter (key G). He takes a stance (mk_s4_stance): if anyone strikes him between WIN0 and
 * WIN1 the blow does nothing and the counter starts (mk_s4_counter) - the one who struck is held while he hops and
 * spins low, then yanked up into the air before him; a rising cut and two more up at it (C_H1-C_H3), a blast
 * (C_BLAST); it hangs there a moment in the cloud of cuts and is thrown away, down (C_THROW). If nobody strikes, the
 * stance just ends (LEN). Both arms needed. Numbers = anims_malakor S4_* / C_*.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class MkCounterSystem {
    public static final int START = 0, COUNTER = 1, END = 2;
    public static final int WIN0 = 3, WIN1 = 22, LEN = 38;
    /** The counter, ticks from the blow caught: he hops up turning (to 6), spins low (to 11), the one who struck is
     *  yanked up into the air before him (C_YANK), the rising cut (C_H1), two cuts up at it (C_H2, C_H3), the blast
     *  (C_BLAST), it hangs there, it is thrown away (C_THROW), idle (C_LEN). */
    public static final int C_YANK = 12, C_H1 = 13, C_H2 = 15, C_H3 = 17, C_BLAST = 19, C_THROW = 32, C_LEN = 40;

    private static final class Counter {
        int ticks;
        /** The counter: who struck, when it began (ticks), where it is held, which way it is thrown. */
        LivingEntity target;
        int ct = -1;
        Vec3 held, fwd, from;
        double groundY;
    }

    private static final Map<LivingEntity, Counter> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private MkCounterSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || MkStrikeSystem.isBusy(player) || MkStormSystem.isBusy(player) || MkReaperSystem.isBusy(player)
                || !LimbSystem.pairIntact(player, LimbSystem.ARM_R) || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Counter());
        READY_AT.put(player, player.level().getGameTime() + cfg.mkCounterCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.MK_S4_STANCE, -1);
        NetworkManager.sendMkCounter(player, START, cooldownLeft(player), -1);
    }

    /** A blow on him in the stance's window: it does nothing, and the counter starts on the one who struck. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttacked(LivingAttackEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Counter c = ACTIVE.get(e);
        if (c == null) return;
        if (c.target != null) {
            // in the middle of the counter nothing touches him
            event.setCanceled(true);
            return;
        }
        if (c.ticks < WIN0 || c.ticks > WIN1) return;
        if (!(event.getSource().getEntity() instanceof LivingEntity src) || src == e || !src.isAlive() || src.distanceTo(e) > 10) return;
        event.setCanceled(true);
        start(e, c, src);
    }

    private static void start(LivingEntity a, Counter c, LivingEntity t) {
        c.target = t;
        c.ct = 0;
        Vec3 d = t.position().subtract(a.position()).multiply(1, 0, 1);
        c.fwd = d.lengthSqr() < 1e-3 ? Vec3.directionFromRotation(0, a.getYRot()).multiply(1, 0, 1).normalize() : d.normalize();
        c.groundY = a.getY();
        c.from = t.position();
        c.held = a.position().add(c.fwd.scale(1.1));
        // he turns to face it
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        a.setYRot(yaw);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
        stun(t, C_LEN);
        NetworkManager.sendAction(a, CombatAction.MK_S4_COUNTER, -1);
        NetworkManager.sendMkCounter(a, COUNTER, cooldownLeft(a), t.getId());
    }

    private static void stun(LivingEntity v, int ticks) {
        CombatState vs = CombatStates.get(v);
        vs.setType(CombatStateType.HITSTUN, ticks);
        vs.selfDirty = true;
    }

    private static void cut(LivingEntity a, LivingEntity v, float dmg) {
        v.invulnerableTime = 0;
        v.hurt(ModDamageTypes.punch(a), dmg);
        v.setDeltaMovement(Vec3.ZERO);
        v.hurtMarked = false;
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Counter c = ACTIVE.get(a);
        if (c == null) return;
        CombatConfig cfg = CombatConfig.get();
        c.ticks++;
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            end(a);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (c.target == null) {
            if (c.ticks >= LEN) end(a);
            return;
        }
        int ct = ++c.ct;
        LivingEntity t = c.target;
        if (t.isAlive() && ct < C_THROW) {
            // held where it stood while he whirls; then yanked up into the air before him and held there
            double u = ct < C_YANK ? 0.0 : Math.min(1.0, (ct - C_YANK + 1) / 2.0);
            Vec3 at = c.from.lerp(new Vec3(c.held.x, c.groundY + cfg.mkCounterLift, c.held.z), u);
            if (ct < C_YANK) at = new Vec3(c.from.x, t.getY(), c.from.z);
            if (t instanceof ServerPlayer sp) sp.connection.teleport(at.x, at.y, at.z, sp.getYRot(), sp.getXRot());
            else {
                if (t instanceof Mob m) MobControl.hold(m);
                t.setPos(at.x, at.y, at.z);
            }
            t.setDeltaMovement(Vec3.ZERO);
            t.hurtMarked = false;
            t.fallDistance = 0;
            stun(t, 8);
            if (ct == C_H1 || ct == C_H2 || ct == C_H3) {
                cut(a, t, cfg.mkCounterCutDamage);
                if (t.isAlive()) CombatSystem.playAbilityReaction(t, ct == C_H2 ? CombatAction.HIT_REACT_2 : CombatAction.HIT_REACT_1);
            }
            if (ct == C_BLAST) cut(a, t, cfg.mkCounterBlastDamage);
        }
        if (ct == C_THROW && t.isAlive()) {
            // thrown away, down
            CombatState vs = CombatStates.get(t);
            vs.setType(CombatStateType.KNOCKDOWN, cfg.mkCounterDownTicks + 20);
            vs.knockdownX = Double.NaN;
            vs.knockdownZ = Double.NaN;
            vs.knockdownOnLand = false;
            vs.hoverTicks = 0;
            vs.fallOnLanding = true;
            vs.fallTicks = cfg.mkCounterDownTicks;
            vs.quietLanding = false;
            vs.selfDirty = true;
            CombatSystem.setVelocity(t, c.fwd.scale(cfg.mkCounterThrow).add(0, cfg.mkCounterThrowUp, 0));
            if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
            CombatSystem.playAbilityReaction(t, CombatAction.BLAST_FLYING);
        }
        if (ct >= C_LEN) end(a);
    }

    private static void end(LivingEntity a) {
        ACTIVE.remove(a);
        NetworkManager.sendMkCounter(a, END, cooldownLeft(a), -1);
    }
}
