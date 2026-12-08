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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 3 - Rising slash (key C, the blade demon): a cut from low to high throws the body up violently; the
 * player leaps straight after it, behind it and a little above, and drives it into the ground with both blades:
 * a devastating impact (damage, knocked down, the ground breaks, everything round shoved away). Server side: the
 * timeline, the hit, the two bodies moved along their paths; the clients get {@link NetworkManager.RisingMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class RisingSystem {
    /** Phases sent to the clients. */
    public static final int START = 0, LAUNCH = 1, LEAP = 2, SLAM = 3, IMPACT = 4, MISS = 5, END = 6;

    private static final class Rising {
        final LivingEntity attacker;
        LivingEntity target;
        int phase = START;
        int ticks;
        /** The attacker's way (flat) when he cut; the ground under the target; where the leap starts. */
        Vec3 fwd;
        double ground, topY;
        Vec3 targetAt, leapFrom;

        Rising(LivingEntity attacker) {
            this.attacker = attacker;
        }
    }

    private static final Map<LivingEntity, Rising> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Rising> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private RisingSystem() {}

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
        Rising r = new Rising(player);
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        r.fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        ACTIVE.put(player, r);
        READY_AT.put(player, player.level().getGameTime() + cfg.risingCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.RISING_UP, -1);
        NetworkManager.sendRising(player, null, START, cfg.risingCooldownTicks, player.position(), r.fwd);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Rising r = ACTIVE.get(e);
        if (r == null) return;
        CombatConfig cfg = CombatConfig.get();
        r.ticks++;
        LivingEntity a = r.attacker;
        CombatState as = CombatStates.get(a);
        if (!a.isAlive() || as.type().isIncapacitated() || LimbSystem.cannotFight(a)) {
            finish(r);
            return;
        }
        a.fallDistance = 0;
        switch (r.phase) {
            case START -> {
                Vec3 v = a.getDeltaMovement();
                a.setDeltaMovement(v.x * 0.5, v.y, v.z * 0.5);
                if (r.ticks >= cfg.risingStartup && r.ticks < cfg.risingStartup + cfg.risingActive) {
                    LivingEntity t = find(a, r.fwd, cfg);
                    if (t != null) launch(r, t, cfg);
                } else if (r.ticks >= cfg.risingStartup + cfg.risingActive) {
                    r.phase = MISS;
                    r.ticks = 0;
                    NetworkManager.sendRising(a, null, MISS, cooldownLeft(a), a.position(), r.fwd);
                }
            }
            case MISS -> {
                if (r.ticks >= cfg.risingMissRecovery) finish(r);
            }
            default -> air(r, cfg);
        }
    }

    /** The body the upward cut catches: in front, within reach, the nearest. */
    private static LivingEntity find(LivingEntity a, Vec3 fwd, CombatConfig cfg) {
        AABB box = a.getBoundingBox().inflate(cfg.risingRange, 1.0, cfg.risingRange);
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : a.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != a && e.isAlive() && !e.isSpectator()
                && e.isAttackable() && !(e instanceof ArmorStand) && !(e instanceof Player p && p.isCreative())
                && !ImpaleSystem.isHeld(e) && !TendrilSystem.isHeld(e) && !HELD.containsKey(e))) {
            Vec3 d = new Vec3(e.getX() - a.getX(), 0, e.getZ() - a.getZ());
            double dist = d.length() - e.getBbWidth() * 0.5;
            if (dist > cfg.risingRange) continue;
            if (d.lengthSqr() > 0.04 && d.normalize().dot(fwd) < 0.55) continue; // in front only
            if (dist < bestD) {
                bestD = dist;
                best = e;
            }
        }
        return best;
    }

    /** Caught: thrown up. */
    private static void launch(Rising r, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = r.attacker;
        CombatState ts = CombatStates.get(t);
        if (ts.is(CombatStateType.BLOCKING) && BlockSystem.isInFront(t, a.position())) {
            // the guard holds: a clang, nothing more
            NetworkManager.sendHit(a, t, HitKind.BLOCKED, t.position().add(0, t.getBbHeight() * 0.6, 0), null, CombatAction.RISING_UP, 0);
            r.phase = MISS;
            r.ticks = 0;
            NetworkManager.sendRising(a, null, MISS, cooldownLeft(a), a.position(), r.fwd);
            return;
        }
        r.target = t;
        r.phase = LAUNCH;
        r.ticks = 0;
        r.targetAt = t.position();
        // the ground under it (where it will be slammed)
        BlockHitResult down = t.level().clip(new ClipContext(t.position().add(0, 0.5, 0), t.position().add(0, -8, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, t));
        r.ground = down.getType() == HitResult.Type.MISS ? t.getY() : down.getLocation().y;
        // as high as there is room for
        double top = cfg.risingHeight;
        for (double h = 0.5; h <= cfg.risingHeight; h += 0.5) {
            if (!fits(t, r.targetAt.add(0, h, 0))) {
                top = h - 0.5;
                break;
            }
        }
        r.topY = r.targetAt.y + Math.max(0.5, top);
        HELD.put(t, r);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.risingUpDamage);
        if (!t.isAlive()) {
            HELD.remove(t);
            finish(r);
            return;
        }
        LimbSystem.onCombatHit(a, t, cfg.risingUpDamage, false);
        ts.setType(CombatStateType.HITSTUN, cfg.risingEnd + 20);
        ts.blockHeld = false;
        ts.bufferedM1 = false;
        ts.attack = null;
        ts.selfDirty = true;
        t.setNoGravity(true);
        if (t instanceof Mob mob) MobControl.hold(mob);
        CombatSystem.playReaction(t, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(a, t, HitKind.HIT, t.position().add(0, t.getBbHeight() * 0.5, 0), null, CombatAction.RISING_UP, 0);
        NetworkManager.sendRising(a, t, LAUNCH, cooldownLeft(a), t.position(), r.fwd);
    }

    /** Up, the leap after it, the slam down, the impact. */
    private static void air(Rising r, CombatConfig cfg) {
        LivingEntity a = r.attacker, t = r.target;
        if (t == null || t.isRemoved() || (!t.isAlive() && r.phase < IMPACT)) {
            finish(r);
            return;
        }
        int k = r.ticks;
        // the body: up fast, slowing at the top, hanging there until the blades come down
        double ty;
        int fallStart = cfg.risingSlamAt, fallEnd = cfg.risingSlamAt + cfg.risingFallTicks;
        if (k <= cfg.risingLiftTicks) {
            float u = k / (float) cfg.risingLiftTicks;
            ty = Mth.lerp(1 - (1 - u) * (1 - u), r.targetAt.y, r.topY);
        } else if (k < fallStart) {
            ty = r.topY;
        } else {
            float u = Math.min(1f, (k - fallStart) / (float) cfg.risingFallTicks);
            ty = Mth.lerp(u * u, r.topY, r.ground);
        }
        Vec3 tp = new Vec3(r.targetAt.x, ty, r.targetAt.z);
        if (r.phase < IMPACT) place(t, tp, t.position().subtract(r.fwd), false);
        // the attacker: the leap, from where he is to behind the body and a little above, then down with it
        Vec3 behind = new Vec3(r.targetAt.x, 0, r.targetAt.z).add(r.fwd.scale(1.15));
        if (k == cfg.risingLeapStart) {
            r.phase = LEAP;
            r.leapFrom = a.position();
            NetworkManager.sendAction(a, CombatAction.RISING_LEAP, -1);
            NetworkManager.sendRising(a, t, LEAP, cooldownLeft(a), tp, r.fwd);
        }
        if (r.leapFrom != null && r.phase < IMPACT) {
            Vec3 at;
            if (k <= cfg.risingLeapStart + cfg.risingLeapTicks) {
                float u = (k - cfg.risingLeapStart) / (float) cfg.risingLeapTicks;
                Vec3 to = new Vec3(behind.x, r.topY + 1.0, behind.z);
                Vec3 flat = r.leapFrom.lerp(to, u);
                // an arc, over the body
                at = new Vec3(flat.x, Mth.lerp(u, r.leapFrom.y, to.y) + Math.sin(Math.PI * u) * 1.6, flat.z);
            } else if (k < fallStart) {
                at = new Vec3(behind.x, r.topY + 1.0, behind.z);
            } else {
                at = new Vec3(behind.x, Math.max(r.ground, ty + 1.0 * (1 - Math.min(1f, (k - fallStart) / (float) cfg.risingFallTicks))), behind.z);
            }
            if (fits(a, at)) place(a, at, t.position().add(0, 0, 0), true);
        }
        if (k == cfg.risingSlamAt - 3) {
            r.phase = SLAM;
            NetworkManager.sendAction(a, CombatAction.RISING_SLAM, -1);
            NetworkManager.sendRising(a, t, SLAM, cooldownLeft(a), tp, r.fwd);
        }
        if (k == fallEnd) impact(r, cfg);
        if (k >= cfg.risingEnd) finish(r);
    }

    private static boolean fits(LivingEntity e, Vec3 at) {
        return e.level().noCollision(e, e.getBoundingBox().move(at.subtract(e.position())).deflate(0.05));
    }

    /** Moves a body (players too) facing 'look'. */
    private static void place(LivingEntity e, Vec3 at, Vec3 look, boolean pitchDown) {
        Vec3 to = look.subtract(at);
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        e.setDeltaMovement(Vec3.ZERO);
        e.fallDistance = 0;
        if (e instanceof ServerPlayer sp) {
            float pitch = pitchDown ? (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * Mth.RAD_TO_DEG) : sp.getXRot();
            sp.connection.teleport(at.x, at.y, at.z, yaw, pitch);
        } else {
            e.moveTo(at.x, at.y, at.z, yaw, e.getXRot());
            e.setYHeadRot(yaw);
            e.setYBodyRot(yaw);
            e.hurtMarked = true;
        }
    }

    /** Into the ground: the damage, knocked down on the spot, the shock round it. */
    private static void impact(Rising r, CombatConfig cfg) {
        LivingEntity a = r.attacker, t = r.target;
        r.phase = IMPACT;
        HELD.remove(t);
        t.setNoGravity(false);
        Vec3 at = new Vec3(r.targetAt.x, r.ground, r.targetAt.z);
        if (fits(t, at)) place(t, at, at.subtract(r.fwd), false);
        NetworkManager.sendRising(a, t, IMPACT, cooldownLeft(a), at, r.fwd);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.risingSlamDamage);
        if (t.isAlive()) {
            LimbSystem.onCombatHit(a, t, cfg.risingSlamDamage, true);
            CombatState ts = CombatStates.get(t);
            ts.setType(CombatStateType.KNOCKDOWN, cfg.risingKnockdownTicks);
            ts.knockdownX = t.getX();
            ts.knockdownZ = t.getZ();
            ts.knockdownOnLand = false;
            ts.hoverTicks = 0;
            ts.bufferedM1 = false;
            ts.blockHeld = false;
            ts.attack = null;
            ts.selfDirty = true;
            CombatSystem.setVelocity(t, new Vec3(0, -0.4, 0));
            CombatSystem.playKnockdown(t);
            NetworkManager.sendHit(a, t, HitKind.KNOCKDOWN, at.add(0, 0.3, 0), null, CombatAction.RISING_SLAM, 0);
        }
        // the shock wave: everybody else close by shoved away and hurt
        AABB box = new AABB(at, at).inflate(cfg.risingShockRadius, 1.5, cfg.risingShockRadius);
        for (LivingEntity o : a.level().getEntitiesOfClass(LivingEntity.class, box, o -> o != a && o != t && o.isAlive()
                && !(o instanceof ArmorStand) && !(o instanceof Player p && (p.isCreative() || p.isSpectator())))) {
            Vec3 d = new Vec3(o.getX() - at.x, 0, o.getZ() - at.z);
            double dist = d.length();
            if (dist > cfg.risingShockRadius) continue;
            Vec3 dir = dist < 1e-3 ? r.fwd : d.scale(1 / dist);
            o.invulnerableTime = 0;
            o.hurt(ModDamageTypes.punch(a), cfg.risingShockDamage);
            CombatSystem.setVelocity(o, dir.scale(0.9 * (1.2 - dist / cfg.risingShockRadius)).add(0, 0.35, 0));
            if (o instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        }
    }

    private static void finish(Rising r) {
        ACTIVE.remove(r.attacker);
        LivingEntity t = r.target;
        if (t != null && HELD.get(t) == r) {
            HELD.remove(t);
            t.setNoGravity(false);
            if (t.isAlive()) {
                CombatState ts = CombatStates.get(t);
                ts.setType(CombatStateType.HITSTUN, 8);
                ts.selfDirty = true;
            }
        }
        NetworkManager.sendRising(r.attacker, t, END, cooldownLeft(r.attacker), r.attacker.position(), r.fwd == null ? Vec3.ZERO : r.fwd);
    }

    /** Thrown up: it cannot hit anybody. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getDirectEntity() instanceof LivingEntity src && HELD.containsKey(src)) event.setCanceled(true);
    }
}
