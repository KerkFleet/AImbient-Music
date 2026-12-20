package com.kerkfleet.aimbientmusic.strategy.probability;

/**
 * Inputs for an adaptive playback-probability roll.
 *
 * Recent activity lowers the chance of another track. Minutes since the last
 * play raise it once a configured idle threshold is passed. {@link #none()}
 * applies neither adjustment.
 *
 * This object does not read configuration. The strategy owns the multipliers.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ProbabilityContext {

    private final boolean recentActivity;
    private final double minutesSinceLastPlay;

    private ProbabilityContext(boolean recentActivity, double minutesSinceLastPlay) {
        this.recentActivity = recentActivity;
        this.minutesSinceLastPlay = minutesSinceLastPlay;
    }

    /**
     * Creates a context with no recent activity and no idle time.
     *
     * @return empty adjustment context
     */
    public static ProbabilityContext none() {
        return new ProbabilityContext(false, 0.0);
    }

    /**
     * Creates a context with the given adjustment inputs.
     *
     * @param recentActivity        true when many triggers have fired recently
     * @param minutesSinceLastPlay  minutes since the last successful play
     * @return adjustment context
     */
    public static ProbabilityContext of(boolean recentActivity, double minutesSinceLastPlay) {
        return new ProbabilityContext(recentActivity, minutesSinceLastPlay);
    }

    /**
     * Checks whether recent trigger activity should reduce the chance.
     *
     * @return true when the recent-activity multiplier applies
     */
    public boolean hasRecentActivity() {
        return recentActivity;
    }

    /**
     * Gets how long it has been since music last played.
     *
     * @return minutes since the last play; negative values are ignored
     */
    public double getMinutesSinceLastPlay() {
        return minutesSinceLastPlay;
    }
}
