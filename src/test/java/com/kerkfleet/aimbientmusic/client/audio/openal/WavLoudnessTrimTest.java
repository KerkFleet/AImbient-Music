package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.library.WavLoudnessTrim;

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

    @BeforeEach
    void resetLoudnessCache() {
        WavLoudnessTrim.resetCache();
    }

    @AfterEach
    void clearLoudnessCache() {
        WavLoudnessTrim.resetCache();
    }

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
    @DisplayName("Quiet WAV boost raises uploaded PCM amplitude without clipping")
    void quietWavBoostRaisesUploadedSampleAmplitudeWithoutClipping() throws Exception {
        Fixture quiet = sine(tempDir.resolve("quiet-boost.wav"), -24.0d);

        try (PlaybackHarness harness = wavHarness()) {
            harness.playback.play(
                    PlaybackHarness.track("quiet-boost", "quiet-boost.wav", quiet.file()),
                    PlaybackHarness.start(0L, 0L, false));
            awaitLoudness(quiet.file());
            harness.playback.pump();

            float trim = harness.playback.slotTrimGain(0);
            short[] uploaded = harness.al.uploadedPcm();
            assertTrue(trim > 1.0f, "quiet fixture should request a boost, trim=" + trim);
            assertTrue(uploaded.length > 0, "playback should upload decoded PCM");

            double uploadedRms = rms(uploaded);
            double uploadedPeak = peak(uploaded);
            assertTrue(uploadedRms > quiet.rms() * 1.1d,
                    "uploaded RMS " + uploadedRms + " should exceed source RMS " + quiet.rms());
            assertEquals(VANILLA_LOUDNESS_DBFS, db(uploadedRms), 0.25d, "uploaded loudness");
            assertTrue(uploadedPeak <= 1.0001d, "uploaded peak " + uploadedPeak);
            assertEquals(quiet.rms() * trim, uploadedRms, quiet.rms() * 0.05d, "boosted RMS");
            assertTrue(harness.al.maxGain() <= 1.0001f,
                    "OpenAL AL_GAIN cannot carry a boost above 1.0, gain=" + harness.al.maxGain());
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
            short[] uploaded = harness.al.uploadedPcm();
            assertTrue(peak(uploaded) <= 1.0001d, "uploaded peak " + peak(uploaded));
        }
    }

    @Test
    @DisplayName("PCM boost clamps samples that would exceed 16-bit full scale")
    void pcmBoostClampsSamplesThatWouldExceedFullScale() {
        short[] pcm = {20_000, -20_000, 32_767, -32_768, 1_000};
        WavLoudnessTrim.applyBoost(pcm, 2.0f);
        assertEquals(Short.MAX_VALUE, pcm[0]);
        assertEquals(Short.MIN_VALUE, pcm[1]);
        assertEquals(Short.MAX_VALUE, pcm[2]);
        assertEquals(Short.MIN_VALUE, pcm[3]);
        assertEquals(2_000, pcm[4]);

        short[] attenuated = {1_000, -1_000};
        WavLoudnessTrim.applyBoost(attenuated, 0.5f);
        assertEquals(1_000, attenuated[0], "attenuation stays on OpenAL gain");
        assertEquals(-1_000, attenuated[1], "attenuation stays on OpenAL gain");
    }

    @Test
    @DisplayName("Loud WAV attenuation still uses OpenAL gain and leaves PCM unchanged")
    void loudWavAttenuationStillUsesOpenAlGain() throws Exception {
        Fixture loud = sine(tempDir.resolve("loud-attenuate.wav"), -10.0d);

        try (PlaybackHarness harness = wavHarness()) {
            harness.playback.play(
                    PlaybackHarness.track("loud-attenuate", "loud-attenuate.wav", loud.file()),
                    PlaybackHarness.start(0L, 0L, false));
            awaitLoudness(loud.file());
            harness.playback.pump();

            float trim = harness.playback.slotTrimGain(0);
            short[] uploaded = harness.al.uploadedPcm();
            assertTrue(trim < 1.0f, "loud fixture should be attenuated, trim=" + trim);
            assertEquals(trim, harness.al.maxGain(), 0.0001f);
            assertEquals(loud.rms(), rms(uploaded), loud.rms() * 0.02d, "PCM stays unboosted");
            assertEquals(loud.peak(), peak(uploaded), 0.001d, "PCM peak stays original");
        }
    }

    @Test
    @DisplayName("Pause ducking still lowers OpenAL gain after a quiet WAV PCM boost")
    void pauseDuckingStillLowersGainAfterQuietBoost() throws Exception {
        Fixture quiet = sine(tempDir.resolve("quiet-duck.wav"), -24.0d);

        try (PlaybackHarness harness = wavHarness()) {
            harness.playback.play(
                    PlaybackHarness.track("quiet-duck", "quiet-duck.wav", quiet.file()),
                    PlaybackHarness.start(0L, 0L, true));
            awaitLoudness(quiet.file());
            harness.playback.pump();
            assertTrue(harness.playback.slotTrimGain(0) > 1.0f);
            assertEquals(1.0f, harness.al.maxGain(), 0.0001f);
            assertTrue(rms(harness.al.uploadedPcm()) > quiet.rms() * 1.1d);

            harness.playback.setDucked(true);
            harness.playback.pump();
            harness.advance(500L);
            assertEquals(StreamingSettings.defaults().duckLevel(), harness.playback.sharedGain(), 0.0001f);
            assertEquals(StreamingSettings.defaults().duckLevel(), harness.al.maxGain(), 0.0001f);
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
        harness.al.clearUploadedPcm();
        harness.playback.play(
                PlaybackHarness.track(id, id + ".wav", fixture.file()),
                PlaybackHarness.start(0L, 0L, false));
        awaitLoudness(fixture.file());
        harness.playback.pump();
        float trim = harness.playback.slotTrimGain(0);
        float shared = harness.playback.sharedGain();
        float expectedAlGain = shared * WavLoudnessTrim.openAlGain(trim);
        assertEquals(expectedAlGain, harness.al.maxGain(), 0.0001f, id);
        short[] uploaded = harness.al.uploadedPcm();
        assertTrue(uploaded.length > 0, id + " uploaded PCM");
        double outputGain = harness.al.maxGain();
        return new Outcome(db(rms(uploaded) * outputGain), peak(uploaded) * outputGain, trim);
    }

    private static PlaybackHarness wavHarness() {
        return new PlaybackHarness(StreamingSettings.defaults(), FormatSelectingDecoder.factory());
    }

    private static void awaitLoudness(Path file) {
        assertTrue(WavLoudnessTrim.awaitPrepare(file, 5_000L), "off-path loudness measure finishes");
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
