package com.kerkfleet.aimbientmusic.state;

/**
 * Hierarchical state enumeration for the music system.
 * 
 * This enum represents the complete state machine for music playback,
 * including both high-level and detailed sub-states to prevent conflicts
 * and ensure proper sequencing of operations.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public enum MusicState {

    // === IDLE STATES ===

    /**
     * System is idle, monitoring for context changes.
     * This is the default state when no music activity is occurring.
     */
    IDLE_MONITORING("idle", "monitoring", true, false),

    /**
     * System is in cooldown period, waiting before next evaluation.
     * Music evaluation is temporarily suspended.
     */
    IDLE_COOLDOWN_WAITING("idle", "cooldown_waiting", true, false),

    // === ACTIVE STATES ===

    /**
     * System is evaluating whether to play music.
     * Checking cooldown status before proceeding.
     */
    ACTIVE_EVALUATING_CHECKING_COOLDOWN("active.evaluating", "checking_cooldown", false, false),

    /**
     * System is rolling probability to determine if music should play.
     */
    ACTIVE_EVALUATING_ROLLING_PROBABILITY("active.evaluating", "rolling_probability", false, false),

    /**
     * System is selecting which track to play.
     */
    ACTIVE_EVALUATING_SELECTING_TRACK("active.evaluating", "selecting_track", false, false),

    /**
     * System is processing audio - generating a new track via API.
     */
    ACTIVE_PROCESSING_GENERATING_TRACK("active.processing", "generating_track", false, false),

    /**
     * System is processing audio - loading track from disk.
     */
    ACTIVE_PROCESSING_LOADING_TRACK("active.processing", "loading_track", false, false),

    /**
     * System is processing audio - preparing playback systems.
     */
    ACTIVE_PROCESSING_PREPARING_PLAYBACK("active.processing", "preparing_playback", false, false),

    /**
     * Music is actively playing.
     */
    ACTIVE_PLAYING_AUDIO_ACTIVE("active.playing", "audio_active", false, true),

    /**
     * Music is transitioning (fading in/out, crossfading).
     */
    ACTIVE_PLAYING_TRANSITIONING("active.playing", "transitioning", false, true);

    private final String category;
    private final String subState;
    private final boolean isIdle;
    private final boolean isMusicPlaying;

    MusicState(String category, String subState, boolean isIdle, boolean isMusicPlaying) {
        this.category = category;
        this.subState = subState;
        this.isIdle = isIdle;
        this.isMusicPlaying = isMusicPlaying;
    }

    /**
     * Gets the high-level category of this state.
     * 
     * @return category (e.g., "idle", "active.evaluating", "active.processing",
     *         "active.playing")
     */
    public String getCategory() {
        return category;
    }

    /**
     * Gets the specific sub-state name.
     * 
     * @return sub-state name
     */
    public String getSubState() {
        return subState;
    }

    /**
     * Checks if this is an idle state.
     * 
     * @return true if system is idle
     */
    public boolean isIdle() {
        return isIdle;
    }

    /**
     * Checks if music is currently playing in this state.
     * 
     * @return true if music is playing
     */
    public boolean isMusicPlaying() {
        return isMusicPlaying;
    }

    /**
     * Checks if this state allows new context evaluation.
     * 
     * @return true if context can be evaluated
     */
    public boolean allowsContextEvaluation() {
        return this == IDLE_MONITORING || this == ACTIVE_PLAYING_AUDIO_ACTIVE;
    }

    /**
     * Checks if this state allows music playback to start.
     * 
     * @return true if music can be started
     */
    public boolean allowsMusicStart() {
        return isIdle() || this == ACTIVE_PROCESSING_PREPARING_PLAYBACK;
    }

    /**
     * Checks if this state allows music playback to stop.
     * 
     * @return true if music can be stopped
     */
    public boolean allowsMusicStop() {
        return isMusicPlaying();
    }

    /**
     * Checks if this is a processing state.
     * 
     * @return true if system is actively processing
     */
    public boolean isProcessing() {
        return category.startsWith("active.") && !isMusicPlaying();
    }

    /**
     * Checks if this is an evaluating state.
     * 
     * @return true if system is evaluating music decisions
     */
    public boolean isEvaluating() {
        return category.equals("active.evaluating");
    }

    /**
     * Checks if this is an audio processing state.
     * 
     * @return true if system is processing audio
     */
    public boolean isAudioProcessing() {
        return category.equals("active.processing");
    }

    /**
     * Checks if this is a playing state.
     * 
     * @return true if system is in playing mode
     */
    public boolean isPlaying() {
        return category.equals("active.playing");
    }

    /**
     * Gets the next logical state after successful completion.
     * 
     * @return the next state, or null if no automatic transition
     */
    public MusicState getNextState() {
        switch (this) {
            case IDLE_MONITORING:
                return ACTIVE_EVALUATING_CHECKING_COOLDOWN;
            case ACTIVE_EVALUATING_CHECKING_COOLDOWN:
                return ACTIVE_EVALUATING_ROLLING_PROBABILITY;
            case ACTIVE_EVALUATING_ROLLING_PROBABILITY:
                return ACTIVE_EVALUATING_SELECTING_TRACK;
            case ACTIVE_EVALUATING_SELECTING_TRACK:
                return ACTIVE_PROCESSING_GENERATING_TRACK; // or LOADING_TRACK
            case ACTIVE_PROCESSING_GENERATING_TRACK:
            case ACTIVE_PROCESSING_LOADING_TRACK:
                return ACTIVE_PROCESSING_PREPARING_PLAYBACK;
            case ACTIVE_PROCESSING_PREPARING_PLAYBACK:
                return ACTIVE_PLAYING_AUDIO_ACTIVE;
            case ACTIVE_PLAYING_TRANSITIONING:
                return ACTIVE_PLAYING_AUDIO_ACTIVE;
            default:
                return null; // No automatic transition
        }
    }

    /**
     * Gets the fallback state if an error occurs.
     * 
     * @return the error fallback state
     */
    public MusicState getErrorFallbackState() {
        if (isMusicPlaying()) {
            return IDLE_MONITORING; // Stop music and return to monitoring
        } else {
            return IDLE_COOLDOWN_WAITING; // Wait before trying again
        }
    }

    @Override
    public String toString() {
        return String.format("%s.%s", category, subState);
    }
}
