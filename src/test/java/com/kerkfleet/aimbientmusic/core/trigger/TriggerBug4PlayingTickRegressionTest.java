package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.InterruptionStyle;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Regression for trigger bug 4: PLAYING ticks must still evaluate context.
 */
class TriggerBug4PlayingTickRegressionTest {

    private static final long SEED = 4L;

    @Test
    @DisplayName("Combat can preempt while PLAYING under Balanced")
    void combatPreemptsWhilePlayingBalanced() {
        DirectorHarness harness = playingAmbient(InterruptionStyle.BALANCED);
        String first = harness.audio.currentTrackId;
        harness.observe(Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() >= 2);
        assertTrue(!first.equals(harness.audio.currentTrackId));
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
        assertTrue(harness.audio.lastOptions().loop());
    }

    @Test
    @DisplayName("Combat can preempt while PLAYING under Responsive")
    void combatPreemptsWhilePlayingResponsive() {
        DirectorHarness harness = playingAmbient(InterruptionStyle.RESPONSIVE);
        harness.observe(Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build());
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
        assertTrue(harness.director.looping());
    }

    private static DirectorHarness playingAmbient(InterruptionStyle style) {
        DirectorHarness harness = new DirectorHarness(
                SEED, DirectorSettings.defaults().withInterruptionStyle(style));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }
}
