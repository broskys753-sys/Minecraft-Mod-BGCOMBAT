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

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Malakor's ability 2 - the storm of cuts (key X). He arches his back and slashes wildly, obliquely, every way, with
 * both kama: a ball of red cuts all round him, mkStormRadius blocks out, for mkStormTicks (3 s). Whoever is inside is
 * cut every mkStormHitEvery ticks and stunned (it can't get away); when the storm ends, everyone it caught is thrown
 * out, away from him, 4-5 blocks, and stays down a few seconds - or, if the storm killed it, it is cut to pieces
 * there (the final: arms, legs and head off, all flying). Both arms needed. Server side: the clip, the cuts,
 * the push; the clients get START / END through {@link NetworkManager.MkStormMsg} and draw the cuts.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class MkStormSystem {
    public static final int START = 0, END = 1;

    private static final class Storm {
        int ticks;
        final Set<LivingEntity> caught = new HashSet<>();
        /** Those the storm kills (their health when caught no more than the storm's whole damage): kept at 1 or
         *  more until the end, then cut to pieces (the final). */
        final Set<LivingEntity> doomed = new HashSet<>();
        /** Where each one caught is held (it does not move until the end, whatever hits it). */
        final Map<LivingEntity, Vec3> anchor = new java.util.HashMap<>();
    }

    private static final Map<LivingEntity, Storm> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private MkStormSystem() {}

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
                || MkStrikeSystem.isBusy(player) || MkReaperSystem.isBusy(player) || MkCounterSystem.isBusy(player)
                || !LimbSystem.pairIntact(player, LimbSystem.ARM_R) || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new Storm());
        READY_AT.put(player, player.level().getGameTime() + cfg.mkStormCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.MK_S2_STORM, -1);
        NetworkManager.sendMkStorm(player, START, cooldownLeft(player));
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        Storm st = ACTIVE.get(a);
        if (st == null) return;
        CombatConfig cfg = CombatConfig.get();
        st.ticks++;
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            end(a, st, cfg, false);
            return;
        }
        // he stays where he is while he slashes
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        int t = st.ticks - cfg.mkStormWindup;
        if (t >= 0 && t < cfg.mkStormTicks) {
            Vec3 c = a.position().add(0, a.getBbHeight() * 0.55, 0);
            double r = cfg.mkStormRadius;
            for (LivingEntity v : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(r + 1),
                    v -> v != a && v.isAlive() && v.isAttackable() && !v.isSpectator() && !(v instanceof Player p && p.isCreative()))) {
                Vec3 vc = v.position().add(0, v.getBbHeight() * 0.5, 0);
                if (vc.distanceTo(c) > r + v.getBbWidth() * 0.5 || st.caught.contains(v)) continue;
                // it can be parried: one blocking toward him is not caught, each cut takes its guard (till it breaks)
                CombatState bs = CombatStates.get(v);
                if (BlockSystem.blocks(v, bs, a.position())) {
                    if (t % cfg.mkStormHitEvery == 0) {
                        HitKind kind = BlockSystem.absorb(v, bs, 1, a.level().getGameTime());
                        bs.selfDirty = true;
                        NetworkManager.sendHit(a, v, kind, v.position().add(0, v.getBbHeight() * 0.6, 0));
                    }
                    continue;
                }
                // caught: held where it is until the end; doomed if all the storm's cuts would kill it
                st.caught.add(v);
                st.anchor.put(v, v.position());
                if (v.getHealth() + v.getAbsorptionAmount() <= v.getMaxHealth() * cfg.mkS2DamagePercent / 100f) st.doomed.add(v);
            }
            int k = 0;
            for (LivingEntity v : st.caught) {
                if (!v.isAlive()) continue;
                CombatState vs = CombatStates.get(v);
                vs.setType(CombatStateType.HITSTUN, cfg.mkStormHitEvery + 4);
                vs.selfDirty = true;
                if (t % cfg.mkStormHitEvery == 0) {
                    v.invulnerableTime = 0;
                    v.hurt(ModDamageTypes.punch(a), cfg.mkStormDamage * v.getMaxHealth() * cfg.mkS2DamagePercent / 100f / Math.max(1e-4f, totalDamage(cfg)));
                    if (st.doomed.contains(v) && v.getHealth() < 1f) v.setHealth(1f);
                    if (v.isAlive()) CombatSystem.playAbilityReaction(v, (k++ + t / cfg.mkStormHitEvery) % 2 == 0 ? CombatAction.HIT_REACT_1 : CombatAction.HIT_REACT_2);
                }
                hold(v, st.anchor.get(v));
            }
        }
        if (t >= cfg.mkStormTicks) end(a, st, cfg, true);
    }

    /** All the storm can do to one caught from its start: every cut. */
    private static float totalDamage(CombatConfig cfg) {
        return cfg.mkStormDamage * ((cfg.mkStormTicks + cfg.mkStormHitEvery - 1) / cfg.mkStormHitEvery);
    }

    /** Keeps one caught exactly where it was caught: no knockback from the cuts, no sliding out. */
    private static void hold(LivingEntity v, Vec3 at) {
        if (at == null) return;
        Vec3 dv = v.getDeltaMovement();
        v.setDeltaMovement(0, Math.min(0, dv.y), 0);
        v.hurtMarked = false;
        double dx = v.getX() - at.x, dz = v.getZ() - at.z;
        if (dx * dx + dz * dz > 0.0004) {
            if (v instanceof net.minecraft.server.level.ServerPlayer sp) sp.connection.teleport(at.x, v.getY(), at.z, sp.getYRot(), sp.getXRot());
            else v.setPos(at.x, v.getY(), at.z);
        }
    }

    /** The doomed do not die before the storm is over (the final kills them). */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void onDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide) return;
        for (Storm st : ACTIVE.values()) {
            if (st.doomed.contains(e)) {
                event.setCanceled(true);
                e.setHealth(1f);
                return;
            }
        }
    }

    /** The storm is over: everyone it caught is thrown out, away from him, and stays down. */
    private static void end(LivingEntity a, Storm st, CombatConfig cfg, boolean push) {
        ACTIVE.remove(a);
        java.util.List<LivingEntity> dead = new java.util.ArrayList<>();
        if (push) {
            for (LivingEntity v : st.doomed) if (v.isAlive()) dead.add(v);
            Vec3 c = a.position();
            for (LivingEntity v : st.caught) {
                if (!v.isAlive() || st.doomed.contains(v)) continue;
                Vec3 d = v.position().subtract(c);
                Vec3 away = d.x * d.x + d.z * d.z < 0.04 ? a.getLookAngle().multiply(1, 0, 1).normalize() : new Vec3(d.x, 0, d.z).normalize();
                CombatState vs = CombatStates.get(v);
                vs.setType(CombatStateType.KNOCKDOWN, cfg.mkStormDownTicks + 20);
                vs.knockdownX = Double.NaN;
                vs.knockdownZ = Double.NaN;
                vs.knockdownOnLand = false;
                vs.hoverTicks = 0;
                vs.fallOnLanding = true;
                vs.fallTicks = cfg.mkStormDownTicks;
                vs.quietLanding = true;
                vs.selfDirty = true;
                CombatSystem.setVelocity(v, away.scale(cfg.mkStormPushAway).add(0, cfg.mkStormPushUp, 0));
                if (v instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
                CombatSystem.playAbilityReaction(v, CombatAction.BLAST_FLYING);
            }
        }
        // the final: the clients see every limb and the head cut off and flying (sent before they die)
        NetworkManager.sendMkStorm(a, END, cooldownLeft(a), dead.stream().mapToInt(LivingEntity::getId).toArray());
        for (LivingEntity v : dead) {
            v.invulnerableTime = 0;
            v.hurt(ModDamageTypes.punch(a), 10000f);
            if (v.isAlive()) v.kill();
        }
    }
}
