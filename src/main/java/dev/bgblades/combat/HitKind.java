package dev.bgblades.combat;

/** Outcome of a hit, sent to clients for effects, sounds and reaction animations. */
public enum HitKind {
    HIT,
    FINISHER,
    /** Flying kick: the target drops where it stands and lies down. */
    KNOCKDOWN,
    BLOCKED,
    GUARD_BREAK,
    /** Explosive Punch: blown ~10 blocks away (through walls), falls on landing. */
    MEGA_BLAST,
    /** A body thrown by the execution slash hits the ground (impact effects only). */
    GROUND_SLAM;

    private static final HitKind[] VALUES = values();

    public static HitKind byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : HIT;
    }
}
