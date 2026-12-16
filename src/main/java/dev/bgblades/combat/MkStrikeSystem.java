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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Malakor's ability 1 - the eye gouge (key Z, transformed). A cut down at a slant close to the vertical with the
 * left kama: it hurts, stuns and shoves the body ahead of him 2-3 blocks. He vanishes in black smoke and comes out
 * of black smoke right behind it, and cuts flat with the right kama: hurt, stunned, shoved on again. Black smoke once
 * more: he is behind its back and kicks it (mk_s1_kick): it flies about 4 blocks and goes down. If the whole move would
 * kill it (it is kept at 1 till then), the final (mk_s1_final, FK_*): the kick sends it rolling slowly 2 blocks along the
 * ground (mk_s1_rolled), he walks up to it, steps on it (it stops on its back), raises the right kama back twirling
 * it, stabs its head, tears it off, flings it away, takes the foot off. Server side; the clients get the phases (and where he
 * vanished and came out) through {@link NetworkManager.MkStrikeMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class MkStrikeSystem {
    /** Phases (sent to the clients). */
    public static final int CUT1 = 0, MISS = 1, HIT1 = 2, TP1 = 3, HIT2 = 4, TP2 = 5, GOUGE = 6, SPIN = 7, FALL = 8, IMPACT = 9, END = 10,
            F_TP = 11, F_CUT = 12, K_TP = 13, KICK = 14, F_KICK = 15, F_STEP = 16, F_HEAD = 17, F_RIP = 18, F_FLING = 19;
    /** The kick (mk_s1_kick) and the final (mk_s1_final) = anims_malakor K_* / FK_*. */
    public static final int K_KICK = 4, K_END = 14, FK_KICK = 4, FK_WALK0 = 12, FK_WALK1 = 40, FK_STEP = 42, FK_HEAD = 56, FK_RIP = 59,
            FK_FLING = 68, FK_OFF = 72, FK_END = 82;
    /** Internal phases. */
    private static final int P_CUT1 = 0, P_MISS = 1, P_PUSH1 = 2, P_CUT2 = 3, P_PUSH2 = 4, P_MOUNT = 5, P_SPIN = 6, P_FALL = 7, P_RECOVER = 8,
            P_FINAL = 9, P_KICK = 10;
    /** Ticks of the clips (tools/efanim/anims_malakor.py): cut 1 lands, cut 2 lands, the gouge, the turn, the fall, the rest. */
    public static final int HIT1_TICK = 6, HIT2_TICK = 6, GOUGE_TICK = 4, MOUNT_TICKS = 8, SPIN_TICKS = 12, FALL_TICKS = 10, RECOVER_TICKS = 14;
    /** The final (mk_s1_final): held in the crossed pose F_HOLD ticks, the two flat cuts at F_CUT_TICK, back in the stance at F_END. */
    public static final int F_HOLD = 6, F_CUT_TICK = 8, F_END = 18;
    /** The biped the clips are made for: hips height, hips -> neck, how far the hips slide back as it falls over. */
    public static final double HIPS = 0.764, SPINE = 0.62, SLIDE = 0.5, HIPS_DROP = 0.6, SEAT = 0.14, SEAT_BACK = 0.2;

    private static final class Strike {
        final LivingEntity owner;
        LivingEntity target;
        int phase = P_CUT1;
        int ticks;
        boolean lethal;
        Vec3 pushFrom, pushDir;
        /** On its shoulders: the way it faces at the start of the turn (degrees), and the scale of its body. */
        float baseYaw;
        double scale = 1.0;
        Vec3 feet;
        boolean flightGiven, couldFly;
        /** The final: the way it is kicked, the way its body lies (head that way), where it rolls from and to, where he
         *  walks from and to. */
        Vec3 kickDir, lieDir, rollFrom, rollTo, walkFrom, walkTo;

        Strike(LivingEntity owner) {
            this.owner = owner;
        }
    }

    private static final Map<LivingEntity, Strike> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Strike> HELD = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> NO_FALL_UNTIL = new WeakHashMap<>();

    private MkStrikeSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static boolean isHeld(LivingEntity e) {
        return HELD.containsKey(e);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    private static boolean taken(LivingEntity e) {
        return HELD.containsKey(e) || ImpaleSystem.isHeld(e) || TendrilSystem.isHeld(e) || RushSystem.isHeld(e) || CounterSystem.isHeld(e)
                || ShadowSlashSystem.isHeld(e) || SkySystem.isHeld(e) || ForestSystem.isHeld(e) || FlurrySystem.isHeld(e);
    }

    /** Asked for by the key (Malakor, transformed, both arms). */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || CharacterSystem.of(player) != CharacterType.MALAKOR
                || !LimbSystem.pairIntact(player, LimbSystem.ARM_R) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || MkStormSystem.isBusy(player) || MkReaperSystem.isBusy(player) || MkCounterSystem.isBusy(player) || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Strike(player));
        READY_AT.put(player, player.level().getGameTime() + cfg.mkS1CooldownTicks);
        NetworkManager.sendAction(player, CombatAction.MK_S1_CUT1, -1);
        send(ACTIVE.get(player), CUT1, null, null);
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Strike c = ACTIVE.get(e);
        if (c == null) return;
        CombatConfig cfg = CombatConfig.get();
        c.ticks++;
        LivingEntity a = c.owner;
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            finish(c);
            return;
        }
        if (c.target != null && (!c.target.isAlive() || c.target.isRemoved()) && c.phase != P_RECOVER) {
            finish(c);
            return;
        }
        if (c.phase <= P_PUSH2) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        switch (c.phase) {
            case P_CUT1 -> {
                if (c.ticks == HIT1_TICK) cut1(c, cfg);
            }
            case P_MISS -> {
                if (c.ticks >= cfg.mkS1MissTicks) finish(c);
            }
            case P_PUSH1, P_PUSH2 -> {
                push(c, cfg);
                if (c.ticks >= cfg.mkS1TeleportAfter) {
                    if (c.phase == P_PUSH1) behind(c, cfg);
                    else if (c.lethal) finalBehind(c, cfg);   // it would die: the final instead of the gouge
                    else kickBehind(c, cfg);
                }
            }
            case P_CUT2 -> {
                hold(c.target, c.target.position(), c.target.getYRot());
                if (c.ticks == HIT2_TICK) cut2(c, cfg);
            }
            case P_MOUNT -> {
                seat(c, c.baseYaw, 0f);
                if (c.ticks == GOUGE_TICK) {
                    hurtKept(c, cfg.mkS1GougeDamage);
                    send(c, GOUGE, null, null);
                }
                if (c.ticks >= MOUNT_TICKS) {
                    c.phase = P_SPIN;
                    c.ticks = 0;
                    send(c, SPIN, null, null);
                }
            }
            case P_SPIN -> {
                float k = Mth.clamp(c.ticks / (float) SPIN_TICKS, 0f, 1f);
                k = k * k * (3f - 2f * k);
                seat(c, c.baseYaw + 180f * k, 0f);
                if (c.ticks >= SPIN_TICKS) startFall(c);
            }
            case P_FALL -> {
                float u = Mth.clamp(c.ticks / (float) FALL_TICKS, 0f, 1f);
                seat(c, c.baseYaw + 180f, u * u);
                if (c.ticks >= FALL_TICKS) impact(c, cfg);
            }
            case P_RECOVER -> {
                if (c.ticks >= RECOVER_TICKS) finish(c);
            }
            case P_KICK -> {
                a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
                if (c.target != null && c.ticks < K_KICK) hold(c.target, c.target.position(), c.target.getYRot());
                if (c.ticks == K_KICK && c.target != null) kick(c, cfg);
                if (c.ticks >= K_END) finish(c);
            }
            case P_FINAL -> finalTick(c, cfg);
            default -> { }
        }
    }

    // ================================================================== the steps
    private static Vec3 look(LivingEntity a) {
        float yaw = a.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static Vec3 dirOfYaw(float yawDeg) {
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private static float yawOf(Vec3 d) {
        return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
    }

    /** The slanted cut: at the nearest body in front in reach, or at nothing. */
    private static void cut1(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner;
        Vec3 eye = a.getEyePosition(), fwd = look(a);
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity t : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(cfg.mkS1Reach + 1),
                t -> t != a && t.isAlive() && t.isAttackable() && !t.isSpectator() && !(t instanceof Player p && p.isCreative()))) {
            if (taken(t)) continue;
            Vec3 to = t.position().subtract(a.position());
            Vec3 flat = new Vec3(to.x, 0, to.z);
            double dist = flat.length();
            if (dist > cfg.mkS1Reach + t.getBbWidth() * 0.5 || Math.abs(to.y) > 2.0) continue;
            if (dist > 0.3 && flat.scale(1 / dist).dot(fwd) < cfg.mkS1AimDot) continue;
            Vec3 c0 = t.position().add(0, t.getBbHeight() * 0.55, 0);
            if (a.level().clip(new ClipContext(eye, c0, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, a)).getType() != HitResult.Type.MISS) continue;
            if (dist < bestD) {
                bestD = dist;
                best = t;
            }
        }
        if (best == null) {
            c.phase = P_MISS;
            c.ticks = 0;
            READY_AT.put(a, a.level().getGameTime() + cfg.mkS1CooldownTicks / 3);
            send(c, MISS, null, null);
            return;
        }
        LivingEntity t = best;
        c.target = t;
        HELD.put(t, c);
        // would the whole move kill it? then it lives (at 1) until it hits the ground
        c.lethal = t.getHealth() + t.getAbsorptionAmount() <= t.getMaxHealth() * cfg.mkS1DamagePercent / 100f;
        CombatState ts = CombatStates.get(t);
        ts.setType(CombatStateType.HITSTUN, 120);
        ts.selfDirty = true;
        hurtKept(c, cfg.mkS1Cut1Damage);
        if (t.isAlive()) CombatSystem.playAbilityReaction(t, CombatAction.STUN_HEAD_L);
        startPush(c, fwd);
        c.phase = P_PUSH1;
        send(c, HIT1, null, null);
    }

    private static void startPush(Strike c, Vec3 dir) {
        c.pushFrom = c.target.position();
        c.pushDir = dir.normalize();
        c.ticks = 0;
    }

    /** Shoved along the cut, over a few ticks; it stops at a wall. */
    private static void push(Strike c, CombatConfig cfg) {
        LivingEntity t = c.target;
        float k = Mth.clamp(c.ticks / (float) Math.max(1, cfg.mkS1PushTicks), 0f, 1f);
        k = 1f - (1f - k) * (1f - k);
        Vec3 want = c.pushFrom.add(c.pushDir.scale(cfg.mkS1Push * k));
        Vec3 delta = want.subtract(t.position());
        Vec3 at = t.position();
        if (delta.lengthSqr() > 1e-6 && t.level().noCollision(t, t.getBoundingBox().move(delta))) at = want;
        hold(t, at, t.getYRot());
    }

    /** Black smoke: out right behind it, facing it, and the flat cut. */
    private static void behind(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        Vec3 from = a.position();
        Vec3 dir = c.pushDir;
        Vec3 spot = t.position().add(dir.scale(cfg.mkS1BehindDistance));
        if (!free(a, spot)) spot = t.position().add(dir.scale(cfg.mkS1BehindDistance * 0.6));
        if (!free(a, spot)) spot = from;
        float yaw = yawOf(dir.scale(-1));
        place(a, spot, yaw);
        c.phase = P_CUT2;
        c.ticks = 0;
        NetworkManager.sendAction(a, CombatAction.MK_S1_CUT2, -1);
        send(c, TP1, from, spot);
    }

    /**
     * The final: the smoke once more, and he is right behind it again, facing it, arms already crossed out in front
     * of him (the clip mk_s1_final holds that 0.3 s, then the scissor cut through the neck).
     */
    private static void finalBehind(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        Vec3 from = a.position();
        // at its back (the way it faces, behind it), facing the back of its neck: its body will fall away from him
        Vec3 back = dirOfYaw(t.getYRot()).scale(-1);
        Vec3 spot = t.position().add(back.scale(cfg.mkS1BehindDistance));
        if (!free(a, spot)) spot = t.position().add(back.scale(cfg.mkS1BehindDistance * 0.6));
        if (!free(a, spot)) spot = from;
        place(a, spot, yawOf(back.scale(-1)));
        c.phase = P_FINAL;
        c.ticks = 0;
        NetworkManager.sendAction(a, CombatAction.MK_S1_FINAL, -1);
        send(c, F_TP, from, spot);
    }

    /** Black smoke: out behind its back, facing it, and the kick (mk_s1_kick). */
    private static void kickBehind(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        Vec3 from = a.position();
        Vec3 back = dirOfYaw(t.getYRot()).scale(-1);
        Vec3 spot = t.position().add(back.scale(cfg.mkS1BehindDistance));
        if (!free(a, spot)) spot = t.position().add(back.scale(cfg.mkS1BehindDistance * 0.6));
        if (!free(a, spot)) spot = from;
        place(a, spot, yawOf(back.scale(-1)));
        hold(t, t.position(), t.getYRot());
        c.phase = P_KICK;
        c.ticks = 0;
        NetworkManager.sendAction(a, CombatAction.MK_S1_KICK, -1);
        send(c, K_TP, from, spot);
    }

    /** The kick lands: it flies off about 4 blocks and goes down. */
    private static void kick(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        Vec3 dir = t.position().subtract(a.position()).multiply(1, 0, 1);
        dir = dir.lengthSqr() < 1e-4 ? look(a) : dir.normalize();
        HELD.remove(t);
        t.setNoGravity(false);
        send(c, KICK, null, null);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.mkS1KickDamage * share(t, cfg));
        NO_FALL_UNTIL.put(t, t.level().getGameTime() + 60);
        if (t.isAlive()) {
            CombatState ts = CombatStates.get(t);
            ts.setType(CombatStateType.KNOCKDOWN, 60);
            ts.knockdownX = Double.NaN;
            ts.knockdownZ = Double.NaN;
            ts.knockdownOnLand = false;
            ts.hoverTicks = 0;
            ts.fallOnLanding = true;
            ts.quietLanding = false;
            ts.fallTicks = 40;
            ts.selfDirty = true;
            CombatSystem.setVelocity(t, dir.scale(cfg.mkS1KickPush).add(0, cfg.mkS1KickUp, 0));
            if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
            CombatSystem.playAbilityReaction(t, CombatAction.BLAST_FLYING);
        }
        c.target = null;
    }

    /** The final, tick by tick (FK_*): the kick, the roll, the walk, the foot, the head. */
    private static void finalTick(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        int ft = c.ticks;
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (t != null && ft < FK_KICK) hold(t, t.position(), t.getYRot());
        if (ft == FK_KICK && t != null) {
            // kicked over: it lies across the way it goes (its left side toward it) and rolls that way
            Vec3 k = t.position().subtract(a.position()).multiply(1, 0, 1);
            k = k.lengthSqr() < 1e-4 ? look(a) : k.normalize();
            c.kickDir = k;
            c.lieDir = new Vec3(-k.z, 0, k.x);
            c.rollFrom = t.position();
            double far = 0;
            for (double d = 0.25; d <= cfg.mkS1RollDistance + 1e-6; d += 0.25) {
                if (!t.level().noCollision(t, t.getBoundingBox().move(k.scale(d)).move(0, 0.05, 0))) break;
                far = d;
            }
            c.rollTo = c.rollFrom.add(k.scale(far));
            hurtKept(c, cfg.mkS1KickDamage);
            if (t.isAlive()) CombatSystem.playAbilityReaction(t, CombatAction.MK_S1_ROLLED);
            send(c, F_KICK, null, null);
        }
        if (t != null && c.rollFrom != null && ft > FK_KICK && ft < FK_RIP) {
            double u = Math.min(1.0, (ft - FK_KICK) / (double) (FK_STEP - FK_KICK));
            u = 1 - (1 - u) * (1 - u);
            hold(t, c.rollFrom.lerp(c.rollTo, u), yawOf(c.lieDir));
            CombatState ts = CombatStates.get(t);
            if (!ts.is(CombatStateType.HITSTUN)) {
                ts.setType(CombatStateType.HITSTUN, 20);
                ts.selfDirty = true;
            }
        }
        if (c.rollTo != null) {
            // the walk up to it (slow), to its side by its chest, then he turns to its head
            Vec3 head = c.rollTo.add(c.lieDir.scale(0.7));
            if (ft == FK_WALK0) {
                c.walkFrom = a.position();
                Vec3 to = c.rollTo.add(c.lieDir.scale(0.2)).subtract(c.kickDir.scale(0.85));
                c.walkTo = new Vec3(to.x, a.getY(), to.z);
                if (!free(a, c.walkTo)) c.walkTo = c.walkFrom;
            }
            if (c.walkFrom != null && ft > FK_WALK0 && ft <= FK_WALK1) {
                double u = (ft - FK_WALK0) / (double) (FK_WALK1 - FK_WALK0);
                place(a, c.walkFrom.lerp(c.walkTo, u), yawOf(c.kickDir));
            } else if (c.walkTo != null && ft > FK_WALK1 && ft <= FK_STEP) {
                float y0 = yawOf(c.kickDir), y1 = yawOf(head.subtract(c.walkTo).multiply(1, 0, 1));
                float k = (ft - FK_WALK1) / (float) (FK_STEP - FK_WALK1);
                place(a, c.walkTo, y0 + Mth.wrapDegrees(y1 - y0) * k);
            }
        }
        if (ft == FK_STEP) send(c, F_STEP, null, null);
        if (ft == FK_HEAD) send(c, F_HEAD, null, null);
        if (ft == FK_RIP && t != null) {
            // the head comes off on the point: it is dead (the clients show the body lying there without it)
            send(c, F_RIP, null, null);
            HELD.remove(t);
            t.setNoGravity(false);
            t.invulnerableTime = 0;
            t.hurt(ModDamageTypes.punch(a), 10000f);
            if (t.isAlive()) t.kill();
            c.target = null;
        }
        if (ft == FK_FLING) send(c, F_FLING, null, null);
        if (ft >= FK_END) finish(c);
    }

    /**
     * The scissor cut of the final: both kama through the neck at once. The head flies off and the body falls
     * slowly forward (the clients show both), and it dies.
     */
    private static void finalCut(Strike c) {
        LivingEntity a = c.owner, t = c.target;
        send(c, F_CUT, null, null);
        HELD.remove(t);
        t.setNoGravity(false);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), 10000f);
        if (t.isAlive()) t.kill();
        c.target = null;
    }

    private static boolean free(LivingEntity a, Vec3 at) {
        AABB box = a.getBoundingBox().move(at.subtract(a.position()));
        return a.level().noCollision(a, box);
    }

    private static void cut2(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        hurtKept(c, cfg.mkS1Cut2Damage);
        if (t.isAlive()) CombatSystem.playAbilityReaction(t, CombatAction.STUN_HEAD_R);
        startPush(c, look(a));
        c.phase = P_PUSH2;
        send(c, HIT2, null, null);
    }

    /** Black smoke: on its shoulders, legs round its neck, facing the way it faces (back toward where he was). */
    private static void mount(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        Vec3 from = a.position();
        c.baseYaw = yawOf(c.pushDir.scale(-1));
        c.scale = Mth.clamp(t.getBbHeight() / 1.8, 0.6, 1.6);
        c.feet = t.position();
        a.setNoGravity(true);
        t.setNoGravity(true);
        giveFlight(c);
        c.phase = P_MOUNT;
        c.ticks = 0;
        seat(c, c.baseYaw, 0f);
        NetworkManager.sendAction(a, CombatAction.MK_S1_MOUNT, -1);
        if (t.isAlive()) CombatSystem.playAbilityReaction(t, CombatAction.MK_S1_GOUGED);
        send(c, TP2, from, a.position());
    }

    /**
     * Both bodies placed: it stands at its feet facing yaw, he sits on its neck facing the same way. fall 0..1: how
     * far they have gone over backward (its hips slide back and drop, its neck swings down behind it; he goes with it).
     */
    private static void seat(Strike c, float yaw, float fall) {
        LivingEntity a = c.owner, t = c.target;
        double s = c.scale;
        Vec3 fwd = dirOfYaw(yaw), back = fwd.scale(-1);
        hold(t, c.feet, yaw);
        double th = Math.toRadians(84 * fall);
        Vec3 hips = c.feet.add(back.scale(SLIDE * fall * s)).add(0, (HIPS - HIPS_DROP * fall) * s, 0);
        Vec3 neck = hips.add(back.scale(Math.sin(th) * SPINE * s)).add(0, Math.cos(th) * SPINE * s, 0);
        Vec3 at = neck.add(back.scale(SEAT_BACK * (1 - fall))).subtract(0, SEAT, 0);
        if (at.y < c.feet.y) at = new Vec3(at.x, c.feet.y, at.z);
        place(a, at, yaw, true); // every tick: a player's own client must not drift off its shoulders
    }

    private static void startFall(Strike c) {
        c.phase = P_FALL;
        c.ticks = 0;
        NetworkManager.sendAction(c.owner, CombatAction.MK_S1_FALL, -1);
        if (c.target.isAlive()) CombatSystem.playAbilityReaction(c.target, CombatAction.MK_S1_TOPPLED);
        send(c, FALL, null, null);
    }

    /** On the ground: the slam; it bounces away (the way its feet point) and falls - or dies there. */
    private static void impact(Strike c, CombatConfig cfg) {
        LivingEntity a = c.owner, t = c.target;
        float yaw = c.baseYaw + 180f;
        Vec3 fwd = dirOfYaw(yaw);
        HELD.remove(t);
        t.setNoGravity(false);
        a.setNoGravity(false);
        takeFlight(c);
        Vec3 ground = new Vec3(a.getX(), c.feet.y, a.getZ());
        if (free(a, ground)) place(a, ground, yaw);
        send(c, IMPACT, c.feet, null);
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), cfg.mkS1SlamDamage);
        NO_FALL_UNTIL.put(t, t.level().getGameTime() + 60);
        NO_FALL_UNTIL.put(a, a.level().getGameTime() + 40);
        if (t.isAlive()) {
            CombatState ts = CombatStates.get(t);
            ts.setType(CombatStateType.KNOCKDOWN, 60);
            ts.knockdownX = Double.NaN;
            ts.knockdownZ = Double.NaN;
            ts.knockdownOnLand = false;
            ts.hoverTicks = 0;
            ts.fallOnLanding = true; ts.quietLanding = false;
            ts.fallTicks = 50;
            ts.selfDirty = true;
            CombatSystem.setVelocity(t, fwd.scale(cfg.mkS1BounceAway).add(0, cfg.mkS1BounceUp, 0));
            if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
            CombatSystem.playAbilityReaction(t, CombatAction.BLAST_FLYING);
        }
        c.target = null;
        c.phase = P_RECOVER;
        c.ticks = 0;
    }

    // ================================================================== helpers
    /** A hit before the fall: if the move is lethal, it never takes the body below 1 (the fall kills it). */
    private static void hurtKept(Strike c, float amount) {
        LivingEntity t = c.target, a = c.owner;
        if (t == null) return;
        amount *= share(t, CombatConfig.get());
        if (c.lethal) {
            float room = t.getHealth() + t.getAbsorptionAmount() - 1f;
            if (room <= 0f) {
                t.invulnerableTime = 0;
                t.hurt(ModDamageTypes.punch(a), 0.0001f);
                if (t.getHealth() < 1f) t.setHealth(1f);
                return;
            }
            amount = Math.min(amount, room);
        }
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.punch(a), amount);
        if (c.lethal && t.isAlive() && t.getHealth() < 1f) t.setHealth(1f);
    }

    /** The configured damages turned into the move's share of the life bar (mkS1DamagePercent for all of it). */
    private static float share(LivingEntity t, CombatConfig cfg) {
        float total = cfg.mkS1Cut1Damage + cfg.mkS1Cut2Damage + cfg.mkS1KickDamage;
        return total <= 0f ? 0f : t.getMaxHealth() * cfg.mkS1DamagePercent / 100f / total;
    }

    /** A held body: still, where it is put, facing yaw. */
    private static void hold(LivingEntity t, Vec3 at, float yaw) {
        if (t == null || !t.isAlive()) return;
        t.setDeltaMovement(Vec3.ZERO);
        t.fallDistance = 0;
        if (t instanceof Mob mob) MobControl.hold(mob);
        place(t, at, yaw);
    }

    private static void place(LivingEntity e, Vec3 at, float yaw) {
        place(e, at, yaw, false);
    }

    private static void place(LivingEntity e, Vec3 at, float yaw, boolean force) {
        e.setDeltaMovement(Vec3.ZERO);
        e.fallDistance = 0;
        if (e instanceof ServerPlayer sp) {
            if (force || sp.position().distanceToSqr(at) > 1e-4 || Math.abs(Mth.wrapDegrees(sp.getYRot() - yaw)) > 0.5f)
                sp.connection.teleport(at.x, at.y, at.z, yaw, sp.getXRot());
        } else {
            e.moveTo(at.x, at.y, at.z, yaw, e.getXRot());
            e.setYHeadRot(yaw);
            e.setYBodyRot(yaw);
            e.hurtMarked = true;
        }
    }

    /** Up on its shoulders for a while: the server must not take him for a flyer. */
    private static void giveFlight(Strike c) {
        if (c.owner instanceof ServerPlayer sp && !c.flightGiven) {
            c.couldFly = sp.getAbilities().mayfly;
            sp.getAbilities().mayfly = true;
            sp.onUpdateAbilities();
            c.flightGiven = true;
        }
    }

    private static void takeFlight(Strike c) {
        if (c.owner instanceof ServerPlayer sp && c.flightGiven) {
            sp.getAbilities().mayfly = c.couldFly || sp.isCreative() || sp.isSpectator();
            if (!sp.getAbilities().mayfly) sp.getAbilities().flying = false;
            sp.onUpdateAbilities();
            c.flightGiven = false;
        }
    }

    private static void send(Strike c, int phase, Vec3 from, Vec3 to) {
        NetworkManager.sendMkStrike(c.owner, c.target, phase, cooldownLeft(c.owner), from, to);
    }

    private static void finish(Strike c) {
        ACTIVE.remove(c.owner);
        c.owner.setNoGravity(false);
        takeFlight(c);
        NO_FALL_UNTIL.put(c.owner, c.owner.level().getGameTime() + 30);
        if (c.target != null) {
            HELD.remove(c.target);
            c.target.setNoGravity(false);
            NO_FALL_UNTIL.put(c.target, c.target.level().getGameTime() + 40);
            if (c.target.isAlive()) {
                CombatState ts = CombatStates.get(c.target);
                if (ts.is(CombatStateType.HITSTUN)) ts.setType(CombatStateType.HITSTUN, 6);
                ts.selfDirty = true;
            }
        }
        NetworkManager.sendMkStrike(c.owner, null, END, cooldownLeft(c.owner), null, null);
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        Long until = NO_FALL_UNTIL.get(e);
        if (HELD.containsKey(e) || ACTIVE.containsKey(e) || (until != null && e.level().getGameTime() <= until)) event.setCanceled(true);
    }
}
