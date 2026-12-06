package dev.bgblades.combat.state;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Server-side combat state per LivingEntity. Weak keys: an entity that is unloaded or dies is collected
 * automatically, so no capability or mixin is needed. Only touched on the server thread.
 */
public final class CombatStates {
    private static final Map<LivingEntity, CombatState> STATES = new WeakHashMap<>();

    private CombatStates() {}

    @Nullable
    public static CombatState getOrNull(LivingEntity entity) {
        return STATES.get(entity);
    }

    public static CombatState get(LivingEntity entity) {
        return STATES.computeIfAbsent(entity, e -> new CombatState());
    }

    public static void remove(LivingEntity entity) {
        STATES.remove(entity);
    }
}
