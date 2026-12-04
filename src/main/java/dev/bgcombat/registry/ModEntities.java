package dev.bgcombat.registry;

import dev.bgcombat.BGCombat;
import dev.bgcombat.entity.VfxEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * GeckoLib VFX entities. They are registered on both sides (entity types must exist in the registry on
 * server and client), but they are only ever spawned locally in the client world by EffectsManager:
 * the server never creates, saves or sends them.
 */
public final class ModEntities {
    public static final EntityType<VfxEntity> SHOCKWAVE = register("shockwave", 16);
    public static final EntityType<VfxEntity> BLOCK_FLASH = register("block_flash", 8);
    public static final EntityType<VfxEntity> DASH_STREAK = register("dash_streak", 8);

    private ModEntities() {}

    private static EntityType<VfxEntity> register(String name, int lifetime) {
        EntityType<VfxEntity> type = EntityType.Builder
                .<VfxEntity>create((t, world) -> new VfxEntity(t, world, lifetime), SpawnGroup.MISC)
                .setDimensions(0.5f, 0.5f)
                .disableSaving()
                .disableSummon()
                .makeFireImmune()
                .maxTrackingRange(4)
                .build(BGCombat.MOD_ID + ":" + name);
        return Registry.register(Registries.ENTITY_TYPE, new Identifier(BGCombat.MOD_ID, name), type);
    }

    public static void init() {
    }
}
