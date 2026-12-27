package dev.bgblades.combat;

import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.combat.state.CombatStates;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.combat.data.AttackDefinition;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Dashes: the server authorizes (state + cooldown) and broadcasts; the client applies the velocity with
 * vanilla physics (walls stop it, steps and slopes work).
 */
public final class DashSystem {
    private DashSystem() {}

    public static void request(ServerPlayer player, int seq, DashDirection dir) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        long now = player.level().getGameTime();
        boolean ok = CombatSystem.canUseCombat(player, s)
                && PlayerStateManager.canStartDash(s.type(), PlayerStateManager.asked(s.type(), s.stateTicks, s.attack), s.attack)
                && now >= s.dashReadyAt[dir.ordinal()]
                && !player.isFallFlying()
                && !player.isPassenger();
        if (!ok) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        s.setType(CombatStateType.DASHING, dir.duration(cfg));
        s.dashDirection = dir;
        s.lastSeq = seq;
        long readyAt = now + dir.cooldown(cfg);
        if (cfg.dashSharedCooldown) {
            java.util.Arrays.fill(s.dashReadyAt, readyAt);
        } else {
            s.dashReadyAt[dir.ordinal()] = readyAt;
            if (dir == DashDirection.LEFT) s.dashReadyAt[DashDirection.RIGHT.ordinal()] = readyAt;
            if (dir == DashDirection.RIGHT) s.dashReadyAt[DashDirection.LEFT.ordinal()] = readyAt;
        }
        s.invulnerableUntil = now + cfg.dashInvulnerableTicks;
        s.dashStartedAt = now;
        s.bufferedM1 = false;
        player.fallDistance = 0;
        NetworkManager.sendAction(player, dir.action, seq);
    }

    /**
     * The forward dash ran into a target (seen by the dashing client, which stops there): the dash becomes a straight
     * right. Accepted while the forward dash runs here (or just ended: latency); the hit itself is the usual
     * server hitbox of the attack (M1System.tickAttack), so far targets cannot be reached.
     */
    /** Muichiro's cut flings back whom it has struck at this tick (0.176, the user's wish: they never stand still in it; it is seen two ticks later, as the blade touches them). */
    public static final int LET_GO = 2;

    /** Tick t of the cut at the end of his dash. (hitThisAttack: id * 16 + window) */
    static void muichiro(LivingEntity attacker, CombatState s, int t) {
        if (t < LET_GO) return;
        for (int key : s.hitThisAttack.toIntArray()) {
            if ((key & 15) == 15 || !s.hitThisAttack.add(key | 15)) continue; // (15 = thrown already)
            if (!(attacker.level().getEntity(key >> 4) instanceof LivingEntity v) || !v.isAlive() || !CombatStates.get(v).is(CombatStateType.HITSTUN)) continue; // (parried it, or is somebody else's by now)
            double k = 1 - Math.min(1, Math.max(0, v.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)));
            CombatSystem.pushAway(attacker, v, 0.66 * k, 0.0);
        }
    }

    public static void requestSlash(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        long now = player.level().getGameTime();
        boolean dashing = s.dashDirection == DashDirection.FORWARD
                && (s.is(CombatStateType.DASHING) || (s.is(CombatStateType.IDLE) && now - s.dashStartedAt <= cfg.dashForwardDurationTicks + 6));
        if (!cfg.dashSlashEnabled || !CharacterSystem.of(player).parries() || !CombatSystem.canUseCombat(player, s) || !dashing) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        // 0.83: Gojo ends every forward dash with his own straight right
        CombatAction action = CombatAction.dashBlow(CharacterSystem.of(player));
        AttackDefinition def = AttackDefinition.of(action);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.bufferedM1 = false;
        s.nextComboIndex = 0;
        s.lastSeq = seq;
        NetworkManager.sendAction(player, action, seq);
    }
}
