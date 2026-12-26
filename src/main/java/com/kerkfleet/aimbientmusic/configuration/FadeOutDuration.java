package com.kerkfleet.aimbientmusic.configuration;

/**
 * Converts {@code music_system.audio.playback.fade_out_duration} seconds into
 * a clamped millisecond length. Missing or non-finite values use 6.0 s.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class FadeOutDuration {

    /** Default fade-out length in seconds. */
    public static final double DEFAULT_SECONDS = 6.0;

    /** Shortest allowed fade-out length in seconds. */
    public static final double MIN_SECONDS = 1.0;

    /** Longest allowed fade-out length in seconds. */
    public static final double MAX_SECONDS = 15.0;

    /** Default fade-out length in milliseconds. */
    public static final long DEFAULT_MILLIS = 6_000L;

    private FadeOutDuration() {
    }

    /**
     * Converts a YAML seconds value to milliseconds.
     *
     * @param seconds configured seconds, or null when the key is missing
     * @return clamped duration in milliseconds
     */
    public static long toMillis(Double seconds) {
        double value = seconds == null || !Double.isFinite(seconds) ? DEFAULT_SECONDS : seconds;
        if (value < MIN_SECONDS) {
            value = MIN_SECONDS;
        } else if (value > MAX_SECONDS) {
            value = MAX_SECONDS;
        }
        return Math.round(value * 1_000.0d);
    }
}
