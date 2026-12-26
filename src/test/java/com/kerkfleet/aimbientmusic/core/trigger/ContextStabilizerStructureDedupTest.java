package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Location-keyed structure dedup tests.
 */
class ContextStabilizerStructureDedupTest {

    @Test
    @DisplayName("The same structure origin triggers once")
    void sameStructureOriginTriggersOnce() {
        StabilizerHarness harness = new StabilizerHarness(1L);
        StructureSighting village = new StructureSighting("minecraft:village", 3, 7);
        ContextSnapshot inside = Snapshots.builder().structures(village).build();

        harness.observe(Snapshots.plains());
        StabilizerTick first = harness.observe(inside);
        StabilizerTick again = harness.observe(inside);

        assertEquals(1, count(first, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(0, count(again, StabilizedTrigger.STRUCTURE_DISCOVERY));
    }

    @Test
    @DisplayName("The same structure id at a different origin chunk triggers again")
    void differentOriginChunkTriggersAgain() {
        StabilizerHarness harness = new StabilizerHarness(1L);
        StructureSighting firstVillage = new StructureSighting("minecraft:village", 3, 7);
        StructureSighting secondVillage = new StructureSighting("minecraft:village", 20, 4);

        harness.observe(Snapshots.plains());
        harness.observe(Snapshots.builder().structures(firstVillage).build());
        StabilizerTick second = harness.observe(Snapshots.builder().structures(secondVillage).build());

        assertEquals(1, count(second, StabilizedTrigger.STRUCTURE_DISCOVERY));
    }

    @Test
    @DisplayName("Missing structure data pauses structure triggers without error")
    void missingStructureDataPausesWithoutError() {
        StabilizerHarness harness = new StabilizerHarness(1L);
        ContextSnapshot missing = Snapshots.builder()
                .structureDataAvailable(false)
                .structures(new StructureSighting("minecraft:village", 1, 1))
                .build();

        harness.observe(Snapshots.plains());
        StabilizerTick tick = harness.observe(missing);
        StabilizerTick later = harness.observe(missing);

        assertFalse(tick.structureTriggersEnabled());
        assertFalse(later.structureTriggersEnabled());
        assertEquals(0, count(tick, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(0, count(later, StabilizedTrigger.STRUCTURE_DISCOVERY));
    }

    @Test
    @DisplayName("Structure triggers resume after missing data becomes available")
    void structureTriggersResumeWhenDataArrives() {
        StabilizerHarness harness = new StabilizerHarness(1L);
        StructureSighting village = new StructureSighting("minecraft:village", 3, 7);
        ContextSnapshot missing = Snapshots.builder()
                .structureDataAvailable(false)
                .structures(village)
                .build();
        ContextSnapshot recovered = Snapshots.builder().structures(village).build();

        harness.observe(Snapshots.plains());
        harness.observe(missing);
        StabilizerTick resumed = harness.observe(recovered);
        StabilizerTick again = harness.observe(recovered);

        assertTrue(resumed.structureTriggersEnabled());
        assertEquals(1, count(resumed, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(0, count(again, StabilizedTrigger.STRUCTURE_DISCOVERY));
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
