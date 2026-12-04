package dev.bgcombat;

import dev.bgcombat.combat.state.CombatHolder;
import dev.bgcombat.combat.state.CombatState;
import net.minecraft.entity.LivingEntity;

import java.util.function.Predicate;

/**
 * Small bridge between common code (mixins) and client-only code, so common classes never reference
 * client classes (which would crash a dedicated server).
 */
public final class CombatHooks {
    /** Set by the client: true while the LOCAL player cannot move/jump (hitstun, knockdown...). */
    public static Predicate<LivingEntity> clientMovementLock = e -> false;

    private CombatHooks() {}

    public static boolean isMovementLocked(LivingEntity entity) {
        if (entity.getWorld().isClient) {
            return clientMovementLock.test(entity);
        }
        CombatState s = ((CombatHolder) entity).bgcombat$getStateOrNull();
        return s != null && s.type().isIncapacitated();
    }
}
