package dev.bgblades.registry;

import dev.bgblades.BGBlades;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** One sound event per combat event (sounds.json maps them to vanilla sounds; swap in your own .ogg later). */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> REGISTER = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, BGBlades.MOD_ID);

    public static final RegistryObject<SoundEvent> SWING_LIGHT = register("swing_light");
    public static final RegistryObject<SoundEvent> SWING_HEAVY = register("swing_heavy");
    public static final RegistryObject<SoundEvent> HIT_1 = register("hit_1");
    public static final RegistryObject<SoundEvent> HIT_2 = register("hit_2");
    public static final RegistryObject<SoundEvent> HIT_3 = register("hit_3");
    public static final RegistryObject<SoundEvent> HIT_FINISHER = register("hit_finisher");
    public static final RegistryObject<SoundEvent> DASH = register("dash");
    public static final RegistryObject<SoundEvent> BLOCK_HIT = register("block_hit");
    public static final RegistryObject<SoundEvent> GUARD_BREAK = register("guard_break");
    public static final RegistryObject<SoundEvent> LAND_HEAVY = register("land_heavy");
    /** 0.123: the Supernova of Akaza, a file given by the user (played by client/fx/SrFilmSound). */
    public static final RegistryObject<SoundEvent> SR_NOVA = register("sr_nova");
    /** 0.124: the same for the film of the two fists. */
    public static final RegistryObject<SoundEvent> SR_RUIN = register("sr_ruin");
    /** 0.131: the voice of the user's video, in Gojo's ultimate. */
    public static final RegistryObject<SoundEvent> GOJO_HONORED = register("gojo_honored");

    /** 0.146: Gojo's domain, all four given by the user: the strip, "Infinite Void", the film (with a passage where it cuts), the music inside. */
    public static final RegistryObject<SoundEvent> GOJO_DOMAIN = register("gojo_domain"), GOJO_VOID = register("gojo_void"), GOJO_VOID_FILM = register("gojo_void_film"), GOJO_VOID_MUSIC = register("gojo_void_music");

    /** 0.216: given by the user: the black lightning Gojo's X ends in now and then (client/fx/BlackFlashFx). */
    public static final RegistryObject<SoundEvent> GOJO_BLACK_FLASH = register("gojo_black_flash");

    /** 0.240: given by the user: the cannon of Genos' ultimate, whole. */
    public static final RegistryObject<SoundEvent> GENOS_CANNON = register("genos_cannon");

    /** 0.242: given by the user: the furnace of Genos' ultimate, whole. */
    public static final RegistryObject<SoundEvent> GENOS_FURNACE = register("genos_furnace");
    /** 0.243: the user's sound for the second of Genos' ultimate. */
    public static final RegistryObject<SoundEvent> GENOS_KICK = register("genos_kick"), GENOS_KICK_OFF = register("genos_kick_off");

    private ModSounds() {}

    private static RegistryObject<SoundEvent> register(String name) {
        return REGISTER.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(BGBlades.MOD_ID, name)));
    }
}
