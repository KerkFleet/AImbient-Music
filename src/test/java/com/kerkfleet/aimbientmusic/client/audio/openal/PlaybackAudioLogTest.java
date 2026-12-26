package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;

/**
 * OpenAL and loop-slot lifecycle lines stay concise.
 */
class PlaybackAudioLogTest {

    @Test
    @DisplayName("OpenAL start logs loudness gain and fade-out logs reason plus duration")
    void openAlStartAndFadeLogGainAndDuration() {
        try (LogCapture playback = LogCapture.attach(OpenAlStreamingPlayback.class);
                PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("gain-track", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, false));
            harness.playback.fadeOutAndStop(1_500L, FadeReason.TRACK_END);
            harness.playback.pump();
            String captured = playback.joined();
            assertTrue(captured.contains("INFO:Playback start track=gain-track gain="), captured);
            assertTrue(captured.contains("INFO:Playback fade-out reason=TRACK_END duration_ms=1500"),
                    captured);
        }
    }

    @Test
    @DisplayName("OpenAL crossfade start logs duration")
    void openAlCrossfadeLogsDuration() {
        try (LogCapture playback = LogCapture.attach(OpenAlStreamingPlayback.class);
                PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("a", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            harness.playback.play(
                    PlaybackHarness.track("b", "tiny-loop-44100.ogg"),
                    PlaybackHarness.crossfade(800L));
            harness.playback.pump();
            String captured = playback.joined();
            assertTrue(captured.contains(
                    "INFO:Playback crossfade track=b reason=crossfade duration_ms=800"),
                    captured);
        }
    }

    @Test
    @DisplayName("Loop wrap on PlaybackSlot logs completed wrap count")
    void playbackSlotLoopWrapLogsCompletedCount() throws Exception {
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
            assertTrue(logs.joined().contains("INFO:Playback loop wrap track=slot-wrap completed=1"),
                    logs.joined());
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
