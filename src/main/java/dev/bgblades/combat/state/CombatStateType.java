package dev.bgblades.combat.state;

public enum CombatStateType {
    IDLE,
    ATTACKING,
    DASHING,
    BLOCKING,
    BLOCK_STAGGER,
    HITSTUN,
    KNOCKDOWN,
    GUARD_BROKEN,
    ENDLAG;

    private static final CombatStateType[] VALUES = values();

    public static CombatStateType byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : IDLE;
    }

    /** States in which the entity cannot act at all. */
    public boolean isIncapacitated() {
        return this == HITSTUN || this == KNOCKDOWN || this == GUARD_BROKEN;
    }
}
