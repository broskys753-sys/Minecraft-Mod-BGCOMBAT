package dev.bgcombat.client.mixin;

import dev.bgcombat.client.KeybindManager;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * Vanilla delivers a key to only ONE binding (the last one put in KEY_TO_BINDINGS). Our dash shares Q with
 * "Drop item", so without this one of the two would silently stop working. When one of the two bindings
 * involved is ours, the press/release is forwarded to every binding on that key.
 */
@Mixin(KeyBinding.class)
public abstract class KeyBindingMixin {
    @Shadow
    @Final
    private static Map<String, KeyBinding> KEYS_BY_ID;
    @Shadow
    @Final
    private static Map<InputUtil.Key, KeyBinding> KEY_TO_BINDINGS;

    @Inject(method = "onKeyPressed", at = @At("TAIL"))
    private static void bgcombat$sharePress(InputUtil.Key key, CallbackInfo ci) {
        KeyBinding primary = KEY_TO_BINDINGS.get(key);
        for (KeyBinding other : KEYS_BY_ID.values()) {
            if (other != primary && involvesOurs(primary, other) && ((KeyBindingAccessor) other).bgcombat$getBoundKey().equals(key)) {
                KeyBindingAccessor acc = (KeyBindingAccessor) other;
                acc.bgcombat$setTimesPressed(acc.bgcombat$getTimesPressed() + 1);
            }
        }
    }

    @Inject(method = "setKeyPressed", at = @At("TAIL"))
    private static void bgcombat$shareState(InputUtil.Key key, boolean pressed, CallbackInfo ci) {
        KeyBinding primary = KEY_TO_BINDINGS.get(key);
        for (KeyBinding other : KEYS_BY_ID.values()) {
            if (other != primary && involvesOurs(primary, other) && ((KeyBindingAccessor) other).bgcombat$getBoundKey().equals(key)) {
                other.setPressed(pressed);
            }
        }
    }

    private static boolean involvesOurs(KeyBinding a, KeyBinding b) {
        // Set.of(...).contains(null) throws: guard the "no primary binding" case
        return (a != null && KeybindManager.OWN.contains(a)) || (b != null && KeybindManager.OWN.contains(b));
    }
}
