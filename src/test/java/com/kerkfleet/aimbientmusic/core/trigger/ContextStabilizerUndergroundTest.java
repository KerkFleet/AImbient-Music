package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fake-clock and fixed-seed tests for surface-to-cave dwell.
 */
class ContextStabilizerUndergroundTest {

    private static final long SEED = 99L;

    @Test
    @DisplayName("Underground flag must hold its drawn 4-7 s dwell")
    void undergroundMustHoldDrawnDwell() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot cave = Snapshots.builder().underground(true).build();

        harness.observe(Snapshots.plains());
        harness.observe(cave);
        assertFalse(harness.stabilizer.settled().underground());

        harness.hold(cave, 3_000L);
        assertFalse(harness.stabilizer.settled().underground());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));

        long remaining = harness.holdUntil(
                cave,
                5_000L,
                current -> current.stabilizer.settled().underground());
        long drawn = 3_000L + remaining;
        assertTrue(harness.stabilizer.settled().underground());
        assertTrue(drawn >= 4_000L && drawn <= 7_000L);
    }

    @Test
    @DisplayName("Underground flicker shorter than the drawn dwell emits nothing")
    void shortUndergroundFlickerEmitsNothing() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot cave = Snapshots.builder().underground(true).build();

        harness.observe(Snapshots.plains());
        harness.hold(cave, 2_000L);
        harness.hold(Snapshots.plains(), 1_000L);
        harness.hold(Snapshots.plains(), 8_000L);

        assertFalse(harness.stabilizer.settled().underground());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
    }
}
