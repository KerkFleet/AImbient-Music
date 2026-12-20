package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;

/**
 * Spec 2 DW-4: looping wraps without a gap and FINISHED waits for setLooping(false).
 */
class LoopingStreamTest {

    @Test
    @DisplayName("Looped stream stays playing past one duration and finishes after looping is disabled")
    void loopWrapsUntilDisabled() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("loop", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            assertTrue(harness.playback.snapshot().playing());

            harness.advance(900L);
            harness.advance(900L);
            assertTrue(harness.playback.snapshot().playing());
            assertTrue(harness.listener.ended.isEmpty(), "looping must not report FINISHED");
            assertTrue(harness.al.createdBufferCount() > 0);

            harness.playback.setLooping(false);
            harness.playback.pump();
            for (int i = 0; i < 20 && harness.listener.ended.isEmpty(); i++) {
                harness.advance(200L);
            }

            assertEquals(1, harness.listener.ended.size());
            assertEquals(PlaybackEndReason.FINISHED, harness.listener.ended.get(0).reason());
            assertEquals("loop", harness.listener.ended.get(0).trackId());
        }
    }
}
