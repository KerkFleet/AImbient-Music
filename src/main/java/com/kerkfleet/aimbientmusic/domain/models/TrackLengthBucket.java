package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Track-length buckets used by the shared Spec 1 / Spec 2 seam.
 *
 * <ul>
 *   <li>{@link #SHORT} covers 45–60 seconds</li>
 *   <li>{@link #MEDIUM} covers 90–120 seconds</li>
 *   <li>{@link #LONG} covers 150–180 seconds</li>
 * </ul>
 *
 * Durations outside those closed ranges, including the gaps between buckets,
 * are not contained by any bucket.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum TrackLengthBucket {

    /** 45–60 seconds inclusive. */
    SHORT(45_000L, 60_000L),

    /** 90–120 seconds inclusive. */
    MEDIUM(90_000L, 120_000L),

    /** 150–180 seconds inclusive. */
    LONG(150_000L, 180_000L);

    private final long minMillis;
    private final long maxMillis;

    TrackLengthBucket(long minMillis, long maxMillis) {
        this.minMillis = minMillis;
        this.maxMillis = maxMillis;
    }

    /**
     * Checks whether {@code durationMillis} falls inside this bucket.
     *
     * @param durationMillis track duration in milliseconds
     * @return true when the duration is inside this bucket's closed range
     */
    public boolean contains(long durationMillis) {
        return durationMillis >= minMillis && durationMillis <= maxMillis;
    }
}
