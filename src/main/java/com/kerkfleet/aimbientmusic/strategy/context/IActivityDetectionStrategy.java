package com.kerkfleet.aimbientmusic.strategy.context;

import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Strategy interface for detecting player activities from game state.
 * 
 * This strategy analyzes various aspects of the game state to determine
 * what the player is currently doing. It considers equipment, movement,
 * location, and other contextual information to provide accurate activity
 * detection for music generation decisions.
 * 
 * Activities detected include but are not limited to:
 * - Mining (with pickaxe, underground)
 * - Fishing (with fishing rod, near water)
 * - Building (with building blocks, sneaking)
 * - Farming (with hoe, in agricultural areas)
 * - Exploring (sprinting, in new areas)
 * - Swimming (in water)
 * - Flying (creative/elytra)
 * - Trading (near villages)
 * - Combat (handled separately by combat strategy)
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IActivityDetectionStrategy extends IContextInterpretationStrategy<ActivityDetectionResult> {

    /**
     * Detects the current player activity from game state.
     * 
     * @param gameState the raw game state to analyze
     * @return result containing the detected activity and confidence level
     * @throws ContextInterpretationException if activity detection fails
     */
    ActivityDetectionResult detectActivity(IGameState gameState);

    /**
     * Gets the confidence level for a specific activity detection.
     * 
     * @param gameState the game state to analyze
     * @param activity  the activity to check confidence for
     * @return confidence level (0.0 to 1.0)
     */
    double getActivityConfidence(IGameState gameState, String activity);

    /**
     * Gets all possible activities this strategy can detect.
     * 
     * @return array of activity names this strategy supports
     */
    String[] getSupportedActivities();

    /**
     * Checks if the strategy can detect a specific activity.
     * 
     * @param activity the activity name to check
     * @return true if this strategy can detect the activity
     */
    boolean canDetectActivity(String activity);

    /**
     * Gets the name of this interpretation strategy.
     * 
     * @return strategy name for identification and logging
     */
    @Override
    default String getStrategyName() {
        return getClass().getSimpleName();
    }

    /**
     * Gets the description of what this strategy interprets.
     * 
     * @return human-readable description of strategy purpose
     */
    @Override
    default String getDescription() {
        return "Detects player activities from game state";
    }
}
