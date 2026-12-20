package com.kerkfleet.aimbientmusic.state;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.StateTransitionEvent;

/**
 * Implementation of music system state machine management.
 * 
 * This class manages the hierarchical state machine for the music system,
 * ensuring valid state transitions, publishing state change events, and
 * providing state capability queries for pipeline stages.
 * 
 * Thread Safety:
 * State transitions are synchronized to ensure thread-safe operation
 * during async pipeline execution.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class MusicStateManager implements IMusicStateManager {

    private static final Logger LOGGER = LogManager.getLogger(MusicStateManager.class);

    // Dependencies
    private final IMusicEventBus eventBus;
    private final StateTransitionValidator validator;
    private final IConfigurationManager configManager;

    // Current state (volatile for thread-safe reads)
    private volatile MusicState currentState;

    /**
     * Creates a new MusicStateManager with initial state IDLE_MONITORING.
     * 
     * @param eventBus      event bus for publishing state transitions
     * @param validator     validator for state transition rules
     * @param configManager configuration manager for state settings
     */
    public MusicStateManager(
            IMusicEventBus eventBus,
            StateTransitionValidator validator,
            IConfigurationManager configManager) {
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus cannot be null");
        this.validator = Objects.requireNonNull(validator, "validator cannot be null");
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.currentState = MusicState.IDLE_MONITORING;

        LOGGER.info("MusicStateManager initialized with state: {}", currentState);
    }

    @Override
    public MusicState getCurrentState() {
        return currentState;
    }

    @Override
    public synchronized boolean transitionTo(MusicState newState, String reason) {
        Objects.requireNonNull(newState, "newState cannot be null");
        Objects.requireNonNull(reason, "reason cannot be null");

        MusicState previousState = currentState;

        // Check if this is a no-op
        if (previousState == newState) {
            LOGGER.trace("State transition skipped - already in state: {}", newState);
            return true;
        }

        // Validate transition
        if (!validator.isTransitionAllowed(previousState, newState)) {
            LOGGER.warn("Invalid state transition rejected: {} -> {} (reason: {})",
                    previousState, newState, reason);
            return false;
        }

        // Execute transition
        currentState = newState;

        LOGGER.info("State transition: {} -> {} (reason: {})", previousState, newState, reason);

        // Publish state transition event
        try {
            StateTransitionEvent event = new StateTransitionEvent(
                    previousState.toString(), newState.toString(), reason);
            eventBus.publish(event);
            LOGGER.debug("Published StateTransitionEvent: {}", event);
        } catch (Exception e) {
            LOGGER.error("Error publishing StateTransitionEvent: {}", e.getMessage(), e);
            // Don't fail the transition if event publishing fails
        }

        return true;
    }

    @Override
    public boolean canTransition(MusicState from, MusicState to) {
        Objects.requireNonNull(from, "from state cannot be null");
        Objects.requireNonNull(to, "to state cannot be null");

        return validator.isTransitionAllowed(from, to);
    }

    @Override
    public boolean canProcessTrigger() {
        // Per Algorithm.md:74, triggers can be processed in IDLE_MONITORING
        // Preemptive triggers (combat) can interrupt certain other states
        if (currentState == MusicState.IDLE_MONITORING) {
            return true;
        }

        // Check if preemption is allowed and current state is interruptible
        if (isPreemptionAllowed() && validator.isInterruptible(currentState)) {
            return true;
        }

        return false;
    }

    @Override
    public boolean canStartMusic() {
        return currentState.allowsMusicStart();
    }

    @Override
    public boolean canStopMusic() {
        return currentState.allowsMusicStop();
    }

    @Override
    public boolean isMusicPlaying() {
        return currentState.isMusicPlaying();
    }

    @Override
    public boolean isIdle() {
        return currentState.isIdle();
    }

    @Override
    public boolean isProcessing() {
        return currentState.isProcessing();
    }

    @Override
    public synchronized MusicState transitionToErrorState(String errorReason) {
        Objects.requireNonNull(errorReason, "errorReason cannot be null");

        MusicState errorState = currentState.getErrorFallbackState();
        LOGGER.warn("Transitioning to error state: {} -> {} (error: {})",
                currentState, errorState, errorReason);

        transitionTo(errorState, "Error: " + errorReason);
        return errorState;
    }

    @Override
    public synchronized void reset() {
        LOGGER.info("Resetting state machine to initial state");

        MusicState previousState = currentState;
        currentState = MusicState.IDLE_MONITORING;

        if (previousState != currentState) {
            LOGGER.info("State reset: {} -> {}", previousState, currentState);

            // Publish reset event
            try {
                StateTransitionEvent event = new StateTransitionEvent(
                        previousState.toString(), currentState.toString(), "System reset");
                eventBus.publish(event);
            } catch (Exception e) {
                LOGGER.error("Error publishing reset StateTransitionEvent: {}", e.getMessage(), e);
            }
        }
    }

    /**
     * Reads {@code music_system.state_management.allow_preemption}.
     *
     * A missing value uses the configured default, which is on.
     * Null does not turn preemption off.
     *
     * @return true if preemptive triggers can interrupt the current state
     */
    private boolean isPreemptionAllowed() {
        try {
            Boolean allowed = configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION);
            if (allowed == null) {
                return defaultAllowPreemption();
            }
            return allowed.booleanValue();
        } catch (Exception e) {
            LOGGER.warn("Error reading preemption config: {}", e.getMessage());
            return defaultAllowPreemption();
        }
    }

    private static boolean defaultAllowPreemption() {
        Boolean defaultValue = MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION.getDefaultValue();
        return defaultValue == null || defaultValue.booleanValue();
    }

    @Override
    public String toString() {
        return String.format("MusicStateManager{currentState=%s, canProcessTrigger=%b}",
                currentState, canProcessTrigger());
    }
}
