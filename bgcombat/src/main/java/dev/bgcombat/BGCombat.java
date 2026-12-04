package dev.bgcombat;

import dev.bgcombat.combat.CombatSystem;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import dev.bgcombat.registry.ModEntities;
import dev.bgcombat.registry.ModParticles;
import dev.bgcombat.registry.ModSounds;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Common entry point (runs on both the dedicated server and the client). */
public final class BGCombat implements ModInitializer {
    public static final String MOD_ID = "bgcombat";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        CombatConfig.load();
        ModSounds.init();
        ModParticles.init();
        ModEntities.init();
        NetworkManager.registerServerReceivers();
        CombatSystem.init();
        LOGGER.info("Battlegrounds Combat initialised");
    }
}
