package com.kerkfleet.aimbientmusic.library;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Maps a duration or filename token onto a {@link TrackLengthBucket}.
 *
 * Durations inside a closed bucket range keep that bucket. Durations in the
 * gaps, and very short or very long files, take the nearest bucket.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class TrackBuckets {

    private TrackBuckets() {
    }

    static TrackLengthBucket fromDuration(long durationMillis) {
        if (TrackLengthBucket.SHORT.contains(durationMillis)) {
            return TrackLengthBucket.SHORT;
        }
        if (TrackLengthBucket.MEDIUM.contains(durationMillis)) {
            return TrackLengthBucket.MEDIUM;
        }
        if (TrackLengthBucket.LONG.contains(durationMillis)) {
            return TrackLengthBucket.LONG;
        }
        if (durationMillis < 45_000L) {
            return TrackLengthBucket.SHORT;
        }
        if (durationMillis > 180_000L) {
            return TrackLengthBucket.LONG;
        }
        long shortDistance = distanceToRange(durationMillis, 45_000L, 60_000L);
        long mediumDistance = distanceToRange(durationMillis, 90_000L, 120_000L);
        long longDistance = distanceToRange(durationMillis, 150_000L, 180_000L);
        if (shortDistance <= mediumDistance && shortDistance <= longDistance) {
            return TrackLengthBucket.SHORT;
        }
        if (mediumDistance <= longDistance) {
            return TrackLengthBucket.MEDIUM;
        }
        return TrackLengthBucket.LONG;
    }

    static TrackLengthBucket fromToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String folded = AsciiText.lower(token.trim());
        if ("short".equals(folded)) {
            return TrackLengthBucket.SHORT;
        }
        if ("medium".equals(folded)) {
            return TrackLengthBucket.MEDIUM;
        }
        if ("long".equals(folded)) {
            return TrackLengthBucket.LONG;
        }
        return null;
    }

    private static long distanceToRange(long value, long min, long max) {
        if (value < min) {
            return min - value;
        }
        if (value > max) {
            return value - max;
        }
        return 0L;
    }
}
