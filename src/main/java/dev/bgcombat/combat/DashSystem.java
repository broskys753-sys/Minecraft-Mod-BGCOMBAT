package dev.bgcombat.combat;

import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.combat.state.CombatStates;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import dev.bgcombat.combat.data.AttackDefinition;
import net.minecraft.server.level.ServerPlayer;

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
                && PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)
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
     * The forward dash ran into a target (detected by the dashing client, which stops there): the dash becomes
     * a quick explosive punch. Accepted while the forward dash is running here (or just ended: latency); the hit
     * itself is the usual server hitbox of the attack (M1System.tickAttack), so it cannot reach far targets.
     */
    public static void requestPunch(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        CombatConfig cfg = CombatConfig.get();
        long now = player.level().getGameTime();
        boolean dashing = s.dashDirection == DashDirection.FORWARD
                && (s.is(CombatStateType.DASHING) || (s.is(CombatStateType.IDLE) && now - s.dashStartedAt <= cfg.dashForwardDurationTicks + 6));
        if (!cfg.dashPunchEnabled || !CombatSystem.canUseCombat(player, s) || !dashing) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true;
            return;
        }
        AttackDefinition def = AttackDefinition.of(CombatAction.DASH_PUNCH);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.bufferedM1 = false;
        s.nextComboIndex = 0;
        s.lastSeq = seq;
        NetworkManager.sendAction(player, CombatAction.DASH_PUNCH, seq);
    }
}
