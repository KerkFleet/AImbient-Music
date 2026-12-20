package com.kerkfleet.aimbientmusic.strategy.probability;

/**
 * Strategy for the two probability rolls in the music algorithm.
 *
 * The first roll decides whether a trigger plays music. The second roll,
 * used only after the first succeeds, decides whether that play is a newly
 * generated track or a reuse of a saved one.
 *
 * A probability of {@code <= 0} or {@code NaN} is quiet: the roll fails and
 * does not draw a random number. A probability of {@code >= 1} succeeds
 * without a draw.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IProbabilityStrategy {

    /**
     * Rolls whether music should play for a trigger probability.
     *
     * Uses no recent-activity or idle-time adjustment.
     *
     * @param triggerProbability configured chance from 0.0 to 1.0
     * @return true when music should play
     */
    boolean rollForPlayback(double triggerProbability);

    /**
     * Rolls whether music should play, applying adaptive adjustments
     * described by {@code context} before the draw.
     *
     * @param triggerProbability configured chance from 0.0 to 1.0
     * @param context            recent-activity and idle-time inputs; null is
     *                           treated as no adjustment
     * @return true when music should play
     */
    boolean rollForPlayback(double triggerProbability, ProbabilityContext context);

    /**
     * Rolls whether a successful play should generate a new track.
     *
     * This roll is not adjusted by the playback multipliers. {@code <= 0} or
     * {@code NaN} reuses a saved track. {@code >= 1} always generates.
     *
     * @param newGenerationProbability configured chance from 0.0 to 1.0
     * @return true when a new track should be generated
     */
    boolean rollForNewGeneration(double newGenerationProbability);

    /**
     * Gets the name of this probability strategy.
     *
     * @return strategy name for logging and configuration
     */
    String getStrategyName();
}
