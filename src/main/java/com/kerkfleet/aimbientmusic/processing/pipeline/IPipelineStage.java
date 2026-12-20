package com.kerkfleet.aimbientmusic.processing.pipeline;

/**
 * Interface for pipeline stages in the AImbient Music algorithm pipeline.
 * 
 * Each stage represents a specific step in the music generation algorithm
 * as defined in Algorithm.md. Stages are designed to be:
 * - Independently testable
 * - Composable in sequence
 * - Event-driven for loose coupling
 * - Configuration-driven for flexibility
 * 
 * The 8 mandatory pipeline stages must implement this interface:
 * 1. ContextValidationStage - Validate gathered context
 * 2. DebounceFilterStage - Apply debouncing rules
 * 3. TriggerDetectionStage - Detect triggering changes
 * 4. StateValidationStage - Check state machine allows processing
 * 5. CooldownCheckStage - Check cooldown/preemption rules
 * 6. ProbabilityRollStage - Roll for music playback
 * 7. TrackSelectionStage - Choose new vs existing track
 * 8. AudioProcessingStage - Generate/load and play
 * 
 * @param <TInput>  the input type this stage accepts
 * @param <TOutput> the output type this stage produces
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IPipelineStage<TInput, TOutput> {

    /**
     * Processes the input through this stage of the pipeline.
     * 
     * This method contains the core logic for the stage and should:
     * - Validate the input using canProcess()
     * - Perform the stage-specific algorithm step
     * - Publish relevant events via the context's event bus
     * - Return appropriate PipelineResult based on outcome
     * 
     * @param input   the input data for this stage
     * @param context the pipeline context containing shared state and services
     * @return PipelineResult indicating success/failure and output data
     * @throws IllegalArgumentException if input is null
     */
    PipelineResult<TOutput> process(TInput input, PipelineContext context);

    /**
     * Gets the name of this pipeline stage for logging and debugging.
     * 
     * Should return a descriptive name that clearly identifies the stage
     * in logs and error messages. Convention is to use the class name.
     * 
     * @return stage name (e.g., "ContextValidationStage")
     */
    String getStageName();

    /**
     * Determines whether this stage can process the given input.
     * 
     * This method performs input validation and readiness checks.
     * It should be fast and not perform heavy operations.
     * 
     * Common validation includes:
     * - Null checks
     * - Type validation
     * - Required field presence
     * - Data format validation
     * 
     * @param input the input to validate
     * @return true if this stage can process the input, false otherwise
     */
    boolean canProcess(TInput input);

    /**
     * Gets metadata about this pipeline stage.
     * 
     * Default implementation provides basic metadata. Stages can override
     * to provide more specific information about their configuration,
     * dependencies, or algorithm details.
     * 
     * @return stage metadata for introspection and debugging
     */
    default PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Pipeline stage: " + getStageName())
                .build();
    }

    /**
     * Determines the execution priority of this stage.
     * 
     * Lower numbers indicate higher priority. This is used for:
     * - Error handling precedence
     * - Resource allocation
     * - Debugging output ordering
     * 
     * Default priority is 100. Override for special cases:
     * - Critical stages: 1-10
     * - Normal stages: 50-150
     * - Optional stages: 200+
     * 
     * @return execution priority (lower = higher priority)
     */
    default int getPriority() {
        return 100; // Normal priority
    }

    /**
     * Indicates whether this stage supports asynchronous execution.
     * 
     * Stages that perform I/O operations (file access, network calls)
     * should return true to enable async execution for better performance.
     * 
     * Stages that modify shared state or have ordering requirements
     * should return false to ensure synchronous execution.
     * 
     * @return true if stage supports async execution, false for sync only
     */
    default boolean supportsAsyncExecution() {
        return false; // Default to synchronous for safety
    }
}