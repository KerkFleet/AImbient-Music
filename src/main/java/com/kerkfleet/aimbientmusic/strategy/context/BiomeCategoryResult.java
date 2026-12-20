package com.kerkfleet.aimbientmusic.strategy.context;

import java.util.Objects;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;

/**
 * Result of biome categorization containing category information and context.
 * 
 * This immutable class encapsulates the result of interpreting biome data
 * into a meaningful biome category with associated musical context description.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class BiomeCategoryResult {

    private final BiomeCategory category;
    private final String contextDescription;
    private final String biomeId;
    private final Set<String> matchedTags;
    private final String categorizationMethod;

    /**
     * Creates a new biome category result.
     * 
     * @param category             the biome category
     * @param contextDescription   musical context description for AI generation
     * @param biomeId              the biome ID that was categorized
     * @param matchedTags          the biome tags that matched this category
     * @param categorizationMethod how the category was determined (tags, id,
     *                             temperature, etc.)
     */
    public BiomeCategoryResult(BiomeCategory category, String contextDescription, String biomeId,
            Set<String> matchedTags, String categorizationMethod) {
        this.category = Objects.requireNonNull(category, "category cannot be null");
        this.contextDescription = Objects.requireNonNull(contextDescription, "contextDescription cannot be null");
        this.biomeId = biomeId;
        this.matchedTags = matchedTags != null ? Set.copyOf(matchedTags) : Set.of();
        this.categorizationMethod = categorizationMethod != null ? categorizationMethod : "unknown";
    }

    /**
     * Gets the biome category.
     * 
     * @return biome category
     */
    public BiomeCategory getCategory() {
        return category;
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
     * Gets the biome ID that was categorized.
     * 
     * @return biome resource location
     */
    public String getBiomeId() {
        return biomeId;
    }

    /**
     * Gets the biome tags that matched this category.
     * 
     * @return unmodifiable set of matched tags
     */
    public Set<String> getMatchedTags() {
        return matchedTags;
    }

    /**
     * Gets the method used to determine this categorization.
     * 
     * @return categorization method (e.g., "tags", "id", "temperature",
     *         "dimension_override")
     */
    public String getCategorizationMethod() {
        return categorizationMethod;
    }

    /**
     * Creates a transition result from this result to a new category.
     * 
     * This method is used by the pipeline to create transition-aware results
     * when comparing contexts. The pipeline handles state management.
     * 
     * @param newCategory             the new biome category
     * @param newContextDescription   the new context description
     * @param newBiomeId              the new biome ID
     * @param newMatchedTags          the new matched tags
     * @param newCategorizationMethod the new categorization method
     * @return new biome category result representing the transition
     */
    public BiomeCategoryResult transitionTo(BiomeCategory newCategory, String newContextDescription,
            String newBiomeId, Set<String> newMatchedTags,
            String newCategorizationMethod) {
        return new BiomeCategoryResult(newCategory, newContextDescription, newBiomeId,
                newMatchedTags, newCategorizationMethod);
    }

    /**
     * Checks if this category represents a natural/overworld biome.
     * 
     * @return true if this is a natural overworld biome category
     */
    public boolean isNaturalBiome() {
        return category != BiomeCategory.NETHER &&
                category != BiomeCategory.END &&
                category != BiomeCategory.UNKNOWN;
    }

    /**
     * Checks if this category represents a hostile environment.
     * 
     * @return true if this represents a dangerous biome category
     */
    public boolean isHostileEnvironment() {
        return category == BiomeCategory.NETHER ||
                category == BiomeCategory.END;
    }

    /**
     * Gets a summary string for logging and debugging.
     * 
     * @return summary string
     */
    public String getSummary() {
        return String.format("Biome category: %s (%s via %s)",
                category, biomeId, categorizationMethod);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        BiomeCategoryResult that = (BiomeCategoryResult) o;
        return category == that.category &&
                Objects.equals(contextDescription, that.contextDescription) &&
                Objects.equals(biomeId, that.biomeId) &&
                Objects.equals(matchedTags, that.matchedTags) &&
                Objects.equals(categorizationMethod, that.categorizationMethod);
    }

    @Override
    public int hashCode() {
        return Objects.hash(category, contextDescription, biomeId, matchedTags, categorizationMethod);
    }

    @Override
    public String toString() {
        return "BiomeCategoryResult{" +
                "category=" + category +
                ", biomeId='" + biomeId + '\'' +
                ", method='" + categorizationMethod + '\'' +
                ", matchedTags=" + matchedTags.size() +
                '}';
    }
}
