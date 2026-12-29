package dev.bgblades.combat;

/**
 * 0.234: Genos' ultimate called up (the user's video, its frames / 1.5; the film on the client: client/fx/GenosUltFx; the clip: anims_genos_m1.ge_ult: the same ticks). Bent over in lightning; both arms up
 * (RAISE), down (SWING), driven into the ground (HANDS): rings of fire run down them (RINGS), lightning (VOLTS), the ground melts (MOLTEN), bursts (SPARKS), great bolts cross (GREAT);
 * he rises half a block over it (RISE, UP), hangs there, the thrusters on his shoulders lit, lightning from his hands to the ground; both feet stamped down with a small wave (SLAM); up again (LEN): from there it runs.
 * Who calls it up, the bar, what nails him to the spot: SrUltimateSystem.
 */
public final class GenosUltSystem {
    /** SrBarrageMsg (the end: SrUltimateSystem.END). */
    public static final int START = 70;
    public static final int RAISE = 27, SWING = 39, HANDS = 47, RINGS = 57, VOLTS = 79, MOLTEN = 87, SPARKS = 97, GREAT = 101, RISE = 112, UP = 120, SLAM = 148, LEN = 172;
    /** Who stands this near is pushed off, unhurt: as the hands go into the ground; by the wave of the stamp. */
    static final double NEAR = 3.2, WAVE = 4.5;

    private GenosUltSystem() {}
}
