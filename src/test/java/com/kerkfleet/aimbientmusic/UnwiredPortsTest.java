package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Production placeholder ports used until Spec 2 wiring lands.
 */
class UnwiredPortsTest {

    @Test
    @DisplayName("UnwiredTrackLibrary select always misses and never throws")
    void unwiredLibraryAlwaysMisses() {
        UnwiredTrackLibrary library = new UnwiredTrackLibrary();
        TrackRequest request = new TrackRequest(
                new ContextFingerprint(
                        "overworld",
                        "minecraft:plains",
                        Set.of("minecraft:is_overworld"),
                        false,
                        "day",
                        "clear",
                        "exploring",
                        false,
                        false,
                        null),
                TrackLengthBucket.MEDIUM,
                PlaybackPriority.AMBIENT,
                false);

        assertTrue(library.select(request).isEmpty());
        library.recordPlayed("track-1");
        library.markUnplayable("track-1");
        assertTrue(library.select(request).isEmpty());
    }

    @Test
    @DisplayName("UnwiredAudioPlayback play starts immediately and snapshot stays not playing")
    void unwiredAudioStartsImmediatelyAndReportsNotPlaying() {
        UnwiredAudioPlayback audio = new UnwiredAudioPlayback();
        RecordingListener listener = new RecordingListener();
        audio.setListener(listener);

        LibraryTrack track = new LibraryTrack(
                "track-1",
                Path.of("fake", "track-1.ogg"),
                105_000L,
                TrackLengthBucket.MEDIUM,
                null,
                false,
                true);
        audio.play(track, new PlaybackOptions(TransitionMode.START, 2_000L, 0L, false));

        assertEquals(List.of("track-1"), listener.started);
        PlaybackSnapshot snapshot = audio.snapshot();
        assertFalse(snapshot.playing());
        assertNull(snapshot.trackId());
        assertEquals(0L, snapshot.positionMillis());

        audio.setPaused(true);
        assertTrue(audio.snapshot().paused());
        assertFalse(audio.snapshot().playing());
        audio.stopAll(FadeReason.SESSION_END);
        assertFalse(audio.snapshot().paused());
        assertFalse(audio.snapshot().playing());
    }

    private static final class RecordingListener implements PlaybackListener {
        final List<String> started = new ArrayList<>();

        @Override
        public void onPlaybackStarted(String trackId) {
            started.add(trackId);
        }

        @Override
        public void onPlaybackEnded(String trackId, PlaybackEndReason reason) {
            // Unwired playback never reports an end from play().
        }
    }
}
