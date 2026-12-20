package com.kerkfleet.aimbientmusic.strategy.debouncing;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * One-time debouncing strategy for unique events.
 * 
 * This strategy ensures that certain events only trigger once, even if
 * encountered multiple times. It maintains a set of "discovered" items
 * and prevents re-triggering for items already in the set.
 * 
 * Ideal for structure discovery:
 * - First time entering a structure → trigger
 * - Subsequent visits to same structure → no trigger
 * 
 * The strategy implements a configurable maximum tracked items limit.
 * When the limit is reached, only the oldest id is forgotten so a new one
 * can be stored. The rest stay discovered.
 * 
 * Configuration paths:
 * - strategies.debouncing.structure.track_discovered (enable/disable tracking)
 * - strategies.debouncing.structure.max_tracked (maximum items to remember)
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class OneTimeDebounceStrategy implements IDebounceStrategy {

    private static final Logger LOGGER = LogManager.getLogger(OneTimeDebounceStrategy.class);

    // Properties this strategy can handle
    private static final Set<String> SUPPORTED_PROPERTIES = Set.of(
            "nearbyStructure");

    // Configuration manager
    private final IConfigurationManager configManager;

    // State: discovered items
    private final Set<String> discoveredItems;

    /**
     * Creates a new OneTimeDebounceStrategy.
     * 
     * @param configManager configuration manager for accessing tracking settings
     */
    public OneTimeDebounceStrategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.discoveredItems = new LinkedHashSet<>();
    }

    @Override
    public boolean shouldAllow(String propertyName, IGameContext oldContext, IGameContext newContext,
            long currentTimeMillis) {
        if (!canHandle(propertyName)) {
            LOGGER.warn("OneTimeDebounceStrategy cannot handle property: {}", propertyName);
            return true;
        }

        if (DebounceSettings.isExplicitlyDisabled(configManager, propertyName)) {
            LOGGER.debug("{} debouncing disabled, allowing change", propertyName);
            return true;
        }

        // Check if tracking is enabled
        boolean trackDiscovered = configManager.getConfig(MusicConfigDefaults.Debouncing.STRUCTURE_TRACK_DISCOVERED);
        if (!trackDiscovered) {
            LOGGER.debug("Structure discovery tracking disabled, allowing all discoveries");
            return true; // Always allow if tracking is disabled
        }

        // Get the item value (e.g., structure name)
        String itemValue = getItemValue(propertyName, newContext);
        if (itemValue == null || itemValue.isEmpty()) {
            // No item to track
            return false;
        }

        // Check if already discovered
        if (discoveredItems.contains(itemValue)) {
            LOGGER.debug("{} already discovered: {}", propertyName, itemValue);
            return false; // Already discovered - debounce
        }

        // Forget only the oldest ids until one slot is free. A non-positive
        // cap keeps the previous behavior of remembering just the newest id.
        int maxTracked = configManager.getConfig(MusicConfigDefaults.Debouncing.STRUCTURE_MAX_TRACKED);
        if (discoveredItems.size() >= maxTracked) {
            if (maxTracked <= 0) {
                LOGGER.debug("Structure memory cap is {}; remembering only the newest id", maxTracked);
                discoveredItems.clear();
            } else {
                forgetOldestUntilRoom(maxTracked);
            }
        }

        // Add to discovered set and allow
        discoveredItems.add(itemValue);
        LOGGER.debug("New {} discovered: {} (total tracked: {})", propertyName, itemValue, discoveredItems.size());
        return true;
    }

    @Override
    public void reset() {
        discoveredItems.clear();
        LOGGER.info("OneTimeDebounceStrategy state reset");
    }

    @Override
    public String getStrategyName() {
        return "OneTimeDebounceStrategy";
    }

    @Override
    public String getDescription() {
        return "Ensures events only trigger once per unique item (e.g., structure discovery)";
    }

    @Override
    public boolean canHandle(String propertyName) {
        return SUPPORTED_PROPERTIES.contains(propertyName);
    }

    /**
     * Drops the oldest remembered ids until the set is under the cap.
     * Insertion order is the discovery order.
     */
    private void forgetOldestUntilRoom(int maxTracked) {
        Iterator<String> oldestFirst = discoveredItems.iterator();
        while (discoveredItems.size() >= maxTracked && oldestFirst.hasNext()) {
            String forgotten = oldestFirst.next();
            oldestFirst.remove();
            LOGGER.debug("Forgot oldest structure {} to stay within {}", forgotten, maxTracked);
        }
    }

    /**
     * Extracts the item value from the context for the specified property.
     * 
     * @param propertyName the property name
     * @param context      the game context
     * @return the item value, or null if not found
     */
    private String getItemValue(String propertyName, IGameContext context) {
        if ("nearbyStructure".equals(propertyName)) {
            return context.getNearbyStructure();
        }
        return null;
    }

    /**
     * Gets the number of discovered items currently tracked.
     * Useful for testing and debugging.
     * 
     * @return count of discovered items
     */
    public int getDiscoveredItemCount() {
        return discoveredItems.size();
    }

    /**
     * Checks if a specific item has been discovered.
     * Useful for testing and debugging.
     * 
     * @param itemValue the item to check
     * @return true if the item has been discovered
     */
    public boolean hasDiscovered(String itemValue) {
        return discoveredItems.contains(itemValue);
    }
}
