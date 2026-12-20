package com.kerkfleet.aimbientmusic.state;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Validates state transitions for the music system state machine.
 * 
 * This class implements the validation logic for the hierarchical state
 * machine, ensuring that only valid state transitions are allowed according
 * to the defined state flow and business rules.
 * 
 * Validation Rules:
 * - IDLE states can transition to EVALUATING states (when trigger detected)
 * - EVALUATING states progress through their substates sequentially
 * - PROCESSING states progress through their substates sequentially
 * - PLAYING states can transition to IDLE (when music ends)
 * - Any state can transition to error fallback states
 * - Preemptive triggers (combat) can interrupt certain states
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class StateTransitionValidator {

    private static final Logger LOGGER = LogManager.getLogger(StateTransitionValidator.class);

    // Preemptive states that can be interrupted by combat triggers
    private static final Set<MusicState> INTERRUPTIBLE_STATES = Set.of(
            MusicState.IDLE_MONITORING,
            MusicState.IDLE_COOLDOWN_WAITING,
            MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN,
            MusicState.ACTIVE_EVALUATING_ROLLING_PROBABILITY);

    /**
     * Validates whether a state transition is allowed.
     * 
     * @param from the current state
     * @param to   the target state
     * @return true if transition is valid, false otherwise
     */
    public boolean isTransitionAllowed(MusicState from, MusicState to) {
        Objects.requireNonNull(from, "from state cannot be null");
        Objects.requireNonNull(to, "to state cannot be null");

        // Allow same-state "transitions" (no-ops)
        if (from == to) {
            return true;
        }

        // Check if this is a natural progression
        if (isNaturalProgression(from, to)) {
            return true;
        }

        // Check if this is a valid reset/completion transition
        if (isValidCompletion(from, to)) {
            return true;
        }

        // Check if this is an error fallback
        if (isErrorFallback(from, to)) {
            return true;
        }

        // Check if this is a preemptive interrupt
        if (isPreemptiveInterrupt(from, to)) {
            return true;
        }

        // All other transitions are invalid
        LOGGER.debug("Invalid state transition: {} -> {}", from, to);
        return false;
    }

    /**
     * Checks if the transition follows natural state progression.
     * 
     * Natural progressions are:
     * - IDLE_MONITORING -> ACTIVE_EVALUATING_CHECKING_COOLDOWN (trigger detected)
     * - Sequential progression through EVALUATING substates
     * - Sequential progression through PROCESSING substates
     * - PROCESSING -> PLAYING transitions
     * 
     * @param from current state
     * @param to   target state
     * @return true if this is a natural progression
     */
    private boolean isNaturalProgression(MusicState from, MusicState to) {
        // Use MusicState's built-in next state logic
        MusicState expectedNext = from.getNextState();
        if (expectedNext != null && expectedNext == to) {
            return true;
        }

        // IDLE_MONITORING can start evaluation
        if (from == MusicState.IDLE_MONITORING &&
                to == MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN) {
            return true;
        }

        // EVALUATING_SELECTING_TRACK can go to either GENERATING or LOADING
        if (from == MusicState.ACTIVE_EVALUATING_SELECTING_TRACK &&
                (to == MusicState.ACTIVE_PROCESSING_GENERATING_TRACK ||
                        to == MusicState.ACTIVE_PROCESSING_LOADING_TRACK)) {
            return true;
        }

        // PLAYING_TRANSITIONING can go to AUDIO_ACTIVE
        if (from == MusicState.ACTIVE_PLAYING_TRANSITIONING &&
                to == MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE) {
            return true;
        }

        return false;
    }

    /**
     * Checks if this is a valid completion/reset transition.
     * 
     * Valid completions:
     * - Any PLAYING state -> IDLE_MONITORING (music finished)
     * - Any PLAYING state -> IDLE_COOLDOWN_WAITING (music finished, cooldown)
     * - Any ACTIVE state -> IDLE_MONITORING (cancelled/stopped)
     * - Any EVALUATING state -> IDLE_COOLDOWN_WAITING (cooldown still running)
     * 
     * @param from current state
     * @param to   target state
     * @return true if this is a valid completion
     */
    private boolean isValidCompletion(MusicState from, MusicState to) {
        // Playing states can transition to idle
        if (from.isPlaying() && to.isIdle()) {
            return true;
        }

        // Any active state can be cancelled back to monitoring
        if (!from.isIdle() && to == MusicState.IDLE_MONITORING) {
            return true;
        }

        // Cooldown reject while evaluating restores the cooldown clock
        if (from.isEvaluating() && to == MusicState.IDLE_COOLDOWN_WAITING) {
            return true;
        }

        // Cooldown waiting can transition to monitoring
        if (from == MusicState.IDLE_COOLDOWN_WAITING &&
                to == MusicState.IDLE_MONITORING) {
            return true;
        }

        return false;
    }

    /**
     * Checks if this is an error fallback transition.
     * 
     * Error fallbacks use MusicState's getErrorFallbackState() logic:
     * - Playing states -> IDLE_MONITORING (stop music)
     * - Other states -> IDLE_COOLDOWN_WAITING (wait before retry)
     * 
     * @param from current state
     * @param to   target state
     * @return true if this is a valid error fallback
     */
    private boolean isErrorFallback(MusicState from, MusicState to) {
        MusicState expectedFallback = from.getErrorFallbackState();
        return expectedFallback == to;
    }

    /**
     * Checks if this is a preemptive interrupt transition.
     * 
     * Preemptive interrupts allow combat triggers to interrupt certain
     * states and immediately start evaluation.
     * 
     * @param from current state
     * @param to   target state
     * @return true if this is a valid preemptive interrupt
     */
    private boolean isPreemptiveInterrupt(MusicState from, MusicState to) {
        // Only certain states can be interrupted
        if (!INTERRUPTIBLE_STATES.contains(from)) {
            return false;
        }

        // Interrupt transitions go to CHECKING_COOLDOWN
        return to == MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN;
    }

    /**
     * Gets the set of states that are interruptible by preemptive triggers.
     * 
     * @return unmodifiable set of interruptible states
     */
    public Set<MusicState> getInterruptibleStates() {
        return new HashSet<>(INTERRUPTIBLE_STATES);
    }

    /**
     * Checks if a state can be interrupted by a preemptive trigger.
     * 
     * @param state the state to check
     * @return true if state is interruptible
     */
    public boolean isInterruptible(MusicState state) {
        return INTERRUPTIBLE_STATES.contains(state);
    }
}
