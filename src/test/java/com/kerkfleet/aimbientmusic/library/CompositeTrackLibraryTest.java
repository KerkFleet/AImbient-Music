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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTier;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.ContextFingerprintV1;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Spec DW-7: combined local, cached, and catalog selection with on-demand download.
 */
class CompositeTrackLibraryTest {

    private static final long SEED = 24_024L;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Selector scores local, cached, and remote catalog candidates together")
    void selectorScoresLocalCachedAndRemoteTogether() throws Exception {
        byte[] cachedAudio = SyntheticOgg.bytes(100_000L, 80);
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 90);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/cached.ogg", 200, cachedAudio);
            server.bytes("/remote.ogg", 200, remoteAudio);
            Harness harness = Harness.open(tempDir);
            try {
                writeTagged(harness.tracks, "local-forest.ogg", 100_000L, "minecraft:forest", "forest");
                harness.local.scanNow();
                harness.library.start();
                CatalogTrackV1 cached = entry(
                        "cached-forest",
                        CatalogTier.FREE_PACK,
                        server.url("/cached.ogg"),
                        cachedAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                CacheTestSupport.join(harness.freePack.download(cached, harness.transport));
                CatalogTrackV1 remote = entry(
                        "remote-forest",
                        CatalogTier.FREE_PACK,
                        server.url("/remote.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(cached, remote));

                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertTrue(Files.isRegularFile(selected.file()));
                assertFalse(CompositeTrackLibrary.isPlaceholder(selected.file()));
                assertTrue(
                        selected.id().equals("local-forest")
                                || selected.id().equals("cached-forest"));
                assertEquals(
                        com.kerkfleet.aimbientmusic.library.select.TrackSelector.DEFAULT_TOP_K,
                        harness.library.selector().topK());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Only the chosen remote ogg is downloaded")
    void onlyChosenRemoteOggIsDownloaded() throws Exception {
        byte[] chosenAudio = SyntheticOgg.bytes(100_000L, 70);
        byte[] otherAudio = SyntheticOgg.bytes(52_000L, 70);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/chosen.ogg", 200, chosenAudio);
            server.bytes("/other.ogg", 200, otherAudio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 chosen = entry(
                        "chosen-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/chosen.ogg"),
                        chosenAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                CatalogTrackV1 other = entry(
                        "other-short",
                        CatalogTier.FREE_PACK,
                        server.url("/other.ogg"),
                        otherAudio,
                        52.0d,
                        TrackLengthBucket.SHORT,
                        combatFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(chosen, other));

                Optional<LibraryTrack> selected = harness.library.select(mediumForest());
                assertTrue(selected.isEmpty());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());
                assertTrue(harness.freePack.findTrack("chosen-medium").isPresent());
                assertTrue(harness.freePack.findTrack("other-short").isEmpty());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("select never blocks while a download is pending")
    void selectNeverBlocksOnDownload() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 60);
        CountDownLatch hold = new CountDownLatch(1);
        try (DelayedHttpFixture server = DelayedHttpFixture.start(hold)) {
            server.bytes("/slow.ogg", remoteAudio);
            Harness harness = Harness.open(tempDir);
            try {
                writePlain(harness.tracks, "local-short.ogg", 52_000L);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "slow-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/slow.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                long started = System.nanoTime();
                Optional<LibraryTrack> selected = harness.library.select(mediumForest());
                long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                assertTrue(elapsedMs < 1_000L, "select blocked for " + elapsedMs + " ms");
                LibraryTrack fallback = selected.orElseThrow();
                assertEquals("local-short", fallback.id());
                assertTrue(Files.isRegularFile(fallback.file()));
                assertTrue(harness.library.downloadsInFlight());
                hold.countDown();
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                assertEquals(1, server.requests.get());
            } finally {
                hold.countDown();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Best on-disk candidate plays while a download is pending")
    void bestOnDiskCandidatePlaysWhileDownloadPending() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 60);
        CountDownLatch hold = new CountDownLatch(1);
        try (DelayedHttpFixture server = DelayedHttpFixture.start(hold)) {
            server.bytes("/pending.ogg", remoteAudio);
            Harness harness = Harness.open(tempDir);
            try {
                writePlain(harness.tracks, "on-disk.ogg", 52_000L);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "pending-medium",
                        CatalogTier.FREE_PACK,
                        server.url("/pending.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("on-disk", selected.id());
                assertTrue(Files.isRegularFile(selected.file()));
                hold.countDown();
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
            } finally {
                hold.countDown();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Empty result when only a remote track is chosen")
    void emptyWhenOnlyRemoteTrackIsChosen() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 60);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/only-remote.ogg", 200, remoteAudio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "only-remote",
                        CatalogTier.FREE_PACK,
                        server.url("/only-remote.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                Optional<LibraryTrack> selected = harness.library.select(mediumForest());
                assertTrue(selected.isEmpty());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                LibraryTrack later = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("only-remote", later.id());
                assertTrue(Files.isRegularFile(later.file()));
                assertEquals(1, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Placeholder catalog files are never returned as playable matches")
    void missingPlaceholderIsNeverReturned() throws Exception {
        byte[] remoteAudio = SyntheticOgg.bytes(100_000L, 40);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/placeholder.ogg", 200, remoteAudio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "placeholder-track",
                        CatalogTier.FREE_PACK,
                        server.url("/placeholder.ogg"),
                        remoteAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                Optional<LibraryTrack> selected = harness.library.select(mediumForest());
                assertTrue(selected.isEmpty()
                        || (Files.isRegularFile(selected.get().file())
                        && !CompositeTrackLibrary.isPlaceholder(selected.get().file())));
                if (selected.isPresent()) {
                    assertFalse(CompositeTrackLibrary.isPlaceholder(selected.get().file()));
                }
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Stale download is not treated as the current match inside select")
    void staleDownloadIsNotCurrentMatch() throws Exception {
        byte[] forestAudio = SyntheticOgg.bytes(100_000L, 50);
        CountDownLatch hold = new CountDownLatch(1);
        try (DelayedHttpFixture server = DelayedHttpFixture.start(hold)) {
            server.bytes("/forest-remote.ogg", forestAudio);
            Harness harness = Harness.open(tempDir);
            try {
                writeTagged(harness.tracks, "desert-local.ogg", 52_000L, "minecraft:desert", "desert");
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "forest-remote",
                        CatalogTier.FREE_PACK,
                        server.url("/forest-remote.ogg"),
                        forestAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                LibraryTrack first = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("desert-local", first.id());
                assertTrue(Files.isRegularFile(first.file()));
                LibraryTrack second = harness.library.select(shortDesert()).orElseThrow();
                assertEquals("desert-local", second.id());
                hold.countDown();
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                LibraryTrack after = harness.library.select(shortDesert()).orElseThrow();
                assertEquals("desert-local", after.id());
                assertTrue(Files.isRegularFile(after.file()));
                assertFalse("forest-remote".equals(after.id()));
            } finally {
                hold.countDown();
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("tracks/ copy is preferred when sha256 matches a later free-pack download")
    void tracksCopyPreferredWhenSha256Matches() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 64);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/same-bytes.ogg", 200, audio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                Files.write(harness.tracks.resolve("unzipped-pack.ogg"), audio);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "free-same-bytes",
                        CatalogTier.FREE_PACK,
                        server.url("/same-bytes.ogg"),
                        audio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                assertEquals(sha, remote.sha256());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("unzipped-pack", selected.id());
                assertTrue(selected.file().startsWith(harness.tracks));
                assertEquals(0, server.requests.get());

                CacheTestSupport.join(harness.freePack.download(remote, harness.transport));
                LibraryTrack afterDownload = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("unzipped-pack", afterDownload.id());
                assertTrue(afterDownload.file().startsWith(harness.tracks));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Zip sidecar install is preferred when a later catalog row has the same sha256")
    void zipSidecarInstallPreferredWhenSha256Matches() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 64);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/same-sidecar.ogg", 200, audio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                Files.write(harness.tracks.resolve("pack-forest.ogg"), audio);
                Files.writeString(harness.tracks.resolve("pack-forest.json"), """
                        {
                          "dimension": "overworld",
                          "biomeId": "minecraft:forest",
                          "biomeTags": ["forest"],
                          "underground": false,
                          "timeOfDay": "day",
                          "weather": "clear",
                          "activity": "exploring",
                          "inCombat": false,
                          "nearBoss": false,
                          "structureId": null,
                          "environment": "SURFACE",
                          "bucket": "MEDIUM"
                        }
                        """, StandardCharsets.UTF_8);
                harness.local.scanNow();
                LibraryTrack local = harness.local.findTrack("pack-forest").orElseThrow();
                assertEquals("minecraft:forest", local.tags().biomeId());
                assertEquals(Set.of("forest"), local.tags().biomeTags());
                CatalogTrackV1 remote = entry(
                        "free-same-sidecar",
                        CatalogTier.FREE_PACK,
                        server.url("/same-sidecar.ogg"),
                        audio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                assertEquals(sha, remote.sha256());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(remote));

                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("pack-forest", selected.id());
                assertTrue(selected.file().startsWith(harness.tracks));
                assertEquals(0, server.requests.get());

                CacheTestSupport.join(harness.freePack.download(remote, harness.transport));
                LibraryTrack afterDownload = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("pack-forest", afterDownload.id());
                assertTrue(afterDownload.file().startsWith(harness.tracks));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("recordPlayed and markUnplayable fan out to the cache that owns the id")
    void recordPlayedAndMarkUnplayableFanOut() throws Exception {
        byte[] freeAudio = SyntheticOgg.bytes(100_000L, 40);
        byte[] passAudio = SyntheticOgg.bytes(100_000L, 41);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-owned.ogg", 200, freeAudio);
            server.bytes("/pass-owned.ogg", 200, passAudio);
            Harness harness = Harness.open(tempDir);
            try {
                writeTagged(harness.tracks, "local-owned.ogg", 100_000L, "minecraft:forest", "forest");
                writeTagged(harness.tracks, "local-keep.ogg", 100_000L, "minecraft:forest", "forest");
                harness.local.scanNow();
                harness.library.start();
                CatalogTrackV1 free = entry(
                        "free-owned",
                        CatalogTier.FREE_PACK,
                        server.url("/free-owned.ogg"),
                        freeAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                CatalogTrackV1 pass = entry(
                        "pass-owned",
                        CatalogTier.LIBRARY_PASS,
                        server.url("/pass-owned.ogg"),
                        passAudio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                CacheTestSupport.join(harness.router.download(free, CatalogSource.FREE_PACK, harness.transport));
                CacheTestSupport.join(
                        harness.router.download(pass, CatalogSource.LIBRARY_PASS, harness.transport));
                harness.library.replaceCatalog(CatalogSource.FREE_PACK, List.of(free));
                harness.library.replaceCatalog(CatalogSource.LIBRARY_PASS, List.of(pass));

                harness.library.recordPlayed("local-owned");
                assertEquals(List.of("local-owned"), harness.local.recencyHistory());
                assertEquals(List.of("local-owned"), harness.library.recencyHistory());

                harness.library.recordPlayed("free-owned");
                assertEquals(List.of("local-owned"), harness.local.recencyHistory());
                assertEquals(List.of("local-owned", "free-owned"), harness.library.recencyHistory());
                assertTrue(harness.freePack.findTrack("free-owned").isPresent());

                harness.library.recordPlayed("pass-owned");
                assertEquals(List.of("local-owned", "free-owned", "pass-owned"),
                        harness.library.recencyHistory());
                assertTrue(harness.session.findTrack("pass-owned").isPresent());

                harness.library.markUnplayable("local-owned");
                assertTrue(harness.local.indexedTracks().stream()
                        .noneMatch(track -> "local-owned".equals(track.id())));
                assertTrue(harness.freePack.findTrack("free-owned").isPresent());
                assertTrue(harness.session.findTrack("pass-owned").isPresent());

                harness.library.markUnplayable("free-owned");
                assertTrue(harness.freePack.isUnplayable("free-owned"));
                assertTrue(harness.freePack.findTrack("free-owned").isEmpty());
                assertTrue(harness.session.findTrack("pass-owned").isPresent());

                harness.library.markUnplayable("pass-owned");
                assertTrue(harness.session.isUnplayable("pass-owned"));
                assertTrue(harness.session.findTrack("pass-owned").isEmpty());

                for (int i = 0; i < 12; i++) {
                    LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                    assertEquals("local-keep", selected.id());
                }
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Failed sha256 download marks the catalog entry unplayable")
    void failedShaMarksCatalogUnplayable() throws Exception {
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
                assertTrue(harness.library.select(mediumForest()).isEmpty());
                assertEquals(1, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Library Pass remote download lands in the session cache")
    void libraryPassDownloadLandsInSessionCache() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 33);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/pass-remote.ogg", 200, audio);
            Harness harness = Harness.open(tempDir);
            try {
                Files.createDirectories(harness.tracks);
                harness.local.scanNow();
                CatalogTrackV1 remote = entry(
                        "pass-remote",
                        CatalogTier.LIBRARY_PASS,
                        server.url("/pass-remote.ogg"),
                        audio,
                        100.0d,
                        TrackLengthBucket.MEDIUM,
                        forestFingerprint());
                harness.library.start();
                harness.library.replaceCatalog(CatalogSource.LIBRARY_PASS, List.of(remote));

                assertTrue(harness.library.select(mediumForest()).isEmpty());
                assertTrue(harness.library.awaitDownloads(10, TimeUnit.SECONDS));
                LibraryTrack stored = harness.session.findTrack("pass-remote").orElseThrow();
                assertTrue(stored.file().startsWith(harness.session.cacheDirectory()));
                assertTrue(harness.freePack.findTrack("pass-remote").isEmpty());
                LibraryTrack selected = harness.library.select(mediumForest()).orElseThrow();
                assertEquals("pass-remote", selected.id());
            } finally {
                harness.close();
            }
        }
    }

    private static TrackRequest mediumForest() {
        return new TrackRequest(forestContext(), TrackLengthBucket.MEDIUM, PlaybackPriority.AMBIENT, false);
    }

    private static TrackRequest shortDesert() {
        return new TrackRequest(desertContext(), TrackLengthBucket.SHORT, PlaybackPriority.AMBIENT, false);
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

    private static ContextFingerprint desertContext() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:desert",
                Set.of("desert"),
                false,
                "night",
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

    private static ContextFingerprintV1 combatFingerprint() {
        return new ContextFingerprintV1(
                1,
                "minecraft:overworld",
                "minecraft:forest",
                java.util.List.of("forest"),
                false,
                "day",
                "clear",
                "combat",
                true,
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

    private static void writeTagged(
            Path tracks, String fileName, long durationMillis, String biomeId, String biomeTag)
            throws Exception {
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve(fileName), durationMillis);
        String base = fileName.substring(0, fileName.length() - 4);
        Files.writeString(tracks.resolve(base + ".json"), """
                {
                  "dimension": "overworld",
                  "biomeId": "%s",
                  "biomeTags": ["%s"],
                  "underground": false,
                  "timeOfDay": "day",
                  "weather": "clear",
                  "activity": "exploring",
                  "inCombat": false,
                  "nearBoss": false,
                  "structureId": null
                }
                """.formatted(biomeId, biomeTag), StandardCharsets.UTF_8);
    }

    private static final class Harness implements AutoCloseable {
        final Path tracks;
        final LocalTrackLibrary local;
        final RemoteHttpTransport transport;
        final FreePackTrackCache freePack;
        final SessionTrackCache session;
        final CatalogTierRouter router;
        final CompositeTrackLibrary library;

        private Harness(
                Path tracks,
                LocalTrackLibrary local,
                RemoteHttpTransport transport,
                FreePackTrackCache freePack,
                SessionTrackCache session,
                CatalogTierRouter router,
                CompositeTrackLibrary library) {
            this.tracks = tracks;
            this.local = local;
            this.transport = transport;
            this.freePack = freePack;
            this.session = session;
            this.router = router;
            this.library = library;
        }

        static Harness open(Path configDir) throws Exception {
            Path root = configDir.resolve("aimbient-music");
            Path tracks = root.resolve("tracks");
            Files.createDirectories(tracks);
            Clock clock = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
            LocalTrackLibrary local = new LocalTrackLibrary(
                    tracks, 500L * 1024L * 1024L, clock, false, new Random(SEED));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache freePack = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(configDir), 250, clock);
            SessionTrackCache session = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(configDir), 200, clock);
            CompositeTrackLibrary library = new CompositeTrackLibrary(
                    local, freePack, session, transport, new Random(SEED));
            return new Harness(
                    tracks,
                    local,
                    transport,
                    freePack,
                    session,
                    new CatalogTierRouter(freePack, session),
                    library);
        }

        @Override
        public void close() {
            session.endSession();
            freePack.endSession();
            local.close();
            transport.close();
        }
    }

    private static final class DelayedHttpFixture implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        private final CountDownLatch hold;
        final AtomicInteger requests = new AtomicInteger();

        private DelayedHttpFixture(HttpServer server, ExecutorService executor, CountDownLatch hold) {
            this.server = server;
            this.executor = executor;
            this.hold = hold;
        }

        static DelayedHttpFixture start(CountDownLatch hold) throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            server.start();
            return new DelayedHttpFixture(server, executor, hold);
        }

        String url(String path) {
            return "http://127.0.0.1:" + server.getAddress().getPort() + path;
        }

        void bytes(String path, byte[] body) {
            server.createContext(path, exchange -> respond(exchange, body));
        }

        private void respond(HttpExchange exchange, byte[] body) throws IOException {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            try {
                if (!hold.await(10, TimeUnit.SECONDS)) {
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
            byte[] payload = body == null ? new byte[0] : body;
            exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, payload.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(payload);
            }
        }

        @Override
        public void close() {
            hold.countDown();
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
