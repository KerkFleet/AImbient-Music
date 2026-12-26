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
    @DisplayName("SHORT contains 45 seconds up to but not including 90 seconds")
    void shortContainsFortyFiveUntilNinetySeconds() {
        assertFalse(TrackLengthBucket.SHORT.contains(44_999L));
        assertTrue(TrackLengthBucket.SHORT.contains(45_000L));
        assertTrue(TrackLengthBucket.SHORT.contains(89_900L));
        assertFalse(TrackLengthBucket.SHORT.contains(90_000L));
    }

    @Test
    @DisplayName("MEDIUM contains 90 seconds up to but not including 150 seconds")
    void mediumContainsNinetyUntilOneHundredFiftySeconds() {
        assertFalse(TrackLengthBucket.MEDIUM.contains(89_999L));
        assertTrue(TrackLengthBucket.MEDIUM.contains(90_000L));
        assertTrue(TrackLengthBucket.MEDIUM.contains(149_900L));
        assertFalse(TrackLengthBucket.MEDIUM.contains(150_000L));
    }

    @Test
    @DisplayName("LONG contains 150 seconds up to but not including 240 seconds")
    void longContainsOneHundredFiftyUntilTwoHundredFortySeconds() {
        assertFalse(TrackLengthBucket.LONG.contains(149_999L));
        assertTrue(TrackLengthBucket.LONG.contains(150_000L));
        assertTrue(TrackLengthBucket.LONG.contains(239_900L));
        assertFalse(TrackLengthBucket.LONG.contains(240_000L));
    }

    @Test
    @DisplayName("EXTENDED contains 240-330 seconds inclusive")
    void extendedContainsTwoHundredFortyToThreeHundredThirtySeconds() {
        assertFalse(TrackLengthBucket.EXTENDED.contains(239_999L));
        assertTrue(TrackLengthBucket.EXTENDED.contains(240_000L));
        assertTrue(TrackLengthBucket.EXTENDED.contains(330_000L));
        assertFalse(TrackLengthBucket.EXTENDED.contains(330_001L));
    }

    @Test
    @DisplayName("Shared edges belong to the longer bucket")
    void sharedEdgesBelongToTheLongerBucket() {
        assertFalse(TrackLengthBucket.SHORT.contains(90_000L));
        assertTrue(TrackLengthBucket.MEDIUM.contains(90_000L));
        assertFalse(TrackLengthBucket.MEDIUM.contains(150_000L));
        assertTrue(TrackLengthBucket.LONG.contains(150_000L));
        assertFalse(TrackLengthBucket.LONG.contains(240_000L));
        assertTrue(TrackLengthBucket.EXTENDED.contains(240_000L));
    }

    @Test
    @DisplayName("Named duration edges sit in the continuous buckets")
    void namedDurationEdgesSitInContinuousBuckets() {
        assertTrue(TrackLengthBucket.SHORT.contains(45_000L));
        assertTrue(TrackLengthBucket.SHORT.contains(89_900L));
        assertTrue(TrackLengthBucket.MEDIUM.contains(90_000L));
        assertTrue(TrackLengthBucket.MEDIUM.contains(149_900L));
        assertTrue(TrackLengthBucket.LONG.contains(150_000L));
        assertTrue(TrackLengthBucket.LONG.contains(239_900L));
        assertTrue(TrackLengthBucket.EXTENDED.contains(240_000L));
        assertTrue(TrackLengthBucket.EXTENDED.contains(330_000L));
        assertFalse(TrackLengthBucket.SHORT.contains(44_999L));
        assertFalse(TrackLengthBucket.EXTENDED.contains(330_001L));
    }
}
