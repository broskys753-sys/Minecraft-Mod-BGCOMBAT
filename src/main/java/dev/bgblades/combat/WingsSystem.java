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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 4 - the dark wings (key G, the blade demon; it replaced the blade flurry). Big black wings tear out of his
 * back; he bends his knees and spreads his arms, and one beat throws him 15 blocks up. Then he flies freely (vanilla
 * flight, a little faster), the wings beating. G again: he dives head first where he looks, fast, and hits the ground
 * hard - everything around is hurt and thrown, the ground breaks (effects only, no block is broken). After a while
 * in the air he dives by himself. Players only. The rise and the dive are driven by his own client (it moves the
 * player); the server grants the flight, checks the landing, deals the impact. Clients get the phases through
 * {@link NetworkManager.WingsMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class WingsSystem {
    /** Phases (sent to the clients). */
    public static final int SPROUT = 0, POSE = 1, LAUNCH = 2, FLY = 3, DIVE = 4, IMPACT = 5, END = 6;

    private static final class Wings {
        final ServerPlayer owner;
        int phase = SPROUT;
        int ticks;
        boolean couldFly;
        float oldSpeed;
        Vec3 diveDir = new Vec3(0, -1, 0);

        Wings(ServerPlayer owner) {
            this.owner = owner;
        }
    }

    private static final Map<LivingEntity, Wings> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> NO_FALL_UNTIL = new WeakHashMap<>();

    private WingsSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static int phaseOf(LivingEntity e) {
        Wings w = ACTIVE.get(e);
        return w == null ? -1 : w.phase;
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    /** The key: the wings out - or, flying, the dive. */
    public static void request(ServerPlayer player, int seq) {
        Wings w = ACTIVE.get(player);
        if (w != null) {
            if (w.phase == FLY) dive(w, CombatConfig.get());
            return;
        }
        CombatState s = CombatStates.get(player);
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || cooldownLeft(player) > 0
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        w = new Wings(player);
        w.couldFly = player.getAbilities().mayfly;
        w.oldSpeed = player.getAbilities().getFlyingSpeed();
        ACTIVE.put(player, w);
        NetworkManager.sendAction(player, CombatAction.WINGS_SPROUT, -1);
        send(w, SPROUT, null);
    }

    /** His client says the dive hit something (the ground, a wall) at 'at'. */
    public static void diveHit(ServerPlayer player, Vec3 at) {
        Wings w = ACTIVE.get(player);
        if (w == null || w.phase != DIVE || w.ticks < 2) return;
        Vec3 where = at.distanceToSqr(player.position()) < 36 ? at : player.position();
        impact(w, where, CombatConfig.get());
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Wings w = ACTIVE.get(e);
        if (w == null) return;
        CombatConfig cfg = CombatConfig.get();
        ServerPlayer a = w.owner;
        w.ticks++;
        if (!a.isAlive() || a.isSpectator() || LimbSystem.isDowned(a) || a.hasDisconnected()) {
            finish(w, false);
            return;
        }
        a.fallDistance = 0;
        switch (w.phase) {
            case SPROUT -> {
                if (w.ticks >= cfg.wingsSproutTicks) {
                    next(w, POSE);
                    NetworkManager.sendAction(a, CombatAction.WINGS_POSE, -1);
                    send(w, POSE, null);
                }
            }
            case POSE -> {
                if (w.ticks >= cfg.wingsPoseTicks) {
                    next(w, LAUNCH);
                    grantFlight(w, false, cfg);
                    NetworkManager.sendAction(a, CombatAction.WINGS_LAUNCH, -1);
                    send(w, LAUNCH, null);
                }
            }
            case LAUNCH -> {
                if (w.ticks >= cfg.wingsLaunchTicks + 1) {
                    next(w, FLY);
                    grantFlight(w, true, cfg);
                    NetworkManager.sendAction(a, CombatAction.WINGS_HOVER, -1);
                    send(w, FLY, null);
                }
            }
            case FLY -> {
                // flight must stay on (a double jump would turn it off)
                if (!a.getAbilities().flying) {
                    a.getAbilities().flying = true;
                    a.onUpdateAbilities();
                }
                if (w.ticks >= cfg.wingsMaxFlyTicks) dive(w, cfg);
            }
            case DIVE -> {
                // the landing: his client tells us; if not, on the ground by our own reckoning, or too long
                if ((w.ticks > 3 && a.onGround()) || w.ticks >= cfg.wingsDiveMaxTicks) impact(w, a.position(), cfg);
            }
            case IMPACT -> {
                if (w.ticks >= cfg.wingsLandTicks) finish(w, true);
            }
            default -> { }
        }
    }

    private static void next(Wings w, int phase) {
        w.phase = phase;
        w.ticks = 0;
    }

    private static void grantFlight(Wings w, boolean flying, CombatConfig cfg) {
        ServerPlayer a = w.owner;
        a.getAbilities().mayfly = true;
        a.getAbilities().flying = flying;
        a.getAbilities().setFlyingSpeed(cfg.wingsFlySpeed);
        a.onUpdateAbilities();
    }

    private static void restoreFlight(Wings w) {
        ServerPlayer a = w.owner;
        a.getAbilities().mayfly = w.couldFly || a.isCreative() || a.isSpectator();
        if (!a.getAbilities().mayfly || !a.isCreative()) a.getAbilities().flying = false;
        a.getAbilities().setFlyingSpeed(w.oldSpeed > 0 ? w.oldSpeed : 0.05f);
        a.onUpdateAbilities();
    }

    /** Head first where he looks (never upward: at least a steep slope down). */
    private static void dive(Wings w, CombatConfig cfg) {
        ServerPlayer a = w.owner;
        Vec3 look = a.getLookAngle();
        if (look.y > -0.45) {
            Vec3 flat = new Vec3(look.x, 0, look.z);
            flat = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize();
            look = flat.scale(0.89).add(0, -0.45, 0);
        }
        w.diveDir = look.normalize();
        next(w, DIVE);
        a.getAbilities().flying = false;
        a.onUpdateAbilities();
        NetworkManager.sendAction(a, CombatAction.WINGS_DIVE, -1);
        send(w, DIVE, w.diveDir);
    }

    /** The ground breaks under him: everything around is hurt and thrown up and away. */
    private static void impact(Wings w, Vec3 at, CombatConfig cfg) {
        ServerPlayer a = w.owner;
        next(w, IMPACT);
        restoreFlight(w);
        a.setDeltaMovement(Vec3.ZERO);
        NO_FALL_UNTIL.put(a, a.level().getGameTime() + 40);
        NetworkManager.sendAction(a, CombatAction.WINGS_LAND, -1);
        send(w, IMPACT, at);
        double r = cfg.wingsImpactRadius;
        for (LivingEntity t : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(r + 1).move(at.subtract(a.position())),
                t -> t != a && t.isAlive() && t.isAttackable() && !t.isSpectator() && !(t instanceof Player p && p.isCreative()))) {
            Vec3 d = t.position().subtract(at);
            double dist = Math.sqrt(d.x * d.x + d.z * d.z);
            if (dist > r || Math.abs(d.y) > 3.0) continue;
            float k = (float) (1.0 - 0.4 * dist / r);
            t.invulnerableTime = 0;
            t.hurt(ModDamageTypes.punch(a), cfg.wingsImpactDamage * k);
            if (!t.isAlive()) continue;
            Vec3 away = dist < 0.2 ? new Vec3(a.getLookAngle().x, 0, a.getLookAngle().z) : new Vec3(d.x, 0, d.z);
            away = away.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : away.normalize();
            CombatState ts = CombatStates.get(t);
            ts.setType(CombatStateType.KNOCKDOWN, 50);
            ts.knockdownX = Double.NaN;
            ts.knockdownZ = Double.NaN;
            ts.knockdownOnLand = false;
            ts.hoverTicks = 0;
            ts.fallOnLanding = true; ts.quietLanding = false;
            ts.fallTicks = 40;
            ts.selfDirty = true;
            CombatSystem.setVelocity(t, away.scale(cfg.wingsImpactAway * k).add(0, cfg.wingsImpactUp * k, 0));
            if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
            CombatSystem.playAbilityReaction(t, CombatAction.BLAST_FLYING);
            NO_FALL_UNTIL.put(t, t.level().getGameTime() + 50);
        }
    }

    private static void send(Wings w, int phase, Vec3 v) {
        NetworkManager.sendWings(w.owner, phase, cooldownLeft(w.owner), v);
    }

    private static void finish(Wings w, boolean landed) {
        ACTIVE.remove(w.owner);
        if (w.phase != IMPACT) restoreFlight(w);
        READY_AT.put(w.owner, w.owner.level().getGameTime() + CombatConfig.get().wingsCooldownTicks);
        NO_FALL_UNTIL.put(w.owner, w.owner.level().getGameTime() + (landed ? 20 : 200));
        NetworkManager.sendWings(w.owner, END, cooldownLeft(w.owner), null);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Long until = NO_FALL_UNTIL.get(e);
        if (ACTIVE.containsKey(e) || (until != null && e.level().getGameTime() <= until)) event.setCanceled(true);
    }
}
