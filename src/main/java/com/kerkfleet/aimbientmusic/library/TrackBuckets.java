package com.kerkfleet.aimbientmusic.library;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Maps a duration or filename token onto a {@link TrackLengthBucket}.
 *
 * Continuous ranges cover 45–330 seconds. Shared edges belong to the longer
 * bucket. Durations under 45 seconds map to {@link TrackLengthBucket#SHORT};
 * durations over 330 seconds map to {@link TrackLengthBucket#EXTENDED}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class TrackBuckets {

    private TrackBuckets() {
    }

    static TrackLengthBucket fromDuration(long durationMillis) {
        if (durationMillis < 90_000L) {
            return TrackLengthBucket.SHORT;
        }
        if (durationMillis < 150_000L) {
            return TrackLengthBucket.MEDIUM;
        }
        if (durationMillis < 240_000L) {
            return TrackLengthBucket.LONG;
        }
        return TrackLengthBucket.EXTENDED;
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
        if ("extended".equals(folded)) {
            return TrackLengthBucket.EXTENDED;
        }
        return null;
    }
}
