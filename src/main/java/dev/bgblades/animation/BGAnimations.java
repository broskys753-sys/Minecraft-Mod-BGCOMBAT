package dev.bgblades.animation;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.CombatAction;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationBuilder;
import yesman.epicfight.api.animation.AnimationManager.AnimationRegistryEvent;
import yesman.epicfight.api.animation.types.MovementAnimation;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.gameasset.Armatures;

import java.util.EnumMap;
import java.util.Map;

/**
 * Registers every BGBlades animation with Epic Fight for the BIPED armature.
 * Files: assets/bgblades/animmodels/animations/combat/&lt;name&gt;.json (+ combat/data/&lt;name&gt;.json for the
 * layer, priority and joint masks). They are plain StaticAnimations: purely visual, they never deal damage
 * or change Epic Fight's entity state, because damage and timing belong to our own combat system.
 */
public final class BGAnimations {
    private static final Map<CombatAction, AnimationAccessor<StaticAnimation>> BY_ACTION = new EnumMap<>(CombatAction.class);

    /** Battlegrounds locomotion, installed as Epic Fight living motions while Battlegrounds mode is on. */
    public static AnimationAccessor<StaticAnimation> IDLE;
    /** Walk/run are MovementAnimations: Epic Fight scales their speed with the real movement speed. */
    public static AnimationAccessor<MovementAnimation> WALK;
    public static AnimationAccessor<MovementAnimation> RUN;
    /** Malakor's (transformed): hunched and shivering, kama out in front. */
    public static AnimationAccessor<StaticAnimation> MK_IDLE;
    public static AnimationAccessor<MovementAnimation> MK_WALK;
    public static AnimationAccessor<MovementAnimation> MK_RUN;

    private BGAnimations() {}

    public static void register(AnimationRegistryEvent event) {
        event.newBuilder(BGBlades.MOD_ID, BGAnimations::build);
    }

    private static void build(AnimationBuilder builder) {
        java.util.Map<String, AnimationAccessor<StaticAnimation>> byName = new java.util.HashMap<>();
        for (CombatAction action : CombatAction.values()) {
            if (action.animation == null) continue; // an Epic Fight animation, used by reference
            if (byName.containsKey(action.animation)) { // two actions sharing one clip: registered once
                BY_ACTION.put(action, byName.get(action.animation));
                continue;
            }
            boolean repeat = action == CombatAction.BLOCK_HOLD || action == CombatAction.COMBAT_STANCE || action == CombatAction.DOWNED || action == CombatAction.IMPALED
                    || action == CombatAction.TENDRIL_HOLD || action == CombatAction.TENDRIL_STUNNED
                    || action == CombatAction.RUSH_RUN || action == CombatAction.RUSH_IMPALED || action == CombatAction.RUSH_GRAB
                    || action == CombatAction.COUNTER_STANCE || action == CombatAction.COUNTER_GRAB || action == CombatAction.COUNTER_GRABBED
                    || action == CombatAction.SLASH_READY
                    || action == CombatAction.SKY_SKEWER || action == CombatAction.SKY_SPIN || action == CombatAction.SKY_TUMBLE || action == CombatAction.SKY_WHIRLED
                    || action == CombatAction.FOREST_HOLD || action == CombatAction.SKY_F_STRUNG || action == CombatAction.SKY_F_STRUNG_SLOW
                    || action == CombatAction.MK_BLOCK_HOLD || action == CombatAction.MK_S1_GOUGED
                    || action == CombatAction.WINGS_HOVER || action == CombatAction.WINGS_FLY_FWD || action == CombatAction.WINGS_FLY_BACK
                    || action == CombatAction.WINGS_FLY_LEFT || action == CombatAction.WINGS_FLY_RIGHT || action == CombatAction.WINGS_DIVE;
            float transition = transitionFor(action);
            AnimationAccessor<StaticAnimation> accessor = builder.nextAccessor("combat/" + action.animation,
                    acc -> new StaticAnimation(transition, repeat, acc, Armatures.BIPED));
            BY_ACTION.put(action, accessor);
            byName.put(action.animation, accessor);
        }
        IDLE = builder.nextAccessor("combat/bg_idle", acc -> new StaticAnimation(0.25F, true, acc, Armatures.BIPED));
        WALK = builder.nextAccessor("combat/bg_walk", acc -> new MovementAnimation(0.2F, true, acc, Armatures.BIPED));
        RUN = builder.nextAccessor("combat/bg_run", acc -> new MovementAnimation(0.2F, true, acc, Armatures.BIPED));
        MK_IDLE = builder.nextAccessor("combat/mk_idle", acc -> new StaticAnimation(0.2F, true, acc, Armatures.BIPED));
        MK_WALK = builder.nextAccessor("combat/mk_walk", acc -> new MovementAnimation(0.2F, true, acc, Armatures.BIPED));
        MK_RUN = builder.nextAccessor("combat/mk_run", acc -> new MovementAnimation(0.2F, true, acc, Armatures.BIPED));
    }

    /** Cross-fade time (seconds) from whatever was playing into this animation. */
    private static float transitionFor(CombatAction action) {
        return switch (action) {
            case M1_1, M1_2, M1_3, AIR_M1_1, AIR_M1_2, AIR_M1_3 -> 0.03f;
            case M1_4, M1_4_AIR_KICK -> 0.04f;
            case DASH_FORWARD, DASH_BACK, DASH_LEFT, DASH_RIGHT -> 0.05f;
            case BLOCK_START -> 0.08f;
            case BLOCK_HOLD -> 0.05f;
            case BLOCK_IMPACT, HIT_REACT_1, HIT_REACT_2, KNOCKBACK, GUARD_BREAK -> 0.04f;
            case KNOCKDOWN_GETUP, KNOCKDOWN_FALL -> 0.08f;
            case COMBAT_STANCE -> 0.2f;
            case BLAST_FLYING -> 0.03f;
            case STUN_HEAD_R, STUN_HEAD_L, STUN_BODY, STUN_GUT, STUN_DAZED -> 0.03f;
            case TRANSFORM -> 0.12f;
            case RETRACT -> 0.08f;
            case DASH_SLASH, SR_DASH_PUNCH -> 0.04f;
            case RUSH_STANCE -> 0.08f;
            case RUSH_SHAKE -> 0.03f;
            case RUSH_RUN -> 0.1f;
            case RUSH_IMPALED -> 0.05f;
            case RUSH_SHEATHE, RUSH_GRAB, RUSH_REARM -> 0.06f;
            case RUSH_FDASH, RUSH_UPCUT -> 0.03f;
            case COUNTER_SHEATHE, COUNTER_STANCE, COUNTER_REARM -> 0.06f;
            case COUNTER_GRAB, COUNTER_GRABBED -> 0.02f;
            case COUNTER_BURST, COUNTER_FEND -> 0.03f;
            case SLASH_READY -> 0.08f;
            case SLASH_AFTER, SLASH_AFTER_L -> 0.0f;
            case SLASH_STUNNED, SLASH_DOOMED -> 0.04f;
            case SKY_KICK, SKY_LAND -> 0.06f;
            case SKY_LEAP, SKY_THROW, SKY_SKEWER -> 0.03f;
            case SKY_SPIN, SKY_WHIRLED -> 0.0f;
            case SKY_READY -> 0.05f;
            case SKY_TUMBLE -> 0.02f;
            case FOREST_PLUNGE, FOREST_RIP -> 0.03f;
            case FOREST_HOLD -> 0.1f;
            case FL_SHOOT, FL_PULL, FL_COMBO, FL_FINISH -> 0.03f;
            case SKY_F_PULL, SKY_F_CHARGE, SKY_F_STRUNG -> 0.05f;
            case SKY_F_STOMP -> 0.0f;
            case SKY_F_CHARGE_SLOW, SKY_F_STRUNG_SLOW -> 0.1f;
            case SKY_F_STOMP_SLOW -> 0.05f;
            case MK_TRANSFORM -> 0.1f;
            case MK_SHEATHE -> 0.08f;
            case KR_TRANSFORM -> 0.1f;
            case KR_SHEATHE -> 0.06f;
            case KR_M1_1, KR_M1_2, KR_M1_3, KR_M1_4 -> 0.03f;
            case SR_TRANSFORM -> 0.1f;
            case SR_SHEATHE -> 0.08f;
            case SR_M1_1, SR_M1_2, SR_M1_3, SR_M1_4 -> 0.04f;
            case SR_S1, SR_S1_MISS, SR_S2, SR_S2_MISS -> 0.05f;
            case MK_M1_1, MK_M1_2, MK_M1_3 -> 0.03f;
            case MK_M1_4, MK_DASH_X -> 0.04f;
            case MK_DASH -> 0.05f;
            case MK_BLOCK_START -> 0.08f;
            case MK_BLOCK_HOLD -> 0.05f;
            case MK_BLOCK_IMPACT -> 0.04f;
            case MK_S1_CUT1, MK_S1_CUT2 -> 0.03f;
            case MK_S1_FINAL, MK_S1_KICK -> 0.02f;
            case MK_S1_ROLLED -> 0.03f;
            case MK_S2_STORM -> 0.06f;
            case MK_S3_REAPER -> 0.05f;
            case MK_S3_MISS -> 0.03f;
            case MK_S3_FINAL -> 0.0f;
            case MK_S4_STANCE -> 0.04f;
            case MK_S4_COUNTER, MK_S4_COUNTER_FIN -> 0.02f;
            case MK_S4_PUSHED, SR_S1_HELD -> 0.03f;
            case SR_S1_HOOKED, SR_S1_HOOKED_L -> 0.0f;
            case MK_OA_M1_2, MK_OA_M1_2_L, MK_OA_M1_3_L, MK_OA_M1_4_L -> 0.03f;
            case MK_S1_MOUNT, MK_S1_FALL, MK_S1_TOPPLED -> 0.02f;
            case MK_S1_GOUGED -> 0.05f;
            case WINGS_SPROUT, WINGS_POSE -> 0.08f;
            case LEAP_CROUCH -> 0.06f;
            case LEAP_AIR, LEAP_SLAM -> 0.03f;
            case BLADE_SPIN -> 0.03f;
            case WINGS_LAUNCH, WINGS_DIVE, WINGS_LAND -> 0.04f;
            case WINGS_HOVER, WINGS_FLY_FWD, WINGS_FLY_BACK, WINGS_FLY_LEFT, WINGS_FLY_RIGHT -> 0.25f;
            case OA_M1_1, OA_M1_2, OA_M1_3, OA_M1_1_L, OA_M1_2_L, OA_M1_3_L -> 0.03f;
            case OA_M1_4, OA_M1_4_L -> 0.04f;
            case DOWNED_FALL, DOWNED_FALL_SLOW -> 0.05f;
            case DOWNED -> 0.15f;
            case REGEN, REGEN_DOWNED -> 0.12f;
            case REGEN_GETUP -> 0.08f;
            case IMPALE_STAB -> 0.04f;
            case IMPALE_HOLD, IMPALE_THROW -> 0.05f;
            case IMPALE_FINAL -> 0.04f;
            case IMPALED -> 0.06f;
            case TENDRIL_CAST, TENDRIL_SLAM -> 0.04f;
            case TENDRIL_HOLD, TENDRIL_RETRACT, TENDRIL_STUNNED -> 0.06f;
            case TENDRIL_YANK -> 0.03f;
            case TENDRIL_KICK, TENDRIL_KICKED -> 0.05f;
        };
    }

    public static AnimationAccessor<StaticAnimation> get(CombatAction action) {
        return BY_ACTION.get(action);
    }
}
