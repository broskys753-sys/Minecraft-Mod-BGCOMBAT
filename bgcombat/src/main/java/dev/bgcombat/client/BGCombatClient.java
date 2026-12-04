package dev.bgcombat.client;

import dev.bgcombat.CombatHooks;
import dev.bgcombat.client.animation.AnimationSystem;
import dev.bgcombat.client.fx.CombatParticle;
import dev.bgcombat.client.fx.EffectsManager;
import dev.bgcombat.client.hud.CombatHud;
import dev.bgcombat.client.render.VfxEntityRenderer;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.registry.ModEntities;
import dev.bgcombat.registry.ModParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;

/** Client entry point. */
public final class BGCombatClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeybindManager.init();
        AnimationSystem.init();
        ClientNetworkHandler.register();

        // particles
        ParticleFactoryRegistry particles = ParticleFactoryRegistry.getInstance();
        particles.register(ModParticles.IMPACT_SPARK, sp -> new CombatParticle.Factory(sp, CombatParticle.Style.IMPACT_SPARK));
        particles.register(ModParticles.IMPACT_PUFF, sp -> new CombatParticle.Factory(sp, CombatParticle.Style.IMPACT_PUFF));
        particles.register(ModParticles.DASH_TRAIL, sp -> new CombatParticle.Factory(sp, CombatParticle.Style.DASH_TRAIL));
        particles.register(ModParticles.BLOCK_SPARK, sp -> new CombatParticle.Factory(sp, CombatParticle.Style.BLOCK_SPARK));
        particles.register(ModParticles.SWING_STREAK, sp -> new CombatParticle.Factory(sp, CombatParticle.Style.SWING_STREAK));

        // GeckoLib VFX
        EntityRendererRegistry.register(ModEntities.SHOCKWAVE, VfxEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.BLOCK_FLASH, VfxEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.DASH_STREAK, VfxEntityRenderer::new);

        HudRenderCallback.EVENT.register(CombatHud::render);

        // the local player cannot jump while stunned
        CombatHooks.clientMovementLock = e -> e == MinecraftClient.getInstance().player
                && ClientCombatController.INSTANCE.isMovementLocked();

        ClientTickEvents.START_CLIENT_TICK.register(ClientCombatController.INSTANCE::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world == null || client.isPaused()) return;
            AnimationSystem.tickAll(client, BGCombatClient::showsCombatStance, BGCombatClient::isBlocking);
            EffectsManager.tick();
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ClientCombatController.INSTANCE.reset();
            ClientCombatController.INSTANCE.syncCombatMode();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            CombatConfig.restoreLocal();
            ClientNetworkHandler.clear();
            AnimationSystem.clear();
            EffectsManager.clear();
            ClientCombatController.INSTANCE.reset();
        }));
    }

    private static boolean showsCombatStance(AbstractClientPlayerEntity p) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (p == client.player) return ClientCombatController.INSTANCE.isActive();
        boolean emptyHandOk = !CombatConfig.get().requireEmptyHand || p.getMainHandStack().isEmpty();
        return ClientNetworkHandler.remoteCombatMode(p) && emptyHandOk;
    }

    private static boolean isBlocking(AbstractClientPlayerEntity p) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (p == client.player) return ClientCombatController.INSTANCE.isBlockingVisual();
        return ClientNetworkHandler.remoteBlocking(p);
    }
}
