package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;

/**
 * Fixed-seed tests for the IDLE ~70% soft-trigger roll.
 */
class SoftTriggerRollTest {

    private static final int SAMPLES = 400;

    @Test
    @DisplayName("IDLE soft triggers play about 70% of the time")
    void idleSoftTriggersPlayAboutSeventyPercent() {
        int plays = 0;
        for (int i = 0; i < SAMPLES; i++) {
            DirectorHarness harness = settleForestFromIdle(1000L + i, DirectorSettings.defaults());
            if (harness.director.state() == MusicDirectorState.PLAYING) {
                plays++;
            }
        }
        double rate = plays / (double) SAMPLES;
        assertTrue(rate >= 0.64 && rate <= 0.76, "soft-trigger rate " + rate);
    }

    @Test
    @DisplayName("A miss stays IDLE with settled context unchanged and no cooldown")
    void missLeavesIdleWithoutResetOrCooldown() {
        DirectorHarness harness = null;
        for (int i = 0; i < 80; i++) {
            DirectorHarness candidate = settleForestFromIdle(50L + i, DirectorSettings.defaults());
            if (candidate.director.state() == MusicDirectorState.IDLE) {
                harness = candidate;
                break;
            }
        }
        assertTrue(harness != null, "expected at least one miss");
        assertEquals(MusicDirectorState.IDLE, harness.director.state());
        assertEquals("minecraft:forest", harness.director.settled().biomeId());
        assertEquals(0L, harness.director.cooldownDurationMillis());
        assertTrue(harness.audio.plays.isEmpty());
    }

    @Test
    @DisplayName("Continuous skips the soft-trigger roll")
    void continuousSkipsTheRoll() {
        DirectorSettings continuous = DirectorSettings.defaults()
                .withMusicFrequency(MusicFrequency.CONTINUOUS);
        for (int i = 0; i < 40; i++) {
            DirectorHarness harness = settleForestFromIdle(200L + i, continuous);
            assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        }
    }

    private static DirectorHarness settleForestFromIdle(long seed, DirectorSettings settings) {
        DirectorHarness harness = new DirectorHarness(seed, settings);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();
        harness.observe(forest);
        harness.holdUntilForest(forest);
        return harness;
    }
}
