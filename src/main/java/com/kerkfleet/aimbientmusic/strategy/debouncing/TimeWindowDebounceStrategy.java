package com.kerkfleet.aimbientmusic.strategy.debouncing;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Time window debouncing strategy that prevents rapid repeated triggers.
 * 
 * This strategy enforces a minimum time window between consecutive triggers
 * for the same property. If a property changes again before the window
 * expires, the change is debounced (filtered out).
 * 
 * Suitable for properties that can change rapidly:
 * - Biome changes (player crossing biome boundaries)
 * - Height band changes (vertical movement)
 * - Combat state changes (mob AI fluctuations)
 * - Dimension changes (portal spam)
 * - Weather changes (rain flicker)
 * - Time of day changes (boundary ticks and sleep skips)
 *
 * An explicit {@code debounce_enabled: false} skips the window.
 * 
 * Configuration paths:
 * - strategies.debouncing.biome.window_seconds
 * - strategies.debouncing.height_band.window_seconds
 * - strategies.debouncing.combat.window_seconds
 * - strategies.debouncing.dimension.window_seconds
 * - strategies.debouncing.weather.window_seconds
 * - strategies.debouncing.time_of_day.window_seconds
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class TimeWindowDebounceStrategy implements IDebounceStrategy {

    private static final Logger LOGGER = LogManager.getLogger(TimeWindowDebounceStrategy.class);

    // Properties this strategy can handle
    private static final Set<String> SUPPORTED_PROPERTIES = Set.of(
            "biomeCategory",
            "heightBand",
            "inCombat",
            "dimension",
            "weather",
            "timeOfDay");

    // Configuration manager for time windows
    private final IConfigurationManager configManager;

    // State: last trigger times for each property
    private final Map<String, Long> lastTriggerTimes;

    /**
     * Creates a new TimeWindowDebounceStrategy.
     * 
     * @param configManager configuration manager for accessing time window settings
     */
    public TimeWindowDebounceStrategy(IConfigurationManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager cannot be null");
        this.lastTriggerTimes = new HashMap<>();
    }

    @Override
    public boolean shouldAllow(String propertyName, IGameContext oldContext, IGameContext newContext,
            long currentTimeMillis) {
        if (!canHandle(propertyName)) {
            LOGGER.warn("TimeWindowDebounceStrategy cannot handle property: {}", propertyName);
            return true; // Allow by default if we can't handle it
        }

        if (DebounceSettings.isExplicitlyDisabled(configManager, propertyName)) {
            LOGGER.debug("{} debouncing disabled, allowing change", propertyName);
            return true;
        }

        // Get the configured time window for this property
        double windowSeconds = getTimeWindowForProperty(propertyName);

        // Check if enough time has passed since last trigger
        Long lastTriggerTime = lastTriggerTimes.get(propertyName);
        if (lastTriggerTime == null) {
            // First trigger for this property - allow it
            lastTriggerTimes.put(propertyName, currentTimeMillis);
            LOGGER.debug("First trigger for {}, allowing", propertyName);
            return true;
        }

        double timeSinceLastSeconds = (currentTimeMillis - lastTriggerTime) / 1000.0;
        if (timeSinceLastSeconds >= windowSeconds) {
            // Window has expired - allow the trigger
            lastTriggerTimes.put(propertyName, currentTimeMillis);
            LOGGER.debug("{} change allowed ({}s since last, window={}s)",
                    propertyName, String.format("%.2f", timeSinceLastSeconds), windowSeconds);
            return true;
        } else {
            // Still within window - debounce
            LOGGER.debug("{} change debounced ({}s since last, window={}s)",
                    propertyName, String.format("%.2f", timeSinceLastSeconds), windowSeconds);
            return false;
        }
    }

    @Override
    public void reset() {
        lastTriggerTimes.clear();
        LOGGER.info("TimeWindowDebounceStrategy state reset");
    }

    @Override
    public String getStrategyName() {
        return "TimeWindowDebounceStrategy";
    }

    @Override
    public String getDescription() {
        return "Prevents rapid repeated triggers by enforcing minimum time windows between changes";
    }

    @Override
    public boolean canHandle(String propertyName) {
        return SUPPORTED_PROPERTIES.contains(propertyName);
    }

    /**
     * Gets the configured time window for a specific property.
     * 
     * @param propertyName the property to get window for
     * @return time window in seconds
     */
    private double getTimeWindowForProperty(String propertyName) {
        switch (propertyName) {
            case "biomeCategory":
                return DebounceSettings.seconds(configManager,
                        MusicConfigDefaults.Debouncing.BIOME_WINDOW_SECONDS, 30.0);
            case "heightBand":
                return DebounceSettings.seconds(configManager,
                        MusicConfigDefaults.Debouncing.HEIGHT_BAND_WINDOW_SECONDS, 30.0);
            case "inCombat":
                return DebounceSettings.seconds(configManager,
                        MusicConfigDefaults.Debouncing.COMBAT_WINDOW_SECONDS, 30.0);
            case "dimension":
                return DebounceSettings.seconds(configManager,
                        MusicConfigDefaults.Debouncing.DIMENSION_WINDOW_SECONDS, 30.0);
            case "weather":
                return DebounceSettings.seconds(configManager,
                        MusicConfigDefaults.Debouncing.WEATHER_WINDOW_SECONDS, 30.0);
            case "timeOfDay":
                return DebounceSettings.seconds(configManager,
                        MusicConfigDefaults.Debouncing.TIME_OF_DAY_WINDOW_SECONDS, 30.0);
            default:
                LOGGER.warn("No time window configured for property: {}, using default of 30.0s", propertyName);
                return 30.0;
        }
    }

    /**
     * Gets the number of properties currently tracked.
     * Useful for testing and debugging.
     * 
     * @return count of tracked properties
     */
    public int getTrackedPropertyCount() {
        return lastTriggerTimes.size();
    }
}
