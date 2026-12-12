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

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Ability 2 - the black whirl (key X, the blade demon; it replaced the sky skewer). He winds up and turns once on the
 * spot with both blades flung out: one blow all round him - every body within reach is cut, hurt and blown away, the
 * ground breaks, darkness bursts out on every side (black only, with a few burning white cut lines). Server side:
 * the clip, the blow; the clients get START / HIT / END through {@link NetworkManager.SpinMsg}.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class SpinSystem {
    public static final int START = 0, HIT = 1, END = 2;

    private static final Map<LivingEntity, int[]> ACTIVE = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> READY_AT = new WeakHashMap<>();

    private SpinSystem() {}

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

    /** The key: both arms (both blades). */
    public static void request(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        if (!s.combatMode || !CombatSystem.canUseCombat(player, s) || ACTIVE.containsKey(player) || cooldownLeft(player) > 0
                || !LimbSystem.pairIntact(player, LimbSystem.ARM_R) || !(s.is(CombatStateType.IDLE) || s.is(CombatStateType.ENDLAG))) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.blockHeld = false;
        s.bufferedM1 = false;
        ACTIVE.put(player, new int[]{0});
        READY_AT.put(player, player.level().getGameTime() + cfg.spinCooldownTicks);
        NetworkManager.sendAction(player, CombatAction.BLADE_SPIN, -1);
        NetworkManager.sendSpin(player, START, cooldownLeft(player), player.position());
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity a = event.getEntity();
        if (a.level().isClientSide) return;
        int[] t = ACTIVE.get(a);
        if (t == null) return;
        CombatConfig cfg = CombatConfig.get();
        t[0]++;
        if (!a.isAlive() || LimbSystem.isDowned(a)) {
            ACTIVE.remove(a);
            NetworkManager.sendSpin(a, END, cooldownLeft(a), null);
            return;
        }
        a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (t[0] == cfg.spinHitTick) blow(a, cfg);
        if (t[0] >= cfg.spinTicks) {
            ACTIVE.remove(a);
            NetworkManager.sendSpin(a, END, cooldownLeft(a), null);
        }
    }

    /** All round: cut, hurt, blown away (harder the closer). */
    private static void blow(LivingEntity a, CombatConfig cfg) {
        Vec3 c = a.position();
        NetworkManager.sendSpin(a, HIT, cooldownLeft(a), c);
        double r = cfg.spinRadius;
        for (LivingEntity t : a.level().getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(r + 1),
                t -> t != a && t.isAlive() && t.isAttackable() && !t.isSpectator() && !(t instanceof Player p && p.isCreative()))) {
            Vec3 d = t.position().subtract(c);
            double dist = Math.sqrt(d.x * d.x + d.z * d.z);
            if (dist > r + t.getBbWidth() * 0.5 || Math.abs(d.y) > 2.5) continue;
            float k = (float) (1.0 - 0.35 * Math.min(1, dist / r));
            t.invulnerableTime = 0;
            t.hurt(ModDamageTypes.punch(a), cfg.spinDamage * k);
            if (!t.isAlive()) continue;
            Vec3 away = dist < 0.2 ? a.getLookAngle().multiply(1, 0, 1).normalize() : new Vec3(d.x, 0, d.z).normalize();
            CombatState ts = CombatStates.get(t);
            ts.setType(CombatStateType.KNOCKDOWN, 45);
            ts.knockdownX = Double.NaN;
            ts.knockdownZ = Double.NaN;
            ts.knockdownOnLand = false;
            ts.hoverTicks = 0;
            ts.fallOnLanding = true;
            ts.fallTicks = 40;
            ts.quietLanding = true; // one effect for the whole whirl: no impact of its own for each body
            ts.selfDirty = true;
            CombatSystem.setVelocity(t, away.scale(cfg.spinPushAway * k).add(0, cfg.spinPushUp, 0));
            if (t instanceof ServerPlayer sp) sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
            CombatSystem.playAbilityReaction(t, CombatAction.BLAST_FLYING);
        }
    }
}
