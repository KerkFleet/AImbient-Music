package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirector;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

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
    @DisplayName("Ambient director start reaches audio after one drawn delay")
    void ambientDirectorStartReachesAudioAfterOneDrawnDelay() {
        try (DirectorPlaybackHarness harness = DirectorPlaybackHarness.withPositiveAmbientDelay()) {
            long delay = harness.director.entryDelayDurationMillis();
            assertTrue(harness.director.waitingForEntryDelay());
            assertTrue(harness.playbackHarness.listener.started.isEmpty());
            assertTrue(harness.recording.lastOptions == null);

            if (delay > 1L) {
                harness.hold(delay - 1L, false);
                assertTrue(harness.director.waitingForEntryDelay());
                assertTrue(harness.playbackHarness.listener.started.isEmpty());
                harness.hold(1L, false);
            } else {
                harness.hold(delay, false);
            }

            PlaybackOptions started = harness.recording.lastOptions;
            assertTrue(started != null);
            assertEquals(0L, started.entryDelayMillis());
            assertTrue(started.fadeInMillis() >= 2_000L && started.fadeInMillis() <= 6_000L);
            assertFalse(started.loop());
            assertEquals(harness.track.id(), harness.playbackHarness.listener.started.get(0));
            assertTrue(harness.playbackHarness.al.anySourcePlaying());
        }
    }

    @Test
    @DisplayName("Pause during ambient director delay keeps audio silent until unpaused wait ends")
    void pauseDuringAmbientDirectorDelayKeepsAudioSilent() {
        try (DirectorPlaybackHarness harness = DirectorPlaybackHarness.withPositiveAmbientDelay()) {
            long delay = harness.director.entryDelayDurationMillis();
            long elapsed = harness.director.entryDelayElapsedMillis();

            harness.hold(5_000L, true);
            assertEquals(elapsed, harness.director.entryDelayElapsedMillis());
            assertTrue(harness.director.waitingForEntryDelay());
            assertTrue(harness.playbackHarness.listener.started.isEmpty());

            harness.hold(delay, false);
            PlaybackOptions started = harness.recording.lastOptions;
            assertTrue(started != null);
            assertEquals(0L, started.entryDelayMillis());
            assertEquals(harness.track.id(), harness.playbackHarness.listener.started.get(0));
            assertTrue(harness.playbackHarness.al.anySourcePlaying());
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

    /**
     * Director plus OpenAL playback on fake clocks, so ambient entry timing can
     * be checked without a Minecraft client.
     */
    private static final class DirectorPlaybackHarness implements AutoCloseable {
        final PlaybackHarness playbackHarness;
        final MutableDirectorClock directorClock;
        final RecordingPlayback recording;
        final MusicDirector director;
        final LibraryTrack track;
        ContextSnapshot current = plains(false);

        private DirectorPlaybackHarness(long seed) {
            this.playbackHarness = new PlaybackHarness();
            this.directorClock = new MutableDirectorClock(0L);
            this.recording = new RecordingPlayback(playbackHarness.playback);
            this.track = PlaybackHarness.track("ambient-delay", "tiny-loop-44100.ogg");
            this.director = new MusicDirector(
                    directorClock,
                    new Random(seed),
                    new FixedLibrary(track),
                    recording,
                    new NoGeneration(),
                    DirectorSettings.defaults());
            recording.setListener(new PlaybackListener() {
                @Override
                public void onPlaybackStarted(String trackId) {
                    playbackHarness.listener.onPlaybackStarted(trackId);
                    director.onPlaybackStarted(trackId);
                }

                @Override
                public void onPlaybackEnded(String trackId, PlaybackEndReason reason) {
                    playbackHarness.listener.onPlaybackEnded(trackId, reason);
                    director.onPlaybackEnded(trackId, reason);
                }
            });
            director.onTick(current);
            playbackHarness.playback.pump();
            hold(DirectorSettings.defaults().warmupMillis(), false);
        }

        static DirectorPlaybackHarness withPositiveAmbientDelay() {
            for (long seed = 1L; seed <= 50L; seed++) {
                DirectorPlaybackHarness harness = new DirectorPlaybackHarness(seed);
                if (harness.director.entryDelayDurationMillis() > 0L
                        && harness.director.waitingForEntryDelay()) {
                    return harness;
                }
                harness.close();
            }
            throw new AssertionError("expected a seed that draws a positive entry delay");
        }

        void hold(long durationMillis, boolean paused) {
            current = plains(paused);
            long remaining = durationMillis;
            while (remaining > 0L) {
                long step = Math.min(1_000L, remaining);
                directorClock.advance(step);
                playbackHarness.clock.advance(step);
                director.onTick(current);
                playbackHarness.playback.pump();
                remaining -= step;
            }
        }

        @Override
        public void close() {
            playbackHarness.close();
        }

        private static ContextSnapshot plains(boolean paused) {
            return new ContextSnapshot(
                    "session-1",
                    "overworld",
                    "minecraft:plains",
                    Set.of("minecraft:is_overworld"),
                    64,
                    15,
                    true,
                    false,
                    "day",
                    "clear",
                    "exploring",
                    false,
                    false,
                    20.0f,
                    -1L,
                    -1L,
                    0,
                    Double.POSITIVE_INFINITY,
                    false,
                    false,
                    List.of(),
                    true,
                    paused);
        }
    }

    private static final class RecordingPlayback implements AudioPlaybackPort {
        private final AudioPlaybackPort delegate;
        PlaybackOptions lastOptions;

        RecordingPlayback(AudioPlaybackPort delegate) {
            this.delegate = delegate;
        }

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            lastOptions = options;
            delegate.play(track, options);
        }

        @Override
        public void setLooping(boolean loop) {
            delegate.setLooping(loop);
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            delegate.fadeOutAndStop(fadeMillis, reason);
        }

        @Override
        public void setPaused(boolean paused) {
            delegate.setPaused(paused);
        }

        @Override
        public void setDucked(boolean ducked) {
            delegate.setDucked(ducked);
        }

        @Override
        public void stopAll(FadeReason reason) {
            delegate.stopAll(reason);
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return delegate.snapshot();
        }

        @Override
        public void setListener(PlaybackListener listener) {
            delegate.setListener(listener);
        }
    }

    private static final class FixedLibrary implements TrackLibraryPort {
        private final LibraryTrack track;

        FixedLibrary(LibraryTrack track) {
            this.track = track;
        }

        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            return Optional.of(track);
        }

        @Override
        public void recordPlayed(String trackId) {
            // Session play counts are unused in this timing test.
        }

        @Override
        public void markUnplayable(String trackId) {
            // Failures are unused in this timing test.
        }
    }

    private static final class MutableDirectorClock extends Clock {
        private long millis;

        MutableDirectorClock(long startMillis) {
            this.millis = startMillis;
        }

        void advance(long deltaMillis) {
            millis += deltaMillis;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }
    }
}
