package dev.bgcombat.combat;

import dev.bgcombat.BGCombat;
import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.combat.state.CombatStates;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import dev.bgcombat.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Ability 2 - Explosive Sky Grab (server, authoritative). A sequence of phases, each starting only when the
 * previous one succeeded:
 * <pre>
 * UPPERCUT (attack, M1System)  --hit-->  WINDOW (target flying up ~15 blocks, stunned)
 *   --X again, validated-->  PURSUIT (the player flies up, propelled by a second explosion; client-driven flight)
 *   --hand reaches the foot, validated-->  HOLD (catch 0.3 s + spin 3 s: the target hangs from the hand)
 *   -->  THROW (release at tick 4 toward where the player looks at that moment) --> LaunchSystem (walls) --> landing
 * </pre>
 * A miss, a timeout, a dead/removed/invalid target or the player being interrupted ends the sequence cleanly
 * (everybody gets an END message, nobody stays stuck, the target falls and lands in a knockdown).
 */
public final class SkyGrabSystem {
    public static final int NONE = 0, WINDOW = 1, PURSUIT = 2, HOLD = 3, THROW = 4;
    /** Ticks of sky_grab_spin: catch 0.3 s + spin 3 s. */
    public static final int CATCH_TICKS = 6;
    public static final int HOLD_TICKS = 66;
    /** Release tick inside sky_throw. */
    public static final int RELEASE_TICK = 4;
    /** Player model scale (rig units to blocks). */
    public static final float MODEL_SCALE = 0.9375f;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    /** Right hand position at every tick of sky_grab_spin (0..66) then sky_throw (1..4): x right, y forward, z up (rig units). */
    static final float[] HAND = {
            0.530f, 0.755f, 1.632f, 0.505f, 0.801f, 1.615f, 0.439f, 0.881f, 1.576f, 0.421f, 0.916f, 1.514f,
            0.411f, 0.892f, 1.513f, 0.372f, 0.607f, 1.647f, 0.361f, 0.418f, 1.606f, 0.211f, 0.548f, 1.409f,
            0.026f, 0.581f, 1.408f, -0.164f, 0.553f, 1.407f, -0.337f, 0.462f, 1.407f, -0.471f, 0.314f, 1.406f,
            -0.547f, 0.125f, 1.405f, -0.550f, -0.082f, 1.404f, -0.475f, -0.278f, 1.403f, -0.330f, -0.435f, 1.402f,
            -0.132f, -0.524f, 1.401f, 0.088f, -0.528f, 1.400f, 0.294f, -0.442f, 1.399f, 0.448f, -0.276f, 1.398f,
            0.519f, -0.058f, 1.396f, 0.488f, 0.172f, 1.395f, 0.358f, 0.368f, 1.394f, 0.152f, 0.486f, 1.392f,
            -0.089f, 0.497f, 1.391f, -0.309f, 0.393f, 1.389f, -0.455f, 0.196f, 1.388f, -0.488f, -0.050f, 1.386f,
            -0.395f, -0.283f, 1.384f, -0.196f, -0.439f, 1.383f, 0.056f, -0.473f, 1.381f, 0.293f, -0.371f, 1.379f,
            0.441f, -0.159f, 1.377f, 0.454f, 0.103f, 1.375f, 0.322f, 0.331f, 1.373f, 0.085f, 0.450f, 1.371f,
            -0.181f, 0.417f, 1.369f, -0.382f, 0.237f, 1.367f, -0.445f, -0.027f, 1.365f, -0.341f, -0.280f, 1.362f,
            -0.107f, -0.424f, 1.360f, 0.168f, -0.400f, 1.358f, 0.375f, -0.212f, 1.355f, 0.423f, 0.064f, 1.353f,
            0.289f, 0.312f, 1.350f, 0.027f, 0.421f, 1.348f, -0.246f, 0.338f, 1.345f, -0.403f, 0.099f, 1.342f,
            -0.365f, -0.187f, 1.339f, -0.148f, -0.379f, 1.337f, 0.143f, -0.378f, 1.334f, 0.364f, -0.177f, 1.334f,
            0.386f, 0.124f, 1.334f, 0.190f, 0.359f, 1.334f, -0.118f, 0.388f, 1.334f, -0.359f, 0.188f, 1.334f,
            -0.384f, -0.128f, 1.334f, -0.170f, -0.367f, 1.334f, 0.154f, -0.374f, 1.334f, 0.381f, -0.137f, 1.334f,
            0.356f, 0.193f, 1.334f, 0.089f, 0.396f, 1.334f, -0.242f, 0.326f, 1.334f, -0.404f, 0.024f, 1.334f,
            -0.275f, -0.297f, 1.334f, 0.059f, -0.400f, 1.334f, 0.351f, -0.201f, 1.334f, 0.403f, -0.484f, 1.462f,
            0.552f, -0.538f, 1.250f, 0.535f, 0.838f, 1.440f, 0.041f, 1.067f, 1.465f,
    };

    private SkyGrabSystem() {}

    // ================================================================== requests (key X)

    /** X: the uppercut, or - while the window is open - the pursuit. */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        if (s.skyPhase == WINDOW) requestPursuit(player, s, seq);
        else requestUppercut(player, s, seq);
    }

    private static void requestUppercut(ServerPlayer player, CombatState s, int seq) {
        long now = player.level().getGameTime();
        if (!CombatSystem.canUseCombat(player, s) || now < s.ability2ReadyAt || s.skyPhase != NONE
                || !PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        AttackDefinition def = AttackDefinition.of(CombatAction.SKY_UPPERCUT);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.bufferedM1 = false;
        s.nextComboIndex = 0;
        s.lastSeq = seq;
        // a miss costs the short cooldown; a hit extends it to the full one
        s.ability2ReadyAt = now + CombatConfig.get().skyGrabMissCooldownTicks;
        s.selfDirty = true;
        NetworkManager.sendAction(player, CombatAction.SKY_UPPERCUT, seq);
    }

    private static void requestPursuit(ServerPlayer player, CombatState s, int seq) {
        CombatConfig cfg = CombatConfig.get();
        long now = player.level().getGameTime();
        LivingEntity target = target(player, s);
        boolean ok = target != null && now - s.skyPhaseStart <= cfg.skyGrabPursuitWindowTicks + 2
                && player.distanceTo(target) < 32 && CombatSystem.canUseCombat(player, s) && !s.type().isIncapacitated();
        if (!ok) {
            NetworkManager.sendReject(player, seq);
            end(player, s, target, false);
            return;
        }
        s.skyPhase = PURSUIT;
        s.skyPhaseStart = now;
        AttackDefinition def = AttackDefinition.of(CombatAction.SKY_PURSUIT);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.lastSeq = seq;
        s.noFallUntilLanding = true;
        grantFlight(player, s);
        NetworkManager.sendAction(player, CombatAction.SKY_PURSUIT, seq);
        NetworkManager.sendSkyGrab(player, target, PURSUIT);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky pursuit: player {} target {}", player.position(), target.position());
    }

    /** The pursuing client says its hand reached the foot: checked against the server's positions (with latency slack). */
    public static void requestGrab(ServerPlayer player, int seq) {
        CombatConfig cfg = CombatConfig.get();
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        LivingEntity target = target(player, s);
        if (s.skyPhase != PURSUIT || target == null) return;
        Vec3 hand = player.position().add(0, 1.45, 0).add(Vec3.directionFromRotation(0, player.getYRot()).scale(0.5));
        double d = hand.distanceTo(target.position());
        if (d > cfg.skyGrabServerReach || now - s.skyPhaseStart > cfg.skyGrabPursuitMaxTicks + 6) {
            if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky grab REFUSED d={} t={}", d, now - s.skyPhaseStart);
            end(player, s, target, false);
            return;
        }
        s.skyPhase = HOLD;
        s.skyPhaseStart = now;
        AttackDefinition def = AttackDefinition.of(CombatAction.SKY_GRAB_SPIN);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        CombatState ts = CombatStates.get(target);
        ts.heldBy = player.getId();
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        ts.fallOnLanding = true;
        ts.launchRemaining = 0;
        ts.noFallUntilLanding = true;
        if (!(target instanceof Player)) target.setNoGravity(true);
        CombatSystem.playOnMob(target, CombatAction.SKY_GRABBED);
        NetworkManager.sendAction(player, CombatAction.SKY_GRAB_SPIN, -1);
        NetworkManager.sendSkyGrab(player, target, HOLD);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky GRAB d={} after {} ticks at {}", d, now - s.skyPhaseStart, player.position());
    }

    // ================================================================== the uppercut lands

    /** Called by CombatSystem.applyHit for SKY_UPPERCUT once the damage went through. */
    public static void onUppercutHit(LivingEntity attacker, LivingEntity target, CombatState ts) {
        CombatConfig cfg = CombatConfig.get();
        long now = attacker.level().getGameTime();
        double kb = 1.0 - Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = cfg.skyGrabGroundTicks;
        ts.launchRemaining = 0;
        ts.noFallUntilLanding = true;
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        // straight up: a physical push, ~15 blocks
        target.setDeltaMovement(0, cfg.skyGrabLaunchVelocity * Math.max(0.35, kb), 0);
        target.hurtMarked = true;
        target.setOnGround(false);
        CombatSystem.playOnMob(target, CombatAction.SKY_LAUNCHED);
        CombatState s = CombatStates.get(attacker);
        s.ability2ReadyAt = now + cfg.skyGrabCooldownTicks;
        s.selfDirty = true;
        if (attacker instanceof ServerPlayer player) {
            s.skyPhase = WINDOW;
            s.skyTarget = target.getId();
            s.skyPhaseStart = now;
            NetworkManager.sendSkyGrab(player, target, WINDOW);
        }
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky uppercut hit {} at {}", target.getType().toShortString(), target.position());
    }

    // ================================================================== tick (every attacker in a sequence)

    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        if (s.noFallUntilLanding) {
            e.fallDistance = 0;
            if (e.onGround() && s.skyPhase == NONE && s.heldBy < 0 && e.tickCount % 2 == 0) s.noFallUntilLanding = false;
        }
        if (s.skyPhase == NONE || !(e instanceof ServerPlayer player)) return;
        long now = e.level().getGameTime();
        int t = (int) (now - s.skyPhaseStart);
        LivingEntity target = target(player, s);
        if (target == null || !target.isAlive()) {
            end(player, s, target, false);
            return;
        }
        // interrupted (stunned, knocked down...): the sequence stops, the target is let go
        boolean ownAction = s.is(CombatStateType.ATTACKING) && s.attack != null && (s.attack.action() == CombatAction.SKY_UPPERCUT
                || s.attack.action() == CombatAction.SKY_PURSUIT || s.attack.action() == CombatAction.SKY_GRAB_SPIN
                || s.attack.action() == CombatAction.SKY_THROW);
        switch (s.skyPhase) {
            case WINDOW -> {
                if (t > cfg.skyGrabPursuitWindowTicks + 2 || CombatStates.get(target).heldBy >= 0) end(player, s, target, false);
            }
            case PURSUIT -> {
                if (!ownAction || t > cfg.skyGrabPursuitMaxTicks + 6) {
                    if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky pursuit failed (t={}, own={})", t, ownAction);
                    end(player, s, target, false);
                }
            }
            case HOLD -> {
                if (!ownAction || !CombatSystem.canUseCombat(player, s)) {
                    end(player, s, target, true);
                    return;
                }
                hold(player, target, Math.min(t, HOLD_TICKS));
                if (t >= HOLD_TICKS) {
                    s.skyPhase = THROW;
                    s.skyPhaseStart = now;
                    AttackDefinition def = AttackDefinition.of(CombatAction.SKY_THROW);
                    s.setType(CombatStateType.ATTACKING, def.totalTicks());
                    s.attack = def;
                    NetworkManager.sendAction(player, CombatAction.SKY_THROW, -1);
                    NetworkManager.sendSkyGrab(player, target, THROW);
                }
            }
            case THROW -> {
                if (t < RELEASE_TICK) {
                    hold(player, target, HOLD_TICKS + t);
                } else {
                    release(player, s, target, cfg);
                }
            }
            default -> {
            }
        }
    }

    /** Keeps the held target's foot on the hand (server side: clients draw it exactly on the animated hand). */
    private static void hold(ServerPlayer player, LivingEntity target, int tick) {
        Vec3 hand = handAt(player, tick);
        CombatState ts = CombatStates.get(target);
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        target.fallDistance = 0;
        if (target instanceof Player) {
            // a held player is placed by its own client (on the hand it sees); the server only keeps it stunned
            return;
        }
        target.setPos(hand.x, hand.y, hand.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        float yaw = (float) (Mth.atan2(player.getZ() - hand.z, player.getX() - hand.x) * Mth.RAD_TO_DEG) - 90f;
        target.setYRot(yaw);
        target.setYHeadRot(yaw);
        target.yBodyRot = yaw;
    }

    /** World position of the right hand at a tick of the grab (from HAND, rotated by the player's yaw). */
    public static Vec3 handAt(Entity player, int tick) {
        int i = Mth.clamp(tick, 0, HAND.length / 3 - 1) * 3;
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return player.position().add(right.scale(HAND[i] * MODEL_SCALE)).add(fwd.scale(HAND[i + 1] * MODEL_SCALE))
                .add(0, HAND[i + 2] * MODEL_SCALE, 0);
    }

    /** Tick 4 of the throw: the foot is let go, the body flies toward where the player looks NOW. */
    private static void release(ServerPlayer player, CombatState s, LivingEntity target, CombatConfig cfg) {
        CombatState ts = CombatStates.get(target);
        Vec3 look = player.getLookAngle();
        ts.heldBy = -1;
        if (!(target instanceof Player)) target.setNoGravity(false);
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.punch(player), cfg.skyGrabThrowDamage);
        ts.setType(CombatStateType.KNOCKDOWN, 200);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = cfg.skyGrabGroundTicks;
        ts.noFallUntilLanding = true;
        double vy = Mth.clamp(look.y * cfg.skyGrabThrowSpeed, -1.2, 0.9) + cfg.skyGrabThrowLift;
        LaunchSystem.launchAlong(player, target, ts, look, cfg.skyGrabThrowSpeed, cfg.skyGrabThrowDistance, vy);
        CombatSystem.playOnMob(target, CombatAction.SKY_THROWN);
        NetworkManager.sendSkyGrab(player, target, NONE);
        s.skyPhase = NONE;
        s.skyTarget = -1;
        revokeFlight(player, s);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky THROW look={} from {} target {}", look, player.position(), target.position());
    }

    /** Ends the sequence (miss, timeout, invalid target, interrupted). dropTarget: it was held - let it fall. */
    public static void end(ServerPlayer player, CombatState s, LivingEntity target, boolean dropTarget) {
        if (target != null) {
            CombatState ts = CombatStates.get(target);
            if (ts.heldBy == player.getId()) {
                ts.heldBy = -1;
                if (!(target instanceof Player)) target.setNoGravity(false);
                ts.setType(CombatStateType.KNOCKDOWN, 200);
                ts.fallOnLanding = true;
            }
        }
        boolean wasActive = s.skyPhase >= PURSUIT;
        revokeFlight(player, s);
        s.skyPhase = NONE;
        s.skyTarget = -1;
        if (wasActive && s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action() != CombatAction.SKY_UPPERCUT) {
            s.setType(CombatStateType.IDLE, -1); // control back to the player (it falls without fall damage)
            s.selfDirty = true;
        }
        NetworkManager.sendSkyGrab(player, target, -1);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server sky sequence ended (drop={})", dropTarget);
    }

    /**
     * The player hovers in the air for ~4 s (pursuit + 3 s spin + release): vanilla would kick it for flying.
     * It gets "may fly" for the sequence (its controls are locked meanwhile), then it is taken back.
     */
    private static void grantFlight(ServerPlayer player, CombatState s) {
        if (player.getAbilities().mayfly || s.skyGrantedFlight) return;
        s.skyGrantedFlight = true;
        player.getAbilities().mayfly = true;
        player.onUpdateAbilities();
    }

    private static void revokeFlight(ServerPlayer player, CombatState s) {
        if (!s.skyGrantedFlight) return;
        s.skyGrantedFlight = false;
        if (player.isCreative() || player.isSpectator()) return;
        player.getAbilities().mayfly = false;
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
    }

    private static LivingEntity target(ServerPlayer player, CombatState s) {
        if (s.skyTarget < 0) return null;
        Entity e = player.level().getEntity(s.skyTarget);
        return e instanceof LivingEntity l && l.isAlive() && !l.isRemoved() ? l : null;
    }
}
