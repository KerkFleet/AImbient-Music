package com.kerkfleet.aimbientmusic.state;

/**
 * Interface for managing music system state transitions and queries.
 * 
 * This interface provides the contract for state machine management,
 * including state transitions, validation, and capability queries.
 * It is part of the State Layer and ensures proper state management
 * without coupling to specific implementation details.
 * 
 * The state manager is responsible for:
 * - Maintaining current state
 * - Validating and executing state transitions
 * - Publishing state transition events
 * - Providing state capability queries
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IMusicStateManager {

    /**
     * Gets the current state of the music system.
     * 
     * @return current MusicState
     */
    MusicState getCurrentState();

    /**
     * Attempts to transition to a new state with a reason.
     * 
     * This method validates the transition, updates the state if valid,
     * and publishes a StateTransitionEvent. Invalid transitions are
     * rejected and logged.
     * 
     * @param newState the target state to transition to
     * @param reason   the reason for the transition (for logging/debugging)
     * @return true if transition was successful, false if invalid
     */
    boolean transitionTo(MusicState newState, String reason);

    /**
     * Checks if a state transition is valid without executing it.
     * 
     * This is useful for pipeline stages that need to verify if a
     * transition would be allowed before attempting it.
     * 
     * @param from the starting state
     * @param to   the target state
     * @return true if transition is allowed, false otherwise
     */
    boolean canTransition(MusicState from, MusicState to);

    /**
     * Checks if the current state allows processing new triggers.
     * 
     * Per the algorithm specification, triggers should only be processed
     * when in IDLE_MONITORING state or when a preemptive trigger occurs.
     * 
     * @return true if triggers can be processed in current state
     */
    boolean canProcessTrigger();

    /**
     * Checks if the current state allows starting music playback.
     * 
     * @return true if music can be started from current state
     */
    boolean canStartMusic();

    /**
     * Checks if the current state allows stopping music playback.
     * 
     * @return true if music can be stopped from current state
     */
    boolean canStopMusic();

    /**
     * Checks if music is currently playing.
     * 
     * @return true if in a playing state
     */
    boolean isMusicPlaying();

    /**
     * Checks if the system is currently in an idle state.
     * 
     * @return true if in any idle state
     */
    boolean isIdle();

    /**
     * Checks if the system is currently processing (evaluating or generating).
     * 
     * @return true if in any active processing state
     */
    boolean isProcessing();

    /**
     * Forces a transition to an error fallback state.
     * 
     * This is used by error handlers to ensure the system returns to
     * a safe state after errors occur.
     * 
     * @param errorReason description of the error that occurred
     * @return the state that was transitioned to
     */
    MusicState transitionToErrorState(String errorReason);

    /**
     * Resets the state machine to initial state (IDLE_MONITORING).
     * 
     * This should be used during system initialization or complete resets.
     */
    void reset();
}
