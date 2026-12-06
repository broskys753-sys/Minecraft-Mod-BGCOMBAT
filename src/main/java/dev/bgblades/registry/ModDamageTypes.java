package dev.bgblades.registry;

import dev.bgblades.BGBlades;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

/** "bgblades:punch" (data/bgblades/damage_type/punch.json), in the vanilla no_knockback tag. */
public final class ModDamageTypes {
    public static final ResourceKey<DamageType> PUNCH =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BGBlades.MOD_ID, "punch"));

    private ModDamageTypes() {}

    public static DamageSource punch(Entity attacker) {
        return new DamageSource(attacker.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(PUNCH), attacker);
    }

    public static boolean isPunch(DamageSource source) {
        return source.is(PUNCH);
    }
}
