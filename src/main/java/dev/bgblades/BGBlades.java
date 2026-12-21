package dev.bgblades;

import com.mojang.logging.LogUtils;
import dev.bgblades.combat.CombatSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModEntities;
import dev.bgblades.registry.ModParticles;
import dev.bgblades.registry.ModSounds;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/** Common entry point. Client-only setup lives in dev.bgblades.client.ClientSetup (Dist.CLIENT subscriber). */
@Mod(BGBlades.MOD_ID)
public final class BGBlades {
    public static final String MOD_ID = "bgblades";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BGBlades() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        CombatConfig.load();
        ModSounds.REGISTER.register(modBus);
        ModParticles.REGISTER.register(modBus);
        dev.bgblades.registry.ModGameRules.init();
        ModEntities.REGISTER.register(modBus);
        modBus.addListener(this::commonSetup);
        // Epic Fight animation registration (mod bus, both sides)
        modBus.addListener(dev.bgblades.animation.BGAnimations::register);
        MinecraftForge.EVENT_BUS.register(new CombatSystem());
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerAboutToStartEvent e) -> dev.bgblades.animation.BGAnimations.preload());
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(NetworkManager::register);
        LOGGER.info("Battlegrounds Blades initialised");
    }
}
