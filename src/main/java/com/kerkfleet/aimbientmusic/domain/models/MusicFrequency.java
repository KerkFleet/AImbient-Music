package com.kerkfleet.aimbientmusic.domain.models;

import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Player setting that controls how often ambient music plays.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum MusicFrequency {
    SPARSE,
    BALANCED,
    FREQUENT,
    CONTINUOUS;

    /**
     * Parses a YAML or screen value. Matching is case-insensitive.
     *
     * @param raw stored value, may be null
     * @return the matching frequency, or empty when the value is missing or unknown
     */
    public static Optional<MusicFrequency> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = AsciiText.lower(raw.trim());
        for (MusicFrequency frequency : values()) {
            if (frequency.yamlValue().equals(normalized)) {
                return Optional.of(frequency);
            }
        }
        return Optional.empty();
    }

    /**
     * YAML spelling for this frequency.
     *
     * @return lowercase enum name
     */
    public String yamlValue() {
        return AsciiText.lower(name());
    }

    /**
     * Next value in the in-game cycle order.
     *
     * @return the following frequency, wrapping from {@link #CONTINUOUS} to {@link #SPARSE}
     */
    public MusicFrequency next() {
        MusicFrequency[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
