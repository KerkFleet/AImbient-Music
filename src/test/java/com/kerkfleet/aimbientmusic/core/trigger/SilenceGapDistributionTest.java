package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;

/**
 * Fixed-seed tests for non-uniform Balanced silence gaps.
 */
class SilenceGapDistributionTest {

    private static final long SEED = 7L;
    private static final int SAMPLES = 1_000;

    @Test
    @DisplayName("Balanced gaps include 30-60 s breaths and 5-7 min quiet spells")
    void balancedGapsIncludeBreathsAndQuietSpells() {
        PacingPolicy policy = new PacingPolicy(SeededRandom.of(SEED));
        int breaths = 0;
        int quiets = 0;
        Set<Long> distinct = new HashSet<>();
        for (int i = 0; i < SAMPLES; i++) {
            long gap = policy.drawSilenceGapMillis(MusicFrequency.BALANCED);
            distinct.add(gap);
            if (PacingPolicy.isShortBreath(gap)) {
                breaths++;
            }
            if (PacingPolicy.isLongQuietSpell(gap)) {
                quiets++;
            }
        }
        assertTrue(breaths > 0, "expected short breaths");
        assertTrue(quiets > 0, "expected long quiet spells");
        assertTrue(distinct.size() > 10, "distribution should be non-uniform");
        assertTrue(breaths < SAMPLES / 2);
        assertTrue(quiets < SAMPLES / 2);
    }

    @Test
    @DisplayName("Same seed draws the same gap sequence")
    void sameSeedSameGapSequence() {
        assertEquals(sequence(SEED), sequence(SEED));
    }

    @Test
    @DisplayName("Simulated Balanced uptime stays 50-60%")
    void simulatedUptimeStaysInRange() {
        PacingPolicySimulationTest.SimulationResult result = PacingPolicySimulationTest.simulate(42L);
        assertTrue(result.uptime() >= 0.50 && result.uptime() <= 0.60, "uptime " + result.uptime());
    }

    private static String sequence(long seed) {
        PacingPolicy policy = new PacingPolicy(SeededRandom.of(seed));
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 25; i++) {
            builder.append(policy.drawSilenceGapMillis(MusicFrequency.BALANCED)).append(',');
        }
        return builder.toString();
    }
}
