package com.kerkfleet.aimbientmusic.strategy.context;

import java.util.Objects;

/**
 * Result of height band interpretation containing band information and context.
 * 
 * This immutable class encapsulates the result of interpreting a Y-level
 * into a meaningful height band with associated musical context description.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class HeightBandResult {

    private final String heightBand;
    private final String contextDescription;
    private final int yLevel;

    /**
     * Creates a new height band result.
     * 
     * @param heightBand         the height band name (e.g., "surface", "bedrock")
     * @param contextDescription musical context description for AI generation
     * @param yLevel             the Y-level that was interpreted
     */
    public HeightBandResult(String heightBand, String contextDescription, int yLevel) {
        this.heightBand = Objects.requireNonNull(heightBand, "heightBand cannot be null");
        this.contextDescription = Objects.requireNonNull(contextDescription, "contextDescription cannot be null");
        this.yLevel = yLevel;
    }

    /**
     * Gets the height band name.
     * 
     * @return height band name (e.g., "surface", "bedrock")
     */
    public String getHeightBand() {
        return heightBand;
    }

    /**
     * Gets the musical context description.
     * 
     * @return context description for AI music generation
     */
    public String getContextDescription() {
        return contextDescription;
    }

    /**
     * Gets the Y-level that was interpreted.
     * 
     * @return Y-level coordinate
     */
    public int getYLevel() {
        return yLevel;
    }

    /**
     * Creates a transition result from this result to a new band.
     * 
     * This method is used by the pipeline to create transition-aware results
     * when comparing contexts. The pipeline handles state management.
     * 
     * @param newBand               the new height band
     * @param newContextDescription the new context description
     * @param newYLevel             the new Y-level
     * @return new height band result representing the transition
     */
    public HeightBandResult transitionTo(String newBand, String newContextDescription, int newYLevel) {
        return new HeightBandResult(newBand, newContextDescription, newYLevel);
    }

    /**
     * Checks if this height band is underground.
     * 
     * @return true if this represents an underground height band
     */
    public boolean isUnderground() {
        return "bedrock".equals(heightBand) ||
                "deepslate".equals(heightBand) ||
                "stone".equals(heightBand);
    }

    /**
     * Checks if this height band is above ground.
     * 
     * @return true if this represents an above-ground height band
     */
    public boolean isAboveGround() {
        return "surface".equals(heightBand) ||
                "mountains".equals(heightBand) ||
                "sky".equals(heightBand);
    }

    /**
     * Gets a summary string for logging and debugging.
     * 
     * @return summary string
     */
    public String getSummary() {
        return String.format("Height band: %s (Y=%d)", heightBand, yLevel);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        HeightBandResult that = (HeightBandResult) o;
        return yLevel == that.yLevel &&
                Objects.equals(heightBand, that.heightBand) &&
                Objects.equals(contextDescription, that.contextDescription);
    }

    @Override
    public int hashCode() {
        return Objects.hash(heightBand, contextDescription, yLevel);
    }

    @Override
    public String toString() {
        return "HeightBandResult{" +
                "heightBand='" + heightBand + '\'' +
                ", yLevel=" + yLevel +
                '}';
    }
}
