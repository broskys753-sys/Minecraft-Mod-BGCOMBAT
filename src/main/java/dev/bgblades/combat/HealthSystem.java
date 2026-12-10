package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.config.CombatConfig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Player health for PvP (server side):
 * <ul>
 *   <li>No hunger: the food bar is held where it neither heals (vanilla needs 18+) nor starves (0) and sprinting is
 *   allowed (above 6); saturation and exhaustion stay at 0. Food can still be eaten for its effects.</li>
 *   <li>Our own regeneration instead: once a player has not been attacked nor hurt for healthRegenDelayTicks (3 s),
 *   health comes back at healthRegenPercent of the maximum a second (2 %), smoothly, a little every tick. Any
 *   attack on him (even blocked) or any damage starts the wait again.</li>
 * </ul>
 * The client shows health as a bar with a percentage ({@code HealthHud}) instead of the hearts and the food.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class HealthSystem {
    /** Where the food bar is held: no vanilla healing (18+), no starving (0), sprinting allowed (7+). */
    private static final int FOOD_HELD = 17;
    private static final Map<Player, Long> LAST_ATTACKED = new WeakHashMap<>();

    private HealthSystem() {}

    private static void attacked(Player p) {
        LAST_ATTACKED.put(p, p.level().getGameTime());
    }

    /** Game ticks since this player was last attacked or hurt (large if never). */
    public static long sinceAttacked(Player p) {
        Long at = LAST_ATTACKED.get(p);
        return at == null ? Long.MAX_VALUE / 2 : p.level().getGameTime() - at;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onAttacked(LivingAttackEvent event) {
        if (event.getEntity() instanceof Player p && !p.level().isClientSide && event.getSource().getEntity() != null) attacked(p);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        if (event.getEntity() instanceof Player p && !p.level().isClientSide && event.getAmount() > 0f) attacked(p);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player p = event.player;
        if (p.level().isClientSide) return;
        CombatConfig cfg = CombatConfig.get();
        if (cfg.hungerDisabled) {
            FoodData food = p.getFoodData();
            food.setFoodLevel(FOOD_HELD);
            food.setSaturation(0f);
            food.setExhaustion(0f);
        }
        if (event.phase != TickEvent.Phase.END || !cfg.healthRegenEnabled) return;
        if (!p.isAlive() || p.getHealth() >= p.getMaxHealth()) return;
        if (sinceAttacked(p) < cfg.healthRegenDelayTicks) return;
        p.heal(p.getMaxHealth() * (float) cfg.healthRegenPercent / 100f / 20f);
    }
}
