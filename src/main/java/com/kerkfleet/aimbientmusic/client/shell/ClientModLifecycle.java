package com.kerkfleet.aimbientmusic.client.shell;

import java.nio.file.Path;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.ClientAudioPorts;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.audio.BundledSoundCatalog;
import com.kerkfleet.aimbientmusic.client.audio.openal.ClientAudioPlaybackFactory;
import com.kerkfleet.aimbientmusic.client.events.ClientEvents;
import com.kerkfleet.aimbientmusic.client.gui.AimbientStatusScreen;
import com.kerkfleet.aimbientmusic.client.input.AimbientKeyMappings;
import com.kerkfleet.aimbientmusic.client.modpack.ForgeModListProbe;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Client-only startup. Invoked from {@code DistExecutor} so a dedicated server
 * never loads this class.
 */
public final class ClientModLifecycle {

    private ClientModLifecycle() {
    }

    public static void hook(IEventBus modEventBus) {
        if (modEventBus == null || !ClientStartup.shouldStartClientPipeline(true)) {
            return;
        }
        modEventBus.addListener(ClientModLifecycle::onRegisterKeys);
        modEventBus.addListener(ClientModLifecycle::onClientSetup);
        registerConfigScreen();
    }

    /**
     * Forge {@code Mods → AImbient Music → Config} opens the status screen.
     * Registered only from this client-only lifecycle so a dedicated server
     * never loads the factory.
     */
    static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                ClientModLifecycle::configScreenFactory);
    }

    /**
     * Factory used by Forge's Mods list. The parent is the Mods screen when
     * opened from Title Screen or Pause Menu.
     *
     * @return config screen factory
     */
    public static ConfigScreenHandler.ConfigScreenFactory configScreenFactory() {
        return new ConfigScreenHandler.ConfigScreenFactory(
                (client, parent) -> new AimbientStatusScreen(parent));
    }

    private static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(AimbientKeyMappings.TOGGLE);
        event.register(AimbientKeyMappings.FLAG_SKIP);
        event.register(AimbientKeyMappings.OPEN_STATUS);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        AImbientMusic.LOGGER.info("AImbient Music client setup starting...");
        try {
            YieldPreference preference = new YieldPreference();
            preference.load(Path.of("config"));
            ClientMusicShell.install(new ClientMusicShell(new ForgeModListProbe(), preference));
            BundledSoundCatalog.logRegistrationPlan(
                    path -> ClientModLifecycle.class.getResource(path) != null);

            ClientAudioPorts.install(ClientAudioPlaybackFactory::create);
            MusicSystemManager manager = MusicSystemManager.getInstance();
            AImbientMusic.attachClientSystem(manager);
            MinecraftForge.EVENT_BUS.register(ClientEvents.class);
            AImbientMusic.LOGGER.info("AImbient Music client setup complete - System ready!");
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("FATAL: Failed to initialize AImbient Music system", failure);
            AImbientMusic.LOGGER.error(
                    "The mod will not function properly. Please check logs and report this issue.");
        }
    }
}
