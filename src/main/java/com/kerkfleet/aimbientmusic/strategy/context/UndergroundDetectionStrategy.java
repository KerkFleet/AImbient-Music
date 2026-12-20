package com.kerkfleet.aimbientmusic.strategy.context;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.validation.StrategyConfiguration;

/**
 * Advanced implementation of underground detection strategy.
 * 
 * This strategy uses multi-factor analysis to accurately detect when the player
 * is underground. Unlike primitive "canSeeSky" checks, this implementation
 * considers:
 * 
 * 1. Sky visibility (primary factor)
 * 2. Light level (underground is typically darker)
 * 3. Y-level relative to sea level
 * 4. Dimension characteristics (Nether has ceiling, End is open)
 * 5. Cave biomes (dripstone caves, lush caves, deep dark)
 * 6. Weighted confidence scoring
 * 
 * The strategy assigns weights to each factor and computes a confidence score
 * to determine underground status. This prevents false positives from:
 * - Surface structures with roofs
 * - Tree canopies
 * - Overhangs and cliffs
 * - Time of day darkness
 * 
 * All thresholds and weights are fully configurable via YAML.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class UndergroundDetectionStrategy implements IUndergroundDetectionStrategy {

    private static final Logger LOGGER = LogManager.getLogger(UndergroundDetectionStrategy.class);

    // Cave biome identifiers that indicate underground locations
    private static final Set<String> CAVE_BIOME_KEYWORDS = Set.of(
            "cave", "dripstone", "lush_caves", "deep_dark", "sculk");

    private final IConfigurationManager configManager;
    private final StrategyConfiguration strategyConfig;

    /**
     * Creates a new UndergroundDetectionStrategy.
     * 
     * @param configManager configuration manager for accessing underground
     *                      detection settings
     */
    public UndergroundDetectionStrategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.strategyConfig = createStrategyConfiguration();
    }

    @Override
    public UndergroundDetectionResult interpretContext(IGameState gameState) {
        LOGGER.debug("Detecting underground status for Y-level: {}, canSeeSky: {}, light: {}",
                gameState.getYLevel(), gameState.canSeeSky(), gameState.getLightLevel());

        try {
            if (!canInterpret(gameState)) {
                throw new ContextInterpretationException(
                        "Cannot interpret underground status from game state: " + gameState);
            }

            // Gather all factors for analysis
            boolean canSeeSky = gameState.canSeeSky();
            int yLevel = gameState.getYLevel();
            int seaLevel = gameState.getSeaLevel();
            int lightLevel = gameState.getLightLevel();
            String biomeId = gameState.getBiomeId();
            String dimensionId = gameState.getDimensionId();
            boolean dimensionHasCeiling = gameState.hasCeiling();

            // Calculate confidence score from multiple factors
            double confidenceScore = calculateUndergroundConfidence(
                    canSeeSky, yLevel, seaLevel, lightLevel, biomeId, dimensionId, dimensionHasCeiling);

            // Determine underground status based on confidence threshold
            double confidenceThreshold = configManager
                    .getConfig(MusicConfigDefaults.UndergroundDetection.CONFIDENCE_THRESHOLD);
            boolean isUnderground = confidenceScore >= confidenceThreshold;

            // Determine depth category
            String depthCategory = calculateDepthCategory(isUnderground, yLevel, seaLevel);

            // Determine primary reason for debugging
            String primaryReason = determinePrimaryReason(
                    canSeeSky, yLevel, seaLevel, lightLevel, biomeId, dimensionHasCeiling);

            UndergroundDetectionResult result = new UndergroundDetectionResult(
                    isUnderground, depthCategory, confidenceScore, primaryReason,
                    canSeeSky, yLevel, lightLevel);

            LOGGER.debug("Underground detection result: {}", result);
            return result;

        } catch (Exception e) {
            LOGGER.error("Error detecting underground status: {}", e.getMessage(), e);
            throw new ContextInterpretationException("Underground detection failed", e);
        }
    }

    @Override
    public boolean isUnderground(IGameState gameState) {
        return interpretContext(gameState).isUnderground();
    }

    @Override
    public String getUndergroundDepth(IGameState gameState) {
        return interpretContext(gameState).getDepthCategory();
    }

    @Override
    public double getDetectionConfidence(IGameState gameState) {
        return interpretContext(gameState).getConfidence();
    }

    @Override
    public boolean isSignificantUndergroundChange(IGameState oldState, IGameState newState) {
        if (oldState == null || newState == null) {
            return false;
        }

        boolean wasUnderground = isUnderground(oldState);
        boolean isNowUnderground = isUnderground(newState);

        // Check if underground status changed
        if (wasUnderground != isNowUnderground) {
            // Check if the change is significant based on confidence
            double oldConfidence = getDetectionConfidence(oldState);
            double newConfidence = getDetectionConfidence(newState);

            // Require both states to have reasonable confidence to avoid flicker
            double minConfidenceForChange = configManager.getConfig(
                    MusicConfigDefaults.UndergroundDetection.CHANGE_MIN_CONFIDENCE);

            // For underground states, confidence should be high (>= threshold)
            // For surface states, confidence should be low (< threshold, meaning
            // "confidently not underground")
            boolean oldStateConfident = wasUnderground ? oldConfidence >= minConfidenceForChange
                    : oldConfidence < (1.0 - minConfidenceForChange);

            boolean newStateConfident = isNowUnderground ? newConfidence >= minConfidenceForChange
                    : newConfidence < (1.0 - minConfidenceForChange);

            boolean isSignificant = oldStateConfident && newStateConfident;

            if (isSignificant) {
                LOGGER.debug("Significant underground change detected: {} -> {} (old conf: {}, new conf: {})",
                        wasUnderground, isNowUnderground, oldConfidence, newConfidence);
            }

            return isSignificant;
        }

        return false;
    }

    @Override
    public boolean canInterpret(IGameState gameState) {
        if (gameState == null || !gameState.isValid()) {
            return false;
        }

        // Need basic data to interpret underground status
        return gameState.getYLevel() >= -64 && gameState.getYLevel() <= 320;
    }

    @Override
    public StrategyConfiguration getConfiguration() {
        return strategyConfig;
    }

    /**
     * Calculates underground confidence using weighted multi-factor analysis.
     * 
     * @return confidence score (0.0 to 1.0)
     */
    private double calculateUndergroundConfidence(boolean canSeeSky, int yLevel, int seaLevel,
            int lightLevel, String biomeId, String dimensionId, boolean dimensionHasCeiling) {

        double totalWeight = 0.0;
        double weightedScore = 0.0;

        // Factor 1: Sky visibility (strongest indicator)
        double skyWeight = configManager.getConfig(MusicConfigDefaults.UndergroundDetection.SKY_VISIBILITY_WEIGHT);
        double skyScore = canSeeSky ? 0.0 : 1.0;
        weightedScore += skyScore * skyWeight;
        totalWeight += skyWeight;

        // Factor 2: Y-level relative to sea level
        double yLevelWeight = configManager.getConfig(MusicConfigDefaults.UndergroundDetection.Y_LEVEL_WEIGHT);
        double yLevelScore = calculateYLevelScore(yLevel, seaLevel);
        weightedScore += yLevelScore * yLevelWeight;
        totalWeight += yLevelWeight;

        // Factor 3: Light level
        double lightWeight = configManager.getConfig(MusicConfigDefaults.UndergroundDetection.LIGHT_LEVEL_WEIGHT);
        double lightScore = calculateLightLevelScore(lightLevel);
        weightedScore += lightScore * lightWeight;
        totalWeight += lightWeight;

        // Factor 4: Cave biome detection
        double biomeWeight = configManager.getConfig(MusicConfigDefaults.UndergroundDetection.BIOME_WEIGHT);
        double biomeScore = isCaveBiome(biomeId) ? 1.0 : 0.0;
        weightedScore += biomeScore * biomeWeight;
        totalWeight += biomeWeight;

        // Factor 5: Dimension with ceiling (e.g., Nether)
        if (dimensionHasCeiling) {
            double dimensionWeight = configManager.getConfig(MusicConfigDefaults.UndergroundDetection.DIMENSION_WEIGHT);
            // Nether is always considered "underground-like" but with lower confidence
            weightedScore += 0.6 * dimensionWeight;
            totalWeight += dimensionWeight;
        }

        // Calculate final confidence score (normalized)
        double confidence = totalWeight > 0 ? weightedScore / totalWeight : 0.0;

        LOGGER.debug("Underground confidence: {:.2f} (sky={}, yLevel={}, light={}, biome={}, dim={})",
                confidence, skyScore, yLevelScore, lightScore, biomeScore, dimensionHasCeiling);

        return Math.max(0.0, Math.min(1.0, confidence));
    }

    /**
     * Calculates Y-level score for underground detection.
     * 
     * Returns negative scores for above sea level to counter false positives
     * from sky occlusion (trees, overhangs, etc).
     * 
     * @return score (-1.0 to 1.0)
     */
    private double calculateYLevelScore(int yLevel, int seaLevel) {
        int belowSeaLevel = seaLevel - yLevel;

        if (belowSeaLevel < -20) {
            // Well above sea level (mountains, building) - strongly NOT underground
            return -0.8;
        } else if (belowSeaLevel < 0) {
            // Above sea level - NOT underground
            // This counters false positives from trees, overhangs, structures
            return -0.5;
        } else if (belowSeaLevel < 10) {
            // Just below sea level - low confidence
            return 0.2;
        } else if (belowSeaLevel < 30) {
            // Shallow underground - moderate confidence
            return 0.5;
        } else if (belowSeaLevel < 50) {
            // Mid-level caves - high confidence
            return 0.8;
        } else {
            // Deep caves - very high confidence
            return 1.0;
        }
    }

    /**
     * Calculates light level score for underground detection.
     * 
     * @return score (0.0 to 1.0)
     */
    private double calculateLightLevelScore(int lightLevel) {
        int darkThreshold = configManager.getConfig(MusicConfigDefaults.UndergroundDetection.DARK_LIGHT_THRESHOLD);
        int ambientThreshold = configManager
                .getConfig(MusicConfigDefaults.UndergroundDetection.AMBIENT_LIGHT_THRESHOLD);

        if (lightLevel <= darkThreshold) {
            // Very dark - strong underground indicator
            return 1.0;
        } else if (lightLevel <= ambientThreshold) {
            // Moderate light - could be underground with torches
            return 0.6;
        } else {
            // Bright - likely surface or well-lit area
            return 0.2;
        }
    }

    /**
     * Checks if a biome ID indicates a cave biome.
     */
    private boolean isCaveBiome(String biomeId) {
        if (biomeId == null) {
            return false;
        }

        String biomeLower = AsciiText.lower(biomeId);
        for (String keyword : CAVE_BIOME_KEYWORDS) {
            if (biomeLower.contains(keyword)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Calculates underground depth category.
     */
    private String calculateDepthCategory(boolean isUnderground, int yLevel, int seaLevel) {
        if (!isUnderground) {
            return "surface";
        }

        int belowSeaLevel = seaLevel - yLevel;

        if (yLevel < -50) {
            return "bedrock";
        } else if (belowSeaLevel > 50) {
            return "deep";
        } else if (belowSeaLevel > 30) {
            return "moderate";
        } else {
            return "shallow";
        }
    }

    /**
     * Determines the primary reason for the underground detection result.
     */
    private String determinePrimaryReason(boolean canSeeSky, int yLevel, int seaLevel,
            int lightLevel, String biomeId, boolean dimensionHasCeiling) {

        if (!canSeeSky && yLevel < seaLevel - 30) {
            return "No sky visibility and deep below sea level";
        } else if (!canSeeSky && isCaveBiome(biomeId)) {
            return "Cave biome with no sky visibility";
        } else if (!canSeeSky && lightLevel < 7) {
            return "No sky visibility with low light level";
        } else if (!canSeeSky) {
            return "No sky visibility";
        } else if (dimensionHasCeiling) {
            return "Dimension has natural ceiling";
        } else if (yLevel > seaLevel) {
            return "Sky visible and above sea level";
        } else {
            return "Sky visible";
        }
    }

    /**
     * Creates the strategy configuration metadata.
     */
    private StrategyConfiguration createStrategyConfiguration() {
        return StrategyConfiguration.builder()
                .withName("UndergroundDetectionStrategy")
                .withDescription("Multi-factor underground detection with confidence scoring")
                .withVersion("1.0.0")
                .withRequiredSettings(
                        MusicConfigDefaults.UndergroundDetection.SKY_VISIBILITY_WEIGHT.getPath(),
                        MusicConfigDefaults.UndergroundDetection.Y_LEVEL_WEIGHT.getPath(),
                        MusicConfigDefaults.UndergroundDetection.LIGHT_LEVEL_WEIGHT.getPath(),
                        MusicConfigDefaults.UndergroundDetection.BIOME_WEIGHT.getPath(),
                        MusicConfigDefaults.UndergroundDetection.DIMENSION_WEIGHT.getPath(),
                        MusicConfigDefaults.UndergroundDetection.CONFIDENCE_THRESHOLD.getPath(),
                        MusicConfigDefaults.UndergroundDetection.CHANGE_MIN_CONFIDENCE.getPath(),
                        MusicConfigDefaults.UndergroundDetection.DARK_LIGHT_THRESHOLD.getPath(),
                        MusicConfigDefaults.UndergroundDetection.AMBIENT_LIGHT_THRESHOLD.getPath())
                .build();
    }
}
