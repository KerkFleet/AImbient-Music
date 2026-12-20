package com.kerkfleet.aimbientmusic.processing.context;

import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameStateGatherer;

/**
 * Modern implementation of IContextGatherer using the new architecture.
 * 
 * This context gatherer delegates to the new architecture components:
 * 1. IGameStateGatherer → gathers raw game state
 * 2. IContextBuilder → interprets state using Strategy Layer
 * 
 * This provides a clean separation between data gathering and interpretation
 * while maintaining compatibility with existing pipeline stages that expect
 * IGameContext from IContextGatherer.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ModernContextGatherer implements IContextGatherer {

    private static final Logger LOGGER = LogManager.getLogger(ModernContextGatherer.class);

    private final IGameStateGatherer gameStateGatherer;
    private final IContextBuilder contextBuilder;

    // Context caching
    private IGameContext lastContext;
    private long lastContextTimestamp;

    /**
     * Creates a new ModernContextGatherer.
     * 
     * @param gameStateGatherer gatherer for raw game state
     * @param contextBuilder    builder for interpreting state into context
     */
    public ModernContextGatherer(IGameStateGatherer gameStateGatherer, IContextBuilder contextBuilder) {
        this.gameStateGatherer = Objects.requireNonNull(gameStateGatherer, "gameStateGatherer cannot be null");
        this.contextBuilder = Objects.requireNonNull(contextBuilder, "contextBuilder cannot be null");
    }

    @Override
    public IGameContext gatherContext() {
        LOGGER.debug("Gathering game context using modern architecture");

        try {
            // Step 1: Gather raw game state
            IGameState gameState = gameStateGatherer.gatherState();
            LOGGER.debug("Gathered game state: {}", gameState);

            // Step 2: Build interpreted context using strategies
            IGameContext context = contextBuilder.buildContext(gameState);
            LOGGER.debug("Built game context: {}", context);

            // Update cache
            lastContext = context;
            lastContextTimestamp = System.currentTimeMillis();

            return context;

        } catch (Exception e) {
            LOGGER.error("Error gathering game context: {}", e.getMessage(), e);
            if (e instanceof ContextGatheringException) {
                throw e;
            }
            throw new ContextGatheringException("Failed to gather context", e);
        }
    }

    @Override
    public boolean isContextAvailable() {
        try {
            // Check if game state gathering is available
            boolean gameStateAvailable = gameStateGatherer.isStateAvailable();

            // Check if context builder can build context (would need a dummy state to
            // check)
            // For now, just check game state availability
            return gameStateAvailable;

        } catch (Exception e) {
            LOGGER.warn("Error checking context availability: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public IGameContext getLastContext() {
        return lastContext;
    }

    @Override
    public long getLastContextTimestamp() {
        return lastContextTimestamp;
    }

    @Override
    public void invalidateCache() {
        // Invalidate our cache
        lastContext = null;
        lastContextTimestamp = 0;

        // Also invalidate underlying component caches
        gameStateGatherer.invalidateCache();
        contextBuilder.invalidateCache();
    }

    @Override
    public ContextGathererMetadata getMetadata() {
        return ContextGathererMetadata.builder()
                .withName("ModernContextGatherer")
                .withDescription("Modern context gatherer using IGameStateGatherer + IContextBuilder architecture")
                .withSupportedProperties(getAllSupportedProperties().toArray(new String[0]))
                .build();
    }

    @Override
    public boolean supportsCaching() {
        // We support caching if both underlying components do
        return gameStateGatherer.supportsCaching() && contextBuilder.supportsCaching();
    }

    @Override
    public long getCacheDurationMs() {
        // Use the shorter of the two cache durations for safety
        long gameStateCacheDuration = gameStateGatherer.getCacheDurationMs();
        long contextBuilderCacheDuration = contextBuilder.getCacheDurationMs();
        return Math.min(gameStateCacheDuration, contextBuilderCacheDuration);
    }

    /**
     * Gets the underlying game state gatherer.
     * 
     * @return the game state gatherer instance
     */
    public IGameStateGatherer getGameStateGatherer() {
        return gameStateGatherer;
    }

    /**
     * Gets the underlying context builder.
     * 
     * @return the context builder instance
     */
    public IContextBuilder getContextBuilder() {
        return contextBuilder;
    }

    /**
     * Checks if the context builder configuration is valid.
     * 
     * @return validation result for the context builder
     */
    public ContextBuilderValidationResult validateContextBuilder() {
        return contextBuilder.validateConfiguration();
    }

    /**
     * Gets all strategies used by the context builder.
     * 
     * @return array of strategy names
     */
    public String[] getUsedStrategies() {
        return contextBuilder.getUsedStrategies();
    }

    /**
     * Checks if a specific strategy is available in the context builder.
     * 
     * @param strategyName name of the strategy to check
     * @return true if strategy is available
     */
    public boolean isStrategyAvailable(String strategyName) {
        return contextBuilder.isStrategyAvailable(strategyName);
    }

    /**
     * Builds a context string suitable for AI music generation.
     * 
     * This method provides direct access to the context builder's
     * context string generation without needing to gather context first.
     * 
     * @return AI-friendly context description
     * @throws ContextGatheringException if context string building fails
     */
    public String buildContextString() {
        try {
            IGameState gameState = gameStateGatherer.gatherState();
            return contextBuilder.buildContextString(gameState);
        } catch (Exception e) {
            LOGGER.error("Error building context string: {}", e.getMessage(), e);
            throw new ContextGatheringException("Failed to build context string", e);
        }
    }

    /**
     * Builds a context string from an existing game context.
     * 
     * @param gameContext the game context to build string from
     * @return AI-friendly context description
     */
    public String buildContextString(IGameContext gameContext) {
        return contextBuilder.buildContextString(gameContext);
    }

    /**
     * Gets all properties supported by both the game state gatherer and context
     * builder.
     */
    private java.util.Set<String> getAllSupportedProperties() {
        java.util.Set<String> properties = new java.util.HashSet<>();

        // Add all Algorithm.md context properties
        properties.add("biomeCategory");
        properties.add("weather");
        properties.add("timeOfDay");
        properties.add("dimension");
        properties.add("underground");
        properties.add("currentActivity");
        properties.add("height");
        properties.add("nearbyStructure");
        properties.add("inCombat");
        properties.add("nearBoss");
        properties.add("healthLevel");
        properties.add("nearbyMobCount");
        properties.add("lightLevel");
        properties.add("equipment");
        properties.add("mounted");

        return properties;
    }

    @Override
    public String toString() {
        return "ModernContextGatherer{" +
                "gameStateGatherer=" + gameStateGatherer.getClass().getSimpleName() +
                ", contextBuilder=" + contextBuilder.getClass().getSimpleName() +
                ", strategies=" + java.util.Arrays.toString(getUsedStrategies()) +
                ", supportsCaching=" + supportsCaching() +
                ", cacheDuration=" + getCacheDurationMs() + "ms" +
                '}';
    }
}
