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
    /** Akaza's M1s (AkazaM1, 0.67): the right arm shot out level from a horse stance. */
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
    /** Akaza's ability 1 - the combo of eleven blows (SrBarrageSystem). */
    SR_S1("sr_s1"),
    /** The combo with nothing in reach: its first two blows into the air. */
    SR_S1_MISS("sr_s1_miss"),
    /** Its target, from the first blow to the last. */
    SR_S1_VICTIM("sr_s1_victim"),
    /** 0.142: its key again at the end: the burning fist, the throw, the leap back (SrAfterSystem); its target, till it is up again / dead. */
    SR_S6("sr_s6"),
    SR_S6_VICTIM("sr_s6_victim"),
    SR_S6_DEAD("sr_s6_dead"),
    /** Akaza's ability 2 - the close up, the barrage, the last left (SrRushSystem). */
    SR_S2("sr_s2"),
    SR_S2_MISS("sr_s2_miss"),
    /** Its target, to the moment it lands. */
    SR_S2_VICTIM("sr_s2_victim"),
    /** Akaza's ability 3 - the circle, the fist into the ground (SrCompassSystem); its target, till it is up again / dead. */
    SR_S3("sr_s3"),
    SR_S3_MISS("sr_s3_miss"),
    SR_S3_VICTIM("sr_s3_victim"),
    SR_S3_DEAD("sr_s3_dead"),
    /** Akaza's ability 4 - the twelve blows, the dragons, the uppercut (SrDragonSystem); its target, till it is up again / dead. */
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
    /** 0.72: Akaza's ultimate called up (SrUltimateSystem). */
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
    /** 0.57: Akaza's forward dash run into a target: a straight right with the blue blast. */
    SR_DASH_PUNCH("sr_dash_punch"),
    /** 0.83: Gojo - his parry (shown in place of BLOCK_START / BLOCK_HOLD / BLOCK_IMPACT), his forward dash (in place of
     *  DASH_FORWARD) and the straight right that ends it (when the dash is over or a target is reached). */
    GOJO_BLOCK_START("gojo_block_start"),
    GOJO_BLOCK_HOLD("gojo_block_hold"),
    GOJO_BLOCK_IMPACT("gojo_block_impact"),
    GOJO_DASH("gojo_dash"),
    GOJO_DASH_PUNCH("gojo_dash_punch"),
    /** 0.84: Gojo's transformation: into the low wide stance, half a second in it, back. */
    GOJO_TRANSFORM("gojo_transform"),
    /** 0.84: Gojo's M1s (AkazaM1): right hook, left hook, right uppercut, the turning kick that throws away. */
    GOJO_M1_1("gojo_m1_1"),
    GOJO_M1_2("gojo_m1_2"),
    GOJO_M1_3("gojo_m1_3"),
    GOJO_M1_4("gojo_m1_4"),
    /** Whoever each of them lands on. */
    GOJO_M1_V1("gojo_m1_v1"),
    GOJO_M1_V2("gojo_m1_v2"),
    GOJO_M1_V3("gojo_m1_v3"),
    GOJO_M1_V4("gojo_m1_v4"),
    /** 0.85: Gojo's first ability (GojoComboSystem); nobody in reach; its target, till it is up again / dead. */
    GOJO_S1("gojo_s1"),
    GOJO_S1_MISS("gojo_s1_miss"),
    GOJO_S1_VICTIM("gojo_s1_victim"),
    GOJO_S1_DEAD("gojo_s1_dead"),
    /** 0.87: Gojo's fourth M1 when he is off the ground: once round forwards, the heel brought down; whoever is under it. */
    GOJO_M1_4_AIR("gojo_m1_4_air"),
    GOJO_M1_V5("gojo_m1_v5"),
    /** 0.88: Gojo's second ability (GojoPullSystem); nobody in reach; its target, till it is up again / dead. */
    GOJO_S2("gojo_s2"),
    GOJO_S2_MISS("gojo_s2_miss"),
    GOJO_S2_VICTIM("gojo_s2_victim"),
    GOJO_S2_DEAD("gojo_s2_dead"),
    /** 0.136: its red variant (GojoRedSystem), from the cut on: he, the target. */
    GOJO_S2_RED("gojo_s2_red"),
    GOJO_S2_RED_VICTIM("gojo_s2_red_victim"),
    /** 0.92: Gojo's fourth ability, the counter (GojoCounterSystem): the stance and back; what follows a blow; whoever struck, till it is up again / dead. */
    GOJO_S4("gojo_s4"),
    GOJO_S4_HIT("gojo_s4_hit"),
    GOJO_S4_VICTIM("gojo_s4_victim"),
    GOJO_S4_DEAD("gojo_s4_dead"),
    /** 0.126: Gojo's third ability (GojoShotSystem): the arm goes out and the sphere fills; as long as the key is held; the shot. */
    GOJO_S3_CHARGE("gojo_s3_charge"),
    GOJO_S3_HOLD("gojo_s3_hold"),
    GOJO_S3("gojo_s3"),
    /** 0.163: the one of the ultimate begins so: the hand up before the chin; from there out into the pose of GOJO_S3_HOLD. */
    GOJO_U3_FACE("gojo_u3_face"),
    GOJO_U3_DRAW("gojo_u3_draw"),
    /** 0.188: the second ability of his ultimate, the blue sphere (GojoBlueSystem): till it is off the hand; as long as it lasts; it bursts; whoever it has. */
    GOJO_U2("gojo_u2"),
    GOJO_U2_HOLD("gojo_u2_hold"),
    GOJO_U2_END("gojo_u2_end"),
    GOJO_U2_VICTIM("gojo_u2_victim"),
    /** 0.190: the last ability of his ultimate, the purple sphere (GojoPurpleSystem): till it is whole; as long as he holds it; it leaves; whoever only the legs are left of: they stand, they fall, dead. */
    GOJO_U4("gojo_u4"),
    GOJO_U4_HOLD("gojo_u4_hold"),
    GOJO_U4_END("gojo_u4_end"),
    GOJO_U4_STAND("gojo_u4_stand"),
    GOJO_U4_LEGS("gojo_u4_legs"),
    GOJO_U4_DEAD("gojo_u4_dead"),
    /** 0.131: Gojo's ultimate (GojoHonoredSystem): as the others see it; as he sees himself (put in its place by his own client). */
    GOJO_ULT("gojo_ult"),
    GOJO_ULT_SELF("gojo_ult_self"),
    /** 0.146: the first ability of his ultimate, the domain (GojoVoidSystem): he; whoever is in there, in the film and after it, till it breaks. */
    GOJO_U1("gojo_u1"),
    /** Never played: how he is drawn in the strip (client/fx/GojoVoidFx). */
    GOJO_U1_STRIP("gojo_u1_strip"),
    GOJO_U1_BOWED("gojo_u1_bowed"),
    /** 0.154: it has broken: slowly out of that into however they stand by themselves (BGAnimations.wake). */
    GOJO_U1_WAKE("gojo_u1_wake"),
    /** 0.147: Igris' M1s with the greatsword (AkazaM1): down from the right, level from the left, up from under, down with both hands. */
    IGRIS_M1_1("ig_m1_1"),
    IGRIS_M1_2("ig_m1_2"),
    IGRIS_M1_3("ig_m1_3"),
    IGRIS_M1_4("ig_m1_4"),
    /** Whoever each of them lands on. */
    IGRIS_M1_V1("ig_m1_v1"),
    IGRIS_M1_V2("ig_m1_v2"),
    IGRIS_M1_V3("ig_m1_v3"),
    IGRIS_M1_V4("ig_m1_v4"),
    /** 0.173: Muichiro's M1s with the katana (AkazaM1): out of the scabbard and down across, level from left to right, three cuts, the great turn of the blade. */
    MUICHIRO_M1_1("mu_m1_1"),
    MUICHIRO_M1_2("mu_m1_2"),
    MUICHIRO_M1_3("mu_m1_3"),
    MUICHIRO_M1_4("mu_m1_4"),
    /** Whoever each of them lands on. */
    MUICHIRO_M1_V1("mu_m1_v1"),
    MUICHIRO_M1_V2("mu_m1_v2"),
    MUICHIRO_M1_V3("mu_m1_v3"),
    MUICHIRO_M1_V4("mu_m1_v4"),
    /** 0.174: his forward dash run into a target: a cut straight out of the scabbard; his parry (shown in place of BLOCK_START / BLOCK_HOLD / BLOCK_IMPACT). */
    MUICHIRO_DASH_SLASH("mu_dash_slash"),
    MUICHIRO_BLOCK_START("mu_block_start"),
    MUICHIRO_BLOCK_HOLD("mu_block_hold"),
    MUICHIRO_BLOCK_IMPACT("mu_block_impact"),
    /** 0.175: whoever the cut of his dash lands on: held folded over the blade, then flung back. */
    MUICHIRO_DASH_V("mu_dash_v"),
    /** 0.223: Genos' M1s, thrown by his thrusters (AkazaM1): straight right, straight left, the right loaded, the turning kick; whoever each of them lands on. */
    GENOS_M1_1("ge_m1_1"),
    GENOS_M1_2("ge_m1_2"),
    GENOS_M1_3("ge_m1_3"),
    GENOS_M1_4("ge_m1_4"),
    GENOS_M1_V1("ge_m1_v1"),
    GENOS_M1_V2("ge_m1_v2"),
    GENOS_M1_V3("ge_m1_v3"),
    GENOS_M1_V4("ge_m1_v4"),
    /** 0.224: Genos' first ability (GenosRushSystem; into the air it is the same); its target from the first punch on, dead. */
    GENOS_S1("ge_s1"),
    GENOS_S1_VICTIM("ge_s1_victim"),
    GENOS_S1_DEAD("ge_s1_dead"),
    /** 0.229: what follows the last punch (GenosBlazeSystem): after it, the blast; the one it is done to. */
    GENOS_S1_BLAZE("ge_s1_blaze"),
    GENOS_S1_BLAZED("ge_s1_blazed"),
    /** 0.232: his second's key meanwhile (GenosHurl): the arm after it, round and round with it, away; the one it is done to. */
    GENOS_S1_HURL("ge_s1_hurl"),
    GENOS_S1_HURLED("ge_s1_hurled"),
    /** 0.227: his second (GenosGrabSystem): the three punches; the arm off, after it, down; the one they land on, the one the arm has by the throat. */
    GENOS_S2("ge_s2"),
    GENOS_S2_PULL("ge_s2_pull"),
    GENOS_S2_HIT("ge_s2_hit"),
    GENOS_S2_HELD("ge_s2_held"),
    /** 0.228: his forward dash run into a target: the right, thrown by its thrusters. */
    GENOS_DASH_PUNCH("ge_dash_punch"),
    /** 0.228: his third (GenosShotSystem): the arm out, the hand open, the fire gathers in the palm; as long as the key is held; the shot. */
    GENOS_S3_CHARGE("ge_s3_charge"),
    GENOS_S3_HOLD("ge_s3_hold"),
    GENOS_S3("ge_s3"),
    /** 0.230: his fourth (GenosDropSystem): shot straight up, down with the right leg first. */
    GENOS_S4("ge_s4"),
    /** 0.233: his second pressed in the air (GenosFlySystem): off; about; the blast out of both hands, down; on the ground again. */
    GENOS_FLY_OFF("ge_fly_off"),
    GENOS_FLY("ge_fly"),
    /** 0.246: hanging there, nothing asked of him; as fast as he can. */
    GENOS_FLY_IDLE("ge_fly_idle"),
    GENOS_FLY_DART("ge_fly_dart"),
    GENOS_FLY_BLAST("ge_fly_blast"),
    GENOS_FLY_LAND("ge_fly_land"),
    /** 0.234: his ultimate called up (GenosUltSystem). */
    GENOS_ULT("ge_ult"),
    /** 0.240: the third of his ultimate (GenosCannonSystem): the left arm opens into a cannon, the beam. */
    GENOS_U3("ge_u3"),
    /** 0.242: the fourth of his ultimate (GenosFurnaceSystem): the forearms together, the furnace, the cone of fire. */
    GENOS_U4("ge_u4"),
    /** 0.243: the second of his ultimate (GenosKickSystem): across, the leg in its head, both legs round its neck, up, over backwards, into the ground; nobody there; the one it is done to. */
    GENOS_U2("ge_u2"),
    GENOS_U2_MISS("ge_u2_miss"),
    GENOS_U2_VICTIM("ge_u2_victim"),
    /** 0.244: nobody was there: down on his feet. */
    GENOS_U2_DOWN("ge_u2_down");

    private static final CombatAction[] VALUES = values();

    public final String animation;

    CombatAction(String animation) {
        this.animation = animation;
    }

    public boolean isAttack() {
        return isDashPunch() || AkazaM1.is(this);
    }

    /** The forward dash ended in a blow: Akaza's, Gojo's or (0.174) Muichiro's. */
    public boolean isDashPunch() {
        return this == SR_DASH_PUNCH || this == GOJO_DASH_PUNCH || this == MUICHIRO_DASH_SLASH || this == GENOS_DASH_PUNCH;
    }

    /** 0.174: the blow at the end of that character's forward dash. */
    public static CombatAction dashBlow(CharacterType c) {
        return c == CharacterType.GOJO ? GOJO_DASH_PUNCH : c == CharacterType.MUICHIRO ? MUICHIRO_DASH_SLASH : c == CharacterType.GENOS ? GENOS_DASH_PUNCH : SR_DASH_PUNCH;
    }

    /** 0.83: the clip that shows this action for that character (Gojo has his own parry and forward dash). */
    public CombatAction shownBy(CharacterType c) {
        if (c == CharacterType.MUICHIRO) return switch (this) { // (0.174)
            case BLOCK_START -> MUICHIRO_BLOCK_START;
            case BLOCK_HOLD -> MUICHIRO_BLOCK_HOLD;
            case BLOCK_IMPACT -> MUICHIRO_BLOCK_IMPACT;
            default -> this;
        };
        if (c != CharacterType.GOJO) return this;
        return switch (this) {
            case BLOCK_START -> GOJO_BLOCK_START;
            case BLOCK_HOLD -> GOJO_BLOCK_HOLD;
            case BLOCK_IMPACT -> GOJO_BLOCK_IMPACT;
            case DASH_FORWARD -> GOJO_DASH;
            default -> this;
        };
    }

    /** The first animation of a character, when it is chosen (0.85; it was the transformation). */
    public boolean isTransform() {
        return this == SR_TRANSFORM || this == GOJO_TRANSFORM;
    }

    /** 0.84: one of Gojo's own (his effects are GojoFx's, never Akaza's). */
    public boolean isGojos() {
        return this == GOJO_U4 || this == GOJO_U4_HOLD || this == GOJO_U4_END || this == GOJO_U1 || this == GOJO_U2 || this == GOJO_U2_HOLD || this == GOJO_U2_END || this == GOJO_TRANSFORM || this == GOJO_DASH_PUNCH || this == GOJO_S1 || this == GOJO_S1_MISS || this == GOJO_S2 || this == GOJO_S2_RED || this == GOJO_S2_MISS || this == GOJO_S3 || this == GOJO_S3_CHARGE || this == GOJO_S3_HOLD || this == GOJO_U3_FACE || this == GOJO_U3_DRAW || this == GOJO_S4 || this == GOJO_S4_HIT || isGojoM1();
    }

    public boolean isGojoM1() {
        return this == GOJO_M1_1 || this == GOJO_M1_2 || this == GOJO_M1_3 || this == GOJO_M1_4 || this == GOJO_M1_4_AIR;
    }

    public boolean isIgrisM1() {
        return this == IGRIS_M1_1 || this == IGRIS_M1_2 || this == IGRIS_M1_3 || this == IGRIS_M1_4;
    }

    public boolean isGenosM1() {
        return this == GENOS_M1_1 || this == GENOS_M1_2 || this == GENOS_M1_3 || this == GENOS_M1_4;
    }

    /** 0.224: one of those his thrusters throw (client/fx/GenosFx). */
    public boolean isGenosBlow() {
        return isGenosM1() || this == GENOS_S1 || this == GENOS_S1_BLAZE || this == GENOS_S1_HURL || this == GENOS_S2 || this == GENOS_S2_PULL || this == GENOS_DASH_PUNCH || this == GENOS_S4 || this == GENOS_ULT || this == GENOS_U3 || this == GENOS_U4 || this == GENOS_U2 || this == GENOS_U2_MISS || this == GENOS_U2_DOWN || isGenosShot() || isGenosFlight();
    }

    /** 0.233: one of the clips of his flight. */
    public boolean isGenosFlight() {
        return isGenosAbout() || this == GENOS_FLY_OFF || this == GENOS_FLY_BLAST || this == GENOS_FLY_LAND;
    }

    /** 0.246: about in the air: still, on his way, as fast as he can. */
    public boolean isGenosAbout() {
        return this == GENOS_FLY || this == GENOS_FLY_IDLE || this == GENOS_FLY_DART;
    }

    /** 0.228: one of the clips of his third. */
    public boolean isGenosShot() {
        return this == GENOS_S3_CHARGE || this == GENOS_S3_HOLD || this == GENOS_S3;
    }

    public boolean isMuichiroM1() {
        return this == MUICHIRO_M1_1 || this == MUICHIRO_M1_2 || this == MUICHIRO_M1_3 || this == MUICHIRO_M1_4;
    }

    /** 0.176: his blows, shown when the blade gets there (AkazaM1.LEAD); what they do to a target, played by each client. */
    public boolean isMuichiroBlow() {
        return isMuichiroM1() || this == MUICHIRO_DASH_SLASH;
    }

    /** 0.185: one of Gojo's own clips: he, or whoever his moves land on. */
    public boolean isGojoClip() {
        return name().startsWith("GOJO_");
    }

    /** 0.186: one of those whose head stays as the clip has it, wherever he looks: all but his parry. */
    public boolean keepsHead() {
        return isGojoClip() && this != GOJO_BLOCK_START && this != GOJO_BLOCK_HOLD && this != GOJO_BLOCK_IMPACT;
    }

    public boolean isMuichiroVictim() {
        return this == MUICHIRO_M1_V1 || this == MUICHIRO_M1_V2 || this == MUICHIRO_M1_V3 || this == MUICHIRO_M1_V4 || this == MUICHIRO_DASH_V;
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
            case IGRIS_M1_1, MUICHIRO_M1_1 -> STUN_BODY;
            case MUICHIRO_M1_3 -> window == 0 ? STUN_HEAD_L : window == 1 ? STUN_BODY : STUN_HEAD_R;
            case GOJO_M1_1, GENOS_M1_1 -> STUN_HEAD_R;
            case GOJO_M1_2, IGRIS_M1_2, MUICHIRO_M1_2, GENOS_M1_2 -> STUN_HEAD_L;
            case SR_DASH_PUNCH, GOJO_DASH_PUNCH, GENOS_DASH_PUNCH -> STUN_DAZED;
            case MUICHIRO_DASH_SLASH -> MUICHIRO_DASH_V;
            default -> STUN_GUT;
        };
    }

    public boolean isDash() {
        return this == DASH_FORWARD || this == DASH_BACK || this == DASH_RIGHT || this == DASH_LEFT;
    }

    public boolean isFinisher() {
        return this == SR_M1_4 || this == GOJO_M1_4 || this == GOJO_M1_4_AIR || this == IGRIS_M1_4 || this == MUICHIRO_M1_4 || this == GENOS_M1_4;
    }

    /** 0..3 position in the combo for the M1s, -1 otherwise. */
    public int comboIndex() {
        return switch (this) {
            case SR_M1_1, GOJO_M1_1, IGRIS_M1_1, MUICHIRO_M1_1, GENOS_M1_1 -> 0;
            case SR_M1_2, GOJO_M1_2, IGRIS_M1_2, MUICHIRO_M1_2, GENOS_M1_2 -> 1;
            case SR_M1_3, GOJO_M1_3, IGRIS_M1_3, MUICHIRO_M1_3, GENOS_M1_3 -> 2;
            case SR_M1_4, GOJO_M1_4, GOJO_M1_4_AIR, IGRIS_M1_4, MUICHIRO_M1_4, GENOS_M1_4 -> 3;
            default -> -1;
        };
    }

    public static CombatAction byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : null;
    }

    /** 0.87: the same, off the ground or not: only Gojo's fourth is another one there. */
    public static CombatAction m1(int index, CharacterType c, boolean airborne) {
        CombatAction a = m1(index, c);
        return airborne && a == GOJO_M1_4 ? GOJO_M1_4_AIR : a;
    }

    /** The M1 of that character at this place of the combo (0..3). */
    public static CombatAction m1(int index, CharacterType c) {
        if (c == CharacterType.IGRIS) return switch (index) {
            case 0 -> IGRIS_M1_1;
            case 1 -> IGRIS_M1_2;
            case 2 -> IGRIS_M1_3;
            default -> IGRIS_M1_4;
        };
        if (c == CharacterType.MUICHIRO) return switch (index) {
            case 0 -> MUICHIRO_M1_1;
            case 1 -> MUICHIRO_M1_2;
            case 2 -> MUICHIRO_M1_3;
            default -> MUICHIRO_M1_4;
        };
        if (c == CharacterType.GENOS) return switch (index) {
            case 0 -> GENOS_M1_1;
            case 1 -> GENOS_M1_2;
            case 2 -> GENOS_M1_3;
            default -> GENOS_M1_4;
        };
        if (c == CharacterType.GOJO) return switch (index) {
            case 0 -> GOJO_M1_1;
            case 1 -> GOJO_M1_2;
            case 2 -> GOJO_M1_3;
            default -> GOJO_M1_4;
        };
        return switch (index) {
            case 0 -> SR_M1_1;
            case 1 -> SR_M1_2;
            case 2 -> SR_M1_3;
            default -> SR_M1_4;
        };
    }
}
