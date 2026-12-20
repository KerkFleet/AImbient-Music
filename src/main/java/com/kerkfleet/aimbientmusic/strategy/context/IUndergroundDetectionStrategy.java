package com.kerkfleet.aimbientmusic.strategy.context;

import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Strategy interface for detecting underground locations from game state.
 * 
 * Underground detection strategies analyze multiple factors to accurately
 * determine if the player is underground or in a cave. This is more
 * sophisticated
 * than just checking Y-level or sky visibility, as it considers:
 * 
 * - Sky visibility (primary indicator)
 * - Light level (underground tends to be darker)
 * - Y-level relative to sea level
 * - Height band (from height band strategy)
 * - Dimension characteristics (e.g., Nether has ceiling)
 * - Biome type (cave biomes like dripstone caves, deep dark)
 * - Context confidence scoring
 * 
 * The strategy uses configurable thresholds and weights to provide accurate
 * underground detection for various scenarios, including:
 * - Deep caves and caverns
 * - Shallow underground areas
 * - Natural caves vs structures
 * - Nether/End dimensions
 * - Surface structures with roofs
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IUndergroundDetectionStrategy extends IContextInterpretationStrategy<UndergroundDetectionResult> {

    /**
     * Interprets game state to detect underground status.
     * 
     * Uses multiple weighted factors to determine if the player is underground,
     * including sky visibility, light level, Y-level, biome type, and dimension.
     * 
     * @param gameState game state containing underground-related information
     * @return underground detection result with status and confidence
     * @throws ContextInterpretationException if interpretation fails
     */
    @Override
    UndergroundDetectionResult interpretContext(IGameState gameState);

    /**
     * Checks if the player is underground based on game state.
     * 
     * This is a convenience method that returns just the boolean result
     * without additional context information.
     * 
     * @param gameState the game state to analyze
     * @return true if player is underground
     */
    boolean isUnderground(IGameState gameState);

    /**
     * Gets the underground depth category.
     * 
     * Categories include:
     * - "surface" - Not underground
     * - "shallow" - Just below surface (0-30 blocks below sea level)
     * - "moderate" - Mid-level caves (30-50 blocks below sea level)
     * - "deep" - Deep caves (50+ blocks below sea level)
     * - "bedrock" - Near bedrock level
     * 
     * @param gameState the game state to analyze
     * @return underground depth category
     */
    String getUndergroundDepth(IGameState gameState);

    /**
     * Gets the confidence level of the underground detection.
     * 
     * Confidence is based on how many indicators agree on the underground status:
     * - 1.0: All indicators agree strongly
     * - 0.8-0.99: Strong indicators, minor disagreement
     * - 0.6-0.79: Moderate confidence, mixed signals
     * - 0.4-0.59: Low confidence, ambiguous situation
     * - <0.4: Very uncertain, conflicting indicators
     * 
     * @param gameState the game state to analyze
     * @return confidence level (0.0 to 1.0)
     */
    double getDetectionConfidence(IGameState gameState);

    /**
     * Checks if the underground status has changed significantly.
     * 
     * This helps with debouncing - only triggers when there's a clear
     * transition between underground and surface, not for minor fluctuations.
     * 
     * @param oldState previous game state
     * @param newState current game state
     * @return true if there's a significant underground status change
     */
    boolean isSignificantUndergroundChange(IGameState oldState, IGameState newState);

    /**
     * Gets the name of this interpretation strategy.
     * 
     * @return strategy name for identification and logging
     */
    @Override
    default String getStrategyName() {
        return "UndergroundDetectionStrategy";
    }

    /**
     * Gets the description of what this strategy interprets.
     * 
     * @return human-readable description of strategy purpose
     */
    @Override
    default String getDescription() {
        return "Detects underground locations using multi-factor analysis";
    }
}
