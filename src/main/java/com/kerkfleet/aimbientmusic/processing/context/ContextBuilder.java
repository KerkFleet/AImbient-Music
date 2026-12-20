package com.kerkfleet.aimbientmusic.processing.context;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.List;
import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.context.ActivityDetectionResult;
import com.kerkfleet.aimbientmusic.strategy.context.BiomeCategoryResult;
import com.kerkfleet.aimbientmusic.strategy.context.CombatDetectionResult;
import com.kerkfleet.aimbientmusic.strategy.context.HeightBandResult;
import com.kerkfleet.aimbientmusic.strategy.context.IActivityDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.IBiomeCategorizationStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.ICombatDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.IHeightBandStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.IUndergroundDetectionStrategy;
import com.kerkfleet.aimbientmusic.strategy.context.UndergroundDetectionResult;

/**
 * Implementation of IContextBuilder that orchestrates Strategy Layer
 * components.
 * 
 * This context builder uses multiple interpretation strategies to build
 * complete
 * game context from raw game state data. It coordinates the following
 * strategies:
 * - Height band interpretation
 * - Underground detection (multi-factor analysis)
 * - Biome categorization
 * - Combat detection
 * - Activity detection
 * - Health level interpretation
 * - Armor type/level detection
 * 
 * The builder applies strategies in a specific order and combines their results
 * into a complete IGameContext suitable for music generation decisions.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ContextBuilder implements IContextBuilder {

    private static final Logger LOGGER = LogManager.getLogger(ContextBuilder.class);

    private final IHeightBandStrategy heightBandStrategy;
    private final IUndergroundDetectionStrategy undergroundStrategy;
    private final IBiomeCategorizationStrategy biomeStrategy;
    private final ICombatDetectionStrategy combatStrategy;
    private final IActivityDetectionStrategy activityStrategy;
    private final IConfigurationManager configManager;

    // Cache for performance
    private IGameContext lastBuiltContext;
    private IGameState lastGameState;
    private long lastBuildTime;

    /**
     * Creates a new ContextBuilder.
     * 
     * @param heightBandStrategy  strategy for height band interpretation
     * @param undergroundStrategy strategy for underground detection
     * @param biomeStrategy       strategy for biome categorization
     * @param combatStrategy      strategy for combat detection
     * @param activityStrategy    strategy for activity detection
     * @param configManager      configuration manager for the critical-health percentage
     */
    public ContextBuilder(IHeightBandStrategy heightBandStrategy,
            IUndergroundDetectionStrategy undergroundStrategy,
            IBiomeCategorizationStrategy biomeStrategy,
            ICombatDetectionStrategy combatStrategy,
            IActivityDetectionStrategy activityStrategy,
            IConfigurationManager configManager) {
        this.heightBandStrategy = Objects.requireNonNull(heightBandStrategy, "heightBandStrategy cannot be null");
        this.undergroundStrategy = Objects.requireNonNull(undergroundStrategy, "undergroundStrategy cannot be null");
        this.biomeStrategy = Objects.requireNonNull(biomeStrategy, "biomeStrategy cannot be null");
        this.combatStrategy = Objects.requireNonNull(combatStrategy, "combatStrategy cannot be null");
        this.activityStrategy = Objects.requireNonNull(activityStrategy, "activityStrategy cannot be null");
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
    }

    @Override
    public IGameContext buildContext(IGameState gameState) {
        LOGGER.debug("Building game context from state: {}", gameState);

        try {
            if (!canBuildContext(gameState)) {
                throw new ContextBuildingException("Cannot build context from game state: " + gameState);
            }

            // Check cache for performance
            if (isCacheValid(gameState)) {
                LOGGER.debug("Returning cached context for state hash: {}", gameState.getStateHash());
                return lastBuiltContext;
            }

            // Build context using strategies
            GameContext.Builder contextBuilder = GameContext.builder()
                    .withTimestamp(gameState.getTimestamp());

            // Apply height band interpretation
            applyHeightBandInterpretation(gameState, contextBuilder);

            // Apply underground detection (multi-factor analysis)
            applyUndergroundDetection(gameState, contextBuilder);

            // Apply biome categorization
            applyBiomeInterpretation(gameState, contextBuilder);

            // Apply combat detection
            applyCombatInterpretation(gameState, contextBuilder);

            // Apply activity detection
            applyActivityInterpretation(gameState, contextBuilder);

            // Apply other interpretations (simpler ones)
            applyBasicInterpretations(gameState, contextBuilder);

            // Build final context
            IGameContext context = contextBuilder.build();

            // Update cache
            updateCache(gameState, context);

            LOGGER.debug("Built game context: {}", context);
            return context;

        } catch (Exception e) {
            LOGGER.error("Error building context from game state {}: {}", gameState, e.getMessage(), e);
            throw new ContextBuildingException("Context building failed", e);
        }
    }

    @Override
    public String buildContextString(IGameState gameState) {
        IGameContext context = buildContext(gameState);
        return buildContextString(context);
    }

    @Override
    public String buildContextString(IGameContext gameContext) {
        StringBuilder contextString = new StringBuilder();

        // Build AI-friendly context description
        contextString.append("Game Environment: ");

        // Biome and dimension
        contextString.append(gameContext.getBiomeCategory().getConfigKey()).append(" biome");
        if (!gameContext.getDimension().equals("overworld")) {
            contextString.append(" in ").append(gameContext.getDimension()).append(" dimension");
        }

        // Height and underground status
        if (gameContext.isUnderground()) {
            contextString.append(", underground");
        }
        contextString.append(" at height band ").append(gameContext.getHeightBand());

        // Weather and time
        contextString.append(", ").append(gameContext.getWeather()).append(" weather");
        contextString.append(", ").append(gameContext.getTimeOfDay()).append(" time");

        // Combat status
        if (gameContext.isInCombat()) {
            contextString.append(", in combat");
            if (gameContext.isNearBoss()) {
                contextString.append(" with boss nearby");
            }
        }

        // Health status
        if (!gameContext.getHealthLevel().equals("high")) {
            contextString.append(", ").append(gameContext.getHealthLevel()).append(" health");
        }

        // Activity
        if (!gameContext.getCurrentActivity().equals("idle")) {
            contextString.append(", ").append(gameContext.getCurrentActivity());
        }

        // Equipment
        if (!gameContext.getEquipment().equals("none")) {
            contextString.append(", ").append(gameContext.getEquipment()).append(" equipped");
        }

        // Nearby structure
        if (gameContext.getNearbyStructure() != null) {
            contextString.append(", near ").append(gameContext.getNearbyStructure());
        }

        // Movement status
        if (gameContext.isMounted()) {
            contextString.append(", mounted");
        }

        return contextString.toString();
    }

    @Override
    public boolean canBuildContext(IGameState gameState) {
        if (gameState == null || !gameState.isValid()) {
            return false;
        }

        // Check if all required strategies can interpret the state
        return heightBandStrategy.canInterpret(gameState) &&
                undergroundStrategy.canInterpret(gameState) &&
                biomeStrategy.canInterpret(gameState) &&
                combatStrategy.canInterpret(gameState) &&
                activityStrategy.canInterpret(gameState);
    }

    @Override
    public String[] getUsedStrategies() {
        return new String[] {
                heightBandStrategy.getClass().getSimpleName(),
                undergroundStrategy.getClass().getSimpleName(),
                biomeStrategy.getClass().getSimpleName(),
                combatStrategy.getClass().getSimpleName(),
                activityStrategy.getClass().getSimpleName()
        };
    }

    @Override
    public boolean isStrategyAvailable(String strategyName) {
        return strategyName.equals(heightBandStrategy.getClass().getSimpleName()) ||
                strategyName.equals(undergroundStrategy.getClass().getSimpleName()) ||
                strategyName.equals(biomeStrategy.getClass().getSimpleName()) ||
                strategyName.equals(combatStrategy.getClass().getSimpleName()) ||
                strategyName.equals(activityStrategy.getClass().getSimpleName());
    }

    @Override
    public ContextBuilderValidationResult validateConfiguration() {
        // Validate that all strategies have valid configurations
        // This is a simplified implementation - could be more sophisticated
        try {
            heightBandStrategy.getConfiguration();
            undergroundStrategy.getConfiguration();
            biomeStrategy.getConfiguration();
            combatStrategy.getConfiguration();
            activityStrategy.getConfiguration();

            return new ContextBuilderValidationResult(true, "All strategies configured correctly", null, null);
        } catch (Exception e) {
            return new ContextBuilderValidationResult(false, "Strategy configuration error",
                    java.util.List.of("Configuration validation failed: " + e.getMessage()),
                    null);
        }
    }

    @Override
    public void invalidateCache() {
        lastBuiltContext = null;
        lastGameState = null;
        lastBuildTime = 0;
    }

    /**
     * Applies height band interpretation to the context builder.
     */
    private void applyHeightBandInterpretation(IGameState gameState, GameContext.Builder contextBuilder) {
        try {
            HeightBandResult heightResult = heightBandStrategy.interpretContext(gameState);

            // Store the interpreted height band string, not the raw Y-level
            contextBuilder.withHeightBand(heightResult.getHeightBand());

        } catch (Exception e) {
            LOGGER.warn("Error applying height band interpretation, using defaults: {}", e.getMessage());
            contextBuilder.withHeightBand("unknown");
        }
    }

    /**
     * Applies underground detection to the context builder.
     * 
     * This uses the sophisticated multi-factor underground detection strategy
     * which considers sky visibility, Y-level, light level, biome type, and
     * dimension characteristics.
     */
    private void applyUndergroundDetection(IGameState gameState, GameContext.Builder contextBuilder) {
        try {
            UndergroundDetectionResult undergroundResult = undergroundStrategy.interpretContext(gameState);

            // Store the underground status from the strategy
            contextBuilder.withUnderground(undergroundResult.isUnderground());

            LOGGER.debug("Underground detection: {} (confidence: {:.2f}, reason: {})",
                    undergroundResult.isUnderground(),
                    undergroundResult.getConfidence(),
                    undergroundResult.getPrimaryReason());

        } catch (Exception e) {
            LOGGER.warn("Error applying underground detection, using fallback: {}", e.getMessage());
            // Fallback to simple sky visibility check
            contextBuilder.withUnderground(!gameState.canSeeSky() && gameState.getYLevel() < gameState.getSeaLevel());
        }
    }

    /**
     * Applies biome categorization to the context builder.
     */
    private void applyBiomeInterpretation(IGameState gameState, GameContext.Builder contextBuilder) {
        try {
            BiomeCategoryResult biomeResult = biomeStrategy.interpretContext(gameState);
            contextBuilder.withBiomeCategory(biomeResult.getCategory());
        } catch (Exception e) {
            LOGGER.warn("Error applying biome interpretation, using UNKNOWN: {}", e.getMessage());
            contextBuilder.withBiomeCategory(BiomeCategory.UNKNOWN);
        }
    }

    /**
     * Applies combat detection to the context builder.
     */
    private void applyCombatInterpretation(IGameState gameState, GameContext.Builder contextBuilder) {
        try {
            CombatDetectionResult combatResult = combatStrategy.interpretContext(gameState);
            contextBuilder.withInCombat(combatResult.isInCombat());

            // Check for boss encounter
            boolean nearBoss = !gameState.getNearbyBossEntities().isEmpty();
            contextBuilder.withNearBoss(nearBoss);

        } catch (Exception e) {
            LOGGER.warn("Error applying combat interpretation, using defaults: {}", e.getMessage());
            contextBuilder.withInCombat(false);
            contextBuilder.withNearBoss(false);
        }
    }

    /**
     * Applies activity detection to the context builder.
     */
    private void applyActivityInterpretation(IGameState gameState, GameContext.Builder contextBuilder) {
        try {
            ActivityDetectionResult activityResult = activityStrategy.detectActivity(gameState);
            contextBuilder.withCurrentActivity(activityResult.getActivity());

            LOGGER.debug("Detected activity: {} with confidence: {}",
                    activityResult.getActivity(), activityResult.getConfidence());

        } catch (Exception e) {
            LOGGER.warn("Error applying activity interpretation, using fallback: {}", e.getMessage());
            // Fallback to simple activity detection
            String activity = interpretActivitySimple(gameState);
            contextBuilder.withCurrentActivity(activity);
        }
    }

    /**
     * Applies basic interpretations that don't require complex strategies.
     */
    private void applyBasicInterpretations(IGameState gameState, GameContext.Builder contextBuilder) {
        // Weather interpretation
        String weather = interpretWeather(gameState);
        contextBuilder.withWeather(weather);

        // Time of day interpretation
        String timeOfDay = interpretTimeOfDay(gameState.getGameTime());
        contextBuilder.withTimeOfDay(timeOfDay);

        // Dimension interpretation
        String dimension = interpretDimension(gameState.getDimensionId());
        contextBuilder.withDimension(dimension);

        // Activity interpretation is now handled by the activity strategy

        // Health level interpretation. Critical is strictly below the configured percentage.
        float health = gameState.getHealth();
        float maxHealth = gameState.getMaxHealth();
        contextBuilder.withHealthLevel(interpretHealthLevel(health, maxHealth, criticalHealthPercentage()));
        contextBuilder.withHealthFraction(healthFraction(health, maxHealth));

        // Armor type/level interpretation
        String equipment = interpretEquipment(gameState.getArmorItems());
        contextBuilder.withEquipment(equipment);

        // Mob count and structures
        contextBuilder.withNearbyMobCount(gameState.getNearbyHostileMobCount() + gameState.getNearbyPassiveMobCount());
        contextBuilder.withLightLevel(gameState.getLightLevel());
        contextBuilder.withMounted(gameState.isRiding());

        // Nearby structure (simplified - just take first one)
        String nearbyStructure = gameState.getNearbyStructures().isEmpty() ? null
                : gameState.getNearbyStructures().get(0);
        contextBuilder.withNearbyStructure(nearbyStructure);
    }

    private String interpretWeather(IGameState gameState) {
        if (gameState.isThundering()) {
            return "thunderstorm";
        } else if (gameState.isRaining()) {
            // Use temperature to determine if it's snowing
            // In Minecraft, snow occurs when temperature is below 0.15
            if (gameState.getBiomeTemperature() < 0.15f) {
                return "snow";
            } else {
                return "rain";
            }
        } else {
            return "clear";
        }
    }

    private String interpretTimeOfDay(long gameTime) {
        return labelForGameTime(gameTime);
    }

    /**
     * Maps Minecraft day time onto dawn, day, dusk, and night.
     *
     * Tick 0 is sunrise. Dawn is only that sunrise, not the morning through
     * noon. Dusk is the sunset, so the dusk-to-night boundary is the end of
     * sunset rather than midnight. Sleep sets the clock to 0, which is dawn.
     *
     * @param gameTime world day time in ticks
     * @return dawn, day, dusk, or night
     */
    static String labelForGameTime(long gameTime) {
        long time = Math.floorMod(gameTime, 24000L);
        if (time < 1000L) {
            return "dawn";
        }
        if (time < 12000L) {
            return "day";
        }
        if (time < 13000L) {
            return "dusk";
        }
        return "night";
    }

    private String interpretDimension(String dimensionId) {
        if (dimensionId.contains("nether")) {
            return "nether";
        } else if (dimensionId.contains("end")) {
            return "end";
        } else {
            return "overworld";
        }
    }

    /**
     * Simple fallback activity interpretation for when the strategy fails.
     */
    private String interpretActivitySimple(IGameState gameState) {
        if (gameState.isSprinting()) {
            return "exploring";
        } else if (gameState.isSneaking()) {
            return "building";
        } else if (gameState.isSwimming()) {
            return "swimming";
        } else if (gameState.isFlying()) {
            return "flying";
        } else {
            return "idle";
        }
    }

    /**
     * Labels health for context text. Critical is strictly below
     * {@code criticalPercentage} (Algorithm.md: falling below 30%).
     * Exactly that percentage stays low. The 50% and 75% bands are unchanged.
     */
    static String interpretHealthLevel(float health, float maxHealth, double criticalPercentage) {
        if (maxHealth <= 0 || Float.isNaN(health) || Float.isNaN(maxHealth)) {
            return "unknown";
        }

        double healthPercent = health / (double) maxHealth;
        double critical = criticalPercentage;
        if (Double.isNaN(critical)) {
            critical = 0.3d;
        }
        if (healthPercent < critical) {
            return "critical";
        } else if (healthPercent > 0.75d) {
            return "high";
        } else if (healthPercent > 0.5d) {
            return "medium";
        } else {
            return "low";
        }
    }

    /**
     * @return health divided by max health, or null when max health is not positive
     */
    static Double healthFraction(float health, float maxHealth) {
        if (maxHealth <= 0 || Float.isNaN(health) || Float.isNaN(maxHealth)) {
            return null;
        }
        return health / (double) maxHealth;
    }

    private double criticalHealthPercentage() {
        try {
            Double value = configManager.getConfig(MusicConfigDefaults.HeightBands.CRITICAL_HEALTH_PERCENTAGE);
            if (value != null && !value.isNaN()) {
                return value;
            }
        } catch (RuntimeException ex) {
            LOGGER.warn("Critical health percentage unreadable, using default: {}", ex.getMessage());
        }
        Double fallback = MusicConfigDefaults.HeightBands.CRITICAL_HEALTH_PERCENTAGE.getDefaultValue();
        return fallback != null && !fallback.isNaN() ? fallback : 0.3d;
    }

    private String interpretEquipment(List<String> armorItems) {
        if (armorItems == null || armorItems.isEmpty()) {
            return "none";
        }

        // Count armor pieces and determine the highest tier
        int armorCount = 0;
        String highestTier = "none";

        for (String armorItem : armorItems) {
            if (armorItem != null && !armorItem.isEmpty()) {
                armorCount++;
                String itemLower = AsciiText.lower(armorItem);

                // Determine armor tier based on material (lowest tier first, higher will
                // overwrite)
                if (itemLower.contains("leather")) {
                    highestTier = "leather";
                } else if (itemLower.contains("chainmail")) {
                    highestTier = "chainmail";
                } else if (itemLower.contains("gold")) {
                    highestTier = "gold";
                } else if (itemLower.contains("iron")) {
                    highestTier = "iron";
                } else if (itemLower.contains("diamond")) {
                    highestTier = "diamond";
                } else if (itemLower.contains("netherite")) {
                    highestTier = "netherite";
                }
            }
        }

        // Return armor level based on count and tier
        if (armorCount == 0) {
            return "none";
        } else if (armorCount < 2) {
            return "light_" + highestTier;
        } else if (armorCount < 4) {
            return "medium_" + highestTier;
        } else {
            return "full_" + highestTier;
        }
    }

    private boolean isCacheValid(IGameState gameState) {
        return lastBuiltContext != null &&
                lastGameState != null &&
                lastGameState.getStateHash() == gameState.getStateHash() &&
                (System.currentTimeMillis() - lastBuildTime) < getCacheDurationMs();
    }

    private void updateCache(IGameState gameState, IGameContext context) {
        this.lastGameState = gameState;
        this.lastBuiltContext = context;
        this.lastBuildTime = System.currentTimeMillis();
    }

    @Override
    public long getCacheDurationMs() {
        // Cache for 5 seconds by default
        return 5000;
    }
}
