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
 * WIN1 the blow does nothing and the counter starts (mk_s4_counter) - the one who struck is held where it stood, unable
 * to move, to the end; he flips back 4 blocks (C_FLIP0-C_FLIP1), takes the crossed pose (C_SET), dashes at it
 * (C_DASH0), the scissor cut as he reaches it (C_HIT, no hit-lag; the final if it would not live through it: cut in two at
 * the waist), straight on to 5 blocks behind it
 * (C_PAST) while the cuts run through it (C_SEQ0-C_SEQ1); then it is pushed 5 blocks back, on its feet
 * (C_PUSH0-C_PUSH1, mk_s4_pushed). If nobody strikes, the
 * stance just ends (LEN). Both arms needed. Numbers = anims_malakor S4_* / C_*.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class MkCounterSystem {
    public static final int START = 0, COUNTER = 1, END = 2, FINAL = 3, COUNTER_FIN = 4;
    /** The final's hit-lag on the scissor cut (ticks, both still) = anims_malakor C_FIN_LAG. */
    public static final int FIN_LAG = 4;
    public static final int WIN0 = 3, WIN1 = 22, LEN = 38;
    /** The counter, ticks from the blow caught (= anims_malakor C_*). */
    public static final int C_FLIP0 = 1, C_FLIP1 = 8, C_SET = 10, C_DASH0 = 12, C_HIT = 14, C_GO = 14, C_PAST = 17,
            C_IDLE = 24, C_SEQ0 = 14, C_SEQ1 = 30, C_PUSH0 = 31, C_PUSH1 = 39, C_LEN = 40;
    /** The flip back, how far past it he ends up, how far it is pushed (blocks). */
    public static final double BACK = 4.0, PAST = 5.0, PUSH = 5.0;

    private static final class Counter {
        int ticks;
        /** The counter: who struck, when it began (ticks), where it is held, which way it is thrown. */
        LivingEntity target;
        int ct = -1;
        Vec3 fwd, from, home, back, hit, past, pushTo;
        /** The final: cut in two at the waist as he reaches it (it would not live through the counter). */
        boolean fin;
        /** The configured damages turned into the move's share of its life bar (mkS4DamagePercent for all of it). */
        float share = 1f;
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
        c.home = a.position();
        c.back = reach(a, c.home, c.fwd.scale(-1), BACK);
        // the scissor cut lands just short of it, then on through to PAST behind it
        c.hit = c.from.subtract(c.fwd.scale(0.9));
        c.hit = new Vec3(c.hit.x, c.home.y, c.hit.z);
        c.past = reach(a, new Vec3(c.from.x, c.home.y, c.from.z), c.fwd, PAST);
        c.pushTo = reach(t, c.from, c.fwd, PUSH);
        // he turns to face it
        float yaw = (float) (Math.atan2(-c.fwd.x, c.fwd.z) * 180 / Math.PI);
        a.setYRot(yaw);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
        stun(t, C_LEN);
        // would it not live through the counter? then the final: cut in two at the waist after a hit-lag
        CombatConfig cfg = CombatConfig.get();
        float total = cfg.mkCounterCutDamage + (float) cfg.mkCounterBlastDamage;
        for (int k = C_SEQ0 + 1; k < C_SEQ1; k++) if (k % 2 == 0) total += (float) cfg.mkCounterSeqDamage;
        c.share = total <= 0f ? 0f : t.getMaxHealth() * cfg.mkS4DamagePercent / 100f / total;
        c.fin = t.getHealth() + t.getAbsorptionAmount() <= t.getMaxHealth() * cfg.mkS4DamagePercent / 100f;
        NetworkManager.sendAction(a, c.fin ? CombatAction.MK_S4_COUNTER_FIN : CombatAction.MK_S4_COUNTER, -1);
        NetworkManager.sendMkCounter(a, c.fin ? COUNTER_FIN : COUNTER, cooldownLeft(a), t.getId());
    }

    /** From 'at' along 'dir' up to 'len' blocks, stopping short of a wall. */
    private static Vec3 reach(LivingEntity e, Vec3 at, Vec3 dir, double len) {
        Vec3 eye = at.add(0, 0.6, 0);
        net.minecraft.world.phys.BlockHitResult hit = e.level().clip(new net.minecraft.world.level.ClipContext(eye,
                eye.add(dir.scale(len)), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, e));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) len = Math.max(0, hit.getLocation().distanceTo(eye) - 0.5);
        return at.add(dir.scale(len));
    }

    private static void put(LivingEntity e, Vec3 at) {
        if (e instanceof ServerPlayer sp) sp.connection.teleport(at.x, at.y, at.z, sp.getYRot(), sp.getXRot());
        else {
            if (e instanceof Mob m) MobControl.hold(m);
            e.setPos(at.x, at.y, at.z);
        }
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = false;
        e.fallDistance = 0;
    }

    private static double ease(double u) {
        u = Math.max(0, Math.min(1, u));
        return u * u * (3 - 2 * u);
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
        int ct0 = ++c.ct;
        LivingEntity t = c.target;
        // the final's hit-lag: both still on the cut, then everything after it later by FIN_LAG
        int lag = c.fin ? FIN_LAG : 0;
        if (c.fin && ct0 > C_HIT && ct0 <= C_HIT + lag) {
            put(a, new Vec3(c.hit.x, a.getY(), c.hit.z));
            if (t.isAlive()) {
                put(t, new Vec3(c.from.x, t.getY(), c.from.z));
                stun(t, 6);
            }
            if (ct0 == C_HIT + lag && t.isAlive()) {
                // the scissor cut takes it in two at the waist (the clients show the halves)
                NetworkManager.sendMkCounter(a, FINAL, cooldownLeft(a), t.getId());
                t.invulnerableTime = 0;
                t.hurt(ModDamageTypes.punch(a), 10000f);
                if (t.isAlive()) t.kill();
            }
            return;
        }
        int ct = ct0 > C_HIT ? ct0 - lag : ct0;
        // where he is: the flip back, still, the dash at it, still through the hit-lag, on past it
        Vec3 me = null;
        if (ct >= C_FLIP0 && ct <= C_FLIP1) me = c.home.lerp(c.back, ease((ct - C_FLIP0 + 1) / (double) (C_FLIP1 - C_FLIP0 + 1)));
        else if (ct > C_DASH0 - 1 && ct <= C_HIT) me = c.back.lerp(c.hit, (ct - C_DASH0 + 1) / (double) (C_HIT - C_DASH0 + 1));
        else if (ct > C_HIT && ct <= C_GO) me = c.hit;
        else if (ct > C_GO && ct <= C_PAST) {
            double u = (ct - C_GO) / (double) (C_PAST - C_GO);
            me = c.hit.lerp(c.past, 1 - (1 - u) * (1 - u));
        }
        if (me != null) put(a, new Vec3(me.x, a.getY(), me.z));
        if (c.fin && t.isAlive()) {
            // the final: held, no cuts (the hit-lag and the cut in two come after C_HIT)
            put(t, new Vec3(c.from.x, t.getY(), c.from.z));
            stun(t, 6);
            return;
        }
        if (!t.isAlive()) {
            if (ct >= (c.fin ? C_IDLE : C_LEN)) end(a);
            return;
        }
        // it: still where it stood, then pushed back on its feet; it cannot move to the end
        if (ct < C_PUSH0) put(t, new Vec3(c.from.x, t.getY(), c.from.z));
        else if (ct <= C_PUSH1) {
            Vec3 at = c.from.lerp(c.pushTo, 1 - Math.pow(1 - (ct - C_PUSH0) / (double) (C_PUSH1 - C_PUSH0), 2));
            put(t, new Vec3(at.x, t.getY(), at.z));
        }
        // stunned to the end, and a while after it: no hitting back or running off at once
        stun(t, ct >= C_LEN ? cfg.mkCounterAfterStun : ct <= C_PUSH1 ? 6 : 2);
        if (ct == C_HIT) cut(a, t, cfg.mkCounterCutDamage * c.share);
        if (ct > C_SEQ0 && ct <= C_SEQ1 && (ct % 2 == 0 || ct == C_SEQ1)) {
            cut(a, t, (float) (ct == C_SEQ1 ? cfg.mkCounterBlastDamage : cfg.mkCounterSeqDamage) * c.share);
            if (t.isAlive() && ct % 4 == 0) CombatSystem.playAbilityReaction(t, ct % 8 == 0 ? CombatAction.HIT_REACT_2 : CombatAction.HIT_REACT_1);
        }
        if (ct == C_PUSH0 && t.isAlive()) CombatSystem.playAbilityReaction(t, CombatAction.MK_S4_PUSHED);
        if (ct >= C_LEN) end(a);
    }

    private static void end(LivingEntity a) {
        ACTIVE.remove(a);
        NetworkManager.sendMkCounter(a, END, cooldownLeft(a), -1);
    }
}
