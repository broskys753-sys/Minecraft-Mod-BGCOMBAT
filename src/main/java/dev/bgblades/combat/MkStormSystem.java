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
        /** Those the storm would have killed: kept at 1 until the end, then cut to pieces (the final). */
        final Set<LivingEntity> doomed = new HashSet<>();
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
                || MkStrikeSystem.isBusy(player) || MkReaperSystem.isBusy(player)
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
                if (vc.distanceTo(c) > r + v.getBbWidth() * 0.5) continue;
                st.caught.add(v);
                // caught in the storm: it can't get out
                v.setDeltaMovement(v.getDeltaMovement().multiply(0.2, 1, 0.2));
                CombatState vs = CombatStates.get(v);
                if (!vs.is(CombatStateType.KNOCKDOWN)) {
                    vs.setType(CombatStateType.HITSTUN, cfg.mkStormHitEvery + 4);
                    vs.selfDirty = true;
                }
                if (t % cfg.mkStormHitEvery == 0) {
                    v.invulnerableTime = 0;
                    float room = v.getHealth() + v.getAbsorptionAmount() - 1f;
                    if (room <= cfg.mkStormDamage) {
                        // this cut would kill it: it stays at 1 and dies cut to pieces when the storm ends
                        st.doomed.add(v);
                        v.hurt(ModDamageTypes.punch(a), Math.max(0.0001f, room));
                        if (v.isAlive() && v.getHealth() < 1f) v.setHealth(1f);
                    } else {
                        v.hurt(ModDamageTypes.punch(a), cfg.mkStormDamage);
                    }
                    if (v.isAlive()) CombatSystem.playAbilityReaction(v, (t / cfg.mkStormHitEvery) % 2 == 0 ? CombatAction.HIT_REACT_1 : CombatAction.HIT_REACT_2);
                }
            }
        }
        if (t >= cfg.mkStormTicks) end(a, st, cfg, true);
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
