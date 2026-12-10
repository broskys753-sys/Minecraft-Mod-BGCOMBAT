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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 1 - shadow slash (key Z, held; the blade demon). While the key is held he waits low, ready to cut; let go,
 * he is gone in a lightning dash along the look - unseen, only a black trail - and the first body in his way is cut
 * as he passes: he is set down slashDashBehind blocks behind it, his back to it, and it stands stunned with its back
 * to him, cut. Server side; the dashing client drives the dash and reports the body it runs into
 * ({@link #hit}); the clients get the phases through {@link NetworkManager.SlashMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class ShadowSlashSystem {
    /** Phases sent to the clients. */
    public static final int AIM = 0, DASH = 1, CUT = 2, AFTER = 3, END = 4;
    /**
     * The final (the cut would kill, both arms whole): it stands cut but alive while the one who cut it (and it, if a
     * player) watches the film of it (FINAL), then it falls in two at the waist (SPLIT, slashFinalCutTick later).
     */
    public static final int FINAL = 5, SPLIT = 6;

    private static final class Slash {
        final LivingEntity owner;
        int phase = AIM;
        int ticks;
        /** Let go before the stance was reached: the dash goes as soon as it is. */
        boolean releaseEarly;
        /** The way the dash goes (flat), fixed when the key is let go. */
        Vec3 dir = Vec3.ZERO;
        /** The final: the body waiting to fall in two, and where it stands. */
        LivingEntity target;
        Vec3 spot;

        Slash(LivingEntity owner) {
            this.owner = owner;
        }
    }

    private static final Map<LivingEntity, Slash> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    /** Bodies waiting for the final's split: kept where they stand. */
    private static final Map<LivingEntity, Slash> DOOMED = new WeakHashMap<>();

    /** Waiting for the final's split: nothing moves it. */
    public static boolean isHeld(LivingEntity e) {
        return DOOMED.containsKey(e);
    }

    private ShadowSlashSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    /** In the stance or holding the arm out (not dashing): standing still. */
    public static boolean isStill(LivingEntity e) {
        Slash c = ACTIVE.get(e);
        return c != null && c.phase != DASH;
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

    private static float yawOf(Vec3 d) {
        return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
    }

    // ================================================================== the key
    /** The key pressed: into the stance, for as long as it is held. */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player)
                || cooldownLeft(player) > 0 || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Slash(player));
        NetworkManager.sendAction(player, CombatAction.SLASH_READY, -1);
        NetworkManager.sendSlash(player, null, AIM, 0);
    }

    /** The key let go: the dash (the stance must have been held a moment). */
    public static void release(ServerPlayer player) {
        Slash c = ACTIVE.get(player);
        if (c == null || c.phase != AIM) return;
        CombatConfig cfg = CombatConfig.get();
        if (c.ticks < cfg.slashMinAimTicks) {
            // let go at once: the dash starts as soon as the stance is reached
            c.releaseEarly = true;
            return;
        }
        dash(c, cfg);
    }

    private static void dash(Slash c, CombatConfig cfg) {
        LivingEntity a = c.owner;
        c.phase = DASH;
        c.ticks = 0;
        c.dir = facing(a);
        READY_AT.put(a, a.level().getGameTime() + cfg.slashCooldownTicks);
        CombatState s = CombatStates.get(a);
        // nothing touches him while he is a shadow
        s.invulnerableUntil = Math.max(s.invulnerableUntil, a.level().getGameTime() + cfg.slashDashTicks + 3);
        NetworkManager.sendSlash(a, null, DASH, cooldownLeft(a));
    }

    /** The dashing client ran into a body: checked here, then cut. */
    public static void hit(ServerPlayer player, int targetId) {
        Slash c = ACTIVE.get(player);
        if (c == null || c.phase != DASH || targetId < 0) return;
        LivingEntity t = player.level().getEntity(targetId) instanceof LivingEntity le ? le : null;
        if (t == null || t == player || !t.isAlive() || t.isRemoved() || t.isSpectator() || !t.isAttackable()
                || (t instanceof Player p && p.isCreative()) || ImpaleSystem.isHeld(t) || TendrilSystem.isHeld(t)
                || RushSystem.isHeld(t) || CounterSystem.isHeld(t) || SkySystem.isHeld(t) || isHeld(t) || ForestSystem.isHeld(t) || FlurrySystem.isHeld(t)) return;
        CombatConfig cfg = CombatConfig.get();
        // the server's view of the dash lags the client's: a few ticks of it let in
        if (t.distanceTo(player) > cfg.slashReach + 1.5 + cfg.slashDashSpeed * 6) return;
        cut(c, t, cfg);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Slash c = ACTIVE.get(e);
        if (c == null) return;
        CombatConfig cfg = CombatConfig.get();
        c.ticks++;
        LivingEntity a = c.owner;
        if (!a.isAlive() || LimbSystem.cannotFight(a) || (CombatStates.get(a).type().isIncapacitated() && c.phase == AIM)) {
            finish(c);
            return;
        }
        switch (c.phase) {
            case AIM -> {
                if ((c.releaseEarly && c.ticks >= cfg.slashMinAimTicks) || c.ticks >= cfg.slashMaxAimTicks) dash(c, cfg);
            }
            case DASH -> {
                // ran its length without meeting anybody: out of the shadow where he is
                if (c.ticks >= cfg.slashDashTicks + 2) {
                    c.phase = AFTER;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, afterAction(a), -1);
                    NetworkManager.sendSlash(a, null, AFTER, cooldownLeft(a));
                }
            }
            case FINAL -> tickFinal(c, cfg);
            case AFTER -> {
                if (c.ticks >= cfg.slashAfterTicks) finish(c);
            }
            default -> finish(c);
        }
    }

    // ================================================================== the cut
    /**
     * Cut in passing: set down behind it, slashDashBehind blocks on along the dash, his back to it; it stands stunned
     * with its back to him (facing the way he came), hurt.
     */
    private static void cut(Slash c, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = c.owner;
        Vec3 d = c.dir.lengthSqr() < 1e-4 ? facing(a) : c.dir.normalize();
        Vec3 spot = clearSpot(a, t, d, cfg.slashDashBehind);
        float yaw = yawOf(d);
        if (a instanceof ServerPlayer sp) sp.connection.teleport(spot.x, spot.y, spot.z, yaw, 0f);
        else a.moveTo(spot.x, spot.y, spot.z, yaw, 0f);
        a.setYRot(yaw);
        a.setDeltaMovement(Vec3.ZERO);

        // it: turned to face the way he came (its back to him), stunned, cut
        float back = yawOf(d.scale(-1));
        t.setDeltaMovement(Vec3.ZERO);
        if (t instanceof ServerPlayer tp) tp.connection.teleport(t.getX(), t.getY(), t.getZ(), back, tp.getXRot());
        else {
            t.moveTo(t.getX(), t.getY(), t.getZ(), back, t.getXRot());
            t.setYHeadRot(back);
            t.setYBodyRot(back);
        }
        // the final: it would die of this cut and he has both arms - the film first, then it falls in two
        boolean lethal = cfg.slashFinal && LimbSystem.pairIntact(a, LimbSystem.ARM_R)
                && t.getHealth() + t.getAbsorptionAmount() <= cfg.slashDamage;
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, lethal ? cfg.slashFinalCutTick + 20 : cfg.slashStunTicks);
        ts.blockHeld = false;
        ts.attack = null;
        ts.selfDirty = true;
        if (t instanceof Mob mob) MobControl.hold(mob);
        if (lethal) {
            CombatSystem.playAbilityReaction(t, CombatAction.SLASH_DOOMED);
            NetworkManager.sendSlash(a, t, CUT, cooldownLeft(a));
            c.phase = FINAL;
            c.ticks = 0;
            c.target = t;
            c.spot = t.position();
            DOOMED.put(t, c);
            NetworkManager.sendAction(a, afterAction(a), -1);
            NetworkManager.sendSlash(a, t, FINAL, cooldownLeft(a));
            return;
        }
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.slashDamage);
        if (t.isAlive()) CombatSystem.playAbilityReaction(t, CombatAction.SLASH_STUNNED);
        NetworkManager.sendSlash(a, t, CUT, cooldownLeft(a));

        c.phase = AFTER;
        c.ticks = 0;
        NetworkManager.sendAction(a, afterAction(a), -1);
        NetworkManager.sendSlash(a, null, AFTER, cooldownLeft(a));
    }

    /** The final: it stands cut where it was until slashFinalCutTick, then falls in two at the waist and dies. */
    private static void tickFinal(Slash c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        if (t == null || !t.isAlive() || t.isRemoved()) {
            if (t != null) DOOMED.remove(t);
            c.phase = AFTER;
            c.ticks = 0;
            return;
        }
        t.setDeltaMovement(Vec3.ZERO);
        if (t instanceof Mob mob) MobControl.hold(mob);
        if (c.spot != null && t.position().distanceToSqr(c.spot) > 0.04) {
            if (t instanceof ServerPlayer tp) tp.connection.teleport(c.spot.x, c.spot.y, c.spot.z, tp.getYRot(), tp.getXRot());
            else t.moveTo(c.spot.x, c.spot.y, c.spot.z, t.getYRot(), t.getXRot());
        }
        if (c.ticks < cfg.slashFinalCutTick) return;
        // in two
        NetworkManager.sendSlash(a, t, SPLIT, cooldownLeft(a));
        DOOMED.remove(t);
        t.invulnerableTime = 0;
        CombatStates.get(t).invulnerableUntil = 0;
        t.hurt(ModDamageTypes.punch(a), Math.max(cfg.slashDamage, t.getHealth() + t.getAbsorptionAmount() + 1000f));
        if (t.isAlive()) t.kill();
        c.phase = AFTER;
        c.ticks = Math.max(0, cfg.slashAfterTicks - 14);
    }

    /** The arm stretched out after the cut: the right one, or the left if the right is gone. */
    private static CombatAction afterAction(LivingEntity a) {
        return !LimbSystem.limbIntact(a, LimbSystem.ARM_R) && LimbSystem.limbIntact(a, LimbSystem.ARM_L)
                ? CombatAction.SLASH_AFTER_L : CombatAction.SLASH_AFTER;
    }

    /** slashDashBehind blocks behind t along d - or nearer, if a wall is there. */
    private static Vec3 clearSpot(LivingEntity a, LivingEntity t, Vec3 d, double behind) {
        for (double k = behind; k >= 1.2; k -= 0.5) {
            Vec3 at = t.position().add(d.scale(k));
            for (double up : new double[]{0, 1, -1}) {
                Vec3 p = at.add(0, up, 0);
                AABB box = a.getDimensions(a.getPose()).makeBoundingBox(p);
                if (a.level().noCollision(a, box)) return p;
            }
        }
        return t.position().add(d.scale(1.2));
    }

    private static void finish(Slash c) {
        ACTIVE.remove(c.owner);
        if (c.target != null) DOOMED.remove(c.target);
        NetworkManager.sendSlash(c.owner, null, END, cooldownLeft(c.owner));
    }
}
