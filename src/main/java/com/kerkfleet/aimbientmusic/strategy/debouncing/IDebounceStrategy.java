package com.kerkfleet.aimbientmusic.strategy.debouncing;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Strategy interface for debouncing context changes.
 * 
 * Debouncing strategies prevent excessive triggering by filtering out
 * rapid context changes and noise. Different strategies are appropriate
 * for different types of context properties:
 * - Time window: For properties that change rapidly (biome, height, combat)
 * - Hysteresis: For continuous values near thresholds (health)
 * - One-time: For unique events (structure discovery)
 * 
 * These strategies are part of the Strategy Layer and provide pluggable
 * algorithms for debouncing behavior. All logic is driven by YAML
 * configuration.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IDebounceStrategy {

    /**
     * Checks if a context change should be allowed through the debounce filter.
     * 
     * This method evaluates the change using strategy-specific logic and
     * determines if enough time has passed, thresholds are met, or other
     * conditions are satisfied to allow the change to proceed.
     * 
     * @param propertyName      the name of the property that changed
     * @param oldContext        the previous game context
     * @param newContext        the current game context
     * @param currentTimeMillis the current system time in milliseconds
     * @return true if the change should be allowed, false if debounced
     */
    boolean shouldAllow(String propertyName, IGameContext oldContext, IGameContext newContext, long currentTimeMillis);

    /**
     * Resets the debouncing state for this strategy.
     * 
     * This is useful for testing or when resetting the music system.
     * Implementations should clear any tracked state (timestamps, discovered items,
     * etc.)
     */
    void reset();

    /**
     * Gets the name of this debouncing strategy.
     * 
     * @return strategy name for identification and logging
     */
    String getStrategyName();

    /**
     * Gets a human-readable description of this strategy.
     * 
     * @return strategy description
     */
    String getDescription();

    /**
     * Checks if this strategy can handle the specified property.
     * 
     * Different strategies are designed for different types of properties.
     * This method allows the strategy to indicate compatibility.
     * 
     * @param propertyName the property name to check
     * @return true if this strategy can debounce the property, false otherwise
     */
    boolean canHandle(String propertyName);
}
