package dev.bgcombat.combat;

import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.combat.state.CombatStates;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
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
        s.setType(CombatStateType.DASHING, cfg.dashDurationTicks);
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
        s.bufferedM1 = false;
        player.fallDistance = 0;
        NetworkManager.sendAction(player, dir.action, seq);
    }
}
