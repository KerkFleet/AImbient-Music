package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Spec DW-8a: persistent Free Music Pack cache, LRU eviction, and offline play.
 */
class FreePackTrackCacheTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Free-pack downloads land in cache/free-pack with index.json")
    void downloadsLandInFreePackCacheWithIndex() throws Exception {
        Path root = tempDir.resolve("aimbient-music");
        byte[] audio = SyntheticOgg.bytes(112_400L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0001.ogg", 200, audio);
            CatalogTrackV1 entry = freePackEntry(server.url("/free-0001.ogg"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(tempDir), 250, clock);
            cache.start();
            try {
                LibraryTrack stored = CacheTestSupport.join(cache.download(entry, transport));
                assertEquals("free-0001", stored.id());
                assertTrue(Files.isRegularFile(root.resolve("cache/free-pack/free-0001.ogg")));
                assertTrue(Files.isRegularFile(root.resolve("cache/free-pack/index.json")));
                String index = Files.readString(root.resolve("cache/free-pack/index.json"));
                assertTrue(index.contains("free-0001"));
                CacheTestSupport.assertNoLocalLibraryWrites(root);
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Free-pack tracks survive session end and restart and play offline")
    void tracksSurviveSessionEndAndRestartOffline() throws Exception {
        byte[] audio = SyntheticOgg.bytes(112_400L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        Path cacheDir = FreePackTrackCache.cacheDirectory(tempDir);
        MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0001.ogg", 200, audio);
            CatalogTrackV1 entry = freePackEntry(server.url("/free-0001.ogg"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache cache = new FreePackTrackCache(cacheDir, 250, clock);
            cache.start();
            try {
                CacheTestSupport.join(cache.download(entry, transport));
                cache.endSession();
            } finally {
                transport.close();
            }
        }
        FreePackTrackCache restarted = new FreePackTrackCache(cacheDir, 250, clock);
        restarted.start();
        LibraryTrack playable = restarted.findTrack("free-0001").orElseThrow();
        assertTrue(Files.isRegularFile(playable.file()));
        assertEquals(112_400L, VorbisDurationReader.durationMillis(playable.file()));
        assertEquals(1, restarted.playableTracks().size());
        CacheTestSupport.assertNoLocalLibraryWrites(tempDir.resolve("aimbient-music"));
    }

    @Test
    @DisplayName("Over-cap eviction removes least-recently-played tracks and keeps the playing track")
    void lruEvictionKeepsCurrentlyPlayingTrack() throws Exception {
        byte[] first = SyntheticOgg.bytes(50_000L, 4_000);
        byte[] second = SyntheticOgg.bytes(51_000L, 4_000);
        byte[] third = SyntheticOgg.bytes(52_000L, 4_000);
        MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
        long capBytes = first.length + second.length + 100L;
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/a.ogg", 200, first);
            server.bytes("/b.ogg", 200, second);
            server.bytes("/c.ogg", 200, third);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(tempDir), capBytes, clock);
            cache.start();
            try {
                CatalogV1 catalog = CacheTestSupport.parseFixture(
                        "contracts/v1/examples/catalog.free-pack.valid.json");
                CatalogTrackV1 template = catalog.tracks().get(0);
                cache.download(entry(template, "free-a", server.url("/a.ogg"), first), transport)
                        .orTimeout(10, java.util.concurrent.TimeUnit.SECONDS).join();
                clock.advanceMillis(1_000L);
                cache.recordPlayed("free-a");
                cache.download(entry(template, "free-b", server.url("/b.ogg"), second), transport)
                        .orTimeout(10, java.util.concurrent.TimeUnit.SECONDS).join();
                clock.advanceMillis(1_000L);
                cache.recordPlayed("free-b");
                cache.setCurrentlyPlaying("free-a");
                cache.download(entry(template, "free-c", server.url("/c.ogg"), third), transport)
                        .orTimeout(10, java.util.concurrent.TimeUnit.SECONDS).join();
                assertTrue(cache.findTrack("free-a").isPresent());
                assertFalse(cache.findTrack("free-b").isPresent());
                assertTrue(cache.findTrack("free-c").isPresent());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Missing or corrupt free-pack files drop from index.json")
    void corruptOrMissingFilesDropFromIndex() throws Exception {
        byte[] audio = SyntheticOgg.bytes(112_400L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        Path cacheDir = FreePackTrackCache.cacheDirectory(tempDir);
        MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0001.ogg", 200, audio);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache cache = new FreePackTrackCache(cacheDir, 250, clock);
            cache.start();
            try {
                CacheTestSupport.join(cache.download(freePackEntry(server.url("/free-0001.ogg"), sha), transport));
            } finally {
                transport.close();
            }
        }
        Files.writeString(cacheDir.resolve("free-0001.ogg"), "not-ogg");
        FreePackTrackCache restarted = new FreePackTrackCache(cacheDir, 250, clock);
        restarted.start();
        assertTrue(restarted.findTrack("free-0001").isEmpty());
        String index = Files.readString(cacheDir.resolve("index.json"));
        assertFalse(index.contains("free-0001"));
    }

    @Test
    @DisplayName("SHA-256 mismatch marks the free-pack entry unplayable")
    void shaMismatchMarksUnplayable() throws Exception {
        byte[] audio = SyntheticOgg.bytes(112_400L, 200);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0001.ogg", 200, audio);
            CatalogTrackV1 entry = freePackEntry(
                    server.url("/free-0001.ogg"),
                    "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(tempDir), 250, clock);
            cache.start();
            try {
                assertTrue(CacheTestSupport.joinEmpty(cache.download(entry, transport)));
                assertTrue(cache.isUnplayable("free-0001"));
                assertFalse(Files.exists(FreePackTrackCache.cacheDirectory(tempDir).resolve("free-0001.ogg")));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Read-only config directory disables free-pack caching with one WARN")
    void readOnlyDirectoryDisablesCachingWithOneWarn() throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        Path configDir = tempDir.resolve("readonly-config");
        Files.createDirectories(configDir);
        Files.setPosixFilePermissions(configDir, PosixFilePermissions.fromString("r-xr-xr-x"));
        try (LogCapture logs = LogCapture.attach(CachedTrackSupport.class)) {
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(configDir), 250, clock);
            cache.start();
            cache.start();
            assertFalse(cache.cachingEnabled());
            assertEquals(1, logs.warnCount());
            assertTrue(logs.joined().contains("Free-pack caching disabled"));
        } finally {
            Files.setPosixFilePermissions(configDir, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    @DisplayName("Default free-pack cache cap is unlimited")
    void defaultCapIsUnlimited() {
        assertEquals(0, FreePackTrackCache.DEFAULT_CACHE_MB);
        assertEquals(0L, FreePackTrackCache.maxCacheBytesForMb(0));
        assertEquals(0L, FreePackTrackCache.maxCacheBytesForMb(-5));
        assertEquals(50L * 1024L * 1024L, FreePackTrackCache.maxCacheBytesForMb(50));
    }

    @Test
    @DisplayName("Unlimited cache keeps downloads whose total size far exceeds 250 MB")
    void unlimitedCacheKeepsDownloadsPast250Mb() throws Exception {
        int padding = 9 * 1024 * 1024;
        long limit = 250L * 1024L * 1024L;
        MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
        Path cacheDir = FreePackTrackCache.cacheDirectory(tempDir);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache cache = new FreePackTrackCache(cacheDir, 0, clock);
            cache.start();
            try {
                CatalogV1 catalog = CacheTestSupport.parseFixture(
                        "contracts/v1/examples/catalog.free-pack.valid.json");
                CatalogTrackV1 template = catalog.tracks().get(0);
                long total = 0L;
                int count = 0;
                while (total <= limit) {
                    count++;
                    byte[] audio = SyntheticOgg.bytes(50_000L + count, padding);
                    String id = "free-" + count;
                    String path = "/" + id + ".ogg";
                    server.bytes(path, 200, audio);
                    LibraryTrack stored = CacheTestSupport.join(
                            cache.download(entry(template, id, server.url(path), audio), transport));
                    assertEquals(id, stored.id());
                    total += audio.length;
                }
                assertTrue(total > limit, "fixture total " + total);
                assertEquals(count, cache.playableTracks().size());
                String index = Files.readString(cacheDir.resolve("index.json"));
                for (int i = 1; i <= count; i++) {
                    String id = "free-" + i;
                    assertTrue(cache.findTrack(id).isPresent(), id);
                    assertTrue(Files.isRegularFile(cacheDir.resolve(id + ".ogg")), id);
                    assertTrue(index.contains(id), index);
                }
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("A 50 MB cap evicts least-recently-played tracks and keeps the playing track")
    void fiftyMbCapEvictsLeastRecentlyPlayedExceptPlaying() throws Exception {
        int padding = 18 * 1024 * 1024;
        byte[] first = SyntheticOgg.bytes(50_000L, padding);
        byte[] second = SyntheticOgg.bytes(51_000L, padding);
        byte[] third = SyntheticOgg.bytes(52_000L, padding);
        long two = (long) first.length + second.length;
        long three = two + third.length;
        assertTrue(two < 50L * 1024L * 1024L, "two fixtures " + two);
        assertTrue(three > 50L * 1024L * 1024L, "three fixtures " + three);
        MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/a.ogg", 200, first);
            server.bytes("/b.ogg", 200, second);
            server.bytes("/c.ogg", 200, third);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(tempDir), 50, clock);
            cache.start();
            try {
                CatalogV1 catalog = CacheTestSupport.parseFixture(
                        "contracts/v1/examples/catalog.free-pack.valid.json");
                CatalogTrackV1 template = catalog.tracks().get(0);
                cache.download(entry(template, "free-a", server.url("/a.ogg"), first), transport)
                        .orTimeout(30, java.util.concurrent.TimeUnit.SECONDS).join();
                clock.advanceMillis(1_000L);
                cache.recordPlayed("free-a");
                cache.download(entry(template, "free-b", server.url("/b.ogg"), second), transport)
                        .orTimeout(30, java.util.concurrent.TimeUnit.SECONDS).join();
                clock.advanceMillis(1_000L);
                cache.recordPlayed("free-b");
                cache.setCurrentlyPlaying("free-a");
                cache.download(entry(template, "free-c", server.url("/c.ogg"), third), transport)
                        .orTimeout(30, java.util.concurrent.TimeUnit.SECONDS).join();
                assertTrue(cache.findTrack("free-a").isPresent());
                assertFalse(cache.findTrack("free-b").isPresent());
                assertTrue(cache.findTrack("free-c").isPresent());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Free-pack CDN download sends no Authorization header")
    void cdnDownloadSendsNoAuthorization() throws Exception {
        byte[] audio = SyntheticOgg.bytes(112_400L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0001.ogg", 200, audio);
            CatalogTrackV1 entry = freePackEntry(server.url("/free-0001.ogg"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(tempDir), 250, clock);
            cache.start();
            try {
                CacheTestSupport.join(cache.download(entry, transport));
                assertNull(server.lastAuthorization.get());
            } finally {
                transport.close();
            }
        }
    }

    private static CatalogTrackV1 freePackEntry(String url, String sha) throws Exception {
        CatalogV1 catalog = CacheTestSupport.parseFixture(
                "contracts/v1/examples/catalog.free-pack.valid.json");
        return CacheTestSupport.rewrite(catalog.tracks().get(0), url, sha);
    }

    private static CatalogTrackV1 entry(CatalogTrackV1 template, String id, String url, byte[] audio)
            throws Exception {
        return new CatalogTrackV1(
                id,
                template.tier(),
                url,
                CacheTestSupport.sha256Hex(audio),
                template.durationSec(),
                template.lengthBucket(),
                template.loopable(),
                template.fingerprint(),
                template.licenseSource());
    }
}
