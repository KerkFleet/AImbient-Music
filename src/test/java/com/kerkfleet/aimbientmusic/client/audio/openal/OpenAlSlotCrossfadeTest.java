package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;

/**
 * Spec 2 DW-3: slot gains follow the curve and the old slot is released only after the fade.
 */
class OpenAlSlotCrossfadeTest {

    @Test
    @DisplayName("Crossfade follows equal-power gains and releases the old slot at the end")
    void crossfadeFollowsCurveAndReleasesOldSlot() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("a", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            harness.playback.play(
                    PlaybackHarness.track("b", "tiny-loop-44100.ogg"),
                    PlaybackHarness.crossfade(1000L));
            harness.playback.pump();

            assertTrue(harness.playback.slotOccupied(0));
            assertTrue(harness.playback.slotOccupied(1));
            assertEquals(0.0f, harness.playback.slotFadeGain(1), 0.001f);

            harness.advance(500L);
            CrossfadeCurve curve = new CrossfadeCurve(CrossfadeCurve.Type.EQUAL_POWER);
            assertEquals(curve.fadeOut(0.5f), harness.playback.slotFadeGain(0), 0.02f);
            assertEquals(curve.fadeIn(0.5f), harness.playback.slotFadeGain(1), 0.02f);
            assertTrue(harness.playback.slotOccupied(0), "old slot must not hard-stop before the fade completes");

            harness.advance(500L);
            assertFalse(harness.playback.slotOccupied(0));
            assertTrue(harness.playback.slotOccupied(1));
            assertEquals(1.0f, harness.playback.slotFadeGain(1), 0.001f);
            assertTrue(harness.listener.ended.stream()
                    .anyMatch(ended -> "a".equals(ended.trackId())
                            && ended.reason() == PlaybackEndReason.STOPPED));
        }
    }
}
