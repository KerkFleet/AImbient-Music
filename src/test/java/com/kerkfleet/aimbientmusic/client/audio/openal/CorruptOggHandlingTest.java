package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;

/**
 * Spec 2 DW-2: corrupt, empty, missing, and non-Vorbis files fail cleanly.
 */
class CorruptOggHandlingTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Missing ogg reports FAILED and releases buffers")
    void missingFileFails() {
        assertFailed("missing", tempDir.resolve("gone.ogg"));
    }

    @Test
    @DisplayName("Empty ogg reports FAILED and releases buffers")
    void emptyFileFails() {
        assertFailed("empty", PlaybackHarness.fixturePath("empty.ogg"));
    }

    @Test
    @DisplayName("Truncated ogg reports FAILED and releases buffers")
    void truncatedFileFails() {
        assertFailed("truncated", PlaybackHarness.fixturePath("truncated.ogg"));
    }

    @Test
    @DisplayName("Non-Vorbis ogg reports FAILED and releases buffers")
    void nonVorbisFileFails() {
        assertFailed("opus", PlaybackHarness.fixturePath("not-vorbis.ogg"));
    }

    @Test
    @DisplayName("Unavailable OpenAL reports FAILED for a play request")
    void unavailableOpenAlFails() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.al.setAvailable(false);
            harness.play("ok", "tiny-stereo-44100.ogg", PlaybackHarness.start(0L, 0L, false));
            assertEquals(1, harness.listener.ended.size());
            assertEquals(PlaybackEndReason.FAILED, harness.listener.ended.get(0).reason());
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(0, harness.al.createdBufferCount());
        }
    }

    private static void assertFailed(String id, Path file) {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.playback.play(
                    PlaybackHarness.track(id, "tiny-stereo-44100.ogg", file),
                    PlaybackHarness.start(0L, 0L, false));
            harness.playback.pump();
            assertFalse(harness.listener.ended.isEmpty());
            assertEquals(id, harness.listener.ended.get(0).trackId());
            assertEquals(PlaybackEndReason.FAILED, harness.listener.ended.get(0).reason());
            assertEquals(0, harness.al.createdSourceCount());
            assertEquals(0, harness.al.createdBufferCount());
            assertTrue(harness.listener.started.isEmpty());
        }
    }
}
