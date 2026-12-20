package com.kerkfleet.aimbientmusic.strategy.context;

import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.validation.StrategyConfiguration;

/**
 * Base interface for strategies that interpret raw game state into meaningful
 * context.
 * 
 * Context interpretation strategies are responsible for converting raw game
 * state
 * data into domain-specific, meaningful information that can be used for music
 * generation decisions. Each strategy focuses on a specific aspect of context
 * interpretation (e.g., height bands, biome categories, combat detection).
 * 
 * These strategies are:
 * - Configuration-driven: All logic uses YAML configuration values
 * - Stateless: No internal state, can be safely reused
 * - Testable: Easy to unit test with mock game state
 * - Pluggable: Different implementations can be swapped at runtime
 * 
 * @param <T> the type of interpreted context this strategy produces
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IContextInterpretationStrategy<T> {

    /**
     * Interprets raw game state into meaningful context.
     * 
     * This method takes raw game state data and applies domain-specific
     * logic (driven by configuration) to produce meaningful context
     * information for music generation.
     * 
     * Implementations should:
     * - Use configuration for all thresholds and mappings
     * - Be fast and efficient (called frequently)
     * - Handle edge cases gracefully
     * - Return consistent results for the same input
     * 
     * @param gameState the raw game state to interpret
     * @return interpreted context information, or null if cannot interpret
     * @throws ContextInterpretationException if interpretation fails
     */
    T interpretContext(IGameState gameState);

    /**
     * Checks if this strategy can interpret the given game state.
     * 
     * This method allows strategies to indicate whether they have
     * sufficient information in the game state to perform interpretation.
     * 
     * @param gameState the game state to check
     * @return true if this strategy can interpret the game state
     */
    boolean canInterpret(IGameState gameState);

    /**
     * Gets the name of this interpretation strategy.
     * 
     * @return strategy name for identification and logging
     */
    String getStrategyName();

    /**
     * Gets the description of what this strategy interprets.
     * 
     * @return human-readable description of strategy purpose
     */
    String getDescription();

    /**
     * Gets the configuration needed for this strategy.
     * 
     * This returns metadata about what configuration paths
     * this strategy requires to operate correctly.
     * 
     * @return strategy configuration metadata
     */
    StrategyConfiguration getConfiguration();

    /**
     * Gets the priority of this strategy when multiple strategies
     * could interpret the same type of context.
     * 
     * Higher values indicate higher priority.
     * 
     * @return strategy priority (default: 0)
     */
    default int getPriority() {
        return 0;
    }

    /**
     * Checks if this strategy is currently enabled.
     * 
     * Strategies can be disabled via configuration.
     * 
     * @return true if strategy is enabled
     */
    default boolean isEnabled() {
        return true;
    }

    /**
     * Gets the version of this strategy implementation.
     * 
     * @return strategy version string
     */
    default String getVersion() {
        return "1.0.0";
    }
}
