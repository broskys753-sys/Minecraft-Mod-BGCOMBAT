package dev.bgcombat.client.mixin;

import dev.bgcombat.client.ClientCombatController;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In combat mode the vanilla attack (and block mining) is replaced by the M1 system:
 * the attack key press is handed to ClientCombatController instead of vanilla's doAttack.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void bgcombat$replaceAttack(CallbackInfoReturnable<Boolean> cir) {
        if (ClientCombatController.INSTANCE.interceptAttack()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void bgcombat$noMiningInCombat(boolean breaking, CallbackInfo ci) {
        if (ClientCombatController.INSTANCE.isActive()) {
            ci.cancel();
        }
    }
}
