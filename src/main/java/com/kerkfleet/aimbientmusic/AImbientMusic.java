package com.kerkfleet.aimbientmusic;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.client.shell.ClientModLifecycle;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * Main mod class for AImbient Music.
 *
 * This mod replaces vanilla Minecraft music with AI-generated ambient tracks
 * that provide immersive, context-aware soundscapes based on the player's
 * environment and activities.
 *
 * The mod follows a 5-layer architecture:
 * - Foundation Layer: Event system and external integrations
 * - Processing Layer: Algorithm pipeline and context processing
 * - State Layer: State machine management
 * - Strategy Layer: Pluggable algorithms and behaviors
 * - Configuration Layer: YAML-based configuration
 *
 * The jar loads on a dedicated server. The client pipeline starts only on the client.
 */
@Mod(AImbientMusic.MODID)
public class AImbientMusic {
    /**
     * The unique mod identifier.
     */
    public static final String MODID = "aimbientmusic";

    /**
     * Logger instance for this mod.
     */
    public static final Logger LOGGER = LogManager.getLogger();

    /**
     * Music system manager - orchestrates all components.
     * Null on a dedicated server and until client setup finishes.
     */
    private static MusicSystemManager systemManager;

    /**
     * Main mod constructor.
     * Sets up event listeners and initializes the mod infrastructure.
     */
    public AImbientMusic() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        modEventBus.addListener(this::onCommonSetup);

        // Client classes load only when this supplier runs, which is the client dist.
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientModLifecycle.hook(modEventBus));

        MinecraftForge.EVENT_BUS.register(this);

        LOGGER.info("AImbient Music mod constructor complete");
    }

    /**
     * Common setup event handler.
     * Called during the common setup phase for both client and server.
     *
     * @param event The common setup event
     */
    private void onCommonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("AImbient Music common setup starting...");
        if (FMLEnvironment.dist != Dist.CLIENT) {
            LOGGER.info("Dedicated server: client music pipeline will not start");
        }
        LOGGER.info("AImbient Music common setup complete");
    }

    /**
     * Installs the client music system. Dedicated servers never call this.
     *
     * @param manager the started system, or null when startup failed
     */
    public static void attachClientSystem(MusicSystemManager manager) {
        systemManager = manager;
    }

    /**
     * Gets the music system manager instance.
     *
     * @return the system manager, or null if not yet initialized
     */
    public static MusicSystemManager getSystemManager() {
        return systemManager;
    }

    /**
     * Gets the configuration manager instance.
     * Convenience method for accessing config through the system manager.
     *
     * @return the configuration manager, or null if system not yet initialized
     */
    public static IConfigurationManager getConfigurationManager() {
        return systemManager != null ? systemManager.getConfigManager() : null;
    }

    /**
     * Shuts down the music system.
     * Called when the mod is being unloaded.
     */
    public static void shutdown() {
        MusicSystemManager manager = systemManager;
        if (manager != null) {
            LOGGER.info("Shutting down AImbient Music system...");
            manager.shutdown();
            systemManager = null;
        }
    }
}
