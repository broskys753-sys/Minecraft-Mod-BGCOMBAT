package dev.bgcombat.mixin;

import dev.bgcombat.combat.state.CombatHolder;
import dev.bgcombat.combat.state.CombatState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Stunned mobs cannot land melee attacks (so M1 combos actually interrupt them). */
@Mixin(MobEntity.class)
public abstract class MobEntityMixin {
    @Inject(method = "tryAttack", at = @At("HEAD"), cancellable = true)
    private void bgcombat$noAttackWhileStunned(Entity target, CallbackInfoReturnable<Boolean> cir) {
        CombatState s = ((CombatHolder) this).bgcombat$getStateOrNull();
        if (s != null && s.type().isIncapacitated()) {
            cir.setReturnValue(false);
        }
    }
}
