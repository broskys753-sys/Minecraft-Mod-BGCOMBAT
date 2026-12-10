package dev.bgblades;

import dev.bgblades.combat.state.CombatState;
import dev.bgblades.combat.state.CombatStates;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

import java.util.function.Predicate;

/** Small shared helpers + a bridge from common code to client-only state. */
public final class CombatHooks {
    /** Set by the client: true while the LOCAL player cannot move/jump (hitstun, knockdown...). */
    public static Predicate<LivingEntity> clientMovementLock = e -> false;
    /** Set by the client: Battlegrounds mode is on for this player (local toggle / server flags for others). */
    public static Predicate<Player> clientBattlegroundsMode = p -> false;
    /** Set by the client: this entity is down on the ground (both legs cut), as the client knows it. */
    public static Predicate<LivingEntity> clientDowned = e -> false;

    private CombatHooks() {}

    public static boolean isMovementLocked(LivingEntity entity) {
        if (entity.level().isClientSide) {
            return clientMovementLock.test(entity);
        }
        if (dev.bgblades.combat.LimbSystem.isDowned(entity) || dev.bgblades.combat.LimbSystem.isRegenerating(entity)) return true;
        if (dev.bgblades.combat.ImpaleSystem.isBusy(entity) || dev.bgblades.combat.ImpaleSystem.isHeld(entity)) return true;
        if (dev.bgblades.combat.TendrilSystem.isBusy(entity) || dev.bgblades.combat.TendrilSystem.isHeld(entity)) return true;
        if (dev.bgblades.combat.RushSystem.isHeld(entity)) return true;
        if (dev.bgblades.combat.CounterSystem.isHeld(entity) || dev.bgblades.combat.CounterSystem.isBusy(entity)) return true;
        if (dev.bgblades.combat.ShadowSlashSystem.isStill(entity)) return true;
        if (dev.bgblades.combat.SkySystem.isHeld(entity)) return true;
        if (dev.bgblades.combat.ShadowSlashSystem.isHeld(entity)) return true;
        if (dev.bgblades.combat.ForestSystem.isHeld(entity) || dev.bgblades.combat.ForestSystem.isBusy(entity)) return true;
        if (dev.bgblades.combat.FlurrySystem.isHeld(entity) || dev.bgblades.combat.FlurrySystem.isBusy(entity)) return true;
        CombatState s = CombatStates.getOrNull(entity);
        return s != null && s.type().isIncapacitated();
    }

    /** Battlegrounds mode switched on for this player (toggle key H), on either logical side. */
    public static boolean isBattlegroundsMode(Player player) {
        if (player.level().isClientSide) return clientBattlegroundsMode.test(player);
        CombatState s = CombatStates.getOrNull(player);
        return s != null && s.combatMode;
    }

    /**
     * Our combat system works while Epic Fight is in its VANILLA mode (Epic Fight's own battle mode,
     * toggled with its key, keeps Epic Fight's combat). Epic Fight renders and animates the player in
     * both modes.
     */
    public static boolean isEpicFightBattleMode(Player player) {
        PlayerPatch<?> patch = EpicFightCapabilities.getEntityPatch(player, PlayerPatch.class);
        return patch != null && patch.isEpicFightMode();
    }
}
