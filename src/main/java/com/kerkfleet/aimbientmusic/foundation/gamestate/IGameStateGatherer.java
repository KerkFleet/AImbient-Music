package com.kerkfleet.aimbientmusic.foundation.gamestate;

import java.util.concurrent.CompletableFuture;

/**
 * Interface for gathering raw game state information.
 * 
 * Game state gatherers are responsible for collecting raw, uninterpreted
 * data from the game engine. Unlike context gatherers, they do not perform
 * any domain-specific interpretation or logic - they simply extract the
 * basic values that can be used by strategies to build meaningful context.
 * 
 * This separation allows for:
 * - Simple, focused data gathering implementations
 * - Configurable interpretation logic via strategies
 * - Easy testing and mocking of game state
 * - Platform-independent context building
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IGameStateGatherer {

    /**
     * Gathers the current game state synchronously.
     * 
     * This method collects raw game state data from the game engine
     * without any interpretation or processing.
     * 
     * Implementations should be fast and avoid expensive operations.
     * For expensive state gathering, use gatherStateAsync().
     * 
     * @return current raw game state
     * @throws GameStateGatheringException if state cannot be gathered
     */
    IGameState gatherState();

    /**
     * Gathers the current game state asynchronously.
     * 
     * This method is useful for state gathering operations that might
     * involve expensive calculations or multiple game API calls.
     * 
     * @return CompletableFuture that completes with the current game state
     */
    default CompletableFuture<IGameState> gatherStateAsync() {
        return CompletableFuture.supplyAsync(this::gatherState);
    }

    /**
     * Checks if game state gathering is currently available.
     * 
     * This method can be used to determine if the game is in a
     * condition where state can be reliably gathered.
     * 
     * Common scenarios where state gathering might not be available:
     * - Game is paused or loading
     * - World is not loaded
     * - Player entity is null
     * - Client is disconnected
     * 
     * @return true if state can be gathered, false otherwise
     */
    boolean isStateAvailable();

    /**
     * Gets the last successfully gathered state, if any.
     * 
     * This can be used as a fallback when current state gathering
     * fails or is not available. The returned state may be stale.
     * 
     * @return the last gathered state, or null if no state has been gathered
     */
    IGameState getLastState();

    /**
     * Gets the timestamp of the last successful state gathering.
     * 
     * @return timestamp in milliseconds since epoch, or 0 if no state has been
     *         gathered
     */
    long getLastStateTimestamp();

    /**
     * Gets the age of the last gathered state in milliseconds.
     * 
     * @return age of last state in milliseconds, or Long.MAX_VALUE if no state
     *         exists
     */
    default long getLastStateAge() {
        long lastTimestamp = getLastStateTimestamp();
        return lastTimestamp > 0 ? System.currentTimeMillis() - lastTimestamp : Long.MAX_VALUE;
    }

    /**
     * Invalidates any cached state data.
     * 
     * This forces the next state gathering operation to collect
     * fresh data rather than using cached values.
     */
    void invalidateCache();

    /**
     * Gets metadata about this game state gatherer's capabilities.
     * 
     * @return game state gatherer metadata
     */
    default GameStateGathererMetadata getMetadata() {
        return GameStateGathererMetadata.builder()
                .withName(getClass().getSimpleName())
                .withDescription("Game state gatherer: " + getClass().getSimpleName())
                .build();
    }

    /**
     * Checks if this state gatherer supports caching.
     * 
     * @return true if caching is supported, false otherwise
     */
    default boolean supportsCaching() {
        return true;
    }

    /**
     * Gets the recommended cache duration in milliseconds.
     * 
     * This indicates how long gathered state should be considered
     * valid before requiring a refresh.
     * 
     * @return cache duration in milliseconds (default: 1000ms = 1 second)
     */
    default long getCacheDurationMs() {
        return 1000; // 1 second default
    }
}
