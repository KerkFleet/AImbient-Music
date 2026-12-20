package com.kerkfleet.aimbientmusic.strategy.context;

import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Strategy interface for interpreting Y-level into height bands.
 * 
 * Height band strategies convert raw Y-coordinate values into meaningful
 * height categories that provide musical context for AI generation.
 * The height bands are fully configurable via YAML configuration.
 * 
 * From Algorithm.md, the height bands are:
 * - "bedrock" (Y < -32): Deep underground, void proximity
 * - "deepslate" (-32 ≤ Y < 0): Deepslate layer, deep caves
 * - "stone" (0 ≤ Y < 63): Stone layer, underground
 * - "surface" (63 ≤ Y ≤ 100): Sea level, surface world
 * - "mountains" (100 < Y ≤ 250): Mountain heights, elevated terrain
 * - "sky" (Y > 250): Sky building, extreme heights
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IHeightBandStrategy extends IContextInterpretationStrategy<HeightBandResult> {

    /**
     * Interprets the Y-level from game state into a height band.
     * 
     * Uses configured Y-level thresholds to categorize the player's
     * current height into meaningful bands for music generation.
     * 
     * @param gameState game state containing Y-level information
     * @return height band result with band name and context description
     */
    @Override
    HeightBandResult interpretContext(IGameState gameState);

    /**
     * Gets the height band for a specific Y-level.
     * 
     * This method allows direct height band lookup without
     * requiring a full game state object.
     * 
     * @param yLevel the Y coordinate to categorize
     * @return height band name (e.g., "surface", "bedrock")
     */
    String getHeightBand(int yLevel);

    /**
     * Gets the musical context description for a height band.
     * 
     * @param heightBand the height band name
     * @return musical context description for AI prompt generation
     */
    String getHeightBandContext(String heightBand);

    /**
     * Checks if the given Y-level represents a significant height change.
     * 
     * This method determines if a Y-level change is significant enough
     * to trigger a height band transition.
     * 
     * @param oldYLevel previous Y-level
     * @param newYLevel current Y-level
     * @return true if this represents a significant height change
     */
    boolean isSignificantHeightChange(int oldYLevel, int newYLevel);

    /**
     * Gets all configured height bands in order from lowest to highest.
     * 
     * @return array of height band names in Y-level order
     */
    String[] getAllHeightBands();

    /**
     * Gets the Y-level threshold for a specific height band transition.
     * 
     * @param fromBand the lower height band
     * @param toBand   the higher height band
     * @return Y-level threshold for transition, or null if invalid transition
     */
    Integer getTransitionThreshold(String fromBand, String toBand);
}
