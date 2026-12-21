package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Synthetic WAV fixtures are trimmed toward vanilla loudness without clipping.
 * Levels are RMS dBFS. The tone is deterministic: 10 sine cycles, no random source.
 */
class WavLoudnessTrimTest {

    private static final double VANILLA_LOUDNESS_DBFS = -22.0d;
    private static final double FULL_SCALE = 32768.0d;
    private static final int SAMPLE_RATE = 44_100;
    private static final int CHANNELS = 2;
    private static final int FRAMES = 4_410;
    private static final int CYCLES = 10;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Loud (-10 dBFS) and quiet (-24 dBFS) WAVs land near -22 dBFS without clipping")
    void loudAndQuietWavsMeetVanillaLoudnessWithoutClipping() throws Exception {
        Fixture loud = sine(tempDir.resolve("loud.wav"), -10.0d);
        Fixture quiet = sine(tempDir.resolve("quiet.wav"), -24.0d);

        try (PlaybackHarness harness = wavHarness()) {
            Outcome loudOutcome = play(harness, "loud", loud);
            Outcome quietOutcome = play(harness, "quiet", quiet);

            assertNearVanilla(loudOutcome);
            assertNearVanilla(quietOutcome);
            assertTrue(loudOutcome.appliedGain() < 1.0f, "loud fixture should be attenuated");
            assertTrue(quietOutcome.appliedGain() > 1.0f, "quiet fixture should be boosted");
        }
    }

    @Test
    @DisplayName("A full-scale transient is peak-clamped so playback does not clip")
    void fullScaleTransientDoesNotClip() throws Exception {
        Fixture impulse = impulse(tempDir.resolve("impulse.wav"));
        double unclamped = Math.pow(10.0d, (VANILLA_LOUDNESS_DBFS - db(impulse.rms())) / 20.0d);

        try (PlaybackHarness harness = wavHarness()) {
            Outcome outcome = play(harness, "impulse", impulse);
            assertTrue(outcome.peak() <= 1.0001d, "peak " + outcome.peak());
            assertTrue(outcome.appliedGain() < unclamped,
                    "peak clamp should lower gain below the RMS target");
        }
    }

    @Test
    @DisplayName("Non-WAV audio keeps unity loudness trim")
    void nonWavKeepsUnityGain() {
        assertEquals(1.0f, WavLoudnessTrim.gainFor(null), 0.0001f);
        assertEquals(1.0f, WavLoudnessTrim.gainFor(
                PlaybackHarness.fixturePath("tiny-loop-44100.ogg")), 0.0001f);
    }

    private static void assertNearVanilla(Outcome outcome) {
        assertEquals(VANILLA_LOUDNESS_DBFS, outcome.loudnessDb(), 0.25d, "loudness");
        assertTrue(outcome.peak() <= 1.0001d, "peak " + outcome.peak());
    }

    private static Outcome play(PlaybackHarness harness, String id, Fixture fixture) {
        harness.playback.play(
                PlaybackHarness.track(id, id + ".wav", fixture.file()),
                PlaybackHarness.start(0L, 0L, false));
        harness.playback.pump();
        float trim = harness.playback.slotTrimGain(0);
        float shared = harness.playback.sharedGain();
        assertEquals(shared * trim, harness.al.maxGain(), 0.0001f, id);
        return new Outcome(db(fixture.rms() * trim), fixture.peak() * trim, trim);
    }

    private static PlaybackHarness wavHarness() {
        return new PlaybackHarness(StreamingSettings.defaults(), FormatSelectingDecoder.factory());
    }

    private static Fixture sine(Path file, double rmsDbfs) throws IOException {
        short[] pcm = new short[FRAMES * CHANNELS];
        double amplitude = Math.pow(10.0d, rmsDbfs / 20.0d) * Math.sqrt(2.0d);
        for (int frame = 0; frame < FRAMES; frame++) {
            double unit = amplitude * Math.sin((2.0d * Math.PI * CYCLES * frame) / FRAMES);
            short sample = quantize(unit);
            pcm[frame * CHANNELS] = sample;
            pcm[frame * CHANNELS + 1] = sample;
        }
        Files.write(file, wavBytes(pcm));
        Fixture fixture = new Fixture(file, rms(pcm), peak(pcm));
        assertEquals(rmsDbfs, db(fixture.rms()), 0.15d, file.getFileName().toString());
        return fixture;
    }

    private static Fixture impulse(Path file) throws IOException {
        short[] pcm = new short[FRAMES * CHANNELS];
        short fullScale = quantize(32767.0d / FULL_SCALE);
        pcm[0] = fullScale;
        pcm[1] = fullScale;
        Files.write(file, wavBytes(pcm));
        return new Fixture(file, rms(pcm), peak(pcm));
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

    private static double rms(short[] pcm) {
        double sumSquares = 0.0d;
        for (short sample : pcm) {
            double unit = sample / FULL_SCALE;
            sumSquares += unit * unit;
        }
        return Math.sqrt(sumSquares / pcm.length);
    }

    private static double peak(short[] pcm) {
        double peak = 0.0d;
        for (short sample : pcm) {
            double absolute = Math.abs(sample / FULL_SCALE);
            if (absolute > peak) {
                peak = absolute;
            }
        }
        return peak;
    }

    private static double db(double linear) {
        return 20.0d * Math.log10(linear);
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

    private record Fixture(Path file, double rms, double peak) {
    }

    private record Outcome(double loudnessDb, double peak, float appliedGain) {
    }
}
