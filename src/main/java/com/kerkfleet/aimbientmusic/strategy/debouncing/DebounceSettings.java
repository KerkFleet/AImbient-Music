package com.kerkfleet.aimbientmusic.strategy.debouncing;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

/**
 * Null-safe reads for debounce flags and time windows.
 *
 * An explicit {@code false} turns debouncing off for that trigger. A null
 * result keeps debouncing on so unstubbed test doubles retain the window.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class DebounceSettings {

    private DebounceSettings() {
    }

    /**
     * @param configManager configuration manager
     * @param propertyName  context property name
     * @return true only when configuration explicitly disables debouncing
     */
    static boolean isExplicitlyDisabled(IConfigurationManager configManager, String propertyName) {
        ConfigPath<Boolean> path = flagFor(propertyName);
        if (path == null) {
            return false;
        }
        Boolean enabled = configManager.getConfig(path);
        return Boolean.FALSE.equals(enabled);
    }

    /**
     * Reads a time window in seconds. Null or NaN uses the path default.
     *
     * @param configManager configuration manager
     * @param path          window path
     * @param fallback      value used when the path has no usable default
     * @return window length in seconds
     */
    static double seconds(IConfigurationManager configManager, ConfigPath<Double> path, double fallback) {
        Double value = configManager.getConfig(path);
        if (value == null || value.isNaN()) {
            Double configuredDefault = path.getDefaultValue();
            if (configuredDefault != null && !configuredDefault.isNaN()) {
                return configuredDefault;
            }
            return fallback;
        }
        return value;
    }

    private static ConfigPath<Boolean> flagFor(String propertyName) {
        switch (propertyName) {
            case "biomeCategory":
                return MusicConfigDefaults.Triggers.BIOME_CHANGE_DEBOUNCE_ENABLED;
            case "timeOfDay":
                return MusicConfigDefaults.Triggers.TIME_CHANGE_DEBOUNCE_ENABLED;
            case "heightBand":
                return MusicConfigDefaults.Triggers.HEIGHT_CHANGE_DEBOUNCE_ENABLED;
            case "inCombat":
                return MusicConfigDefaults.Triggers.COMBAT_START_DEBOUNCE_ENABLED;
            case "nearBoss":
                return MusicConfigDefaults.Triggers.BOSS_PROXIMITY_DEBOUNCE_ENABLED;
            case "dimension":
                return MusicConfigDefaults.Triggers.DIMENSION_CHANGE_DEBOUNCE_ENABLED;
            case "healthLevel":
                return MusicConfigDefaults.Triggers.CRITICAL_HEALTH_DEBOUNCE_ENABLED;
            case "weather":
                return MusicConfigDefaults.Triggers.WEATHER_CHANGE_DEBOUNCE_ENABLED;
            case "nearbyStructure":
                return MusicConfigDefaults.Triggers.STRUCTURE_DISCOVERY_DEBOUNCE_ENABLED;
            default:
                return null;
        }
    }
}
