package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Regression for trigger bug 4: PLAYING ticks must still evaluate context.
 */
class TriggerBug4PlayingTickRegressionTest {

    private static final long SEED = 4L;

    @Test
    @DisplayName("Combat can preempt while PLAYING")
    void combatPreemptsWhilePlaying() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        String first = harness.audio.currentTrackId;

        harness.observe(Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build());

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() >= 2);
        assertNotEquals(first, harness.audio.currentTrackId);
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
        assertTrue(harness.audio.lastOptions().loop());
        assertTrue(harness.director.looping());
    }
}
