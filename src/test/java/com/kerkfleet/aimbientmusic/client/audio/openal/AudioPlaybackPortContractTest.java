package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;

/**
 * Spec 2 DW-13: OpenAL playback implements {@link AudioPlaybackPort} and does not decode on the caller.
 */
class AudioPlaybackPortContractTest {

    @Test
    @DisplayName("OpenAlStreamingPlayback implements AudioPlaybackPort exactly")
    void implementsPort() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            assertInstanceOf(AudioPlaybackPort.class, harness.playback);
            harness.playback.setLooping(true);
            harness.playback.setPaused(false);
            harness.playback.setDucked(false);
            harness.playback.fadeOutAndStop(0L, FadeReason.HARD_STOP);
            harness.playback.stopAll(FadeReason.SESSION_END);
            harness.playback.setListener(harness.listener);
            PlaybackSnapshot snapshot = harness.playback.snapshot();
            assertFalse(snapshot.playing());
        }
    }

    @Test
    @DisplayName("Client audio factory settings stay on the OpenAL port without decoding on the caller")
    void clientFactoryBuildsOpenAlPort() {
        assertTrue(AudioPlaybackPort.class.isAssignableFrom(OpenAlStreamingPlayback.class));
        StreamingSettings settings = ClientAudioPlaybackFactory.settingsFrom(null);
        assertEquals(StreamingSettings.defaults().duckLevel(), settings.duckLevel());
        assertEquals(StreamingSettings.defaults().duckDurationMillis(), settings.duckDurationMillis());
    }

    @Test
    @DisplayName("play returns before decode runs on the streaming pump")
    void playIsNonBlockingAndDecodeStaysOffCaller() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<String> decodeThread = new AtomicReference<>();
        FakeClock clock = new FakeClock(0L);
        FakeOpenAlBinding al = new FakeOpenAlBinding(clock);
        VorbisDecoderFactory blockingFactory = () -> new BlockingDecoder(entered, release, decodeThread);
        OpenAlStreamingPlayback playback = new OpenAlStreamingPlayback(
                al,
                blockingFactory,
                new MutableVolumeSource(1.0f, 1.0f),
                clock,
                StreamingSettings.defaults(),
                false);
        playback.startThread();
        try {
            long start = System.nanoTime();
            playback.play(PlaybackHarness.track("slow", "tiny-stereo-44100.ogg"),
                    PlaybackHarness.start(0L, 0L, false));
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            assertTrue(elapsedMs < 200L, "play must return without waiting for decode");
            assertTrue(entered.await(2L, TimeUnit.SECONDS));
            assertEquals("aimbient-openal-stream", decodeThread.get());
            release.countDown();
        } finally {
            release.countDown();
            playback.close();
        }
    }

    private static final class BlockingDecoder implements VorbisDecoder {
        private final CountDownLatch entered;
        private final CountDownLatch release;
        private final AtomicReference<String> decodeThread;
        private final VorbisStreamDecoder delegate = new VorbisStreamDecoder();

        private BlockingDecoder(CountDownLatch entered, CountDownLatch release, AtomicReference<String> thread) {
            this.entered = entered;
            this.release = release;
            this.decodeThread = thread;
        }

        @Override
        public VorbisDecoder open(java.nio.file.Path file) throws java.io.IOException {
            decodeThread.set(Thread.currentThread().getName());
            entered.countDown();
            try {
                if (!release.await(2L, TimeUnit.SECONDS)) {
                    throw new java.io.IOException("decode wait timed out");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new java.io.IOException(ex);
            }
            return delegate.open(file);
        }

        @Override
        public int channels() {
            return delegate.channels();
        }

        @Override
        public int sampleRate() {
            return delegate.sampleRate();
        }

        @Override
        public int totalFrames() {
            return delegate.totalFrames();
        }

        @Override
        public long durationMillis() {
            return delegate.durationMillis();
        }

        @Override
        public short[] decodeFrames(int maxFrames) throws java.io.IOException {
            return delegate.decodeFrames(maxFrames);
        }

        @Override
        public void seekStart() throws java.io.IOException {
            delegate.seekStart();
        }

        @Override
        public int framesDecoded() {
            return delegate.framesDecoded();
        }

        @Override
        public void close() {
            delegate.close();
        }
    }
}
