package dev.bgcombat.combat;

import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.combat.state.CombatStates;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;

/** Abilities (server). Ability 1: the Explosive Punch. The hit itself goes through the attack pipeline (M1System.tickAttack). */
public final class AbilitySystem {
    private AbilitySystem() {}

    public static void requestExplosivePunch(ServerPlayer player, int seq) {
        CombatState s = CombatStates.get(player);
        long now = player.level().getGameTime();
        if (!CombatSystem.canUseCombat(player, s) || now < s.abilityReadyAt
                || !PlayerStateManager.canStartDash(s.type(), s.stateTicks, s.attack)) {
            NetworkManager.sendReject(player, seq);
            return;
        }
        CombatAction action = CombatAction.ABILITY_EXPLOSIVE_PUNCH;
        AttackDefinition def = AttackDefinition.of(action);
        s.setType(CombatStateType.ATTACKING, def.totalTicks());
        s.attack = def;
        s.hitThisAttack.clear();
        s.bufferedM1 = false;
        s.nextComboIndex = 0;
        s.lastSeq = seq;
        s.abilityReadyAt = now + CombatConfig.get().explosivePunchCooldownTicks;
        NetworkManager.sendAction(player, action, seq);
    }
}
