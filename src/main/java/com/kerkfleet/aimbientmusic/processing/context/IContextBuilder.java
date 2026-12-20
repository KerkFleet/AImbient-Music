package com.kerkfleet.aimbientmusic.processing.context;

import java.util.concurrent.CompletableFuture;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Interface for building complete game context from raw game state using
 * strategies.
 * 
 * Context builders orchestrate the interpretation of raw game state into
 * meaningful
 * game context by utilizing various Strategy Layer components. They coordinate
 * multiple interpretation strategies to build a complete picture of the game
 * situation for music generation decisions.
 * 
 * The context building process involves:
 * 1. Taking raw game state data (IGameState)
 * 2. Applying interpretation strategies (height bands, biome categorization,
 * combat detection, etc.)
 * 3. Combining results into a complete game context (IGameContext)
 * 4. Generating context strings for AI music generation
 * 
 * This separation allows for:
 * - Configuration-driven context interpretation
 * - Pluggable interpretation strategies
 * - Easy testing with mock game state
 * - Consistent context building across the system
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IContextBuilder {

    /**
     * Builds complete game context from raw game state synchronously.
     * 
     * This method takes raw game state and applies all configured
     * interpretation strategies to build a complete game context.
     * 
     * The building process includes:
     * - Height band interpretation
     * - Biome categorization
     * - Combat detection
     * - Activity detection
     * - Time interpretation
     * - Weather interpretation
     * - Equipment analysis
     * 
     * @param gameState the raw game state to interpret
     * @return complete game context with interpreted information
     * @throws ContextBuildingException if context building fails
     */
    IGameContext buildContext(IGameState gameState);

    /**
     * Builds complete game context from raw game state asynchronously.
     * 
     * This method is useful when context building involves expensive
     * operations or when building context for multiple states.
     * 
     * @param gameState the raw game state to interpret
     * @return CompletableFuture that completes with the built game context
     */
    default CompletableFuture<IGameContext> buildContextAsync(IGameState gameState) {
        return CompletableFuture.supplyAsync(() -> buildContext(gameState));
    }

    /**
     * Builds a context string suitable for AI music generation prompts.
     * 
     * This method creates a human-readable context string that describes
     * the current game situation for use in AI music generation requests.
     * The string format is optimized for AI understanding and includes
     * all relevant contextual information.
     * 
     * @param gameState the raw game state to interpret
     * @return context string for AI music generation
     * @throws ContextBuildingException if context string building fails
     */
    String buildContextString(IGameState gameState);

    /**
     * Builds a context string from an already-built game context.
     * 
     * This overload is useful when you already have a built game context
     * and just need to generate the AI prompt string.
     * 
     * @param gameContext the interpreted game context
     * @return context string for AI music generation
     */
    String buildContextString(IGameContext gameContext);

    /**
     * Checks if the context builder can build context from the given game state.
     * 
     * This method validates that the game state contains sufficient
     * information for context building and that all required strategies
     * are available and configured.
     * 
     * @param gameState the game state to check
     * @return true if context can be built from this game state
     */
    boolean canBuildContext(IGameState gameState);

    /**
     * Gets metadata about this context builder's capabilities.
     * 
     * @return context builder metadata
     */
    default ContextBuilderMetadata getMetadata() {
        return ContextBuilderMetadata.builder()
                .withName(getClass().getSimpleName())
                .withDescription("Game context builder: " + getClass().getSimpleName())
                .build();
    }

    /**
     * Gets the names of interpretation strategies used by this builder.
     * 
     * @return array of strategy names used for context building
     */
    String[] getUsedStrategies();

    /**
     * Checks if a specific interpretation strategy is available.
     * 
     * @param strategyName the name of the strategy to check
     * @return true if the strategy is available and configured
     */
    boolean isStrategyAvailable(String strategyName);

    /**
     * Validates the current configuration for context building.
     * 
     * This method checks that all required configuration is present
     * and valid for the interpretation strategies used by this builder.
     * 
     * @return validation result with any configuration issues
     */
    ContextBuilderValidationResult validateConfiguration();

    /**
     * Invalidates any cached context building data.
     * 
     * This forces the next context building operation to use
     * fresh strategy instances and configuration.
     */
    void invalidateCache();

    /**
     * Checks if this context builder supports caching.
     * 
     * @return true if caching is supported
     */
    default boolean supportsCaching() {
        return true;
    }

    /**
     * Gets the recommended cache duration for built contexts.
     * 
     * @return cache duration in milliseconds
     */
    default long getCacheDurationMs() {
        return 1000; // 1 second default
    }
}
