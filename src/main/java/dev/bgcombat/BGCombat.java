package dev.bgcombat;

import com.mojang.logging.LogUtils;
import dev.bgcombat.combat.CombatSystem;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import dev.bgcombat.registry.ModEntities;
import dev.bgcombat.registry.ModParticles;
import dev.bgcombat.registry.ModSounds;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/** Common entry point. Client-only setup lives in dev.bgcombat.client.ClientSetup (Dist.CLIENT subscriber). */
@Mod(BGCombat.MOD_ID)
public final class BGCombat {
    public static final String MOD_ID = "bgcombat";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BGCombat() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        CombatConfig.load();
        ModSounds.REGISTER.register(modBus);
        ModParticles.REGISTER.register(modBus);
        ModEntities.REGISTER.register(modBus);
        modBus.addListener(this::commonSetup);
        // Epic Fight animation registration (mod bus, both sides)
        modBus.addListener(dev.bgcombat.animation.BGAnimations::register);
        MinecraftForge.EVENT_BUS.register(new CombatSystem());
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(NetworkManager::register);
        LOGGER.info("Battlegrounds Combat initialised");
    }
}
