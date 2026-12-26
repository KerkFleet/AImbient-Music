package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;

/**
 * OpenAL fade-outs honor the configured duration on the streaming pump.
 */
class OpenAlFadeOutDurationTest {

    @Test
    @DisplayName("Default fade-out stays active at 3 s and finishes at 6 s")
    void defaultFadeOutUsesSixSeconds() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("a", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            assertEquals(6_000L, harness.playback.fadeOutDurationMillis());

            harness.playback.fadeOutAndStop(6_000L, FadeReason.TRACK_END);
            harness.playback.pump();
            harness.advance(3_000L);
            assertTrue(harness.playback.slotOccupied(0), "fade must still be running at 3 s");
            assertTrue(harness.playback.slotFadeGain(0) > 0.0f);

            harness.advance(3_000L);
            assertFalse(harness.playback.slotOccupied(0));
        }
    }

    @Test
    @DisplayName("Configured 1.5 s fade-out finishes at 1.5 s")
    void configuredFadeOutUsesYamlDuration() {
        StreamingSettings settings = new StreamingSettings(
                new CrossfadeCurve(CrossfadeCurve.Type.EQUAL_POWER),
                0.25f,
                500L,
                4,
                250,
                1000L,
                1.0f,
                1_500L);
        try (PlaybackHarness harness = new PlaybackHarness(settings)) {
            harness.play("a", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            assertEquals(1_500L, harness.playback.fadeOutDurationMillis());

            harness.playback.fadeOutAndStop(1_500L, FadeReason.TRACK_END);
            harness.playback.pump();
            harness.advance(1_000L);
            assertTrue(harness.playback.slotOccupied(0));

            harness.advance(500L);
            assertFalse(harness.playback.slotOccupied(0));
        }
    }
}
