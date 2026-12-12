package dev.bgblades.registry;

import dev.bgblades.BGBlades;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> REGISTER = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, BGBlades.MOD_ID);

    public static final RegistryObject<SimpleParticleType> IMPACT_SPARK = REGISTER.register("impact_spark", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> IMPACT_PUFF = REGISTER.register("impact_puff", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> DASH_TRAIL = REGISTER.register("dash_trail", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> BLOCK_SPARK = REGISTER.register("block_spark", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SWING_STREAK = REGISTER.register("swing_streak", () -> new SimpleParticleType(false));

    // the blade demon: blood, a crimson flash
    public static final RegistryObject<SimpleParticleType> BLOOD_DROP = REGISTER.register("blood_drop", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> POISON_DROP = REGISTER.register("poison_drop", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> POISON_MIST = REGISTER.register("poison_mist", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> POISON_GLINT = REGISTER.register("poison_glint", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> MK_SMOKE = REGISTER.register("mk_smoke", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> WING_CLOUD = REGISTER.register("wing_cloud", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> DARK_FLASH = REGISTER.register("dark_flash", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> CROW_FEATHER = REGISTER.register("crow_feather", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> VOID_SPARK = REGISTER.register("void_spark", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> MK_DROP = REGISTER.register("mk_drop", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> MK_MIST = REGISTER.register("mk_mist", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> MK_GLINT = REGISTER.register("mk_glint", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BLACK_FLAME = REGISTER.register("black_flame", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> DEMON_AURA = REGISTER.register("demon_aura", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> SHADOW_TRAIL = REGISTER.register("shadow_trail", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BLOOD_MIST = REGISTER.register("blood_mist", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BLADE_FLASH = REGISTER.register("blade_flash", () -> new SimpleParticleType(true));
    /** Dark red sparks off the cuts, black shards scattering from the heavy ones. */
    public static final RegistryObject<SimpleParticleType> EMBER = REGISTER.register("ember", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> DARK_SHARD = REGISTER.register("dark_shard", () -> new SimpleParticleType(true));

    public static final RegistryObject<SimpleParticleType> WIND_RING = REGISTER.register("wind_ring", () -> new SimpleParticleType(true));

    public static final RegistryObject<SimpleParticleType> DUST_PUFF = REGISTER.register("dust_puff", () -> new SimpleParticleType(true));

    private ModParticles() {}
}
