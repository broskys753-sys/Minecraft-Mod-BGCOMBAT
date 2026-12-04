package dev.bgcombat.registry;

import dev.bgcombat.BGCombat;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

/**
 * The "punch" damage type (data/bgcombat/damage_type/punch.json). It is in the vanilla
 * {@code minecraft:no_knockback} tag, so vanilla does not add its own knockback on top of ours.
 */
public final class ModDamageTypes {
    public static final RegistryKey<DamageType> PUNCH =
            RegistryKey.of(RegistryKeys.DAMAGE_TYPE, new Identifier(BGCombat.MOD_ID, "punch"));

    private ModDamageTypes() {}

    public static DamageSource punch(Entity attacker) {
        return new DamageSource(
                attacker.getWorld().getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(PUNCH),
                attacker);
    }

    public static boolean isPunch(DamageSource source) {
        return source.isOf(PUNCH);
    }
}
