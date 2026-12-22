package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTier;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.ContextFingerprintV1;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirector;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteBackoff;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Transient catalog download retry and session quarantine.
 */
class TransientDownloadRetryRegressionTest {

    private static final long SEED = 31_031L;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("HTTP 503 does not quarantine; retry waits for backoff and then succeeds")
    void http503RetriesAfterBackoffAndOnDiskTrackPlaysMeanwhile() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 60);
        AtomicInteger status = new AtomicInteger(503);
        AtomicReference<byte[]> body = new AtomicReference<>(new byte[0]);
        try (MutableCacheServer server = MutableCacheServer.start(status, body)) {
            Harness harness = Harness.open(tempDir);
            try {
                writePlain(harness.tracks, "on-disk.ogg", 52_000L);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "transient-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/transient.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                LibraryTrack first = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", first.id());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());
                assertFalse(harness.freePack.isUnplayable("transient-medium"));
                assertTrue(harness.freePack.isCoolingDown("transient-medium"));
                assertEquals(RemoteBackoff.INITIAL_DELAY_MS, harness.freePack.retryDelayMs("transient-medium"));
                assertFalse(Files.exists(harness.freePack.cacheDirectory().resolve("transient-medium.ogg.part")));

                LibraryTrack duringCooldown = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", duringCooldown.id());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());

                harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(RemoteBackoff.INITIAL_DELAY_MS - 1));
                harness.library.select(mediumForest());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());

                status.set(200);
                body.set(remoteAudio);
                harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(1));
                LibraryTrack afterCooldown = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", afterCooldown.id());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertEquals(2, server.requests.get());
                LibraryTrack stored = harness.freePack.findTrack("transient-medium").orElseThrow();
                assertTrue(Files.isRegularFile(stored.file()));
                assertFalse(harness.freePack.isUnplayable("transient-medium"));
                assertFalse(harness.freePack.isCoolingDown("transient-medium"));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("HTTP 429 does not mark the catalog entry unplayable")
    void http429DoesNotQuarantine() throws Exception {
        assertTransientStatusDoesNotQuarantine(429);
    }

    @Test
    @DisplayName("Connection error does not mark the catalog entry unplayable")
    void connectionErrorDoesNotQuarantine() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        Harness harness = Harness.open(tempDir);
        try {
            writePlain(harness.tracks, "on-disk.ogg", 52_000L);
            harness.local.scanNow();
            CatalogTrackV1 remote = entry(
                    "conn-medium",
                    CatalogTier.FREE_PACK,
                    "http://127.0.0.1:1/missing.ogg",
                    remoteAudio,
                    100.0d,
                    TrackLengthBucket.MEDIUM,
                    forestFingerprint());
            harness.library.start();
            harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

            LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
            assertEquals("on-disk", selected.id());
            assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
            assertFalse(harness.freePack.isUnplayable("conn-medium"));
            assertTrue(harness.freePack.isCoolingDown("conn-medium"));
            assertTrue(harness.library.hasCatalogCandidates());
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("DNS failure does not mark the catalog entry unplayable")
    void dnsFailureDoesNotQuarantine() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        Harness harness = Harness.open(tempDir);
        try {
            writePlain(harness.tracks, "on-disk.ogg", 52_000L);
            harness.local.scanNow();
            CatalogTrackV1 remote = entry(
                    "dns-medium",
                    CatalogTier.FREE_PACK,
                    "https://catalog-download.invalid/missing.ogg",
                    remoteAudio,
                    100.0d,
                    TrackLengthBucket.MEDIUM,
                    forestFingerprint());
            harness.library.start();
            harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

            LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
            assertEquals("on-disk", selected.id());
            assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
            assertFalse(harness.freePack.isUnplayable("dns-medium"));
            assertTrue(harness.freePack.isCoolingDown("dns-medium"));
            assertTrue(harness.library.hasCatalogCandidates());
        } finally {
            harness.close();
        }
    }

    @Test
    @DisplayName("Interrupted download does not mark the catalog entry unplayable")
    void interruptedDownloadDoesNotQuarantine() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        CountDownLatch hold = new CountDownLatch(1);
        try (HangingCacheServer server = HangingCacheServer.start(hold)) {
            Harness harness = Harness.open(tempDir);
            try {
                writePlain(harness.tracks, "on-disk.ogg", 52_000L);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "interrupt-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/slow.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", selected.id());
                assertTrue(harness.library.downloadsInFlight());
                harness.transport.close();
                hold.countDown();
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertFalse(harness.freePack.isUnplayable("interrupt-medium"));
                assertTrue(harness.freePack.isCoolingDown("interrupt-medium"));
                assertFalse(Files.exists(
                        harness.freePack.cacheDirectory().resolve("interrupt-medium.ogg.part")));
            } finally {
                hold.countDown();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Production cache retries use a monotonic clock")
    void productionCachesUseMonotonicRetryClock() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/ProductionMusicRuntime.java"));
        assertTrue(source.contains("connection.freePackCacheMb()"));
        assertTrue(source.contains("connection.sessionCacheMb()"));
        assertTrue(source.contains("System::nanoTime"));
        assertFalse(source.contains(
                "connection.freePackCacheMb(),\n                clock,\n                nanoTime)"));
        assertFalse(source.contains(
                "connection.sessionCacheMb(),\n                clock,\n                nanoTime)"));
    }

    @Test
    @DisplayName("Request timeout does not mark the catalog entry unplayable")
    void timeoutDoesNotQuarantine() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        CountDownLatch hold = new CountDownLatch(1);
        try (HangingCacheServer server = HangingCacheServer.start(hold)) {
            Harness harness = Harness.open(tempDir);
            try {
                writePlain(harness.tracks, "on-disk.ogg", 52_000L);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "timeout-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/slow.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", selected.id());
                assertTrue(harness.library.awaitDownloads(20, TimeUnit.SECONDS));
                assertFalse(harness.freePack.isUnplayable("timeout-medium"));
                assertTrue(harness.freePack.isCoolingDown("timeout-medium"));
            } finally {
                hold.countDown();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("A finished download is cleared before a waiter retries")
    void finishedDownloadClearsInFlightBeforeRetry() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/retry-clear.ogg", 503, new byte[0]);
            Harness harness = Harness.open(tempDir);
            try {
                CatalogTrackV1 remote = entry(
                        "retry-clear",
                        CatalogTier.FREE_PACK,
                        server.url("/retry-clear.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.freePack.start();
                for (int attempt = 1; attempt <= 20; attempt++) {
                    if (attempt > 1) {
                        harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(
                                harness.freePack.retryDelayMs("retry-clear")));
                    }
                    Optional<LibraryTrack> stored = harness.freePack.download(remote, harness.transport)
                            .get(10, TimeUnit.SECONDS);
                    assertTrue(stored.isEmpty());
                    assertEquals(attempt, server.requests.get());
                }
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Retry delay doubles and caps at 10 minutes")
    void retryDelayDoublesAndCapsAtTenMinutes() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/always-503.ogg", 503, new byte[0]);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "backoff-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/always-503.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                harness.library.select(mediumForest());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());
                assertEquals(RemoteBackoff.INITIAL_DELAY_MS, harness.freePack.retryDelayMs("backoff-medium"));

                harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(RemoteBackoff.INITIAL_DELAY_MS));
                harness.library.select(mediumForest());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertEquals(2, server.requests.get());
                assertEquals(RemoteBackoff.INITIAL_DELAY_MS * 2, harness.freePack.retryDelayMs("backoff-medium"));

                for (int i = 0; i < 12; i++) {
                    int before = server.requests.get();
                    harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(
                            harness.freePack.retryDelayMs("backoff-medium")));
                    harness.library.select(mediumForest());
                    assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                    assertEquals(before + 1, server.requests.get());
                }
                assertEquals(
                        RemoteBackoff.DOWNLOAD_MAX_DELAY_MS,
                        harness.freePack.retryDelayMs("backoff-medium"));
                assertFalse(harness.freePack.isUnplayable("backoff-medium"));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Library Pass HTTP 503 does not quarantine the session entry")
    void libraryPassTransientFailureDoesNotQuarantine() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 33);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/pass-503.ogg", 503, new byte[0]);
            Harness harness = Harness.open(tempDir);
            try {
                writePlain(harness.tracks, "on-disk.ogg", 52_000L);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "pass-transient",
                        CatalogTier.LIBRARY_PASS,
                        server.url("/pass-503.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.LIBRARY_PASS, List.of(remote));

                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", selected.id());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertFalse(harness.session.isUnplayable("pass-transient"));
                assertTrue(harness.session.isCoolingDown("pass-transient"));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("SHA-256 mismatch still quarantines the catalog entry")
    void shaMismatchStillQuarantines() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 30);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/bad-sha.ogg", 200, audio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 remote = new CatalogTrackV1(
                        "bad-sha",
                        CatalogTier.FREE_PACK,
                        server.url("/bad-sha.ogg"),
                        "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        false,
                        forestFingerprint(),
                        "aimbient-generated");
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                assertTrue(harness.library.select(mediumForest()).isEmpty());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertTrue(harness.freePack.isUnplayable("bad-sha"));
                harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(RemoteBackoff.DOWNLOAD_MAX_DELAY_MS));
                assertTrue(harness.library.select(mediumForest()).isEmpty());
                assertEquals(1, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Invalid Ogg header quarantines the catalog entry")
    void invalidHeaderQuarantines() throws Exception {
        assertCorruptDownloadQuarantines("bad-header", "not-an-ogg".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Undecodable truncated Ogg quarantines the catalog entry")
    void undecodableFileQuarantines() throws Exception {
        byte[] truncated = new byte[] {'O', 'g', 'g', 'S', 0, 1, 2, 3};
        assertCorruptDownloadQuarantines("truncated", truncated);
    }

    @Test
    @DisplayName("HTTP 404 quarantines the catalog entry for the session")
    void http404Quarantines() throws Exception {
        assertGoneStatusQuarantines(404);
    }

    @Test
    @DisplayName("HTTP 410 quarantines the catalog entry for the session")
    void http410Quarantines() throws Exception {
        assertGoneStatusQuarantines(410);
    }

    @Test
    @DisplayName("Playback decode failure still quarantines for the session")
    void playbackDecodeFailureQuarantines() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 40);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/play.ogg", 200, audio);
            Harness harness = Harness.open(tempDir);
            try {
                writePlain(harness.tracks, "on-disk.ogg", 100_000L);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "play-fail",
                        CatalogTier.FREE_PACK,
                        server.url("/play.ogg"),
                        audio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));
                harness.library.select(mediumForest());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertTrue(harness.freePack.findTrack("play-fail").isPresent());

                harness.library.markUnplayable("play-fail");
                assertTrue(harness.freePack.isUnplayable("play-fail"));
                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", selected.id());
                harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(RemoteBackoff.DOWNLOAD_MAX_DELAY_MS));
                LibraryTrack later = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", later.id());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Director FAILED playback quarantines the catalog entry for the session")
    void directorFailedPlaybackQuarantinesCatalogEntry() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 40);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/decode-fail.ogg", 200, audio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "decode-fail",
                        CatalogTier.FREE_PACK,
                        server.url("/decode-fail.ogg"),
                        audio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));
                harness.library.select(mediumForest());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertTrue(harness.freePack.findTrack("decode-fail").isPresent());

                MutableDirectorClock clock = new MutableDirectorClock(0L);
                FakeDecodeAudio playback = new FakeDecodeAudio();
                DirectorSettings settings = DirectorSettings.defaults()
                        .withMusicFrequency(MusicFrequency.CONTINUOUS)
                        .withGenerationFrequency(0);
                MusicDirector director = new MusicDirector(
                        clock,
                        new Random(SEED),
                        harness.library,
                        playback,
                        new NoGeneration(),
                        settings);
                ContextSnapshot forest = forestSnapshot();
                director.onTick(forest);
                tickDirector(director, clock, forest, settings.warmupMillis());
                int guard = 0;
                while (director.state() != MusicDirectorState.PLAYING && guard < 20) {
                    tickDirector(director, clock, forest, 1_000L);
                    guard++;
                }
                guard = 0;
                while (director.waitingForEntryDelay() && guard < 10) {
                    tickDirector(director, clock, forest, 1_000L);
                    guard++;
                }
                assertEquals(MusicDirectorState.PLAYING, director.state());
                assertEquals("decode-fail", playback.currentTrackId);

                playback.failCurrent();
                director.onTick(forest);
                assertTrue(harness.freePack.isUnplayable("decode-fail"));
                writePlain(harness.tracks, "on-disk.ogg", 100_000L);
                harness.local.scanNow();
                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", selected.id());

                harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(RemoteBackoff.DOWNLOAD_MAX_DELAY_MS));
                LibraryTrack later = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", later.id());
                assertTrue(harness.freePack.isUnplayable("decode-fail"));
                assertFalse(harness.freePack.findTrack("decode-fail").isPresent());
            } finally {
                harness.close();
            }
        }
    }

    private void assertTransientStatusDoesNotQuarantine(int status) throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/status.ogg", status, new byte[0]);
            Harness harness = Harness.open(tempDir);
            try {
                writePlain(harness.tracks, "on-disk.ogg", 52_000L);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "status-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/status.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));
                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", selected.id());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertFalse(harness.freePack.isUnplayable("status-medium"));
                assertTrue(harness.freePack.isCoolingDown("status-medium"));
            } finally {
                harness.close();
            }
        }
    }

    private void assertGoneStatusQuarantines(int status) throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/gone.ogg", status, new byte[0]);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "gone-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/gone.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));
                assertTrue(harness.library.select(mediumForest()).isEmpty());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertTrue(harness.freePack.isUnplayable("gone-medium"));
                harness.nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(RemoteBackoff.DOWNLOAD_MAX_DELAY_MS));
                assertTrue(harness.library.select(mediumForest()).isEmpty());
                assertEquals(1, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    private void assertCorruptDownloadQuarantines(String id, byte[] payload) throws Exception {
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/corrupt.ogg", 200, payload);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        id,
                        CatalogTier.FREE_PACK,
                        server.url("/corrupt.ogg"),
                        payload,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));
                assertTrue(harness.library.select(mediumForest()).isEmpty());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertTrue(harness.freePack.isUnplayable(id));
                assertTrue(harness.freePack.findTrack(id).isEmpty());
            } finally {
                harness.close();
            }
        }
    }

    private static void tickDirector(
            MusicDirector director,
            MutableDirectorClock clock,
            ContextSnapshot snapshot,
            long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            clock.advance(step);
            director.onTick(snapshot);
            remaining -= step;
        }
    }

    private static TrackRequest mediumForest() {
        return new TrackRequest(forestContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static ContextSnapshot forestSnapshot() {
        return new ContextSnapshot(
                "session-1",
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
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
                false);
    }

    private static ContextFingerprint forestContext() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static ContextFingerprintV1 forestFingerprint() {
        return new ContextFingerprintV1(
                1,
                "overworld",
                "minecraft:forest",
                java.util.List.of("forest"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static CatalogTrackV1 entry(
            String id,
            CatalogTier tier,
            String url,
            byte[] audio,
            double durationSec,
            TrackLengthBucket bucket,
            ContextFingerprintV1 fingerprint) throws Exception {
        return new CatalogTrackV1(
                id,
                tier,
                url,
                CacheTestSupport.sha256Hex(audio),
                durationSec,
                bucket,
                false,
                fingerprint,
                "aimbient-generated");
    }

    private static void writePlain(Path tracks, String fileName, long durationMillis) throws Exception {
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve(fileName), durationMillis);
    }

    private static final class Harness implements AutoCloseable {
        final Path tracks;
        final LocalTrackLibrary local;
        final RemoteHttpTransport transport;
        final FreePackTrackCache freePack;
        final SessionTrackCache session;
        final CompositeTrackLibrary library;
        final AtomicLong nanos;

        private Harness(
                Path tracks,
                LocalTrackLibrary local,
                RemoteHttpTransport transport,
                FreePackTrackCache freePack,
                SessionTrackCache session,
                CompositeTrackLibrary library,
                AtomicLong nanos) {
            this.tracks = tracks;
            this.local = local;
            this.transport = transport;
            this.freePack = freePack;
            this.session = session;
            this.library = library;
            this.nanos = nanos;
        }

        static Harness open(Path configDir) throws Exception {
            Path root = configDir.resolve("aimbient-music");
            Path tracks = root.resolve("tracks");
            Files.createDirectories(tracks);
            Clock clock = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
            AtomicLong nanos = new AtomicLong();
            LocalTrackLibrary local = new LocalTrackLibrary(
                    tracks, 500L * 1024L * 1024L, clock, false, new Random(SEED));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache freePack = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(configDir), 250, clock, nanos::get);
            SessionTrackCache session = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(configDir), 200, clock, nanos::get);
            CompositeTrackLibrary library = new CompositeTrackLibrary(
                    local, freePack, session, transport, new Random(SEED));
            return new Harness(tracks, local, transport, freePack, session, library, nanos);
        }

        @Override
        public void close() {
            session.endSession();
            freePack.endSession();
            local.close();
            transport.close();
        }
    }

    private static final class MutableDirectorClock extends Clock {
        private long millis;

        private MutableDirectorClock(long startMillis) {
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

    private static final class FakeDecodeAudio implements AudioPlaybackPort {
        private PlaybackListener listener;
        private String currentTrackId;

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            currentTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            endCurrent(PlaybackEndReason.STOPPED);
        }

        @Override
        public void setPaused(boolean paused) {
        }

        @Override
        public void setDucked(boolean ducked) {
        }

        @Override
        public void stopAll(FadeReason reason) {
            endCurrent(PlaybackEndReason.STOPPED);
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(currentTrackId != null, false, currentTrackId, 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }

        void failCurrent() {
            endCurrent(PlaybackEndReason.FAILED);
        }

        private void endCurrent(PlaybackEndReason reason) {
            if (currentTrackId == null) {
                return;
            }
            String ended = currentTrackId;
            currentTrackId = null;
            if (listener != null) {
                listener.onPlaybackEnded(ended, reason);
            }
        }
    }

    private static final class MutableCacheServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        private final AtomicInteger status;
        private final AtomicReference<byte[]> body;
        final AtomicInteger requests = new AtomicInteger();

        private MutableCacheServer(
                HttpServer server,
                ExecutorService executor,
                AtomicInteger status,
                AtomicReference<byte[]> body) {
            this.server = server;
            this.executor = executor;
            this.status = status;
            this.body = body;
        }

        static MutableCacheServer start(AtomicInteger status, AtomicReference<byte[]> body)
                throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            MutableCacheServer fixture = new MutableCacheServer(server, executor, status, body);
            server.createContext("/transient.ogg", fixture::respond);
            server.start();
            return fixture;
        }

        String url(String path) {
            return "http://127.0.0.1:" + server.getAddress().getPort() + path;
        }

        private void respond(HttpExchange exchange) throws IOException {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            byte[] payload = body.get() == null ? new byte[0] : body.get();
            exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(status.get(), payload.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(payload);
            }
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    private static final class HangingCacheServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        private final CountDownLatch hold;

        private HangingCacheServer(HttpServer server, ExecutorService executor, CountDownLatch hold) {
            this.server = server;
            this.executor = executor;
            this.hold = hold;
        }

        static HangingCacheServer start(CountDownLatch hold) throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            server.start();
            HangingCacheServer fixture = new HangingCacheServer(server, executor, hold);
            server.createContext("/slow.ogg", fixture::respond);
            return fixture;
        }

        String url(String path) {
            return "http://127.0.0.1:" + server.getAddress().getPort() + path;
        }

        private void respond(HttpExchange exchange) throws IOException {
            exchange.getRequestBody().readAllBytes();
            try {
                if (!hold.await(30, TimeUnit.SECONDS)) {
                    exchange.sendResponseHeaders(504, -1);
                    exchange.close();
                    return;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                exchange.sendResponseHeaders(504, -1);
                exchange.close();
                return;
            }
            exchange.sendResponseHeaders(504, -1);
            exchange.close();
        }

        @Override
        public void close() {
            hold.countDown();
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
