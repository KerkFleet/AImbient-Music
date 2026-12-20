package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Spec 2 DW-18: START honors entry delay and fade-in; pause freezes both; CROSSFADE uses fadeInMillis.
 */
class FadeInEntryDelayTest {

    @Test
    @DisplayName("START waits entryDelayMillis then fades in over fadeInMillis")
    void startWaitsThenFadesIn() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("delay", "tiny-loop-44100.ogg", PlaybackHarness.start(1000L, 400L, true));
            assertTrue(harness.listener.started.isEmpty());
            assertFalse(harness.al.anySourcePlaying());

            harness.advance(399L);
            assertTrue(harness.listener.started.isEmpty());

            harness.advance(1L);
            assertEquals("delay", harness.listener.started.get(0));
            assertEquals(0.0f, harness.playback.slotFadeGain(0), 0.001f);

            harness.advance(500L);
            CrossfadeCurve curve = new CrossfadeCurve(CrossfadeCurve.Type.EQUAL_POWER);
            assertEquals(curve.fadeIn(0.5f), harness.playback.slotFadeGain(0), 0.02f);

            harness.advance(500L);
            assertEquals(1.0f, harness.playback.slotFadeGain(0), 0.001f);
        }
    }

    @Test
    @DisplayName("Ambient 2-6 s and boss 0.5-1 s fades follow the curve")
    void ambientAndBossFadesFollowCurve() {
        assertFadeAtHalf(2000L);
        assertFadeAtHalf(6000L);
        assertFadeAtHalf(500L);
        assertFadeAtHalf(1000L);
    }

    @Test
    @DisplayName("Delay and fade freeze while paused")
    void delayAndFadeFreezeWhilePaused() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("pause-delay", "tiny-loop-44100.ogg", PlaybackHarness.start(1000L, 400L, true));
            harness.playback.setPaused(true);
            harness.playback.pump();
            harness.advance(1000L);
            assertTrue(harness.listener.started.isEmpty());

            harness.playback.setPaused(false);
            harness.playback.pump();
            harness.advance(400L);
            assertEquals("pause-delay", harness.listener.started.get(0));

            harness.playback.setPaused(true);
            harness.playback.pump();
            float frozen = harness.playback.slotFadeGain(0);
            harness.advance(500L);
            assertEquals(frozen, harness.playback.slotFadeGain(0), 0.0001f);

            harness.playback.setPaused(false);
            harness.playback.pump();
            harness.advance(500L);
            assertTrue(harness.playback.slotFadeGain(0) > frozen);
        }
    }

    @Test
    @DisplayName("CROSSFADE overlap uses fadeInMillis")
    void crossfadeUsesFadeInMillis() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("a", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            harness.playback.play(
                    PlaybackHarness.track("b", "tiny-loop-44100.ogg"),
                    PlaybackHarness.crossfade(800L));
            harness.playback.pump();
            harness.advance(400L);
            CrossfadeCurve curve = new CrossfadeCurve(CrossfadeCurve.Type.EQUAL_POWER);
            assertEquals(curve.fadeIn(0.5f), harness.playback.slotFadeGain(1), 0.02f);
            harness.advance(400L);
            assertEquals(1.0f, harness.playback.slotFadeGain(1), 0.001f);
        }
    }

    private static void assertFadeAtHalf(long fadeInMillis) {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("fade", "tiny-loop-44100.ogg", PlaybackHarness.start(fadeInMillis, 0L, true));
            harness.advance(fadeInMillis / 2L);
            CrossfadeCurve curve = new CrossfadeCurve(CrossfadeCurve.Type.EQUAL_POWER);
            assertEquals(curve.fadeIn(0.5f), harness.playback.slotFadeGain(0), 0.02f);
        }
    }
}
