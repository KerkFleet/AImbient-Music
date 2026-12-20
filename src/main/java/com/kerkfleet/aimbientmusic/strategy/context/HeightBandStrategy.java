package com.kerkfleet.aimbientmusic.strategy.context;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.validation.StrategyConfiguration;

/**
 * Basic implementation of height band interpretation strategy.
 * 
 * This strategy converts raw Y-level coordinates into meaningful height bands
 * using configurable Y-level thresholds. The height bands provide musical
 * context for AI generation and follow the exact Algorithm.md specification:
 * 
 * - "bedrock" (Y < -32): Deep underground, void proximity
 * - "deepslate" (-32 ≤ Y < 0): Deepslate layer, deep caves
 * - "stone" (0 ≤ Y < 63): Stone layer, underground
 * - "surface" (63 ≤ Y ≤ 100): Sea level, surface world
 * - "mountains" (100 < Y ≤ 250): Mountain heights, elevated terrain
 * - "sky" (Y > 250): Sky building, extreme heights
 * 
 * All thresholds and context descriptions are fully configurable via YAML.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class HeightBandStrategy implements IHeightBandStrategy {

    private static final Logger LOGGER = LogManager.getLogger(HeightBandStrategy.class);

    // Height band names (constants for consistency)
    private static final String BEDROCK_BAND = "bedrock";
    private static final String DEEPSLATE_BAND = "deepslate";
    private static final String STONE_BAND = "stone";
    private static final String SURFACE_BAND = "surface";
    private static final String MOUNTAINS_BAND = "mountains";
    private static final String SKY_BAND = "sky";

    // All height bands in order from lowest to highest
    private static final String[] ALL_HEIGHT_BANDS = {
            BEDROCK_BAND, DEEPSLATE_BAND, STONE_BAND, SURFACE_BAND, MOUNTAINS_BAND, SKY_BAND
    };

    private final IConfigurationManager configManager;
    private final StrategyConfiguration strategyConfig;

    /**
     * Creates a new HeightBandStrategy.
     * 
     * @param configManager configuration manager for accessing height band settings
     */
    public HeightBandStrategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.strategyConfig = createStrategyConfiguration();
    }

    @Override
    public HeightBandResult interpretContext(IGameState gameState) {
        LOGGER.debug("Interpreting height band for Y-level: {}", gameState.getYLevel());

        try {
            if (!canInterpret(gameState)) {
                throw new ContextInterpretationException("Cannot interpret height band from game state: " + gameState);
            }

            int yLevel = gameState.getYLevel();
            String heightBand = getHeightBand(yLevel);
            String context = getHeightBandContext(heightBand);

            HeightBandResult result = new HeightBandResult(heightBand, context, yLevel);

            LOGGER.debug("Height band interpretation result: {}", result);
            return result;

        } catch (Exception e) {
            LOGGER.error("Error interpreting height band for Y-level {}: {}",
                    gameState.getYLevel(), e.getMessage(), e);
            throw new ContextInterpretationException("Height band interpretation failed", e);
        }
    }

    @Override
    public String getHeightBand(int yLevel) {
        // Load thresholds from configuration
        int bedrockMaxY = configManager.getConfig(MusicConfigDefaults.HeightBands.BEDROCK_MAX_Y);
        int deepslateMinY = configManager.getConfig(MusicConfigDefaults.HeightBands.DEEPSLATE_MIN_Y);
        int deepslateMaxY = configManager.getConfig(MusicConfigDefaults.HeightBands.DEEPSLATE_MAX_Y);
        int stoneMinY = configManager.getConfig(MusicConfigDefaults.HeightBands.STONE_MIN_Y);
        int stoneMaxY = configManager.getConfig(MusicConfigDefaults.HeightBands.STONE_MAX_Y);
        int surfaceMinY = configManager.getConfig(MusicConfigDefaults.HeightBands.SURFACE_MIN_Y);
        int surfaceMaxY = configManager.getConfig(MusicConfigDefaults.HeightBands.SURFACE_MAX_Y);
        int mountainsMinY = configManager.getConfig(MusicConfigDefaults.HeightBands.MOUNTAINS_MIN_Y);
        int mountainsMaxY = configManager.getConfig(MusicConfigDefaults.HeightBands.MOUNTAINS_MAX_Y);
        int skyMinY = configManager.getConfig(MusicConfigDefaults.HeightBands.SKY_MIN_Y);

        // Apply height band logic based on configured thresholds
        if (yLevel < bedrockMaxY) {
            return BEDROCK_BAND;
        } else if (yLevel >= deepslateMinY && yLevel < deepslateMaxY) {
            return DEEPSLATE_BAND;
        } else if (yLevel >= stoneMinY && yLevel < stoneMaxY) {
            return STONE_BAND;
        } else if (yLevel >= surfaceMinY && yLevel <= surfaceMaxY) {
            return SURFACE_BAND;
        } else if (yLevel > mountainsMinY && yLevel <= mountainsMaxY) {
            return MOUNTAINS_BAND;
        } else if (yLevel > skyMinY) {
            return SKY_BAND;
        } else {
            // Fallback for gaps in configuration (should not happen with proper config)
            LOGGER.warn("Y-level {} does not fit any configured height band, defaulting to surface", yLevel);
            return SURFACE_BAND;
        }
    }

    @Override
    public String getHeightBandContext(String heightBand) {
        switch (heightBand) {
            case BEDROCK_BAND:
                return configManager.getConfig(MusicConfigDefaults.HeightBands.BEDROCK_MUSICAL_CONTEXT);
            case DEEPSLATE_BAND:
                return configManager.getConfig(MusicConfigDefaults.HeightBands.DEEPSLATE_MUSICAL_CONTEXT);
            case STONE_BAND:
                return configManager.getConfig(MusicConfigDefaults.HeightBands.STONE_MUSICAL_CONTEXT);
            case SURFACE_BAND:
                return configManager.getConfig(MusicConfigDefaults.HeightBands.SURFACE_MUSICAL_CONTEXT);
            case MOUNTAINS_BAND:
                return configManager.getConfig(MusicConfigDefaults.HeightBands.MOUNTAINS_MUSICAL_CONTEXT);
            case SKY_BAND:
                return configManager.getConfig(MusicConfigDefaults.HeightBands.SKY_MUSICAL_CONTEXT);
            default:
                LOGGER.warn("Unknown height band '{}', returning default context", heightBand);
                return "Unknown elevation";
        }
    }

    @Override
    public boolean isSignificantHeightChange(int oldYLevel, int newYLevel) {
        String oldBand = getHeightBand(oldYLevel);
        String newBand = getHeightBand(newYLevel);

        // A height change is significant if it crosses height band boundaries
        boolean isSignificant = !oldBand.equals(newBand);

        if (isSignificant) {
            LOGGER.debug("Significant height change detected: {} (Y={}) -> {} (Y={})",
                    oldBand, oldYLevel, newBand, newYLevel);
        }

        return isSignificant;
    }

    @Override
    public String[] getAllHeightBands() {
        return ALL_HEIGHT_BANDS.clone(); // Return defensive copy
    }

    @Override
    public Integer getTransitionThreshold(String fromBand, String toBand) {
        // Validate band names
        if (!isValidHeightBand(fromBand) || !isValidHeightBand(toBand)) {
            return null;
        }

        // Find the threshold between the two bands
        // This is a simplified implementation - could be more sophisticated
        try {
            switch (fromBand + "->" + toBand) {
                case BEDROCK_BAND + "->" + DEEPSLATE_BAND:
                    return configManager.getConfig(MusicConfigDefaults.HeightBands.BEDROCK_MAX_Y);
                case DEEPSLATE_BAND + "->" + STONE_BAND:
                    return configManager.getConfig(MusicConfigDefaults.HeightBands.DEEPSLATE_MAX_Y);
                case STONE_BAND + "->" + SURFACE_BAND:
                    return configManager.getConfig(MusicConfigDefaults.HeightBands.STONE_MAX_Y);
                case SURFACE_BAND + "->" + MOUNTAINS_BAND:
                    return configManager.getConfig(MusicConfigDefaults.HeightBands.SURFACE_MAX_Y);
                case MOUNTAINS_BAND + "->" + SKY_BAND:
                    return configManager.getConfig(MusicConfigDefaults.HeightBands.MOUNTAINS_MAX_Y);
                default:
                    // For reverse transitions or non-adjacent bands, return null
                    return null;
            }
        } catch (Exception e) {
            LOGGER.warn("Error getting transition threshold from {} to {}: {}",
                    fromBand, toBand, e.getMessage());
            return null;
        }
    }

    @Override
    public boolean canInterpret(IGameState gameState) {
        if (gameState == null) {
            return false;
        }

        // Basic validation - Y-level should be within reasonable Minecraft bounds
        int yLevel = gameState.getYLevel();
        return yLevel >= -64 && yLevel <= 320; // Modern Minecraft Y bounds
    }

    @Override
    public String getStrategyName() {
        return "HeightBandStrategy";
    }

    @Override
    public String getDescription() {
        return "Converts Y-levels to height bands using configurable thresholds";
    }

    @Override
    public StrategyConfiguration getConfiguration() {
        return strategyConfig;
    }

    /**
     * Creates the strategy configuration metadata.
     */
    private StrategyConfiguration createStrategyConfiguration() {
        return StrategyConfiguration.builder()
                .withName("HeightBandStrategy")
                .withDescription("Converts Y-levels to height bands using configurable thresholds")
                .withVersion("1.0.0")
                .withRequiredSettings(
                        MusicConfigDefaults.HeightBands.BEDROCK_MAX_Y.getPath(),
                        MusicConfigDefaults.HeightBands.DEEPSLATE_MIN_Y.getPath(),
                        MusicConfigDefaults.HeightBands.DEEPSLATE_MAX_Y.getPath(),
                        MusicConfigDefaults.HeightBands.STONE_MIN_Y.getPath(),
                        MusicConfigDefaults.HeightBands.STONE_MAX_Y.getPath(),
                        MusicConfigDefaults.HeightBands.SURFACE_MIN_Y.getPath(),
                        MusicConfigDefaults.HeightBands.SURFACE_MAX_Y.getPath(),
                        MusicConfigDefaults.HeightBands.MOUNTAINS_MIN_Y.getPath(),
                        MusicConfigDefaults.HeightBands.MOUNTAINS_MAX_Y.getPath(),
                        MusicConfigDefaults.HeightBands.SKY_MIN_Y.getPath(),
                        MusicConfigDefaults.HeightBands.BEDROCK_MUSICAL_CONTEXT.getPath(),
                        MusicConfigDefaults.HeightBands.DEEPSLATE_MUSICAL_CONTEXT.getPath(),
                        MusicConfigDefaults.HeightBands.STONE_MUSICAL_CONTEXT.getPath(),
                        MusicConfigDefaults.HeightBands.SURFACE_MUSICAL_CONTEXT.getPath(),
                        MusicConfigDefaults.HeightBands.MOUNTAINS_MUSICAL_CONTEXT.getPath(),
                        MusicConfigDefaults.HeightBands.SKY_MUSICAL_CONTEXT.getPath())
                .build();
    }

    /**
     * Validates if a height band name is valid.
     */
    private boolean isValidHeightBand(String heightBand) {
        if (heightBand == null) {
            return false;
        }

        for (String validBand : ALL_HEIGHT_BANDS) {
            if (validBand.equals(heightBand)) {
                return true;
            }
        }
        return false;
    }
}
