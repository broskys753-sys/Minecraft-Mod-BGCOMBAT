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
    M1_4("m1_4"),               // right kick
    // aerial M1 chain (the 4th aerial M1 is the flying kick)
    AIR_M1_1("air_m1_1"),
    AIR_M1_2("air_m1_2"),
    AIR_M1_3("air_m1_3"),
    M1_4_AIR_KICK("m1_4_air_kick"), // jump + 4th M1: flying kick, knocks the target down where it stands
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
    COMBAT_STANCE("combat_stance"),
    /** Epic Fight's own knockdown (fall, lie, get up): no file of ours, see AnimationSystem.resolve. */
    KNOCKDOWN_FALL(null),
    /** Ability 1: the Explosive Punch (mega right punch). */
    ABILITY_EXPLOSIVE_PUNCH("ability_explosive_punch"),
    /** Target of the Explosive Punch: hit reaction + flying backwards (the fall is KNOCKDOWN_FALL on landing). */
    BLAST_FLYING("blast_flying"),
    // v0.7: stun reactions of the M1 hits (played on the target), the dash punch and its long stun
    /** Hook on the left side of the face (attacker's right hook): the head whips to the right. */
    STUN_HEAD_R("stun_head_r"),
    /** Hook on the right side of the face (attacker's left hook): the head whips to the left. */
    STUN_HEAD_L("stun_head_l"),
    /** Kick in the right ribs: the body crumples over the side. */
    STUN_BODY("stun_body"),
    /** Punch in the stomach: the body folds forward. */
    STUN_GUT("stun_gut"),
    /** Long dizzy stun (dash punch). */
    STUN_DAZED("stun_dazed"),
    /** Forward dash into a target: a quick explosive right straight that stuns. */
    DASH_PUNCH("dash_punch"),
    // v0.10: ability 2, Explosive Pursuit & Grab
    /** Arms spread and drawn back behind the torso. */
    PG_POSE("pg_pose1"),
    /** Explosion behind: shot ~8 blocks forward. */
    PG_PROPEL("pg_propel"),
    /** Brake, hands crossed, both arms thrust forward: the big explosion. */
    PG_BLAST("pg_blast"),
    /** Second press: catapulted at the target. */
    PG_PURSUIT("pg_pursuit"),
    /** Catch the foot, then 3 s spinning while advancing. */
    PG_GRAB_SPIN("pg_grab_spin"),
    /** Brake, wind, fling toward the look. */
    PG_THROW("pg_throw"),
    /** Target: blown away, then hanging stunned in the air. */
    PG_BLASTED("pg_blasted"),
    /** Target: hanging by the right foot, swung round. */
    PG_GRABBED("pg_grabbed"),
    /** Target: the flight after the throw. */
    PG_THROWN("pg_thrown"),
    // v0.11: ability 3, Explosive Slam
    SLAM_TACKLE("slam_tackle"),
    SLAM_DRAG("slam_drag"),
    SLAM_LIFT("slam_lift"),
    SLAM_SPIN("slam_spin"),
    SLAM_SLAM("slam_slam"),
    /** Target, held by the neck (in step with the holder's clip of the same step). */
    SLAM_V_TACKLE("slam_v_tackle"),
    SLAM_V_DRAG("slam_v_drag"),
    SLAM_V_LIFT("slam_v_lift"),
    SLAM_V_SPIN("slam_v_spin"),
    SLAM_V_SLAM("slam_v_slam");

    private static final CombatAction[] VALUES = values();

    public final String animation;

    CombatAction(String animation) {
        this.animation = animation;
    }

    public boolean isAttack() {
        return ordinal() <= M1_4_AIR_KICK.ordinal() || this == ABILITY_EXPLOSIVE_PUNCH || this == DASH_PUNCH
                || isPursuitGrab() || isSlam();
    }

    public boolean isSlam() {
        return this == SLAM_TACKLE || this == SLAM_DRAG || this == SLAM_LIFT || this == SLAM_SPIN || this == SLAM_SLAM;
    }

    public boolean isPursuitGrab() {
        return this == PG_POSE || this == PG_PROPEL || this == PG_BLAST || this == PG_PURSUIT
                || this == PG_GRAB_SPIN || this == PG_THROW;
    }

    public boolean isAbility() {
        return this == ABILITY_EXPLOSIVE_PUNCH;
    }

    public boolean isStun() {
        return this == STUN_HEAD_R || this == STUN_HEAD_L || this == STUN_BODY || this == STUN_GUT || this == STUN_DAZED;
    }

    /** The stun animation the target of this attack plays (a normal hit). */
    public CombatAction stunReaction() {
        return switch (this) {
            case M1_1, AIR_M1_1 -> STUN_HEAD_R; // right hook
            case M1_2, AIR_M1_2 -> STUN_HEAD_L; // left hook
            case M1_3 -> STUN_BODY;             // left roundhouse kick in the ribs
            case DASH_PUNCH -> STUN_DAZED;
            default -> STUN_GUT;
        };
    }

    public boolean isDash() {
        return this == DASH_FORWARD || this == DASH_BACK || this == DASH_RIGHT || this == DASH_LEFT;
    }

    public boolean isFinisher() {
        return this == M1_4 || this == M1_4_AIR_KICK;
    }

    /** 0..3 position in the combo for attacks, -1 otherwise. */
    public int comboIndex() {
        return switch (this) {
            case M1_1, AIR_M1_1 -> 0;
            case M1_2, AIR_M1_2 -> 1;
            case M1_3, AIR_M1_3 -> 2;
            case M1_4, M1_4_AIR_KICK -> 3;
            default -> -1;
        };
    }

    public static CombatAction byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : null;
    }

    /**
     * Picks the attack for a combo index given the context. The 4th hit is the flying kick when the player is in
     * the air, or is jumping (jump held on the ground = leaving the ground this tick); otherwise the right kick.
     */
    public static CombatAction attackFor(int comboIndex, boolean airborne, boolean jumpHeld) {
        if (comboIndex >= 3) return airborne || jumpHeld ? M1_4_AIR_KICK : M1_4;
        if (airborne) {
            return switch (comboIndex) {
                case 0 -> AIR_M1_1;
                case 1 -> AIR_M1_2;
                default -> AIR_M1_3;
            };
        }
        return switch (comboIndex) {
            case 0 -> M1_1;
            case 1 -> M1_2;
            default -> M1_3;
        };
    }
}
