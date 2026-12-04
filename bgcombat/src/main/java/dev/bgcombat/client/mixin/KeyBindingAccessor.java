package dev.bgcombat.client.mixin;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyBinding.class)
public interface KeyBindingAccessor {
    @Accessor("boundKey")
    InputUtil.Key bgcombat$getBoundKey();

    @Accessor("timesPressed")
    int bgcombat$getTimesPressed();

    @Accessor("timesPressed")
    void bgcombat$setTimesPressed(int value);
}
