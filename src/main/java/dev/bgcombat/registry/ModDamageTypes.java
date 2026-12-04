package dev.bgcombat.registry;

import dev.bgcombat.BGCombat;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

/** "bgcombat:punch" (data/bgcombat/damage_type/punch.json), in the vanilla no_knockback tag. */
public final class ModDamageTypes {
    public static final ResourceKey<DamageType> PUNCH =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BGCombat.MOD_ID, "punch"));

    private ModDamageTypes() {}

    public static DamageSource punch(Entity attacker) {
        return new DamageSource(attacker.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(PUNCH), attacker);
    }

    public static boolean isPunch(DamageSource source) {
        return source.is(PUNCH);
    }
}
