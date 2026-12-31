package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Objects;
import java.util.Random;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;

/**
 * Draws pause-aware silence gaps for {@link MusicDirector}.
 *
 * Balanced gaps mix short breaths, a middle band, and longer quiet spells so
 * the distribution is non-uniform. Other Music Frequency levels keep the same
 * shape and relative ordering. Continuous draws 0-3 s.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PacingPolicy {

    static final long SHORT_BREATH_MIN_MILLIS = 30_000L;
    static final long SHORT_BREATH_MAX_MILLIS = 60_000L;
    static final long LONG_QUIET_MIN_MILLIS = 300_000L;
    static final long LONG_QUIET_MAX_MILLIS = 420_000L;
    static final long MIDDLE_MIN_MILLIS = 80_000L;
    static final long MIDDLE_MAX_MILLIS = 170_000L;
    static final long CONTINUOUS_MAX_MILLIS = 3_000L;
    static final double SHORT_BREATH_SHARE = 0.25;
    static final double LONG_QUIET_SHARE = 0.15;

    private final Random random;

    /**
     * Creates a policy that draws from {@code random}.
     *
     * @param random injected source; must not be null
     */
    public PacingPolicy(Random random) {
        this.random = Objects.requireNonNull(random, "random cannot be null");
    }

    /**
     * Draws the next silence gap for {@code frequency}.
     *
     * @param frequency Music Frequency setting
     * @return gap length in milliseconds
     */
    public long drawSilenceGapMillis(MusicFrequency frequency) {
        Objects.requireNonNull(frequency, "frequency cannot be null");
        if (frequency == MusicFrequency.CONTINUOUS) {
            return random.nextInt((int) CONTINUOUS_MAX_MILLIS + 1);
        }
        double scale = scaleFor(frequency);
        double roll = random.nextDouble();
        if (roll < SHORT_BREATH_SHARE) {
            return scaleGap(drawInclusive(SHORT_BREATH_MIN_MILLIS, SHORT_BREATH_MAX_MILLIS), scale);
        }
        if (roll < SHORT_BREATH_SHARE + (1.0 - SHORT_BREATH_SHARE - LONG_QUIET_SHARE)) {
            return scaleGap(drawInclusive(MIDDLE_MIN_MILLIS, MIDDLE_MAX_MILLIS), scale);
        }
        return scaleGap(drawInclusive(LONG_QUIET_MIN_MILLIS, LONG_QUIET_MAX_MILLIS), scale);
    }

    /**
     * Returns whether {@code gapMillis} is a Balanced short breath.
     *
     * @param gapMillis drawn gap
     * @return true when the gap is inside 30-60 s
     */
    public static boolean isShortBreath(long gapMillis) {
        return gapMillis >= SHORT_BREATH_MIN_MILLIS && gapMillis <= SHORT_BREATH_MAX_MILLIS;
    }

    /**
     * Returns whether {@code gapMillis} is a Balanced long quiet spell.
     *
     * @param gapMillis drawn gap
     * @return true when the gap is inside 5-7 min
     */
    public static boolean isLongQuietSpell(long gapMillis) {
        return gapMillis >= LONG_QUIET_MIN_MILLIS && gapMillis <= LONG_QUIET_MAX_MILLIS;
    }

    static double scaleFor(MusicFrequency frequency) {
        return switch (frequency) {
            case SPARSE -> 1.70;
            case BALANCED -> 1.00;
            case FREQUENT -> 0.55;
            case CONTINUOUS -> 0.00;
        };
    }

    /**
     * Longest silence gap {@code frequency} can draw.
     *
     * @param frequency Music Frequency setting
     * @return maximum gap in milliseconds
     */
    static long maximumGapMillis(MusicFrequency frequency) {
        Objects.requireNonNull(frequency, "frequency cannot be null");
        if (frequency == MusicFrequency.CONTINUOUS) {
            return CONTINUOUS_MAX_MILLIS;
        }
        return scaleGap(LONG_QUIET_MAX_MILLIS, scaleFor(frequency));
    }

    private long drawInclusive(long minMillis, long maxMillis) {
        int span = (int) (maxMillis - minMillis);
        return minMillis + random.nextInt(span + 1);
    }

    private static long scaleGap(long gapMillis, double scale) {
        return Math.max(0L, Math.round(gapMillis * scale));
    }
}
