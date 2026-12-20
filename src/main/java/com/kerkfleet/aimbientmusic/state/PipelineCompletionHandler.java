package com.kerkfleet.aimbientmusic.state;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineExecutionCompletedEvent;

/**
 * Event handler for pipeline completion events.
 * 
 * This handler manages state transitions and context resets after pipeline
 * execution completes (successfully or with errors). It implements the
 * algorithm requirement from Algorithm.md:76 that context should be reset
 * after successful playback or errors.
 * 
 * Responsibilities:
 * - Reset context after successful pipeline completion
 * - Transition to appropriate state (IDLE_COOLDOWN_WAITING after success)
 * - Handle error states (transition to error fallback state)
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class PipelineCompletionHandler implements EventHandler<PipelineExecutionCompletedEvent> {

    private static final Logger LOGGER = LogManager.getLogger(PipelineCompletionHandler.class);

    // Dependencies
    private final IMusicStateManager stateManager;
    private final IContextStateManager contextStateManager;
    private final IConfigurationManager configManager;
    private final IMusicEventBus eventBus;

    /**
     * Creates a new PipelineCompletionHandler.
     * 
     * @param stateManager        music state manager for state transitions
     * @param contextStateManager context state manager for context resets
     * @param configManager       configuration manager for reset behavior
     * @param eventBus            event bus for publishing events
     */
    public PipelineCompletionHandler(
            IMusicStateManager stateManager,
            IContextStateManager contextStateManager,
            IConfigurationManager configManager,
            IMusicEventBus eventBus) {
        this.stateManager = Objects.requireNonNull(stateManager, "stateManager cannot be null");
        this.contextStateManager = Objects.requireNonNull(contextStateManager,
                "contextStateManager cannot be null");
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus cannot be null");
    }

    @Override
    public void handle(PipelineExecutionCompletedEvent event) {
        LOGGER.debug("Handling PipelineExecutionCompletedEvent: {}", event);

        try {
            if (event.isGracefulStop()) {
                LOGGER.debug("Pipeline stopped gracefully; leaving state and context unchanged");
                return;
            }
            if (event.isSuccess()) {
                handleSuccessfulCompletion(event);
            } else {
                handleErrorCompletion(event);
            }
        } catch (Exception e) {
            LOGGER.error("Error handling pipeline completion: {}", e.getMessage(), e);
        }
    }

    /**
     * Handles successful pipeline completion.
     * 
     * Per algorithm, after successful music playback:
     * 1. Reset context (Algorithm.md:76)
     * 2. Transition to IDLE_COOLDOWN_WAITING
     * 
     * @param event the completion event
     */
    private void handleSuccessfulCompletion(PipelineExecutionCompletedEvent event) {
        LOGGER.info("Pipeline completed successfully - Duration: {}ms, Message: {}",
                event.getDurationMs(), event.getMessage());

        // Reset context if configured (default: true per algorithm)
        if (shouldResetOnSuccess()) {
            LOGGER.debug("Resetting context after successful completion");
            contextStateManager.resetContext();
        }

        // A track that just started must stay in the playing state until playback ends.
        if (stateManager.getCurrentState().isPlaying()) {
            LOGGER.debug("Playback still active after success; staying in {}", stateManager.getCurrentState());
            return;
        }

        // Transition to cooldown state
        boolean transitioned = stateManager.transitionTo(
                MusicState.IDLE_COOLDOWN_WAITING,
                "Pipeline completed successfully");

        if (!transitioned) {
            LOGGER.warn("Failed to transition to IDLE_COOLDOWN_WAITING after successful completion");
        }
    }

    /**
     * Handles pipeline error completion.
     * 
     * Per algorithm, after pipeline errors:
     * 1. Reset context (Algorithm.md:76)
     * 2. Transition to error fallback state
     * 
     * @param event the completion event
     */
    private void handleErrorCompletion(PipelineExecutionCompletedEvent event) {
        LOGGER.warn("Pipeline completed with error - Duration: {}ms, Message: {}",
                event.getDurationMs(), event.getMessage());

        // Reset context if configured (default: true per algorithm)
        if (shouldResetOnError()) {
            LOGGER.debug("Resetting context after error");
            contextStateManager.resetContext();
        }

        // Transition to error fallback state
        MusicState errorState = stateManager.transitionToErrorState(
                "Pipeline error: " + event.getMessage());

        LOGGER.debug("Transitioned to error state: {}", errorState);
    }

    /**
     * Checks if context should be reset on successful completion.
     * 
     * @return true if reset is configured (default: true)
     */
    private boolean shouldResetOnSuccess() {
        try {
            Boolean reset = configManager.getConfig(MusicConfigDefaults.StateManagement.RESET_ON_SUCCESS);
            return reset == null || reset; // Default to true
        } catch (Exception e) {
            LOGGER.warn("Error reading reset_on_success config: {}", e.getMessage());
            return true; // Default to true per algorithm
        }
    }

    /**
     * Checks if context should be reset on error.
     * 
     * @return true if reset is configured (default: true)
     */
    private boolean shouldResetOnError() {
        try {
            Boolean reset = configManager.getConfig(MusicConfigDefaults.StateManagement.RESET_ON_ERROR);
            return reset == null || reset; // Default to true
        } catch (Exception e) {
            LOGGER.warn("Error reading reset_on_error config: {}", e.getMessage());
            return true; // Default to true per algorithm
        }
    }

    @Override
    public Class<PipelineExecutionCompletedEvent> getEventType() {
        return PipelineExecutionCompletedEvent.class;
    }
}
