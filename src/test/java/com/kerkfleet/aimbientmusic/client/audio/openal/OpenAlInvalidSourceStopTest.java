package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;

/**
 * Session-end stop must not issue OpenAL stop/delete for names that are not live sources.
 */
class OpenAlInvalidSourceStopTest {

    @Test
    @DisplayName("stopAll never stops or deletes source 0 when no slot is occupied")
    void stopAllDoesNotTouchZeroSource() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();

            assertEquals(List.of(), harness.al.invalidSourceStopCalls());
            assertEquals(List.of(), harness.al.invalidDeleteSourceCalls());
            assertFalse(harness.al.sourceStopCalls().contains(0));
            assertFalse(harness.al.deleteSourceCalls().contains(0));
        }
    }

    @Test
    @DisplayName("A second session-end stop does not stop or delete an already-released source")
    void secondStopAllDoesNotTouchReleasedSource() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("session", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            List<Integer> live = harness.al.liveSourceIds();
            assertEquals(1, live.size());
            int sourceId = live.get(0);

            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            assertEquals(1, harness.al.sourceStopCount(sourceId));
            assertEquals(1, harness.al.deleteSourceCount(sourceId));

            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();

            assertEquals(1, harness.al.sourceStopCount(sourceId));
            assertEquals(1, harness.al.deleteSourceCount(sourceId));
            assertEquals(List.of(), harness.al.invalidSourceStopCalls());
            assertEquals(List.of(), harness.al.invalidDeleteSourceCalls());
        }
    }

    @Test
    @DisplayName("stopAll never stops or deletes a source name that is no longer valid")
    void stopAllDoesNotTouchInvalidSource() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("world", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            List<Integer> live = harness.al.liveSourceIds();
            assertEquals(1, live.size());
            int sourceId = live.get(0);
            harness.al.invalidateSource(sourceId);
            assertFalse(harness.al.isSource(sourceId));

            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();

            assertEquals(0, harness.al.sourceStopCount(sourceId));
            assertEquals(0, harness.al.deleteSourceCount(sourceId));
            assertEquals(List.of(), harness.al.invalidSourceStopCalls());
            assertEquals(List.of(), harness.al.invalidDeleteSourceCalls());
            assertEquals(0, harness.al.createdBufferCount());
        }
    }

    @Test
    @DisplayName("A normal stop still stops and deletes the live source exactly once")
    void normalStopStopsAndDeletesOnce() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("live", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            List<Integer> live = harness.al.liveSourceIds();
            assertEquals(1, live.size());
            int sourceId = live.get(0);
            assertTrue(harness.al.isSource(sourceId));

            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();

            assertEquals(1, harness.al.sourceStopCount(sourceId));
            assertEquals(1, harness.al.deleteSourceCount(sourceId));
            assertEquals(List.of(), harness.al.invalidSourceStopCalls());
            assertEquals(List.of(), harness.al.invalidDeleteSourceCalls());
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(0, harness.al.createdBufferCount());
        }
    }

    @Test
    @DisplayName("stopAll keeps a live source handle when the OpenAL context is unavailable")
    void stopAllKeepsHandleWhenContextUnavailable() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("live", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            List<Integer> live = harness.al.liveSourceIds();
            assertEquals(1, live.size());
            int sourceId = live.get(0);

            harness.al.setAvailable(false);
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            assertEquals(1, harness.al.createdSourceCount());
            assertEquals(0, harness.al.sourceStopCount(sourceId));
            assertEquals(0, harness.al.deleteSourceCount(sourceId));

            harness.al.setAvailable(true);
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();

            assertEquals(1, harness.al.sourceStopCount(sourceId));
            assertEquals(1, harness.al.deleteSourceCount(sourceId));
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(List.of(), harness.al.invalidSourceStopCalls());
            assertEquals(List.of(), harness.al.invalidDeleteSourceCalls());
        }
    }

    @Test
    @DisplayName("stopAll keeps a live source handle when isSource throws")
    void stopAllKeepsHandleWhenIsSourceThrows() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("live", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            List<Integer> live = harness.al.liveSourceIds();
            assertEquals(1, live.size());
            int sourceId = live.get(0);

            harness.al.setThrowOnIsSource(true);
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            assertEquals(1, harness.al.createdSourceCount());
            assertEquals(0, harness.al.deleteSourceCount(sourceId));

            harness.al.setThrowOnIsSource(false);
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();

            assertEquals(1, harness.al.sourceStopCount(sourceId));
            assertEquals(1, harness.al.deleteSourceCount(sourceId));
            assertEquals(0, harness.al.createdSourceCount());
        }
    }

    @Test
    @DisplayName("A later play does not overwrite a source kept when isSource throws")
    void playDoesNotOverwriteKeptSourceWhenIsSourceThrows() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("live", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            List<Integer> live = harness.al.liveSourceIds();
            assertEquals(1, live.size());
            int sourceId = live.get(0);

            harness.al.setThrowOnIsSource(true);
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();
            assertEquals(1, harness.al.createdSourceCount());
            assertTrue(harness.al.liveSourceIds().contains(sourceId));

            harness.play("next", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            assertEquals(1, harness.al.createdSourceCount());
            assertTrue(harness.al.liveSourceIds().contains(sourceId));
            assertEquals(0, harness.al.deleteSourceCount(sourceId));

            harness.al.setThrowOnIsSource(false);
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.pump();

            assertEquals(1, harness.al.sourceStopCount(sourceId));
            assertEquals(1, harness.al.deleteSourceCount(sourceId));
            assertFalse(harness.al.liveSourceIds().contains(sourceId));
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(List.of(), harness.al.invalidSourceStopCalls());
            assertEquals(List.of(), harness.al.invalidDeleteSourceCalls());
        }
    }
}
