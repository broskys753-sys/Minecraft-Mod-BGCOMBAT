package dev.bgblades.animation;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.CombatAction;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationBuilder;
import yesman.epicfight.api.animation.AnimationManager.AnimationRegistryEvent;
import yesman.epicfight.api.animation.types.MovementAnimation;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.gameasset.Armatures;

import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.animation.property.AnimationProperty.StaticAnimationProperty;
import yesman.epicfight.api.animation.types.DynamicAnimation;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.model.armature.HumanoidArmature;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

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

    /** 0.145: Igris' own: he carries a greatsword. */
    public static AnimationAccessor<StaticAnimation> IGRIS_IDLE;
    public static AnimationAccessor<MovementAnimation> IGRIS_WALK;
    public static AnimationAccessor<MovementAnimation> IGRIS_RUN;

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
            boolean repeat = action == CombatAction.BLOCK_HOLD || action == CombatAction.GOJO_BLOCK_HOLD || action == CombatAction.GOJO_S3_HOLD || action == CombatAction.GENOS_S3_HOLD || action.isGenosAbout() || action == CombatAction.GOJO_U1_BOWED || action == CombatAction.GOJO_U2_HOLD || action == CombatAction.GOJO_U2_VICTIM || action == CombatAction.GOJO_U4_HOLD || action == CombatAction.GOJO_U4_STAND || action == CombatAction.COMBAT_STANCE || action == CombatAction.DOWNED;
            float transition = transitionFor(action);
            AnimationAccessor<StaticAnimation> accessor = builder.nextAccessor("combat/" + action.animation,
                    acc -> {
                        StaticAnimation a = new StaticAnimation(transition, repeat, acc, Armatures.BIPED);
                        // 0.76: he throws where he looks: the chest and the arms lean with his eyes, the head stays on the target
                        if (action == CombatAction.SR_S5 || action == CombatAction.SR_S5_AIR || action == CombatAction.SR_U4 || action == CombatAction.SR_U4_AIR) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, BGAnimations::aim);
                        if (action == CombatAction.GOJO_S3_CHARGE || action == CombatAction.GOJO_S3_HOLD || action == CombatAction.GOJO_S3) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, BGAnimations::aimSideOn);
                        // 0.228: Genos' third: the open hand where he looks, from the moment the arm is out
                        if (action.isGenosShot()) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) ->
                                aimSideOn(pose, patch, partial, action == CombatAction.GENOS_S3_CHARGE ? soft((time * 20f - 2) / 5) : action == CombatAction.GENOS_S3 ? 1 - soft((time * 20f - 8) / 9) : 1, 60));
                        // 0.246: jumped into it: his legs hang below him (those of his flight)
                        if (action.isGenosShot()) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            if (patch.isLogicalClient()) hang(pose, patch.getOriginal(), partial);
                        });
                        // 0.240: the cannon: the left arm where he looks, from the moment it is out till it comes down
                        if (action == CombatAction.GENOS_U3) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) ->
                                aimSideOn(pose, patch, partial, soft((time * 20f - dev.bgblades.combat.GenosCannonSystem.TURN) / 4) * (1 - soft((time * 20f - 98) / 8)), 0)); // (0.241: never below the horizon)
                        // 0.233: his flight: leaning into the turns; then both hands where he looks
                        if (action.isGenosAbout() || action == CombatAction.GENOS_FLY_OFF) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            if (patch.isLogicalClient()) {
                                if (action == CombatAction.GENOS_FLY_IDLE) lean(pose, patch, dev.bgblades.client.fx.GenosFlyFx.lean(patch.getOriginal(), partial)); // (0.246: backwards, sideways)
                                bank(pose, patch, dev.bgblades.client.fx.GenosFlyFx.bank(patch.getOriginal(), partial));
                                // 0.246: from still to flying to as fast as he can and back: never at once (the clip goes round: its own time will not do)
                                if (action.isGenosAbout()) flow(pose, patch, dev.bgblades.client.animation.AnimationSystem.age(patch.getOriginal()) + partial, action == CombatAction.GENOS_FLY_DART ? 7 : 9);
                            }
                        });
                        if (action == CombatAction.GENOS_FLY_BLAST) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) ->
                                aimSideOn(pose, patch, partial, soft((time * 20f - 3) / 5) * (1 - soft((time * 20f - 9.8f) / 2)), 90));
                        // 0.163: the film before the one of the ultimate: straight to the camera; then more and more where he looks
                        if (action == CombatAction.GOJO_U3_FACE) {
                            a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> flow(pose, patch, time * 20f, 10));
                        }
                        if (action == CombatAction.GOJO_U3_DRAW) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            float k = Mth.clamp(time * 20f / (dev.bgblades.combat.GojoShotSystem.AIM - dev.bgblades.combat.GojoShotSystem.DRAW - 1), 0f, 1f);
                            aimSideOn(pose, patch, partial, k * k * (3 - 2 * k));
                            flow(pose, patch, time * 20f, 12);
                        });
                        // 0.188: the blue sphere: the hand goes where he looks as soon as it is out; torn back as the sphere bursts
                        if (action == CombatAction.GOJO_U2) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            aimSideOn(pose, patch, partial, soft((time * 20f - 31) / 10), 20);
                            flow(pose, patch, time * 20f, 6);
                        });
                        if (action == CombatAction.GOJO_U2_HOLD) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> aimSideOn(pose, patch, partial, 1, 20));
                        if (action == CombatAction.GOJO_U2_END) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            aimSideOn(pose, patch, partial, 1 - soft((time * 20f - 2) / 9), 20);
                            flow(pose, patch, time * 20f, 4);
                        });
                        // 0.190: the purple sphere: his arm goes where he looks as soon as it is out
                        if (action == CombatAction.GOJO_U4) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) ->
                                aimSideOn(pose, patch, partial, (float) dev.bgblades.combat.GojoPurpleSystem.nearing(time * 20f), 20));
                        if (action == CombatAction.GOJO_U4_HOLD) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> aimSideOn(pose, patch, partial, 1, 20));
                        if (action == CombatAction.GOJO_U4_END) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            aimSideOn(pose, patch, partial, 1 - soft((time * 20f - 6) / 9), 20);
                            flow(pose, patch, time * 20f, 2.5f);
                        });
                        // 0.154, 0.185 for all of Gojo's but the parry (0.186): the head as the clip has it, wherever they were looking when it began (Epic Fight adds the way
                        // they look to it). In his third it still goes with the aim: the chest that carries it does (aimSideOn).
                        if (action.keepsHead() || action == CombatAction.GENOS_ULT || action == CombatAction.GENOS_U4 || action == CombatAction.GENOS_U2 || action == CombatAction.GENOS_U2_MISS || action == CombatAction.GENOS_U2_DOWN || action == CombatAction.GENOS_U2_VICTIM) a.addProperty(StaticAnimationProperty.FIXED_HEAD_ROTATION, true);
                        // 0.244
                        if (action == CombatAction.GENOS_U2 || action == CombatAction.GENOS_U2_MISS) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            float t = time * 20f - dev.bgblades.combat.GenosKickSystem.GO;
                            if (t >= -0.01f) flow(pose, patch, t, 3);
                        });
                        if (action == CombatAction.GENOS_U2_DOWN) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> flow(pose, patch, time * 20f, 6));
                        if (action == CombatAction.GOJO_U1_WAKE) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, BGAnimations::wake);
                        // 0.176: struck at the very moment the blade touches, not at the beginning of a tick
                        if (action.isMuichiroVictim()) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            Float at = patch.isLogicalClient() ? TOUCHED.get(patch.getOriginal()) : null;
                            if (at != null) flow(pose, patch, Math.max(0, time * 20f - at + 0.15f), 0.5f);
                        });
                        // 0.151: in the strip across the screen he moves in his own way
                        if (action == CombatAction.GOJO_U1) a.addProperty(StaticAnimationProperty.POSE_MODIFIER, (self, pose, patch, time, partial) -> {
                            if (patch.isLogicalClient()) dev.bgblades.client.fx.GojoVoidFx.stripPose(pose);
                        });
                        // 0.136: from the pull on Gojo's second goes faster for everybody but him
                        if (action == CombatAction.GOJO_S2 || action == CombatAction.GOJO_S2_VICTIM || action == CombatAction.GOJO_S2_RED || action == CombatAction.GOJO_S2_RED_VICTIM) {
                            boolean red = action == CombatAction.GOJO_S2_RED || action == CombatAction.GOJO_S2_RED_VICTIM;
                            a.addProperty(StaticAnimationProperty.PLAY_SPEED_MODIFIER, (self, patch, speed, before, now) ->
                                    patch.isLogicalClient() ? speed * dev.bgblades.client.fx.GojoPullFx.clipPace(patch.getOriginal(), red, now * 20f) : speed);
                        }
                        return a;
                    });
            BY_ACTION.put(action, accessor);
            byName.put(action.animation, accessor);
        }
        IDLE = builder.nextAccessor("combat/bg_idle", acc -> new StaticAnimation(0.25F, true, acc, Armatures.BIPED));
        WALK = builder.nextAccessor("combat/bg_walk", acc -> new MovementAnimation(0.2F, true, acc, Armatures.BIPED));
        RUN = builder.nextAccessor("combat/bg_run", acc -> new MovementAnimation(0.2F, true, acc, Armatures.BIPED));
        IGRIS_IDLE = builder.nextAccessor("combat/igris_idle", acc -> new StaticAnimation(0.35F, true, acc, Armatures.BIPED)); // (a long way for the sword: not at one bound)
        IGRIS_WALK = builder.nextAccessor("combat/igris_walk", acc -> new MovementAnimation(0.3F, true, acc, Armatures.BIPED));
        IGRIS_RUN = builder.nextAccessor("combat/igris_run", acc -> new MovementAnimation(0.25F, true, acc, Armatures.BIPED));
    }

    /** 0.154: from the clip's pose little by little into the one below it (their own idle, the head following the eyes again): at its end there is nothing left to jump. */
    private static void wake(DynamicAnimation self, Pose pose, LivingEntityPatch<?> patch, float time, float partial) {
        if (!patch.isLogicalClient() || patch.getClientAnimator() == null) return;
        float w = dev.bgblades.combat.GojoVoidSystem.woken(time * 20 + 2);
        Pose below = patch.getClientAnimator().getComposedLayerPoseBelow(yesman.epicfight.api.client.animation.Layer.Priority.HIGHEST, partial);
        for (String joint : new java.util.ArrayList<>(pose.getJointTransformData().keySet()))
            if (below.hasTransform(joint)) pose.putJointData(joint, yesman.epicfight.api.animation.JointTransform.interpolate(pose.get(joint), below.get(joint), w));
    }

    /** 0.168: how somebody was drawn as one of the clips of Gojo's film began. */
    private static final Map<net.minecraft.world.entity.Entity, Pose> LEFT = new java.util.WeakHashMap<>();

    /** 0.176: at which tick of its clip the blade gets to whoever Muichiro strikes. */
    private static final Map<net.minecraft.world.entity.Entity, Float> TOUCHED = new java.util.WeakHashMap<>();

    /** Client: until that tick of the clip that begins now it stays in the pose it is in. */
    public static void struck(net.minecraft.world.entity.LivingEntity e, Pose now, float at) {
        leave(e, now);
        TOUCHED.put(e, at);
    }

    public static void forget(net.minecraft.world.entity.LivingEntity e) {
        LEFT.remove(e);
    }

    /** Client: he goes over from this pose into the clip that begins now (flow). */
    public static void leave(net.minecraft.world.entity.LivingEntity e, Pose now) {
        Pose copy = new Pose();
        now.getJointTransformData().forEach((joint, j) -> copy.putJointData(joint, j.copy()));
        LEFT.put(e, copy);
    }

    /** Out of the pose he had into the clip's, within 'over' ticks, setting off and coming to rest softly (Epic Fight's own cross-fade goes evenly and jumps at its end). */
    private static void flow(Pose pose, LivingEntityPatch<?> patch, float tick, float over) {
        Pose from = patch.isLogicalClient() ? LEFT.get(patch.getOriginal()) : null;
        if (from == null || tick >= over) return;
        float k = Mth.clamp(tick / over, 0f, 1f), w = k * k * (3 - 2 * k);
        for (String joint : new java.util.ArrayList<>(pose.getJointTransformData().keySet()))
            if (from.hasTransform(joint)) pose.putJointData(joint, yesman.epicfight.api.animation.JointTransform.interpolate(from.get(joint), pose.get(joint), w));
    }

    private static void aim(DynamicAnimation self, Pose pose, LivingEntityPatch<?> patch, float time, float partial) {
        if (!(patch.getArmature() instanceof HumanoidArmature am) || !pose.hasTransform("Chest")) return;
        float pitch = Mth.clamp(patch.getOriginal().getViewXRot(partial), -70f, 70f) * 0.85f;
        // turned about the line across his way, whichever way the chest itself is turned just then (he stands side on)
        Quaternionf w = OpenMatrix4f.exportToMojangMatrix(am.getBoundTransformFor(pose, am.chest)).getNormalizedRotation(new Quaternionf());
        Quaternionf turn = new Quaternionf(w).conjugate().mul(new Quaternionf().rotationX(-pitch * Mth.DEG_TO_RAD)).mul(w);
        pose.get("Chest").rotation().mul(turn);
    }

    /** 0.126, Gojo's third: the same for one who stands side on. (The rotation read from the armature is the inverse of the chest's: near enough
     *  for Akaza, who faces his way, but upside down for a chest turned by 80 degrees.) */
    private static void aimSideOn(DynamicAnimation self, Pose pose, LivingEntityPatch<?> patch, float time, float partial) {
        aimSideOn(pose, patch, partial, 1f);
    }

    /** 0.233: the whole of him tilted about the way he goes (degrees). */
    private static void bank(Pose pose, LivingEntityPatch<?> patch, float by) {
        if (Math.abs(by) < 0.1f || !(patch.getArmature() instanceof HumanoidArmature am) || !pose.hasTransform("Root")) return;
        Quaternionf w = OpenMatrix4f.exportToMojangMatrix(am.getBoundTransformFor(pose, am.rootJoint)).getNormalizedRotation(new Quaternionf());
        pose.get("Root").rotation().mul(new Quaternionf(w).mul(new Quaternionf().rotationZ(by * Mth.DEG_TO_RAD)).mul(new Quaternionf(w).conjugate()));
    }

    /** 0.246: the whole of him laid forward (back: less than 0). */
    private static void lean(Pose pose, LivingEntityPatch<?> patch, float by) {
        if (Math.abs(by) < 0.1f || !(patch.getArmature() instanceof HumanoidArmature am) || !pose.hasTransform("Root")) return;
        Quaternionf w = OpenMatrix4f.exportToMojangMatrix(am.getBoundTransformFor(pose, am.rootJoint)).getNormalizedRotation(new Quaternionf());
        pose.get("Root").rotation().mul(new Quaternionf(w).mul(new Quaternionf().rotationX(-by * Mth.DEG_TO_RAD)).mul(new Quaternionf(w).conjugate()));
    }

    private static final String[] LEGS = {"Thigh_R", "Leg_R", "Knee_R", "Thigh_L", "Leg_L", "Knee_L"};

    /** 0.246: Genos' third done in the air: the legs as he has them when he hangs there. */
    private static void hang(Pose pose, net.minecraft.world.entity.LivingEntity e, float partial) {
        float k = dev.bgblades.client.fx.GenosShotFx.aloft(e, partial);
        if (k <= 0.001f) return;
        Pose air = get(CombatAction.GENOS_FLY_IDLE).get().getRawPose((e.tickCount + partial) / 20f % 2.8f);
        for (String joint : LEGS)
            if (pose.hasTransform(joint) && air.hasTransform(joint)) pose.putJointData(joint, yesman.epicfight.api.animation.JointTransform.interpolate(pose.get(joint), air.get(joint), k));
    }

    private static float soft(float u) {
        u = Mth.clamp(u, 0f, 1f);
        return u * u * (3 - 2 * u);
    }

    private static void aimSideOn(Pose pose, LivingEntityPatch<?> patch, float partial, float k) {
        aimSideOn(pose, patch, partial, k, 70);
    }

    /** low = no further down than that (degrees). */
    private static void aimSideOn(Pose pose, LivingEntityPatch<?> patch, float partial, float k, float low) {
        if (!(patch.getArmature() instanceof HumanoidArmature am) || !pose.hasTransform("Chest")) return;
        float pitch = Mth.clamp(patch.getOriginal().getViewXRot(partial), -70f, low) * 0.85f * k;
        Quaternionf w = OpenMatrix4f.exportToMojangMatrix(am.getBoundTransformFor(pose, am.chest)).getNormalizedRotation(new Quaternionf());
        pose.get("Chest").rotation().mul(new Quaternionf(w).mul(new Quaternionf().rotationX(-pitch * Mth.DEG_TO_RAD)).mul(new Quaternionf(w).conjugate()));
    }

    /** Cross-fade time (seconds) from whatever was playing into this animation. */
    private static float transitionFor(CombatAction action) {
        return switch (action) {
            case DASH_FORWARD, DASH_BACK, DASH_LEFT, DASH_RIGHT -> 0.05f;
            case BLOCK_START -> 0.08f;
            case BLOCK_HOLD -> 0.05f;
            case BLOCK_IMPACT, HIT_REACT_1, HIT_REACT_2, KNOCKBACK, GUARD_BREAK -> 0.04f;
            case KNOCKDOWN_GETUP, KNOCKDOWN_FALL -> 0.08f;
            case COMBAT_STANCE -> 0.2f;
            case BLAST_FLYING -> 0.03f;
            case STUN_HEAD_R, STUN_HEAD_L, STUN_BODY, STUN_GUT, STUN_DAZED -> 0.03f;
            case SR_DASH_PUNCH, GOJO_DASH_PUNCH, MUICHIRO_DASH_SLASH, GENOS_DASH_PUNCH -> 0.04f;
            case GOJO_DASH -> 0.05f;
            case GOJO_TRANSFORM -> 0.1f;
            case GOJO_U3_FACE, GOJO_U2, GOJO_U2_HOLD, GOJO_U2_END -> 0.05f; // (0.168: how the hand comes up: flow)
            case GOJO_M1_1, GOJO_M1_2, GOJO_M1_3, GOJO_M1_4, GOJO_M1_4_AIR -> 0.05f;
            case GOJO_M1_V1, GOJO_M1_V2, GOJO_M1_V3, GOJO_M1_V4, GOJO_M1_V5 -> 0.03f;
            case GOJO_S1, GOJO_S1_MISS, GOJO_S1_VICTIM, GOJO_S2, GOJO_S2_MISS, GOJO_S2_VICTIM, GOJO_S3_CHARGE, GOJO_S3_HOLD, GOJO_S3, GOJO_U3_DRAW, GOJO_S4, GOJO_ULT, GOJO_ULT_SELF, GOJO_U1 -> 0.05f;
            case IGRIS_M1_1, IGRIS_M1_2, IGRIS_M1_3, IGRIS_M1_4, MUICHIRO_M1_1, MUICHIRO_M1_2, MUICHIRO_M1_3, MUICHIRO_M1_4, GENOS_M1_1, GENOS_M1_2, GENOS_M1_3, GENOS_M1_4, GENOS_S1, GENOS_S2, GENOS_S3_CHARGE, GENOS_S3_HOLD, GENOS_S3, GENOS_S4, GENOS_FLY_OFF, GENOS_FLY, GENOS_FLY_IDLE, GENOS_FLY_DART, GENOS_U3, GENOS_U4, GENOS_U2 -> 0.05f;
            case GENOS_U2_MISS, GENOS_U2_DOWN -> 0.04f;
            case GENOS_ULT -> 0.10f;
            case GENOS_FLY_BLAST, GENOS_FLY_LAND -> 0.10f; // (0.233: out of wherever he is just then)
            case IGRIS_M1_V1, IGRIS_M1_V2, IGRIS_M1_V3, IGRIS_M1_V4, GENOS_M1_V1, GENOS_M1_V2, GENOS_M1_V3, GENOS_M1_V4, GENOS_S1_VICTIM, GENOS_U2_VICTIM, GENOS_S2_HIT, GENOS_S2_HELD -> 0.03f;
            case GENOS_S1_BLAZED -> 0.02f;
            case GENOS_S1_HURL, GENOS_S1_HURLED -> 0.05f; // (0.232: out of whatever they were doing; both alike: the hand has to stay at the throat)
            case MUICHIRO_M1_V1, MUICHIRO_M1_V2, MUICHIRO_M1_V3, MUICHIRO_M1_V4, MUICHIRO_DASH_V -> 0.01f; // (0.176: at once, as the blade touches)
            case GOJO_U1_BOWED, GOJO_U1_STRIP -> 0.0f; // (behind a black or a white picture)
            case GOJO_U1_WAKE -> 0.1f;
            case GOJO_U2_VICTIM -> 0.15f;
            case GOJO_U4, GOJO_U4_STAND, GOJO_U4_DEAD -> 0.01f; // (0.190: at once)
            case GOJO_U4_HOLD, GOJO_U4_END, GOJO_U4_LEGS -> 0.05f;
            case GOJO_S2_RED, GOJO_S2_RED_VICTIM -> 0.01f; // (another picture begins; with 0 the first one has no bodies)
            case GENOS_S2_PULL, GENOS_S1_BLAZE -> 0.01f; // (it goes on from the punch)
            case GENOS_S1_DEAD, GOJO_S1_DEAD, GOJO_S2_DEAD, GOJO_S4_DEAD, GOJO_S4_HIT, GOJO_S4_VICTIM -> 0.0f; // (0.92: the film begins in the dark)
            case GOJO_BLOCK_START -> 0.08f;
            case MUICHIRO_BLOCK_START, MUICHIRO_BLOCK_HOLD -> 0.05f;
            case MUICHIRO_BLOCK_IMPACT -> 0.04f;
            case GOJO_BLOCK_HOLD -> 0.05f;
            case GOJO_BLOCK_IMPACT -> 0.04f;
            case SR_TRANSFORM -> 0.1f;
            case SR_M1_1, SR_M1_2, SR_M1_3, SR_M1_4 -> 0.04f;
            case SR_S1, SR_S6, SR_S1_MISS, SR_S2, SR_S2_MISS, SR_S3, SR_S3_MISS, SR_S4, SR_S4_MISS, SR_S5, SR_S5_AIR, SR_U4, SR_U4_AIR, SR_ULT, SR_U1, SR_U1_MISS, SR_U2, SR_U3, SR_U3_MISS, SR_U5, SR_U5_MISS -> 0.05f;
            case SR_S1_VICTIM, SR_S6_VICTIM, SR_S2_VICTIM, SR_S3_VICTIM, SR_S4_VICTIM, SR_U1_VICTIM, SR_U2_VICTIM, SR_U3_VICTIM, SR_U5_VICTIM -> 0.05f;
            case SR_S6_DEAD, SR_S3_DEAD, SR_S4_DEAD, SR_U1_DEAD, SR_U2_DEAD, SR_U3_DEAD, SR_U5_DEAD -> 0.0f;
            case SR_S5_LAND, SR_S5_V1, SR_S5_V2, SR_M1_V1, SR_M1_V2, SR_M1_V3, SR_M1_V4, SR_M1_V5 -> 0.03f;
            case DOWNED_FALL -> 0.05f;
            case DOWNED -> 0.15f;
            case REGEN, REGEN_DOWNED -> 0.12f;
            case REGEN_GETUP -> 0.08f;
        };
    }

    /**
     * 0.73: every clip read now, one after the other. Left to itself Epic Fight reads a clip the first time it is played, the
     * game and the integrated server each on its own thread; its matrix to quaternion conversion works in one shared matrix,
     * so two of them reading at once left some keys of the clip with a wrong rotation (the body askew for an instant).
     */
    public static synchronized void preload() {
        for (AnimationAccessor<StaticAnimation> a : BY_ACTION.values()) {
            try {
                a.get().getAnimationClip();
            } catch (Throwable ex) {
                dev.bgblades.BGBlades.LOGGER.warn("[bgblades] clip not read: {}", ex.toString());
            }
        }
    }

    public static AnimationAccessor<StaticAnimation> get(CombatAction action) {
        return BY_ACTION.get(action);
    }
}
