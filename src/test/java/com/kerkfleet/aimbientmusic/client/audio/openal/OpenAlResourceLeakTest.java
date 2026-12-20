package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;

/**
 * Spec 2 DW-5: created OpenAL sources and buffers return to zero after lifecycle events.
 */
class OpenAlResourceLeakTest {

    @Test
    @DisplayName("Track end releases every source and buffer this playback created")
    void trackEndReleasesResources() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("end", "tiny-stereo-44100.ogg", PlaybackHarness.start(0L, 0L, false));
            for (int i = 0; i < 20 && harness.playback.snapshot().playing(); i++) {
                harness.advance(100L);
            }
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(0, harness.al.createdBufferCount());
        }
    }

    @Test
    @DisplayName("Crossfade completion releases the outgoing slot resources")
    void crossfadeReleasesOldResources() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("a", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            harness.playback.play(
                    PlaybackHarness.track("b", "tiny-loop-44100.ogg"),
                    PlaybackHarness.crossfade(200L));
            harness.playback.pump();
            harness.advance(200L);
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(0, harness.al.createdBufferCount());
        }
    }

    @Test
    @DisplayName("stopAll SESSION_END and simulated unload release all created resources")
    void stopAllAndUnloadReleaseResources() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("session", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(0, harness.al.createdBufferCount());

            harness.play("world", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(0, harness.al.createdBufferCount());
        }
    }
}
