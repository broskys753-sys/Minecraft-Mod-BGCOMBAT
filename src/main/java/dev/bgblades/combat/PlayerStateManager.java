package dev.bgblades.combat;

import dev.bgblades.combat.data.AttackDefinition;
import dev.bgblades.combat.state.CombatStateType;
import dev.bgblades.config.CombatConfig;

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

    /** Abilities: from a free stance; 0.86: also out of Null's third M1, as soon as its blow is over, like a dash or a parry. */
    public static boolean canStartAbility(CombatStateType type, int stateTicks, AttackDefinition attack) {
        return switch (type) {
            case IDLE, ENDLAG -> true;
            case ATTACKING -> isNullThird(type, attack) && stateTicks >= attack.cancelTick();
            default -> false;
        };
    }

    /** Null's third M1 is under way: a dash or an ability asked for before its blow is over is not lost, it follows it at once. */
    public static boolean isNullThird(CombatStateType type, AttackDefinition attack) {
        return type == CombatStateType.ATTACKING && attack != null && attack.action() == CombatAction.NULL_M1_3;
    }

    /** The server's clock may run a tick behind the client that asked: enough for the request to be turned down. */
    public static int asked(CombatStateType type, int stateTicks, AttackDefinition attack) {
        return isNullThird(type, attack) ? stateTicks + 1 : stateTicks;
    }

    public static boolean canStartBlock(CombatStateType type, int stateTicks, AttackDefinition attack) {
        return switch (type) {
            case IDLE -> true;
            case ATTACKING -> attack != null && stateTicks >= attack.cancelTick();
            default -> false;
        };
    }
}
