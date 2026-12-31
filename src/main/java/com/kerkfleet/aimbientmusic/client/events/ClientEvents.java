package com.kerkfleet.aimbientmusic.client.events;

import java.util.Optional;

import com.kerkfleet.aimbientmusic.AImbientMusic;
import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSilencer;
import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSuppressionPolicy;
import com.kerkfleet.aimbientmusic.client.audio.openal.MinecraftVolumeSource;
import com.kerkfleet.aimbientmusic.client.gather.ActivityDetector;
import com.kerkfleet.aimbientmusic.client.gather.StructureSightingCollector;
import com.kerkfleet.aimbientmusic.client.gui.AimbientStatusScreen;
import com.kerkfleet.aimbientmusic.client.gui.FreePackConsentScreen;
import com.kerkfleet.aimbientmusic.client.input.AimbientKeyMappings;
import com.kerkfleet.aimbientmusic.client.input.FlagSkipHotkey;
import com.kerkfleet.aimbientmusic.client.input.ToggleHotkey;
import com.kerkfleet.aimbientmusic.client.notice.ByokPauseNotice;
import com.kerkfleet.aimbientmusic.client.notice.ClientChatNoticeSink;
import com.kerkfleet.aimbientmusic.client.notice.FreePackConsentNotice;
import com.kerkfleet.aimbientmusic.client.notice.HostedLimitNotice;
import com.kerkfleet.aimbientmusic.client.notice.NoticeSink;
import com.kerkfleet.aimbientmusic.client.notice.SessionNoticePoster;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.client.trigger.ClientContextAdapter;
import com.kerkfleet.aimbientmusic.client.trigger.MinecraftClientContextSource;
import com.kerkfleet.aimbientmusic.configuration.DebugLogFlags;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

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
    private static final ActivityDetector ACTIVITY_DETECTOR = new ActivityDetector();
    private static BlockPos lastBreakPos;
    private static boolean breakCounted;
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
            observeActivity(minecraft);
            openStatusScreenIfRequested(minecraft);
            toggleMusicIfRequested(minecraft);
            flagSkipIfRequested(minecraft);
            boolean playerPresent = minecraft.player != null;
            boolean levelPresent = minecraft.level != null;
            long gameTime = levelPresent ? minecraft.level.getGameTime() : 0L;
            MusicSystemManager systemManager = AImbientMusic.getSystemManager();
            if (!playerPresent || !levelPresent) {
                endDirectorSession(systemManager);
            }
            boolean systemReady = systemManager != null
                    && systemManager.isInitialized()
                    && systemManager.hasPlayableMusic()
                    && systemManager.playerEnabled();
            if (playerPresent && levelPresent) {
                observeByokPauseNotice(systemManager);
                observeHostedLimitNotice(systemManager);
                observeLibraryPassNotice(systemManager);
                flushSessionNotices(systemManager, true);
                observeFreePackConsent(minecraft, systemManager);
            } else {
                flushSessionNotices(systemManager, false);
            }
            ClientMusicShell.get().acceptClientTick(
                    playerPresent,
                    levelPresent,
                    gameTime,
                    true,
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
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        try {
            if (event == null || !isClientLevel(event.getLevel())) {
                return;
            }
            if (!isLocalPlayer(event.getEntity())) {
                return;
            }
            ACTIVITY_DETECTOR.recordPlacement();
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error recording block placement", failure);
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        try {
            if (event == null || !isClientLevel(event.getLevel()) || !isLocalPlayer(event.getEntity())) {
                return;
            }
            LocalPlayer player = Minecraft.getInstance().player;
            boolean miningTool = player != null && holdingMiningTool(player);
            PlayerInteractEvent.LeftClickBlock.Action action = event.getAction();
            if (action == PlayerInteractEvent.LeftClickBlock.Action.START
                    || action == PlayerInteractEvent.LeftClickBlock.Action.CLIENT_HOLD) {
                if (miningTool) {
                    ACTIVITY_DETECTOR.observeBreaking(true);
                    lastBreakPos = event.getPos();
                    breakCounted = false;
                }
                return;
            }
            if (action == PlayerInteractEvent.LeftClickBlock.Action.STOP) {
                if (miningTool && !breakCounted) {
                    ACTIVITY_DETECTOR.recordBreak();
                    breakCounted = true;
                }
                ACTIVITY_DETECTOR.observeBreaking(false);
                lastBreakPos = null;
                return;
            }
            if (action == PlayerInteractEvent.LeftClickBlock.Action.ABORT) {
                ACTIVITY_DETECTOR.observeBreaking(false);
                lastBreakPos = null;
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Error recording block break", failure);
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

    private static void toggleMusicIfRequested(Minecraft minecraft) {
        try {
            boolean clicked = AimbientKeyMappings.TOGGLE.consumeClick();
            boolean inWorld = minecraft.player != null && minecraft.level != null;
            boolean screenOpen = minecraft.screen != null;
            MusicSystemManager systemManager = AImbientMusic.getSystemManager();
            boolean handled = ToggleHotkey.handle(clicked, inWorld, screenOpen, systemManager, langKey -> {
                LocalPlayer player = minecraft.player;
                if (player != null) {
                    player.displayClientMessage(Component.translatable(langKey), true);
                }
            });
            if (handled && systemManager != null && !systemManager.playerEnabled()) {
                ClientMusicShell.get().releasePlayerDisabled();
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Could not toggle AImbient Music", failure);
        }
    }

    private static void flagSkipIfRequested(Minecraft minecraft) {
        try {
            boolean clicked = AimbientKeyMappings.FLAG_SKIP.consumeClick();
            boolean inWorld = minecraft.player != null && minecraft.level != null;
            boolean screenOpen = minecraft.screen != null;
            MusicSystemManager systemManager = AImbientMusic.getSystemManager();
            FlagSkipHotkey.handle(clicked, inWorld, screenOpen, systemManager, langKey -> {
                LocalPlayer player = minecraft.player;
                if (player != null) {
                    player.displayClientMessage(Component.translatable(langKey), true);
                }
            });
            if (systemManager != null && systemManager.consumeAllFlaggedToast() && minecraft.player != null) {
                minecraft.player.displayClientMessage(
                        Component.translatable(FlagSkipHotkey.TOAST_ALL_FLAGGED), true);
            }
        } catch (Exception failure) {
            AImbientMusic.LOGGER.error("Could not flag and skip the current track", failure);
        }
    }

    private static void runDirectorTick(MusicSystemManager systemManager, Minecraft minecraft) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        systemManager.onClientSessionStarted();
        tickCount++;
        long currentTime = System.currentTimeMillis();
        logDirectorTickIfEnabled(
                systemManager.getConfigManager(),
                tickCount,
                lastTickTime,
                currentTime);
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
                new MinecraftClientContextSource(gatherer, configManager, ACTIVITY_DETECTOR),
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
        ACTIVITY_DETECTOR.reset();
        StructureSightingCollector.resetCachedScan();
        lastBreakPos = null;
        breakCounted = false;
        FREE_PACK_CONSENT_NOTICE.reset();
        consentScreenOffered = false;
    }

    private static void observeByokPauseNotice(MusicSystemManager systemManager) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        SessionErrorHub hub = systemManager.sessionErrors();
        NoticeSink sink = hub == null ? CLIENT_CHAT : SessionNoticePoster.existingAlertSink(hub);
        BYOK_PAUSE_NOTICE.observe(
                systemManager.byokGenerationCapped(),
                systemManager.byokGenerationPaused(),
                sink);
    }

    private static void observeHostedLimitNotice(MusicSystemManager systemManager) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        SessionErrorHub hub = systemManager.sessionErrors();
        NoticeSink sink = hub == null ? CLIENT_CHAT : SessionNoticePoster.existingAlertSink(hub);
        HOSTED_LIMIT_NOTICE.observe(
                systemManager.hostedRateLimited(),
                systemManager.hostedSpendCapReached(),
                sink);
    }

    private static void observeLibraryPassNotice(MusicSystemManager systemManager) {
        if (systemManager == null || !systemManager.isInitialized()) {
            return;
        }
        systemManager.observeLibraryPassNotice();
    }

    private static void flushSessionNotices(MusicSystemManager systemManager, boolean playerInWorld) {
        if (systemManager == null) {
            return;
        }
        SessionNoticePoster.flush(systemManager.sessionErrors(), playerInWorld, CLIENT_CHAT);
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

    private static void observeActivity(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            ACTIVITY_DETECTOR.observeSneak(false);
            ACTIVITY_DETECTOR.observeBreaking(false);
            return;
        }
        ACTIVITY_DETECTOR.observeSneak(player.isShiftKeyDown());
        boolean mining = minecraft.gameMode != null
                && minecraft.gameMode.isDestroying()
                && holdingMiningTool(player);
        ACTIVITY_DETECTOR.observeBreaking(mining);
        if (mining) {
            return;
        }
        BlockPos breakPos = lastBreakPos;
        if (breakPos != null && !breakCounted && minecraft.level.getBlockState(breakPos).isAir()) {
            ACTIVITY_DETECTOR.recordBreak();
            breakCounted = true;
            lastBreakPos = null;
        }
    }

    private static boolean holdingMiningTool(LocalPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (item instanceof PickaxeItem || item instanceof ShovelItem) {
            return true;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
        if (key == null) {
            return false;
        }
        String path = key.getPath();
        return path.contains("pickaxe") || path.contains("shovel");
    }

    private static boolean isLocalPlayer(Entity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft != null && entity != null && entity == minecraft.player;
    }

    private static boolean isClientLevel(Object level) {
        return level instanceof Level world && world.isClientSide();
    }

    /**
     * Per-second tick banners stay off unless pipeline component logging is on.
     *
     * @param configManager YAML config, or null
     * @param tick          director tick count
     * @param previousTick  previous tick timestamp, or 0 on the first tick
     * @param currentTime   current timestamp
     */
    public static void logDirectorTickIfEnabled(
            IConfigurationManager configManager, long tick, long previousTick, long currentTime) {
        if (!DebugLogFlags.componentEnabled(
                configManager, MusicConfigDefaults.Debug.LOG_PIPELINE_EXECUTION)) {
            return;
        }
        if (previousTick > 0) {
            AImbientMusic.LOGGER.debug("=== Music System Tick #{} ({}ms since last tick) ===",
                    tick, currentTime - previousTick);
        } else {
            AImbientMusic.LOGGER.debug("=== Music System Tick #{} (first tick) ===", tick);
        }
    }
}
