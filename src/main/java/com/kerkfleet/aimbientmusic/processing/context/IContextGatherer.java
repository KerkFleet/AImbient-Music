package com.kerkfleet.aimbientmusic.processing.context;

import java.util.concurrent.CompletableFuture;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Interface for gathering game context information.
 * 
 * Context gatherers are responsible for collecting all the environmental
 * and player state information needed by the music generation algorithm.
 * This includes biome, weather, time, position, combat status, and other
 * contextual data as specified in Algorithm.md.
 * 
 * Implementations should be efficient and cache frequently accessed data
 * to minimize performance impact on the game.
 * 
 * Context Properties (from Algorithm.md):
 * - Biome category
 * - Weather conditions
 * - Time of day
 * - Dimension
 * - Underground status
 * - Current activity
 * - Height/Y-level
 * - Nearby structures
 * - Combat status
 * - Boss vicinity
 * - Health level
 * - Nearby mob count
 * - Light level
 * - Equipment state
 * - Mount status
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IContextGatherer {

    /**
     * Gathers the current game context synchronously.
     * 
     * This method collects all contextual information about the current
     * game state and returns it as an IGameContext instance.
     * 
     * Implementations should be fast and avoid blocking operations.
     * For expensive context gathering, use gatherContextAsync().
     * 
     * @return current game context
     * @throws ContextGatheringException if context cannot be gathered
     */
    IGameContext gatherContext();

    /**
     * Gathers the current game context asynchronously.
     * 
     * This method is useful for context gathering operations that might
     * involve expensive calculations or I/O operations.
     * 
     * @return CompletableFuture that completes with the current game context
     */
    default CompletableFuture<IGameContext> gatherContextAsync() {
        return CompletableFuture.supplyAsync(this::gatherContext);
    }

    /**
     * Checks if context gathering is currently available.
     * 
     * This method can be used to determine if the game state is
     * in a condition where context can be reliably gathered.
     * 
     * Common scenarios where context gathering might not be available:
     * - Game is paused
     * - World is not loaded
     * - Player is not present
     * - System is shutting down
     * 
     * @return true if context can be gathered, false otherwise
     */
    boolean isContextAvailable();

    /**
     * Gets the last successfully gathered context, if any.
     * 
     * This can be used as a fallback when current context gathering
     * fails or is not available. The returned context may be stale.
     * 
     * @return the last gathered context, or null if no context has been gathered
     */
    IGameContext getLastContext();

    /**
     * Gets the timestamp of the last successful context gathering.
     * 
     * @return timestamp in milliseconds since epoch, or 0 if no context has been
     *         gathered
     */
    long getLastContextTimestamp();

    /**
     * Gets the age of the last gathered context in milliseconds.
     * 
     * @return age of last context in milliseconds, or Long.MAX_VALUE if no context
     *         exists
     */
    default long getLastContextAge() {
        long lastTimestamp = getLastContextTimestamp();
        return lastTimestamp > 0 ? System.currentTimeMillis() - lastTimestamp : Long.MAX_VALUE;
    }

    /**
     * Invalidates any cached context data.
     * 
     * This forces the next context gathering operation to collect
     * fresh data rather than using cached values.
     */
    void invalidateCache();

    /**
     * Gets metadata about this context gatherer's capabilities and configuration.
     * 
     * @return context gatherer metadata
     */
    default ContextGathererMetadata getMetadata() {
        return ContextGathererMetadata.builder()
                .withName(getClass().getSimpleName())
                .withDescription("Game context gatherer: " + getClass().getSimpleName())
                .build();
    }

    /**
     * Checks if this context gatherer supports caching.
     * 
     * @return true if caching is supported, false otherwise
     */
    default boolean supportsCaching() {
        return true;
    }

    /**
     * Gets the recommended cache duration in milliseconds.
     * 
     * This indicates how long gathered context should be considered
     * valid before requiring a refresh.
     * 
     * @return cache duration in milliseconds (default: 1000ms = 1 second)
     */
    default long getCacheDurationMs() {
        return 1000; // 1 second default
    }
}