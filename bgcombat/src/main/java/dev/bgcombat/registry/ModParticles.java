package dev.bgcombat.registry;

import dev.bgcombat.BGCombat;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.DefaultParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModParticles {
    /** Small bright sparks at the point of impact. */
    public static final DefaultParticleType IMPACT_SPARK = register("impact_spark");
    /** Quick expanding white puff on impact. */
    public static final DefaultParticleType IMPACT_PUFF = register("impact_puff");
    /** Wind trail left behind by dashes. */
    public static final DefaultParticleType DASH_TRAIL = register("dash_trail");
    /** Blue-ish shards when an attack is blocked. */
    public static final DefaultParticleType BLOCK_SPARK = register("block_spark");
    /** Small light streaks around the fist during a swing. */
    public static final DefaultParticleType SWING_STREAK = register("swing_streak");

    private ModParticles() {}

    private static DefaultParticleType register(String name) {
        // alwaysSpawn = false: respects the player's particle setting
        return Registry.register(Registries.PARTICLE_TYPE, new Identifier(BGCombat.MOD_ID, name), FabricParticleTypes.simple(false));
    }

    public static void init() {
    }
}
