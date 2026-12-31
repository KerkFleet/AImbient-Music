package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.library.WavLoudnessTrim;

/**
 * Loudness gain is measured once per WAV identity and reused on replay.
 * Size or last-modified changes force a new full-file scan.
 */
class WavLoudnessTrimCacheTest {

    private static final double FULL_SCALE = 32768.0d;
    private static final int SAMPLE_RATE = 44_100;
    private static final int CHANNELS = 2;
    private static final int FRAMES = 4_410;
    private static final int CYCLES = 10;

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
    @DisplayName("First open decodes the WAV once and stores the measured gain")
    void firstOpenDecodesOnceAndStoresGain() throws Exception {
        Path file = writeSine(tempDir.resolve("first-open.wav"), -10.0d, FRAMES);

        float first = WavLoudnessTrim.gainFor(file);

        assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(), "first measure must scan once");
        assertTrue(first < 1.0f, "loud fixture should be attenuated, gain=" + first);

        float stored = WavLoudnessTrim.gainFor(file);
        assertEquals(first, stored, 0.0001f, "stored gain");
        assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(), "stored gain must not rescan");
    }

    @Test
    @DisplayName("Second open of the same identity performs zero full-file decodes")
    void secondOpenOfSameIdentityPerformsZeroFullFileDecodes() throws Exception {
        Path file = writeSine(tempDir.resolve("replay.wav"), -24.0d, FRAMES);

        try (PlaybackHarness harness = wavHarness()) {
            harness.playback.play(
                    PlaybackHarness.track("replay", "replay.wav", file),
                    PlaybackHarness.start(0L, 0L, false));
            assertTrue(WavLoudnessTrim.awaitPrepare(file, 5_000L), "off-path measure finishes");
            harness.playback.pump();
            float firstTrim = harness.playback.slotTrimGain(0);
            assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(), "first open measures once off the start path");
            assertTrue(firstTrim > 1.0f, "quiet fixture should be boosted, trim=" + firstTrim);

            harness.playback.stopAll(FadeReason.HARD_STOP);
            harness.playback.pump();

            harness.playback.play(
                    PlaybackHarness.track("replay", "replay.wav", file),
                    PlaybackHarness.start(0L, 0L, false));
            harness.playback.pump();

            assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(),
                    "replay of the same identity must not full-file decode");
            assertEquals(firstTrim, harness.playback.slotTrimGain(0), 0.0001f, "replay reuses stored gain");
        }
    }

    @Test
    @DisplayName("Size or last-modified change invalidates the cached gain and recomputes")
    void sizeOrMtimeChangeRecomputes() throws Exception {
        Path file = writeSine(tempDir.resolve("invalidate.wav"), -10.0d, FRAMES);
        float original = WavLoudnessTrim.gainFor(file);
        assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount());

        writeSine(file, -24.0d, FRAMES * 2);
        float afterSizeChange = WavLoudnessTrim.gainFor(file);
        assertEquals(2L, WavLoudnessTrim.fullFileDecodeCount(), "size change must recompute");
        assertTrue(afterSizeChange > 1.0f, "rewritten quiet WAV should boost, gain=" + afterSizeChange);
        assertTrue(Math.abs(afterSizeChange - original) > 0.01f, "gain must change after overwrite");

        FileTime later = FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2_000L);
        Files.setLastModifiedTime(file, later);
        float afterMtimeChange = WavLoudnessTrim.gainFor(file);
        assertEquals(3L, WavLoudnessTrim.fullFileDecodeCount(), "mtime change must recompute");
        assertEquals(afterSizeChange, afterMtimeChange, 0.0001f, "same bytes keep the same gain");
    }

    private static PlaybackHarness wavHarness() {
        return new PlaybackHarness(StreamingSettings.defaults(), FormatSelectingDecoder.factory());
    }

    private static Path writeSine(Path file, double rmsDbfs, int frames) throws IOException {
        short[] pcm = new short[frames * CHANNELS];
        double amplitude = Math.pow(10.0d, rmsDbfs / 20.0d) * Math.sqrt(2.0d);
        for (int frame = 0; frame < frames; frame++) {
            double unit = amplitude * Math.sin((2.0d * Math.PI * CYCLES * frame) / frames);
            pcm[frame * CHANNELS] = quantize(unit);
            pcm[frame * CHANNELS + 1] = quantize(unit);
        }
        Files.write(file, wavBytes(pcm));
        return file;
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
