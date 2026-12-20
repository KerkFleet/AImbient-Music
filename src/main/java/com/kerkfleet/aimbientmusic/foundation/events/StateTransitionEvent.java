package com.kerkfleet.aimbientmusic.foundation.events;

/**
 * Event published when the music state machine transitions between states.
 * 
 * This event allows other components to react to state changes without
 * directly coupling to the state machine implementation.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class StateTransitionEvent extends MusicEvent {

    private final String fromState;
    private final String toState;
    private final String reason;
    private final boolean successful;

    /**
     * Creates a new state transition event.
     * 
     * @param fromState  the previous state (may be null for initial state)
     * @param toState    the new state (must not be null)
     * @param reason     the reason for the transition (must not be null or empty)
     * @param successful whether the transition was successful
     * @throws IllegalArgumentException if toState is null or reason is null/empty
     */
    public StateTransitionEvent(String fromState, String toState,
            String reason, boolean successful) {
        super();
        if (toState == null) {
            throw new IllegalArgumentException("To state cannot be null");
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new IllegalArgumentException("Reason cannot be null or empty");
        }

        this.fromState = fromState;
        this.toState = toState;
        this.reason = reason;
        this.successful = successful;
    }

    /**
     * Convenience constructor for successful transitions.
     * 
     * @param fromState the previous state (may be null for initial state)
     * @param toState   the new state (must not be null)
     * @param reason    the reason for the transition (must not be null or empty)
     */
    public StateTransitionEvent(String fromState, String toState, String reason) {
        this(fromState, toState, reason, true);
    }

    /**
     * Gets the previous state.
     * 
     * @return the previous state, or null if this was the initial state
     */
    public String getFromState() {
        return fromState;
    }

    /**
     * Gets the new state.
     * 
     * @return the new state
     */
    public String getToState() {
        return toState;
    }

    /**
     * Gets the reason for the transition.
     * 
     * @return the transition reason
     */
    public String getReason() {
        return reason;
    }

    /**
     * Checks if the transition was successful.
     * 
     * @return true if transition succeeded, false if it was blocked or failed
     */
    public boolean isSuccessful() {
        return successful;
    }

    /**
     * Checks if this is the initial state transition.
     * 
     * @return true if this is the first state (fromState is null)
     */
    public boolean isInitialTransition() {
        return fromState == null;
    }

    /**
     * Checks if this is a state change (not a no-op transition).
     * 
     * @return true if the states are different
     */
    public boolean isStateChange() {
        if (fromState == null && toState == null) {
            return false;
        }
        if (fromState == null || toState == null) {
            return true;
        }
        return !fromState.equals(toState);
    }

    @Override
    public String toString() {
        String transition = isInitialTransition() ? String.format("INITIAL -> %s", toState)
                : String.format("%s -> %s", fromState, toState);

        return String.format("StateTransitionEvent{%s, reason='%s', successful=%b, id=%s}",
                transition,
                reason,
                successful,
                getEventId().toString().substring(0, 8));
    }
}
