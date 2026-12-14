package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.entity.player.Player;
import yesman.epicfight.api.client.forgeevent.RenderEpicFightPlayerEvent;

/** Client-only listeners on the FORGE event bus. */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START) {
            // START runs before vanilla handles keybinds: our controller consumes the attack/swap presses first
            ClientCombatController.INSTANCE.tick(mc);
        } else if (mc.level != null && !mc.isPaused()) {
            AnimationSystem.tick(mc);
            EffectsManager.tick();
            ClientLimbs.tick(mc);
            ClientImpale.tick(mc);
            ClientTendrils.tick(mc);
            ClientRush.tick(mc);
            ClientSky.tick(mc);
            ClientCounter.tick(mc);
            ClientForest.tick(mc);
            ClientFlurry.tick(mc);
            ClientMkStrike.tick(mc);
            ClientWings.tick(mc);
            ClientLeap.tick(mc);
            ClientSpin.tick(mc);
            ClientMkStorm.tick(mc);
            ClientMkReaper.tick(mc);
            ClientMkCounter.tick(mc);
            ClientSlash.tick(mc);
            dev.bgblades.client.fx.SeveredLimbs.tick(mc);
            dev.bgblades.client.fx.TornHalves.tick(mc);
        }
    }

    /** Camera shake of the explosions. */
    @SubscribeEvent
    public static void onCameraAngles(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        float[] s = EffectsManager.cameraShake((float) event.getPartialTick());
        if (s == null) return;
        event.setPitch(event.getPitch() + s[0]);
        event.setYaw(event.getYaw() + s[1]);
        event.setRoll(event.getRoll() + s[2]);
    }

    /** In combat mode the attack key is M1: no vanilla swing, attack or block breaking. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && ClientCombatController.INSTANCE.isActive()) {
            ClientCombatController.INSTANCE.interceptAttack();
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    /**
     * Epic Fight draws the plain vanilla player model while it is in its VANILLA mode (its client option
     * "enable player vanilla model", on by default) - and our Battlegrounds mode runs exactly in that mode.
     * Force the Epic Fight model and animations for every player that has Battlegrounds mode on.
     */
    @SubscribeEvent
    public static void onRenderEpicFightPlayer(RenderEpicFightPlayerEvent event) {
        Player player = event.getPlayerPatch().getOriginal();
        if (player == null) return;
        Minecraft mc = Minecraft.getInstance();
        boolean battlegrounds = player == mc.player
                ? ClientCombatController.INSTANCE.isCombatModeEnabled()
                : ClientNetworkHandler.remoteCombatMode(player);
        if (battlegrounds) event.setShouldRender(true);
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        ClientCombatController.INSTANCE.reset();
        ClientCombatController.INSTANCE.syncCombatMode();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CombatConfig.restoreLocal();
        ClientNetworkHandler.clear();
        BladeClient.clear();
        AnimationSystem.clear();
        EffectsManager.clear();
        ClientCombatController.INSTANCE.reset();
    }
}
