package dev.bgblades.client.animation;

import dev.bgblades.animation.BGAnimations;
import dev.bgblades.client.ClientCombatController;
import dev.bgblades.client.ClientNetworkHandler;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.LivingMotion;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.client.animation.ClientAnimator;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Plays our animations through Epic Fight's client animator, on every client, for every visible player.
 * <p>
 * Layering (set per animation in combat/data/*.json, read by Epic Fight):
 * <ul>
 *   <li>Jump, fall, landing: Epic Fight's own living animations.</li>
 *   <li>Battlegrounds locomotion: bg_idle / bg_walk / bg_run installed as Epic Fight living motions while the
 *       mode is on (see tickLocomotion).</li>
 *   <li>Combat (M1, dashes, block) and reactions: COMPOSITE layer, priority HIGHEST. Full body when standing;
 *       while walking or running the M1s use only the upper body and the legs keep walking.</li>
 * </ul>
 * Transitions are Epic Fight cross-fades (times in BGAnimations). Animations are client-side visuals only:
 * the server never plays them, so they never interfere with Epic Fight's own state or damage.
 */
public final class AnimationSystem {
    private static final Map<LivingEntity, CombatAction> CURRENT = new WeakHashMap<>();
    private static final Map<LivingEntity, Integer> AGE = new WeakHashMap<>();
    /** Epic Fight living animations a player had before Battlegrounds locomotion was installed. */
    private static final Map<Player, Map<LivingMotion, AssetAccessor<? extends StaticAnimation>>> SAVED_LOCOMOTION = new WeakHashMap<>();

    private AnimationSystem() {}

    private static ClientAnimator animator(LivingEntity entity) {
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(entity, LivingEntityPatch.class);
        return patch == null ? null : patch.getClientAnimator();
    }

    /**
     * Which animation shows an action. The M1 combo (right punch, left punch, double punch, kick, flying kick),
     * aerial hits, dashes and block are Battlegrounds' own Epic Fight animations (combat/*.json). Epic Fight's
     * own animations are used by reference (they live in the Epic Fight jar, nothing is copied): its knockdown,
     * and its hit / knockback / landing / guard-break reactions when useEpicFightReactions is on.
     */
    public static AssetAccessor<? extends StaticAnimation> resolve(CombatAction action) {
        CombatConfig cfg = CombatConfig.get();
        if (action == CombatAction.KNOCKDOWN_FALL) return Animations.BIPED_KNOCKDOWN;
        if (cfg.useEpicFightReactions) {
            switch (action) {
                case HIT_REACT_1, HIT_REACT_2 -> { return Animations.BIPED_HIT_SHORT; }
                case KNOCKBACK -> { return Animations.BIPED_HIT_LONG; }
                case KNOCKDOWN_GETUP -> { return Animations.BIPED_LANDING; }
                case GUARD_BREAK -> { return Animations.BIPED_COMMON_NEUTRALIZED; }
                default -> { }
            }
        }
        return BGAnimations.get(action);
    }

    /** The action this entity is showing (ours), or null. */
    public static CombatAction current(LivingEntity entity) {
        return CURRENT.get(entity);
    }

    public static int age(LivingEntity entity) {
        return AGE.getOrDefault(entity, 0);
    }

    /** 0.83: the clip of this action for whoever plays it (Gojo has his own parry and dash). */
    private static AssetAccessor<? extends StaticAnimation> resolve(LivingEntity entity, CombatAction action) {
        // 0.131: in the film of his ultimate he sees himself otherwise than the others do
        if (action == CombatAction.GOJO_ULT && entity == Minecraft.getInstance().player && CombatConfig.get().cinematicCamera) return resolve(CombatAction.GOJO_ULT_SELF);
        return resolve(action.shownBy(dev.bgblades.client.ClientCharacters.of(entity)));
    }

    public static void playAction(LivingEntity entity, CombatAction action) {
        ClientAnimator animator = animator(entity);
        AssetAccessor<? extends StaticAnimation> anim = resolve(entity, action);
        if (animator == null || anim == null) return;
        // stop the previous one-shot so that block_hold etc. never linger under a new action
        CombatAction prev = CURRENT.get(entity);
        if (prev != null && prev != action && prev != CombatAction.COMBAT_STANCE) {
            AssetAccessor<? extends StaticAnimation> prevAnim = resolve(entity, prev);
            if (prevAnim != null && (prev == CombatAction.BLOCK_HOLD)) animator.stopPlaying(prevAnim);
        }
        if (action == CombatAction.GOJO_U3_FACE || action == CombatAction.GOJO_U3_DRAW || action == CombatAction.GOJO_U2 || action == CombatAction.GOJO_U2_END || action == CombatAction.GOJO_U4_END) BGAnimations.leave(entity, animator.getPose(Minecraft.getInstance().getFrameTime())); // (0.168)
        // (0.244: nobody there: the same move goes on, it does not begin again; every pose flows out of the one he has)
        int from = action == CombatAction.GENOS_U2_MISS ? dev.bgblades.combat.GenosKickSystem.GO : 0;
        if (action == CombatAction.GENOS_U2_MISS || action == CombatAction.GENOS_U2_DOWN || action.isGenosAbout()) BGAnimations.leave(entity, animator.getPose(Minecraft.getInstance().getFrameTime()));
        if (action == CombatAction.GENOS_U2) BGAnimations.forget(entity);
        animator.playAnimation(anim, -from / 20f); // (less than 0 = where it begins)
        if (action.isGojos()) dev.bgblades.client.fx.GojoFx.onAction(entity, action); // 0.84: his own effects
        else if (action.isMuichiroM1() || action == CombatAction.MUICHIRO_DASH_SLASH) dev.bgblades.client.fx.MuichiroFx.onAction(entity, action); // 0.173
        else if (action.isGenosBlow()) dev.bgblades.client.fx.GenosFx.onAction(entity, action); // 0.223
        else if (action.isIgrisM1()) dev.bgblades.client.fx.IgrisFx.onAction(entity, action); // 0.147
        else if (dev.bgblades.combat.AkazaM1.is(action) || action == CombatAction.SR_TRANSFORM || action == CombatAction.SR_S1 || action == CombatAction.SR_S1_MISS || action == CombatAction.SR_DASH_PUNCH || action == CombatAction.SR_S2 || action == CombatAction.SR_S2_MISS || action == CombatAction.SR_S3 || action == CombatAction.SR_S3_MISS || action == CombatAction.SR_S4 || action == CombatAction.SR_S4_MISS) dev.bgblades.client.fx.AkazaFx.onAction(entity, action);
        CURRENT.put(entity, action);
        AGE.put(entity, from);
    }

    /** 0.176: whoever Muichiro strikes: the clip, on this client only; at its tick "touch" the blade is there. */
    public static void playReaction(LivingEntity mob, CombatAction reaction, float touch) {
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(mob, LivingEntityPatch.class);
        var anim = BGAnimations.get(reaction);
        if (patch == null || anim == null || patch.getClientAnimator() == null || !(patch.getArmature() instanceof yesman.epicfight.model.armature.HumanoidArmature)) return;
        BGAnimations.struck(mob, patch.getClientAnimator().getPose(1), touch);
        if (mob instanceof Player) playAction(mob, reaction);
        else patch.getClientAnimator().playAnimation(anim, 0.0F);
    }

    /** 0.244: as it is from this tick of its clip on. */
    public static void playFrom(LivingEntity entity, CombatAction action, int tick) {
        ClientAnimator animator = animator(entity);
        AssetAccessor<? extends StaticAnimation> anim = resolve(entity, action);
        if (animator == null || anim == null) return;
        BGAnimations.leave(entity, animator.getPose(Minecraft.getInstance().getFrameTime()));
        animator.playAnimation(anim, -tick / 20f); // (less than 0 = where it begins)
        CURRENT.put(entity, action);
        AGE.put(entity, tick);
    }

    public static void stopAction(LivingEntity entity) {
        ClientAnimator animator = animator(entity);
        CombatAction prev = CURRENT.remove(entity);
        if (animator != null && prev != null) {
            AssetAccessor<? extends StaticAnimation> anim = resolve(entity, prev);
            if (anim != null) animator.stopPlaying(anim);
        }
    }

    /** Per client tick: stance on/off and the block hold loop for every player in view. */
    public static void tick(Minecraft mc) {
        if (mc.level == null) return;
        for (Player p : mc.level.players()) {
            boolean local = p == mc.player;
            boolean combat = local ? ClientCombatController.INSTANCE.isActive()
                    : ClientNetworkHandler.remoteCombatMode(p) && (!CombatConfig.get().requireEmptyHand || p.getMainHandItem().isEmpty());
            boolean blocking = local ? ClientCombatController.INSTANCE.isBlockingVisual() : ClientNetworkHandler.remoteBlocking(p);
            // (0.145: Igris always moves in his own way, whatever the setting: Epic Fight's knows nothing of his greatsword)
            boolean igris = dev.bgblades.client.ClientCharacters.of(p) == dev.bgblades.combat.CharacterType.IGRIS;
            tickLocomotion(p, (igris || !CombatConfig.get().useEpicFightLocomotion) && combat && !p.isSwimming() && !p.isFallFlying() && !p.isPassenger() && !p.isSleeping());
            tickBlock(p, blocking);
        }
    }

    /**
     * Battlegrounds locomotion: while the mode is on, our idle / walk / run replace Epic Fight's living motions
     * (jump, fall and landing stay Epic Fight's). Epic Fight cross-fades between them by itself and scales
     * walk/run with the movement speed. When the mode is off the previous living motions are restored.
     * Checked every tick because Epic Fight re-sends living motions when the held item changes.
     */
    private static boolean ours(AssetAccessor<? extends StaticAnimation> a) {
        return a == BGAnimations.IDLE || a == BGAnimations.WALK || a == BGAnimations.RUN || a == BGAnimations.IGRIS_IDLE || a == BGAnimations.IGRIS_WALK || a == BGAnimations.IGRIS_RUN;
    }

    private static void tickLocomotion(Player p, boolean wanted) {
        ClientAnimator animator = animator(p);
        if (animator == null || BGAnimations.IDLE == null) return;
        if (wanted) {
            boolean igris = dev.bgblades.client.ClientCharacters.of(p) == dev.bgblades.combat.CharacterType.IGRIS; // (0.145: with a greatsword in his hand)
            AssetAccessor<? extends StaticAnimation> idle = igris ? BGAnimations.IGRIS_IDLE : BGAnimations.IDLE;
            AssetAccessor<? extends StaticAnimation> walk = igris ? BGAnimations.IGRIS_WALK : BGAnimations.WALK;
            AssetAccessor<? extends StaticAnimation> run = igris ? BGAnimations.IGRIS_RUN : BGAnimations.RUN;
            if (animator.getLivingMotion(LivingMotions.IDLE) != idle
                    || animator.getLivingMotion(LivingMotions.WALK) != walk
                    || animator.getLivingMotion(LivingMotions.RUN) != run) {
                if (!SAVED_LOCOMOTION.containsKey(p)) {
                    Map<LivingMotion, AssetAccessor<? extends StaticAnimation>> saved = new HashMap<>();
                    for (LivingMotion m : new LivingMotion[]{LivingMotions.IDLE, LivingMotions.WALK, LivingMotions.RUN}) {
                        AssetAccessor<? extends StaticAnimation> a = animator.getLivingMotion(m);
                        if (a != null && !ours(a)) saved.put(m, a);
                    }
                    SAVED_LOCOMOTION.put(p, saved);
                }
                animator.addLivingAnimation(LivingMotions.IDLE, idle);
                animator.addLivingAnimation(LivingMotions.WALK, walk);
                animator.addLivingAnimation(LivingMotions.RUN, run);
            }
        } else {
            Map<LivingMotion, AssetAccessor<? extends StaticAnimation>> saved = SAVED_LOCOMOTION.remove(p);
            if (saved != null) {
                if (saved.isEmpty()) {
                    animator.resetLivingAnimations();
                } else {
                    saved.forEach(animator::addLivingAnimation);
                }
            }
        }
    }

    private static void tickBlock(Player p, boolean blocking) {
        CombatAction cur = CURRENT.get(p);
        int age = AGE.getOrDefault(p, 0) + 1;
        AGE.put(p, age);
        boolean blockAnim = cur == CombatAction.BLOCK_START || cur == CombatAction.BLOCK_HOLD || cur == CombatAction.BLOCK_IMPACT;
        if (blocking) {
            if (!blockAnim) {
                playAction(p, CombatAction.BLOCK_START);
            } else if ((cur == CombatAction.BLOCK_START && age >= 4) || (cur == CombatAction.BLOCK_IMPACT && age >= 7)) {
                playAction(p, CombatAction.BLOCK_HOLD);
            }
        } else if (blockAnim) {
            stopAction(p);
        }
        dev.bgblades.client.fx.GuardFx.tick(p, blocking);
    }

    public static void clear() {
        CURRENT.clear();
        AGE.clear();
        SAVED_LOCOMOTION.clear();
    }
}
