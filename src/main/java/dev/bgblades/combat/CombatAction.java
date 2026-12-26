package dev.bgblades.combat;

/**
 * Every animated combat action. The ordinal is used on the network, the {@code animation} is the
 * Epic Fight animation id ({@code bgblades:combat/<animation>}, file {@code assets/bgblades/animmodels/animations/combat/<animation>.json}).
 */
public enum CombatAction {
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
    /** Flying backwards after a heavy hit (the fall is KNOCKDOWN_FALL on landing). */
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
    /** Both legs cut: falling down, then lying there (loop). */
    DOWNED_FALL("downed_fall"),
    DOWNED("downed"),
    /** Regeneration standing / lying, and getting up after it. */
    REGEN("regen"),
    REGEN_DOWNED("regen_downed"),
    REGEN_GETUP("regen_getup"),
    /** Fists to the hips, the chest thrown open in a burst of blue, into his stance. */
    SR_TRANSFORM("sr_transform"),
    /** Back out of the stance. */
    /** Seiran's M1s (SeiranM1, 0.67): the right arm shot out level from a horse stance. */
    SR_M1_1("sr_m1_1"),
    /** A dive with two low blows. */
    SR_M1_2("sr_m1_2"),
    /** A flip in the air, the heel brought down. */
    SR_M1_3("sr_m1_3"),
    /** Into the belly, three long blows, the last straight right (the finisher). */
    SR_M1_4("sr_m1_4"),
    /** Whoever each of them lands on. */
    SR_M1_V1("sr_m1_v1"),
    SR_M1_V2("sr_m1_v2"),
    SR_M1_V3("sr_m1_v3"),
    SR_M1_V4("sr_m1_v4"),
    /** 0.140: thrown away by the last straight of the fourth. */
    SR_M1_V5("sr_m1_v5"),
    /** Seiran's ability 1 - the combo of eleven blows (SrBarrageSystem). */
    SR_S1("sr_s1"),
    /** The combo with nothing in reach: its first two blows into the air. */
    SR_S1_MISS("sr_s1_miss"),
    /** Its target, from the first blow to the last. */
    SR_S1_VICTIM("sr_s1_victim"),
    /** 0.142: its key again at the end: the burning fist, the throw, the leap back (SrAfterSystem); its target, till it is up again / dead. */
    SR_S6("sr_s6"),
    SR_S6_VICTIM("sr_s6_victim"),
    SR_S6_DEAD("sr_s6_dead"),
    /** Seiran's ability 2 - the close up, the barrage, the last left (SrRushSystem). */
    SR_S2("sr_s2"),
    SR_S2_MISS("sr_s2_miss"),
    /** Its target, to the moment it lands. */
    SR_S2_VICTIM("sr_s2_victim"),
    /** Seiran's ability 3 - the circle, the fist into the ground (SrCompassSystem); its target, till it is up again / dead. */
    SR_S3("sr_s3"),
    SR_S3_MISS("sr_s3_miss"),
    SR_S3_VICTIM("sr_s3_victim"),
    SR_S3_DEAD("sr_s3_dead"),
    /** Seiran's ability 4 - the twelve blows, the dragons, the uppercut (SrDragonSystem); its target, till it is up again / dead. */
    SR_S4("sr_s4"),
    SR_S4_MISS("sr_s4_miss"),
    SR_S4_VICTIM("sr_s4_victim"),
    SR_S4_DEAD("sr_s4_dead"),
    /** 0.76: ability 4 (SrAirSystem): the spheres from the ground, from the air, landing after them; hit by one. */
    SR_S5("sr_s5"),
    SR_S5_AIR("sr_s5_air"),
    SR_S5_LAND("sr_s5_land"),
    /** 0.79: the same two while his ultimate runs (the red ones). */
    SR_U4("sr_u4"),
    SR_U4_AIR("sr_u4_air"),
    SR_S5_V1("sr_s5_v1"),
    SR_S5_V2("sr_s5_v2"),
    /** 0.72: Seiran's ultimate called up (SrUltimateSystem). */
    SR_ULT("sr_ult"),
    /** 0.74: the first ability of the ultimate (SrPunishSystem); its target, till it is up again / dead. */
    SR_U1("sr_u1"),
    SR_U1_MISS("sr_u1_miss"),
    SR_U1_VICTIM("sr_u1_victim"),
    SR_U1_DEAD("sr_u1_dead"),
    /** 0.77: the first ability of the ultimate: the series and the two fists (SrRuinSystem); its target, till it is up again / dead. */
    SR_U2("sr_u2"),
    SR_U2_VICTIM("sr_u2_victim"),
    SR_U2_DEAD("sr_u2_dead"),
    /** 0.78: the second: the nine kicks and the heel (SrLegsSystem); nobody in reach; its target, till it is up again / dead. */
    SR_U3("sr_u3"),
    SR_U3_MISS("sr_u3_miss"),
    SR_U3_VICTIM("sr_u3_victim"),
    SR_U3_DEAD("sr_u3_dead"),
    /** 0.80: the third: the dark room, the blows, the star and the light through it (SrNovaSystem); nobody in reach; its
     *  target, till it is up again / dead. */
    SR_U5("sr_u5"),
    SR_U5_MISS("sr_u5_miss"),
    SR_U5_VICTIM("sr_u5_victim"),
    SR_U5_DEAD("sr_u5_dead"),
    /** 0.57: Seiran's forward dash run into a target: a straight right with the blue blast. */
    SR_DASH_PUNCH("sr_dash_punch"),
    /** 0.83: Null - his parry (shown in place of BLOCK_START / BLOCK_HOLD / BLOCK_IMPACT), his forward dash (in place of
     *  DASH_FORWARD) and the straight right that ends it (when the dash is over or a target is reached). */
    NULL_BLOCK_START("null_block_start"),
    NULL_BLOCK_HOLD("null_block_hold"),
    NULL_BLOCK_IMPACT("null_block_impact"),
    NULL_DASH("null_dash"),
    NULL_DASH_PUNCH("null_dash_punch"),
    /** 0.84: Null's transformation: into the low wide stance, half a second in it, back. */
    NULL_TRANSFORM("null_transform"),
    /** 0.84: Null's M1s (SeiranM1): right hook, left hook, right uppercut, the turning kick that throws away. */
    NULL_M1_1("null_m1_1"),
    NULL_M1_2("null_m1_2"),
    NULL_M1_3("null_m1_3"),
    NULL_M1_4("null_m1_4"),
    /** Whoever each of them lands on. */
    NULL_M1_V1("null_m1_v1"),
    NULL_M1_V2("null_m1_v2"),
    NULL_M1_V3("null_m1_v3"),
    NULL_M1_V4("null_m1_v4"),
    /** 0.85: Null's first ability (NullComboSystem); nobody in reach; its target, till it is up again / dead. */
    NULL_S1("null_s1"),
    NULL_S1_MISS("null_s1_miss"),
    NULL_S1_VICTIM("null_s1_victim"),
    NULL_S1_DEAD("null_s1_dead"),
    /** 0.87: Null's fourth M1 when he is off the ground: once round forwards, the heel brought down; whoever is under it. */
    NULL_M1_4_AIR("null_m1_4_air"),
    NULL_M1_V5("null_m1_v5"),
    /** 0.88: Null's second ability (NullPullSystem); nobody in reach; its target, till it is up again / dead. */
    NULL_S2("null_s2"),
    NULL_S2_MISS("null_s2_miss"),
    NULL_S2_VICTIM("null_s2_victim"),
    NULL_S2_DEAD("null_s2_dead"),
    /** 0.136: its red variant (NullRedSystem), from the cut on: he, the target. */
    NULL_S2_RED("null_s2_red"),
    NULL_S2_RED_VICTIM("null_s2_red_victim"),
    /** 0.92: Null's fourth ability, the counter (NullCounterSystem): the stance and back; what follows a blow; whoever struck, till it is up again / dead. */
    NULL_S4("null_s4"),
    NULL_S4_HIT("null_s4_hit"),
    NULL_S4_VICTIM("null_s4_victim"),
    NULL_S4_DEAD("null_s4_dead"),
    /** 0.126: Null's third ability (NullShotSystem): the arm goes out and the sphere fills; as long as the key is held; the shot. */
    NULL_S3_CHARGE("null_s3_charge"),
    NULL_S3_HOLD("null_s3_hold"),
    NULL_S3("null_s3"),
    /** 0.131: Null's ultimate (NullHonoredSystem): as the others see it; as he sees himself (put in its place by his own client). */
    NULL_ULT("null_ult"),
    NULL_ULT_SELF("null_ult_self"),
    /** 0.146: the first ability of his ultimate, the domain (NullVoidSystem): he; whoever is in there, in the film and after it, till it breaks. */
    NULL_U1("null_u1"),
    /** Never played: how he is drawn in the strip (client/fx/NullVoidFx). */
    NULL_U1_STRIP("null_u1_strip"),
    NULL_U1_BOWED("null_u1_bowed"),
    /** 0.154: it has broken: slowly out of that into however they stand by themselves (BGAnimations.wake). */
    NULL_U1_WAKE("null_u1_wake"),
    /** 0.147: Igris' M1s with the greatsword (SeiranM1): down from the right, level from the left, up from under, down with both hands. */
    IGRIS_M1_1("ig_m1_1"),
    IGRIS_M1_2("ig_m1_2"),
    IGRIS_M1_3("ig_m1_3"),
    IGRIS_M1_4("ig_m1_4"),
    /** Whoever each of them lands on. */
    IGRIS_M1_V1("ig_m1_v1"),
    IGRIS_M1_V2("ig_m1_v2"),
    IGRIS_M1_V3("ig_m1_v3"),
    IGRIS_M1_V4("ig_m1_v4");

    private static final CombatAction[] VALUES = values();

    public final String animation;

    CombatAction(String animation) {
        this.animation = animation;
    }

    public boolean isAttack() {
        return isDashPunch() || SeiranM1.is(this);
    }

    /** The forward dash ended in a blow: Seiran's or Null's. */
    public boolean isDashPunch() {
        return this == SR_DASH_PUNCH || this == NULL_DASH_PUNCH;
    }

    /** 0.83: the clip that shows this action for that character (Null has his own parry and forward dash). */
    public CombatAction shownBy(CharacterType c) {
        if (c != CharacterType.NULL) return this;
        return switch (this) {
            case BLOCK_START -> NULL_BLOCK_START;
            case BLOCK_HOLD -> NULL_BLOCK_HOLD;
            case BLOCK_IMPACT -> NULL_BLOCK_IMPACT;
            case DASH_FORWARD -> NULL_DASH;
            default -> this;
        };
    }

    /** The first animation of a character, when it is chosen (0.85; it was the transformation). */
    public boolean isTransform() {
        return this == SR_TRANSFORM || this == NULL_TRANSFORM;
    }

    /** 0.84: one of Null's own (his effects are NullFx's, never Seiran's). */
    public boolean isNulls() {
        return this == NULL_U1 || this == NULL_TRANSFORM || this == NULL_DASH_PUNCH || this == NULL_S1 || this == NULL_S1_MISS || this == NULL_S2 || this == NULL_S2_RED || this == NULL_S2_MISS || this == NULL_S3 || this == NULL_S3_CHARGE || this == NULL_S3_HOLD || this == NULL_S4 || this == NULL_S4_HIT || isNullM1();
    }

    public boolean isNullM1() {
        return this == NULL_M1_1 || this == NULL_M1_2 || this == NULL_M1_3 || this == NULL_M1_4 || this == NULL_M1_4_AIR;
    }

    public boolean isIgrisM1() {
        return this == IGRIS_M1_1 || this == IGRIS_M1_2 || this == IGRIS_M1_3 || this == IGRIS_M1_4;
    }

    public boolean isStun() {
        return this == STUN_HEAD_R || this == STUN_HEAD_L || this == STUN_BODY || this == STUN_GUT || this == STUN_DAZED;
    }

    /** The stun animation for the given blow of this attack. */
    public CombatAction stunReaction(int window) {
        return switch (this) {
            case SR_M1_1 -> STUN_BODY;
            case SR_M1_2 -> STUN_HEAD_L;
            case SR_M1_3 -> STUN_HEAD_R;
            case SR_M1_4 -> window % 2 == 0 ? STUN_HEAD_L : STUN_HEAD_R;
            case IGRIS_M1_1 -> STUN_BODY;
            case NULL_M1_1 -> STUN_HEAD_R;
            case NULL_M1_2, IGRIS_M1_2 -> STUN_HEAD_L;
            case SR_DASH_PUNCH, NULL_DASH_PUNCH -> STUN_DAZED;
            default -> STUN_GUT;
        };
    }

    public boolean isDash() {
        return this == DASH_FORWARD || this == DASH_BACK || this == DASH_RIGHT || this == DASH_LEFT;
    }

    public boolean isFinisher() {
        return this == SR_M1_4 || this == NULL_M1_4 || this == NULL_M1_4_AIR || this == IGRIS_M1_4;
    }

    /** 0..3 position in the combo for the M1s, -1 otherwise. */
    public int comboIndex() {
        return switch (this) {
            case SR_M1_1, NULL_M1_1, IGRIS_M1_1 -> 0;
            case SR_M1_2, NULL_M1_2, IGRIS_M1_2 -> 1;
            case SR_M1_3, NULL_M1_3, IGRIS_M1_3 -> 2;
            case SR_M1_4, NULL_M1_4, NULL_M1_4_AIR, IGRIS_M1_4 -> 3;
            default -> -1;
        };
    }

    public static CombatAction byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : null;
    }

    /** 0.87: the same, off the ground or not: only Null's fourth is another one there. */
    public static CombatAction m1(int index, CharacterType c, boolean airborne) {
        CombatAction a = m1(index, c);
        return airborne && a == NULL_M1_4 ? NULL_M1_4_AIR : a;
    }

    /** The M1 of that character at this place of the combo (0..3). */
    public static CombatAction m1(int index, CharacterType c) {
        if (c == CharacterType.IGRIS) return switch (index) {
            case 0 -> IGRIS_M1_1;
            case 1 -> IGRIS_M1_2;
            case 2 -> IGRIS_M1_3;
            default -> IGRIS_M1_4;
        };
        if (c == CharacterType.NULL) return switch (index) {
            case 0 -> NULL_M1_1;
            case 1 -> NULL_M1_2;
            case 2 -> NULL_M1_3;
            default -> NULL_M1_4;
        };
        return switch (index) {
            case 0 -> SR_M1_1;
            case 1 -> SR_M1_2;
            case 2 -> SR_M1_3;
            default -> SR_M1_4;
        };
    }
}
