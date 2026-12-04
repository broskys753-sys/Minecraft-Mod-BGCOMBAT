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

    private ModParticles() {}
}
