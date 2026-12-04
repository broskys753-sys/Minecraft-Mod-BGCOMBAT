package dev.bgcombat.client;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.Set;

/**
 * Key bindings, all editable in Options → Controls → "Battlegrounds Combat".
 * <ul>
 *   <li>M1 = the vanilla "Attack" key (left mouse by default): in combat mode it is turned into M1,
 *       so rebinding "Attack" rebinds M1. There is no duplicate binding.</li>
 *   <li>Dash = Q. Vanilla also uses Q for "Drop item": KeyBindingMixin lets both bindings receive the key,
 *       and the dash only works in combat mode (empty hand), where dropping does nothing.</li>
 *   <li>Block = R (unused by vanilla). Toggle combat mode = G (unused by vanilla).</li>
 * </ul>
 */
public final class KeybindManager {
    public static final String CATEGORY = "key.categories.bgcombat";

    public static final KeyBinding DASH = register("key.bgcombat.dash", GLFW.GLFW_KEY_Q);
    public static final KeyBinding BLOCK = register("key.bgcombat.block", GLFW.GLFW_KEY_R);
    public static final KeyBinding TOGGLE_COMBAT = register("key.bgcombat.toggle_combat", GLFW.GLFW_KEY_G);

    /** Our bindings: used by KeyBindingMixin to share a key with a conflicting vanilla binding. */
    public static final Set<KeyBinding> OWN = Set.of(DASH, BLOCK, TOGGLE_COMBAT);

    private KeybindManager() {}

    private static KeyBinding register(String id, int key) {
        return KeyBindingHelper.registerKeyBinding(new KeyBinding(id, InputUtil.Type.KEYSYM, key, CATEGORY));
    }

    public static void init() {
        // class loading registers the bindings
    }
}
