package dev.bgcombat.combat;

/**
 * Every animated combat action. The ordinal is used on the network, the {@code animation} is the
 * Epic Fight animation id ({@code bgcombat:combat/<animation>}, file {@code assets/bgcombat/animmodels/animations/combat/<animation>.json}).
 */
public enum CombatAction {
    // ground M1 chain
    M1_1("m1_1"),
    M1_2("m1_2"),
    M1_3("m1_3"),
    M1_4("m1_4"),
    M1_4_UPPERCUT("m1_4_uppercut"),
    // aerial M1 chain
    AIR_M1_1("air_m1_1"),
    AIR_M1_2("air_m1_2"),
    AIR_M1_3("air_m1_3"),
    AIR_M1_4("air_m1_4"), // downslam
    // dashes
    DASH_FORWARD("dash_forward"),
    DASH_BACK("dash_back"),
    DASH_RIGHT("dash_right"),
    DASH_LEFT("dash_left"),
    // block
    BLOCK_START("block_start"),
    BLOCK_HOLD("block_hold"),
    BLOCK_IMPACT("block_impact"),
    GUARD_BREAK("guard_break"),
    // reactions
    HIT_REACT_1("hit_react_1"),
    HIT_REACT_2("hit_react_2"),
    KNOCKBACK("knockback"),
    KNOCKDOWN_GETUP("knockdown_getup"),
    COMBAT_STANCE("combat_stance");

    private static final CombatAction[] VALUES = values();

    public final String animation;

    CombatAction(String animation) {
        this.animation = animation;
    }

    public boolean isAttack() {
        return ordinal() <= AIR_M1_4.ordinal();
    }

    public boolean isDash() {
        return this == DASH_FORWARD || this == DASH_BACK || this == DASH_RIGHT || this == DASH_LEFT;
    }

    public boolean isFinisher() {
        return this == M1_4 || this == M1_4_UPPERCUT || this == AIR_M1_4;
    }

    /** 0..3 position in the combo for attacks, -1 otherwise. */
    public int comboIndex() {
        return switch (this) {
            case M1_1, AIR_M1_1 -> 0;
            case M1_2, AIR_M1_2 -> 1;
            case M1_3, AIR_M1_3 -> 2;
            case M1_4, M1_4_UPPERCUT, AIR_M1_4 -> 3;
            default -> -1;
        };
    }

    public static CombatAction byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : null;
    }

    /** Picks the attack for a combo index given the context. */
    public static CombatAction attackFor(int comboIndex, boolean airborne, boolean jumpHeld) {
        if (airborne) {
            return switch (comboIndex) {
                case 0 -> AIR_M1_1;
                case 1 -> AIR_M1_2;
                case 2 -> AIR_M1_3;
                default -> AIR_M1_4;
            };
        }
        return switch (comboIndex) {
            case 0 -> M1_1;
            case 1 -> M1_2;
            case 2 -> M1_3;
            default -> jumpHeld ? M1_4_UPPERCUT : M1_4;
        };
    }
}
