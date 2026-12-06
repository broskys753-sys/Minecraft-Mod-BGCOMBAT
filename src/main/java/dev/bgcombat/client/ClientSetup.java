package dev.bgcombat.client;

import dev.bgcombat.BGCombat;
import dev.bgcombat.CombatHooks;
import dev.bgcombat.client.fx.BlastRingParticle;
import dev.bgcombat.client.fx.CombatParticle;
import dev.bgcombat.client.hud.CombatHud;
import dev.bgcombat.client.render.VfxEntityRenderer;
import dev.bgcombat.registry.ModEntities;
import dev.bgcombat.registry.ModParticles;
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
@Mod.EventBusSubscriber(modid = BGCombat.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        CombatHooks.clientMovementLock = e -> e == Minecraft.getInstance().player
                && ClientCombatController.INSTANCE.isMovementLocked();
        CombatHooks.clientBattlegroundsMode = p -> p == Minecraft.getInstance().player
                ? ClientCombatController.INSTANCE.isCombatModeEnabled()
                : ClientNetworkHandler.remoteCombatMode(p);
        AutoTest.initIfEnabled();
    }

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent event) {
        event.register(KeybindManager.DASH);
        event.register(KeybindManager.ABILITY_1);
        event.register(KeybindManager.ABILITY_2);
        event.register(KeybindManager.ABILITY_3);
        event.register(KeybindManager.BLOCK);
        event.register(KeybindManager.TOGGLE_COMBAT);
    }

    @SubscribeEvent
    public static void onParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.IMPACT_SPARK.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.IMPACT_SPARK));
        event.registerSpriteSet(ModParticles.IMPACT_PUFF.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.IMPACT_PUFF));
        event.registerSpriteSet(ModParticles.DASH_TRAIL.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.DASH_TRAIL));
        event.registerSpriteSet(ModParticles.BLOCK_SPARK.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLOCK_SPARK));
        event.registerSpriteSet(ModParticles.SWING_STREAK.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.SWING_STREAK));
        event.registerSpriteSet(ModParticles.BLAST_FLASH.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLAST_FLASH));
        event.registerSpriteSet(ModParticles.BIG_FLASH.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BIG_FLASH));
        event.registerSpriteSet(ModParticles.BLAST_FIRE.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLAST_FIRE));
        event.registerSpriteSet(ModParticles.BIG_FIRE.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BIG_FIRE));
        event.registerSpriteSet(ModParticles.BLAST_SMOKE.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLAST_SMOKE));
        event.registerSpriteSet(ModParticles.BLAST_EMBER.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.BLAST_EMBER));
        event.registerSpriteSet(ModParticles.BLAST_RING.get(), BlastRingParticle.Provider::new);
        event.registerSpriteSet(ModParticles.WIND_RING.get(), BlastRingParticle.Provider::new);
        event.registerSpriteSet(ModParticles.DUST_PUFF.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.DUST));
        event.registerSpriteSet(ModParticles.ENERGY_FLASH.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.ENERGY_FLASH));
        event.registerSpriteSet(ModParticles.ENERGY_SPARK.get(), s -> new CombatParticle.Provider(s, CombatParticle.Style.ENERGY_SPARK));
    }

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SHOCKWAVE.get(), VfxEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.BLOCK_FLASH.get(), VfxEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.DASH_STREAK.get(), VfxEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.ROCK_DEBRIS.get(), dev.bgcombat.client.render.RockDebrisRenderer::new);
    }

    @SubscribeEvent
    public static void onOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "combat_hud", CombatHud::render);
        // the Explosive Descent's cinematic: letterbox, flashes, cutscene (above everything; the rest is hidden then)
        event.registerAboveAll("cinematic", CinematicCamera::render);
    }
}
