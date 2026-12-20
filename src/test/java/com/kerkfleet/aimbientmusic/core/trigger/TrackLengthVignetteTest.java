package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Fixed-seed tests for ambient vignette step-down.
 */
class TrackLengthVignetteTest {

    private static final long SEED = 99L;
    private static final int SAMPLES = 2_000;

    @Test
    @DisplayName("About 15-20% of ambient Medium/Long picks step down one bucket")
    void ambientMediumAndLongSometimesStepDown() {
        TrackLengthPolicy policy = new TrackLengthPolicy(SeededRandom.of(SEED));
        int mediumDown = 0;
        int longDown = 0;
        for (int i = 0; i < SAMPLES; i++) {
            if (policy.applyVignette(TrackLengthBucket.MEDIUM, false, 0.17) == TrackLengthBucket.SHORT) {
                mediumDown++;
            }
            if (policy.applyVignette(TrackLengthBucket.LONG, false, 0.17) == TrackLengthBucket.MEDIUM) {
                longDown++;
            }
        }
        assertRate(mediumDown, SAMPLES);
        assertRate(longDown, SAMPLES);
    }

    @Test
    @DisplayName("Combat, boss, and SHORT picks never step down")
    void combatBossAndShortNeverStepDown() {
        TrackLengthPolicy policy = new TrackLengthPolicy(SeededRandom.of(SEED));
        for (int i = 0; i < SAMPLES; i++) {
            assertEquals(
                    TrackLengthBucket.MEDIUM,
                    policy.applyVignette(TrackLengthBucket.MEDIUM, true, 0.17));
            assertEquals(
                    TrackLengthBucket.LONG,
                    policy.applyVignette(TrackLengthBucket.LONG, true, 0.17));
            assertEquals(
                    TrackLengthBucket.SHORT,
                    policy.applyVignette(TrackLengthBucket.SHORT, false, 0.17));
        }
    }

    @Test
    @DisplayName("Same seed draws the same vignette sequence")
    void sameSeedSameVignetteSequence() {
        assertEquals(sequence(SEED), sequence(SEED));
    }

    private static String sequence(long seed) {
        TrackLengthPolicy policy = new TrackLengthPolicy(SeededRandom.of(seed));
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 20; i++) {
            builder.append(policy.applyVignette(TrackLengthBucket.MEDIUM, false, 0.17).name());
        }
        return builder.toString();
    }

    private static void assertRate(int hits, int samples) {
        double rate = hits / (double) samples;
        assertTrue(rate >= 0.15 && rate <= 0.20, "vignette rate " + rate);
    }
}
