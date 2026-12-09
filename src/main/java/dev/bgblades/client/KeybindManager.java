package dev.bgblades.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Key bindings (Options → Controls → "Battlegrounds Blades").
 * M1 = the vanilla Attack key. Dash = Q (shared with "Drop item": Forge delivers a key to every binding
 * on it, and the dash only works with an empty hand). Block = F (shared with "Swap item with offhand",
 * which is suppressed while transformed). Transformation = V. Epic Fight already uses R and G.
 */
public final class KeybindManager {
    public static final String CATEGORY = "key.categories.bgblades";

    public static final KeyMapping DASH = new KeyMapping("key.bgblades.dash", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, CATEGORY);
    public static final KeyMapping BLOCK = new KeyMapping("key.bgblades.block", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, CATEGORY);
    /** The transformation: the blade demon on / off (V). */
    public static final KeyMapping TRANSFORM = new KeyMapping("key.bgblades.transform", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);

    /** Ability 1 - Impale (Z). */
    public static final KeyMapping ABILITY_1 = new KeyMapping("key.bgblades.ability_1", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    /** Ability 3 - impale rush (C). */
    public static final KeyMapping ABILITY_3 = new KeyMapping("key.bgblades.ability_3", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY);
    /** Ability 4 - counter attack (G). */
    public static final KeyMapping ABILITY_4 = new KeyMapping("key.bgblades.ability_4", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    /** Next character (K), only while not transformed. */
    public static final KeyMapping CHARACTER = new KeyMapping("key.bgblades.character", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);
    /** Ability 2 - Tendrils (X). */
    public static final KeyMapping ABILITY_2 = new KeyMapping("key.bgblades.ability_2", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    /** Regeneration: the cut limbs grow back (H; not while transformed). */
    public static final KeyMapping REGEN = new KeyMapping("key.bgblades.regen", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    private KeybindManager() {}
}
