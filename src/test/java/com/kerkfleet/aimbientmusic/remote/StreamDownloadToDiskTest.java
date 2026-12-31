package com.kerkfleet.aimbientmusic.remote;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.CacheTestSupport;
import com.kerkfleet.aimbientmusic.library.FreePackTrackCache;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityGenerationPort;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityHttpFixture;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityUris;

/**
 * Streamed generation and catalog downloads: temp file, bounded heap copy,
 * size cap, invalid-file rejection, leftover cleanup, and WAV output.
 */
class StreamDownloadToDiskTest {

    private static final String KEY = "stability-test-key-value";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Large catalog body is written to a temp file and moved into place")
    void largeCatalogBodyWritesTempThenMovesIntoPlace() throws Exception {
        byte[] body = patternedBytes(2 * 1024 * 1024);
        byte[] first = slice(body, 0, 64 * 1024);
        byte[] rest = slice(body, first.length, body.length);
        CountDownLatch firstFlushed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.partialThenHold("/track.ogg", first, rest, firstFlushed, release);
            RemoteHttpTransport transport = transport();
            try {
                Path destination = tempDir.resolve("track.ogg");
                Path part = tempDir.resolve("track.ogg.part");
                var future = transport.download(
                        RemoteRequest.audio(URI.create(server.url("/track.ogg")), null),
                        destination);
                assertTrue(firstFlushed.await(5, TimeUnit.SECONDS));
                assertTrue(awaitFile(part), "streamed bytes must land in the .part file");
                assertFalse(Files.exists(destination));
                release.countDown();
                RemoteDownload download = future.orTimeout(10, TimeUnit.SECONDS).join();
                assertEquals(destination, download.file());
                assertArrayEquals(body, Files.readAllBytes(destination));
                assertFalse(Files.exists(part));
                assertEquals(body.length, download.bytes());
            } finally {
                release.countDown();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Peak extra in-memory copy stays at the stream buffer size")
    void peakExtraInMemoryCopyIsBounded() throws Exception {
        byte[] body = patternedBytes(2 * 1024 * 1024);
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.bytes("/large.ogg", 200, body);
            RemoteHttpTransport transport = transport();
            try {
                RemoteHttpTransport.resetStreamMemoryProbe();
                Path destination = tempDir.resolve("large.ogg");
                transport.download(
                        RemoteRequest.audio(URI.create(server.url("/large.ogg")), null),
                        destination)
                        .orTimeout(10, TimeUnit.SECONDS)
                        .join();
                assertArrayEquals(body, Files.readAllBytes(destination));
                long peak = RemoteHttpTransport.peakStreamHeldBytes();
                assertTrue(peak > 0L, "stream probe must observe the copy buffer");
                assertTrue(peak <= RemoteStreamIo.BUFFER_BYTES,
                        "peak extra copy " + peak + " exceeded " + RemoteStreamIo.BUFFER_BYTES);
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Streamed download still rejects a body over the size cap")
    void streamedDownloadHonorsSizeCap() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.bytes("/huge.ogg", 200, new byte[2048]);
            RemoteHttpTransport transport = transport();
            try {
                Path destination = tempDir.resolve("huge.ogg");
                CompletionException error = assertThrows(CompletionException.class, () -> transport.download(
                        RemoteRequest.get(URI.create(server.url("/huge.ogg")), 1024),
                        destination)
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join());
                assertTrue(error.getCause().getMessage().contains("size cap"));
                assertFalse(Files.exists(destination));
                assertFalse(Files.exists(tempDir.resolve("huge.ogg.part")));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Invalid catalog audio is rejected and leaves no leftover temp file")
    void invalidCatalogFileIsRejectedWithoutLeftoverTemp() throws Exception {
        byte[] audio = "not-an-ogg".getBytes(StandardCharsets.UTF_8);
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.bytes("/bad.ogg", 200, audio);
            CatalogTrackV1 entry = freePackEntry(server.url("/bad.ogg"), CacheTestSupport.sha256Hex(audio));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            Path cacheDir = FreePackTrackCache.cacheDirectory(tempDir);
            FreePackTrackCache cache = new FreePackTrackCache(cacheDir, 250, Clock.systemUTC());
            cache.start();
            try {
                assertTrue(cache.download(entry, transport).orTimeout(10, TimeUnit.SECONDS).join().isEmpty());
                assertTrue(cache.isUnplayable(entry.trackId()));
                assertFalse(Files.exists(cacheDir.resolve(entry.trackId() + ".ogg")));
                assertFalse(Files.exists(cacheDir.resolve(entry.trackId() + ".ogg.part")));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Partial download leaves no leftover temp file")
    void partialDownloadLeavesNoLeftoverTempFile() throws Exception {
        byte[] first = patternedBytes(32 * 1024);
        byte[] rest = patternedBytes(32 * 1024);
        CountDownLatch firstFlushed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (LocalHttpFixture server = LocalHttpFixture.start()) {
            server.partialThenHold("/partial.ogg", first, rest, firstFlushed, release);
            RemoteHttpTransport transport = transport();
            try {
                Path destination = tempDir.resolve("partial.ogg");
                Path part = tempDir.resolve("partial.ogg.part");
                var future = transport.download(
                        RemoteRequest.audio(URI.create(server.url("/partial.ogg")), null),
                        destination);
                assertTrue(firstFlushed.await(5, TimeUnit.SECONDS));
                assertTrue(awaitFile(part));
                future.cancel(true);
                try {
                    future.orTimeout(5, TimeUnit.SECONDS).join();
                } catch (CancellationException | CompletionException ignored) {
                    assertTrue(future.isDone());
                }
                release.countDown();
                assertFalse(Files.exists(destination));
                assertTrue(awaitGone(part), "cancelled download must delete the temp file");
            } finally {
                release.countDown();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Generated WAV streams to a temp file, moves into place, and leaves no leftover")
    void generatedWavStreamsToTempThenMovesIntoPlace() throws Exception {
        byte[] wav = SyntheticWav.bytes(400L);
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, wav);
            Path tracks = tempDir.resolve("tracks");
            Files.createDirectories(tracks);
            LocalTrackLibrary library = new LocalTrackLibrary(tracks);
            library.scanNow();
            RemoteHttpTransport transport = new RemoteHttpTransport();
            StabilityGenerationPort port = new StabilityGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    KEY,
                    tracks,
                    library,
                    null,
                    StabilityUris.MODEL_STABLE_AUDIO_3);
            try {
                RemoteHttpTransport.resetStreamMemoryProbe();
                port.requestAsync(request(), "stream-save");
                assertTrue(port.await("stream-save", 15, TimeUnit.SECONDS));
                Path saved = onlyWav(tracks);
                assertArrayEquals(wav, Files.readAllBytes(saved));
                Path savedName = saved.getFileName();
                assertTrue(savedName != null);
                Path sidecar = saved.resolveSibling(savedName.toString().replace(".wav", ".json"));
                assertTrue(Files.readString(sidecar).contains("\"loudnessGain\""));
                assertEquals(1, library.indexedTracks().size());
                assertNoTempFiles(tracks);
                long peak = RemoteHttpTransport.peakStreamHeldBytes();
                assertTrue(peak > 0L);
                assertTrue(peak <= RemoteStreamIo.BUFFER_BYTES);
                String body = server.lastRequestBody();
                assertTrue(body.contains("name=\"output_format\""));
                assertTrue(body.contains("wav"));
                assertFalse(body.contains("mp3"));
            } finally {
                port.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Invalid generated WAV is rejected and leaves no leftover temp file")
    void invalidGeneratedWavLeavesNoLeftoverTemp() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, "not-a-wav".getBytes(StandardCharsets.UTF_8));
            Path tracks = tempDir.resolve("tracks-bad");
            Files.createDirectories(tracks);
            LocalTrackLibrary library = new LocalTrackLibrary(tracks);
            library.scanNow();
            RemoteHttpTransport transport = new RemoteHttpTransport();
            StabilityGenerationPort port = new StabilityGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    KEY,
                    tracks,
                    library,
                    null,
                    StabilityUris.MODEL_STABLE_AUDIO_3);
            try {
                port.requestAsync(request(), "bad-wav");
                assertTrue(port.await("bad-wav", 15, TimeUnit.SECONDS));
                assertTrue(library.indexedTracks().isEmpty());
                try (Stream<Path> files = Files.list(tracks)) {
                    assertTrue(files.noneMatch(StreamDownloadToDiskTest::isWav));
                }
                assertNoTempFiles(tracks);
            } finally {
                port.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Synchronous generation still streams WAV and requests wav output")
    void syncGenerationStreamsWavAndKeepsWavOutput() throws Exception {
        byte[] wav = SyntheticWav.bytes(400L);
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.stableAudio25(wav);
            Path tracks = tempDir.resolve("tracks-25");
            Files.createDirectories(tracks);
            LocalTrackLibrary library = new LocalTrackLibrary(tracks);
            library.scanNow();
            RemoteHttpTransport transport = new RemoteHttpTransport();
            StabilityGenerationPort port = new StabilityGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    KEY,
                    tracks,
                    library,
                    null,
                    StabilityUris.MODEL_STABLE_AUDIO_2_5);
            try {
                port.requestAsync(request(), "sync-save");
                assertTrue(port.await("sync-save", 15, TimeUnit.SECONDS));
                Path saved = onlyWav(tracks);
                assertArrayEquals(wav, Files.readAllBytes(saved));
                assertNoTempFiles(tracks);
                String body = server.lastRequestBody();
                assertTrue(body.contains("name=\"output_format\""));
                assertTrue(body.contains("wav"));
                assertFalse(body.contains("mp3"));
            } finally {
                port.close();
                transport.close();
            }
        }
    }

    private static CatalogTrackV1 freePackEntry(String url, String sha) throws Exception {
        CatalogV1 catalog = CacheTestSupport.parseFixture(
                "contracts/v1/examples/catalog.free-pack.valid.json");
        return CacheTestSupport.rewrite(catalog.tracks().get(0), url, sha);
    }

    private static TrackRequest request() {
        ContextFingerprint context = new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:cherry_grove",
                Set.of("minecraft:is_overworld", "aimbientmusic:forest"),
                false,
                "dusk",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.SHORT, PlaybackPriority.AMBIENT, false);
    }

    private static RemoteHttpTransport transport() {
        return new RemoteHttpTransport(
                new RemoteExecutor(),
                Duration.ofSeconds(2),
                Duration.ofSeconds(5),
                Duration.ofSeconds(5));
    }

    private static byte[] patternedBytes(int size) {
        byte[] body = new byte[size];
        for (int i = 0; i < size; i++) {
            body[i] = (byte) (i * 31);
        }
        return body;
    }

    private static byte[] slice(byte[] body, int from, int to) {
        byte[] out = new byte[to - from];
        System.arraycopy(body, from, out, 0, out.length);
        return out;
    }

    private static boolean awaitFile(Path path) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (Files.isRegularFile(path)) {
                return true;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));
        }
        return Files.isRegularFile(path);
    }

    private static boolean awaitGone(Path path) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (!Files.exists(path)) {
                return true;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));
        }
        return !Files.exists(path);
    }

    private static Path onlyWav(Path tracks) throws Exception {
        try (Stream<Path> files = Files.list(tracks)) {
            List<Path> wavs = files.filter(StreamDownloadToDiskTest::isWav).toList();
            assertEquals(1, wavs.size());
            return wavs.get(0);
        }
    }

    private static boolean isWav(Path path) {
        Path fileName = path.getFileName();
        return fileName != null && fileName.toString().endsWith(".wav");
    }

    private static boolean isTempFile(Path path) {
        Path fileName = path.getFileName();
        if (fileName == null) {
            return false;
        }
        String name = fileName.toString();
        return name.endsWith(".part") || name.endsWith(".gunzip") || name.startsWith(".incoming-");
    }

    private static void assertNoTempFiles(Path tracks) throws Exception {
        try (Stream<Path> files = Files.list(tracks)) {
            assertTrue(files.noneMatch(StreamDownloadToDiskTest::isTempFile));
        }
    }
}
