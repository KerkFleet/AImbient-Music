package com.kerkfleet.aimbientmusic.strategy.cooldown;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
/**
 * Music frequency setting that selects a cooldown range.
 *
 * Ranges are minutes, matching Algorithm.md:
 * rare 8-12, normal 6-10, frequent 4-8.
 * The concrete bounds come from configuration.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum CooldownFrequency {

    /** Longer gaps between tracks. */
    RARE("rare"),

    /** Default gap. */
    NORMAL("normal"),

    /** Shorter gaps between tracks. */
    FREQUENT("frequent");

    private final String configKey;

    CooldownFrequency(String configKey) {
        this.configKey = configKey;
    }

    /**
     * Gets the configuration value for this frequency.
     *
     * @return yaml value such as "normal"
     */
    public String getConfigKey() {
        return configKey;
    }

    /**
     * Resolves a configuration setting to a frequency.
     *
     * Unknown, blank, and null settings resolve to {@link #NORMAL}.
     *
     * @param setting configured frequency name
     * @return matching frequency, or normal when the setting is not recognized
     */
    public static CooldownFrequency fromSetting(String setting) {
        if (setting == null) {
            return NORMAL;
        }

        String key = setting.trim();
        for (CooldownFrequency frequency : values()) {
            if (AsciiText.equalsIgnoreCase(frequency.configKey, key)) {
                return frequency;
            }
        }
        return NORMAL;
    }
}
