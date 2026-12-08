package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.data.AttackDefinition;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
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

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 3 - Shadow (key C, the blade demon). The player sets himself, then rushes along his view for up to 3 s
 * trailing black (the rush itself is his client's movement, steered with the camera). Running into somebody: he
 * blinks to 7 blocks behind it, facing it; it is stunned, wrapped in a black aura. Two black copies of the player
 * appear at its sides and strike it one after the other, then the player himself flashes in and cuts an X that
 * throws it away. Server side: the timeline, the hits, the blinks; the clients draw the copies and the effects
 * from {@link NetworkManager.ShadowMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class ShadowSystem {
    /** Phases sent to the clients. */
    public static final int READY = 0, RUSH = 1, TELEPORT = 2, CLONES = 3, CLONE_A = 4, CLONE_B = 5, FINAL = 6, HIT = 7, END = 8;

    private static final class Shadow {
        final LivingEntity attacker;
        LivingEntity target;
        int phase = READY;
        int ticks;
        Vec3 dir = new Vec3(0, 0, 1);
        Vec3 blinkFrom, blinkTo;

        Shadow(LivingEntity attacker) {
            this.attacker = attacker;
        }
    }

    private static final Map<LivingEntity, Shadow> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Shadow> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private ShadowSystem() {}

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

    // ================================================================== start
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Shadow(player));
        READY_AT.put(player, player.level().getGameTime() + cfg.shadowCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.SHADOW_READY, -1);
        NetworkManager.sendShadow(player, null, READY, cfg.shadowCooldownTicks, player.position(), Vec3.ZERO);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Shadow sh = ACTIVE.get(e);
        if (sh == null) return;
        CombatConfig cfg = CombatConfig.get();
        sh.ticks++;
        LivingEntity a = sh.attacker;
        CombatState as = CombatStates.get(a);
        if (!a.isAlive() || as.type().isIncapacitated() || LimbSystem.cannotFight(a)) {
            finish(sh);
            return;
        }
        switch (sh.phase) {
            case READY -> {
                if (sh.ticks >= cfg.shadowWindup) {
                    sh.phase = RUSH;
                    sh.ticks = 0;
                    a.fallDistance = 0;
                    NetworkManager.sendAction(a, CombatAction.SHADOW_RUSH, -1);
                    NetworkManager.sendShadow(a, null, RUSH, cooldownLeft(a), a.position(), Vec3.ZERO);
                }
            }
            case RUSH -> {
                // the client runs; here: did he run into somebody?
                a.fallDistance = 0;
                LivingEntity t = contact(a);
                if (t != null) {
                    blinkBehind(sh, t, cfg);
                } else if (sh.ticks >= cfg.shadowRushTicks) {
                    NetworkManager.sendAction(a, CombatAction.COMBAT_STANCE, -1);
                    finish(sh);
                }
            }
            default -> hold(sh, cfg);
        }
    }

    /** The first body the rushing player touches (in front of him or right on him). */
    private static LivingEntity contact(LivingEntity a) {
        float yaw = a.getYRot() * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        AABB box = a.getBoundingBox().inflate(0.9, 0.3, 0.9).expandTowards(fwd.scale(1.0));
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : a.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != a && e.isAlive() && !e.isSpectator()
                && e.isAttackable() && !(e instanceof ArmorStand) && !(e instanceof Player p && p.isCreative())
                && !ImpaleSystem.isHeld(e) && !TendrilSystem.isHeld(e) && !HELD.containsKey(e))) {
            double d = e.distanceToSqr(a);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    /** A blink to shadowBehind blocks behind the target (as seen from where he came from), facing it. */
    private static void blinkBehind(Shadow sh, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = sh.attacker;
        Vec3 d = new Vec3(t.getX() - a.getX(), 0, t.getZ() - a.getZ());
        if (d.lengthSqr() < 1e-4) {
            float yaw = a.getYRot() * Mth.DEG_TO_RAD;
            d = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        }
        sh.dir = d.normalize();
        sh.target = t;
        sh.phase = TELEPORT;
        sh.ticks = 0;
        HELD.put(t, sh);
        // the target: stunned in place, no AI, its arms down
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, cfg.shadowEnd + 20);
        ts.blockHeld = false;
        ts.bufferedM1 = false;
        ts.attack = null;
        ts.selfDirty = true;
        t.setDeltaMovement(Vec3.ZERO);
        if (t instanceof Mob mob) MobControl.hold(mob);
        CombatSystem.playReaction(t, CombatAction.STUN_DAZED);
        // where he lands: shadowBehind behind it, nearer if a wall is in the way
        Vec3 spot = null;
        for (double dist = cfg.shadowBehind; dist >= 1.5 && spot == null; dist -= 0.5) {
            Vec3 p = t.position().add(sh.dir.scale(dist));
            for (double dy : new double[]{0, 1, -1, 2, -2}) {
                Vec3 q = p.add(0, dy, 0);
                if (fits(a, q) && !fits(a, q.add(0, -0.6, 0))) {
                    spot = q;
                    break;
                }
            }
            if (spot == null && fits(a, p)) spot = p;
        }
        if (spot == null) spot = a.position();
        NetworkManager.sendShadow(a, t, TELEPORT, cooldownLeft(a), t.position(), sh.dir);
        place(a, spot, t.position());
        NetworkManager.sendAction(a, CombatAction.SHADOW_WAIT, -1);
    }

    private static boolean fits(LivingEntity e, Vec3 at) {
        return e.level().noCollision(e, e.getBoundingBox().move(at.subtract(e.position())).deflate(0.02));
    }

    /** Moves a body there (players too), facing 'look'. */
    private static void place(LivingEntity e, Vec3 at, Vec3 look) {
        Vec3 to = look.subtract(at);
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        e.setDeltaMovement(Vec3.ZERO);
        e.fallDistance = 0;
        if (e instanceof ServerPlayer sp) {
            sp.connection.teleport(at.x, at.y, at.z, yaw, 8f);
        } else {
            e.moveTo(at.x, at.y, at.z, yaw, e.getXRot());
            e.setYHeadRot(yaw);
            e.setYBodyRot(yaw);
            e.hurtMarked = true;
        }
    }

    /** From the blink on: the copies, their strikes, the flash-in and the X. */
    private static void hold(Shadow sh, CombatConfig cfg) {
        LivingEntity a = sh.attacker, t = sh.target;
        if (t == null || t.isRemoved() || (!t.isAlive() && sh.phase < HIT)) {
            finish(sh);
            return;
        }
        int k = sh.ticks;
        if (sh.phase < FINAL) {
            Vec3 v = a.getDeltaMovement();
            a.setDeltaMovement(0, Math.min(0, v.y), 0);
        }
        if (sh.phase < HIT && t instanceof ServerPlayer sp && k % 5 == 0) sp.connection.teleport(t.getX(), t.getY(), t.getZ(), t.getYRot(), t.getXRot());
        if (k == cfg.shadowClonesAt) {
            sh.phase = CLONES;
            NetworkManager.sendShadow(a, t, CLONES, cooldownLeft(a), t.position(), sh.dir);
        }
        if (k == cfg.shadowCloneAAt) {
            sh.phase = CLONE_A;
            NetworkManager.sendShadow(a, t, CLONE_A, cooldownLeft(a), t.position(), sh.dir);
        }
        if (k == cfg.shadowCloneAAt + cfg.shadowCloneDash) cloneHit(sh, CombatAction.STUN_HEAD_R, cfg);
        if (k == cfg.shadowCloneBAt) {
            sh.phase = CLONE_B;
            NetworkManager.sendShadow(a, t, CLONE_B, cooldownLeft(a), t.position(), sh.dir);
        }
        if (k == cfg.shadowCloneBAt + cfg.shadowCloneDash) cloneHit(sh, CombatAction.STUN_HEAD_L, cfg);
        if (k == cfg.shadowFinalAt) {
            sh.phase = FINAL;
            sh.blinkFrom = a.position();
            // he arrives right against it, on his side of it
            Vec3 to = t.position().add(sh.dir.scale(1.25));
            sh.blinkTo = fits(a, to) ? to : t.position().add(sh.dir.scale(1.6));
            NetworkManager.sendAction(a, CombatAction.SHADOW_X, -1);
            NetworkManager.sendShadow(a, t, FINAL, cooldownLeft(a), t.position(), sh.dir);
        }
        if (sh.phase == FINAL && k > cfg.shadowFinalAt && k <= cfg.shadowFinalAt + cfg.shadowFinalDash) {
            float u = (k - cfg.shadowFinalAt) / (float) cfg.shadowFinalDash;
            place(a, sh.blinkFrom.lerp(sh.blinkTo, u), t.position());
        }
        if (k == cfg.shadowFinalAt + cfg.shadowFinalDash + 1) finalHit(sh, cfg);
        if (k >= cfg.shadowEnd) finish(sh);
    }

    /** A copy's strike: damage, a stun animation, a little shove away from it. */
    private static void cloneHit(Shadow sh, CombatAction reaction, CombatConfig cfg) {
        LivingEntity a = sh.attacker, t = sh.target;
        Vec3 side = new Vec3(-sh.dir.z, 0, sh.dir.x).scale(reaction == CombatAction.STUN_HEAD_R ? 1 : -1);
        CombatState ts = CombatStates.get(t);
        t.invulnerableTime = 0;
        t.hurt(dev.bgblades.registry.ModDamageTypes.punch(a), cfg.shadowCloneDamage);
        if (!t.isAlive()) return;
        LimbSystem.onCombatHit(a, t, cfg.shadowCloneDamage, false);
        ts.setType(CombatStateType.HITSTUN, cfg.shadowEnd);
        ts.selfDirty = true;
        CombatSystem.playReaction(t, reaction);
        // shoved from the side the copy came from
        CombatSystem.setVelocity(t, side.scale(-0.12));
        NetworkManager.sendHit(a, t, HitKind.HIT, t.position().add(0, t.getBbHeight() * 0.6, 0), reaction, CombatAction.DASH_SLASH, 0);
    }

    /** The real one: an X that throws it away (the 4th M1's finisher: the big X, the flight, the knockdown). */
    private static void finalHit(Shadow sh, CombatConfig cfg) {
        LivingEntity a = sh.attacker, t = sh.target;
        sh.phase = HIT;
        HELD.remove(t);
        NetworkManager.sendShadow(a, t, HIT, cooldownLeft(a), t.position(), sh.dir);
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.IDLE, -1);
        ts.invulnerableUntil = 0;
        CombatSystem.applyHit(a, t, AttackDefinition.of(CombatAction.M1_4), cfg.shadowFinalDamage, 0);
    }

    private static void finish(Shadow sh) {
        ACTIVE.remove(sh.attacker);
        LivingEntity t = sh.target;
        if (t != null && HELD.get(t) == sh) {
            HELD.remove(t);
            if (t.isAlive()) {
                CombatState ts = CombatStates.get(t);
                if (ts.is(CombatStateType.HITSTUN)) {
                    ts.setType(CombatStateType.HITSTUN, 8);
                    ts.selfDirty = true;
                }
            }
        }
        NetworkManager.sendShadow(sh.attacker, t, END, cooldownLeft(sh.attacker), sh.attacker.position(), sh.dir);
    }

    /** Held in the black aura: it cannot hit anybody. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getDirectEntity() instanceof LivingEntity src && HELD.containsKey(src)) event.setCanceled(true);
    }
}
