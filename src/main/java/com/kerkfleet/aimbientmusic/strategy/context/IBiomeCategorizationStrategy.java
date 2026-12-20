package com.kerkfleet.aimbientmusic.strategy.context;

import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Strategy interface for categorizing biomes into meaningful groups.
 * 
 * Biome categorization strategies convert raw biome data (IDs and tags)
 * into meaningful biome categories for music generation decisions.
 * The categorization logic is fully configurable via YAML configuration.
 * 
 * From Algorithm.md, biomes are grouped into categories like:
 * - FORESTS (forest tags, jungle tags)
 * - GRASSLANDS (plains tags)
 * - MOUNTAINOUS (mountain tags)
 * - DESERTS_AND_BADLANDS (desert tags)
 * - And others with configurable tag mappings
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IBiomeCategorizationStrategy extends IContextInterpretationStrategy<BiomeCategoryResult> {

    /**
     * Interprets biome data from game state into a biome category.
     * 
     * Uses configured biome tag mappings to categorize the current
     * biome into meaningful groups for music generation.
     * 
     * @param gameState game state containing biome information
     * @return biome category result with category and context description
     */
    @Override
    BiomeCategoryResult interpretContext(IGameState gameState);

    /**
     * Gets the biome category for a specific biome ID.
     * 
     * This method allows direct biome category lookup using
     * just the biome resource location.
     * 
     * @param biomeId the biome resource location (e.g., "minecraft:forest")
     * @return biome category
     */
    BiomeCategory categorizeBiome(String biomeId);

    /**
     * Gets the biome category using biome tags.
     * 
     * This method categorizes biomes based on their tag set,
     * which is more flexible than ID-based categorization.
     * 
     * @param biomeTags set of biome tags
     * @return biome category based on tag matching
     */
    BiomeCategory categorizeBiomeByTags(Set<String> biomeTags);

    /**
     * Gets the biome category using temperature fallback.
     * 
     * When biome ID and tags don't match any configured category,
     * this method uses biome temperature as a fallback.
     * 
     * @param temperature biome temperature value
     * @return biome category based on temperature ranges
     */
    BiomeCategory categorizeBiomeByTemperature(float temperature);

    /**
     * Checks if a biome change is considered significant.
     * 
     * This method determines if changing from one biome category
     * to another represents a significant change for music triggers.
     * 
     * @param oldCategory previous biome category
     * @param newCategory current biome category
     * @return true if this represents a significant biome change
     */
    boolean isSignificantBiomeChange(BiomeCategory oldCategory, BiomeCategory newCategory);

    /**
     * Gets all configured biome categories.
     * 
     * @return array of all supported biome categories
     */
    BiomeCategory[] getAllCategories();

    /**
     * Gets the configured tags for a specific biome category.
     * 
     * @param category the biome category
     * @return set of tags that map to this category
     */
    Set<String> getCategoryTags(BiomeCategory category);

    /**
     * Gets the musical context description for a biome category.
     * 
     * @param category the biome category
     * @return musical context description for AI prompt generation
     */
    String getCategoryContext(BiomeCategory category);

    /**
     * Checks if dimension overrides are enabled for biome categorization.
     * 
     * Some dimensions (like Nether/End) may override normal biome categorization.
     * 
     * @return true if dimension-based overrides are active
     */
    boolean supportsDimensionOverrides();

    /**
     * Gets the dimension override category for a specific dimension.
     * 
     * @param dimensionId the dimension resource location
     * @return override biome category, or null if no override
     */
    BiomeCategory getDimensionOverride(String dimensionId);
}
