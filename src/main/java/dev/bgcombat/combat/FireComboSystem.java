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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ability 2 - Fire Explosion Combo (server, authoritative). Steps, each one only after the previous succeeded:
 * <pre>
 * CHARGE (0.8 s, fists burning) -> BURST (both arms slammed down: explosion in front, fire pillar on every target
 * caught, stunned; nobody caught = the combo stops) -> DASH (fire-propelled rush to the main target, client-driven
 * flight, contact validated here) -> STRIKE (knocked down for real) -> FINAL_CHARGE (1.2 s, fire rings round the
 * body) -> FINAL (the final explosion: everybody in the radius hit, thrown, knocked down) -> control back.
 * </pre>
 * The damage happens on the animation's frames (tick constants below = the clips' impact keys), each target at
 * most once per damaging step, and the server checks range and line of sight.
 */
public final class FireComboSystem {
    public static final int NONE = 0, CHARGE = 1, BURST = 2, DASH = 3, STRIKE = 4, FINAL_CHARGE = 5, FINAL = 6;
    /** Step lengths (ticks) and impact ticks, matching the clips. */
    public static final int CHARGE_TICKS = 16, BURST_TICKS = 15, BURST_IMPACT = 4, STRIKE_TICKS = 7,
            FINAL_CHARGE_TICKS = 24, FINAL_TICKS = 20, FINAL_IMPACT = 2;
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");

    private FireComboSystem() {}

    public static int stepTicks(CombatAction a) {
        return switch (a) {
            case FIRE_CHARGE -> CHARGE_TICKS;
            case FIRE_BURST -> BURST_TICKS;
            case FIRE_DASH -> CombatConfig.get().fireDashMaxTicks + 6;
            case FIRE_STRIKE -> STRIKE_TICKS;
            case FIRE_FINAL_CHARGE -> FINAL_CHARGE_TICKS;
            case FIRE_FINAL_RELEASE -> FINAL_TICKS;
            default -> 20;
        };
    }

    private static CombatAction actionOf(int step) {
        return switch (step) {
            case CHARGE -> CombatAction.FIRE_CHARGE;
            case BURST -> CombatAction.FIRE_BURST;
            case DASH -> CombatAction.FIRE_DASH;
            case STRIKE -> CombatAction.FIRE_STRIKE;
            case FINAL_CHARGE -> CombatAction.FIRE_FINAL_CHARGE;
            default -> CombatAction.FIRE_FINAL_RELEASE;
        };
    }

    // ================================================================== requests

    /** Key X. */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        if (!CombatSystem.canUseCombat(player, s) || now < s.ability2ReadyAt || s.fireStep != NONE
                || !PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.ability2ReadyAt = now + CombatConfig.get().fireComboCooldownTicks;
        s.fireTarget = -1;
        s.lastSeq = seq;
        s.nextComboIndex = 0;
        s.bufferedM1 = false;
        setStep(player, s, CHARGE, seq);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server fire combo: charge at {}", player.position());
    }

    /** The rushing client reached the target: checked against the server's positions. */
    public static void requestStrike(ServerPlayer player, int seq) {
        CombatConfig cfg = CombatConfig.get();
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        LivingEntity target = target(player, s);
        if (s.fireStep != DASH || target == null) return;
        double d = player.distanceTo(target);
        if (d > cfg.fireDashReach + 2.8 || now - s.fireStepStart > cfg.fireDashMaxTicks + 6) {
            if (DEBUG) BGCombat.LOGGER.info("[autotest] server fire strike REFUSED d={}", d);
            end(player, s);
            return;
        }
        setStep(player, s, STRIKE, -1);
        strike(player, target, cfg);
    }

    private static void setStep(ServerPlayer player, CombatState s, int step, int seq) {
        CombatAction a = actionOf(step);
        AttackDefinition def = AttackDefinition.of(a);
        s.fireStep = step;
        s.fireStepStart = player.level().getGameTime();
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.fireHit.clear();
        NetworkManager.sendAction(player, a, seq);
        NetworkManager.sendFire(player, step, s.fireTarget);
    }

    // ================================================================== tick

    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        if (s.noFallUntilLanding) {
            e.fallDistance = 0;
            if (e.onGround() && !s.is(CombatStateType.KNOCKDOWN) && e.tickCount % 2 == 0) s.noFallUntilLanding = false;
        }
        if (s.fireStep == NONE || !(e instanceof ServerPlayer player)) return;
        boolean own = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action().isFireCombo();
        if (!own || !CombatSystem.canUseCombat(player, s)) {
            end(player, s); // interrupted (stunned, knocked down, hands full...)
            return;
        }
        long now = e.level().getGameTime();
        int t = (int) (now - s.fireStepStart);
        switch (s.fireStep) {
            case CHARGE -> {
                if (t >= CHARGE_TICKS) setStep(player, s, BURST, -1);
            }
            case BURST -> {
                if (t == BURST_IMPACT) {
                    LivingEntity main = burst(player, s, cfg);
                    if (main == null) {
                        s.ability2ReadyAt = now + cfg.fireComboMissCooldownTicks; // nobody caught: the combo stops
                        s.selfDirty = true;
                    } else {
                        s.fireTarget = main.getId();
                    }
                }
                if (t >= BURST_TICKS) {
                    if (target(player, s) != null) setStep(player, s, DASH, -1);
                    else end(player, s);
                }
            }
            case DASH -> {
                if (target(player, s) == null || t > cfg.fireDashMaxTicks + 6) {
                    if (DEBUG) BGCombat.LOGGER.info("[autotest] server fire dash failed (t={})", t);
                    end(player, s);
                }
            }
            case STRIKE -> {
                if (t >= STRIKE_TICKS) setStep(player, s, FINAL_CHARGE, -1);
            }
            case FINAL_CHARGE -> {
                if (t >= FINAL_CHARGE_TICKS) setStep(player, s, FINAL, -1);
            }
            case FINAL -> {
                if (t == FINAL_IMPACT) finalExplosion(player, s, cfg);
                if (t >= FINAL_TICKS) end(player, s);
            }
            default -> end(player, s);
        }
    }

    // ================================================================== the hits

    /** The first explosion: everybody in a cone in front, in sight; each gets a fire pillar. Returns the nearest. */
    private static LivingEntity burst(ServerPlayer player, CombatState s, CombatConfig cfg) {
        Vec3 fwd = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 eye = player.position().add(0, 1.0, 0);
        double cos = Math.cos(Math.toRadians(cfg.fireBurstAngle));
        List<LivingEntity> hit = new ArrayList<>();
        for (LivingEntity t : around(player, eye.add(fwd.scale(cfg.fireBurstRange * 0.5)), cfg.fireBurstRange)) {
            Vec3 to = t.position().add(0, t.getBbHeight() * 0.5, 0).subtract(eye);
            double d = to.length();
            Vec3 h = new Vec3(to.x, 0, to.z);
            if (d > cfg.fireBurstRange + t.getBbWidth() * 0.5) continue;
            if (d > 1.2 && h.lengthSqr() > 1e-4 && h.normalize().dot(fwd) < cos) continue;
            if (!inSight(player, eye, t)) continue;
            hit.add(t);
        }
        hit.sort(Comparator.comparingDouble(player::distanceToSqr));
        LivingEntity main = null;
        for (LivingEntity t : hit) {
            if (!s.fireHit.add(t.getId())) continue;
            if (hitOne(player, t, cfg.fireBurstDamage, HitKind.HIT, CombatAction.FIRE_PILLAR_REACT, ts -> {
                ts.setType(CombatStateType.HITSTUN, cfg.fireBurstStunTicks);
                ts.noFallUntilLanding = true;
                t.setDeltaMovement(t.getDeltaMovement().x * 0.2, cfg.firePillarLift, t.getDeltaMovement().z * 0.2);
                t.hurtMarked = true;
            }) && main == null) {
                main = t;
            }
        }
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server fire burst: {} caught, main={}", hit.size(), main == null ? null : main.position());
        return main;
    }

    /** End of the rush: the strike knocks the target down for real (it flies a little and lies on the ground). */
    private static void strike(ServerPlayer player, LivingEntity target, CombatConfig cfg) {
        hitOne(player, target, cfg.fireStrikeDamage, HitKind.MEGA_BLAST, null, ts -> {
            knockDown(player, target, ts, cfg.fireStrikeKnockback, 0.42, cfg.fireKnockdownGroundTicks);
        });
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server fire STRIKE on {} at {}", target.getType().toShortString(), target.position());
    }

    /** The final explosion: everybody in the radius (in sight) is hit, thrown away and knocked down. */
    private static void finalExplosion(ServerPlayer player, CombatState s, CombatConfig cfg) {
        Vec3 c = player.position().add(0, 1.0, 0);
        int n = 0;
        for (LivingEntity t : around(player, c, cfg.fireFinalRadius)) {
            double d = t.position().add(0, t.getBbHeight() * 0.5, 0).distanceTo(c);
            if (d > cfg.fireFinalRadius + t.getBbWidth() * 0.5 || !inSight(player, c, t) || !s.fireHit.add(t.getId())) continue;
            double k = 1.0 - 0.5 * Mth.clamp(d / cfg.fireFinalRadius, 0, 1);
            hitOne(player, t, (float) (cfg.fireFinalDamage * (0.6 + 0.4 * k)), HitKind.MEGA_BLAST, null,
                    ts -> knockDown(player, t, ts, cfg.fireFinalKnockback * k, 0.5, cfg.fireFinalStunTicks));
            n++;
        }
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server fire FINAL explosion: {} hit", n);
    }

    private static void knockDown(ServerPlayer player, LivingEntity t, CombatState ts, double h, double v, int groundTicks) {
        double kb = 1.0 - Mth.clamp(t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        Vec3 away = new Vec3(t.getX() - player.getX(), 0, t.getZ() - player.getZ());
        away = away.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, player.getYRot()) : away.normalize();
        ts.setType(CombatStateType.KNOCKDOWN, 200);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.fallOnLanding = true;
        ts.fallTicks = groundTicks;
        ts.launchRemaining = 0;
        ts.noFallUntilLanding = true;
        t.setDeltaMovement(away.x * h * kb, v, away.z * h * kb);
        t.hurtMarked = true;
        t.setOnGround(false);
        CombatSystem.playOnMob(t, CombatAction.BLAST_FLYING);
    }

    /** Damage + effect on one target, respecting block and invulnerability; true if it went through. */
    private static boolean hitOne(ServerPlayer player, LivingEntity t, float damage, HitKind kind, CombatAction reaction,
                                  java.util.function.Consumer<CombatState> effect) {
        CombatState ts = CombatStates.get(t);
        long now = t.level().getGameTime();
        if (now < ts.invulnerableUntil) return false;
        Vec3 pos = t.position().add(0, t.getBbHeight() * 0.6, 0);
        if (BlockSystem.blocks(t, ts, player.position())) {
            HitKind k = BlockSystem.absorb(t, ts, 3, now);
            NetworkManager.sendHit(player, t, k, pos);
            return false;
        }
        t.invulnerableTime = 0;
        boolean damaged = t.hurt(ModDamageTypes.punch(player), damage);
        if (!damaged) return false;
        if (!t.isAlive()) {
            NetworkManager.sendHit(player, t, HitKind.HIT, pos);
            return true;
        }
        ts.bufferedM1 = false;
        ts.blockHeld = false;
        effect.accept(ts);
        if (reaction != null) CombatSystem.playOnMob(t, reaction);
        NetworkManager.sendHit(player, t, kind, pos, reaction);
        return true;
    }

    private static List<LivingEntity> around(ServerPlayer player, Vec3 c, double r) {
        return player.level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 1.0),
                t -> t != player && HitboxSystem.isValidTarget(player, t));
    }

    private static boolean inSight(ServerPlayer player, Vec3 from, LivingEntity t) {
        Vec3 to = t.position().add(0, t.getBbHeight() * 0.5, 0);
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    /** Ends the combo cleanly: control back to the player, everybody told. */
    public static void end(ServerPlayer player, CombatState s) {
        boolean ownAction = s.is(CombatStateType.ATTACKING) && s.attack != null && s.attack.action().isFireCombo();
        s.fireStep = NONE;
        s.fireTarget = -1;
        if (ownAction) {
            s.setType(CombatStateType.IDLE, -1);
            s.selfDirty = true;
        }
        NetworkManager.sendFire(player, -1, -1);
    }

    private static LivingEntity target(ServerPlayer player, CombatState s) {
        if (s.fireTarget < 0) return null;
        Entity e = player.level().getEntity(s.fireTarget);
        return e instanceof LivingEntity l && l.isAlive() && !l.isRemoved() ? l : null;
    }
}
