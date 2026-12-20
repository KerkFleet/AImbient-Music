package com.kerkfleet.aimbientmusic.processing.pipeline;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineExecutionCompletedEvent;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;

/**
 * Main orchestrator for the AImbient Music algorithm pipeline.
 * 
 * This class implements the complete algorithm from Algorithm.md as a series of
 * pipeline stages that execute in sequence. The pipeline is designed to be:
 * - Event-driven for loose coupling
 * - Configuration-driven for flexibility
 * - Async-capable for performance
 * - Error-resilient with proper recovery
 * 
 * Algorithm Pipeline Stages (executed in order):
 * 1. ContextValidationStage - Validate gathered context
 * 2. DebounceFilterStage - Apply debouncing rules
 * 3. TriggerDetectionStage - Detect triggering changes
 * 4. StateValidationStage - Check state machine allows processing
 * 5. CooldownCheckStage - Check cooldown/preemption rules
 * 6. ProbabilityRollStage - Roll for music playback
 * 7. TrackSelectionStage - Choose new vs existing track
 * 8. AudioProcessingStage - Generate/load and play
 * 
 * The pipeline supports both synchronous and asynchronous execution modes,
 * with async stages running in a managed thread pool for better performance.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class MusicAlgorithmPipeline {

    private static final Logger LOGGER = LogManager.getLogger(MusicAlgorithmPipeline.class);

    // Core services
    private final IMusicEventBus eventBus;
    private final IConfigurationManager configManager;

    // Pipeline stages (will be injected when stage implementations are available)
    private final List<IPipelineStage<?, ?>> stages;

    // State manager reference (for PipelineContext)
    private volatile IMusicStateManager stateManager;

    // Execution infrastructure
    private final ExecutorService asyncExecutor;
    private final AtomicLong executionCounter;

    // Pipeline state
    private volatile boolean isRunning;
    private volatile boolean isShutdown;

    /**
     * Creates a new MusicAlgorithmPipeline with the required services.
     * 
     * @param eventBus      event bus for publishing pipeline events
     * @param configManager configuration manager for accessing settings
     */
    public MusicAlgorithmPipeline(IMusicEventBus eventBus, IConfigurationManager configManager) {
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus cannot be null");
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");

        // Initialize pipeline infrastructure
        this.stages = new ArrayList<>();
        this.asyncExecutor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "MusicPipeline-Async");
            t.setDaemon(true);
            return t;
        });
        this.executionCounter = new AtomicLong(0);
        this.isRunning = false;
        this.isShutdown = false;

        LOGGER.info("MusicAlgorithmPipeline initialized");
    }

    /**
     * Registers a pipeline stage.
     * 
     * Stages will be executed in the order they are registered.
     * This method should be called during system initialization to
     * set up the complete 8-stage algorithm pipeline.
     * 
     * @param stage     the pipeline stage to register
     * @param <TInput>  input type of the stage
     * @param <TOutput> output type of the stage
     * @throws IllegalStateException if pipeline is already running
     */
    public <TInput, TOutput> void registerStage(IPipelineStage<TInput, TOutput> stage) {
        Objects.requireNonNull(stage, "stage cannot be null");

        if (isRunning) {
            throw new IllegalStateException("Cannot register stages while pipeline is running");
        }

        stages.add(stage);
        LOGGER.info("Registered pipeline stage: {}", stage.getStageName());
    }

    /**
     * Executes the complete algorithm pipeline for the given game context.
     * 
     * This method implements the main algorithm flow from Algorithm.md:
     * 1. Creates a new pipeline context with unique execution ID
     * 2. Executes each stage in sequence
     * 3. Handles stage results (continue, stop, error)
     * 4. Publishes appropriate events (PipelineStageCompletedEvent,
     * PipelineExecutionCompletedEvent)
     * 5. Returns the final result
     * 
     * The pipeline can stop early if a stage returns STOP (not an error)
     * or if an error occurs that cannot be recovered from.
     * 
     * Events Published:
     * - PipelineExecutionCompletedEvent: Published at pipeline end (success,
     * stopped, or error)
     * - PipelineErrorEvent: Published on unexpected exceptions
     * 
     * @param gameContext the current game context to process
     * @return CompletableFuture that completes with the pipeline execution result
     */
    public CompletableFuture<PipelineExecutionResult> executeAsync(IGameContext gameContext) {
        Objects.requireNonNull(gameContext, "gameContext cannot be null");

        if (isShutdown) {
            return CompletableFuture.completedFuture(
                    PipelineExecutionResult.error("Pipeline is shut down"));
        }

        // Create execution context
        String executionId = generateExecutionId();
        PipelineContext context = new PipelineContext(eventBus, configManager, gameContext, executionId);

        // Set state manager if available
        if (stateManager != null) {
            context.setStateMachine(stateManager);
        }

        LOGGER.debug("Starting pipeline execution {} for context: {}", executionId, gameContext);

        return CompletableFuture.supplyAsync(() -> executeInternal(context), asyncExecutor)
                .exceptionally(throwable -> {
                    LOGGER.error("Unexpected error in pipeline execution {}: {}",
                            executionId, throwable.getMessage(), throwable);
                    // Convert Throwable to Exception for PipelineErrorEvent
                    Exception exception = throwable instanceof Exception ? (Exception) throwable
                            : new RuntimeException(throwable);
                    eventBus.publish(new PipelineErrorEvent("Pipeline", exception));
                    return PipelineExecutionResult.error("Unexpected pipeline error: " + throwable.getMessage());
                });
    }

    /**
     * Executes the pipeline synchronously.
     * 
     * This is a convenience method for cases where async execution is not needed.
     * Most callers should prefer executeAsync() for better performance.
     * 
     * @param gameContext the current game context to process
     * @return the pipeline execution result
     */
    public PipelineExecutionResult executeSync(IGameContext gameContext) {
        try {
            return executeAsync(gameContext).get();
        } catch (Exception e) {
            LOGGER.error("Error in synchronous pipeline execution: {}", e.getMessage(), e);
            return PipelineExecutionResult.error("Synchronous execution failed: " + e.getMessage());
        }
    }

    /**
     * Internal pipeline execution logic.
     * 
     * This method contains the core pipeline execution algorithm and handles
     * stage-by-stage processing with proper error handling and result management.
     */
    @SuppressWarnings("unchecked")
    private PipelineExecutionResult executeInternal(PipelineContext context) {
        isRunning = true;
        long startTime = System.currentTimeMillis();

        try {
            LOGGER.debug("Executing pipeline {} with {} stages", context.getExecutionId(), stages.size());

            // Validate pipeline setup
            if (stages.isEmpty()) {
                return PipelineExecutionResult.error("No pipeline stages registered");
            }

            // Execute stages in sequence
            Object currentInput = context.getGameContext();

            for (int i = 0; i < stages.size(); i++) {
                IPipelineStage<Object, Object> stage = (IPipelineStage<Object, Object>) stages.get(i);

                LOGGER.debug("Executing stage {}/{}: {}", i + 1, stages.size(), stage.getStageName());

                // Execute the stage
                PipelineResult<Object> result = executeStage(stage, currentInput, context);

                // Handle the stage result
                if (result.isError()) {
                    String errorMsg = String.format("Stage %s failed: %s",
                            stage.getStageName(),
                            result.getMessage().orElse("Unknown error"));
                    LOGGER.error(LogSanitizer.sanitize(errorMsg));

                    // Publish pipeline completion event (error)
                    long executionTime = System.currentTimeMillis() - startTime;
                    eventBus.publish(new PipelineExecutionCompletedEvent(
                            context.getExecutionId(), errorMsg, executionTime));

                    return PipelineExecutionResult.error(errorMsg, result.getCause().orElse(null));

                } else if (result.shouldStop()) {
                    String stopMsg = String.format("Pipeline stopped at stage %s: %s",
                            stage.getStageName(),
                            result.getMessage().orElse("No reason provided"));
                    LOGGER.debug(LogSanitizer.sanitize(stopMsg));

                    // Graceful stop is neither success nor error. Do not use the
                    // success constructor; that would reset context and enter cooldown.
                    long executionTime = System.currentTimeMillis() - startTime;
                    eventBus.publish(PipelineExecutionCompletedEvent.stopped(
                            context.getExecutionId(), stopMsg, executionTime, result.getData().orElse(null)));

                    return PipelineExecutionResult.stopped(stopMsg, result.getData().orElse(null));

                } else if (result.shouldContinue()) {
                    // Update input for next stage
                    currentInput = result.getData().orElse(currentInput);
                    LOGGER.debug("Stage {} completed successfully", stage.getStageName());

                } else {
                    // This shouldn't happen with proper PipelineResult usage
                    LOGGER.warn("Stage {} returned unexpected result type: {}",
                            stage.getStageName(), result.getType());
                }
            }

            // All stages completed successfully
            long executionTime = System.currentTimeMillis() - startTime;
            LOGGER.info("Pipeline execution {} completed successfully in {}ms",
                    context.getExecutionId(), executionTime);

            // Publish pipeline completion event (success)
            eventBus.publish(new PipelineExecutionCompletedEvent(
                    context.getExecutionId(), executionTime, currentInput));

            return PipelineExecutionResult.success(currentInput, executionTime);

        } catch (Exception e) {
            LOGGER.error("Unexpected error in pipeline execution {}: {}",
                    context.getExecutionId(), e.getMessage(), e);
            eventBus.publish(new PipelineErrorEvent("Pipeline", e));

            // Publish pipeline completion event (exception)
            long executionTime = System.currentTimeMillis() - startTime;
            eventBus.publish(new PipelineExecutionCompletedEvent(
                    context.getExecutionId(), "Pipeline exception: " + e.getMessage(), executionTime));

            return PipelineExecutionResult.error("Pipeline execution failed: " + e.getMessage(), e);

        } finally {
            isRunning = false;
        }
    }

    /**
     * Executes a single pipeline stage with proper error handling.
     */
    private PipelineResult<Object> executeStage(
            IPipelineStage<Object, Object> stage,
            Object input,
            PipelineContext context) {

        try {
            // Check if stage can process the input
            if (!stage.canProcess(input)) {
                String message = String.format("Stage %s cannot process input: %s",
                        stage.getStageName(), input);
                LOGGER.debug(LogSanitizer.sanitize(message));
                return PipelineResult.stop(message);
            }

            // Execute the stage
            long stageStart = System.currentTimeMillis();
            PipelineResult<Object> result = stage.process(input, context);
            long stageTime = System.currentTimeMillis() - stageStart;

            LOGGER.debug("Stage {} completed in {}ms with result: {}",
                    stage.getStageName(), stageTime, result.getType());

            return result;

        } catch (Exception e) {
            LOGGER.error("Error executing stage {}: {}", stage.getStageName(), e.getMessage(), e);
            eventBus.publish(new PipelineErrorEvent(stage.getStageName(), e));
            return PipelineResult.error("Stage execution failed: " + e.getMessage(), e);
        }
    }

    /**
     * Gets information about registered pipeline stages.
     * 
     * @return list of stage metadata for debugging and validation
     */
    public List<PipelineStageMetadata> getStageMetadata() {
        return stages.stream()
                .map(IPipelineStage::getMetadata)
                .toList();
    }

    /**
     * Gets the number of registered pipeline stages.
     * 
     * @return number of stages
     */
    public int getStageCount() {
        return stages.size();
    }

    /**
     * Sets the state manager for pipeline context.
     * 
     * The state manager will be provided to all pipeline stages via
     * PipelineContext for state queries and validation.
     * 
     * @param stateManager the state manager to use
     */
    public void setStateManager(IMusicStateManager stateManager) {
        this.stateManager = stateManager;
        LOGGER.debug("State manager set in pipeline");
    }

    /**
     * Checks if the pipeline is currently executing.
     * 
     * @return true if pipeline is running, false otherwise
     */
    public boolean isRunning() {
        return isRunning;
    }

    /**
     * Checks if the pipeline has been shut down.
     * 
     * @return true if shut down, false otherwise
     */
    public boolean isShutdown() {
        return isShutdown;
    }

    /**
     * Shuts down the pipeline and releases resources.
     * 
     * This method should be called when the system is shutting down
     * to properly clean up the async executor and other resources.
     */
    public void shutdown() {
        LOGGER.info("Shutting down MusicAlgorithmPipeline");

        isShutdown = true;
        asyncExecutor.shutdown();

        try {
            if (!asyncExecutor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)) {
                asyncExecutor.shutdownNow();
                LOGGER.warn("Pipeline executor did not terminate gracefully, forced shutdown");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            asyncExecutor.shutdownNow();
            LOGGER.warn("Pipeline shutdown interrupted");
        }

        LOGGER.info("MusicAlgorithmPipeline shut down complete");
    }

    /**
     * Generates a unique execution ID for tracking pipeline runs.
     */
    private String generateExecutionId() {
        return String.format("pipeline-%d-%d",
                System.currentTimeMillis(),
                executionCounter.incrementAndGet());
    }
}