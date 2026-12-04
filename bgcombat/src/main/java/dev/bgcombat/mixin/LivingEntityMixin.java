package dev.bgcombat.mixin;

import dev.bgcombat.CombatHooks;
import dev.bgcombat.combat.CombatSystem;
import dev.bgcombat.combat.state.CombatHolder;
import dev.bgcombat.combat.state.CombatState;
import net.minecraft.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Attaches a lazily created {@link CombatState} to every LivingEntity, ticks it on the server and
 * prevents jumping while stunned.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements CombatHolder {
    @Unique
    private CombatState bgcombat$state;

    @Override
    public @Nullable CombatState bgcombat$getStateOrNull() {
        return bgcombat$state;
    }

    @Override
    public CombatState bgcombat$getState() {
        if (bgcombat$state == null) bgcombat$state = new CombatState();
        return bgcombat$state;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void bgcombat$tick(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (bgcombat$state != null && !self.getWorld().isClient) {
            CombatSystem.tickEntity(self, bgcombat$state);
        }
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void bgcombat$preventStunnedJump(CallbackInfo ci) {
        if (CombatHooks.isMovementLocked((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
