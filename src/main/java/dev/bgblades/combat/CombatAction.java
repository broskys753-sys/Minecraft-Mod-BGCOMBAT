package dev.bgblades.combat;

/**
 * Every animated combat action. The ordinal is used on the network, the {@code animation} is the
 * Epic Fight animation id ({@code bgblades:combat/<animation>}, file {@code assets/bgblades/animmodels/animations/combat/<animation>.json}).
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
    /** The transformation: the blades burst out of the forearms, the horns out of the forehead (key V). */
    TRANSFORM("bl_transform"),
    /** Back to normal: the blades and horns sink back in. */
    RETRACT("bl_retract"),
    /** Forward dash run into a target: the dash ends in a lunging blade slash that leaves it dizzy. */
    DASH_SLASH("dash_slash"),
    // one arm left: the M1 set changes (the clips for the right arm; "_l" = the mirror, left arm left)
    /** One arm: low right -> high left with the remaining arm. */
    OA_M1_1("oa_m1_1"),
    /** One arm: right -> left. */
    OA_M1_2("oa_m1_2"),
    /** One arm: a lunging thrust. */
    OA_M1_3("oa_m1_3"),
    /** One arm: a kick that sends the target flying. */
    OA_M1_4("oa_m1_4"),
    OA_M1_1_L("oa_m1_1_l"),
    OA_M1_2_L("oa_m1_2_l"),
    OA_M1_3_L("oa_m1_3_l"),
    OA_M1_4_L("oa_m1_4_l"),
    /** Both legs cut: falling down, then lying there (loop). */
    DOWNED_FALL("downed_fall"),
    DOWNED_FALL_SLOW("downed_fall_slow"),
    DOWNED("downed"),
    /** Regeneration standing / lying, and getting up after it. */
    REGEN("regen"),
    REGEN_DOWNED("regen_downed"),
    REGEN_GETUP("regen_getup"),
    /** Ability 1 - Impale: the thrust, holding the target up on the blade, the throw; and the target hanging on it. */
    IMPALE_STAB("impale_stab"),
    IMPALE_HOLD("impale_hold"),
    IMPALE_THROW("impale_throw"),
    /** The final: the left blade in too, then the arms flung apart tearing the target in two. */
    IMPALE_FINAL("impale_final"),
    IMPALED("impaled"),
    /** Ability 2 - Tendrils: arms thrust out and the filaments shot (cast), held out (hold, loop), the swing over
     * the head turning round and the slam (slam), the arms back (retract); the target pierced and convulsing (loop). */
    TENDRIL_CAST("tendril_cast"),
    TENDRIL_HOLD("tendril_hold"),
    TENDRIL_SLAM("tendril_slam"),
    TENDRIL_RETRACT("tendril_retract"),
    TENDRIL_STUNNED("tendril_stunned"),
    /** The final: the arms jerked back pulling the body in; the slow-motion kick; the body folding round the foot. */
    TENDRIL_YANK("tendril_yank"),
    TENDRIL_KICK("tendril_kick"),
    TENDRIL_KICKED("tendril_kicked"),
    /** Ability 3 - impale rush: the crouched stance with the forehead blade forward, then the head whipped to throw. */
    RUSH_STANCE("rush_stance"),
    RUSH_SHAKE("rush_shake"),
    /** The goring sprint (loop, before and after the catch) and the body carried on the forehead blade (loop). */
    RUSH_RUN("rush_run"),
    RUSH_IMPALED("rush_impaled"),
    /** The rush's final: the left blade drawn in, the dash, held by the throat (loop), the rising cut, the blade out. */
    RUSH_SHEATHE("rush_sheathe"),
    RUSH_FDASH("rush_fdash"),
    RUSH_GRAB("rush_grab"),
    RUSH_UPCUT("rush_upcut"),
    RUSH_REARM("rush_rearm"),
    /** Ability 4 - counter attack: the right blade in, the waiting stance (loop), holding by the face (loop), the
     *  blade bursting out and the throw, the blade back out (nobody struck); the one held by the face (loop). */
    COUNTER_SHEATHE("counter_sheathe"),
    COUNTER_STANCE("counter_stance"),
    COUNTER_GRAB("counter_grab"),
    COUNTER_BURST("counter_burst"),
    COUNTER_REARM("counter_rearm"),
    COUNTER_GRABBED("counter_grabbed"),
    /** The counter's final: the blade out through the skull, the arm flicked, back to the stance. */
    COUNTER_FEND("counter_fend"),
    /** Ability 1 - shadow slash: the stance while the key is held (loop), the arm out level after the cut, the one
     *  cut stunned on its feet (loop). */
    SLASH_READY("slash_ready"),
    SLASH_AFTER("slash_after"),
    /** The same with the left arm (the right one is gone). */
    SLASH_AFTER_L("slash_after_l"),
    SLASH_STUNNED("slash_stunned"),
    SLASH_DOOMED("slash_doomed"),
    /** Ability 2 - sky skewer: the rising kick, the leap, on the blade in the air (loop), the spin (loop), the fling at
     *  the ground, the landing; the one kicked up tumbling (loop). */
    SKY_KICK("sky_kick"),
    SKY_LEAP("sky_leap"),
    SKY_SKEWER("sky_skewer"),
    SKY_SPIN("sky_spin"),
    SKY_THROW("sky_throw"),
    SKY_LAND("sky_land"),
    SKY_TUMBLE("sky_tumble"),
    FL_SHOOT("fl_shoot"),
    FL_PULL("fl_pull"),
    FL_COMBO("fl_combo"),
    FL_FINISH("fl_finish"),
    SKY_F_PULL("sky_f_pull"),
    SKY_F_CHARGE("sky_f_charge"),
    SKY_F_STOMP("sky_f_stomp"),
    SKY_F_STRUNG("sky_f_strung"),
    SKY_F_CHARGE_SLOW("sky_f_charge_slow"),
    SKY_F_STOMP_SLOW("sky_f_stomp_slow"),
    SKY_F_STRUNG_SLOW("sky_f_strung_slow"),
    FOREST_PLUNGE("forest_plunge"),
    FOREST_HOLD("forest_hold"),
    FOREST_RIP("forest_rip"),
    SKY_READY("sky_ready"),
    SKY_WHIRLED("sky_whirled"),
    // ---------------------------------------------------------------- ability 4 - the dark wings (the blade demon)
    WINGS_SPROUT("wings_sprout"),
    WINGS_POSE("wings_pose"),
    WINGS_LAUNCH("wings_launch"),
    WINGS_HOVER("wings_hover"),
    WINGS_FLY_FWD("wings_fly_fwd"),
    WINGS_FLY_BACK("wings_fly_back"),
    WINGS_FLY_LEFT("wings_fly_left"),
    WINGS_FLY_RIGHT("wings_fly_right"),
    WINGS_DIVE("wings_dive"),
    WINGS_LAND("wings_land"),
    // ---------------------------------------------------------------- ability 3 - the dark leap (the blade demon)
    LEAP_CROUCH("leap_crouch"),
    LEAP_AIR("leap_air"),
    LEAP_SLAM("leap_slam"),
    // ---------------------------------------------------------------- ability 2 - the black whirl (the blade demon)
    BLADE_SPIN("blade_spin"),
    // ---------------------------------------------------------------- Malakor (two poison kama)
    /** The kama pulled off the back (0.9 s), spun while the poison covers them (1.5 s), into the hunched stance. */
    MK_TRANSFORM("mk_transform"),
    // ---------------------------------------------------------------- Kryos (two ice cleavers on chains)
    /** The cold drawn in, the ice spikes, the chains into the fists, the cleavers frozen out of them (2 s). */
    KR_TRANSFORM("kr_transform"),
    /** The cleavers shattered. */
    KR_SHEATHE("kr_sheathe"),
    /** Kryos' M1s: the cleavers thrown on their chains (KryosM1). Right cleaver lashed out and swung across to the right. */
    KR_M1_1("kr_m1_1"),
    /** The left one, across to the left. */
    KR_M1_2("kr_m1_2"),
    /** The right one whirled up over him and brought down far ahead. */
    KR_M1_3("kr_m1_3"),
    /** Both: out wide, up in a V, down crossing (the finisher). */
    KR_M1_4("kr_m1_4"),
    // ---------------------------------------------------------------- Seiran (bare hands, blue strikes)
    /** Fists to the hips, the chest thrown open in a burst of blue, into his stance. */
    SR_TRANSFORM("sr_transform"),
    /** Back out of the stance. */
    SR_SHEATHE("sr_sheathe"),
    /** Seiran's M1s (SeiranM1): a coiled straight right. */
    SR_M1_1("sr_m1_1"),
    /** The same straight punch with the left arm. */
    SR_M1_2("sr_m1_2"),
    /** A forward flip, the heel driven down. */
    SR_M1_3("sr_m1_3"),
    /** Spinning hook, a flurry, a last straight right (the finisher). */
    SR_M1_4("sr_m1_4"),
    /** Seiran's ability 1 - the barrage (SrBarrageSystem): gut punch, two punches, a barrage, the kick. */
    SR_S1("sr_s1"),
    /** The barrage with nothing in reach: the gut punch into the air. */
    SR_S1_MISS("sr_s1_miss"),
    SR_S1_HELD("sr_s1_held"),
    SR_S1_HOOKED("sr_s1_hooked"),
    SR_S1_HOOKED_L("sr_s1_hooked_l"),
    SR_S2("sr_s2"),
    SR_S2_MISS("sr_s2_miss"),
    /** 0.57: Seiran's forward dash run into a target: a straight right with the blue blast. */
    SR_DASH_PUNCH("sr_dash_punch"),
    /** The kama put back on the back. */
    MK_SHEATHE("mk_sheathe"),
    /** Right kama: high right -> low left. */
    MK_M1_1("mk_m1_1"),
    /** Left kama: high left -> low right. */
    MK_M1_2("mk_m1_2"),
    /** Right kama: a fast cut straight up. */
    MK_M1_3("mk_m1_3"),
    /** Right kama: flat at head height, left -> right; the finisher. */
    MK_M1_4("mk_m1_4"),
    /** The forward dash: hunched, arms crossed. */
    MK_DASH("mk_dash"),
    /** The end of the forward dash: both kama cut an X. */
    MK_DASH_X("mk_dash_x"),
    /** Malakor's parry: the forearms crossed in front of the face, the right one in front. */
    MK_BLOCK_START("mk_block_start"),
    MK_BLOCK_HOLD("mk_block_hold"),
    MK_BLOCK_IMPACT("mk_block_impact"),
    /** Ability 1 - the eye gouge: the slanted cut down with the left kama. */
    MK_S1_CUT1("mk_s1_cut1"),
    /** Teleported behind it: the flat cut with the right kama. */
    MK_S1_CUT2("mk_s1_cut2"),
    /** On its shoulders: the kama in its eyes, held through the turn. */
    MK_S1_MOUNT("mk_s1_mount"),
    /** Thrown over backward with it, then up again. */
    MK_S1_FALL("mk_s1_fall"),
    /** The victim with him on its shoulders (loop). */
    MK_S1_GOUGED("mk_s1_gouged"),
    /** The victim pulled over backward. */
    MK_S1_TOPPLED("mk_s1_toppled"),
    /** The final of ability 1: behind it, arms crossed out to the left; two flat cuts (head, pelvis); the kama turn once. */
    MK_S1_FINAL("mk_s1_final"),
    MK_S1_KICK("mk_s1_kick"),
    MK_S1_ROLLED("mk_s1_rolled"),
    /** Malakor's ability 2: back arched, wild oblique cuts every way with both kama for 3 s (the storm of cuts). */
    MK_S2_STORM("mk_s2_storm"),
    MK_S3_REAPER("mk_s3_reaper"),
    MK_S3_MISS("mk_s3_miss"),
    MK_S3_FINAL("mk_s3_final"),
    MK_S4_STANCE("mk_s4_stance"),
    MK_S4_COUNTER("mk_s4_counter"),
    MK_S4_COUNTER_FIN("mk_s4_counter_fin"),
    MK_S4_PUSHED("mk_s4_pushed"),
    /** Malakor with one arm left: the 2nd M1 with the right kama (a rising backhand). */
    MK_OA_M1_2("mk_oa_m1_2"),
    /** Malakor with only the left arm: the left kama's own versions of the 2nd, 3rd and 4th M1 (mirrors). */
    MK_OA_M1_2_L("mk_oa_m1_2_l"),
    MK_OA_M1_3_L("mk_oa_m1_3_l"),
    MK_OA_M1_4_L("mk_oa_m1_4_l");

    private static final CombatAction[] VALUES = values();

    public final String animation;

    CombatAction(String animation) {
        this.animation = animation;
    }

    public boolean isAttack() {
        return ordinal() <= M1_4_AIR_KICK.ordinal() || this == DASH_SLASH || this == SR_DASH_PUNCH || isMalakorAttack() || KryosM1.is(this) || SeiranM1.is(this);
    }

    public boolean isTransform() {
        return this == TRANSFORM || this == RETRACT || this == MK_TRANSFORM || this == MK_SHEATHE || this == KR_TRANSFORM || this == KR_SHEATHE
                || this == SR_TRANSFORM || this == SR_SHEATHE;
    }

    /** Malakor's cuts: they poison what they hit. */
    public boolean isMalakorAttack() {
        return this == MK_M1_1 || this == MK_M1_2 || this == MK_M1_3 || this == MK_M1_4 || this == MK_DASH_X;
    }

    /**
     * The version of an action for a character: Malakor has his own transformation, M1s (no aerial set; the 4th is
     * the flat cut, or in the air Blades' flying kick), forward dash and dash cut. Everything else is shared.
     */
    public CombatAction forCharacter(CharacterType c) {
        if (c == CharacterType.SEIRAN) {
            return switch (this) {
                case TRANSFORM -> SR_TRANSFORM;
                case RETRACT -> SR_SHEATHE;
                case M1_1, AIR_M1_1 -> SR_M1_1;
                case M1_2, AIR_M1_2 -> SR_M1_2;
                case M1_3, AIR_M1_3 -> SR_M1_3;
                case M1_4, M1_4_AIR_KICK -> SR_M1_4;
                case DASH_SLASH -> SR_DASH_PUNCH;
                default -> this;
            };
        }
        if (c == CharacterType.KRYOS) {
            return switch (this) {
                case TRANSFORM -> KR_TRANSFORM;
                case RETRACT -> KR_SHEATHE;
                case M1_1, AIR_M1_1 -> KR_M1_1;
                case M1_2, AIR_M1_2 -> KR_M1_2;
                case M1_3, AIR_M1_3 -> KR_M1_3;
                case M1_4, M1_4_AIR_KICK -> KR_M1_4;
                default -> this;
            };
        }
        if (c != CharacterType.MALAKOR) return this;
        return switch (this) {
            case M1_1, AIR_M1_1 -> MK_M1_1;
            case M1_2, AIR_M1_2 -> MK_M1_2;
            case M1_3, AIR_M1_3 -> MK_M1_3;
            case M1_4 -> MK_M1_4;
            case M1_4_AIR_KICK -> M1_4_AIR_KICK;   // the same flying kick as Blades
            case TRANSFORM -> MK_TRANSFORM;
            case RETRACT -> MK_SHEATHE;
            case DASH_FORWARD -> MK_DASH;
            case DASH_SLASH -> MK_DASH_X;
            case BLOCK_START -> MK_BLOCK_START;
            case BLOCK_HOLD -> MK_BLOCK_HOLD;
            case BLOCK_IMPACT -> MK_BLOCK_IMPACT;
            default -> this;
        };
    }

    /** The shared action a character's own version stands for (Malakor's parry -> the parry), or the action itself. */
    public CombatAction base() {
        return switch (this) {
            case MK_BLOCK_START -> BLOCK_START;
            case MK_BLOCK_HOLD -> BLOCK_HOLD;
            case MK_BLOCK_IMPACT -> BLOCK_IMPACT;
            default -> this;
        };
    }

    public boolean isStun() {
        return this == STUN_HEAD_R || this == STUN_HEAD_L || this == STUN_BODY || this == STUN_GUT || this == STUN_DAZED;
    }

    /** The stun animation the target of this attack plays (a normal hit). */
    public CombatAction stunReaction() {
        return stunReaction(0);
    }

    /** The stun animation for the given cut of this attack (the cross slash cuts twice: two different reactions). */
    public CombatAction stunReaction(int window) {
        return switch (this) {
            case M1_1, AIR_M1_1 -> STUN_HEAD_R; // right blade, cutting across from the target's left
            case KR_M1_1 -> STUN_HEAD_L;
            case SR_M1_1 -> STUN_BODY;
            case SR_M1_2 -> STUN_HEAD_L;
            case SR_M1_3 -> STUN_HEAD_R;
            case SR_M1_4 -> window % 2 == 0 ? STUN_HEAD_L : STUN_HEAD_R;
            case KR_M1_2 -> STUN_HEAD_R;
            case KR_M1_3 -> STUN_BODY;
            case M1_2, AIR_M1_2 -> STUN_HEAD_L; // left blade, the other way
            case M1_3 -> window == 0 ? STUN_BODY : STUN_GUT; // the X: first cut rocks the body, the second folds it
            case DASH_SLASH, MK_DASH_X, SR_DASH_PUNCH -> STUN_DAZED;
            case MK_M1_1 -> STUN_HEAD_R;
            case MK_M1_2 -> STUN_HEAD_L;
            case MK_M1_3 -> STUN_GUT;
            default -> STUN_GUT;
        };
    }

    public boolean isDash() {
        return this == DASH_FORWARD || this == DASH_BACK || this == DASH_RIGHT || this == DASH_LEFT || this == MK_DASH;
    }

    public boolean isFinisher() {
        return this == M1_4 || this == M1_4_AIR_KICK || this == MK_M1_4 || this == KR_M1_4 || this == SR_M1_4;
    }

    /** 0..3 position in the combo for attacks, -1 otherwise. */
    public int comboIndex() {
        return switch (this) {
            case M1_1, AIR_M1_1, MK_M1_1, KR_M1_1, SR_M1_1 -> 0;
            case M1_2, AIR_M1_2, MK_M1_2, KR_M1_2, SR_M1_2 -> 1;
            case M1_3, AIR_M1_3, MK_M1_3, KR_M1_3, SR_M1_3 -> 2;
            case M1_4, M1_4_AIR_KICK, MK_M1_4, KR_M1_4, SR_M1_4 -> 3;
            default -> -1;
        };
    }

    /** The one-arm version of a ground M1 (rightArm = the arm left is the right one), or the action itself. */
    public CombatAction oneArm(boolean rightArm) {
        return switch (this) {
            case M1_1 -> rightArm ? OA_M1_1 : OA_M1_1_L;
            case M1_2 -> rightArm ? OA_M1_2 : OA_M1_2_L;
            case M1_3 -> rightArm ? OA_M1_3 : OA_M1_3_L;
            case M1_4 -> rightArm ? OA_M1_4 : OA_M1_4_L;
            // Malakor: whatever the missing kama did, the one left does (the 1st, 3rd and 4th are the right kama's,
            // the 2nd the left's)
            case MK_M1_1 -> rightArm ? MK_M1_1 : MK_M1_2;
            case MK_M1_2 -> rightArm ? MK_OA_M1_2 : MK_OA_M1_2_L;
            case MK_M1_3 -> rightArm ? MK_M1_3 : MK_OA_M1_3_L;
            case MK_M1_4 -> rightArm ? MK_M1_4 : MK_OA_M1_4_L;
            default -> this;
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
