package dev.bgcombat.combat.state;

import org.jetbrains.annotations.Nullable;

/**
 * Duck interface implemented on every LivingEntity by {@code LivingEntityMixin}.
 * The state is created lazily the first time an entity takes part in combat.
 */
public interface CombatHolder {
    @Nullable
    CombatState bgcombat$getStateOrNull();

    CombatState bgcombat$getState();
}
