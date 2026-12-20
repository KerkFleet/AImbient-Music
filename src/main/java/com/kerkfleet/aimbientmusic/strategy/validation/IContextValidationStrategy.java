package com.kerkfleet.aimbientmusic.strategy.validation;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Strategy interface for validating game context data.
 * 
 * This strategy is part of the Strategy Layer and provides pluggable
 * algorithms for validating context completeness, integrity, and usability.
 * Implementations can be swapped via configuration without code changes.
 * 
 * Context validation is the first step in the algorithm pipeline and ensures
 * that the gathered context is suitable for trigger detection and music
 * selection.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IContextValidationStrategy {

    /**
     * Validates the provided game context for completeness and integrity.
     * 
     * This method performs comprehensive validation including:
     * - Null checks for required fields
     * - Range validation for numeric values
     * - Data consistency validation
     * - Context freshness validation
     * 
     * @param context the game context to validate
     * @return validation result containing success/failure and details
     * @throws IllegalArgumentException if context is null
     */
    ContextValidationResult validate(IGameContext context);

    /**
     * Performs a quick validation check for basic requirements.
     * 
     * This is a lightweight version of validate() that only checks
     * the most critical requirements. Useful for fast pre-validation.
     * 
     * @param context the game context to check
     * @return true if context passes basic validation, false otherwise
     */
    default boolean canValidate(IGameContext context) {
        return context != null && context.getTimestamp() > 0;
    }

    /**
     * Gets the configuration metadata for this validation strategy.
     * 
     * @return strategy configuration information
     */
    default StrategyConfiguration getConfiguration() {
        return StrategyConfiguration.builder()
                .withName(getClass().getSimpleName())
                .withDescription("Validates game context for pipeline processing")
                .withConfigurationSection("strategies.validation")
                .withRequiredSettings("enabled", "strict_mode", "timeout_ms")
                .build();
    }

    /**
     * Gets the display name for this strategy (for UI/logging).
     * 
     * @return human-readable strategy name
     */
    default String getDisplayName() {
        return getClass().getSimpleName().replace("Strategy", "");
    }
}
