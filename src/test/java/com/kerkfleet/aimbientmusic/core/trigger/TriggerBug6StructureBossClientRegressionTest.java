package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Stabilizer half of trigger bug 6: location-keyed structure dedup and boss debounce.
 */
class TriggerBug6StructureBossClientRegressionTest {

    @Test
    @DisplayName("Structure dedup is location-keyed, not type-only")
    void structureDedupIsLocationKeyed() {
        StabilizerHarness harness = new StabilizerHarness(3L);
        StructureSighting first = new StructureSighting("minecraft:village", 2, 2);
        StructureSighting second = new StructureSighting("minecraft:village", 18, 9);

        harness.observe(Snapshots.plains());
        StabilizerTick firstVisit = harness.observe(Snapshots.builder().structures(first).build());
        StabilizerTick sameAgain = harness.observe(Snapshots.builder().structures(first).build());
        StabilizerTick otherVillage = harness.observe(Snapshots.builder().structures(second).build());

        assertEquals(1, count(firstVisit, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(0, count(sameAgain, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(1, count(otherVillage, StabilizedTrigger.STRUCTURE_DISCOVERY));
    }

    @Test
    @DisplayName("Boss bar flicker does not retrigger")
    void bossBarFlickerDoesNotRetrigger() {
        StabilizerHarness harness = new StabilizerHarness(3L);
        ContextSnapshot barOn = Snapshots.builder().bossBarVisible(true).build();
        ContextSnapshot barOff = Snapshots.plains();

        harness.observe(Snapshots.plains());
        harness.hold(barOn, 1_000L);
        harness.observe(barOff);
        assertFalse(harness.stabilizer.nearBoss());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.BOSS_START));

        harness.hold(barOn, 5_000L);
        assertTrue(harness.stabilizer.nearBoss());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.BOSS_START));

        harness.hold(barOff, 1_000L);
        harness.hold(barOn, 1_000L);
        assertTrue(harness.stabilizer.nearBoss());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.BOSS_START));
    }

    @Test
    @DisplayName("Boss encounter exits after 8 s without a boss signal")
    void bossExitsAfterQuietPeriod() {
        StabilizerHarness harness = new StabilizerHarness(3L);
        ContextSnapshot barOn = Snapshots.builder().bossBarVisible(true).build();

        harness.observe(Snapshots.plains());
        harness.hold(barOn, 5_000L);
        assertTrue(harness.stabilizer.nearBoss());

        harness.hold(Snapshots.plains(), 8_000L);
        assertFalse(harness.stabilizer.nearBoss());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.BOSS_END));
    }

    private static int count(StabilizerTick tick, StabilizedTrigger trigger) {
        int total = 0;
        for (StabilizedTrigger candidate : tick.triggers()) {
            if (candidate == trigger) {
                total++;
            }
        }
        return total;
    }
}
