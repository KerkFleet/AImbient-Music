package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression for trigger bug 2: settled context is always a real observation.
 */
class TriggerBug2BaselineRegressionTest {

    private static final long SEED = 21L;

    @Test
    @DisplayName("Held candidates never produce a mixed baseline")
    void heldCandidateKeepsRealSettledSnapshot() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot plains = Snapshots.plains();
        ContextSnapshot caveForest = Snapshots.builder()
                .biomeId("minecraft:forest")
                .underground(true)
                .activity("mining")
                .build();

        harness.observe(plains);
        harness.observe(caveForest);
        harness.hold(caveForest, 2_000L);

        ContextSnapshot settled = harness.stabilizer.settled();
        assertEquals(plains, settled);
        assertTrue(harness.settledEqualsObserved(settled));
        assertEquals("minecraft:plains", settled.biomeId());
        assertEquals("exploring", settled.activity());
        assertFalse(settled.underground());
    }

    @Test
    @DisplayName("Settled context equals a real observed snapshot after dwell")
    void settledContextEqualsRealObservationAfterDwell() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();

        harness.observe(Snapshots.plains());
        harness.observe(forest);
        harness.holdUntil(
                forest,
                18_000L,
                current -> "minecraft:forest".equals(current.stabilizer.settled().biomeId()));

        ContextSnapshot settled = harness.stabilizer.settled();
        assertEquals(forest, settled);
        assertTrue(harness.settledEqualsObserved(settled));
    }
}
