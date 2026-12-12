package dev.bgblades.registry;

import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;

/** The mod's game rules. */
public final class ModGameRules {
    /**
     * /gamerule limbLossPercentage &lt;0..100&gt;: the chance, in percent, that a combat hit cuts a limb (default 4, the
     * mod's own chance).
     */
    public static final GameRules.Key<GameRules.IntegerValue> LIMB_LOSS_PERCENTAGE =
            GameRules.register("limbLossPercentage", GameRules.Category.PLAYER, GameRules.IntegerValue.create(4));

    private ModGameRules() {}

    /** Loads the class (registers the rules) - called from the mod's constructor. */
    public static void init() {}

    /** The chance (0..1) that a hit cuts a limb, from the game rule. */
    public static float limbLossChance(Level level) {
        int pct = level.getGameRules().getInt(LIMB_LOSS_PERCENTAGE);
        return Math.max(0, Math.min(100, pct)) / 100f;
    }
}
