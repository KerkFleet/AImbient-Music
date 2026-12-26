package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Track-length buckets used by the shared Spec 1 / Spec 2 seam.
 *
 * <ul>
 *   <li>{@link #SHORT} covers 45–90 seconds</li>
 *   <li>{@link #MEDIUM} covers 90–150 seconds</li>
 *   <li>{@link #LONG} covers 150–240 seconds</li>
 *   <li>{@link #EXTENDED} covers 240–330 seconds</li>
 * </ul>
 *
 * Shared edges belong to the longer bucket. Durations under 45 seconds and
 * over 330 seconds sit outside every closed mapping range.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum TrackLengthBucket {

    /** 45 seconds inclusive up to, but not including, 90 seconds. */
    SHORT(45_000L, 90_000L, 45, 89),

    /** 90 seconds inclusive up to, but not including, 150 seconds. */
    MEDIUM(90_000L, 150_000L, 90, 149),

    /** 150 seconds inclusive up to, but not including, 240 seconds. */
    LONG(150_000L, 240_000L, 150, 239),

    /** 240–330 seconds inclusive. */
    EXTENDED(240_000L, 330_000L, 240, 330);

    private final long minMillis;
    private final long maxExclusiveMillis;
    private final int drawMinSeconds;
    private final int drawMaxSeconds;

    TrackLengthBucket(
            long minMillis, long maxExclusiveMillis, int drawMinSeconds, int drawMaxSeconds) {
        this.minMillis = minMillis;
        this.maxExclusiveMillis = maxExclusiveMillis;
        this.drawMinSeconds = drawMinSeconds;
        this.drawMaxSeconds = drawMaxSeconds;
    }

    /**
     * Checks whether {@code durationMillis} falls inside this bucket.
     *
     * Shared edges belong to the longer bucket, so {@link #SHORT},
     * {@link #MEDIUM}, and {@link #LONG} exclude their upper bound.
     * {@link #EXTENDED} includes 330 seconds.
     *
     * @param durationMillis track duration in milliseconds
     * @return true when the duration is inside this bucket's continuous range
     */
    public boolean contains(long durationMillis) {
        if (this == EXTENDED) {
            return durationMillis >= minMillis && durationMillis <= maxExclusiveMillis;
        }
        return durationMillis >= minMillis && durationMillis < maxExclusiveMillis;
    }

    /**
     * Inclusive lower bound for a whole-second generation draw.
     *
     * @return minimum drawn seconds
     */
    public int drawMinSeconds() {
        return drawMinSeconds;
    }

    /**
     * Inclusive upper bound for a whole-second generation draw.
     *
     * Shared upper edges are omitted from the shorter bucket so a draw stays
     * inside the chosen bucket after mapping.
     *
     * @return maximum drawn seconds
     */
    public int drawMaxSeconds() {
        return drawMaxSeconds;
    }
}
