package com.kerkfleet.aimbientmusic.processing.stages;

import java.util.Objects;
import java.util.Set;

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
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;

/**
 * Pipeline stage that checks whether the state machine allows this evaluation.
 *
 * Allowed states are monitoring, cooldown waiting, and checking-cooldown.
 * Checking-cooldown is allowed because trigger handling moves there before
 * trigger detection returns. Playing and in-progress processing are refused.
 * Later evaluating states are refused so a second evaluation cannot start.
 *
 * This stage does not change state. A refusal is a graceful stop.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class StateValidationStage implements IPipelineStage<IGameContext, IGameContext> {

    private static final Logger LOGGER = LogManager.getLogger(StateValidationStage.class);

    /** Shared data key: whether the current state allows this evaluation. */
    public static final String SHARED_DATA_ALLOWED = "state.validation.allowed";

    /** Shared data key: {@link MusicState#toString()} at the time of the check. */
    public static final String SHARED_DATA_CURRENT_STATE = "state.validation.current_state";

    private static final Set<MusicState> ALLOWED_STATES = Set.of(
            MusicState.IDLE_MONITORING,
            MusicState.IDLE_COOLDOWN_WAITING,
            MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN);

    /**
     * Creates a state gate with no direct dependencies.
     * The current state is read from the pipeline context.
     */
    public StateValidationStage() {
        // State is read from PipelineContext at process time.
    }

    @Override
    public PipelineResult<IGameContext> process(IGameContext input, PipelineContext context) {
        Objects.requireNonNull(context, "context cannot be null");
        long startTime = System.currentTimeMillis();
        LOGGER.debug("Processing {} in {}", input, getStageName());

        try {
            if (!canProcess(input)) {
                String message = "Cannot process input: " + input;
                LOGGER.debug(LogSanitizer.sanitize(message));
                return PipelineResult.stop(message);
            }

            IMusicStateManager stateMachine = context.getStateMachine();
            if (stateMachine == null) {
                String message = "State machine is not available";
                LOGGER.warn(message);
                publishCompleted(context, false, message, startTime);
                context.setSharedData(SHARED_DATA_ALLOWED, Boolean.FALSE);
                return PipelineResult.stop(input, message);
            }

            MusicState current = stateMachine.getCurrentState();
            if (current == null || !ALLOWED_STATES.contains(current)) {
                String message = "State does not allow processing: " + current;
                LOGGER.debug(LogSanitizer.sanitize(message));
                publishCompleted(context, false, message, startTime);
                context.setSharedData(SHARED_DATA_ALLOWED, Boolean.FALSE);
                if (current != null) {
                    context.setSharedData(SHARED_DATA_CURRENT_STATE, current.toString());
                }
                return PipelineResult.stop(input, message);
            }

            String message = "State allows processing: " + current;
            LOGGER.debug(LogSanitizer.sanitize(message));
            context.setSharedData(SHARED_DATA_ALLOWED, Boolean.TRUE);
            context.setSharedData(SHARED_DATA_CURRENT_STATE, current.toString());
            publishCompleted(context, true, message, startTime);
            return PipelineResult.continueWith(input, message);

        } catch (Exception e) {
            LOGGER.error("Error in {}: {}", getStageName(), e.getMessage(), e);
            publishError(context, e);
            return PipelineResult.error("Processing failed: " + e.getMessage());
        }
    }

    @Override
    public String getStageName() {
        return "StateValidationStage";
    }

    @Override
    public boolean canProcess(IGameContext input) {
        return input != null;
    }

    @Override
    public PipelineStageMetadata getMetadata() {
        return PipelineStageMetadata.builder()
                .withName(getStageName())
                .withDescription("Allows monitoring, cooldown waiting, and checking-cooldown only")
                .withAlgorithmMapping("Algorithm.md:74",
                        "Do not start another evaluation while processing or playing")
                .withPublishedEvents(
                        "PipelineStageCompletedEvent",
                        "PipelineErrorEvent")
                .withAsyncSupport(false)
                .withPriority(40)
                .build();
    }

    @Override
    public int getPriority() {
        return 40;
    }

    @Override
    public boolean supportsAsyncExecution() {
        return false;
    }

    /**
     * Checks whether a state may enter cooldown and probability evaluation.
     *
     * @param state current music state, or null
     * @return true for monitoring, cooldown waiting, and checking-cooldown
     */
    public static boolean isStateAllowed(MusicState state) {
        return state != null && ALLOWED_STATES.contains(state);
    }

    private void publishCompleted(PipelineContext context, boolean successful, String message, long startTime) {
        if (context.getEventBus() == null) {
            return;
        }
        long processingTime = System.currentTimeMillis() - startTime;
        context.getEventBus().publish(new PipelineStageCompletedEvent(
                getStageName(), successful, message, processingTime));
    }

    private void publishError(PipelineContext context, Exception exception) {
        if (context.getEventBus() == null) {
            return;
        }
        context.getEventBus().publish(new PipelineErrorEvent(getStageName(), exception));
    }
}
