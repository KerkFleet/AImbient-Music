package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regression for trigger bug 5: pacing must not reset context or depend on a play roll.
 */
class TriggerBug5NoResetRegressionTest {

    private static final long SEED = 5L;

    @Test
    @DisplayName("Pacing does not reset settled context")
    void pacingDoesNotResetSettledContext() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmup();
        harness.completeEntryDelay();
        ContextSnapshot settled = harness.director.settled();
        harness.finishCurrentTrack();
        harness.holdCurrent(2_000L);
        assertSame(settled.biomeId(), harness.director.settled().biomeId());
        assertEquals("minecraft:plains", harness.director.settled().biomeId());
        assertEquals("exploring", harness.director.settled().activity());
    }

    @Test
    @DisplayName("A soft-trigger miss does not reset context")
    void missDoesNotResetContext() {
        DirectorHarness missed = null;
        for (int i = 0; i < 80; i++) {
            DirectorHarness harness = new DirectorHarness(80L + i);
            harness.finishWarmupWithoutAmbient();
            harness.library.matchAvailable = true;
            ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();
            harness.observe(forest);
            harness.holdUntilForest(forest);
            if (harness.director.state() == MusicDirectorState.IDLE) {
                missed = harness;
                break;
            }
        }
        assertTrue(missed != null);
        assertEquals("minecraft:forest", missed.director.settled().biomeId());
        assertEquals(MusicDirectorState.IDLE, missed.director.state());
    }

    @Test
    @DisplayName("Director pacing does not use ProbabilityRollStage")
    void directorDoesNotDependOnProbabilityRollStage() throws Exception {
        Path director = Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/core/trigger/MusicDirector.java");
        String source = Files.readString(director);
        assertTrue(!source.contains("ProbabilityRollStage"));
        assertTrue(!source.contains("resetContext"));
    }
}
