package com.kerkfleet.aimbientmusic.strategy.context;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.validation.StrategyConfiguration;

/**
 * Basic implementation of biome categorization strategy.
 * 
 * This strategy converts raw biome data (ID, tags, temperature) into meaningful
 * biome categories using configurable tag mappings. The categorization follows
 * the exact Algorithm.md specification with support for:
 * 
 * - Tag-based categorization (primary method)
 * - Dimension-based overrides (Nether/End)
 * - Temperature-based fallback
 * - Musical context generation
 * 
 * Algorithm.md Categories:
 * - FORESTS → forest_tags + jungle_tags
 * - GRASSLANDS → plains_tags
 * - MOUNTAINOUS → mountain_tags
 * - DESERTS_AND_BADLANDS → desert_tags
 * - JUNGLES_AND_DENSE → jungle_tags (maps to JUNGLE, not FOREST)
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class BiomeCategorizationStrategy implements IBiomeCategorizationStrategy {

    private static final Logger LOGGER = LogManager.getLogger(BiomeCategorizationStrategy.class);

    private final IConfigurationManager configManager;
    private final StrategyConfiguration strategyConfig;

    /**
     * Creates a new BiomeCategorizationStrategy.
     * 
     * @param configManager configuration manager for accessing biome categorization
     *                      settings
     */
    public BiomeCategorizationStrategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.strategyConfig = createStrategyConfiguration();
    }

    @Override
    public BiomeCategoryResult interpretContext(IGameState gameState) {
        LOGGER.debug("Interpreting biome category for biome: {}", gameState.getBiomeId());

        try {
            if (!canInterpret(gameState)) {
                throw new ContextInterpretationException(
                        "Cannot interpret biome category from game state: " + gameState);
            }

            String biomeId = gameState.getBiomeId();
            Set<String> biomeTags = gameState.getBiomeTags();
            String dimensionId = gameState.getDimensionId();
            float biomeTemperature = gameState.getBiomeTemperature();

            // Try categorization methods in priority order
            BiomeCategoryResult result = tryDimensionOverride(biomeId, dimensionId);
            if (result != null) {
                logCategorizationDecision(result);
                return result;
            }

            result = tryTagBasedCategorization(biomeId, biomeTags);
            if (result != null) {
                logCategorizationDecision(result);
                return result;
            }

            result = tryTemperatureFallback(biomeId, biomeTemperature);
            if (result != null) {
                logCategorizationDecision(result);
                return result;
            }

            // Final fallback to UNKNOWN
            result = new BiomeCategoryResult(
                    BiomeCategory.UNKNOWN,
                    "Unknown biome environment",
                    biomeId,
                    Set.of(),
                    "fallback_unknown");

            LOGGER.debug("Biome {} categorized as UNKNOWN (no matching tags or methods)", biomeId);
            logCategorizationDecision(result);
            return result;

        } catch (Exception e) {
            LOGGER.error("Error interpreting biome category for biome {}: {}",
                    gameState.getBiomeId(), e.getMessage(), e);
            throw new ContextInterpretationException("Biome categorization failed", e);
        }
    }

    public BiomeCategory categorize(String biomeId, Set<String> biomeTags) {
        // Simple categorization without full context - used for utility methods
        if (biomeTags == null) {
            biomeTags = Set.of();
        }

        // Check tag-based categorization
        List<String> forestTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS);
        List<String> jungleTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS);
        List<String> plainsTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS);
        List<String> mountainTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS);
        List<String> desertTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.DESERT_TAGS);
        List<String> waterTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.WATER_TAGS);
        List<String> frozenTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS);
        List<String> swampTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS);
        List<String> caveTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.CAVE_TAGS);

        List<String> savannaTags = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.SAVANNA_TAGS);

        // Specific categories before broader hot/dry and wet tags.
        if (hasMatchingTags(biomeTags, jungleTags)) {
            return BiomeCategory.JUNGLE;
        }
        if (hasMatchingTags(biomeTags, savannaTags)) {
            return BiomeCategory.SAVANNA;
        }
        if (hasMatchingTags(biomeTags, withoutSharedTags(swampTags, waterTags))) {
            return BiomeCategory.SWAMP;
        }
        if (hasMatchingTags(biomeTags, forestTags)) {
            return BiomeCategory.FOREST;
        }
        if (hasMatchingTags(biomeTags, plainsTags)) {
            return BiomeCategory.PLAINS;
        }
        if (hasMatchingTags(biomeTags, mountainTags)) {
            return BiomeCategory.MOUNTAIN;
        }
        if (hasMatchingTags(biomeTags, desertTags)) {
            return BiomeCategory.DESERT;
        }
        if (hasMatchingTags(biomeTags, waterTags)) {
            return BiomeCategory.WATER;
        }
        if (hasMatchingTags(biomeTags, frozenTags)) {
            return BiomeCategory.FROZEN;
        }
        if (hasMatchingTags(biomeTags, caveTags)) {
            return BiomeCategory.UNDERGROUND;
        }

        return BiomeCategory.UNKNOWN;
    }

    @Override
    public String getCategoryContext(BiomeCategory category) {
        switch (category) {
            case FOREST:
                return "Lush forest environment with dense vegetation";
            case JUNGLE:
                return "Dense jungle with thick tropical vegetation";
            case PLAINS:
                return "Open grassland with wide-open spaces";
            case SAVANNA:
                return "Warm savanna with scattered trees";
            case MOUNTAIN:
                return "Elevated mountainous terrain with rocky formations";
            case DESERT:
                return "Arid desert landscape with sparse vegetation";
            case WATER:
                return "Aquatic environment with water bodies";
            case FROZEN:
                return "Frozen tundra with snow and ice";
            case SWAMP:
                return "Wetland environment with murky waters";
            case UNDERGROUND:
                return "Subterranean cave system";
            case NETHER:
                return "Hellish Nether dimension with fire and lava";
            case END:
                return "Alien End dimension with void and obsidian";
            case UNKNOWN:
            default:
                return "Unknown biome environment";
        }
    }

    @Override
    public boolean isSignificantBiomeChange(BiomeCategory oldCategory, BiomeCategory newCategory) {
        boolean isSignificant = oldCategory != newCategory;

        if (isSignificant) {
            LOGGER.debug("Significant biome change detected: {} -> {}", oldCategory, newCategory);
        }

        return isSignificant;
    }

    public boolean isSignificantBiomeChange(String oldBiomeId, Set<String> oldTags,
            String newBiomeId, Set<String> newTags) {
        BiomeCategory oldCategory = categorize(oldBiomeId, oldTags);
        BiomeCategory newCategory = categorize(newBiomeId, newTags);

        return isSignificantBiomeChange(oldCategory, newCategory);
    }

    @Override
    public BiomeCategory categorizeBiome(String biomeId) {
        // Simple categorization using just the biome ID
        if (biomeId == null || biomeId.isEmpty()) {
            return BiomeCategory.UNKNOWN;
        }

        String biomeLower = AsciiText.lower(biomeId);

        // Simple keyword-based categorization
        if (biomeLower.contains("jungle")) {
            return BiomeCategory.JUNGLE;
        } else if (biomeLower.contains("savanna")) {
            return BiomeCategory.SAVANNA;
        } else if (biomeLower.contains("forest")) {
            return BiomeCategory.FOREST;
        } else if (biomeLower.contains("plains") || biomeLower.contains("meadow")) {
            return BiomeCategory.PLAINS;
        } else if (biomeLower.contains("desert") || biomeLower.contains("badlands")) {
            return BiomeCategory.DESERT;
        } else if (biomeLower.contains("frozen") || biomeLower.contains("snow") || biomeLower.contains("taiga")) {
            return BiomeCategory.FROZEN;
        } else if (biomeLower.contains("mountain") || biomeLower.contains("peak")) {
            return BiomeCategory.MOUNTAIN;
        } else if (biomeLower.contains("ocean") || biomeLower.contains("river")) {
            return BiomeCategory.WATER;
        } else if (biomeLower.contains("swamp")) {
            return BiomeCategory.SWAMP;
        } else if (biomeLower.contains("nether")) {
            return BiomeCategory.NETHER;
        } else if (biomeLower.contains("end")) {
            return BiomeCategory.END;
        }

        return BiomeCategory.UNKNOWN;
    }

    @Override
    public BiomeCategory categorizeBiomeByTags(Set<String> biomeTags) {
        if (biomeTags == null || biomeTags.isEmpty()) {
            return BiomeCategory.UNKNOWN;
        }

        // Same priority as interpretContext. Enum order would match water
        // before swamp because WATER is declared first.
        return categorize(null, biomeTags);
    }

    @Override
    public BiomeCategory categorizeBiomeByTemperature(float temperature) {
        try {
            double threshold = configManager.getConfig(MusicConfigDefaults.BiomeCategorization.TEMPERATURE_THRESHOLD);

            if (temperature < threshold) {
                return BiomeCategory.FROZEN;
            } else if (temperature > 0.8f) {
                return BiomeCategory.DESERT;
            } else if (temperature > 0.6f) {
                return BiomeCategory.PLAINS;
            } else {
                return BiomeCategory.FOREST;
            }
        } catch (Exception e) {
            LOGGER.warn("Error categorizing biome by temperature {}: {}", temperature, e.getMessage());
            return BiomeCategory.UNKNOWN;
        }
    }

    @Override
    public BiomeCategory[] getAllCategories() {
        return BiomeCategory.values();
    }

    public Set<String> getTagsForCategory(BiomeCategory category) {
        Set<String> tags = new HashSet<>();

        try {
            switch (category) {
                case FOREST:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS));
                    break;
                case JUNGLE:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS));
                    break;
                case SAVANNA:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.SAVANNA_TAGS));
                    break;
                case PLAINS:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS));
                    break;
                case MOUNTAIN:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS));
                    break;
                case DESERT:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.DESERT_TAGS));
                    break;
                case WATER:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.WATER_TAGS));
                    break;
                case FROZEN:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS));
                    break;
                case SWAMP:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS));
                    break;
                case UNDERGROUND:
                    tags.addAll(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.CAVE_TAGS));
                    break;
                default:
                    // No tags for other categories
                    break;
            }
        } catch (RuntimeException e) {
            LOGGER.warn("Error getting tags for category {}: {}", category, e.getMessage());
        }

        return tags;
    }

    @Override
    public boolean canInterpret(IGameState gameState) {
        if (gameState == null) {
            return false;
        }

        // Basic validation - biome ID should be present
        String biomeId = gameState.getBiomeId();
        return biomeId != null && !biomeId.trim().isEmpty();
    }

    @Override
    public Set<String> getCategoryTags(BiomeCategory category) {
        try {
            switch (category) {
                case FOREST:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS));
                case JUNGLE:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS));
                case SAVANNA:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.SAVANNA_TAGS));
                case PLAINS:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS));
                case MOUNTAIN:
                    return new HashSet<>(
                            configManager.getConfig(MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS));
                case DESERT:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.DESERT_TAGS));
                case WATER:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.WATER_TAGS));
                case FROZEN:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS));
                case SWAMP:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS));
                case UNDERGROUND:
                    return new HashSet<>(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.CAVE_TAGS));
                default:
                    return Set.of();
            }
        } catch (Exception e) {
            LOGGER.warn("Error getting category tags for {}: {}", category, e.getMessage());
            return Set.of();
        }
    }

    @Override
    public boolean supportsDimensionOverrides() {
        return true;
    }

    @Override
    public BiomeCategory getDimensionOverride(String dimensionId) {
        if (dimensionId == null) {
            return null;
        }

        try {
            if (dimensionId.contains("nether")) {
                String netherOverride = configManager
                        .getConfig(MusicConfigDefaults.BiomeCategorization.NETHER_CATEGORY_OVERRIDE);
                return BiomeCategory.fromConfigKey(netherOverride);
            }

            if (isTheEndDimension(dimensionId)) {
                String endOverride = configManager
                        .getConfig(MusicConfigDefaults.BiomeCategorization.END_CATEGORY_OVERRIDE);
                return BiomeCategory.fromConfigKey(endOverride);
            }
        } catch (Exception e) {
            LOGGER.warn("Error getting dimension override for {}: {}", dimensionId, e.getMessage());
        }

        return null;
    }

    @Override
    public StrategyConfiguration getConfiguration() {
        return strategyConfig;
    }

    /**
     * Tries dimension-based biome category override.
     */
    private BiomeCategoryResult tryDimensionOverride(String biomeId, String dimensionId) {
        if (dimensionId == null) {
            return null;
        }

        try {
            if (dimensionId.contains("nether")) {
                String netherOverride = configManager
                        .getConfig(MusicConfigDefaults.BiomeCategorization.NETHER_CATEGORY_OVERRIDE);
                BiomeCategory category = BiomeCategory.fromConfigKey(netherOverride);
                if (category == BiomeCategory.UNKNOWN) {
                    category = BiomeCategory.NETHER; // Fallback
                }
                return new BiomeCategoryResult(
                        category,
                        getCategoryContext(category),
                        biomeId,
                        Set.of(),
                        "dimension_override_nether");
            }

            if (isTheEndDimension(dimensionId)) {
                String endOverride = configManager
                        .getConfig(MusicConfigDefaults.BiomeCategorization.END_CATEGORY_OVERRIDE);
                BiomeCategory category = BiomeCategory.fromConfigKey(endOverride);
                if (category == BiomeCategory.UNKNOWN) {
                    category = BiomeCategory.END; // Fallback
                }
                return new BiomeCategoryResult(
                        category,
                        getCategoryContext(category),
                        biomeId,
                        Set.of(),
                        "dimension_override_end");
            }
        } catch (Exception e) {
            LOGGER.warn("Error applying dimension override for {}: {}", dimensionId, e.getMessage());
        }

        return null;
    }

    /**
     * Tries tag-based biome categorization.
     */
    private BiomeCategoryResult tryTagBasedCategorization(String biomeId, Set<String> biomeTags) {
        if (biomeTags == null || biomeTags.isEmpty()) {
            return null;
        }

        try {
            // Specific categories before broader hot/dry and wet tags.
            BiomeCategoryResult result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.JUNGLE, MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS, "jungle_tags");
            if (result != null) {
                return result;
            }

            result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.SAVANNA, MusicConfigDefaults.BiomeCategorization.SAVANNA_TAGS, "savanna_tags");
            if (result != null) {
                return result;
            }

            result = matchTags(biomeId, biomeTags, BiomeCategory.SWAMP,
                    withoutSharedTags(
                            configManager.getConfig(MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS),
                            configManager.getConfig(MusicConfigDefaults.BiomeCategorization.WATER_TAGS)),
                    "swamp_tags");
            if (result != null) {
                return result;
            }

            result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.FOREST, MusicConfigDefaults.BiomeCategorization.FOREST_TAGS, "forest_tags");
            if (result != null) {
                return result;
            }

            result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.PLAINS, MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS, "plains_tags");
            if (result != null) {
                return result;
            }

            result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.MOUNTAIN, MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS, "mountain_tags");
            if (result != null) {
                return result;
            }

            result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.DESERT, MusicConfigDefaults.BiomeCategorization.DESERT_TAGS, "desert_tags");
            if (result != null) {
                return result;
            }

            result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.WATER, MusicConfigDefaults.BiomeCategorization.WATER_TAGS, "water_tags");
            if (result != null) {
                return result;
            }

            result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.FROZEN, MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS, "frozen_tags");
            if (result != null) {
                return result;
            }

            result = checkCategoryTags(biomeId, biomeTags,
                    BiomeCategory.UNDERGROUND, MusicConfigDefaults.BiomeCategorization.CAVE_TAGS, "cave_tags");
            if (result != null) {
                return result;
            }

        } catch (Exception e) {
            LOGGER.warn("Error in tag-based categorization for {}: {}", biomeId, e.getMessage());
        }

        return null;
    }

    /**
     * Checks if biome tags match a specific category.
     */
    private BiomeCategoryResult checkCategoryTags(String biomeId, Set<String> biomeTags,
            BiomeCategory category,
            com.kerkfleet.aimbientmusic.configuration.ConfigPath<List<String>> configPath,
            String tagSetName) {
        List<String> categoryTags = configManager.getConfig(configPath);
        return matchTags(biomeId, biomeTags, category, categoryTags, tagSetName);
    }

    private BiomeCategoryResult matchTags(String biomeId, Set<String> biomeTags,
            BiomeCategory category, List<String> categoryTags, String tagSetName) {
        Set<String> matchedTags = findMatchingTags(biomeTags, categoryTags);

        if (!matchedTags.isEmpty()) {
            return new BiomeCategoryResult(
                    category,
                    getCategoryContext(category),
                    biomeId,
                    matchedTags,
                    "tags_" + tagSetName);
        }

        return null;
    }

    /**
     * Tries temperature-based fallback categorization.
     */
    private BiomeCategoryResult tryTemperatureFallback(String biomeId, float biomeTemperature) {
        try {
            boolean temperatureFallbackEnabled = configManager.getConfig(
                    MusicConfigDefaults.BiomeCategorization.ENABLE_TEMPERATURE_FALLBACK);

            if (!temperatureFallbackEnabled) {
                return null;
            }

            BiomeCategory category = categorizeBiomeByTemperature(biomeTemperature);
            if (category == null || category == BiomeCategory.UNKNOWN) {
                return null;
            }

            return new BiomeCategoryResult(
                    category,
                    getCategoryContext(category),
                    biomeId,
                    Set.of(),
                    "temperature_fallback");

        } catch (Exception e) {
            LOGGER.warn("Error in temperature fallback for {}: {}", biomeId, e.getMessage());
            return null;
        }
    }

    /**
     * Checks if any biome tags match the given category tags.
     */
    /**
     * True only for the vanilla End dimension path, not every id that contains
     * the letters "end".
     */
    static boolean isTheEndDimension(String dimensionId) {
        if (dimensionId == null) {
            return false;
        }
        String id = AsciiText.lower(dimensionId).trim();
        int colon = id.lastIndexOf(':');
        String path = colon >= 0 ? id.substring(colon + 1) : id;
        return "the_end".equals(path);
    }

    private boolean hasMatchingTags(Set<String> biomeTags, List<String> categoryTags) {
        return !findMatchingTags(biomeTags, categoryTags).isEmpty();
    }

    /**
     * Drops tags that a broader category also uses. Swamp and water both list
     * forge:is_wet; a swamp still matches minecraft:is_swamp, and an ocean
     * that is only wet stays water.
     */
    private static List<String> withoutSharedTags(List<String> tags, List<String> sharedWith) {
        if (tags == null) {
            return List.of();
        }
        if (sharedWith == null || sharedWith.isEmpty()) {
            return tags;
        }
        Set<String> shared = new HashSet<>();
        for (String tag : sharedWith) {
            if (tag != null) {
                shared.add(AsciiText.lower(tag));
            }
        }
        List<String> distinctive = new ArrayList<>();
        for (String tag : tags) {
            if (tag != null && !shared.contains(AsciiText.lower(tag))) {
                distinctive.add(tag);
            }
        }
        return distinctive;
    }

    private Set<String> findMatchingTags(Set<String> biomeTags, List<String> categoryTags) {
        Set<String> matched = new HashSet<>();
        if (biomeTags == null || categoryTags == null) {
            return matched;
        }

        for (String biomeTag : biomeTags) {
            for (String categoryTag : categoryTags) {
                if (AsciiText.equalsIgnoreCase(biomeTag, categoryTag)) {
                    matched.add(biomeTag);
                    break;
                }
            }
        }

        return matched;
    }

    /**
     * Logs categorization decisions if debug logging is enabled.
     */
    private void logCategorizationDecision(BiomeCategoryResult result) {
        try {
            boolean logDecisions = configManager.getConfig(
                    MusicConfigDefaults.BiomeCategorization.LOG_CATEGORIZATION_DECISIONS);

            if (logDecisions) {
                LOGGER.info("Biome categorization: {}", result.getSummary());
            }
        } catch (RuntimeException e) {
            LOGGER.warn("Could not read biome categorization log setting: {}", e.getMessage());
        }
    }

    @Override
    public String getStrategyName() {
        return "BiomeCategorizationStrategy";
    }

    @Override
    public String getDescription() {
        return "Categorizes biomes using configurable tag mappings with dimension overrides and temperature fallback";
    }

    /**
     * Creates the strategy configuration metadata.
     */
    private StrategyConfiguration createStrategyConfiguration() {
        return StrategyConfiguration.builder()
                .withName("BiomeCategorizationStrategy")
                .withDescription(
                        "Categorizes biomes using configurable tag mappings with dimension overrides " +
                                "and temperature fallback")
                .withVersion("1.0.0")
                .withRequiredSettings(
                        MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.DESERT_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.WATER_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.CAVE_TAGS.getPath(),
                        MusicConfigDefaults.BiomeCategorization.TEMPERATURE_THRESHOLD.getPath(),
                        MusicConfigDefaults.BiomeCategorization.ENABLE_TEMPERATURE_FALLBACK.getPath(),
                        MusicConfigDefaults.BiomeCategorization.NETHER_CATEGORY_OVERRIDE.getPath(),
                        MusicConfigDefaults.BiomeCategorization.END_CATEGORY_OVERRIDE.getPath())
                .build();
    }
}
