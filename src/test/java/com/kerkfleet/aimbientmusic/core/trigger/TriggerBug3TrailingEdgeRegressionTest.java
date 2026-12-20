package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression for trigger bug 3: changes fire on the trailing edge, not the leading edge.
 */
class TriggerBug3TrailingEdgeRegressionTest {

    private static final long SEED = 5L;

    @Test
    @DisplayName("A biome change fires only after it has held for its dwell")
    void biomeChangeFiresOnlyAfterDwell() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();

        harness.observe(Snapshots.plains());
        StabilizerTick leading = harness.observe(forest);

        assertFalse(leading.triggers().contains(StabilizedTrigger.BIOME_CHANGE));
        assertEquals("minecraft:plains", harness.stabilizer.settled().biomeId());

        harness.hold(forest, 7_000L);
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.BIOME_CHANGE));
        assertEquals("minecraft:plains", harness.stabilizer.settled().biomeId());

        boolean fired = false;
        for (int second = 0; second < 12; second++) {
            harness.hold(forest, 1_000L);
            if (harness.lastTick.triggers().contains(StabilizedTrigger.BIOME_CHANGE)) {
                fired = true;
                break;
            }
        }
        assertTrue(fired);
        assertEquals("minecraft:forest", harness.stabilizer.settled().biomeId());
    }
}
