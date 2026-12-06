package dev.bgcombat.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Key bindings (Options → Controls → "Battlegrounds Combat").
 * M1 = the vanilla Attack key. Dash = Q (shared with "Drop item": Forge delivers a key to every binding
 * on it, and the dash only works with an empty hand). Block = F (shared with "Swap item with offhand",
 * which is suppressed while combat mode is active). Toggle = H. Epic Fight already uses R and G.
 */
public final class KeybindManager {
    public static final String CATEGORY = "key.categories.bgcombat";

    public static final KeyMapping DASH = new KeyMapping("key.bgcombat.dash", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, CATEGORY);
    public static final KeyMapping BLOCK = new KeyMapping("key.bgcombat.block", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, CATEGORY);
    /** Ability 1: Explosive Punch (Z: free in vanilla and in Epic Fight). */
    public static final KeyMapping ABILITY_1 = new KeyMapping("key.bgcombat.ability_1", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    public static final KeyMapping ABILITY_2 = new KeyMapping("key.bgcombat.ability_2", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);
    /** Ability 3: Explosive Slam. */
    public static final KeyMapping ABILITY_3 = new KeyMapping("key.bgcombat.ability_3", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY);
    public static final KeyMapping TOGGLE_COMBAT = new KeyMapping("key.bgcombat.toggle_combat", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    private KeybindManager() {}
}
