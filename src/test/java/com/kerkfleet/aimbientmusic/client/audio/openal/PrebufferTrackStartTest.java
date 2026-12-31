package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.library.WavLoudnessTrim;

/**
 * First streaming buffers fill on the audio thread before a track becomes
 * audible. Start does not wait on a full-file loudness decode.
 * Timing uses the harness fake clock. No random draws.
 */
class PrebufferTrackStartTest {

    private static final double FULL_SCALE = 32768.0d;
    private static final int SAMPLE_RATE = 44_100;
    private static final int CHANNELS = 2;
    private static final int FRAMES = SAMPLE_RATE * 2;
    private static final int CYCLES = 40;
    private static final long START_BOUND_MILLIS = 50L;
    private static final int WARMUP_PLAYS = 8;

    @TempDir
    Path tempDir;

    @BeforeEach
    void resetLoudnessCache() {
        WavLoudnessTrim.resetCache();
    }

    @AfterEach
    void clearLoudnessCache() {
        WavLoudnessTrim.resetCache();
    }

    @Test
    @DisplayName("First streaming buffers are queued before the source becomes audible")
    void firstBuffersFillBeforeTheTrackBecomesAudible() throws Exception {
        Path file = writePremeasuredSine(tempDir.resolve("prebuffer.wav"));
        try (PlaybackHarness harness = wavHarness()) {
            harness.playback.play(
                    PlaybackHarness.track("prebuffer", "prebuffer.wav", file),
                    PlaybackHarness.start(0L, 400L, false));
            harness.playback.pump();

            assertTrue(harness.listener.started.isEmpty());
            assertFalse(harness.al.anySourcePlaying());
            assertTrue(harness.al.queuedBufferCount() > 0, "buffers must fill during the entry delay");

            harness.advance(400L);
            assertEquals("prebuffer", harness.listener.started.get(0));
            assertTrue(harness.al.anySourcePlaying());
            assertTrue(harness.al.queuedAtLastPlay() > 0, "source play must see queued buffers");
        }
    }

    @Test
    @DisplayName("Play request to audio-thread start stays under 50 ms on a pre-measured track")
    void playRequestToAudioThreadStartStaysUnderFiftyMillis() throws Exception {
        Path file = writePremeasuredSine(tempDir.resolve("timed.wav"));
        String machine = machineDescription();

        try (PlaybackHarness harness = wavHarness()) {
            warmUp(harness, file);
            long decodeBefore = WavLoudnessTrim.fullFileDecodeCount();

            long startedAt = System.nanoTime();
            harness.playback.play(
                    PlaybackHarness.track("timed", "timed.wav", file),
                    PlaybackHarness.start(0L, 0L, false));
            harness.playback.pump();
            long elapsedNanos = System.nanoTime() - startedAt;
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(elapsedNanos);
            long elapsedMicros = TimeUnit.NANOSECONDS.toMicros(elapsedNanos);

            System.out.println(
                    "Audio start harness machine: " + machine
                            + "; elapsedMs=" + elapsedMs
                            + "; elapsedMicros=" + elapsedMicros);
            assertEquals("timed", harness.listener.started.get(0), machine);
            assertTrue(harness.al.anySourcePlaying(), machine);
            assertTrue(harness.al.queuedAtLastPlay() > 0, machine);
            assertEquals(decodeBefore, WavLoudnessTrim.fullFileDecodeCount(),
                    "pre-measured start must not full-file decode");
            assertTrue(
                    elapsedMs < START_BOUND_MILLIS,
                    "machine=" + machine + " elapsedMs=" + elapsedMs);
        }
    }

    @Test
    @DisplayName("Start path of an unmeasured track does not wait on a full-file loudness decode")
    void startPathDoesNotWaitOnFullFileLoudnessDecode() throws Exception {
        Path file = writeSine(tempDir.resolve("unmeasured.wav"), -18.0d);
        WavLoudnessTrim.resetCache();
        assertEquals(1.0f, WavLoudnessTrim.gainForPlayback(file), 0.0001f);

        try (PlaybackHarness harness = wavHarness()) {
            long startedAt = System.nanoTime();
            harness.playback.play(
                    PlaybackHarness.track("unmeasured", "unmeasured.wav", file),
                    PlaybackHarness.start(0L, 0L, false));
            harness.playback.pump();
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);

            assertEquals("unmeasured", harness.listener.started.get(0));
            assertTrue(harness.al.anySourcePlaying());
            assertTrue(harness.al.queuedAtLastPlay() > 0);
            assertTrue(
                    elapsedMs < START_BOUND_MILLIS,
                    "start path waited on loudness; elapsedMs=" + elapsedMs);
        }
    }

    private static void warmUp(PlaybackHarness harness, Path file) {
        for (int i = 0; i < WARMUP_PLAYS; i++) {
            harness.playback.play(
                    PlaybackHarness.track("warm-" + i, "timed.wav", file),
                    PlaybackHarness.start(0L, 0L, false));
            harness.playback.pump();
            harness.playback.stopAll(FadeReason.HARD_STOP);
            harness.playback.pump();
        }
        harness.listener.started.clear();
    }

    private static PlaybackHarness wavHarness() {
        return new PlaybackHarness(StreamingSettings.defaults(), FormatSelectingDecoder.factory());
    }

    private static Path writePremeasuredSine(Path file) throws IOException {
        writeSine(file, -18.0d);
        WavLoudnessTrim.prepareNow(file);
        WavLoudnessTrim.resetCache();
        WavLoudnessTrim.prepareNow(file);
        return file;
    }

    private static String machineDescription() {
        return System.getProperty("os.name")
                + " "
                + System.getProperty("os.version")
                + " "
                + System.getProperty("os.arch")
                + " processors="
                + Runtime.getRuntime().availableProcessors()
                + " java="
                + System.getProperty("java.version");
    }

    private static Path writeSine(Path file, double rmsDbfs) throws IOException {
        Files.write(file, sineBytes(rmsDbfs));
        return file;
    }

    private static byte[] sineBytes(double rmsDbfs) {
        short[] pcm = new short[FRAMES * CHANNELS];
        double amplitude = Math.pow(10.0d, rmsDbfs / 20.0d) * Math.sqrt(2.0d);
        for (int frame = 0; frame < FRAMES; frame++) {
            double unit = amplitude * Math.sin((2.0d * Math.PI * CYCLES * frame) / FRAMES);
            pcm[frame * CHANNELS] = quantize(unit);
            pcm[frame * CHANNELS + 1] = quantize(unit);
        }
        return wavBytes(pcm);
    }

    private static short quantize(double unit) {
        long quantized = Math.round(unit * FULL_SCALE);
        if (quantized > 32767L) {
            quantized = 32767L;
        }
        if (quantized < -32768L) {
            quantized = -32768L;
        }
        return (short) quantized;
    }

    private static byte[] wavBytes(short[] interleaved) {
        int dataSize = interleaved.length * 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataSize);
        writeAscii(out, "RIFF");
        writeIntLE(out, 36 + dataSize);
        writeAscii(out, "WAVE");
        writeAscii(out, "fmt ");
        writeIntLE(out, 16);
        writeShortLE(out, 1);
        writeShortLE(out, CHANNELS);
        writeIntLE(out, SAMPLE_RATE);
        int frameSize = CHANNELS * 2;
        writeIntLE(out, SAMPLE_RATE * frameSize);
        writeShortLE(out, frameSize);
        writeShortLE(out, 16);
        writeAscii(out, "data");
        writeIntLE(out, dataSize);
        for (short sample : interleaved) {
            writeShortLE(out, sample);
        }
        return out.toByteArray();
    }

    private static void writeAscii(ByteArrayOutputStream out, String text) {
        for (int i = 0; i < text.length(); i++) {
            out.write(text.charAt(i));
        }
    }

    private static void writeShortLE(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void writeIntLE(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }
}
