package com.kerkfleet.aimbientmusic.client.events;

import java.util.Optional;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSilencer;
import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSuppressionPolicy;
import com.kerkfleet.aimbientmusic.client.audio.openal.MinecraftVolumeSource;
import com.kerkfleet.aimbientmusic.client.gui.AimbientStatusScreen;
import com.kerkfleet.aimbientmusic.client.gui.FreePackConsentScreen;
import com.kerkfleet.aimbientmusic.client.input.AimbientKeyMappings;
import com.kerkfleet.aimbientmusic.client.notice.ByokPauseNotice;
import com.kerkfleet.aimbientmusic.client.notice.ClientChatNoticeSink;
import com.kerkfleet.aimbientmusic.client.notice.FreePackConsentNotice;
import com.kerkfleet.aimbientmusic.client.notice.HostedLimitNotice;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.client.trigger.ClientContextAdapter;
import com.kerkfleet.aimbientmusic.client.trigger.MinecraftClientContextSource;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Client-side event handlers for AImbient Music.
 *
 * Registered from client setup only, so a dedicated server does not load this class.
 * Vanilla {@code minecraft:music.*} is cancelled on {@code PlaySoundEvent}
 * while AImbient owns music. The 1 Hz gate captures a client-safe snapshot
 * and feeds {@code director.onTick}. Logout and world leave end the director
 * session through {@link MusicSystemManager#onClientSessionEnded()}.
 */
public class ClientEvents {

    private static long lastTickTime;
    private static int tickCount;
    private static ClientContextAdapter contextAdapter;
    private static MinecraftGameStateGatherer gatherer;
    private static final ByokPauseNotice BYOK_PAUSE_NOTICE = new ByokPauseNotice();
    private static final HostedLimitNotice HOSTED_LIMIT_NOTICE = new HostedLimitNotice();
    private static final FreePackConsentNotice FREE_PACK_CONSENT_NOTICE = new FreePackConsentNotice();
    private static final ClientChatNoticeSink CLIENT_CHAT = new ClientChatNoticeSink();
    private static boolean consentScreenOffered;

    private ClientEvents() {
    }

    /**
     * Handles client tick events to manage music playback.
     *
     * Music-channel policy runs every tick. The director runs once per second.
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
            if (!playerPresent || !levelPresent) {
                endDirectorSession(systemManager);
            }
            boolean systemReady = systemManager != null
                    && systemManager.isInitialized()
                    && systemManager.hasPlayableMusic();
            if (playerPresent && levelPresent) {
                observeByokPauseNotice(systemManager);
                observeHostedLimitNotice(systemManager);
                observeFreePackConsent(minecraft, systemManager);
            }
            ClientMusicShell.get().acceptClientTick(
                    playerPresent,
                    levelPresent,
                    gameTime,
                    readDisableVanilla(systemManager),
                    systemReady,
                    readMusicMuted(),
                    VanillaMusicSilencer.INSTANCE,
                    () -> runDirectorTick(systemManager, minecraft));
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error during client tick processing", failure);
        }
    }

    /**
     * Cancels vanilla background music while AImbient owns music. Discs, note
     * blocks, other sources, and other mods' ids pass. {@code setSound(null)}
     * is the Forge 1.20.1 cancel path; this event is not {@code Cancelable}.
     *
     * @param event play-sound event
     */
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        try {
            if (event == null) {
                return;
            }
            SoundInstance sound = event.getSound();
            if (sound == null) {
                return;
            }
            ResourceLocation location = sound.getLocation();
            if (location == null) {
                return;
            }
            SoundSource source = sound.getSource();
            String sourceName = source == null ? "" : source.name();
            boolean ownsMusic = ClientMusicShell.get().ownsMusic();
            if (VanillaMusicSuppressionPolicy.shouldCancel(location.toString(), sourceName, ownsMusic)) {
                event.setSound(null);
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error handling PlaySoundEvent", failure);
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
            endDirectorSession(AImbientMusic.getSystemManager());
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

    private static void runDirectorTick(MusicSystemManager systemManager, Minecraft minecraft) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        systemManager.onClientSessionStarted();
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
        applyDirectorTick(systemManager, adapterFor(systemManager, minecraft));
    }

    /**
     * Captures a client-safe snapshot and feeds the director. Tests call this
     * with a fake adapter so the wired path stays off Minecraft.
     *
     * @param systemManager director owner
     * @param adapter       client-safe snapshot adapter
     */
    static void applyDirectorTick(MusicSystemManager systemManager, ClientContextAdapter adapter) {
        if (systemManager == null || adapter == null) {
            return;
        }
        Optional<ContextSnapshot> snapshot = adapter.capture();
        if (snapshot.isEmpty()) {
            endDirectorSession(systemManager);
            adapter.resetSession();
            return;
        }
        systemManager.onTick(snapshot.get());
    }

    private static synchronized ClientContextAdapter adapterFor(
            MusicSystemManager systemManager, Minecraft minecraft) {
        if (contextAdapter != null) {
            return contextAdapter;
        }
        IConfigurationManager configManager = systemManager.getConfigManager();
        gatherer = new MinecraftGameStateGatherer(minecraft, configManager);
        contextAdapter = new ClientContextAdapter(
                new MinecraftClientContextSource(gatherer, configManager),
                systemManager.clock());
        return contextAdapter;
    }

    private static void endDirectorSession(MusicSystemManager systemManager) {
        if (systemManager != null) {
            systemManager.onClientSessionEnded();
        }
        if (contextAdapter != null) {
            contextAdapter.resetSession();
        }
        if (gatherer != null) {
            gatherer.resetCombatMemory();
        }
        BYOK_PAUSE_NOTICE.reset();
        HOSTED_LIMIT_NOTICE.reset();
        FREE_PACK_CONSENT_NOTICE.reset();
        consentScreenOffered = false;
    }

    private static void observeByokPauseNotice(MusicSystemManager systemManager) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        BYOK_PAUSE_NOTICE.observe(
                systemManager.byokGenerationCapped(),
                systemManager.byokGenerationPaused(),
                CLIENT_CHAT);
    }

    private static void observeHostedLimitNotice(MusicSystemManager systemManager) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        HOSTED_LIMIT_NOTICE.observe(
                systemManager.hostedRateLimited(),
                systemManager.hostedSpendCapReached(),
                CLIENT_CHAT);
    }

    private static void observeFreePackConsent(Minecraft minecraft, MusicSystemManager systemManager) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        boolean pending = systemManager.needsFreePackDownloadConsent();
        FREE_PACK_CONSENT_NOTICE.observe(pending, CLIENT_CHAT);
        if (!pending || consentScreenOffered || minecraft.screen != null) {
            return;
        }
        consentScreenOffered = true;
        minecraft.setScreen(new FreePackConsentScreen());
    }

    private static boolean readMusicMuted() {
        try {
            return new MinecraftVolumeSource().music() <= 0.0f;
        } catch (Exception failure) {
            AImbientMusic.LOGGER.warn("Music slider could not be read; mute hand-back stays off");
            return false;
        }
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
                    "Vanilla music setting could not be read; vanilla music suppression stays on");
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
