package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirector;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.core.trigger.PlaybackLifecycleLog;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * OpenAL keeps the loudness-gain start line. Fade, crossfade, and wrap stay
 * on the director so each event logs once.
 */
class PlaybackAudioLogTest {

    @Test
    @DisplayName("OpenAL start logs loudness gain and does not repeat fade-out")
    void openAlStartLogsGainWithoutRepeatingFade() {
        try (LogCapture playback = LogCapture.attach(OpenAlStreamingPlayback.class);
                PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("gain-track", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, false));
            harness.playback.fadeOutAndStop(1_500L, FadeReason.TRACK_END);
            harness.playback.pump();
            String captured = playback.joined();
            assertTrue(captured.contains("INFO:Playback start track=gain-track gain="), captured);
            assertFalse(captured.contains("Playback fade-out"), captured);
        }
    }

    @Test
    @DisplayName("OpenAL crossfade does not emit a second crossfade line")
    void openAlCrossfadeDoesNotLogCrossfade() {
        try (LogCapture playback = LogCapture.attach(OpenAlStreamingPlayback.class);
                PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("a", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            harness.playback.play(
                    PlaybackHarness.track("b", "tiny-loop-44100.ogg"),
                    PlaybackHarness.crossfade(800L));
            harness.playback.pump();
            assertFalse(playback.joined().contains("Playback crossfade"), playback.joined());
        }
    }

    @Test
    @DisplayName("PlaybackSlot wrap does not emit a second loop-wrap line")
    void playbackSlotLoopWrapDoesNotLog() throws Exception {
        int sampleRate = 8_000;
        short[] pcm = new short[sampleRate * 8];
        Arrays.fill(pcm, (short) 4_000);
        try (LogCapture logs = LogCapture.attach(PlaybackSlot.class)) {
            FakeClock clock = new FakeClock(1_000L);
            FakeOpenAlBinding al = new FakeOpenAlBinding(clock);
            PlaybackSlot slot = new PlaybackSlot(al, 4, 250);
            slot.prepare("slot-wrap", new ToneDecoder(pcm, sampleRate), true, 1.0f);
            slot.startSource();
            for (int i = 0; i < 160 && slot.completedLoops() < 1; i++) {
                clock.advance(250L);
                slot.pump();
            }
            slot.release();
            assertFalse(logs.joined().contains("Playback loop wrap"), logs.joined());
        }
    }

    @Test
    @DisplayName("Director plus OpenAL logs each fade, crossfade, and wrap once")
    void directorAndOpenAlLogFadeCrossfadeAndWrapOnce() {
        try (LogCapture director = LogCapture.attach(PlaybackLifecycleLog.class);
                LogCapture playback = LogCapture.attach(OpenAlStreamingPlayback.class);
                LogCapture slot = LogCapture.attach(PlaybackSlot.class);
                WiredHarness harness = new WiredHarness()) {
            harness.startAmbient();
            harness.enterCombat();
            harness.pumpUntilWrap();
            harness.finishCombatPlayback();

            List<String> lines = combined(director, playback, slot);
            String captured = String.join("\n", lines);

            assertEquals(1, count(lines, "Playback fade-out"), captured);
            assertEquals(1, count(lines, "Playback crossfade"), captured);
            assertTrue(count(lines, "Playback loop wrap") >= 1, captured);
            assertEquals(
                    count(director.messages(), "Playback loop wrap"),
                    count(lines, "Playback loop wrap"),
                    captured);
            assertEquals(
                    count(director.messages(), "Playback loop wrap"),
                    uniqueWrapEvents(director.messages()),
                    captured);
            assertEquals(0, count(playback.messages(), "Playback fade-out"), captured);
            assertEquals(0, count(playback.messages(), "Playback crossfade"), captured);
            assertEquals(0, count(slot.messages(), "Playback loop wrap"), captured);
            assertTrue(
                    captured.contains("INFO:Playback start track=ambient-log lane=AMBIENT source=saved"),
                    captured);
            assertTrue(
                    captured.contains("INFO:Playback start track=combat-log lane=COMBAT source=saved"),
                    captured);
            assertTrue(captured.contains("INFO:Playback start track=ambient-log gain="), captured);
            assertTrue(captured.contains("INFO:Playback start track=combat-log gain="), captured);
            assertEquals(
                    count(director.messages(), "Playback start track="),
                    count(lines, " source="),
                    captured);
            assertEquals(
                    count(playback.messages(), " gain="),
                    count(lines, " gain="),
                    captured);
        }
    }

    private static List<String> combined(LogCapture director, LogCapture playback, LogCapture slot) {
        List<String> lines = new ArrayList<>();
        lines.addAll(director.messages());
        lines.addAll(playback.messages());
        lines.addAll(slot.messages());
        return lines;
    }

    private static long count(List<String> lines, String needle) {
        return lines.stream().filter(line -> line.contains(needle)).count();
    }

    private static long uniqueWrapEvents(List<String> lines) {
        return lines.stream().filter(line -> line.contains("Playback loop wrap")).distinct().count();
    }

    private static final class WiredHarness implements AutoCloseable {
        final PlaybackHarness playbackHarness = new PlaybackHarness();
        final MutableDirectorClock clock = new MutableDirectorClock(0L);
        final MusicDirector director;
        ContextSnapshot current = plains();

        WiredHarness() {
            this.director = new MusicDirector(
                    clock,
                    new Random(21L),
                    new LaneLibrary(),
                    playbackHarness.playback,
                    new NoGeneration(),
                    DirectorSettings.defaults()
                            .withMusicFrequency(MusicFrequency.CONTINUOUS)
                            .withGenerationFrequency(0)
                            .withCombatLoopCap(10));
            playbackHarness.playback.setListener(new PlaybackListener() {
                @Override
                public void onPlaybackStarted(String trackId) {
                    director.onPlaybackStarted(trackId);
                }

                @Override
                public void onPlaybackEnded(String trackId, PlaybackEndReason reason) {
                    director.onPlaybackEnded(trackId, reason);
                }
            });
        }

        void startAmbient() {
            tick(current);
            hold(current, DirectorSettings.defaults().warmupMillis());
            if (director.waitingForEntryDelay()) {
                hold(current, director.entryDelayDurationMillis());
            }
            assertEquals(MusicDirectorState.PLAYING, director.state());
        }

        void enterCombat() {
            current = combat(clock.millis());
            tick(current);
            if (director.waitingForEntryDelay()) {
                hold(current, director.entryDelayDurationMillis());
            }
            assertEquals(MusicDirectorState.PLAYING, director.state());
        }

        void pumpUntilWrap() {
            for (int i = 0; i < 80 && playbackHarness.playback.snapshot().completedLoops() < 1; i++) {
                hold(combat(clock.millis()), 250L);
            }
            tick(combat(clock.millis()));
            assertTrue(playbackHarness.playback.snapshot().completedLoops() >= 1);
        }

        void finishCombatPlayback() {
            hold(combat(clock.millis()), 12_000L);
        }

        void hold(ContextSnapshot snapshot, long durationMillis) {
            current = snapshot;
            long remaining = durationMillis;
            while (remaining > 0L) {
                long step = Math.min(250L, remaining);
                clock.advance(step);
                playbackHarness.clock.advance(step);
                ContextSnapshot next = snapshot.nearbyHostileCount() > 0
                        ? combat(clock.millis())
                        : snapshot;
                tick(next);
                remaining -= step;
            }
        }

        void tick(ContextSnapshot snapshot) {
            current = snapshot;
            director.onTick(snapshot);
            playbackHarness.playback.pump();
        }

        @Override
        public void close() {
            playbackHarness.close();
        }

        static ContextSnapshot plains() {
            return snapshot(-1L, 0, Double.POSITIVE_INFINITY);
        }

        static ContextSnapshot combat(long damageAt) {
            return snapshot(damageAt, 1, 8.0d);
        }

        static ContextSnapshot snapshot(long damageAt, int hostiles, double distance) {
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
                    20.0f,
                    damageAt,
                    -1L,
                    hostiles,
                    distance,
                    false,
                    false,
                    List.of(),
                    true,
                    false,
                    "SURFACE",
                    "",
                    0.8f,
                    "",
                    false,
                    false,
                    false,
                    0,
                    hostiles);
        }
    }

    private static final class MutableDirectorClock extends java.time.Clock {
        private long millis;

        MutableDirectorClock(long millis) {
            this.millis = millis;
        }

        void advance(long delta) {
            millis += delta;
        }

        @Override
        public java.time.ZoneId getZone() {
            return java.time.ZoneOffset.UTC;
        }

        @Override
        public java.time.Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public java.time.Instant instant() {
            return java.time.Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }
    }

    private static final class LaneLibrary implements TrackLibraryPort {
        private final LibraryTrack ambient = PlaybackHarness.track("ambient-log", "tiny-loop-44100.ogg");
        private final LibraryTrack combat = PlaybackHarness.track("combat-log", "tiny-loop-44100.ogg");

        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            if (request.priority() == PlaybackPriority.COMBAT
                    || request.priority() == PlaybackPriority.BOSS) {
                return Optional.of(combat);
            }
            return Optional.of(ambient);
        }

        @Override
        public void recordPlayed(String trackId) {
        }

        @Override
        public void markUnplayable(String trackId) {
        }
    }

    private static final class ToneDecoder implements VorbisDecoder {
        private final short[] pcm;
        private final int sampleRate;
        private int frame;

        private ToneDecoder(short[] pcm, int sampleRate) {
            this.pcm = pcm;
            this.sampleRate = sampleRate;
        }

        @Override
        public VorbisDecoder open(java.nio.file.Path file) {
            frame = 0;
            return this;
        }

        @Override
        public int channels() {
            return 1;
        }

        @Override
        public int sampleRate() {
            return sampleRate;
        }

        @Override
        public int totalFrames() {
            return pcm.length;
        }

        @Override
        public long durationMillis() {
            return (totalFrames() * 1000L) / sampleRate;
        }

        @Override
        public short[] decodeFrames(int maxFrames) {
            int remaining = totalFrames() - frame;
            int frames = Math.min(Math.max(0, maxFrames), remaining);
            if (frames <= 0) {
                return new short[0];
            }
            short[] out = new short[frames];
            System.arraycopy(pcm, frame, out, 0, frames);
            frame += frames;
            return out;
        }

        @Override
        public void seekStart() {
            frame = 0;
        }

        @Override
        public int framesDecoded() {
            return frame;
        }

        @Override
        public void close() {
            frame = 0;
        }
    }
}
