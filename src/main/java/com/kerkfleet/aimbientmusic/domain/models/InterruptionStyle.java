package com.kerkfleet.aimbientmusic.domain.models;

import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Player setting that controls how a higher-priority trigger preempts playback.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum InterruptionStyle {
    GENTLE,
    BALANCED,
    RESPONSIVE;

    /**
     * Parses a YAML or screen value. Matching is case-insensitive.
     *
     * @param raw stored value, may be null
     * @return the matching style, or empty when the value is missing or unknown
     */
    public static Optional<InterruptionStyle> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = AsciiText.lower(raw.trim());
        for (InterruptionStyle style : values()) {
            if (style.yamlValue().equals(normalized)) {
                return Optional.of(style);
            }
        }
        return Optional.empty();
    }

    /**
     * YAML spelling for this style.
     *
     * @return lowercase enum name
     */
    public String yamlValue() {
        return AsciiText.lower(name());
    }

    /**
     * Next value in the in-game cycle order.
     *
     * @return the following style, wrapping from {@link #RESPONSIVE} to {@link #GENTLE}
     */
    public InterruptionStyle next() {
        InterruptionStyle[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
