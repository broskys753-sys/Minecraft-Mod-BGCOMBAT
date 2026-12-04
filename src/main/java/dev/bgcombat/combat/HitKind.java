package dev.bgcombat.combat;

/** Outcome of a hit, sent to clients for effects, sounds and reaction animations. */
public enum HitKind {
    HIT,
    FINISHER,
    UPPERCUT,
    DOWNSLAM,
    BLOCKED,
    GUARD_BREAK;

    private static final HitKind[] VALUES = values();

    public static HitKind byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : HIT;
    }
}
