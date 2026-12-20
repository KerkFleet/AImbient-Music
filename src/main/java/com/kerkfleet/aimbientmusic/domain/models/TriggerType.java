package com.kerkfleet.aimbientmusic.domain.models;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
/**
 * Enumeration of context trigger types as specified in the algorithm.
 * 
 * These trigger types correspond exactly to the triggers defined in the
 * original algorithm specification and configuration file.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public enum TriggerType {

    /**
     * Major biome category change (switching between broad biome categories).
     * Algorithm default probability: 0.1
     */
    BIOME_CHANGE("biome_change"),

    /**
     * Major weather change (rain, snow, thunderstorm starting/stopping).
     * Algorithm default probability: 0.1
     */
    WEATHER_CHANGE("weather_change"),

    /**
     * Major time change (day->dusk, dusk->night, night->morning).
     * Algorithm default probability: 0.1
     */
    TIME_CHANGE("time_change"),

    /**
     * Dimension change (portal travel).
     * Algorithm default probability: 0.8
     */
    DIMENSION_CHANGE("dimension_change"),

    /**
     * Entering normal combat.
     * Algorithm default probability: 0.5
     */
    COMBAT_START("combat_start"),

    /**
     * Major height band change (between height categories).
     * Algorithm default probability: 0.1
     */
    HEIGHT_CHANGE("height_change"),

    /**
     * Structure discovery.
     * Algorithm default probability: 0.2
     */
    STRUCTURE_DISCOVERY("structure_discovery"),

    /**
     * Boss proximity (boss mob detected nearby).
     * Algorithm default probability: 1.0
     */
    BOSS_PROXIMITY("boss_proximity"),

    /**
     * Critical health change (falling below 30% health).
     * Algorithm default probability: 0.7
     */
    CRITICAL_HEALTH("critical_health");

    private final String configKey;

    TriggerType(String configKey) {
        this.configKey = configKey;
    }

    /**
     * Gets the configuration key for this trigger type.
     * Used to look up trigger configuration in YAML files.
     * 
     * @return the config key used in YAML files
     */
    public String getConfigKey() {
        return configKey;
    }

    /**
     * Gets a trigger type by its configuration key.
     * 
     * @param configKey the configuration key
     * @return the matching trigger type, or null if not found
     */
    public static TriggerType fromConfigKey(String configKey) {
        if (configKey == null) {
            return null;
        }

        for (TriggerType type : values()) {
            if (AsciiText.equalsIgnoreCase(type.configKey, configKey.trim())) {
                return type;
            }
        }

        return null;
    }

    /**
     * Gets the default selection priority for this trigger.
     * 
     * Higher values win when several triggers fire on the same tick.
     * Boss proximity outranks combat, health, and dimension changes.
     * Ambient changes (biome, height, weather, time) rank lowest.
     * 
     * @return priority, higher meaning more important
     */
    public int getDefaultPriority() {
        switch (this) {
            case BOSS_PROXIMITY:
                return 100;
            case COMBAT_START:
                return 80;
            case CRITICAL_HEALTH:
                return 70;
            case DIMENSION_CHANGE:
                return 60;
            case STRUCTURE_DISCOVERY:
                return 40;
            case BIOME_CHANGE:
                return 30;
            case HEIGHT_CHANGE:
                return 20;
            case WEATHER_CHANGE:
                return 15;
            case TIME_CHANGE:
                return 10;
            default:
                return 0;
        }
    }
}
