package com.kerkfleet.aimbientmusic;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.eventbus.ForgeEventBusAdapter;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.ContextTickEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameStateGatherer;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.AudioEngine;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.FileManager;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.HttpServerConnector;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.LocalFixtureServerConnector;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.LocalTrackFileManager;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.MinecraftAudioEngine;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.ServerConnector;
import com.kerkfleet.aimbientmusic.processing.context.ContextBuilder;
import com.kerkfleet.aimbientmusic.processing.context.ContextComparator;
import com.kerkfleet.aimbientmusic.processing.context.IContextBuilder;
import com.kerkfleet.aimbientmusic.processing.context.IContextComparator;
import com.kerkfleet.aimbientmusic.processing.context.IContextGatherer;
import com.kerkfleet.aimbientmusic.processing.context.ModernContextGatherer;
import com.kerkfleet.aimbientmusic.processing.pipeline.MusicAlgorithmPipeline;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineExecutionResult;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.processing.stages.AudioProcessingStage;
import com.kerkfleet.aimbientmusic.processing.stages.ContextValidationStage;
import com.kerkfleet.aimbientmusic.processing.stages.CooldownCheckStage;
import com.kerkfleet.aimbientmusic.processing.stages.DebounceFilterStage;
import com.kerkfleet.aimbientmusic.processing.stages.ProbabilityRollStage;
import com.kerkfleet.aimbientmusic.processing.stages.StateValidationStage;
import com.kerkfleet.aimbientmusic.processing.stages.TrackSelectionStage;
import com.kerkfleet.aimbientmusic.processing.stages.TriggerDetectionStage;
import com.kerkfleet.aimbientmusic.state.ContextStateManager;
import com.kerkfleet.aimbientmusic.state.IContextStateManager;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;
import com.kerkfleet.aimbientmusic.state.MusicStateManager;
import com.kerkfleet.aimbientmusic.state.PipelineCompletionHandler;
import com.kerkfleet.aimbientmusic.state.StateTransitionValidator;
import com.kerkfleet.aimbientmusic.state.TriggerDetectedStateHandler;
import com.kerkfleet.aimbientmusic.strategy.cooldown.AdaptiveCooldownStrategy;
import com.kerkfleet.aimbientmusic.strategy.cooldown.ICooldownStrategy;
import com.kerkfleet.aimbientmusic.strategy.probability.AdaptiveProbabilityStrategy;
import com.kerkfleet.aimbientmusic.strategy.probability.IProbabilityStrategy;
import com.kerkfleet.aimbientmusic.strategy.selection.ITrackSelectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.selection.SimilarityBasedTrackSelector;
import com.kerkfleet.aimbientmusic.strategy.triggers.CompositeTriggerDetector;
import com.kerkfleet.aimbientmusic.strategy.context.ActivityDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.BiomeCategorizationStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.CombatDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.HeightBandStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.UndergroundDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.debouncing.DebounceStrategyManager;
import com.kerkfleet.aimbientmusic.strategy.validation.BasicContextValidationStrategy;
import com.kerkfleet.aimbientmusic.strategy.validation.IContextValidationStrategy;

/**
 * Central manager for the AImbient Music system.
 * 
 * This class orchestrates all components of the music system:
 * - Event bus for inter-layer communication
 * - Configuration management
 * - Pipeline execution
 * - Context gathering
 * - Stage registration
 * 
 * Follows the 5-layer architecture and ensures proper initialization,
 * execution, and cleanup of all system components.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class MusicSystemManager {

    private static final Logger LOGGER = LogManager.getLogger(MusicSystemManager.class);

    /** Defaults bundled in the mod jar. Not a source-tree path. */
    static final String DEFAULTS_RESOURCE = "/music-config-defaults.yml";

    private static final Path CONFIG_DIRECTORY = Paths.get("config");
    private static final Path USER_CONFIG_FILE = CONFIG_DIRECTORY.resolve("aimbient-music.yml");
    private static final Path TRACKS_DIRECTORY = CONFIG_DIRECTORY.resolve("aimbient-music").resolve("tracks");

    // Core system components
    private final IMusicEventBus eventBus;
    private final IConfigurationManager configManager;
    private final MusicAlgorithmPipeline pipeline;
    private final IContextGatherer contextGatherer;

    // State layer components
    private final IContextStateManager contextStateManager;
    private final IMusicStateManager musicStateManager;

    // Local playback. One cooldown clock and one library are shared by the stages that need them.
    private final ICooldownStrategy cooldownStrategy;
    private final AudioEngine audioEngine;
    private final ServerConnector serverConnector;

    // System state
    private volatile boolean isInitialized = false;
    private volatile boolean isShutdown = false;
    private final AtomicBoolean evaluationInProgress = new AtomicBoolean(false);

    // Singleton instance
    private static MusicSystemManager instance;

    // Installed by client startup before getInstance(). Dedicated servers never set this.
    private static volatile IGameStateGathererFactory gameStateGathererFactory;

    /**
     * Private constructor - use getInstance() to access.
     */
    private MusicSystemManager() {
        LOGGER.info("=== AImbient Music System Initialization Started ===");

        try {
            // 1. Initialize Event Bus (Foundation Layer)
            LOGGER.info("[1/5] Initializing event bus...");
            this.eventBus = new ForgeEventBusAdapter();
            LOGGER.info("✓ Event bus initialized successfully");

            // 2. Initialize Configuration System (Configuration Layer)
            LOGGER.info("[2/5] Initializing configuration system...");
            this.configManager = initializeConfiguration();
            LOGGER.info("✓ Configuration system initialized successfully");

            // 3. Initialize Context Gathering (Processing Layer + Client Layer)
            LOGGER.info("[3/7] Initializing context gathering system...");
            this.contextGatherer = initializeContextGatherer();
            LOGGER.info("✓ Context gathering system initialized successfully");

            // 4. Initialize State Layer (State management and transitions)
            LOGGER.info("[4/7] Initializing state layer...");
            this.contextStateManager = new ContextStateManager(configManager);
            LOGGER.info("✓ Context state manager initialized");

            StateTransitionValidator stateValidator = new StateTransitionValidator();
            this.musicStateManager = new MusicStateManager(eventBus, stateValidator, configManager);
            LOGGER.info("✓ Music state manager initialized (initial state: {})",
                    musicStateManager.getCurrentState());

            // 5. Initialize Pipeline (Processing Layer)
            LOGGER.info("[5/7] Initializing music algorithm pipeline...");
            this.pipeline = new MusicAlgorithmPipeline(eventBus, configManager);

            // Set state manager in pipeline for stage access
            pipeline.setStateManager(musicStateManager);
            LOGGER.debug("✓ State manager set in pipeline");

            this.cooldownStrategy = new AdaptiveCooldownStrategy(configManager);
            this.audioEngine = new MinecraftAudioEngine();
            this.serverConnector = connectorForSettings();
            LOGGER.debug("✓ Server connector, track library clock, and audio engine created");

            registerPipelineStages();
            LOGGER.info("✓ Pipeline initialized with {} stage(s)", pipeline.getStageCount());

            // 6. Register State Event Handlers
            LOGGER.info("[6/7] Registering state event handlers...");
            registerStateEventHandlers();
            LOGGER.info("✓ State event handlers registered");

            // 7. Register System Event Handlers
            LOGGER.info("[7/7] Registering system event handlers...");
            registerEventHandlers();
            LOGGER.info("✓ Event handlers registered successfully");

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
     * Creates it if it doesn't exist yet.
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
     * Installs the client gatherer factory. Client setup calls this before
     * {@link #getInstance()}. Dedicated servers never call it.
     *
     * @param factory factory that builds the client game-state gatherer
     */
    public static void installGameStateGathererFactory(IGameStateGathererFactory factory) {
        gameStateGathererFactory = factory;
    }

    /**
     * Initializes the configuration system.
     * Creates config file from defaults if it doesn't exist.
     */
    private IConfigurationManager initializeConfiguration() {
        try {
            // Get config directory path
            Path configFile = USER_CONFIG_FILE;
            Path defaultsFile = classpathDefaultsFile();

            LOGGER.debug("Config file path: {}", configFile.toAbsolutePath());
            LOGGER.debug("Defaults loaded from classpath resource {}", DEFAULTS_RESOURCE);

            // Create configuration manager (will auto-create config from defaults if
            // needed)
            YamlConfigurationManager manager = new YamlConfigurationManager(
                    configFile,
                    defaultsFile,
                    eventBus);

            // Log configuration status
            boolean debugEnabled = manager.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING);
            LOGGER.info("Debug logging: {}", debugEnabled ? "ENABLED" : "DISABLED");

            boolean disableVanilla = manager.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC);
            LOGGER.info("Vanilla music override: {}", disableVanilla ? "ENABLED" : "DISABLED");

            return manager;

        } catch (Exception e) {
            LOGGER.error("Failed to initialize configuration system", e);
            throw new RuntimeException("Configuration initialization failed", e);
        }
    }

    /**
     * Initializes the context gathering system.
     * Sets up the full chain: GameStateGatherer → ContextBuilder → ContextGatherer
     */
    private IContextGatherer initializeContextGatherer() {
        try {
            IGameStateGathererFactory factory = gameStateGathererFactory;
            if (factory == null) {
                throw new IllegalStateException("Client game-state gatherer factory is not installed");
            }

            // Create game state gatherer (client package supplies the Minecraft implementation)
            IGameStateGatherer gameStateGatherer = factory.create(configManager);
            LOGGER.debug("✓ Game state gatherer created");

            // Create strategy implementations (Strategy Layer)
            HeightBandStrategy heightBandStrategy = new HeightBandStrategy(configManager);
            UndergroundDetectionStrategy undergroundStrategy = new UndergroundDetectionStrategy(configManager);
            BiomeCategorizationStrategy biomeStrategy = new BiomeCategorizationStrategy(configManager);
            CombatDetectionStrategy combatStrategy = new CombatDetectionStrategy(configManager);
            ActivityDetectionStrategy activityStrategy = new ActivityDetectionStrategy();
            LOGGER.debug("✓ Context interpretation strategies created");

            // Create context builder (Processing Layer - interprets raw data)
            IContextBuilder contextBuilder = new ContextBuilder(
                    heightBandStrategy,
                    undergroundStrategy,
                    biomeStrategy,
                    combatStrategy,
                    activityStrategy,
                    configManager);
            LOGGER.debug("✓ ContextBuilder created");

            // Create modern context gatherer (ties everything together)
            ModernContextGatherer gatherer = new ModernContextGatherer(gameStateGatherer, contextBuilder);
            LOGGER.debug("✓ ModernContextGatherer created");

            return gatherer;

        } catch (Exception e) {
            LOGGER.error("Failed to initialize context gatherer", e);
            throw new RuntimeException("Context gatherer initialization failed", e);
        }
    }

    /**
     * Registers the eight algorithm stages once, in order.
     * Stages 1 and 2 keep their existing constructors. Stages 3–8 are added here
     * and are not registered again.
     */
    private void registerPipelineStages() {
        try {
            // Create validation strategy (Strategy Layer)
            IContextValidationStrategy validationStrategy = new BasicContextValidationStrategy(configManager);
            LOGGER.debug("✓ BasicContextValidationStrategy created");

            // Create and register Stage 1: Context Validation
            ContextValidationStage stage1 = new ContextValidationStage(validationStrategy);
            pipeline.registerStage(stage1);
            LOGGER.info("✓ Stage 1 (Context Validation) registered");

            // Create context comparator for debouncing (Processing Layer)
            IContextComparator contextComparator = new ContextComparator(configManager);
            LOGGER.debug("✓ ContextComparator created");

            // Create and register Stage 2: Debounce Filter (with state management)
            DebounceStrategyManager debounceStrategyManager = new DebounceStrategyManager(configManager);
            DebounceFilterStage stage2 = new DebounceFilterStage(
                    contextComparator, debounceStrategyManager, contextStateManager);
            pipeline.registerStage(stage2);
            LOGGER.info("✓ Stage 2 (Debounce Filter) registered with state management");

            CompositeTriggerDetector triggerDetector = new CompositeTriggerDetector(configManager);
            pipeline.registerStage(new TriggerDetectionStage(triggerDetector));
            LOGGER.info("✓ Stage 3 (Trigger Detection) registered");

            pipeline.registerStage(new StateValidationStage());
            LOGGER.info("✓ Stage 4 (State Validation) registered");

            pipeline.registerStage(new CooldownCheckStage(cooldownStrategy));
            LOGGER.info("✓ Stage 5 (Cooldown Check) registered");

            IProbabilityStrategy probabilityStrategy = new AdaptiveProbabilityStrategy(configManager);
            pipeline.registerStage(new ProbabilityRollStage(
                    probabilityStrategy, cooldownStrategy, contextStateManager));
            LOGGER.info("✓ Stage 6 (Probability Roll) registered");

            ITrackSelectionStrategy selectionStrategy = new SimilarityBasedTrackSelector(configManager);
            FileManager fileManager = localTrackLibrary();
            pipeline.registerStage(new LibraryTrackSelectionStage(selectionStrategy, fileManager));
            LOGGER.info("✓ Stage 7 (Track Selection) registered");

            pipeline.registerStage(new AudioProcessingStage(
                    serverConnector, fileManager, audioEngine, selectionStrategy, cooldownStrategy));
            LOGGER.info("✓ Stage 8 (Audio Processing) registered");

            LOGGER.debug("Pipeline stage registration complete");

        } catch (RuntimeException e) {
            LOGGER.error("Failed to register pipeline stages", e);
            throw new RuntimeException("Pipeline stage registration failed", e);
        }
    }

    /**
     * Registers event handlers for system-wide events.
     */
    private void registerEventHandlers() {
        // Listen for pipeline stage completion events
        eventBus.subscribe(PipelineStageCompletedEvent.class, new EventHandler<PipelineStageCompletedEvent>() {
            @Override
            public void handle(PipelineStageCompletedEvent event) {
                if (isDebugLoggingEnabled()) {
                    LOGGER.debug("Pipeline stage completed: {} - Success: {} - Duration: {}ms",
                            event.getStageName(),
                            event.isSuccessful(),
                            event.getProcessingTimeMs());

                    if (event.getMessage() != null) {
                        LOGGER.debug("  Message: {}", event.getMessage());
                    }
                }
            }

            @Override
            public int getPriority() {
                return 0; // Normal priority
            }

            @Override
            public boolean isAsync() {
                return false;
            }
        });

        // Listen for pipeline error events
        eventBus.subscribe(PipelineErrorEvent.class, new PipelineErrorLogger());

        LOGGER.debug("Event handlers registered: {} total handlers", 2);
    }

    /**
     * Registers state event handlers for state layer functionality.
     */
    private void registerStateEventHandlers() {
        // Listen for pipeline completion events to manage context resets
        PipelineCompletionHandler completionHandler = new PipelineCompletionHandler(
                musicStateManager, contextStateManager, configManager, eventBus);
        eventBus.subscribe(com.kerkfleet.aimbientmusic.foundation.events.PipelineExecutionCompletedEvent.class,
                completionHandler);
        LOGGER.debug("✓ PipelineCompletionHandler registered");

        // Listen for trigger detection events to manage state transitions
        TriggerDetectedStateHandler triggerHandler = new TriggerDetectedStateHandler(
                musicStateManager, eventBus);
        eventBus.subscribe(com.kerkfleet.aimbientmusic.foundation.events.TriggerDetectedEvent.class,
                triggerHandler);
        LOGGER.debug("✓ TriggerDetectedStateHandler registered");

        LOGGER.debug("State event handlers registered: {} total handlers", 2);
    }

    /**
     * Processes a game tick - called by ClientEvents.
     * This is the main entry point for the music system's periodic execution.
     */
    public void onGameTick() {
        if (!isInitialized || isShutdown) {
            return;
        }

        boolean gateHeld = false;
        try {
            // A missing player or level must not crash. Stop local audio and leave playing.
            if (!contextGatherer.isContextAvailable()) {
                onClientSessionEnded();
                leavePlayingIfPlaybackEnded();
                if (isDebugLoggingEnabled()) {
                    LOGGER.debug("Context not available - skipping tick");
                }
                return;
            }

            leavePlayingIfPlaybackEnded();
            returnToMonitoringIfCooldownElapsed();

            MusicState state = musicStateManager.getCurrentState();
            if (!acceptsTick(state)) {
                if (isDebugLoggingEnabled()) {
                    LOGGER.debug("Skipping tick; state {} is not idle", state);
                }
                return;
            }
            if (pipeline.isRunning() || !evaluationInProgress.compareAndSet(false, true)) {
                if (isDebugLoggingEnabled()) {
                    LOGGER.debug("Skipping tick; an evaluation is already in progress");
                }
                return;
            }
            gateHeld = true;

            // Gather current game context
            if (isDebugLoggingEnabled()) {
                LOGGER.debug("=== Context Tick Processing ===");
            }

            IGameContext context = contextGatherer.gatherContext();

            if (isDebugLoggingEnabled()) {
                LOGGER.debug("Context gathered - Hash: {}", context.getContextHash());
                LOGGER.debug("Biome: {}, Time: {}, Dimension: {}",
                        context.getBiomeCategory(),
                        context.getTimeOfDay(),
                        context.getDimension());
            }

            // Publish context tick event (tick number will be set by Minecraft level)
            ContextTickEvent tickEvent = new ContextTickEvent(context, System.currentTimeMillis());
            eventBus.publish(tickEvent);

            // Execute pipeline asynchronously
            if (isDebugLoggingEnabled()) {
                LOGGER.debug("Starting pipeline execution for context tick");
            }

            CompletableFuture<PipelineExecutionResult> execution = pipeline.executeAsync(context);

            // Handle result asynchronously. The gate stays closed until this run finishes
            // so a second client subscription cannot start another evaluation.
            execution.whenComplete((result, throwable) -> {
                evaluationInProgress.set(false);
                if (throwable != null) {
                    LOGGER.error("Unexpected error in pipeline result handling", throwable);
                    return;
                }
                if (result == null) {
                    return;
                }
                if (result.isSuccess()) {
                    if (isDebugLoggingEnabled()) {
                        LOGGER.debug("✓ Pipeline execution successful ({}ms)", result.getExecutionTimeMs());
                    }
                } else if (result.isStopped()) {
                    if (isDebugLoggingEnabled()) {
                        LOGGER.debug("Pipeline stopped: {}", result.getMessage());
                    }
                } else if (result.isError()) {
                    LOGGER.warn("Pipeline execution error: {}", result.getMessage());
                    result.getCause().ifPresent(cause -> {
                        LOGGER.warn("Exception details:", cause);
                    });
                }
            });

        } catch (Exception e) {
            if (gateHeld) {
                evaluationInProgress.set(false);
            }
            LOGGER.error("Error during game tick processing", e);
            // Don't propagate - we want the mod to keep running even if one tick fails
        }
    }

    /**
     * Logout or world leave. Stops this mod's clip and cancels an in-flight
     * {@code generateTrack}. Client session-end events call this directly.
     * A tick with no player or level calls it as well.
     */
    public void onClientSessionEnded() {
        stopClipAndCancelGeneration(audioEngine, serverConnector);
    }

    /**
     * Stops the clip and cancels generation. Null collaborators are ignored.
     *
     * @param audioEngine     engine whose clip should stop
     * @param serverConnector connector whose in-flight generateTrack should cancel
     */
    static void stopClipAndCancelGeneration(AudioEngine audioEngine, ServerConnector serverConnector) {
        if (audioEngine != null) {
            try {
                audioEngine.suppressPlayback();
                CompletableFuture<Void> stopped = audioEngine.stop();
                if (stopped != null) {
                    stopped.join();
                }
            } catch (RuntimeException ex) {
                LOGGER.error("Could not stop audio after leaving the world: {}", ex.getMessage(), ex);
            }
        }
        if (serverConnector == null) {
            return;
        }
        try {
            CompletableFuture<Boolean> cancelled = serverConnector.cancelGeneration("session-end");
            if (cancelled != null) {
                cancelled.join();
            }
        } catch (RuntimeException ex) {
            LOGGER.error("Could not cancel track generation after leaving the world: {}",
                    ex.getMessage(), ex);
        }
    }

    /**
     * Shuts down the music system and releases all resources.
     * Should be called when the mod is unloading.
     */
    public void shutdown() {
        if (isShutdown) {
            return;
        }

        LOGGER.info("=== AImbient Music System Shutdown Started ===");

        try {
            shutdownAudioEngine();
            closeServerConnector();

            // Shutdown pipeline first
            if (pipeline != null) {
                LOGGER.info("Shutting down pipeline...");
                pipeline.shutdown();
                LOGGER.info("✓ Pipeline shutdown complete");
            }

            // Shutdown event bus
            if (eventBus != null) {
                LOGGER.info("Shutting down event bus...");
                eventBus.shutdown();
                LOGGER.info("✓ Event bus shutdown complete");
            }

            // Configuration manager cleanup (if needed)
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
     * True for monitoring and cooldown waiting. Every other state skips the tick.
     *
     * @param state current music state, possibly null
     * @return true when a new evaluation may start
     */
    static boolean acceptsTick(MusicState state) {
        return state == MusicState.IDLE_MONITORING || state == MusicState.IDLE_COOLDOWN_WAITING;
    }

    /**
     * Chooses the idle state after the engine reports that playback has ended.
     * A running engine stays in the playing state. A passed cooldown deadline
     * returns to monitoring; an open window returns to cooldown waiting.
     *
     * @param state           current state
     * @param enginePlaying   true while the audio engine is still playing
     * @param deadlinePassed  true when the cooldown deadline has passed
     * @return the state to enter, or null to stay put
     */
    static MusicState stateAfterPlayback(MusicState state, boolean enginePlaying, boolean deadlinePassed) {
        if (state == null || !state.isPlaying() || enginePlaying) {
            return null;
        }
        return deadlinePassed ? MusicState.IDLE_MONITORING : MusicState.IDLE_COOLDOWN_WAITING;
    }

    /**
     * Returns monitoring once cooldown waiting has reached its deadline.
     *
     * @param state          current state
     * @param deadlinePassed true when the cooldown deadline has passed
     * @return monitoring, or null when the machine should stay where it is
     */
    static MusicState stateAfterCooldownDeadline(MusicState state, boolean deadlinePassed) {
        if (state == MusicState.IDLE_COOLDOWN_WAITING && deadlinePassed) {
            return MusicState.IDLE_MONITORING;
        }
        return null;
    }

    private FileManager localTrackLibrary() {
        try {
            Files.createDirectories(TRACKS_DIRECTORY);
        } catch (IOException ex) {
            LOGGER.warn("Could not create local tracks directory {}: {}",
                    TRACKS_DIRECTORY, ex.getMessage());
        }
        return new LocalTrackFileManager(TRACKS_DIRECTORY);
    }

    private void leavePlayingIfPlaybackEnded() {
        MusicState next = stateAfterPlayback(
                musicStateManager.getCurrentState(), engineStillPlaying(), cooldownDeadlinePassed());
        if (next == null) {
            return;
        }
        boolean moved = musicStateManager.transitionTo(next, "Playback ended");
        if (!moved) {
            LOGGER.warn("Could not leave playing state for {}", next);
        }
    }

    private void returnToMonitoringIfCooldownElapsed() {
        MusicState next = stateAfterCooldownDeadline(
                musicStateManager.getCurrentState(), cooldownDeadlinePassed());
        if (next == null) {
            return;
        }
        boolean moved = musicStateManager.transitionTo(next, "Cooldown deadline passed");
        if (!moved) {
            LOGGER.warn("Could not return from cooldown waiting to monitoring");
        }
    }

    private boolean engineStillPlaying() {
        if (audioEngine == null) {
            return false;
        }
        try {
            return audioEngine.isPlaying();
        } catch (RuntimeException ex) {
            LOGGER.error("Could not read audio engine: {}", ex.getMessage(), ex);
            return false;
        }
    }

    private boolean cooldownDeadlinePassed() {
        if (cooldownStrategy == null) {
            return true;
        }
        try {
            return cooldownStrategy.hasCooldownDeadlinePassed();
        } catch (RuntimeException ex) {
            LOGGER.error("Could not read cooldown deadline: {}", ex.getMessage(), ex);
            return false;
        }
    }

    private void shutdownAudioEngine() {
        if (audioEngine == null) {
            return;
        }
        try {
            LOGGER.info("Shutting down audio engine...");
            audioEngine.shutdown();
            LOGGER.info("✓ Audio engine shutdown complete");
        } catch (RuntimeException ex) {
            LOGGER.error("Audio engine shutdown failed: {}", ex.getMessage(), ex);
        }
    }

    private void closeServerConnector() {
        if (serverConnector == null) {
            return;
        }
        try {
            LOGGER.info("Closing server connector...");
            serverConnector.close();
            LOGGER.info("✓ Server connector closed");
        } catch (RuntimeException ex) {
            LOGGER.error("Server connector close failed: {}", ex.getMessage(), ex);
        }
    }

    /**
     * Uses the remote connector when the current URL and API key are both set.
     * Otherwise the local fixture supplies tones and no socket is opened.
     *
     * @return the connector the audio stage should call
     */
    private ServerConnector connectorForSettings() {
        String url = "";
        String apiKey = "";
        int timeoutSeconds = 30;
        try {
            url = configManager.getConfig(MusicConfigDefaults.Server.CURRENT_URL);
            apiKey = configManager.getConfig(MusicConfigDefaults.Server.AUTH_API_KEY);
            Integer configuredTimeout = configManager.getConfig(MusicConfigDefaults.Server.API_TIMEOUT_SECONDS);
            if (configuredTimeout != null && configuredTimeout.intValue() > 0) {
                timeoutSeconds = configuredTimeout.intValue();
            }
        } catch (RuntimeException ex) {
            LOGGER.error("Could not read server settings; using the local audio fixture: {}",
                    ex.getMessage(), ex);
            return new LocalFixtureServerConnector();
        }
        return connectorFor(url, apiKey, timeoutSeconds);
    }

    /**
     * Selects the generation connector from the two settings the player edits.
     * A non-empty URL and a non-empty key use {@link HttpServerConnector}.
     * Anything else uses the local fixture.
     *
     * @param url            configured server URL
     * @param apiKey         configured API key; not logged
     * @param timeoutSeconds request timeout in seconds
     * @return remote connector or local fixture
     */
    static ServerConnector connectorFor(String url, String apiKey, int timeoutSeconds) {
        if (!isRemoteGenerationConfigured(url, apiKey)) {
            LOGGER.info("Remote generation is not configured; using the local audio fixture");
            return new LocalFixtureServerConnector();
        }
        LOGGER.info("Remote generation configured; requests go to {}", url.trim());
        return new HttpServerConnector(url, apiKey, timeoutSeconds);
    }

    /**
     * True when both the server URL and the API key contain non-whitespace text.
     *
     * @param url    configured server URL
     * @param apiKey configured API key
     * @return true when a remote generation request may be sent
     */
    static boolean isRemoteGenerationConfigured(String url, String apiKey) {
        return hasText(url) && hasText(apiKey);
    }

    private static boolean hasText(String value) {
        if (value == null) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isWhitespace(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Logs the current system status for debugging.
     */
    private void logSystemStatus() {
        LOGGER.info("=== System Status ===");
        LOGGER.info("Initialized: {}", isInitialized);
        LOGGER.info("Event Bus Active: {}", eventBus != null && !isShutdown);
        LOGGER.info("Configuration Available: {}", configManager != null);
        LOGGER.info("Pipeline Stages: {}", pipeline != null ? pipeline.getStageCount() : 0);
        LOGGER.info("Context Gatherer Ready: {}", contextGatherer != null && contextGatherer.isContextAvailable());
        LOGGER.info("Debug Logging: {}", isDebugLoggingEnabled());
        LOGGER.info("====================");
    }

    /**
     * Checks if debug logging is currently enabled.
     */
    private boolean isDebugLoggingEnabled() {
        try {
            return configManager != null &&
                    configManager.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // Public getters for component access

    public IMusicEventBus getEventBus() {
        return eventBus;
    }

    public IConfigurationManager getConfigManager() {
        return configManager;
    }

    public MusicAlgorithmPipeline getPipeline() {
        return pipeline;
    }

    public IContextGatherer getContextGatherer() {
        return contextGatherer;
    }

    public boolean isInitialized() {
        return isInitialized;
    }

    public boolean isShutdown() {
        return isShutdown;
    }

    /**
     * One track-selection stage that loads the local library into shared data.
     * {@link TrackSelectionStage} does not open files itself.
     */
    private static final class LibraryTrackSelectionStage extends TrackSelectionStage {

        private final FileManager library;

        private LibraryTrackSelectionStage(ITrackSelectionStrategy selectionStrategy, FileManager library) {
            super(selectionStrategy, library);
            this.library = library;
        }

        @Override
        public PipelineResult<IGameContext> process(IGameContext input, PipelineContext context) {
            if (context != null) {
                try {
                    List<IAudioTrack> tracks = library.loadAllTracks();
                    context.setSharedData(
                            SHARED_DATA_CANDIDATES,
                            tracks == null ? List.of() : tracks);
                } catch (RuntimeException ex) {
                    LOGGER.warn("Could not load saved tracks for selection: {}", ex.getMessage());
                    context.setSharedData(SHARED_DATA_CANDIDATES, List.of());
                }
            }
            return super.process(input, context);
        }
    }

    private static final class PipelineErrorLogger implements EventHandler<PipelineErrorEvent> {
        @Override
        public void handle(PipelineErrorEvent event) {
            LOGGER.error("Pipeline error in {}: {}",
                    event.getStageName(),
                    event.getException().getMessage(),
                    event.getException());
        }

        @Override
        public Class<PipelineErrorEvent> getEventType() {
            return PipelineErrorEvent.class;
        }

        @Override
        public int getPriority() {
            return 100;
        }

        @Override
        public boolean isAsync() {
            return false;
        }
    }
}
