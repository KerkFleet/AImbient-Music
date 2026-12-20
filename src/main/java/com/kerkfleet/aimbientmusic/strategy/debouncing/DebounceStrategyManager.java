package com.kerkfleet.aimbientmusic.strategy.debouncing;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Manager for debouncing strategies that coordinates multiple strategies
 * and routes property changes to the appropriate strategy.
 * 
 * This manager maintains a collection of debouncing strategies and selects
 * the appropriate strategy based on the property being debounced. It provides
 * a unified interface for the DebounceFilterStage to use without needing to
 * know which specific strategy handles each property.
 * 
 * Strategy Routing:
 * - biomeCategory → TimeWindowDebounceStrategy
 * - heightBand → TimeWindowDebounceStrategy
 * - inCombat → TimeWindowDebounceStrategy
 * - dimension → TimeWindowDebounceStrategy
 * - weather → TimeWindowDebounceStrategy
 * - timeOfDay → TimeWindowDebounceStrategy
 * - nearbyStructure → OneTimeDebounceStrategy
 * - healthLevel → HysteresisDebounceStrategy
 *
 * Each strategy honors an explicit {@code debounce_enabled: false}.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class DebounceStrategyManager {

    private static final Logger LOGGER = LogManager.getLogger(DebounceStrategyManager.class);

    // Strategy instances
    private final List<IDebounceStrategy> strategies;

    /**
     * Creates a new DebounceStrategyManager with standard strategies.
     * 
     * @param configManager configuration manager for strategies
     */
    public DebounceStrategyManager(IConfigurationManager configManager) {
        Objects.requireNonNull(configManager, "configManager cannot be null");

        this.strategies = new ArrayList<>();

        // Initialize all standard debouncing strategies
        strategies.add(new TimeWindowDebounceStrategy(configManager));
        strategies.add(new HysteresisDebounceStrategy(configManager));
        strategies.add(new OneTimeDebounceStrategy(configManager));

        LOGGER.info("Initialized DebounceStrategyManager with {} strategies", strategies.size());
    }

    /**
     * Checks if a property change should be allowed through debouncing.
     * 
     * This method finds the appropriate strategy for the property and
     * delegates the decision to that strategy.
     * 
     * @param propertyName      the name of the property that changed
     * @param oldContext        the previous game context
     * @param newContext        the current game context
     * @param currentTimeMillis the current system time in milliseconds
     * @return true if the change should be allowed, false if debounced
     */
    public boolean shouldAllowChange(String propertyName, IGameContext oldContext,
            IGameContext newContext, long currentTimeMillis) {
        Objects.requireNonNull(propertyName, "propertyName cannot be null");
        Objects.requireNonNull(newContext, "newContext cannot be null");

        // Find the appropriate strategy for this property
        IDebounceStrategy strategy = findStrategyForProperty(propertyName);
        if (strategy == null) {
            LOGGER.debug("No debouncing strategy found for property: {}, allowing by default", propertyName);
            return true; // Allow by default if no strategy handles it
        }

        // Delegate to the strategy
        boolean allowed = strategy.shouldAllow(propertyName, oldContext, newContext, currentTimeMillis);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Strategy {} for property {}: {}",
                    strategy.getStrategyName(), propertyName, allowed ? "ALLOWED" : "DEBOUNCED");
        }

        return allowed;
    }

    /**
     * Resets all debouncing strategies.
     * 
     * This clears all tracked state across all strategies.
     * Useful for testing or when resetting the music system.
     */
    public void resetAll() {
        LOGGER.info("Resetting all debouncing strategies");
        for (IDebounceStrategy strategy : strategies) {
            strategy.reset();
        }
    }

    /**
     * Finds the appropriate debouncing strategy for a given property.
     * 
     * @param propertyName the property to find a strategy for
     * @return the strategy that can handle the property, or null if none found
     */
    private IDebounceStrategy findStrategyForProperty(String propertyName) {
        for (IDebounceStrategy strategy : strategies) {
            if (strategy.canHandle(propertyName)) {
                return strategy;
            }
        }
        return null;
    }

    /**
     * Gets all registered debouncing strategies.
     * Useful for testing and introspection.
     * 
     * @return list of all strategies
     */
    public List<IDebounceStrategy> getStrategies() {
        return new ArrayList<>(strategies);
    }

    /**
     * Adds a custom debouncing strategy to the manager.
     * 
     * This allows for extensibility and custom debouncing behaviors.
     * 
     * @param strategy the strategy to add
     */
    public void addStrategy(IDebounceStrategy strategy) {
        Objects.requireNonNull(strategy, "strategy cannot be null");
        strategies.add(strategy);
        LOGGER.info("Added custom debouncing strategy: {}", strategy.getStrategyName());
    }
}
