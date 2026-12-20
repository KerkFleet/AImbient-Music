package com.kerkfleet.aimbientmusic.domain.models;

import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Player setting that shifts the context-chosen track-length bucket.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum TrackLengthPreference {
    SHORT,
    DYNAMIC,
    LONG;

    /**
     * Parses a YAML or screen value. Matching is case-insensitive.
     *
     * @param raw stored value, may be null
     * @return the matching preference, or empty when the value is missing or unknown
     */
    public static Optional<TrackLengthPreference> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = AsciiText.lower(raw.trim());
        for (TrackLengthPreference preference : values()) {
            if (preference.yamlValue().equals(normalized)) {
                return Optional.of(preference);
            }
        }
        return Optional.empty();
    }

    /**
     * YAML spelling for this preference.
     *
     * @return lowercase enum name
     */
    public String yamlValue() {
        return AsciiText.lower(name());
    }

    /**
     * Next value in the in-game cycle order.
     *
     * @return the following preference, wrapping from {@link #LONG} to {@link #SHORT}
     */
    public TrackLengthPreference next() {
        TrackLengthPreference[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
