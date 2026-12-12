package dev.bgblades.client;

import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Transformed (any character): no hotbar on the screen (nor the held item's name), and the hotbar can't be touched -
 * no scrolling, no number keys, no swapping to the offhand, no dropping, no pick block - and no item can be used
 * (right click). The inventory (E) opens as usual. The server refuses item use too (CombatSystem).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class TransformedHud {
    private TransformedHud() {}

    private static boolean on() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && ClientCombatController.INSTANCE.isTransformed();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (!on()) return;
        var id = event.getOverlay().id();
        if (id.equals(VanillaGuiOverlay.HOTBAR.id()) || id.equals(VanillaGuiOverlay.ITEM_NAME.id())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (on() && mc.screen == null) event.setCanceled(true);
    }

    /** Right click (use an item) and middle click (pick block) do nothing. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
        if (!on()) return;
        if (event.isUseItem() || event.isPickBlock()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    /** The number keys, the offhand swap and the drop key are swallowed before the game reads them. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        for (var k : mc.options.keyHotbarSlots) while (k.consumeClick()) { }
        while (mc.options.keySwapOffhand.consumeClick()) { }
        while (mc.options.keyDrop.consumeClick()) { }
    }
}
