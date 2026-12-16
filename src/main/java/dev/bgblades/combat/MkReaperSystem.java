package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModDamageTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Malakor's ability 3 - the reaping (key C), one clip (mk_s3_reaper) and this timeline, in ticks:
 * <ul>
 *   <li>0-6 the step and the right arm drawn back; HIT1 the rising cut in front (cut and stunned);</li>
 *   <li>13-28 the arms joined, the slow full turn, the big cut down at HIT2 (all round);</li>
 *   <li>SPIN0-SPIN1 the counter-clockwise spin (1.5 s): he advances (his client moves him), everyone round him is cut
 *   every mkReaperSpinHitEvery ticks and dragged along with him;</li>
 *   <li>STAB the kama driven into the ground in front of him: everyone round him cut and thrown ~6 blocks out, down;</li>
 *   <li>pulled out, back in the stance at LEN.</li>
 * </ul>
 * Both arms needed. The clients get START / END ({@link NetworkManager.MkReaperMsg}) and play everything else from
 * the clock (ClientMkReaper), the camera's angle locked for the whole move like ability 1.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class MkReaperSystem {
    public static final int START = 0, END = 1, FINAL = 2;
    /** Same numbers as tools/efanim anims_malakor.py (S3_*): the spin is in the air (a jump: crouch from 30, off the ground at JUMP), he lands with the
     *  kama in the ground at STAB. */
    public static final int HIT1 = 9, HIT2 = 27, JUMP = 33, SPIN0 = 41, SPIN1 = 46, STAB = 52, PULL = 58, LEN = 67;
    /** The spin's speed (degrees a tick, = anims_malakor S3_SPIN_RATE). */
    public static final float SPIN_RATE = 48f;
    /** The final (mk_s3_final), ticks from STAB: the one it kills is thrown ~6 blocks on in slow motion with its
     *  arms and legs cut off (F_SLIDE ticks), lies there shaking; he pulls the kama out, walks up to it, drives the kama
     *  into its head (F_HEAD), tears the head off (F_RIP), flings it away (F_FLING); idle at F_LEN. = anims_malakor F_*. */
    public static final int F_SLIDE = 40, F_PULL = 18, F_WALK0 = 40, F_WALK1 = 86, F_HEAD = 93, F_RIP = 96, F_FLING = 106, F_LEN = 119;
    /** The slow motion at the start of the final (everything in it: him, the victim, its limbs, the cuts). */
    public static final int F_SLOW = 40;
    /** How far the final throws its victim on (blocks, slow motion over F_SLIDE). */
    public static final double F_THROW = 6.0;

    private static final class Reap {
        int ticks;
        Vec3 fwd;
        boolean hitFirst;
        /** The final: the one lying there, where it was thrown from and to. */
        LivingEntity victim;
        Vec3 slideFrom, slideTo;
        final Map<LivingEntity, Vec3> dragged = new HashMap<>();
        /** Everyone the move has hit, with its health when first hit (the final: no more than the whole move's
         *  damage) - kept alive until the stab; and where each is held between the hits (no knockback). */
        final Map<LivingEntity, Float> firstHp = new HashMap<>();
        final Map<LivingEntity, Vec3> anchor = new HashMap<>();
    }

    private static final Map<LivingEntity, Reap> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private MkReaperSystem() {}

    public static boolean isBusy(LivingEntity e) {
        return ACTIVE.containsKey(e);
    }

    public static int cooldownLeft(LivingEntity e) {
        Long at = READY_AT.get(e);
        return at == null ? 0 : (int) Math.max(0, at - e.level().getGameTime());
    }

    public static void resetCooldown(LivingEntity e) {
        READY_AT.remove(e);
    }

    /** The key: Malakor, both arms. */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || MkStrikeSystem.isBusy(player) || MkStormSystem.isBusy(player) || MkCounterSystem.isBusy(player)
                || !LimbSystem.pairIntact(player, LimbSystem.ARM_R) || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        Reap r = new Reap();
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        r.fwd = new Vec3(look.x, 0, look.z).normalize();
        ACTIVE.put(player, r);
        READY_AT.put(player, player.level().getGameTime() + cfg.mkReaperCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.MK_S3_REAPER, -1);
        NetworkManager.sendMkReaper(player, START, cooldownLeft(player));
    }

    private static List<LivingEntity> around(LivingEntity a, double r) {
        Vec3 c = a.position();
        return a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(r + 1),
                v -> v != a && v.isAlive() && v.isAttackable() && !v.isSpectator() && !(v instanceof Player p && p.isCreative())
                        && v.position().subtract(c).multiply(1, 0, 1).length() <= r + v.getBbWidth() * 0.5
                        && Math.abs(v.getY() - a.getY()) < 2.5);
    }

    private static void cut(LivingEntity a, Reap r, LivingEntity v, float dmg, int stun, CombatAction react) {
        r.firstHp.putIfAbsent(v, v.getHealth() + v.getAbsorptionAmount());
        r.anchor.putIfAbsent(v, v.position());
        v.invulnerableTime = 0;
        v.hurt(ModDamageTypes.punch(a), dmg * share(v, CombatConfig.get()));
        // no knockback: they stay where the move wants them, for the next phase
        v.setDeltaMovement(0, Math.min(0, v.getDeltaMovement().y), 0);
        v.hurtMarked = false;
        if (!v.isAlive()) return;
        stun(v, stun);
        CombatSystem.playAbilityReaction(v, react);
    }

    private static void stun(LivingEntity v, int ticks) {
        CombatState vs = CombatStates.get(v);
        if (vs.is(CombatStateType.KNOCKDOWN)) return;
        vs.setType(CombatStateType.HITSTUN, ticks);
        vs.selfDirty = true;
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Reap r = ACTIVE.get(a);
        if (r == null) return;
        CombatConfig cfg = CombatConfig.get();
        int t = ++r.ticks;
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            end(a);
            return;
        }
        if (t == HIT1) {
            // the rising cut: in front of him
            for (LivingEntity v : around(a, cfg.mkReaperReach)) {
                Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
                if (d.lengthSqr() > 0.04 && d.normalize().dot(r.fwd) < 0.15) continue;
                cut(a, r, v, cfg.mkReaperCut1Damage, 24, CombatAction.HIT_REACT_1);
                r.hitFirst = true;
            }
            if (!r.hitFirst) {
                // nobody: the move ends with the first cut
                NetworkManager.sendAction(a, CombatAction.MK_S3_MISS, -1);
                end(a);
                return;
            }
        }
        if (r.victim != null) {
            finalTick(a, r, t - STAB);
            return;
        }
        if (t == HIT2) {
            for (LivingEntity v : around(a, cfg.mkReaperReach)) cut(a, r, v, cfg.mkReaperCut2Damage, 16, CombatAction.HIT_REACT_2);
        }
        if (t < SPIN0 || (t > SPIN1 && t < STAB)) {
            // held where they were hit until the spin takes them (and where the spin left them until the stab)
            for (Map.Entry<LivingEntity, Vec3> en : r.anchor.entrySet()) {
                LivingEntity v = en.getKey();
                if (!v.isAlive()) continue;
                hold(v, en.getValue());
                stun(v, 6);
            }
        }
        if (t >= SPIN0 && t <= SPIN1) {
            // the spin: whoever comes near is caught, cut again and again, and carried along round him
            for (LivingEntity v : around(a, cfg.mkReaperSpinRadius)) {
                if (!r.dragged.containsKey(v)) {
                    Vec3 off = v.position().subtract(a.position()).multiply(1, 0, 1);
                    double len = off.length();
                    off = len < 1e-3 ? r.fwd.scale(1.6) : off.scale(Math.max(1.2, Math.min(2.0, len)) / len);
                    r.dragged.put(v, off);
                }
            }
            int k = 0;
            for (Map.Entry<LivingEntity, Vec3> en : r.dragged.entrySet()) {
                LivingEntity v = en.getKey();
                if (!v.isAlive()) continue;
                // carried along: put where it is held round him (as far as it gets without going into a wall)
                Vec3 want = a.position().add(en.getValue());
                Vec3 step = want.subtract(v.position()).multiply(0.7, 0, 0.7);
                Vec3 to = v.position().add(step);
                if (v.level().noCollision(v, v.getBoundingBox().move(step))) {
                    if (v instanceof ServerPlayer sp) {
                        sp.connection.teleport(to.x, to.y, to.z, sp.getYRot(), sp.getXRot());
                    } else {
                        if (v instanceof net.minecraft.world.entity.Mob mob) MobControl.hold(mob);
                        v.setPos(to.x, to.y, to.z);
                    }
                }
                v.setDeltaMovement(0, Math.min(0, v.getDeltaMovement().y), 0);
                stun(v, cfg.mkReaperSpinHitEvery + 8);
                if ((t - SPIN0) % cfg.mkReaperSpinHitEvery == 0) {
                    cut(a, r, v, cfg.mkReaperSpinDamage, cfg.mkReaperSpinHitEvery + 8, k++ % 2 == 0 ? CombatAction.HIT_REACT_1 : CombatAction.HIT_REACT_2);
                }
            }
            if (t == SPIN1) {
                for (LivingEntity v : r.dragged.keySet()) if (v.isAlive()) stun(v, STAB - SPIN1 + 4);
                for (LivingEntity v : r.dragged.keySet()) r.anchor.put(v, v.position());
                for (Map.Entry<LivingEntity, Vec3> en : r.anchor.entrySet()) en.setValue(en.getKey().position());
            }
        }
        if (t == STAB) {
            // the kama into the ground: everyone round him cut and thrown out, down - but the nearest one it would
            // kill gets the final
            LivingEntity doomed = null;
            double best = 1e9;
            for (LivingEntity v : around(a, cfg.mkReaperStabRadius)) {
                float hp = r.firstHp.getOrDefault(v, v.getHealth() + v.getAbsorptionAmount());
                if (hp > v.getMaxHealth() * cfg.mkS3DamagePercent / 100f || !LimbSystem.hasLimbs(v)) continue;
                double dd = v.distanceToSqr(a);
                if (dd < best) {
                    best = dd;
                    doomed = v;
                }
            }
            if (doomed != null) startFinal(a, r, doomed);
            for (LivingEntity v : around(a, cfg.mkReaperStabRadius)) {
                if (v == doomed) continue;
                v.invulnerableTime = 0;
                v.hurt(ModDamageTypes.punch(a), cfg.mkReaperStabDamage * share(v, cfg));
                if (!v.isAlive()) continue;
                Vec3 d = v.position().subtract(a.position());
                Vec3 away = d.x * d.x + d.z * d.z < 0.04 ? r.fwd : new Vec3(d.x, 0, d.z).normalize();
                CombatState vs = CombatStates.get(v);
                vs.setType(CombatStateType.KNOCKDOWN, cfg.mkReaperDownTicks + 20);
                vs.knockdownX = Double.NaN;
                vs.knockdownZ = Double.NaN;
                vs.knockdownOnLand = false;
                vs.hoverTicks = 0;
                vs.fallOnLanding = true;
                vs.fallTicks = cfg.mkReaperDownTicks;
                vs.quietLanding = true;
                vs.selfDirty = true;
                CombatSystem.setVelocity(v, away.scale(cfg.mkReaperPushAway).add(0, cfg.mkReaperPushUp, 0));
                if (v instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
                CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
            }
            r.dragged.clear();
        }
        if (t >= LEN && r.victim == null) end(a);
    }

    /** All the move can do to one caught from its first cut: the two cuts, every hit of the spin, the stab. */
    private static float totalDamage(CombatConfig cfg) {
        int spinHits = (SPIN1 - SPIN0) / Math.max(1, cfg.mkReaperSpinHitEvery) + 1;
        return cfg.mkReaperCut1Damage + cfg.mkReaperCut2Damage + cfg.mkReaperSpinDamage * spinHits + cfg.mkReaperStabDamage;
    }

    /** The configured damages turned into the move's share of the life bar (mkS3DamagePercent for all of it). */
    private static float share(LivingEntity v, CombatConfig cfg) {
        float total = totalDamage(cfg);
        return total <= 0f ? 0f : v.getMaxHealth() * cfg.mkS3DamagePercent / 100f / total;
    }

    /** Keeps v where it is held: no knockback, no sliding away. */
    private static void hold(LivingEntity v, Vec3 at) {
        Vec3 dv = v.getDeltaMovement();
        v.setDeltaMovement(0, Math.min(0, dv.y), 0);
        v.hurtMarked = false;
        double dx = v.getX() - at.x, dz = v.getZ() - at.z;
        if (dx * dx + dz * dz > 0.0004) {
            if (v instanceof ServerPlayer sp) sp.connection.teleport(at.x, v.getY(), at.z, sp.getYRot(), sp.getXRot());
            else v.setPos(at.x, v.getY(), at.z);
        }
    }

    /** The final starts: the victim thrown ~6 blocks on (slow), its arms and legs cut off; it is kept alive. */
    private static void startFinal(LivingEntity a, Reap r, LivingEntity v) {
        r.victim = v;
        v.invulnerableTime = 0;
        if (v.getHealth() > 2f) v.setHealth(2f);
        Vec3 d = v.position().subtract(a.position()).multiply(1, 0, 1);
        Vec3 away = d.lengthSqr() < 0.04 ? r.fwd : d.normalize();
        r.slideFrom = v.position();
        double far = 0;
        for (double k = 0.5; k <= F_THROW + 1e-6; k += 0.5) {
            if (!v.level().noCollision(v, v.getBoundingBox().move(away.scale(k)).move(0, 0.1, 0))) break;
            far = k;
        }
        r.slideTo = v.position().add(away.scale(far));
        r.dragged.remove(v);
        CombatState vs = CombatStates.get(v);
        vs.setType(CombatStateType.HITSTUN, F_LEN + 10);
        vs.selfDirty = true;
        // the clients first (the cut limbs fly slow), then the cuts
        NetworkManager.sendAction(a, CombatAction.MK_S3_FINAL, -1);
        NetworkManager.sendMkReaper(a, FINAL, cooldownLeft(a), v.getId());
        FINAL_VICTIMS.add(v);
        for (int limb = 0; limb < 4; limb++) LimbSystem.forceCut(v, limb, LimbSystem.GONE);
        // its fall, slowed like everything else
        CombatSystem.playReaction(v, CombatAction.DOWNED_FALL_SLOW);
    }

    private static void finalTick(LivingEntity a, Reap r, int ft) {
        LivingEntity v = r.victim;
        if (v.isAlive()) {
            double vy = (v.getDeltaMovement().y - 0.08) * 0.98;
            if (v.onGround() && vy < 0) vy = -0.08;
            if (ft <= F_SLIDE) {
                // thrown on, slow (and down onto the ground: it falls as it goes)
                double u = Math.min(1.0, ft / (double) F_SLIDE);
                double u0 = Math.max(0.0, (ft - 1) / (double) F_SLIDE);
                u = 1 - (1 - u) * (1 - u);
                u0 = 1 - (1 - u0) * (1 - u0);
                Vec3 step = r.slideTo.subtract(r.slideFrom).scale(u - u0);
                v.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(step.x, vy, step.z));
            } else {
                v.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, vy, 0));
            }
            if (v instanceof ServerPlayer sp) sp.connection.teleport(v.getX(), v.getY(), v.getZ(), sp.getYRot(), sp.getXRot());
            v.setDeltaMovement(0, v.onGround() ? 0 : vy, 0);
            if (v.getHealth() < 1f) v.setHealth(1f);
            CombatState vs = CombatStates.get(v);
            if (!vs.is(CombatStateType.HITSTUN)) {
                vs.setType(CombatStateType.HITSTUN, 10);
                vs.selfDirty = true;
            }
            if (ft == F_HEAD) {
                v.invulnerableTime = 0;
                v.hurt(ModDamageTypes.punch(a), 0.01f);
                if (v.getHealth() < 1f) v.setHealth(1f);
            }
        }
        if (ft >= F_LEN) {
            // it was dead from the moment the head came off: now it really is
            FINAL_VICTIMS.remove(v);
            if (v.isAlive()) {
                v.invulnerableTime = 0;
                v.hurt(ModDamageTypes.punch(a), 10000f);
                if (v.isAlive()) v.kill();
            }
            end(a);
        }
    }

    public static boolean isFinalVictim(LivingEntity e) {
        return FINAL_VICTIMS.contains(e);
    }

    /** Victims of a final in progress: nothing else kills them before it is over (bleeding, other hits). */
    private static final java.util.Set<LivingEntity> FINAL_VICTIMS = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void onDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        if (FINAL_VICTIMS.contains(e) && !(event.getSource().getEntity() instanceof LivingEntity src && ACTIVE.containsKey(src)
                && ACTIVE.get(src).ticks >= STAB + F_LEN)) {
            event.setCanceled(true);
            e.setHealth(1f);
            return;
        }
        // whoever the move has hit does not die before the stab (it may yet get the final)
        for (Reap r : ACTIVE.values()) {
            if (r.ticks < STAB && r.firstHp.containsKey(e)) {
                event.setCanceled(true);
                e.setHealth(1f);
                return;
            }
        }
    }

    private static void end(LivingEntity a) {
        Reap r = ACTIVE.remove(a);
        if (r != null && r.victim != null) FINAL_VICTIMS.remove(r.victim);
        NetworkManager.sendMkReaper(a, END, cooldownLeft(a));
    }
}
