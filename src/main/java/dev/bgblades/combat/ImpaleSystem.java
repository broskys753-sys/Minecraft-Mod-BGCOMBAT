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
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 1 - Impale (key Z, transformed, right forearm whole): a thrust with the right blade. A target in reach is
 * run through and lifted half a block on the blade; it hangs there stunned, kicking and clutching the blade, for
 * impaleHoldTicks, the attacker staring it in the eyes; then the attacker flings it off to the right (it flies,
 * slams down, lies there, gets up). Server side; clients follow through {@link NetworkManager.ImpaleMsg} and the
 * usual action / hit messages.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class ImpaleSystem {
    /** Phases sent to the clients. */
    public static final int STAB = 0, HIT = 1, THROW = 2, MISS = 3, END = 4,
    /** The "final": the impale would kill - second blade in (FINAL), then torn in half (TEAR). */
    FINAL = 5, TEAR = 6;

    private static final class Impale {
        final LivingEntity attacker;
        LivingEntity target;
        int phase = STAB;
        int ticks;
        /** The whole impale would kill the target: the final (torn in half) instead of the throw. */
        boolean lethal;

        Impale(LivingEntity attacker) {
            this.attacker = attacker;
        }
    }

    private static final Map<LivingEntity, Impale> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Impale> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    /** Test hook: the ability ready again at once. */
    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }
    private ImpaleSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static boolean isHeld(LivingEntity e) {
        return HELD.containsKey(e);
    }

    /** Ticks left before the ability is ready again. */
    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    // ================================================================== start
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        LimbSystem.Limbs limbs = LimbSystem.get(player);
        boolean bladeOk = limbs == null || limbs.cut[LimbSystem.ARM_R] == LimbSystem.INTACT;
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || !bladeOk || ACTIVE.containsKey(player)
                || cooldownLeft(player) > 0 || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Impale im = new Impale(player);
        ACTIVE.put(player, im);
        READY_AT.put(player, player.level().getGameTime() + cfg.impaleCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.IMPALE_STAB, -1);
        NetworkManager.sendImpale(player, null, STAB, cfg.impaleCooldownTicks);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Impale im = ACTIVE.get(e);
        if (im == null) return;
        CombatConfig cfg = CombatConfig.get();
        im.ticks++;
        LivingEntity a = im.attacker;
        // the attacker stays planted
        Vec3 v = a.getDeltaMovement();
        a.setDeltaMovement(0, Math.min(0, v.y), 0);

        // anything that breaks the attacker (hit, stunned, dead, cut right forearm) drops the target
        CombatState as = CombatStates.get(a);
        LimbSystem.Limbs limbs = LimbSystem.get(a);
        boolean broken = !a.isAlive() || as.type().isIncapacitated() || LimbSystem.cannotFight(a)
                || (limbs != null && limbs.cut[LimbSystem.ARM_R] != LimbSystem.INTACT);
        if (broken) {
            finish(im, true);
            return;
        }
        switch (im.phase) {
            case STAB -> {
                if (im.ticks >= cfg.impaleStartup) {
                    LivingEntity t = findTarget(a, cfg);
                    if (t == null) {
                        im.phase = MISS;
                        im.ticks = 0;
                        NetworkManager.sendImpale(a, null, MISS, cooldownLeft(a));
                    } else {
                        runThrough(im, t, cfg);
                    }
                }
            }
            case HIT -> {
                LivingEntity t = im.target;
                if (t == null || !t.isAlive() || t.isRemoved()) {
                    finish(im, true);
                    return;
                }
                holdTarget(im, t, cfg);
                // blood keeps running: a little damage while it hangs there
                if (!im.lethal && im.ticks % Math.max(1, cfg.impaleBleedInterval) == 0) {
                    t.invulnerableTime = 0;
                    t.hurt(ModDamageTypes.bleed(t), cfg.impaleBleedDamage);
                }
                if (im.lethal && im.ticks >= cfg.impaleFinalHoldTicks) {
                    // the final: the left blade goes in too
                    im.phase = FINAL;
                    im.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.IMPALE_FINAL, -1);
                    NetworkManager.sendImpale(a, t, FINAL, cooldownLeft(a));
                    return;
                }
                if (im.ticks >= cfg.impaleHoldTicks) {
                    im.phase = THROW;
                    im.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.IMPALE_THROW, -1);
                    NetworkManager.sendImpale(a, t, THROW, cooldownLeft(a));
                }
            }
            case THROW -> {
                LivingEntity t = im.target;
                if (t != null && t.isAlive() && im.ticks < cfg.impaleThrowRelease) holdTarget(im, t, cfg);
                if (im.ticks == cfg.impaleThrowRelease && t != null && t.isAlive()) fling(im, t, cfg);
                if (im.ticks >= cfg.impaleThrowTicks) finish(im, false);
            }
            case FINAL -> {
                LivingEntity t = im.target;
                if (t == null || t.isRemoved()) {
                    finish(im, false);
                    return;
                }
                if (im.ticks < cfg.impaleFinalTear) holdTarget(im, t, cfg);
                if (im.ticks == cfg.impaleFinalTear) tear(im, t);
                if (im.ticks >= cfg.impaleFinalTicks) finish(im, false);
            }
            case MISS -> {
                if (im.ticks >= cfg.impaleMissRecovery) finish(im, false);
            }
            default -> finish(im, false);
        }
    }

    /** The nearest body right in front, within the blade's reach. */
    @Nullable
    private static LivingEntity findTarget(LivingEntity a, CombatConfig cfg) {
        float rad = a.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        AABB box = a.getBoundingBox().expandTowards(fwd.scale(cfg.impaleRange)).inflate(0.6, 0.4, 0.6);
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : a.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != a && e.isAlive() && !e.isSpectator()
                && e.isAttackable() && !(e instanceof ArmorStand) && !(e instanceof Player p && p.isCreative()) && !HELD.containsKey(e)
                && !TendrilSystem.isHeld(e) && !RushSystem.isHeld(e) && !CounterSystem.isHeld(e) && !ShadowSlashSystem.isHeld(e))) {
            Vec3 to = new Vec3(e.getX() - a.getX(), 0, e.getZ() - a.getZ());
            double d = to.length();
            if (d > cfg.impaleRange + e.getBbWidth() * 0.5) continue;
            if (d > 1e-3 && to.scale(1 / d).dot(fwd) < 0.55) continue;
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    private static void runThrough(Impale im, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = im.attacker;
        CombatState ts = CombatStates.get(t);
        if (ts.is(CombatStateType.BLOCKING) && BlockSystem.isInFront(t, a.position())) {
            // blocked: the blade glances off the guard, no impale
            if (ts.guard > 0) ts.guard = Math.max(0f, ts.guard - cfg.impaleGuardDamage);
            NetworkManager.sendHit(a, t, HitKind.BLOCKED, t.position().add(0, t.getBbHeight() * 0.6, 0), null, CombatAction.IMPALE_STAB, 0);
            im.phase = MISS;
            im.ticks = 0;
            NetworkManager.sendImpale(a, null, MISS, cooldownLeft(a));
            return;
        }
        im.target = t;
        im.phase = HIT;
        im.ticks = 0;
        HELD.put(t, im);
        // would the whole impale (thrust, bleeding, throw) kill it? Then the final, with the left blade too
        float total = cfg.impaleDamage + (cfg.impaleHoldTicks / Math.max(1, cfg.impaleBleedInterval)) * cfg.impaleBleedDamage + cfg.impaleThrowDamage;
        LimbSystem.Limbs al = LimbSystem.get(a);
        boolean leftBlade = al == null || al.cut[LimbSystem.ARM_L] == LimbSystem.INTACT;
        im.lethal = cfg.impaleFinalEnabled && leftBlade && t.getHealth() <= total;
        t.invulnerableTime = 0;
        float first = im.lethal ? Math.min(cfg.impaleDamage, Math.max(0f, t.getHealth() - 1f)) : cfg.impaleDamage;
        if (first > 0) t.hurt(ModDamageTypes.punch(a), first);
        if (!t.isAlive()) {
            finish(im, true);
            return;
        }
        // stunned on the blade: no attacks, no moves, its own animations overridden
        int hold = cfg.impaleHoldTicks + cfg.impaleThrowRelease + 4;
        ts.setType(CombatStateType.HITSTUN, hold);
        ts.blockHeld = false;
        ts.bufferedM1 = false;
        ts.attack = null;
        ts.selfDirty = true;
        t.setNoGravity(true);
        // no AI on the blade: no punches, no Epic Fight attack animations holding it in place
        if (t instanceof Mob mob) MobControl.hold(mob);
        holdTarget(im, t, cfg);
        CombatSystem.playReaction(t, CombatAction.IMPALED);
        NetworkManager.sendAction(a, CombatAction.IMPALE_HOLD, -1);
        NetworkManager.sendImpale(a, t, HIT, cooldownLeft(a));
    }

    /** Where the target hangs: on the blade in front of the attacker, lifted half a block, facing it. */
    private static void holdTarget(Impale im, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = im.attacker;
        float rad = a.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        Vec3 right = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
        float lift = im.phase == HIT ? Math.min(1f, im.ticks / 6f) * cfg.impaleLift : cfg.impaleLift;
        Vec3 at = a.position().add(fwd.scale(cfg.impaleHoldDistance)).add(right.scale(0.22)).add(0, lift, 0);
        float yaw = a.getYRot() + 180f;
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
        // keep the hanging animation on (mobs: Epic Fight's own would take over)
        if (!(t instanceof Player) && im.ticks % 20 == 10) CombatSystem.playReaction(t, CombatAction.IMPALED);
    }

    /** Flung off the blade to the attacker's right: flies, slams down, lies there, gets up. */
    private static void fling(Impale im, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = im.attacker;
        HELD.remove(t);
        t.setNoGravity(false);

        float rad = a.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
        Vec3 right = new Vec3(-Mth.cos(rad), 0, -Mth.sin(rad));
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.impaleThrowDamage);
        if (!t.isAlive()) return;
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.KNOCKDOWN, cfg.blastKnockdownTicks);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.fallOnLanding = true; ts.quietLanding = false;
        ts.fallTicks = cfg.blastKnockdownTicks;
        ts.selfDirty = true;
        double kb = 1.0 - Mth.clamp(t.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        Vec3 vel = right.scale(cfg.impaleThrowHorizontal * kb).add(fwd.scale(0.15)).add(0, cfg.impaleThrowVertical, 0);
        CombatSystem.setVelocity(t, vel); // mobs fly it with their AI off, back when they get up
        if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        CombatSystem.playReaction(t, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(a, t, HitKind.FINISHER, t.position().add(0, t.getBbHeight() * 0.55, 0), CombatAction.BLAST_FLYING,
                CombatAction.IMPALE_THROW, 0);
    }

    /** The final: arms flung apart, the body torn in two (top flies right, legs left) - dead. */
    private static void tear(Impale im, LivingEntity t) {
        LivingEntity a = im.attacker;
        HELD.remove(t);
        t.setNoGravity(false);
        // the clients replace the body with its two halves before it dies
        NetworkManager.sendImpale(a, t, TEAR, cooldownLeft(a));
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), 10000f);
        if (t.isAlive()) t.hurt(t.damageSources().genericKill(), Float.MAX_VALUE);
    }

    private static void finish(Impale im, boolean dropped) {
        ACTIVE.remove(im.attacker);
        LivingEntity t = im.target;
        if (t != null && HELD.get(t) == im) {
            HELD.remove(t);
            t.setNoGravity(false);
            if (dropped && t.isAlive()) {
                // let go: it falls off the blade, still dazed a moment
                CombatState ts = CombatStates.get(t);
                ts.setType(CombatStateType.HITSTUN, 10);
                ts.selfDirty = true;
            }
        }
        NetworkManager.sendImpale(im.attacker, t, END, cooldownLeft(im.attacker));
    }

    /** Held on the blade: it cannot hit anybody. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getDirectEntity() instanceof LivingEntity src && HELD.containsKey(src)) event.setCanceled(true);
    }
}
