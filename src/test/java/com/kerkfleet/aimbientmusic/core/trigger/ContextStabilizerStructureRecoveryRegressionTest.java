package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;

/**
 * Fake-clock regression: missing join-tick structure data recovers later.
 */
class ContextStabilizerStructureRecoveryRegressionTest {

    private static final long SEED = 11L;
    private static final String UNAVAILABLE_LOG =
            "Structure data is unavailable; structure triggers paused until data arrives";
    private static final String RECOVERED_LOG =
            "Structure data recovered; structure triggers resumed";
    private static final String SESSION_LATCH_LOG =
            "structure triggers are disabled for this session";

    @Test
    @DisplayName("Join ticks without structure data recover and fire without a relog")
    void missingJoinDataRecoversAndFiresWithoutRelog() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        StructureSighting village = new StructureSighting("minecraft:village", 3, 7, 0.0);
        ContextSnapshot missing = Snapshots.builder()
                .structureDataAvailable(false)
                .build();
        ContextSnapshot inside = Snapshots.builder().structures(village).build();

        StabilizerTick join = harness.observe(missing);
        StabilizerTick oneSecondLater = harness.hold(missing, 1_000L);

        assertFalse(join.structureTriggersEnabled());
        assertFalse(oneSecondLater.structureTriggersEnabled());
        assertEquals(0, count(join, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(0, count(oneSecondLater, StabilizedTrigger.STRUCTURE_DISCOVERY));

        StabilizerTick recovered = harness.observe(inside);
        StabilizerTick sameVillage = harness.observe(inside);

        assertTrue(recovered.structureTriggersEnabled());
        assertEquals(1, count(recovered, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(0, count(sameVillage, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(Snapshots.SESSION, recovered.settled().sessionId());
    }

    @Test
    @DisplayName("A later data gap after join still recovers structure triggers")
    void laterGapAfterJoinStillRecovers() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        StructureSighting village = new StructureSighting("minecraft:village", 3, 7, 0.0);
        StructureSighting temple = new StructureSighting("minecraft:desert_pyramid", 12, 4, 0.0);
        ContextSnapshot join = Snapshots.plains();
        ContextSnapshot missing = Snapshots.builder()
                .structureDataAvailable(false)
                .build();
        ContextSnapshot recoveredVillage = Snapshots.builder().structures(village).build();
        ContextSnapshot recoveredTemple = Snapshots.builder().structures(temple).build();

        harness.observe(join);
        StabilizerTick gap = harness.hold(missing, 1_000L);
        assertFalse(gap.structureTriggersEnabled());
        assertEquals(0, count(gap, StabilizedTrigger.STRUCTURE_DISCOVERY));

        StabilizerTick recovered = harness.observe(recoveredVillage);
        assertTrue(recovered.structureTriggersEnabled());
        assertEquals(1, count(recovered, StabilizedTrigger.STRUCTURE_DISCOVERY));

        harness.hold(missing, 1_000L);
        StabilizerTick secondRecovery = harness.observe(recoveredTemple);
        assertTrue(secondRecovery.structureTriggersEnabled());
        assertEquals(1, count(secondRecovery, StabilizedTrigger.STRUCTURE_DISCOVERY));
    }

    @Test
    @DisplayName("Unavailable and recovered structure data each log at most once")
    void unavailableAndRecoveredLogsFireAtMostOnce() {
        try (LogCapture logs = LogCapture.attach(ContextStabilizer.class)) {
            StabilizerHarness harness = new StabilizerHarness(SEED);
            StructureSighting village = new StructureSighting("minecraft:village", 3, 7, 0.0);
            ContextSnapshot missing = Snapshots.builder()
                    .structureDataAvailable(false)
                    .build();
            ContextSnapshot inside = Snapshots.builder().structures(village).build();

            harness.observe(missing);
            harness.hold(missing, 2_000L);
            harness.observe(inside);
            harness.hold(inside, 1_000L);
            harness.hold(missing, 2_000L);
            harness.observe(inside);
            harness.hold(inside, 1_000L);

            String captured = logs.joined();
            assertEquals(1, countLines(logs, UNAVAILABLE_LOG), captured);
            assertEquals(1, countLines(logs, RECOVERED_LOG), captured);
            assertFalse(captured.contains(SESSION_LATCH_LOG), captured);
        }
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

    private static long countLines(LogCapture logs, String fragment) {
        return logs.messages().stream().filter(line -> line.contains(fragment)).count();
    }
}
