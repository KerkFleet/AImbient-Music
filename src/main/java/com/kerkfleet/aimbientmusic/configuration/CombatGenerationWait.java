package com.kerkfleet.aimbientmusic.configuration;

/**
 * Converts {@code music_system.algorithm.combat_detection.generation_wait_seconds}
 * into a millisecond combat generation wait. Missing, unset, or non-finite
 * values use 8.0 s.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class CombatGenerationWait {

    /** Default combat generation wait in seconds. */
    public static final double DEFAULT_SECONDS = 8.0;

    /** Default combat generation wait in milliseconds. */
    public static final long DEFAULT_MILLIS = 8_000L;

    private CombatGenerationWait() {
    }

    /**
     * Converts a YAML seconds value to milliseconds.
     *
     * @param seconds configured seconds, or null when the key is missing
     * @return wait length in milliseconds
     */
    public static long toMillis(Double seconds) {
        double value = seconds == null || !Double.isFinite(seconds) || seconds < 0.0d
                ? DEFAULT_SECONDS
                : seconds;
        return Math.round(value * 1_000.0d);
    }
}
