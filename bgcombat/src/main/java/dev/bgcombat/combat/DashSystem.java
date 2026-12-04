package dev.bgcombat.combat;

import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Dashes. Player movement in Minecraft is simulated by the client, so the dash velocity is applied
 * client-side with vanilla physics (walls block it, steps are climbed, slopes and slabs work). The server is
 * authoritative on WHETHER a dash may happen (state + cooldown), sets the DASHING state (used for
 * invulnerability and to block other actions) and tells everyone to show the animation and trail.
 */
public final class DashSystem {
    private DashSystem() {}

    public static void request(ServerPlayerEntity player, int seq, DashDirection dir) {
        CombatState s = NetworkManager.state(player);
        CombatConfig cfg = CombatConfig.get();
        long now = player.getWorld().getTime();
        boolean ok = CombatSystem.canUseCombat(player, s)
                && PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)
                && now >= s.dashReadyAt[dir.ordinal()]
                && !player.isFallFlying()
                && !player.hasVehicle();
        if (!ok) {
            NetworkManager.sendReject(player, seq);
            s.selfDirty = true; // resend cooldowns so the client corrects itself
            return;
        }
        start(player, s, dir, seq, now, cfg);
    }

    private static void start(ServerPlayerEntity player, CombatState s, DashDirection dir, int seq, long now, CombatConfig cfg) {
        s.setType(CombatStateType.DASHING, cfg.dashDurationTicks);
        s.dashDirection = dir;
        s.lastSeq = seq;
        long readyAt = now + dir.cooldown(cfg);
        if (cfg.dashSharedCooldown) {
            for (int i = 0; i < s.dashReadyAt.length; i++) s.dashReadyAt[i] = readyAt;
        } else {
            s.dashReadyAt[dir.ordinal()] = readyAt;
            // the two side dashes share their cooldown
            if (dir == DashDirection.LEFT) s.dashReadyAt[DashDirection.RIGHT.ordinal()] = readyAt;
            if (dir == DashDirection.RIGHT) s.dashReadyAt[DashDirection.LEFT.ordinal()] = readyAt;
        }
        s.invulnerableUntil = now + cfg.dashInvulnerableTicks;
        // a dash cancels a buffered attack and resets fall damage accumulated so far
        s.bufferedM1 = false;
        player.fallDistance = 0;
        NetworkManager.sendAction(player, dir.action, seq);
    }
}
