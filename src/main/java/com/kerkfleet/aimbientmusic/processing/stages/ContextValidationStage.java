package com.kerkfleet.aimbientmusic.processing.stages;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.processing.pipeline.IPipelineStage;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineStageMetadata;
import com.kerkfleet.aimbientmusic.strategy.validation.ContextValidationResult;
import com.kerkfleet.aimbientmusic.strategy.validation.IContextValidationStrategy;

/**
 * Pipeline stage that validates gathered game context for completeness and
 * integrity.
 * 
 * This stage is the first step in the main algorithm pipeline and implements
 * Algorithm Line 1: "Gather Context" validation component from the Algorithm.md
 * specification.
 * 
 * The stage performs comprehensive validation of the game context including:
 * - Data completeness (required fields present)
 * - Data integrity (valid ranges and consistency)
 * - Data freshness (not stale)
 * - Logical consistency between related fields
 * 
 * Algorithm Mapping:
 * - Algorithm Line 1: Gather Context (validation component)
 * - Purpose: Ensure context is suitable for trigger detection and music
 * selection
 * 
 * Input: IGameContext - Current game state context
 * Output: IGameContext - Validated context (same as input if valid)
 * 
 * The stage uses a pluggable validation strategy to perform the actual
 * validation logic,
 * allowing different validation approaches to be configured without changing
 * the pipeline.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ContextValidationStage implements IPipelineStage<IGameContext, IGameContext> {

    private static final Logger LOGGER = LogManager.getLogger(ContextValidationStage.class);

    // Shared data keys for inter-stage communication
    public static final String SHARED_DATA_VALIDATION_RESULT = "context.validation.result";
    public static final String SHARED_DATA_VALIDATION_TIME = "context.validation.time_ms";
    public static final String SHARED_DATA_VALIDATION_WARNINGS = "context.validation.warnings";

    // Strategy dependency (injected)
    private final IContextValidationStrategy validationStrategy;

    /**
     * Creates a new ContextValidationStage.
     * 
     * @param validationStrategy strategy for performing context validation
     */
    public ContextValidationStage(IContextValidationStrategy validationStrategy) {
        this.validationStrategy = Objects.requireNonNull(validationStrategy,
                "validationStrategy cannot be null");
    }

    @Override
    public PipelineResult<IGameContext> process(IGameContext input, PipelineContext context) {
        LOGGER.debug("Processing {} in {}", input, getStageName());

        try {
            // 1. Validate input
            if (!canProcess(input)) {
                String message = "Cannot process input: " + input;
                LOGGER.debug(LogSanitizer.sanitize(message));
                return PipelineResult.stop(message);
            }

            // 2. Perform context validation using strategy
            ContextValidationResult validationResult = validationStrategy.validate(input);

            // 3. Store validation results in shared data for downstream stages
            context.setSharedData(SHARED_DATA_VALIDATION_RESULT, validationResult);
            context.setSharedData(SHARED_DATA_VALIDATION_TIME, validationResult.getValidationTimeMs());
            if (validationResult.hasWarnings()) {
                context.setSharedData(SHARED_DATA_VALIDATION_WARNINGS, validationResult.getWarnings());
            }

            // 4. Determine pipeline flow based on validation result
            if (validationResult.isInvalid()) {
                // Context is invalid - stop pipeline
                String message = String.format("Context validation failed: %d errors",
                        validationResult.getErrors().size());
                LOGGER.warn("Context validation failed for context {}: {}",
                        input.getContextHash(), validationResult.getDetailedDescription());

                // Publish validation failure event
                context.getEventBus().publish(new PipelineStageCompletedEvent(
                        getStageName(), false, message, validationResult.getValidationTimeMs()));

                return PipelineResult.stop(input, message);
            }

            // 5. Context is valid - continue pipeline
            String message = validationResult.hasWarnings()
                    ? String.format("Context validation succeeded with %d warnings",
                            validationResult.getWarnings().size())
                    : "Context validation passed all checks";

            LOGGER.debug("Context validation successful for context {}: {}",
                    input.getContextHash(), message);

            // Log warnings if present
            if (validationResult.hasWarnings()) {
                LOGGER.debug("Context validation warnings for context {}: {}",
                        input.getContextHash(), validationResult.getWarnings());
            }

            // Publish successful validation event
            context.getEventBus().publish(new PipelineStageCompletedEvent(
                    getStageName(), true, message, validationResult.getValidationTimeMs()));

            // Return the same context (validation doesn't modify context, just validates
            // it)
            return PipelineResult.continueWith(input, message);

        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            context.getEventBus().publish(new PipelineErrorEvent(getStageName(), e));
            return PipelineResult.error("Context validation failed: " + e.getMessage());
        }
    }

    @Override
    public String getStageName() {
        return "ContextValidationStage";
    }

    @Override
    public boolean canProcess(IGameContext input) {
        if (input == null) {
            return false;
        }

        // Use the strategy's canValidate method for initial checks
        return validationStrategy.canValidate(input);
    }

    @Override
    public PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Validates game context for completeness, integrity, and consistency")
                .withAlgorithmMapping("Algorithm Line 1", "Gather Context (validation component)")
                .withRequiredConfigs(
                        "strategies.context_validation.type",
                        "strategies.context_validation.strict_mode",
                        "strategies.context_validation.timeout_ms",
                        "strategies.context_validation.max_context_age_seconds",
                        "strategies.context_validation.required_fields")
                .withPublishedEvents(
                        "PipelineStageCompletedEvent",
                        "PipelineErrorEvent")
                .withAsyncSupport(false)
                .withPriority(10)
                .build();
    }

    @Override
    public int getPriority() {
        return 10; // High priority - validation is critical and should happen first
    }

    @Override
    public boolean supportsAsyncExecution() {
        return false; // Context validation should be synchronous for immediate feedback
    }

    /**
     * Gets the validation strategy used by this stage.
     * 
     * @return the validation strategy instance
     */
    public IContextValidationStrategy getValidationStrategy() {
        return validationStrategy;
    }

    /**
     * Convenience method to check if the last validation result stored in shared
     * data was successful.
     * 
     * @param context pipeline context containing shared data
     * @return true if last validation was successful, false otherwise
     */
    public static boolean wasLastValidationSuccessful(PipelineContext context) {
        ContextValidationResult result = context.getSharedData(SHARED_DATA_VALIDATION_RESULT,
                ContextValidationResult.class);
        return result != null && result.isValid();
    }

    /**
     * Convenience method to get validation warnings from shared data.
     * 
     * @param context pipeline context containing shared data
     * @return list of validation warnings, or null if none exist
     */
    @SuppressWarnings("unchecked")
    public static java.util.List<String> getValidationWarnings(PipelineContext context) {
        return context.getSharedData(SHARED_DATA_VALIDATION_WARNINGS, java.util.List.class);
    }
}
