package com.kerkfleet.aimbientmusic.domain.models;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link TrackLengthBucket#contains(long)}.
 *
 * @author KerkFleet
 */
class TrackLengthBucketTest {

    @Test
    @DisplayName("SHORT contains 45-60 seconds inclusive")
    void shortContainsFortyFiveToSixtySeconds() {
        assertFalse(TrackLengthBucket.SHORT.contains(44_999L));
        assertTrue(TrackLengthBucket.SHORT.contains(45_000L));
        assertTrue(TrackLengthBucket.SHORT.contains(52_000L));
        assertTrue(TrackLengthBucket.SHORT.contains(60_000L));
        assertFalse(TrackLengthBucket.SHORT.contains(60_001L));
    }

    @Test
    @DisplayName("MEDIUM contains 90-120 seconds inclusive")
    void mediumContainsNinetyToOneHundredTwentySeconds() {
        assertFalse(TrackLengthBucket.MEDIUM.contains(89_999L));
        assertTrue(TrackLengthBucket.MEDIUM.contains(90_000L));
        assertTrue(TrackLengthBucket.MEDIUM.contains(105_000L));
        assertTrue(TrackLengthBucket.MEDIUM.contains(120_000L));
        assertFalse(TrackLengthBucket.MEDIUM.contains(120_001L));
    }

    @Test
    @DisplayName("LONG contains 150-180 seconds inclusive")
    void longContainsOneHundredFiftyToOneHundredEightySeconds() {
        assertFalse(TrackLengthBucket.LONG.contains(149_999L));
        assertTrue(TrackLengthBucket.LONG.contains(150_000L));
        assertTrue(TrackLengthBucket.LONG.contains(165_000L));
        assertTrue(TrackLengthBucket.LONG.contains(180_000L));
        assertFalse(TrackLengthBucket.LONG.contains(180_001L));
    }

    @Test
    @DisplayName("Gaps between buckets are contained by no bucket")
    void gapsBetweenBucketsAreUncontained() {
        assertFalse(TrackLengthBucket.SHORT.contains(75_000L));
        assertFalse(TrackLengthBucket.MEDIUM.contains(75_000L));
        assertFalse(TrackLengthBucket.LONG.contains(75_000L));
        assertFalse(TrackLengthBucket.SHORT.contains(135_000L));
        assertFalse(TrackLengthBucket.MEDIUM.contains(135_000L));
        assertFalse(TrackLengthBucket.LONG.contains(135_000L));
    }
}
