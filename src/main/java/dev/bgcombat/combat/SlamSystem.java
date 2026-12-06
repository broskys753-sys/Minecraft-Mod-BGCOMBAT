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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Ability 3 - Explosive Descent (server, authoritative): a cinematic ultimate copied from the reference video
 * (tools/efanim/anims_dd.py has the full timeline). One press with a target in front within range; one clock
 * shared by the server, the clips and the attacker's cinematic camera (client/CinematicCamera):
 * <pre>
 * 26 roar: the target is torn up into the sky | sphere of rock | 44 the player springs on top | 56 the target falls
 * into his hand | 66 point-blank blast: the sphere bursts, the target is blown away | it gets up, dazed, held there |
 * 108 sprint at it | 145 the punch in its face (cutscene 150-196) | 206 the final blast: shot away along the ground
 * </pre>
 */
public final class SlamSystem {
    public static final int NONE = 0, RUN = 1;
    public static final int T_ROAR = 26, T_RISE = 44, T_TOP = 52, T_CATCH = 56, T_BURST = 66, T_LAND = 78, T_STAND = 104,
            T_RUSH = 108, T_ARRIVE = 122, T_PUNCH = 145, T_CUT0 = 150, T_CUT1 = 196, T_FINAL = 206, T_END = 240;
    /** Sky point above the player (blocks), the top of the sphere. */
    public static final double SKY = 9.0, TOP = 3.0;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    private SlamSystem() {}

    public static int stepTicks(CombatAction a) {
        return T_END;
    }

    public static Vec3 fwd(float yaw) {
        float r = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(r), 0, Mth.cos(r));
    }

    /**
     * Where the target is from the roar to the burst (t in 26..66): torn up from start to the sky above a0, hanging
     * there, falling into the hand of the player (now at attacker), held up by the collar.
     */
    public static Vec3 airPos(float t, Vec3 a0, Vec3 start, float yaw, Vec3 attacker) {
        Vec3 f = fwd(yaw);
        Vec3 sky = a0.add(f.scale(0.8)).add(0, SKY, 0);
        Vec3 held = attacker.add(f.scale(0.85)).add(0, 0.35, 0);
        if (t <= T_ROAR) return start;
        if (t <= 36) {
            float k = (t - T_ROAR) / 10f;
            float e = 1 - (1 - k) * (1 - k);
            return start.lerp(sky, e).add(0, Mth.sin(k * Mth.PI) * 2.0, 0);
        }
        if (t <= 46) return sky.add(0, -1.2 * (t - 36) / 10.0, 0);
        if (t <= T_CATCH) {
            float k = (t - 46) / 10f;
            return sky.add(0, -1.2, 0).lerp(held, k * k);
        }
        return held;
    }

    // ================================================================== key press

    /** Key C: a target in front within range, in sight. */
    public static void request(ServerPlayer player, int seq) {
        CombatConfig cfg = CombatConfig.get();
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        LivingEntity target = null;
        if (CombatSystem.canUseCombat(player, s) && now >= s.ability3ReadyAt && s.slamStep == NONE && s.pgStep == PursuitGrabSystem.NONE
                && PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack) && player.onGround()) {
            target = findTarget(player, cfg.slamRange + 1.0);
        }
        if (target == null) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            if (DEBUG) BGCombat.LOGGER.info("[autotest] server descent REFUSED (nobody in front in range)");
            return;
        }
        s.lastSeq = seq;
        s.nextComboIndex = 0;
        s.bufferedM1 = false;
        s.ability3ReadyAt = now + cfg.slamCooldownTicks;
        s.slamTarget = target.getId();
        s.slamStep = RUN;
        s.slamStepStart = now;
        Vec3 to = new Vec3(target.getX() - player.getX(), 0, target.getZ() - player.getZ());
        s.slamYaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
        s.slamAx = player.getX();
        s.slamAy = player.getY();
        s.slamAz = player.getZ();
        s.slamTx = target.getX();
        s.slamTy = target.getY();
        s.slamTz = target.getZ();
        s.noFallUntilLanding = true;
        player.setYRot(s.slamYaw);
        player.setYHeadRot(s.slamYaw);
        CombatState ts = CombatStates.get(target);
        ts.heldBy = player.getId();
        ts.suspendUntil = 0;
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = false;
        ts.launchRemaining = 0;
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        ts.noFallUntilLanding = true;
        AttackDefinition def = AttackDefinition.of(CombatAction.DD_COMBO);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        NetworkManager.sendAction(player, CombatAction.DD_COMBO, seq);
        CombatSystem.playOnMob(target, CombatAction.STUN_DAZED);
        send(player, s);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server descent START on {} at {} (player {}) yaw={}", target.getType().toShortString(),
                target.position(), player.position(), s.slamYaw);
    }

    private static void send(ServerPlayer player, CombatState s) {
        boolean stand = s.slamStep == 2; // then the target's anchor is where it stands dazed
        NetworkManager.sendSlam(player, new NetworkManager.SlamMsg(player.getId(), s.slamStep, s.slamTarget,
                s.slamAx, s.slamAy, s.slamAz, stand ? s.slamHx : s.slamTx, stand ? s.slamHy : s.slamTy, stand ? s.slamHz : s.slamTz, s.slamYaw));
    }

    /** The target nearest the crosshair line, in front within range, in sight. */
    private static LivingEntity findTarget(ServerPlayer player, double reach) {
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 eye = player.getEyePosition();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        long now = player.level().getGameTime();
        for (LivingEntity t : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach + 1),
                t -> t != player && HitboxSystem.isValidTarget(player, t))) {
            Vec3 to = new Vec3(t.getX() - player.getX(), 0, t.getZ() - player.getZ());
            double d = to.length();
            if (d > reach || d < 0.3 || Math.abs(t.getY() - player.getY()) > 3.0) continue;
            double dot = to.scale(1 / d).dot(look);
            if (dot < 0.86) continue; // ~30 degrees
            CombatState ts = CombatStates.get(t);
            if (now < ts.invulnerableUntil || ts.heldBy >= 0) continue;
            if (player.level().clip(new ClipContext(eye, t.position().add(0, t.getBbHeight() * 0.5, 0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            double score = d * (2.0 - dot);
            if (score < bestScore) {
                bestScore = score;
                best = t;
            }
        }
        return best;
    }

    // ================================================================== tick

    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        if (s.slamStep == NONE || !(e instanceof ServerPlayer player)) return;
        long now = e.level().getGameTime();
        int t = (int) (now - s.slamStepStart);
        LivingEntity target = target(player, s);
        boolean own = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action() == CombatAction.DD_COMBO;
        if (!own || !player.isAlive() || (s.slamTarget >= 0 && target == null)) {
            end(player, s);
            return;
        }
        if (t < T_LAND + 10) player.fallDistance = 0;
        if (target != null) {
            CombatState ts = CombatStates.get(target);
            Vec3 a0 = new Vec3(s.slamAx, s.slamAy, s.slamAz);
            if (t < T_BURST) {
                ts.setType(CombatStateType.KNOCKDOWN, 400);
                target.fallDistance = 0;
                if (t == T_ROAR) CombatSystem.playOnMob(target, CombatAction.DD_V_AIR);
                if (!(target instanceof Player)) {
                    target.setNoGravity(t >= T_ROAR);
                    if (t >= T_ROAR) place(target, airPos(t, a0, new Vec3(s.slamTx, s.slamTy, s.slamTz), s.slamYaw, player.position()), s.slamYaw + 180f);
                }
            } else if (t == T_BURST) {
                burst(player, s, target, cfg);
            } else if (t >= T_STAND && t < T_FINAL) {
                if (t == T_STAND) stand(player, s, target);
                ts.setType(CombatStateType.KNOCKDOWN, 400);
                target.fallDistance = 0;
                if (!(target instanceof Player)) {
                    Vec3 to = player.position().subtract(target.position());
                    place(target, new Vec3(s.slamHx, s.slamHy, s.slamHz), (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG));
                }
                if (t == T_PUNCH) {
                    if (player.distanceTo(target) > cfg.slamPunchReach) {
                        if (DEBUG) BGCombat.LOGGER.info("[autotest] server descent: too far for the punch ({}), over", player.distanceTo(target));
                        end(player, s);
                        return;
                    }
                    hit(player, target, cfg.slamPunchDamage);
                    CombatSystem.playOnMob(target, CombatAction.DD_V_FACE);
                    if (DEBUG) BGCombat.LOGGER.info("[autotest] server descent PUNCH on {} at {} hp={} (player {})", target.getType().toShortString(),
                            target.position(), target.getHealth(), player.position());
                }
            } else if (t == T_FINAL) {
                finalBlast(player, s, target, cfg);
            }
        }
        if (t >= T_END) end(player, s);
    }

    private static void place(LivingEntity target, Vec3 p, float yaw) {
        target.setPos(p.x, p.y, p.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        target.setYRot(yaw);
        target.setYHeadRot(yaw);
        target.yBodyRot = yaw;
    }

    private static void hit(ServerPlayer player, LivingEntity target, float dmg) {
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.punch(player), dmg);
        target.invulnerableTime = 0;
    }

    /** Point-blank blast on top of the sphere: the target is blown away along the facing. */
    private static void burst(ServerPlayer player, CombatState s, LivingEntity target, CombatConfig cfg) {
        CombatState ts = CombatStates.get(target);
        if (!(target instanceof Player)) target.setNoGravity(false);
        ts.heldBy = -1;
        hit(player, target, cfg.slamBurstDamage);
        ts.setType(CombatStateType.KNOCKDOWN, 200);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = 24;
        ts.noFallUntilLanding = true;
        LaunchSystem.launchAlong(player, target, ts, fwd(s.slamYaw), cfg.slamBurstSpeed, cfg.slamBurstDistance, 0.35);
        CombatSystem.playOnMob(target, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(player, target, HitKind.HIT, target.position().add(0, 1, 0), CombatAction.BLAST_FLYING);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server descent BURST on {} at {} hp={}", target.getType().toShortString(), target.position(), target.getHealth());
    }

    /** It got up: dazed, held where it stands until the punch. */
    private static void stand(ServerPlayer player, CombatState s, LivingEntity target) {
        CombatState ts = CombatStates.get(target);
        Vec3 g = ground(target, target.position());
        s.slamHx = g.x;
        s.slamHy = g.y;
        s.slamHz = g.z;
        ts.heldBy = player.getId();
        ts.launchRemaining = 0;
        ts.fallOnLanding = false;
        ts.setType(CombatStateType.KNOCKDOWN, 400);
        CombatSystem.playOnMob(target, CombatAction.STUN_DAZED);
        s.slamStep = 2;
        send(player, s); // the clients learn where it stands
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server descent STAND {} at {} (player {})", target.getType().toShortString(), g, player.position());
    }

    /** The final blast: shot away along the ground, everybody near the fist blown back. */
    private static void finalBlast(ServerPlayer player, CombatState s, LivingEntity target, CombatConfig cfg) {
        CombatState ts = CombatStates.get(target);
        Vec3 dir = new Vec3(target.getX() - player.getX(), 0, target.getZ() - player.getZ());
        dir = dir.lengthSqr() < 1e-4 ? fwd(s.slamYaw) : dir.normalize();
        ts.heldBy = -1;
        hit(player, target, cfg.slamDamage);
        double kb = 1.0 - Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        ts.setType(CombatStateType.KNOCKDOWN, 200);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = cfg.slamGroundTicks;
        ts.noFallUntilLanding = true;
        LaunchSystem.launchAlong(player, target, ts, dir, cfg.slamFinalSpeed * Math.max(0.4, kb), cfg.slamFinalDistance * Math.max(0.4, kb), 0.25);
        CombatSystem.playOnMob(target, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(player, target, HitKind.HIT, target.position().add(0, 1.4, 0), CombatAction.BLAST_FLYING);
        int around = 0;
        Vec3 c = player.position().add(dir.scale(1.2)).add(0, 1.0, 0);
        double r = cfg.slamSplashRadius;
        for (LivingEntity o : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 1),
                o -> o != player && o != target && HitboxSystem.isValidTarget(player, o))) {
            Vec3 oc = o.position().add(0, o.getBbHeight() * 0.5, 0);
            if (oc.distanceTo(c) > r + o.getBbWidth() * 0.5) continue;
            Vec3 away = new Vec3(o.getX() - c.x, 0, o.getZ() - c.z);
            away = away.lengthSqr() < 1e-4 ? dir : away.normalize();
            CombatSystem.stunHit(player, o, cfg.slamSplashDamage, 18, away, cfg.slamSplashKnockback, 0.5, CombatAction.STUN_GUT);
            around++;
        }
        s.slamTarget = -1;
        s.slamStep = 3;
        send(player, s);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server descent FINAL on {} at {} hp={} around={}", target.getType().toShortString(),
                target.position(), target.getHealth(), around);
    }

    /** The ground right under p (up to 6 blocks down), or p. */
    public static Vec3 ground(Entity e, Vec3 p) {
        Vec3 from = p.add(0, 0.6, 0);
        BlockHitResult hit = e.level().clip(new ClipContext(from, from.add(0, -6.6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return hit.getType() == HitResult.Type.MISS ? p : hit.getLocation();
    }

    /** Ends the sequence cleanly (invalid target, interrupted, too far, or over). */
    public static void end(ServerPlayer player, CombatState s) {
        LivingEntity target = target(player, s);
        if (target != null) {
            CombatState ts = CombatStates.get(target);
            if (ts.heldBy == player.getId()) {
                ts.heldBy = -1;
                if (!(target instanceof Player)) target.setNoGravity(false);
                if (ts.is(CombatStateType.KNOCKDOWN)) {
                    ts.fallOnLanding = true;
                    ts.fallTicks = CombatConfig.get().slamGroundTicks;
                }
            }
        }
        boolean ownAction = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action() == CombatAction.DD_COMBO;
        s.slamStep = NONE;
        s.slamTarget = -1;
        if (ownAction) {
            s.setType(CombatStateType.IDLE, -1);
            s.selfDirty = true;
        }
        NetworkManager.sendSlam(player, new NetworkManager.SlamMsg(player.getId(), -1, -1, 0, 0, 0, 0, 0, 0, 0));
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server descent ended");
    }

    private static LivingEntity target(ServerPlayer player, CombatState s) {
        if (s.slamTarget < 0) return null;
        Entity e = player.level().getEntity(s.slamTarget);
        return e instanceof LivingEntity l && l.isAlive() && !l.isRemoved() ? l : null;
    }
}
