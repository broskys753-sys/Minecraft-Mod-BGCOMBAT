package dev.bgcombat.combat;

import dev.bgcombat.combat.data.AttackDefinition;
import dev.bgcombat.combat.state.CombatStateType;
import dev.bgcombat.config.CombatConfig;

/**
 * The transition rules of the combat state machine. Pure functions, used identically by the server
 * (authoritative) and by the client (prediction), so both always agree on what is allowed.
 *
 * <pre>
 *  from \ to      M1     DASH    BLOCK
 *  IDLE           yes    yes     yes
 *  ATTACKING      chain  cancel  cancel      (chain/cancel windows from AttackDefinition; never during a finisher)
 *  DASHING        late   no      no          (M1 allowed from dashAttackCancelTick)
 *  BLOCKING       no     yes     -
 *  BLOCK_STAGGER  no     no      (kept)
 *  HITSTUN/KNOCKDOWN/GUARD_BROKEN/ENDLAG: nothing
 * </pre>
 */
public final class PlayerStateManager {
    private PlayerStateManager() {}

    public static boolean canStartM1(CombatStateType type, int stateTicks, AttackDefinition attack) {
        CombatConfig cfg = CombatConfig.get();
        return switch (type) {
            case IDLE -> true;
            case ATTACKING -> attack != null && stateTicks >= attack.chainTick();
            case DASHING -> stateTicks >= cfg.dashAttackCancelTick;
            default -> false;
        };
    }

    /** True if the M1 is not allowed yet but will be soon (worth buffering the input). */
    public static boolean canBufferM1(CombatStateType type) {
        return type == CombatStateType.ATTACKING || type == CombatStateType.DASHING;
    }

    public static boolean canStartDash(CombatStateType type, int stateTicks, AttackDefinition attack) {
        return switch (type) {
            case IDLE, BLOCKING -> true;
            case ATTACKING -> attack != null && stateTicks >= attack.cancelTick();
            default -> false;
        };
    }

    public static boolean canStartBlock(CombatStateType type, int stateTicks, AttackDefinition attack) {
        return switch (type) {
            case IDLE -> true;
            case ATTACKING -> attack != null && stateTicks >= attack.cancelTick();
            default -> false;
        };
    }
}
