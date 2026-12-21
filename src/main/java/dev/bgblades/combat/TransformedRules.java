package dev.bgblades.combat;

import dev.bgblades.BGBlades;
import dev.bgblades.combat.state.CombatStates;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Any character but Default: nothing is picked up from the ground (0.85) and the items can't be used - no right click with an item, no item used on a block or
 * on an entity (blocks themselves still open: chests, doors). The client hides and locks the hotbar too
 * (TransformedHud).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID)
public final class TransformedRules {
    private TransformedRules() {}

    private static boolean transformed(Player p) {
        return CombatStates.get(p).combatMode;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPickup(EntityItemPickupEvent event) {
        if (transformed(event.getEntity())) event.setCanceled(true);
    }

    /** Arrows and tridents stuck in the ground have no event of their own: one that still shakes can't be taken. */
    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || event.player.level().isClientSide || !transformed(event.player)) return;
        for (AbstractArrow a : event.player.level().getEntitiesOfClass(AbstractArrow.class, event.player.getBoundingBox().inflate(2.5))) a.shakeTime = Math.max(a.shakeTime, 3);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (transformed(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (transformed(event.getEntity())) event.setUseItem(Event.Result.DENY);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (transformed(event.getEntity()) && !event.getItemStack().isEmpty()) event.setCanceled(true);
    }
}
