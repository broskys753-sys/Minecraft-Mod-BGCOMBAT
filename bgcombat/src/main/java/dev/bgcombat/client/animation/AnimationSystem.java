package dev.bgcombat.client.animation;

import dev.bgcombat.BGCombat;
import dev.bgcombat.combat.CombatAction;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Drives PlayerAnimator for every visible player (local and remote).
 * <p>
 * Two layers per player:
 * <ul>
 *   <li>BASE (priority 900): combat stance loops — combat_idle / combat_move / combat_jump.
 *       Only bones keyed in the files are overridden, so legs keep the vanilla walk cycle in combat_move.</li>
 *   <li>ACTION (priority 1000): attacks, dashes, block, reactions. Played with a short fade-in and faded
 *       back to the base layer a few ticks before their end, so the pose never snaps.</li>
 * </ul>
 * Animations are loaded by PlayerAnimator from {@code assets/bgcombat/player_animation/*.json}.
 */
public final class AnimationSystem {
    public static final Identifier BASE_LAYER = new Identifier(BGCombat.MOD_ID, "base");
    public static final Identifier ACTION_LAYER = new Identifier(BGCombat.MOD_ID, "action");

    private static final int FADE_OUT_TICKS = 3;

    private static final Map<AbstractClientPlayerEntity, PlayerAnimState> STATES = new WeakHashMap<>();
    private static final Set<String> MISSING_WARNED = new HashSet<>();

    private AnimationSystem() {}

    /** Per-player bookkeeping of what is playing on each layer. */
    static final class PlayerAnimState {
        String baseAnim;
        CombatAction action;
        int actionAge;
        int actionLength;
        boolean actionLoops;
        int airTicks;
    }

    public static void init() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(BASE_LAYER, 900, player -> new ModifierLayer<>());
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(ACTION_LAYER, 1000, player -> new ModifierLayer<>());
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layer(AbstractClientPlayerEntity player, Identifier id) {
        Object data = PlayerAnimationAccess.getPlayerAssociatedData(player).get(id);
        return data instanceof ModifierLayer<?> l ? (ModifierLayer<IAnimation>) l : null;
    }

    private static PlayerAnimState state(AbstractClientPlayerEntity player) {
        return STATES.computeIfAbsent(player, p -> new PlayerAnimState());
    }

    private static KeyframeAnimation load(String name) {
        KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(new Identifier(BGCombat.MOD_ID, name));
        if (anim == null && MISSING_WARNED.add(name)) {
            BGCombat.LOGGER.warn("Missing player animation bgcombat:{} (assets/bgcombat/player_animation/{}.json)", name, name);
        }
        return anim;
    }

    private static KeyframeAnimationPlayer player(KeyframeAnimation anim, boolean firstPersonArms) {
        KeyframeAnimationPlayer p = new KeyframeAnimationPlayer(anim);
        if (firstPersonArms) configureFirstPerson(p);
        return p;
    }

    /**
     * Shows the animated arms in first person (punches, block). UNVERIFIED API: the first-person API of
     * PlayerAnimator 1.0.2 is used as documented by its changelog; if this does not compile against the
     * resolved version, delete the body of this method — everything else keeps working (third person only).
     */
    private static void configureFirstPerson(KeyframeAnimationPlayer p) {
        p.setFirstPersonMode(FirstPersonMode.THIRD_PERSON_MODEL);
        p.setFirstPersonConfiguration(new FirstPersonConfiguration()
                .setShowRightArm(true)
                .setShowLeftArm(true)
                .setShowRightItem(false)
                .setShowLeftItem(false));
    }

    // ================================================================== actions

    /** Plays a one-shot (or looping) action on the ACTION layer. */
    public static void playAction(AbstractClientPlayerEntity player, CombatAction action) {
        playAction(player, action, fadeInFor(action));
    }

    public static void playAction(AbstractClientPlayerEntity player, CombatAction action, int fadeIn) {
        ModifierLayer<IAnimation> layer = layer(player, ACTION_LAYER);
        if (layer == null) return;
        KeyframeAnimation anim = load(action.animation);
        if (anim == null) return;
        boolean fp = action.isAttack() || action == CombatAction.BLOCK_START || action == CombatAction.BLOCK_HOLD
                || action == CombatAction.BLOCK_IMPACT;
        KeyframeAnimationPlayer kp = player(anim, fp);
        if (fadeIn > 0 && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeIn, Ease.INOUTSINE), kp);
        } else if (fadeIn > 0) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeIn, Ease.OUTQUAD), kp);
        } else {
            layer.setAnimation(kp);
        }
        PlayerAnimState st = state(player);
        st.action = action;
        st.actionAge = 0;
        st.actionLength = Math.max(1, anim.endTick);
        st.actionLoops = anim.isInfinite;
    }

    /** Fades the ACTION layer out (back to the base stance). */
    public static void stopAction(AbstractClientPlayerEntity player, int fade) {
        ModifierLayer<IAnimation> layer = layer(player, ACTION_LAYER);
        PlayerAnimState st = state(player);
        st.action = null;
        if (layer == null || layer.getAnimation() == null) return;
        if (fade > 0) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fade, Ease.INOUTSINE), null);
        } else {
            layer.setAnimation(null);
        }
    }

    public static CombatAction currentAction(AbstractClientPlayerEntity player) {
        PlayerAnimState st = STATES.get(player);
        return st == null ? null : st.action;
    }

    private static int fadeInFor(CombatAction action) {
        return switch (action) {
            case M1_1, M1_2, M1_3, AIR_M1_1, AIR_M1_2, AIR_M1_3 -> 1;
            case M1_4, M1_4_UPPERCUT, AIR_M1_4 -> 2;
            case DASH_FORWARD, DASH_BACK, DASH_LEFT, DASH_RIGHT -> 1;
            case BLOCK_START -> 2;
            case BLOCK_HOLD -> 0;
            case BLOCK_IMPACT, HIT_REACT_1, HIT_REACT_2, KNOCKBACK, GUARD_BREAK -> 1;
            case KNOCKDOWN_GETUP -> 2;
        };
    }

    // ================================================================== per tick

    /**
     * Called once per client tick for every player in the world.
     *
     * @param inCombat the player is in combat mode with an empty hand (shows the combat stance)
     * @param blocking the player is guarding (local prediction for the local player, server flag otherwise)
     */
    public static void tickPlayer(AbstractClientPlayerEntity player, boolean inCombat, boolean blocking) {
        PlayerAnimState st = state(player);

        // ---------------------------------------------------------- action layer bookkeeping
        if (st.action != null) {
            st.actionAge++;
            boolean isBlockAnim = st.action == CombatAction.BLOCK_START || st.action == CombatAction.BLOCK_HOLD
                    || st.action == CombatAction.BLOCK_IMPACT;
            if (isBlockAnim && !blocking) {
                stopAction(player, 4);
            } else if (!st.actionLoops && st.actionAge >= st.actionLength - FADE_OUT_TICKS) {
                if (blocking) {
                    playAction(player, CombatAction.BLOCK_HOLD, FADE_OUT_TICKS);
                } else {
                    stopAction(player, FADE_OUT_TICKS);
                }
            }
        } else if (blocking) {
            playAction(player, CombatAction.BLOCK_START);
        }

        // ---------------------------------------------------------- base layer
        boolean canStance = inCombat && !player.isSwimming() && !player.isFallFlying() && !player.hasVehicle()
                && !player.isSleeping() && !player.isSpectator();
        if (player.isOnGround() || player.isTouchingWater() || player.isClimbing()) st.airTicks = 0;
        else st.airTicks++;

        String wanted = null;
        if (canStance) {
            double dx = player.getX() - player.prevX, dz = player.getZ() - player.prevZ;
            boolean moving = dx * dx + dz * dz > 0.0009;
            if (st.airTicks > 2) wanted = "combat_jump";
            else if (moving) wanted = "combat_move";
            else wanted = "combat_idle";
        }
        if (!java.util.Objects.equals(wanted, st.baseAnim)) {
            ModifierLayer<IAnimation> base = layer(player, BASE_LAYER);
            if (base != null) {
                KeyframeAnimation anim = wanted == null ? null : load(wanted);
                IAnimation next = anim == null ? null : player(anim, false);
                base.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.INOUTSINE), next);
            }
            st.baseAnim = wanted;
        }
    }

    public static void tickAll(MinecraftClient client, java.util.function.Predicate<AbstractClientPlayerEntity> inCombat,
                               java.util.function.Predicate<AbstractClientPlayerEntity> blocking) {
        if (client.world == null) return;
        for (AbstractClientPlayerEntity p : client.world.getPlayers()) {
            tickPlayer(p, inCombat.test(p), blocking.test(p));
        }
    }

    public static void clear() {
        STATES.clear();
    }
}
