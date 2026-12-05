package dev.bgcombat.registry;

import dev.bgcombat.BGCombat;
import dev.bgcombat.entity.VfxEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * GeckoLib VFX entity types. Registered on both sides (required for entity types) but only ever spawned
 * locally in the client level by EffectsManager: the server never creates, saves or sends them.
 */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> REGISTER = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, BGCombat.MOD_ID);

    public static final RegistryObject<EntityType<VfxEntity>> SHOCKWAVE = register("shockwave", 16);
    public static final RegistryObject<EntityType<VfxEntity>> BLOCK_FLASH = register("block_flash", 8);
    public static final RegistryObject<EntityType<VfxEntity>> DASH_STREAK = register("dash_streak", 8);

    /** A chunk of ground at the side of the Explosive Punch path (client-only, see RockDebrisEntity). */
    public static final RegistryObject<EntityType<dev.bgcombat.entity.RockDebrisEntity>> ROCK_DEBRIS = REGISTER.register("rock_debris",
            () -> EntityType.Builder.<dev.bgcombat.entity.RockDebrisEntity>of(dev.bgcombat.entity.RockDebrisEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).noSave().noSummon().fireImmune().clientTrackingRange(4)
                    .build(BGCombat.MOD_ID + ":rock_debris"));

    private ModEntities() {}

    private static RegistryObject<EntityType<VfxEntity>> register(String name, int lifetime) {
        return REGISTER.register(name, () -> EntityType.Builder
                .<VfxEntity>of((type, level) -> new VfxEntity(type, level, lifetime), MobCategory.MISC)
                .sized(0.5f, 0.5f)
                .noSave()
                .noSummon()
                .fireImmune()
                .clientTrackingRange(4)
                .build(BGCombat.MOD_ID + ":" + name));
    }
}
