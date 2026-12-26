package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression for trigger bug 1: underground and activity must stay eligible.
 */
class TriggerBug1EligibilityRegressionTest {

    private static final long SEED = 11L;

    @Test
    @DisplayName("Settled underground changes are eligible triggers")
    void settledUndergroundChangeIsEligible() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot cave = Snapshots.builder().underground(true).build();

        harness.observe(Snapshots.plains());
        harness.observe(cave);
        harness.holdUntil(cave, 12_000L, current -> current.stabilizer.settled().underground());

        assertTrue(harness.stabilizer.settled().underground());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
    }

    @Test
    @DisplayName("Settled activity changes are eligible triggers")
    void settledActivityChangeIsEligible() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot mining = Snapshots.builder().activity("mining").build();

        harness.observe(Snapshots.plains());
        harness.observe(mining);
        harness.holdUntil(mining, 8_000L, current -> "mining".equals(current.stabilizer.settled().activity()));

        assertEquals("mining", harness.stabilizer.settled().activity());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.ACTIVITY_CHANGE));
    }
}
