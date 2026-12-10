package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.CombatHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * PvP: a player stunned, held by an ability (on a blade, by the throat, by the face, on the tendrils), down on the
 * ground, or standing still in one of his own abilities cannot walk, strafe, jump or sneak - his keys do nothing,
 * just as a mob in the same state cannot move. (Before, only the jump was stopped.)
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class InputLock {
    private InputLock() {}

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (event.getEntity() != Minecraft.getInstance().player) return;
        if (!CombatHooks.clientMovementLock.test(event.getEntity())) return;
        Input in = event.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }
}
