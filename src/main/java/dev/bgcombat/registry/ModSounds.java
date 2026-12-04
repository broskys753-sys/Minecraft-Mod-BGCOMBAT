package dev.bgcombat.registry;

import dev.bgcombat.BGCombat;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * One sound event per combat event. sounds.json maps them to vanilla sounds with different pitches for now;
 * replace the entries with your own .ogg files (assets/bgcombat/sounds/...) without touching the code.
 */
public final class ModSounds {
    public static final SoundEvent SWING_LIGHT = register("swing_light");
    public static final SoundEvent SWING_HEAVY = register("swing_heavy");
    public static final SoundEvent HIT_1 = register("hit_1");
    public static final SoundEvent HIT_2 = register("hit_2");
    public static final SoundEvent HIT_3 = register("hit_3");
    public static final SoundEvent HIT_FINISHER = register("hit_finisher");
    public static final SoundEvent DASH = register("dash");
    public static final SoundEvent BLOCK_HIT = register("block_hit");
    public static final SoundEvent GUARD_BREAK = register("guard_break");
    public static final SoundEvent LAND_HEAVY = register("land_heavy");

    private ModSounds() {}

    private static SoundEvent register(String name) {
        Identifier id = new Identifier(BGCombat.MOD_ID, name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
        // class loading registers the fields
    }
}
