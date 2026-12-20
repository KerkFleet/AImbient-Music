package com.kerkfleet.aimbientmusic.strategy.context;

import java.util.Objects;

/**
 * Result of underground detection strategy interpretation.
 * 
 * This immutable class contains the results of analyzing game state
 * to determine if the player is underground. It includes:
 * - Underground status (boolean)
 * - Underground depth category
 * - Detection confidence level
 * - Contributing factors for debugging
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class UndergroundDetectionResult {

    private final boolean underground;
    private final String depthCategory;
    private final double confidence;
    private final String primaryReason;
    private final boolean canSeeSky;
    private final int yLevel;
    private final int lightLevel;

    /**
     * Creates a new UndergroundDetectionResult.
     * 
     * @param underground   true if player is underground
     * @param depthCategory the underground depth category
     * @param confidence    detection confidence (0.0 to 1.0)
     * @param primaryReason primary reason for the detection result
     * @param canSeeSky     whether sky is visible
     * @param yLevel        player's Y-level
     * @param lightLevel    current light level
     */
    public UndergroundDetectionResult(boolean underground, String depthCategory, double confidence,
            String primaryReason, boolean canSeeSky, int yLevel, int lightLevel) {
        this.underground = underground;
        this.depthCategory = Objects.requireNonNull(depthCategory, "depthCategory cannot be null");
        this.confidence = Math.max(0.0, Math.min(1.0, confidence)); // Clamp to [0,1]
        this.primaryReason = Objects.requireNonNull(primaryReason, "primaryReason cannot be null");
        this.canSeeSky = canSeeSky;
        this.yLevel = yLevel;
        this.lightLevel = lightLevel;
    }

    /**
     * Gets whether the player is underground.
     * 
     * @return true if underground
     */
    public boolean isUnderground() {
        return underground;
    }

    /**
     * Gets the underground depth category.
     * 
     * Categories: "surface", "shallow", "moderate", "deep", "bedrock"
     * 
     * @return depth category
     */
    public String getDepthCategory() {
        return depthCategory;
    }

    /**
     * Gets the detection confidence level.
     * 
     * @return confidence (0.0 to 1.0)
     */
    public double getConfidence() {
        return confidence;
    }

    /**
     * Gets the primary reason for this detection result.
     * 
     * This helps with debugging and understanding why the strategy
     * made a particular decision.
     * 
     * @return human-readable reason
     */
    public String getPrimaryReason() {
        return primaryReason;
    }

    /**
     * Gets whether sky is visible.
     * 
     * @return true if can see sky
     */
    public boolean canSeeSky() {
        return canSeeSky;
    }

    /**
     * Gets the player's Y-level.
     * 
     * @return Y-level
     */
    public int getYLevel() {
        return yLevel;
    }

    /**
     * Gets the current light level.
     * 
     * @return light level (0-15)
     */
    public int getLightLevel() {
        return lightLevel;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        UndergroundDetectionResult that = (UndergroundDetectionResult) o;
        return underground == that.underground &&
                Double.compare(that.confidence, confidence) == 0 &&
                canSeeSky == that.canSeeSky &&
                yLevel == that.yLevel &&
                lightLevel == that.lightLevel &&
                Objects.equals(depthCategory, that.depthCategory) &&
                Objects.equals(primaryReason, that.primaryReason);
    }

    @Override
    public int hashCode() {
        return Objects.hash(underground, depthCategory, confidence, primaryReason, canSeeSky, yLevel, lightLevel);
    }

    @Override
    public String toString() {
        return "UndergroundDetectionResult{" +
                "underground=" + underground +
                ", depth='" + depthCategory + '\'' +
                ", confidence=" + String.format("%.2f", confidence) +
                ", reason='" + primaryReason + '\'' +
                ", canSeeSky=" + canSeeSky +
                ", yLevel=" + yLevel +
                ", light=" + lightLevel +
                '}';
    }
}
