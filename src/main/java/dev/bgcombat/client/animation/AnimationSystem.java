package dev.bgcombat.client.animation;

import dev.bgcombat.animation.BGAnimations;
import dev.bgcombat.client.ClientCombatController;
import dev.bgcombat.client.ClientNetworkHandler;
import dev.bgcombat.combat.CombatAction;
import dev.bgcombat.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.client.animation.ClientAnimator;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Plays our animations through Epic Fight's client animator, on every client, for every visible player.
 * <p>
 * Layering (set per animation in combat/data/*.json, read by Epic Fight):
 * <ul>
 *   <li>Locomotion (idle, walk, run, jump, fall, landing): Epic Fight's own living animations, untouched.</li>
 *   <li>Stance: combat_stance, a looping COMPOSITE layer (priority MIDDLE) on the upper body, so the fists stay
 *       up while Epic Fight animates the legs.</li>
 *   <li>Combat (M1, dashes, block) and reactions: COMPOSITE layer, priority HIGHEST. Full body when standing;
 *       while walking or running the M1s use only the upper body and the legs keep walking.</li>
 * </ul>
 * Transitions are Epic Fight cross-fades (times in BGAnimations). Animations are client-side visuals only:
 * the server never plays them, so they never interfere with Epic Fight's own state or damage.
 */
public final class AnimationSystem {
    private static final Map<LivingEntity, CombatAction> CURRENT = new WeakHashMap<>();
    private static final Map<LivingEntity, Integer> AGE = new WeakHashMap<>();
    private static final Map<Player, Boolean> STANCE_ON = new WeakHashMap<>();

    private AnimationSystem() {}

    private static ClientAnimator animator(LivingEntity entity) {
        LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(entity, LivingEntityPatch.class);
        return patch == null ? null : patch.getClientAnimator();
    }

    public static void playAction(LivingEntity entity, CombatAction action) {
        ClientAnimator animator = animator(entity);
        AnimationAccessor<StaticAnimation> anim = BGAnimations.get(action);
        if (animator == null || anim == null) return;
        // stop the previous one-shot so that block_hold etc. never linger under a new action
        CombatAction prev = CURRENT.get(entity);
        if (prev != null && prev != action && prev != CombatAction.COMBAT_STANCE) {
            AnimationAccessor<StaticAnimation> prevAnim = BGAnimations.get(prev);
            if (prevAnim != null && (prev == CombatAction.BLOCK_HOLD)) animator.stopPlaying(prevAnim);
        }
        animator.playAnimation(anim, 0.0F);
        CURRENT.put(entity, action);
        AGE.put(entity, 0);
    }

    public static void stopAction(LivingEntity entity) {
        ClientAnimator animator = animator(entity);
        CombatAction prev = CURRENT.remove(entity);
        if (animator != null && prev != null) {
            AnimationAccessor<StaticAnimation> anim = BGAnimations.get(prev);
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
            tickStance(p, combat && !p.isSwimming() && !p.isFallFlying() && !p.isPassenger() && !p.isSleeping());
            tickBlock(p, blocking);
        }
    }

    private static void tickStance(Player p, boolean wanted) {
        ClientAnimator animator = animator(p);
        AnimationAccessor<StaticAnimation> stance = BGAnimations.get(CombatAction.COMBAT_STANCE);
        if (animator == null || stance == null) return;
        boolean playing = animator.getPlayer(stance).isPresent();
        if (wanted && !playing) {
            animator.playAnimation(stance, 0.0F);
            STANCE_ON.put(p, true);
        } else if (!wanted && Boolean.TRUE.equals(STANCE_ON.get(p))) {
            animator.stopPlaying(stance);
            STANCE_ON.put(p, false);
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
    }

    public static void clear() {
        CURRENT.clear();
        AGE.clear();
        STANCE_ON.clear();
    }
}
