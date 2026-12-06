package dev.bgcombat.registry;

import dev.bgcombat.BGCombat;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> REGISTER = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, BGCombat.MOD_ID);

    public static final RegistryObject<SimpleParticleType> IMPACT_SPARK = REGISTER.register("impact_spark", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> IMPACT_PUFF = REGISTER.register("impact_puff", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> DASH_TRAIL = REGISTER.register("dash_trail", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> BLOCK_SPARK = REGISTER.register("block_spark", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SWING_STREAK = REGISTER.register("swing_streak", () -> new SimpleParticleType(false));

    // explosions (the character's power)
    public static final RegistryObject<SimpleParticleType> BLAST_FLASH = REGISTER.register("blast_flash", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BIG_FLASH = REGISTER.register("big_flash", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BLAST_FIRE = REGISTER.register("blast_fire", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BIG_FIRE = REGISTER.register("big_fire", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BLAST_SMOKE = REGISTER.register("blast_smoke", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BLAST_EMBER = REGISTER.register("blast_ember", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BLAST_RING = REGISTER.register("blast_ring", () -> new SimpleParticleType(true));

    public static final RegistryObject<SimpleParticleType> WIND_RING = REGISTER.register("wind_ring", () -> new SimpleParticleType(true));

    /** White-blue energy (the big explosion of Pursuit & Grab). */
    public static final RegistryObject<SimpleParticleType> ENERGY_FLASH = REGISTER.register("energy_flash", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> ENERGY_SPARK = REGISTER.register("energy_spark", () -> new SimpleParticleType(true));

    public static final RegistryObject<SimpleParticleType> DUST_PUFF = REGISTER.register("dust_puff", () -> new SimpleParticleType(true));

    private ModParticles() {}
}
