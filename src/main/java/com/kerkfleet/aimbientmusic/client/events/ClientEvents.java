package com.kerkfleet.aimbientmusic.client.events;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSilencer;
import com.kerkfleet.aimbientmusic.client.gui.AimbientStatusScreen;
import com.kerkfleet.aimbientmusic.client.input.AimbientKeyMappings;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Client-side event handlers for AImbient Music.
 *
 * Registered from client setup only, so a dedicated server does not load this class.
 * Vanilla music is stopped on the client tick. Logout and world leave stop
 * this mod's clip and cancel generation through
 * {@link MusicSystemManager#onClientSessionEnded()}, not only inside
 * {@link MusicSystemManager#onGameTick()}.
 */
public class ClientEvents {

    private static long lastTickTime;
    private static int tickCount;

    private ClientEvents() {
    }

    /**
     * Handles client tick events to manage music playback.
     *
     * Music-channel policy runs every tick. The algorithm pipeline runs once per second.
     *
     * @param event The client tick event
     */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null) {
                return;
            }
            openStatusScreenIfRequested(minecraft);
            boolean playerPresent = minecraft.player != null;
            boolean levelPresent = minecraft.level != null;
            long gameTime = levelPresent ? minecraft.level.getGameTime() : 0L;
            MusicSystemManager systemManager = AImbientMusic.getSystemManager();
            ClientMusicShell.get().acceptClientTick(
                    playerPresent,
                    levelPresent,
                    gameTime,
                    readDisableVanilla(systemManager),
                    systemManager != null && systemManager.isInitialized(),
                    VanillaMusicSilencer.INSTANCE,
                    () -> runPipelineTick(systemManager));
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error during client tick processing", failure);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        stopAudioOnSessionEnd("logout");
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        try {
            if (event != null && event.getLevel() instanceof ClientLevel) {
                stopAudioOnSessionEnd("world leave");
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error stopping audio on world leave", failure);
        }
    }

    private static void stopAudioOnSessionEnd(String reason) {
        try {
            ClientMusicShell.get().onSessionEnded(VanillaMusicSilencer.INSTANCE);
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error stopping audio on {}", reason, failure);
        }
        try {
            MusicSystemManager systemManager = AImbientMusic.getSystemManager();
            if (systemManager != null) {
                systemManager.onClientSessionEnded();
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error stopping playback on {}", reason, failure);
        }
    }

    @SubscribeEvent
    public static void onPauseScreenInit(ScreenEvent.Init.Post event) {
        try {
            if (!(event.getScreen() instanceof PauseScreen pause)) {
                return;
            }
            event.addListener(Button.builder(Component.translatable("aimbientmusic.config.title"), button -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft != null) {
                    minecraft.setScreen(new AimbientStatusScreen(pause));
                }
            }).bounds(pause.width / 2 - 100, Math.max(pause.height - 28, 0), 200, 20).build());
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Could not add AImbient Music status button", failure);
        }
    }

    /**
     * Re-enables vanilla Minecraft music playback.
     * Called when the mod is disabled or unloaded. Does not touch the sound system
     * when this mod was yielding the channel.
     */
    public static void enableVanillaMusic() {
        try {
            ClientMusicShell.get().releaseClaimWithoutStopping();
        } catch (Throwable failure) {
            AImbientMusic.LOGGER.error("Error re-enabling vanilla music", failure);
        }
    }

    /**
     * Called when the client is shutting down.
     * Performs cleanup operations.
     */
    public static void shutdown() {
        try {
            AImbientMusic.LOGGER.info("ClientEvents shutdown - cleaning up...");
            ClientMusicShell.get().onSessionEnded(VanillaMusicSilencer.INSTANCE);
            enableVanillaMusic();
            AImbientMusic.shutdown();
            AImbientMusic.LOGGER.info("ClientEvents shutdown complete");
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error during client shutdown", failure);
        }
    }

    private static void openStatusScreenIfRequested(Minecraft minecraft) {
        try {
            if (AimbientKeyMappings.OPEN_STATUS.consumeClick() && minecraft.screen == null) {
                minecraft.setScreen(new AimbientStatusScreen(null));
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Could not open AImbient Music status screen", failure);
        }
    }

    private static void runPipelineTick(MusicSystemManager systemManager) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        tickCount++;
        long currentTime = System.currentTimeMillis();
        if (isDebugLoggingEnabled(systemManager)) {
            if (lastTickTime > 0) {
                long deltaMs = currentTime - lastTickTime;
                AImbientMusic.LOGGER.debug("=== Music System Tick #{} ({}ms since last tick) ===",
                        tickCount, deltaMs);
            } else {
                AImbientMusic.LOGGER.debug("=== Music System Tick #{} (first tick) ===", tickCount);
            }
        }
        lastTickTime = currentTime;
        systemManager.onGameTick();
    }

    private static boolean readDisableVanilla(MusicSystemManager systemManager) {
        if (systemManager == null) {
            return false;
        }
        try {
            var configManager = systemManager.getConfigManager();
            if (configManager == null) {
                return false;
            }
            return Boolean.TRUE.equals(
                    configManager.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC));
        } catch (Exception failure) {
            AImbientMusic.LOGGER.warn(
                    "Vanilla music setting could not be read; SoundSource.MUSIC is still stopped");
            return false;
        }
    }

    private static boolean isDebugLoggingEnabled(MusicSystemManager systemManager) {
        try {
            var configManager = systemManager.getConfigManager();
            return configManager != null
                    && Boolean.TRUE.equals(configManager.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING));
        } catch (RuntimeException failure) {
            return false;
        }
    }
}
