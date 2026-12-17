package dev.bgblades.client;

import dev.bgblades.BGBlades;
import dev.bgblades.CombatHooks;
import dev.bgblades.client.fx.BlastRingParticle;
import dev.bgblades.client.fx.CombatParticle;
import dev.bgblades.client.hud.CombatHud;
import dev.bgblades.client.render.VfxEntityRenderer;
import dev.bgblades.registry.ModEntities;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client-only registrations on the MOD event bus. */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        CombatHooks.clientMovementLock = e -> (e == Minecraft.getInstance().player
                && ClientCombatController.INSTANCE.isMovementLocked()) || ClientLimbs.isDowned(e)
                || ClientImpale.isBusy(e) || ClientImpale.isHeld(e) || ClientTendrils.isBusy(e) || ClientTendrils.isHeld(e)
                || ClientRush.isHeld(e) || ClientRush.isLocked(e) || ClientCounter.isHeld(e) || ClientCounter.isBusy(e) || ClientSlash.isStill(e) || ClientSlash.isDoomed(e) || ClientForest.isBusy(e) || ClientForest.isHeld(e) || ClientFlurry.isBusy(e) || ClientFlurry.isHeld(e)
                || ClientSky.isHeld(e) || ClientMkStrike.isBusy(e) || ClientMkStrike.isHeld(e) || ClientWings.isLocked(e) || ClientLeap.isBusy(e) || ClientSpin.isBusy(e) || ClientMkStorm.isBusy(e) || ClientMkReaper.isBusy(e) || ClientMkCounter.isLocked(e)
                || dev.bgblades.client.fx.SeiranFx.isBusy(e) || dev.bgblades.client.fx.SeiranFx.isHeld(e);
        ClientLimbs.init();
        CombatHooks.clientBattlegroundsMode = p -> p == Minecraft.getInstance().player
                ? ClientCombatController.INSTANCE.isCombatModeEnabled()
                : ClientNetworkHandler.remoteCombatMode(p);
        AutoTest.initIfEnabled();
    }

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent event) {
        event.register(KeybindManager.DASH);
        event.register(KeybindManager.BLOCK);
        event.register(KeybindManager.ABILITY_1);
        event.register(KeybindManager.ABILITY_2);
        event.register(KeybindManager.CHARACTER);
        event.register(KeybindManager.ABILITY_3);
        event.register(KeybindManager.ABILITY_4);
        event.register(KeybindManager.TRANSFORM);
    }

    @SubscribeEvent
    public static void onParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.IMPACT_SPARK.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.IMPACT_SPARK));
        event.registerSpriteSet(ModParticles.IMPACT_PUFF.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.IMPACT_PUFF));
        event.registerSpriteSet(ModParticles.DASH_TRAIL.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.DASH_TRAIL));
        event.registerSpriteSet(ModParticles.BLOCK_SPARK.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLOCK_SPARK));
        event.registerSpriteSet(ModParticles.SWING_STREAK.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.SWING_STREAK));
        event.registerSpriteSet(ModParticles.WIND_RING.get(), BlastRingParticle.Provider::new);
        event.registerSpriteSet(ModParticles.BLOOD_DROP.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLOOD_DROP));
        event.registerSpriteSet(ModParticles.POISON_DROP.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.POISON_DROP));
        event.registerSpriteSet(ModParticles.POISON_MIST.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.POISON_MIST));
        event.registerSpriteSet(ModParticles.POISON_GLINT.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.POISON_GLINT));
        event.registerSpriteSet(ModParticles.MK_SMOKE.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.MK_SMOKE));
        event.registerSpriteSet(ModParticles.WING_CLOUD.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.WING_CLOUD));
        event.registerSpriteSet(ModParticles.DARK_FLASH.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.DARK_FLASH));
        event.registerSpriteSet(ModParticles.CROW_FEATHER.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.CROW_FEATHER));
        event.registerSpriteSet(ModParticles.VOID_SPARK.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.VOID_SPARK));
        event.registerSpriteSet(ModParticles.MK_DROP.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.MK_DROP));
        event.registerSpriteSet(ModParticles.MK_MIST.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.MK_MIST));
        event.registerSpriteSet(ModParticles.MK_GLINT.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.MK_GLINT));
        event.registerSpriteSet(ModParticles.BLACK_FLAME.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLACK_FLAME));
        event.registerSpriteSet(ModParticles.DEMON_AURA.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.DEMON_AURA));
        event.registerSpriteSet(ModParticles.SHADOW_TRAIL.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.SHADOW_TRAIL));
        event.registerSpriteSet(ModParticles.BLOOD_MIST.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLOOD_MIST));
        event.registerSpriteSet(ModParticles.BLADE_FLASH.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLADE_FLASH));
        event.registerSpriteSet(ModParticles.EMBER.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.EMBER));
        event.registerSpriteSet(ModParticles.DARK_SHARD.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.DARK_SHARD));
        event.registerSpriteSet(ModParticles.DUST_PUFF.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.DUST));
    }

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SHOCKWAVE.get(), VfxEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.BLOCK_FLASH.get(), VfxEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.DASH_STREAK.get(), VfxEntityRenderer::new);
    }

    @SubscribeEvent
    public static void onOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "combat_hud", CombatHud::render);
        event.registerAbove(VanillaGuiOverlay.VIGNETTE.id(), "blood_screen", dev.bgblades.client.fx.BloodScreen::render);
    }
}
