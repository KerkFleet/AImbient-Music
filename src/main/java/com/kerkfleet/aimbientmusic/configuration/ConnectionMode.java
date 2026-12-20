package com.kerkfleet.aimbientmusic.configuration;

import java.util.Locale;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Player-facing connection modes from {@code connection.mode}.
 */
public enum ConnectionMode {
    HOSTED("hosted"),
    BYOK_STABILITY("byok_stability"),
    LOCAL_ONLY("local_only");

    private final String yamlValue;

    ConnectionMode(String yamlValue) {
        this.yamlValue = yamlValue;
    }

    /**
     * YAML token for this mode.
     *
     * @return lowercase mode name
     */
    public String yamlValue() {
        return yamlValue;
    }

    /**
     * Parses a YAML mode token. Unknown values yield empty.
     *
     * @param raw YAML value, or null
     * @return matching mode
     */
    public static Optional<ConnectionMode> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String folded = AsciiText.lower(raw.trim());
        for (ConnectionMode mode : values()) {
            if (mode.yamlValue.equals(folded)) {
                return Optional.of(mode);
            }
        }
        return Optional.empty();
    }

    @Override
    public String toString() {
        return yamlValue.toUpperCase(Locale.ROOT);
    }
}
