package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Ambient length mix after the vignette step-down was replaced by weighted draws.
 */
class TrackLengthVignetteTest {

    private static final long SEED = 99L;
    private static final int SAMPLES = 2_000;

    @Test
    @DisplayName("Ambient Dynamic draws keep SHORT and MEDIUM chances beside LONG and EXTENDED")
    void ambientMixKeepsShortAndMediumBesideLongerTracks() {
        TrackLengthPolicy policy = new TrackLengthPolicy(SeededRandom.of(SEED));
        Map<TrackLengthBucket, Integer> counts = emptyCounts();
        ContextSnapshot exploring = Snapshots.plains();
        for (int i = 0; i < SAMPLES; i++) {
            TrackLengthBucket bucket = policy.choose(
                    exploring, false, false, 0L, TrackLengthPreference.DYNAMIC, 0.17);
            counts.put(bucket, counts.get(bucket) + 1);
        }
        for (TrackLengthBucket bucket : TrackLengthBucket.values()) {
            assertTrue(counts.get(bucket) > 0, bucket + " never appeared");
        }
        int longer = counts.get(TrackLengthBucket.LONG) + counts.get(TrackLengthBucket.EXTENDED);
        assertTrue(longer > SAMPLES / 2, "LONG+EXTENDED should stay the majority");
    }

    @Test
    @DisplayName("vignetteChance does not change the ambient mix")
    void vignetteChanceIsIgnored() {
        assertEquals(sequence(SEED, 0.0), sequence(SEED, 0.99));
    }

    @Test
    @DisplayName("Same seed draws the same ambient sequence")
    void sameSeedSameAmbientSequence() {
        assertEquals(sequence(SEED, 0.17), sequence(SEED, 0.17));
    }

    private static String sequence(long seed, double vignetteChance) {
        TrackLengthPolicy policy = new TrackLengthPolicy(SeededRandom.of(seed));
        StringBuilder builder = new StringBuilder();
        ContextSnapshot exploring = Snapshots.plains();
        for (int i = 0; i < 20; i++) {
            builder.append(policy.choose(
                    exploring, false, false, 0L, TrackLengthPreference.DYNAMIC, vignetteChance).name());
        }
        return builder.toString();
    }

    private static Map<TrackLengthBucket, Integer> emptyCounts() {
        Map<TrackLengthBucket, Integer> counts = new EnumMap<>(TrackLengthBucket.class);
        for (TrackLengthBucket bucket : TrackLengthBucket.values()) {
            counts.put(bucket, 0);
        }
        return counts;
    }
}
