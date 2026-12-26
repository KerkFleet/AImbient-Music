package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Continuous duration and token mapping for the four length buckets.
 */
class TrackBucketsTest {

    @Test
    @DisplayName("Duration edges map onto the continuous buckets")
    void durationEdgesMapToContinuousBuckets() {
        assertEquals(TrackLengthBucket.SHORT, TrackBuckets.fromDuration(45_000L));
        assertEquals(TrackLengthBucket.SHORT, TrackBuckets.fromDuration(89_900L));
        assertEquals(TrackLengthBucket.MEDIUM, TrackBuckets.fromDuration(90_000L));
        assertEquals(TrackLengthBucket.MEDIUM, TrackBuckets.fromDuration(149_900L));
        assertEquals(TrackLengthBucket.LONG, TrackBuckets.fromDuration(150_000L));
        assertEquals(TrackLengthBucket.LONG, TrackBuckets.fromDuration(239_900L));
        assertEquals(TrackLengthBucket.EXTENDED, TrackBuckets.fromDuration(240_000L));
        assertEquals(TrackLengthBucket.EXTENDED, TrackBuckets.fromDuration(330_000L));
        assertEquals(TrackLengthBucket.SHORT, TrackBuckets.fromDuration(44_999L));
        assertEquals(TrackLengthBucket.SHORT, TrackBuckets.fromDuration(0L));
        assertEquals(TrackLengthBucket.EXTENDED, TrackBuckets.fromDuration(330_001L));
        assertEquals(TrackLengthBucket.EXTENDED, TrackBuckets.fromDuration(400_000L));
    }

    @Test
    @DisplayName("Filename tokens include EXTENDED")
    void tokensIncludeExtended() {
        assertEquals(TrackLengthBucket.SHORT, TrackBuckets.fromToken("short"));
        assertEquals(TrackLengthBucket.MEDIUM, TrackBuckets.fromToken("MEDIUM"));
        assertEquals(TrackLengthBucket.LONG, TrackBuckets.fromToken(" long "));
        assertEquals(TrackLengthBucket.EXTENDED, TrackBuckets.fromToken("extended"));
        assertEquals(TrackLengthBucket.EXTENDED, TrackBuckets.fromToken("EXTENDED"));
        assertNull(TrackBuckets.fromToken("unknown"));
        assertNull(TrackBuckets.fromToken(null));
    }
}
