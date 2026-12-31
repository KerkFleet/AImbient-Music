package com.kerkfleet.aimbientmusic;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.CombatGenerationWait;
import com.kerkfleet.aimbientmusic.configuration.CombatLoopLimits;
import com.kerkfleet.aimbientmusic.configuration.CombatMinPlay;
import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.configuration.CustomBiomeTags;
import com.kerkfleet.aimbientmusic.configuration.FadeInDuration;
import com.kerkfleet.aimbientmusic.configuration.FadeOutDuration;
import com.kerkfleet.aimbientmusic.configuration.FlaggedTracksStore;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.PlayerSettings;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;
import com.kerkfleet.aimbientmusic.core.trigger.CombatIntensity;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirector;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.foundation.eventbus.ForgeEventBusAdapter;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountSnapshot;

/**
 * Wires {@link MusicDirector} as the only live trigger path.
 *
 * Client ticks capture a snapshot through the client-safe adapter, then call
 * {@link #onTick(ContextSnapshot)}. Production wiring follows
 * {@code connection.mode}: Hosted, BYOK Stability, or Local Only.
 * Production playback is the client-installed OpenAL port. This class never
 * imports {@code client/**}, so a dedicated server can load it without OpenAL.
 */
public final class MusicSystemManager {

    private static final Logger LOGGER = LogManager.getLogger(MusicSystemManager.class);

    /** Defaults bundled in the mod jar. Not a source-tree path. */
    static final String DEFAULTS_RESOURCE = "/music-config-defaults.yml";

    private static final Path CONFIG_DIRECTORY = Paths.get("config");
    private static final Path USER_CONFIG_FILE = CONFIG_DIRECTORY.resolve("aimbient-music.yml");
    static final Path TRACKS_DIRECTORY = CONFIG_DIRECTORY.resolve("aimbient-music").resolve("tracks");

    private final IMusicEventBus eventBus;
    private final IConfigurationManager configManager;
    private final Clock clock;
    private final Random random;
    private GenerationPort generation;
    private TrackLibraryPort library;
    private final AudioPlaybackPort audio;
    private MusicDirector director;
    private ProductionMusicRuntime productionRuntime;
    private final Path configDirectory;

    private volatile boolean playerEnabledState = true;
    private final FlaggedTrackIndex flaggedIndex = new FlaggedTrackIndex();
    private FlaggedTracksStore flaggedStore;
    private volatile boolean isInitialized;
    private volatile boolean isShutdown;
    private volatile boolean librarySessionEnded;
    private volatile boolean clientSessionActive;
    private volatile boolean clientSessionEnded;
    private final ReentrantLock sessionLock = new ReentrantLock();
    private ExecutorService libraryDiskExecutor;

    private static MusicSystemManager instance;
    private static Path configDirectoryOverride;

    private MusicSystemManager() {
        this(
                new ForgeEventBusAdapter(),
                null,
                new MonotonicClock(),
                new Random(),
                null,
                null,
                new NoGeneration(),
                true,
                configDirectoryOverride == null ? CONFIG_DIRECTORY : configDirectoryOverride);
    }

    /**
     * Test constructor with injected ports, clock, and random source.
     *
     * @param configManager configuration, or null to load YAML
     * @param clock         monotonic clock shared with the client adapter
     * @param random        pacing and dwell source
     * @param library       track library port
     * @param audio         playback port
     * @param generation    generation port; production uses {@link NoGeneration}
     */
    public MusicSystemManager(
            IConfigurationManager configManager,
            Clock clock,
            Random random,
            TrackLibraryPort library,
            AudioPlaybackPort audio,
            GenerationPort generation) {
        this(
                new ForgeEventBusAdapter(),
                configManager,
                clock,
                random,
                library,
                audio,
                generation,
                false,
                CONFIG_DIRECTORY);
    }

    /**
     * Test constructor that persists flags under {@code configDirectory}.
     *
     * @param configManager    configuration
     * @param clock            monotonic clock
     * @param random           pacing source
     * @param library          track library port
     * @param audio            playback port
     * @param generation       generation port
     * @param configDirectory  directory that holds {@code aimbient-music/flagged-tracks.yml}
     */
    public MusicSystemManager(
            IConfigurationManager configManager,
            Clock clock,
            Random random,
            TrackLibraryPort library,
            AudioPlaybackPort audio,
            GenerationPort generation,
            Path configDirectory) {
        this(
                new ForgeEventBusAdapter(),
                configManager,
                clock,
                random,
                library,
                audio,
                generation,
                false,
                configDirectory == null ? CONFIG_DIRECTORY : configDirectory);
    }

    /**
     * Production wiring against a config directory. Tests use this with temp
     * directories and localhost mocks. Dedicated servers never call it.
     *
     * @param configDirectory Minecraft {@code config} directory
     * @param clock           monotonic clock
     * @param random          pacing source
     * @param audio           playback port
     * @return started manager
     */
    public static MusicSystemManager startProduction(
            Path configDirectory, Clock clock, Random random, AudioPlaybackPort audio) {
        return startProduction(configDirectory, clock, random, audio, null);
    }

    /**
     * Production wiring with an optional Stability origin override. Tests pass a
     * localhost mock so BYOK never calls the live Stability API.
     *
     * @param configDirectory Minecraft {@code config} directory
     * @param clock           monotonic clock
     * @param random          pacing source
     * @param audio           playback port
     * @param stabilityBase   Stability origin, or null for the production origin
     * @return started manager
     */
    static MusicSystemManager startProduction(
            Path configDirectory,
            Clock clock,
            Random random,
            AudioPlaybackPort audio,
            URI stabilityBase) {
        return new MusicSystemManager(
                new ForgeEventBusAdapter(),
                null,
                clock,
                random,
                null,
                audio,
                new NoGeneration(),
                true,
                configDirectory,
                stabilityBase);
    }

    private MusicSystemManager(
            IMusicEventBus eventBus,
            IConfigurationManager configManager,
            Clock clock,
            Random random,
            TrackLibraryPort library,
            AudioPlaybackPort audio,
            GenerationPort generation,
            boolean loadYaml) {
        this(eventBus, configManager, clock, random, library, audio, generation, loadYaml, CONFIG_DIRECTORY);
    }

    private MusicSystemManager(
            IMusicEventBus eventBus,
            IConfigurationManager configManager,
            Clock clock,
            Random random,
            TrackLibraryPort library,
            AudioPlaybackPort audio,
            GenerationPort generation,
            boolean loadYaml,
            Path configDirectory) {
        this(
                eventBus,
                configManager,
                clock,
                random,
                library,
                audio,
                generation,
                loadYaml,
                configDirectory,
                null);
    }

    private MusicSystemManager(
            IMusicEventBus eventBus,
            IConfigurationManager configManager,
            Clock clock,
            Random random,
            TrackLibraryPort library,
            AudioPlaybackPort audio,
            GenerationPort generation,
            boolean loadYaml,
            Path configDirectory,
            URI stabilityBase) {
        LOGGER.info("=== AImbient Music System Initialization Started ===");
        try {
            this.eventBus = Objects.requireNonNull(eventBus, "eventBus cannot be null");
            this.clock = Objects.requireNonNull(clock, "clock cannot be null");
            this.random = Objects.requireNonNull(random, "random cannot be null");
            this.configDirectory = configDirectory == null ? CONFIG_DIRECTORY : configDirectory;
            this.configManager = loadYaml ? initializeConfiguration() : configManager;
            if (!loadYaml) {
                FadeInDuration.load(this.configManager);
                CustomBiomeTags.load(this.configManager);
            }
            if (loadYaml) {
                this.productionRuntime = new ProductionMusicRuntime(
                        this.configDirectory,
                        this.configManager,
                        this.clock,
                        this.random,
                        new Random(),
                        stabilityBase);
                this.library = this.productionRuntime.library();
                this.generation = this.productionRuntime.generation();
            } else {
                this.generation = Objects.requireNonNull(generation, "generation cannot be null");
                this.library = Objects.requireNonNull(library, "library cannot be null");
            }
            this.audio = loadYaml && audio == null
                    ? ClientAudioPorts.create(this.configManager)
                    : Objects.requireNonNull(audio, "audio cannot be null");
            DirectorSettings settings = directorSettings(this.configManager);
            this.director = new MusicDirector(
                    this.clock,
                    this.random,
                    this.library,
                    this.audio,
                    this.generation,
                    settings,
                    combatIntensity(this.configManager));
            this.playerEnabledState = PlayerSettings.load(this.configManager).enabled();
            this.director.applyPlayerEnabled(this.playerEnabledState);
            this.flaggedStore = new FlaggedTracksStore(
                    this.configDirectory, this.flaggedIndex, libraryDiskExecutor());
            this.flaggedStore.load();
            this.library.setFlaggedTracks(this.flaggedIndex);
            this.isInitialized = true;
            LOGGER.info("=== AImbient Music System Initialization Complete ===");
            logSystemStatus();
        } catch (RuntimeException e) {
            LOGGER.error("FATAL: Failed to initialize AImbient Music System", e);
            throw new RuntimeException("Music system initialization failed", e);
        }
    }

    /**
     * Gets the singleton instance of the MusicSystemManager.
     *
     * @return the music system manager instance
     */
    public static synchronized MusicSystemManager getInstance() {
        if (instance == null) {
            instance = new MusicSystemManager();
        }
        return instance;
    }

    /**
     * Initializes the configuration system.
     * Creates config file from defaults if it doesn't exist.
     */
    private IConfigurationManager initializeConfiguration() {
        try {
            Path configFile = configDirectory.resolve("aimbient-music.yml");
            Path defaultsFile = classpathDefaultsFile();

            LOGGER.debug("Config file path: {}", configFile.toAbsolutePath());
            LOGGER.debug("Defaults loaded from classpath resource {}", DEFAULTS_RESOURCE);

            YamlConfigurationManager manager = new YamlConfigurationManager(
                    configFile,
                    defaultsFile,
                    eventBus);

            boolean debugEnabled = manager.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING);
            LOGGER.info("Debug logging: {}", debugEnabled ? "ENABLED" : "DISABLED");

            FadeInDuration.load(manager);
            CustomBiomeTags.load(manager);
            LOGGER.info("Vanilla music is stopped while AImbient owns music");

            return manager;
        } catch (Exception e) {
            LOGGER.error("Failed to initialize configuration system", e);
            throw new RuntimeException("Configuration initialization failed", e);
        }
    }

    /**
     * Evaluates one 1 Hz snapshot, including while a track is playing.
     *
     * If a hosted credential reload currently holds the session lock, this
     * tick returns immediately so the Minecraft thread does not wait for YAML
     * reload, disk persist, or HTTP.
     *
     * @param snapshot client-safe observation from {@code ClientContextAdapter}
     */
    public void onTick(ContextSnapshot snapshot) {
        if (!isInitialized || isShutdown || snapshot == null) {
            return;
        }
        if (!sessionLock.tryLock()) {
            return;
        }
        try {
            if (productionRuntime != null) {
                if (!clientSessionActive) {
                    onClientSessionStarted();
                }
                productionRuntime.tickRemote();
                rebindDirectorIfPortsChanged();
            } else {
                resumeLibraryScanIfNeeded();
            }
            director.updateSettings(directorSettings(configManager));
            director.applyCombatIntensity(combatIntensity(configManager));
            director.applyPlayerEnabled(playerEnabled());
            director.onTick(snapshot);
        } catch (RuntimeException e) {
            LOGGER.error("Error during director tick processing", e);
        } finally {
            sessionLock.unlock();
        }
    }

    /**
     * Logout or world leave. Stops playback, resets to {@code IDLE}, and clears
     * session state. Repeated calls while the session is already ended do nothing.
     *
     * Title Screen ticks call this on every client tick. An already-ended
     * session returns without taking the session lock. If a hosted credential
     * reload currently holds that lock, this call returns immediately so the
     * Minecraft thread does not wait for YAML reload, disk persist, or HTTP.
     * The next Title Screen or world-leave tick retries and ends the session
     * after the reload releases the lock.
     */
    public void onClientSessionEnded() {
        if (clientSessionEnded) {
            return;
        }
        if (!sessionLock.tryLock()) {
            return;
        }
        try {
            endClientSessionLocked();
        } finally {
            sessionLock.unlock();
        }
    }

    private void endClientSessionLocked() {
        if (clientSessionEnded) {
            return;
        }
        clientSessionEnded = true;
        clientSessionActive = false;
        if (director == null) {
            return;
        }
        try {
            director.endSession();
        } catch (RuntimeException ex) {
            LOGGER.error("Could not end director session: {}", ex.getMessage(), ex);
        }
        if (productionRuntime != null) {
            productionRuntime.endSession();
            return;
        }
        persistLibrarySessionOnce();
    }

    /**
     * World join or session start. Reloads YAML connection mode and starts
     * remote work for Hosted and BYOK. {@code LOCAL_ONLY} stays offline.
     */
    public void onClientSessionStarted() {
        if (!sessionLock.tryLock()) {
            return;
        }
        try {
            if (isShutdown) {
                return;
            }
            if (clientSessionActive) {
                return;
            }
            clientSessionActive = true;
            clientSessionEnded = false;
            librarySessionEnded = false;
            FadeInDuration.load(configManager);
            CustomBiomeTags.load(configManager);
            if (productionRuntime != null) {
                productionRuntime.startSession();
                rebindDirectorIfPortsChanged();
            }
            if (flaggedStore != null) {
                libraryDiskExecutor().execute(flaggedStore::load);
            }
        } finally {
            sessionLock.unlock();
        }
    }

    /**
     * Reloads the hosted account token after a credentials save or clear.
     *
     * An active Hosted session ends and starts again so the production runtime
     * uses the new token and fetches account status. Ending the session closes
     * the previous hosted transport, so in-flight bearer requests cannot
     * continue after a clear. With no session, or in BYOK or Local Only, only
     * the credentials snapshot is reloaded and no hosted call is made. Title
     * Screen sign-in with no world uses that snapshot on the next join.
     */
    public void reloadHostedCredentials() {
        sessionLock.lock();
        try {
            if (isShutdown || productionRuntime == null) {
                return;
            }
            try {
                if (clientSessionActive
                        && productionRuntime.sessionActive()
                        && productionRuntime.mode() == ConnectionMode.HOSTED) {
                    productionRuntime.endSession();
                    productionRuntime.startSession();
                    rebindDirectorIfPortsChanged();
                    return;
                }
                productionRuntime.reloadHostedCredentialsSnapshot();
                rebindDirectorIfPortsChanged();
            } catch (RuntimeException ex) {
                LOGGER.error("Could not reload hosted credentials: {}", ex.getMessage(), ex);
            }
        } finally {
            sessionLock.unlock();
        }
    }

    /**
     * Shuts down the music system and releases all resources.
     */
    public void shutdown() {
        sessionLock.lock();
        try {
            if (isShutdown) {
                return;
            }

            LOGGER.info("=== AImbient Music System Shutdown Started ===");

            try {
                endClientSessionLocked();
                awaitLibraryDiskWork();
                closePlayback();
                if (productionRuntime != null) {
                    productionRuntime.close();
                    productionRuntime = null;
                } else {
                    closeLibrary();
                }
                shutdownLibraryDiskExecutor();

                if (eventBus != null) {
                    LOGGER.info("Shutting down event bus...");
                    eventBus.shutdown();
                    LOGGER.info("✓ Event bus shutdown complete");
                }

                if (configManager instanceof YamlConfigurationManager yamlManager) {
                    LOGGER.info("Configuration manager cleanup...");
                    yamlManager.shutdown();
                    LOGGER.info("✓ Configuration cleanup complete");
                }

                isShutdown = true;
                LOGGER.info("=== AImbient Music System Shutdown Complete ===");
            } catch (Exception e) {
                LOGGER.error("Error during system shutdown", e);
            }
        } finally {
            sessionLock.unlock();
        }
    }

    /**
     * Copies bundled defaults out of the classpath so the configuration source
     * can read a file. A built jar does not contain {@code src/main/resources}.
     *
     * @return a readable defaults file, or a missing path when the resource is absent
     */
    static Path classpathDefaultsFile() {
        InputStream in = MusicSystemManager.class.getResourceAsStream(DEFAULTS_RESOURCE);
        if (in == null) {
            LOGGER.warn("Classpath defaults {} are missing; built-in defaults will be used",
                    DEFAULTS_RESOURCE);
            return Paths.get(System.getProperty("java.io.tmpdir"), "aimbient-music-defaults-missing.yml");
        }
        try (in) {
            Path extracted = Files.createTempFile("aimbient-music-defaults-", ".yml");
            extracted.toFile().deleteOnExit();
            Files.copy(in, extracted, StandardCopyOption.REPLACE_EXISTING);
            LOGGER.info("Loaded configuration defaults from classpath {}", DEFAULTS_RESOURCE);
            return extracted;
        } catch (IOException ex) {
            LOGGER.error("Could not read classpath defaults {}: {}", DEFAULTS_RESOURCE, ex.getMessage(), ex);
            return Paths.get(System.getProperty("java.io.tmpdir"), "aimbient-music-defaults-missing.yml");
        }
    }

    /**
     * Every director state accepts a tick, including {@code PLAYING}.
     *
     * @param state current director state, possibly null
     * @return true when a snapshot may be evaluated
     */
    static boolean acceptsTick(MusicDirectorState state) {
        return state == MusicDirectorState.IDLE
                || state == MusicDirectorState.PLAYING
                || state == MusicDirectorState.LOADING_OR_GENERATING
                || state == MusicDirectorState.COOLDOWN;
    }

    static DirectorSettings directorSettings(IConfigurationManager configManager) {
        PlayerSettings player = PlayerSettings.load(configManager);
        DirectorSettings defaults = DirectorSettings.defaults();
        Double fadeOutSeconds = configManager == null
                ? null
                : configManager.getConfig(MusicConfigDefaults.Audio.PLAYBACK_FADE_OUT_DURATION);
        FadeInDuration fadeIn = FadeInDuration.load(configManager);
        Double combatWaitSeconds = configManager == null
                ? null
                : configManager.getConfig(MusicConfigDefaults.CombatDetection.GENERATION_WAIT_SECONDS);
        Double minPlaySeconds = CombatMinPlay.loadSeconds(configManager);
        Integer loopCap = configManager == null
                ? null
                : configManager.getConfig(MusicConfigDefaults.CombatDetection.LOOP_CAP);
        Double reentrySeconds = configManager == null
                ? null
                : configManager.getConfig(MusicConfigDefaults.CombatDetection.REENTRY_COOLDOWN_SECONDS);
        Double marathonSeconds = configManager == null
                ? null
                : configManager.getConfig(MusicConfigDefaults.CombatDetection.MARATHON_SECONDS);
        Double marathonBreatherSeconds = configManager == null
                ? null
                : configManager.getConfig(MusicConfigDefaults.CombatDetection.MARATHON_BREATHER_SECONDS);
        return new DirectorSettings(
                player.musicFrequency(),
                player.trackLength(),
                player.generationFrequency(),
                defaults.softTriggerRoll(),
                defaults.vignetteChance(),
                defaults.ambientNudgeChance(),
                defaults.warmupMillis(),
                FadeOutDuration.toMillis(fadeOutSeconds),
                CombatGenerationWait.toMillis(combatWaitSeconds),
                CombatLoopLimits.minPlayMillis(minPlaySeconds),
                CombatLoopLimits.loopCap(loopCap),
                CombatLoopLimits.reentryCooldownMillis(reentrySeconds),
                CombatLoopLimits.marathonMillis(marathonSeconds),
                CombatLoopLimits.marathonBreatherMillis(marathonBreatherSeconds),
                fadeIn.autoFade() ? DirectorSettings.AUTO_FADE_IN_MILLIS : fadeIn.millis());
    }

    static CombatIntensity combatIntensity(IConfigurationManager configManager) {
        return CombatIntensity.parse(PlayerSettings.load(configManager).combatIntensity())
                .orElse(CombatIntensity.DEFAULT);
    }

    private void logSystemStatus() {
        LOGGER.info("=== System Status ===");
        LOGGER.info("Initialized: {}", isInitialized);
        LOGGER.info("Event Bus Active: {}", eventBus != null && !isShutdown);
        LOGGER.info("Configuration Available: {}", configManager != null);
        LOGGER.info("Director State: {}", director != null ? director.state() : null);
        LOGGER.info("Generation: {}", generation != null ? generation.availability() : null);
        LOGGER.info("Debug Logging: {}", isDebugLoggingEnabled());
        LOGGER.info("====================");
    }

    /**
     * Builds and starts the production library from YAML {@code library.max_cache_mb}.
     *
     * @param configManager YAML configuration, or null for the default cap
     * @param tracksDirectory tracks directory
     * @return started local library
     */
    static LocalTrackLibrary startProductionLibrary(IConfigurationManager configManager, Path tracksDirectory) {
        int maxCacheMb = LocalTrackLibrary.DEFAULT_MAX_CACHE_MB;
        try {
            if (configManager != null) {
                Integer configured = configManager.getConfig(MusicConfigDefaults.Library.MAX_CACHE_MB);
                if (configured != null) {
                    maxCacheMb = configured;
                }
            }
        } catch (RuntimeException ex) {
            LOGGER.warn("library.max_cache_mb could not be read; using default {}", maxCacheMb);
        }
        LocalTrackLibrary localLibrary = new LocalTrackLibrary(tracksDirectory, maxCacheMb);
        localLibrary.start();
        return localLibrary;
    }

    private void persistLibrarySessionOnce() {
        if (!(library instanceof LocalTrackLibrary localLibrary) || librarySessionEnded) {
            return;
        }
        librarySessionEnded = true;
        libraryDiskExecutor().execute(() -> {
            try {
                localLibrary.endSession();
            } catch (RuntimeException ex) {
                LOGGER.error("Could not persist library session: {}", ex.getMessage(), ex);
            }
        });
    }

    private void resumeLibraryScanIfNeeded() {
        if (!(library instanceof LocalTrackLibrary localLibrary) || !librarySessionEnded) {
            return;
        }
        librarySessionEnded = false;
        libraryDiskExecutor().execute(localLibrary::start);
    }

    /**
     * Waits for queued library persist or restart work. Tests use this so
     * assertions do not race the disk thread.
     */
    synchronized void awaitLibraryDiskWork() {
        ExecutorService executor = libraryDiskExecutor;
        if (executor == null) {
            return;
        }
        try {
            executor.submit(() -> Boolean.TRUE).get(5L, TimeUnit.SECONDS);
        } catch (Exception ex) {
            LOGGER.error("Library disk work did not finish: {}", ex.getMessage(), ex);
        }
    }

    private synchronized ExecutorService libraryDiskExecutor() {
        if (libraryDiskExecutor == null) {
            libraryDiskExecutor = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "aimbient-library-session");
                thread.setDaemon(true);
                return thread;
            });
        }
        return libraryDiskExecutor;
    }

    private synchronized void shutdownLibraryDiskExecutor() {
        ExecutorService executor = libraryDiskExecutor;
        if (executor == null) {
            return;
        }
        executor.shutdownNow();
        try {
            if (!executor.awaitTermination(5L, TimeUnit.SECONDS)) {
                LOGGER.error("Library disk executor did not stop within 5 seconds");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            LOGGER.error("Interrupted while waiting for library disk executor to stop");
        }
        libraryDiskExecutor = null;
    }

    private void closePlayback() {
        if (audio instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ex) {
                LOGGER.error("Could not close playback: {}", ex.getMessage(), ex);
            }
        }
    }

    private void closeLibrary() {
        if (library instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ex) {
                LOGGER.error("Could not close library: {}", ex.getMessage(), ex);
            }
        }
    }

    private boolean isDebugLoggingEnabled() {
        try {
            return configManager != null
                    && Boolean.TRUE.equals(configManager.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING));
        } catch (RuntimeException e) {
            return false;
        }
    }

    public IMusicEventBus getEventBus() {
        return eventBus;
    }

    public IConfigurationManager getConfigManager() {
        return configManager;
    }

    public MusicDirector getDirector() {
        return director;
    }

    public Clock clock() {
        return clock;
    }

    public GenerationPort generation() {
        return generation;
    }

    /**
     * Library port used by the director. Production wiring returns
     * {@link LocalTrackLibrary}.
     *
     * @return track library port
     */
    public TrackLibraryPort library() {
        return library;
    }

    /**
     * Whether the player toggle currently allows AImbient Music.
     * Missing or invalid YAML means on. A null config manager means on.
     *
     * @return true when playback, selection, and generation may run
     */
    public boolean playerEnabled() {
        if (configManager != null) {
            playerEnabledState = PlayerSettings.load(configManager).enabled();
        }
        return playerEnabledState;
    }

    /**
     * Flips {@code music_system.player_settings.enabled} and applies the new
     * state immediately. Off fades the current track over 2 s. On resumes
     * through the director's normal path with no forced replay.
     *
     * @return true when AImbient Music is on after the toggle
     */
    public boolean togglePlayerEnabled() {
        boolean next = !playerEnabled();
        applyPlayerEnabled(next);
        return next;
    }

    /**
     * Flags the snapshot's current track and skips it. Guard, nothing-playing,
     * loading, cooldown, and toggled-off cases write no flag.
     *
     * @return wait, nothing, flagged, or ignored
     */
    public FlagSkipResult flagAndSkip() {
        if (director == null || !isInitialized) {
            return FlagSkipResult.IGNORED;
        }
        if (director.flagSkipGuardActive()) {
            return FlagSkipResult.WAIT;
        }
        if (!playerEnabled()
                || director.state() == MusicDirectorState.LOADING_OR_GENERATING
                || director.state() == MusicDirectorState.COOLDOWN
                || director.state() == MusicDirectorState.IDLE
                || !director.snapshotPlaying()) {
            return FlagSkipResult.NOTHING;
        }
        String trackId = director.snapshotTrackId();
        String sha256 = library == null ? "" : library.sha256Of(trackId).orElse("");
        if (flaggedStore != null) {
            flaggedStore.flag(trackId, sha256);
        } else {
            flaggedIndex.flag(trackId, sha256);
        }
        if (library != null) {
            library.setFlaggedTracks(flaggedIndex);
        }
        if (productionRuntime != null) {
            productionRuntime.reportHostedFlag(trackId);
        }
        if (!director.skipPlayingTrack()) {
            return FlagSkipResult.NOTHING;
        }
        return FlagSkipResult.FLAGGED;
    }

    /**
     * Outcome of {@link #flagAndSkip()}.
     */
    public enum FlagSkipResult {
        IGNORED,
        WAIT,
        NOTHING,
        FLAGGED
    }

    /**
     * Takes a pending all-flagged actionbar notice.
     *
     * @return true when the toast should be posted
     */
    public boolean consumeAllFlaggedToast() {
        return director != null && director.consumeAllFlaggedToast();
    }

    /**
     * Reloads flagged tracks from disk. Tests use this after editing the file.
     */
    public void reloadFlaggedTracks() {
        if (flaggedStore != null) {
            flaggedStore.reload();
            if (library != null) {
                library.setFlaggedTracks(flaggedIndex);
            }
        }
    }

    /**
     * Waits for queued flag-file writes. Tests use this so assertions do not
     * race the disk thread.
     */
    public void awaitFlagWrites() {
        awaitLibraryDiskWork();
    }

    /**
     * Waits for a queued hosted flag report. Tests use this so assertions do
     * not race the remote executor.
     */
    public void awaitFlagReports() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            if (productionRuntime == null || productionRuntime.hostedFlagReportsIdle()) {
                return;
            }
            try {
                Thread.sleep(10L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    FlaggedTracksStore flaggedTracksStore() {
        return flaggedStore;
    }

    FlaggedTrackIndex flaggedTrackIndex() {
        return flaggedIndex;
    }

    /**
     * Saves the player toggle and applies it to the director.
     *
     * @param enabled true to turn AImbient Music on
     */
    public void applyPlayerEnabled(boolean enabled) {
        playerEnabledState = enabled;
        if (configManager != null) {
            PlayerSettings.writeEnabled(configManager, enabled);
            playerEnabledState = PlayerSettings.load(configManager).enabled();
        }
        if (director != null) {
            director.applyPlayerEnabled(playerEnabledState);
        }
    }

    /**
     * True when AImbient has an on-disk track or a catalog candidate it can
     * download. Generation availability alone does not claim playback. Empty
     * libraries release vanilla-music suppression.
     *
     * @return whether music ownership should stay claimed
     */
    public boolean hasPlayableMusic() {
        if (productionRuntime != null) {
            return productionRuntime.hasPlayableMusic();
        }
        if (library instanceof LocalTrackLibrary localLibrary) {
            return !localLibrary.indexedTracks().isEmpty();
        }
        return library != null;
    }

    /**
     * Compact mode/status line for the status screen.
     *
     * @return player-facing mode line
     */
    public String statusModeLine() {
        if (productionRuntime != null) {
            return productionRuntime.modeLine();
        }
        return "Mode: Hosted (Creator-Funded Catalog)";
    }

    /**
     * Live hosted account snapshot from the current runtime. Reading this
     * makes no network request. With no runtime, the snapshot is unauthenticated.
     *
     * @return current hosted account snapshot
     */
    public HostedAccountSnapshot hostedAccountSnapshot() {
        if (productionRuntime != null) {
            return productionRuntime.hostedAccountSnapshot();
        }
        return HostedAccountSnapshot.unauthenticated();
    }

    /**
     * Whether BYOK generation is currently at the rolling-hour cap.
     *
     * @return true when another BYOK request now would be refused
     */
    public boolean byokGenerationCapped() {
        return productionRuntime != null && productionRuntime.byokGenerationCapped();
    }

    /**
     * Whether BYOK generation is paused for the rest of this session.
     *
     * @return true when the consecutive-failure breaker or an auth pause tripped
     */
    public boolean byokGenerationPaused() {
        return productionRuntime != null && productionRuntime.byokGenerationPaused();
    }

    /**
     * Whether Hosted generation is currently inside a {@code 429 Retry-After}
     * window.
     *
     * @return true when Hosted generate is rate limited
     */
    public boolean hostedRateLimited() {
        return productionRuntime != null && productionRuntime.hostedRateLimited();
    }

    /**
     * Whether Hosted generation is currently refused by the monthly spend cap.
     *
     * @return true when Hosted generate returned {@code 402 spend_cap_reached}
     */
    public boolean hostedSpendCapReached() {
        return productionRuntime != null && productionRuntime.hostedSpendCapReached();
    }

    /**
     * Game-session error memory for once-per-session client notices.
     *
     * @return hub, or null when production wiring is absent
     */
    public SessionErrorHub sessionErrors() {
        return productionRuntime == null ? null : productionRuntime.sessionErrors();
    }

    /**
     * Observes Library Pass catalog use for the shared session notice hub.
     */
    public void observeLibraryPassNotice() {
        if (productionRuntime != null) {
            productionRuntime.observeLibraryPassNotice();
        }
    }

    /**
     * True when Hosted mode still needs the one-time Free Music Pack consent.
     *
     * @return whether pack downloads stay blocked until the player chooses
     */
    public boolean needsFreePackDownloadConsent() {
        return productionRuntime != null && productionRuntime.needsFreePackDownloadConsent();
    }

    /**
     * Records accepted Free Music Pack download consent and starts Hosted
     * catalog work for the current session.
     */
    public void acceptFreePackDownload() {
        sessionLock.lock();
        try {
            if (productionRuntime == null) {
                return;
            }
            productionRuntime.acceptFreePackDownload();
            rebindDirectorIfPortsChanged();
        } finally {
            sessionLock.unlock();
        }
    }

    /**
     * Records declined Free Music Pack download consent and falls back to
     * {@code LOCAL_ONLY} so no runtime file download begins.
     */
    public void declineFreePackDownload() {
        sessionLock.lock();
        try {
            if (productionRuntime == null) {
                return;
            }
            productionRuntime.declineFreePackDownload();
            rebindDirectorIfPortsChanged();
        } finally {
            sessionLock.unlock();
        }
    }

    ProductionMusicRuntime productionRuntime() {
        return productionRuntime;
    }

    static void overrideConfigDirectoryForTests(Path configDirectory) {
        configDirectoryOverride = configDirectory;
    }

    static synchronized void resetInstanceForTests() {
        if (instance != null) {
            instance.shutdown();
            instance = null;
        }
        configDirectoryOverride = null;
    }

    private void rebindDirectorIfPortsChanged() {
        if (productionRuntime == null) {
            return;
        }
        TrackLibraryPort nextLibrary = productionRuntime.library();
        GenerationPort nextGeneration = productionRuntime.generation();
        if (nextLibrary == library && nextGeneration == generation) {
            return;
        }
        library = nextLibrary;
        library.setFlaggedTracks(flaggedIndex);
        generation = nextGeneration;
        director = new MusicDirector(
                clock,
                random,
                library,
                audio,
                generation,
                directorSettings(configManager),
                combatIntensity(configManager));
    }

    /**
     * Playback port used by the director. Production wiring returns the
     * client-installed OpenAL engine.
     *
     * @return audio playback port
     */
    public AudioPlaybackPort audio() {
        return audio;
    }

    public boolean isInitialized() {
        return isInitialized;
    }

    public boolean isShutdown() {
        return isShutdown;
    }
}
