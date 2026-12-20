package com.kerkfleet.aimbientmusic.strategy.cooldown;

/**
 * Strategy for the random-range cooldown that spaces successful plays.
 *
 * A play window is recorded only after a track actually plays. A short
 * failure window is recorded when generation and the similar-track search
 * both fail. Checking the cooldown, rejecting a non-preemptive trigger, and
 * letting a preemptive trigger through must not start or replace a window.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface ICooldownStrategy {

    /**
     * Checks whether playback is allowed by the cooldown clock.
     *
     * True when no window has been recorded or the current window has elapsed.
     *
     * @param currentTimeMillis caller clock, in milliseconds
     * @return true when the cooldown does not block playback
     */
    boolean isCooldownComplete(long currentTimeMillis);

    /**
     * Reports whether {@code IDLE_COOLDOWN_WAITING} may return to monitoring.
     *
     * True when no window was recorded, or the recorded deadline is at or
     * before the current time. A cooldown state with no deadline is not a
     * wait. This query does not change state. Wiring calls it later and
     * performs the transition.
     *
     * @return true when the cooldown deadline has passed
     */
    default boolean hasCooldownDeadlinePassed() {
        return isCooldownComplete(System.currentTimeMillis());
    }

    /**
     * True when the cooldown window is still running.
     *
     * A failed play roll stays in {@code IDLE_COOLDOWN_WAITING} in that case.
     *
     * @return true when the deadline has not passed
     */
    default boolean isCooldownIncomplete() {
        return !hasCooldownDeadlinePassed();
    }

    /**
     * Gets the time left in the current window.
     *
     * @param currentTimeMillis caller clock, in milliseconds
     * @return remaining milliseconds, or zero when the cooldown is complete
     */
    long getRemainingMillis(long currentTimeMillis);

    /**
     * Rolls and stores the next cooldown window.
     *
     * Call this only after a successful play. The previous window is replaced.
     *
     * @param currentTimeMillis time of the successful play, in milliseconds
     */
    default void recordSuccessfulPlay(long currentTimeMillis) {
        recordSuccessfulPlay(currentTimeMillis, false);
    }

    /**
     * Rolls and stores the next cooldown window.
     *
     * Adaptive strategies may shorten the window when {@code highActivity}
     * is true. The previous window is replaced.
     *
     * @param currentTimeMillis time of the successful play, in milliseconds
     * @param highActivity      true when the player is very active
     */
    void recordSuccessfulPlay(long currentTimeMillis, boolean highActivity);

    /**
     * Starts a short cooldown after generation and the similar-track search both fail.
     *
     * This does not count as a successful play and does not roll the play-duration
     * range. An open play window that is already longer is left in place.
     *
     * @param currentTimeMillis time of the failure, in milliseconds
     */
    void recordGenerationFailure(long currentTimeMillis);

    /**
     * Clears the active window and any play history.
     */
    void reset();

    /**
     * Gets the strategy name for logs and configuration.
     *
     * @return strategy name
     */
    String getStrategyName();

    /**
     * Gets a short description of how this strategy spaces plays.
     *
     * @return human-readable description
     */
    String getDescription();
}
