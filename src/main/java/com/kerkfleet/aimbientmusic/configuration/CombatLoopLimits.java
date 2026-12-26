package com.kerkfleet.aimbientmusic.configuration;

/**
 * Converts combat and boss loop, floor, and cooldown YAML values into clamped
 * director units. Missing, unset, or non-finite values use the locked defaults.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class CombatLoopLimits {

    /** Default combat minimum play floor in seconds. */
    public static final double DEFAULT_MIN_PLAY_SECONDS = 25.0;

    /** Shortest allowed combat minimum play floor in seconds. */
    public static final double MIN_MIN_PLAY_SECONDS = 15.0;

    /** Longest allowed combat minimum play floor in seconds. */
    public static final double MAX_MIN_PLAY_SECONDS = 45.0;

    /** Default combat minimum play floor in milliseconds. */
    public static final long DEFAULT_MIN_PLAY_MILLIS = 25_000L;

    /** Default full-play cap for one looping combat or boss track. */
    public static final int DEFAULT_LOOP_CAP = 3;

    /** Smallest allowed loop cap. */
    public static final int MIN_LOOP_CAP = 1;

    /** Largest allowed loop cap. */
    public static final int MAX_LOOP_CAP = 10;

    /** Default post-combat re-entry cooldown in seconds. */
    public static final double DEFAULT_REENTRY_COOLDOWN_SECONDS = 60.0;

    /** Shortest allowed post-combat re-entry cooldown in seconds. */
    public static final double MIN_REENTRY_COOLDOWN_SECONDS = 45.0;

    /** Longest allowed post-combat re-entry cooldown in seconds. */
    public static final double MAX_REENTRY_COOLDOWN_SECONDS = 60.0;

    /** Default post-combat re-entry cooldown in milliseconds. */
    public static final long DEFAULT_REENTRY_COOLDOWN_MILLIS = 60_000L;

    /** Default continuous-combat stretch in seconds. */
    public static final double DEFAULT_MARATHON_SECONDS = 420.0;

    /** Shortest allowed continuous-combat stretch in seconds. */
    public static final double MIN_MARATHON_SECONDS = 360.0;

    /** Longest allowed continuous-combat stretch in seconds. */
    public static final double MAX_MARATHON_SECONDS = 480.0;

    /** Default continuous-combat stretch in milliseconds. */
    public static final long DEFAULT_MARATHON_MILLIS = 420_000L;

    /** Default marathon combat-music breather in seconds. */
    public static final double DEFAULT_MARATHON_BREATHER_SECONDS = 150.0;

    /** Shortest allowed marathon combat-music breather in seconds. */
    public static final double MIN_MARATHON_BREATHER_SECONDS = 120.0;

    /** Longest allowed marathon combat-music breather in seconds. */
    public static final double MAX_MARATHON_BREATHER_SECONDS = 180.0;

    /** Default marathon combat-music breather in milliseconds. */
    public static final long DEFAULT_MARATHON_BREATHER_MILLIS = 150_000L;

    private CombatLoopLimits() {
    }

    /**
     * Converts {@code min_play_seconds} to milliseconds.
     *
     * @param seconds configured seconds, or null when the key is missing
     * @return clamped floor in milliseconds
     */
    public static long minPlayMillis(Double seconds) {
        return secondsToMillis(
                seconds,
                DEFAULT_MIN_PLAY_SECONDS,
                MIN_MIN_PLAY_SECONDS,
                MAX_MIN_PLAY_SECONDS);
    }

    /**
     * Clamps {@code loop_cap}. Missing values use 3.
     *
     * @param cap configured cap, or null when the key is missing
     * @return cap in 1-10
     */
    public static int loopCap(Integer cap) {
        int value = cap == null ? DEFAULT_LOOP_CAP : cap;
        if (value < MIN_LOOP_CAP) {
            return MIN_LOOP_CAP;
        }
        if (value > MAX_LOOP_CAP) {
            return MAX_LOOP_CAP;
        }
        return value;
    }

    /**
     * Converts {@code reentry_cooldown_seconds} to milliseconds.
     *
     * @param seconds configured seconds, or null when the key is missing
     * @return clamped cooldown in milliseconds
     */
    public static long reentryCooldownMillis(Double seconds) {
        return secondsToMillis(
                seconds,
                DEFAULT_REENTRY_COOLDOWN_SECONDS,
                MIN_REENTRY_COOLDOWN_SECONDS,
                MAX_REENTRY_COOLDOWN_SECONDS);
    }

    /**
     * Converts {@code marathon_seconds} to milliseconds.
     *
     * @param seconds configured seconds, or null when the key is missing
     * @return clamped stretch in milliseconds
     */
    public static long marathonMillis(Double seconds) {
        return secondsToMillis(
                seconds,
                DEFAULT_MARATHON_SECONDS,
                MIN_MARATHON_SECONDS,
                MAX_MARATHON_SECONDS);
    }

    /**
     * Converts {@code marathon_breather_seconds} to milliseconds.
     *
     * @param seconds configured seconds, or null when the key is missing
     * @return clamped breather in milliseconds
     */
    public static long marathonBreatherMillis(Double seconds) {
        return secondsToMillis(
                seconds,
                DEFAULT_MARATHON_BREATHER_SECONDS,
                MIN_MARATHON_BREATHER_SECONDS,
                MAX_MARATHON_BREATHER_SECONDS);
    }

    private static long secondsToMillis(Double seconds, double fallback, double min, double max) {
        double value = seconds == null || !Double.isFinite(seconds) ? fallback : seconds;
        if (value < min) {
            value = min;
        } else if (value > max) {
            value = max;
        }
        return Math.round(value * 1_000.0d);
    }
}
