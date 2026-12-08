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
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Ability 3 - Choke (key C, the blade demon): the left blade drawn back into the forearm and a filament shot from
 * the left hand along the view, up to 10 blocks. A body it reaches is stunned, jerked in to the player and held up
 * by the throat in his left hand, half a block off the ground, kicking (the impale's struggle); he looks it in the
 * eyes for a second, stabs it 4 times with the right blade, throws it away with the left hand, and the left blade
 * comes back out. Server side; the clients follow through {@link NetworkManager.ChokeMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class ChokeSystem {
    /** Phases sent to the clients. */
    public static final int SHOOT = 0, MISS = 1, PIERCE = 2, YANK = 3, GRAB = 4, STABS = 5, STAB = 6, THROW = 7, REARM = 8, END = 9;

    private static final class Choke {
        final LivingEntity attacker;
        LivingEntity target;
        int phase = SHOOT;
        int ticks;
        Vec3 origin, dir;
        double length;
        /** While held: the attacker's way (flat) and his left, fixed when it is grabbed. */
        Vec3 fwd, left;
        Vec3 yankFrom;

        Choke(LivingEntity attacker) {
            this.attacker = attacker;
        }
    }

    private static final Map<LivingEntity, Choke> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Choke> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private ChokeSystem() {}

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

    private static boolean leftArmOk(LivingEntity e) {
        LimbSystem.Limbs l = LimbSystem.get(e);
        return l == null || l.cut[LimbSystem.ARM_L] == LimbSystem.INTACT;
    }

    // ================================================================== start
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || !leftArmOk(player) || ACTIVE.containsKey(player)
                || cooldownLeft(player) > 0 || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Choke c = new Choke(player);
        c.origin = player.position().add(0, player.getBbHeight() * 0.72, 0);
        c.dir = player.getLookAngle().normalize();
        ACTIVE.put(player, c);
        READY_AT.put(player, player.level().getGameTime() + cfg.chokeCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.CHOKE_SHOOT, -1);
        NetworkManager.sendChoke(player, null, SHOOT, cfg.chokeCooldownTicks, c.dir, 0f);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Choke c = ACTIVE.get(e);
        if (c == null) return;
        CombatConfig cfg = CombatConfig.get();
        c.ticks++;
        LivingEntity a = c.attacker;
        Vec3 v = a.getDeltaMovement();
        a.setDeltaMovement(0, Math.min(0, v.y), 0);
        CombatState as = CombatStates.get(a);
        if (!a.isAlive() || as.type().isIncapacitated() || LimbSystem.cannotFight(a) || !leftArmOk(a)) {
            finish(c);
            return;
        }
        switch (c.phase) {
            case SHOOT -> {
                if (c.ticks >= cfg.chokeStartup) extend(c, cfg);
            }
            case MISS -> {
                if (c.ticks == 6) {
                    c.phase = REARM;
                    c.ticks = 0;
                    NetworkManager.sendAction(a, CombatAction.CHOKE_REARM, -1);
                    NetworkManager.sendChoke(a, null, REARM, cooldownLeft(a), Vec3.ZERO, 0f);
                }
            }
            case REARM -> {
                if (c.ticks >= cfg.chokeRearmTicks) finish(c);
            }
            case PIERCE -> {
                if (gone(c)) return;
                hold(c.target, c.target.position(), a);
                if (c.ticks >= cfg.chokeStun) {
                    c.phase = YANK;
                    c.ticks = 0;
                    c.yankFrom = c.target.position();
                    NetworkManager.sendAction(a, CombatAction.CHOKE_YANK, -1);
                    NetworkManager.sendChoke(a, c.target, YANK, cooldownLeft(a), c.dir, (float) c.length);
                }
            }
            case YANK -> {
                if (gone(c)) return;
                float u = Math.min(1f, c.ticks / (float) Math.max(1, cfg.chokeYankTicks));
                Vec3 to = neck(c, a);
                Vec3 at = c.yankFrom.lerp(to, u * u).add(0, Math.sin(Math.PI * u) * 0.4, 0);
                if (fits(c.target, at)) hold(c.target, at, a);
                if (u >= 1f) {
                    c.phase = GRAB;
                    c.ticks = 0;
                    if (!(c.target instanceof Player)) CombatSystem.playReaction(c.target, CombatAction.IMPALED);
                    NetworkManager.sendAction(a, CombatAction.CHOKE_HOLD, -1);
                    NetworkManager.sendChoke(a, c.target, GRAB, cooldownLeft(a), c.fwd, 0f);
                }
            }
            default -> held(c, cfg);
        }
    }

    private static boolean gone(Choke c) {
        LivingEntity t = c.target;
        if (t == null || !t.isAlive() || t.isRemoved()) {
            finish(c);
            return true;
        }
        return false;
    }

    /** In the left hand, by the throat: in front of him, a little to his left, half a block off the ground. */
    private static Vec3 neck(Choke c, LivingEntity a) {
        if (c.fwd == null) {
            float yaw = a.getYRot() * Mth.DEG_TO_RAD;
            c.fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
            c.left = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        }
        return a.position().add(c.fwd.scale(0.95)).add(c.left.scale(0.22)).add(0, 0.5, 0);
    }

    /** The filament flies on: the first block or body along the way stops it. */
    private static void extend(Choke c, CombatConfig cfg) {
        LivingEntity a = c.attacker;
        double from = c.length, to = Math.min(cfg.chokeRange, c.length + cfg.chokeSpeed);
        Vec3 p0 = c.origin.add(c.dir.scale(from)), p1 = c.origin.add(c.dir.scale(to));
        BlockHitResult bh = a.level().clip(new ClipContext(p0, p1, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a));
        double blockAt = bh.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : from + bh.getLocation().distanceTo(p0);
        LivingEntity best = null;
        double bestAt = Double.MAX_VALUE;
        for (LivingEntity e : a.level().getEntitiesOfClass(LivingEntity.class, new AABB(p0, p1).inflate(1.0), e -> e != a && e.isAlive()
                && !e.isSpectator() && e.isAttackable() && !(e instanceof ArmorStand) && !(e instanceof Player p && p.isCreative())
                && !HELD.containsKey(e) && !ImpaleSystem.isHeld(e) && !TendrilSystem.isHeld(e))) {
            Optional<Vec3> hit = e.getBoundingBox().inflate(0.6).clip(p0, p1);
            if (hit.isEmpty()) continue;
            double d = from + hit.get().distanceTo(p0);
            if (d < bestAt) {
                bestAt = d;
                best = e;
            }
        }
        if (best != null && bestAt <= blockAt) {
            catchIt(c, best, cfg);
            return;
        }
        if (blockAt != Double.MAX_VALUE || to >= cfg.chokeRange - 1e-6) {
            c.length = Math.min(to, blockAt);
            c.phase = MISS;
            c.ticks = 0;
            NetworkManager.sendChoke(a, null, MISS, cooldownLeft(a), c.dir, (float) c.length);
            return;
        }
        c.length = to;
    }

    private static void catchIt(Choke c, LivingEntity t, CombatConfig cfg) {
        LivingEntity a = c.attacker;
        CombatState ts = CombatStates.get(t);
        if (ts.is(CombatStateType.BLOCKING) && BlockSystem.isInFront(t, a.position())) {
            NetworkManager.sendHit(a, t, HitKind.BLOCKED, t.position().add(0, t.getBbHeight() * 0.6, 0), null, CombatAction.CHOKE_SHOOT, 0);
            c.length = t.distanceTo(a);
            c.phase = MISS;
            c.ticks = 0;
            NetworkManager.sendChoke(a, null, MISS, cooldownLeft(a), c.dir, (float) c.length);
            return;
        }
        c.target = t;
        c.length = t.distanceTo(a);
        c.phase = PIERCE;
        c.ticks = 0;
        HELD.put(t, c);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.chokeCatchDamage);
        if (!t.isAlive()) {
            finish(c);
            return;
        }
        ts.setType(CombatStateType.HITSTUN, 20 * 6);
        ts.blockHeld = false;
        ts.bufferedM1 = false;
        ts.attack = null;
        ts.selfDirty = true;
        t.setNoGravity(true);
        if (t instanceof Mob mob) MobControl.hold(mob);
        CombatSystem.playReaction(t, CombatAction.TENDRIL_STUNNED);
        NetworkManager.sendChoke(a, t, PIERCE, cooldownLeft(a), c.dir, (float) c.length);
    }

    private static boolean fits(LivingEntity t, Vec3 at) {
        return t.level().noCollision(t, t.getBoundingBox().move(at.subtract(t.position())).deflate(0.05));
    }

    /** Puts the held body there (players too), facing the attacker. */
    private static void hold(LivingEntity t, Vec3 at, LivingEntity a) {
        Vec3 to = a.position().subtract(at);
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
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
    }

    /** Held by the throat: the stare, the stabs, the throw, the blade back out. */
    private static void held(Choke c, CombatConfig cfg) {
        LivingEntity a = c.attacker, t = c.target;
        int k = c.ticks;
        int stabsAt = cfg.chokeHoldTicks, throwAt = stabsAt + cfg.chokeStabs * cfg.chokeStabEvery;
        int releaseAt = throwAt + cfg.chokeThrowRelease, rearmAt = releaseAt + 6;
        if (c.phase < THROW || k < releaseAt) {
            if (gone(c)) return;
            hold(t, neck(c, a), a);
            if (!(t instanceof Player) && k % 20 == 0 && k > 0) CombatSystem.playReaction(t, CombatAction.IMPALED);
        }
        if (k == stabsAt) {
            c.phase = STABS;
            NetworkManager.sendAction(a, CombatAction.CHOKE_STABS, -1);
            NetworkManager.sendChoke(a, t, STABS, cooldownLeft(a), c.fwd, 0f);
        }
        for (int i = 0; i < cfg.chokeStabs; i++) {
            if (k == stabsAt + i * cfg.chokeStabEvery + cfg.chokeStabHit) stab(c, i, cfg);
        }
        if (k == throwAt) {
            c.phase = THROW;
            NetworkManager.sendAction(a, CombatAction.CHOKE_THROW, -1);
            NetworkManager.sendChoke(a, t, THROW, cooldownLeft(a), c.fwd, 0f);
        }
        if (k == releaseAt) fling(c, cfg);
        if (k == rearmAt) {
            // the blade back out: from here the REARM phase counts its own ticks and ends it
            c.phase = REARM;
            c.ticks = 0;
            NetworkManager.sendAction(a, CombatAction.CHOKE_REARM, -1);
            NetworkManager.sendChoke(a, t, REARM, cooldownLeft(a), c.fwd, 0f);
        }
    }

    /** The right blade in: damage, the body jerks. */
    private static void stab(Choke c, int i, CombatConfig cfg) {
        LivingEntity a = c.attacker, t = c.target;
        if (t == null || !t.isAlive()) return;
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.chokeStabDamage);
        NetworkManager.sendChoke(a, t, STAB, cooldownLeft(a), c.fwd, i);
        if (t.isAlive()) {
            CombatState ts = CombatStates.get(t);
            ts.setType(CombatStateType.HITSTUN, 20 * 4);
            ts.selfDirty = true;
        }
    }

    /** Thrown away with the left hand: off to his left and forward, knocked down where it lands. */
    private static void fling(Choke c, CombatConfig cfg) {
        LivingEntity a = c.attacker, t = c.target;
        HELD.remove(t);
        if (t == null) return;
        t.setNoGravity(false);
        if (!t.isAlive()) return;
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.KNOCKDOWN, 60);
        ts.knockdownX = Double.NaN;
        ts.knockdownZ = Double.NaN;
        ts.knockdownOnLand = false;
        ts.hoverTicks = 0;
        ts.fallOnLanding = true;
        ts.fallTicks = 60;
        ts.selfDirty = true;
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.chokeThrowDamage);
        if (!t.isAlive()) return;
        Vec3 way = c.fwd.scale(0.75).add(c.left.scale(0.66)).normalize();
        CombatSystem.setVelocity(t, way.scale(cfg.chokeThrowHorizontal).add(0, cfg.chokeThrowVertical, 0));
        if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
        CombatSystem.playReaction(t, CombatAction.BLAST_FLYING);
        NetworkManager.sendHit(a, t, HitKind.FINISHER, t.position().add(0, t.getBbHeight() * 0.55, 0), CombatAction.BLAST_FLYING,
                CombatAction.CHOKE_THROW, 0);
    }

    private static void finish(Choke c) {
        ACTIVE.remove(c.attacker);
        LivingEntity t = c.target;
        if (t != null && HELD.get(t) == c) {
            HELD.remove(t);
            t.setNoGravity(false);
            if (t.isAlive()) {
                CombatState ts = CombatStates.get(t);
                ts.setType(CombatStateType.HITSTUN, 8);
                ts.selfDirty = true;
            }
        }
        NetworkManager.sendChoke(c.attacker, t, END, cooldownLeft(c.attacker), Vec3.ZERO, 0f);
    }

    /** Held by the throat: it cannot hit anybody. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getSource().getDirectEntity() instanceof LivingEntity src && HELD.containsKey(src)) event.setCanceled(true);
    }
}
