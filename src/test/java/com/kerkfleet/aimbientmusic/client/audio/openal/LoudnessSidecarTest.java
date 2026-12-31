package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Objects;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.library.WavLoudnessTrim;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityTrackStore;

/**
 * Generated WAV saves store loudness gain in the sidecar. Playback reads that
 * gain. Older or malformed sidecars measure once off the start path.
 */
class LoudnessSidecarTest {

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
    @DisplayName("Saving a generated fixture WAV writes loudness gain to the sidecar")
    void savingGeneratedFixtureWavWritesLoudnessGainToSidecar() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        byte[] wav = sineBytes(-10.0d);
        StabilityTrackStore store = new StabilityTrackStore(tracks);

        Path saved = Objects.requireNonNull(store.persist(wav, fingerprint()));
        Path sidecar = saved.resolveSibling(strip(saved) + ".json");
        String sidecarJson = Files.readString(sidecar, StandardCharsets.UTF_8);
        assertTrue(sidecarJson.contains("\"loudnessGain\""), sidecarJson);
        Float stored = WavLoudnessTrim.sidecarGain(saved);
        assertNotNull(stored);
        assertTrue(stored.floatValue() < 1.0f, "loud fixture should store attenuation, gain=" + stored);
        assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(), "save measures once");
    }

    @Test
    @DisplayName("Playback of a generated track with stored gain leaves the decode counter unchanged")
    void playbackOfStoredGainLeavesDecodeCounterUnchanged() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        StabilityTrackStore store = new StabilityTrackStore(tracks);
        Path saved = Objects.requireNonNull(store.persist(sineBytes(-24.0d), fingerprint()));
        Float stored = WavLoudnessTrim.sidecarGain(saved);
        assertNotNull(stored);

        WavLoudnessTrim.resetCache();
        long before = WavLoudnessTrim.fullFileDecodeCount();

        try (PlaybackHarness harness = wavHarness()) {
            harness.playback.play(
                    PlaybackHarness.track("saved", "saved.wav", saved),
                    PlaybackHarness.start(0L, 0L, false));
            harness.playback.pump();

            assertEquals(before, WavLoudnessTrim.fullFileDecodeCount(),
                    "playback of stored gain must not full-file decode");
            assertEquals(stored.floatValue(), harness.playback.slotTrimGain(0), 0.0001f);
            assertTrue(harness.playback.slotTrimGain(0) > 1.0f, "quiet fixture should boost");
        }
    }

    @Test
    @DisplayName("An older track without stored gain still plays at the correct gain")
    void olderTrackWithoutStoredGainStillPlaysAtCorrectGain() throws Exception {
        Path file = writeSine(tempDir.resolve("older.wav"), -24.0d);
        float expected = WavLoudnessTrim.gainFor(file);
        WavLoudnessTrim.resetCache();
        assertEquals(1.0f, WavLoudnessTrim.gainForPlayback(file), 0.0001f);
        assertEquals(0L, WavLoudnessTrim.fullFileDecodeCount(),
                "start-path gain read must not full-file decode");

        try (PlaybackHarness harness = wavHarness()) {
            harness.playback.play(
                    PlaybackHarness.track("older", "older.wav", file),
                    PlaybackHarness.start(0L, 0L, false));
            assertTrue(WavLoudnessTrim.awaitPrepare(file, 5_000L), "off-path measure finishes");
            harness.playback.pump();

            assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(), "older track measures once off path");
            assertEquals(expected, harness.playback.slotTrimGain(0), 0.0001f);
            assertTrue(expected > 1.0f, "quiet older fixture should boost, gain=" + expected);
        }
    }

    @Test
    @DisplayName("Malformed sidecar measures once off the start path")
    void malformedSidecarMeasuresOnceOffTheStartPath() throws Exception {
        Path file = writeSine(tempDir.resolve("malformed.wav"), -10.0d);
        Files.writeString(tempDir.resolve("malformed.json"), """
                {
                  "biomeId": "minecraft:forest",
                  "loudnessGain": "nope"
                }
                """, StandardCharsets.UTF_8);
        float expected = WavLoudnessTrim.gainFor(file);
        WavLoudnessTrim.resetCache();
        assertEquals(1.0f, WavLoudnessTrim.gainForPlayback(file), 0.0001f);
        assertEquals(0L, WavLoudnessTrim.fullFileDecodeCount(),
                "malformed sidecar start-path read must not full-file decode");

        try (PlaybackHarness harness = wavHarness()) {
            harness.playback.play(
                    PlaybackHarness.track("malformed", "malformed.wav", file),
                    PlaybackHarness.start(0L, 0L, false));
            assertTrue(WavLoudnessTrim.awaitPrepare(file, 5_000L), "off-path measure finishes");
            harness.playback.pump();

            assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(), "malformed sidecar measures once");
            assertEquals(expected, harness.playback.slotTrimGain(0), 0.0001f);
            Float rewritten = WavLoudnessTrim.sidecarGain(file);
            assertNotNull(rewritten, "writable sidecar should receive the measured gain");
            assertEquals(expected, rewritten.floatValue(), 0.0001f);
        }
    }

    @Test
    @DisplayName("Read-only tracks folder skips the loudness write and playback still works")
    void readOnlyTracksFolderSkipsWriteAndPlaybackStillWorks() throws Exception {
        Path tracks = tempDir.resolve("tracks");
        Files.createDirectories(tracks);
        Path file = writeSine(tracks.resolve("readonly.wav"), -10.0d);
        Path sidecar = tracks.resolve("readonly.json");
        Files.writeString(sidecar, """
                {
                  "biomeId": "minecraft:forest"
                }
                """, StandardCharsets.UTF_8);
        float expected = WavLoudnessTrim.gainFor(file);
        WavLoudnessTrim.resetCache();

        Set<PosixFilePermission> originalDir = makeReadOnly(tracks);
        Set<PosixFilePermission> originalSidecar = Files.getPosixFilePermissions(sidecar);
        Files.setPosixFilePermissions(sidecar, PosixFilePermissions.fromString("r--r--r--"));
        try {
            float prepared = WavLoudnessTrim.prepareNow(file);
            assertEquals(expected, prepared, 0.0001f);
            String sidecarJson = Files.readString(sidecar, StandardCharsets.UTF_8);
            assertFalse(sidecarJson.contains("loudnessGain"), sidecarJson);

            try (PlaybackHarness harness = wavHarness()) {
                harness.playback.play(
                        PlaybackHarness.track("readonly", "readonly.wav", file),
                        PlaybackHarness.start(0L, 0L, false));
                harness.playback.pump();
                assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(),
                        "read-only prepare measures once and playback reuses the cache");
                assertEquals(expected, harness.playback.slotTrimGain(0), 0.0001f);
            }
        } finally {
            Files.setPosixFilePermissions(sidecar, originalSidecar);
            restorePermissions(tracks, originalDir);
        }
    }

    @Test
    @DisplayName("Library scan measures an older WAV off the playback start path")
    void libraryScanMeasuresOlderWavOffTheStartPath() throws Exception {
        Path tracks = tempDir.resolve("scan-tracks");
        Files.createDirectories(tracks);
        Path file = writeSine(tracks.resolve("scan-older.wav"), -24.0d);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks, 500);
        try {
            library.scanNow();
            assertEquals(1L, WavLoudnessTrim.fullFileDecodeCount(), "scan measures the older WAV once");

            WavLoudnessTrim.resetCache();
            library.scanNow();
            long afterRescan = WavLoudnessTrim.fullFileDecodeCount();
            assertTrue(afterRescan <= 1L, "sidecar or cache should keep a rescan from decoding twice more");

            try (PlaybackHarness harness = wavHarness()) {
                harness.playback.play(
                        PlaybackHarness.track("scan-older", "scan-older.wav", file),
                        PlaybackHarness.start(0L, 0L, false));
                harness.playback.pump();
                assertEquals(afterRescan, WavLoudnessTrim.fullFileDecodeCount(),
                        "playback after scan must not full-file decode");
                assertTrue(harness.playback.slotTrimGain(0) > 1.0f);
            }
        } finally {
            library.close();
        }
    }

    private static PlaybackHarness wavHarness() {
        return new PlaybackHarness(StreamingSettings.defaults(), FormatSelectingDecoder.factory());
    }

    private static ContextFingerprint fingerprint() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:cherry_grove",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static String strip(Path file) {
        Path name = file.getFileName();
        String text = name == null ? "" : name.toString();
        int dot = text.lastIndexOf('.');
        return dot <= 0 ? text : text.substring(0, dot);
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

    private static Set<PosixFilePermission> makeReadOnly(Path directory) throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            throw new AssertionError("POSIX permissions are required for the read-only tracks test");
        }
        Set<PosixFilePermission> original = Files.getPosixFilePermissions(directory);
        Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-xr-xr-x"));
        return original;
    }

    private static void restorePermissions(Path directory, Set<PosixFilePermission> original)
            throws Exception {
        if (original != null && Files.exists(directory)) {
            Files.setPosixFilePermissions(directory, original);
        }
    }
}
