package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Spec DW-8: Library Pass session cache lifetime, cap, and isolation.
 */
class SessionTrackCacheTest {

    private static final String TOKEN = "library-pass-test-token";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Library Pass downloads land only in cache/session")
    void downloadsLandOnlyInSessionCache() throws Exception {
        Path root = tempDir.resolve("aimbient-music");
        Files.createDirectories(root.resolve("cache/free-pack"));
        byte[] audio = SyntheticOgg.bytes(58_200L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/pass-0001.ogg", 200, audio);
            CatalogTrackV1 entry = libraryPassEntry(server.url("/pass-0001.ogg"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            SessionTrackCache cache = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(tempDir), 200, clock);
            cache.start();
            try {
                LibraryTrack stored = CacheTestSupport.join(cache.download(entry, transport));
                assertEquals("pass-0001", stored.id());
                assertTrue(Files.isRegularFile(root.resolve("cache/session/pass-0001.ogg")));
                assertFalse(Files.exists(root.resolve("cache/free-pack/pass-0001.ogg")));
                CacheTestSupport.assertNoLocalLibraryWrites(root);
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Session cache respects session_cache_mb with least-recently-played eviction")
    void respectsSessionCacheCap() throws Exception {
        byte[] first = SyntheticOgg.bytes(50_000L, 4_000);
        byte[] second = SyntheticOgg.bytes(51_000L, 4_000);
        MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
        long capBytes = first.length + 100L;
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/a.ogg", 200, first);
            server.bytes("/b.ogg", 200, second);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            SessionTrackCache cache = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(tempDir), capBytes, clock);
            cache.start();
            try {
                CatalogV1 catalog = CacheTestSupport.parseFixture(
                        "contracts/v1/examples/catalog.library-pass.valid.json");
                CatalogTrackV1 template = catalog.tracks().get(0);
                cache.download(entry(template, "pass-a", server.url("/a.ogg"), first), transport)
                        .orTimeout(10, java.util.concurrent.TimeUnit.SECONDS).join();
                clock.advanceMillis(1_000L);
                cache.recordPlayed("pass-a");
                cache.download(entry(template, "pass-b", server.url("/b.ogg"), second), transport)
                        .orTimeout(10, java.util.concurrent.TimeUnit.SECONDS).join();
                assertFalse(cache.findTrack("pass-a").isPresent());
                assertTrue(cache.findTrack("pass-b").isPresent());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Session end deletes Library Pass files")
    void sessionEndDeletesFiles() throws Exception {
        byte[] audio = SyntheticOgg.bytes(58_200L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        Path sessionDir = SessionTrackCache.cacheDirectory(tempDir);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/pass-0001.ogg", 200, audio);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            SessionTrackCache cache = new SessionTrackCache(sessionDir, 200, clock);
            cache.start();
            try {
                CacheTestSupport.join(cache.download(
                        libraryPassEntry(server.url("/pass-0001.ogg"), sha), transport));
                cache.endSession();
                assertFalse(Files.exists(sessionDir.resolve("pass-0001.ogg")));
                assertTrue(cache.findTrack("pass-0001").isEmpty());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Startup removes leftover session files")
    void startupRemovesLeftovers() throws Exception {
        Path sessionDir = SessionTrackCache.cacheDirectory(tempDir);
        Files.createDirectories(sessionDir);
        Files.writeString(sessionDir.resolve("leftover.ogg"), "crash-leftover");
        MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
        SessionTrackCache cache = new SessionTrackCache(sessionDir, 200, clock);
        cache.start();
        assertFalse(Files.exists(sessionDir.resolve("leftover.ogg")));
    }

    @Test
    @DisplayName("Deleted or corrupt session files are marked unplayable")
    void deletedOrCorruptFilesAreUnplayable() throws Exception {
        byte[] audio = SyntheticOgg.bytes(58_200L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        Path sessionDir = SessionTrackCache.cacheDirectory(tempDir);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/pass-0001.ogg", 200, audio);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            SessionTrackCache cache = new SessionTrackCache(sessionDir, 200, clock);
            cache.start();
            try {
                CacheTestSupport.join(cache.download(
                        libraryPassEntry(server.url("/pass-0001.ogg"), sha), transport));
                Files.deleteIfExists(sessionDir.resolve("pass-0001.ogg"));
                assertTrue(cache.findTrack("pass-0001").isEmpty());
                assertTrue(cache.isUnplayable("pass-0001"));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("SHA-256 mismatch marks the session entry unplayable")
    void shaMismatchMarksUnplayable() throws Exception {
        byte[] audio = SyntheticOgg.bytes(58_200L, 200);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/pass-0001.ogg", 200, audio);
            CatalogTrackV1 entry = libraryPassEntry(
                    server.url("/pass-0001.ogg"),
                    "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            SessionTrackCache cache = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(tempDir), 200, clock);
            cache.start();
            try {
                assertTrue(CacheTestSupport.joinEmpty(cache.download(entry, transport)));
                assertTrue(cache.isUnplayable("pass-0001"));
                assertFalse(Files.exists(SessionTrackCache.cacheDirectory(tempDir).resolve("pass-0001.ogg")));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Default session cache cap is 200 MB")
    void defaultCapIs200Mb() {
        assertEquals(200, SessionTrackCache.DEFAULT_CACHE_MB);
    }

    @Test
    @DisplayName("API-host Library Pass audio download sends Authorization Bearer")
    void apiHostDownloadSendsBearerToken() throws Exception {
        byte[] audio = SyntheticOgg.bytes(58_200L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/v1/audio/pass-0001", 200, audio);
            CatalogTrackV1 entry = libraryPassEntry(server.url("/v1/audio/pass-0001"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            SessionTrackCache cache = authorizedCache(clock, "127.0.0.1");
            cache.start();
            try {
                CacheTestSupport.join(cache.download(entry, transport));
                assertEquals("Bearer " + TOKEN, server.lastAuthorization.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("CDN-host Library Pass download sends no Authorization header")
    void cdnHostDownloadSendsNoAuthorization() throws Exception {
        byte[] audio = SyntheticOgg.bytes(58_200L, 200);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (CacheHttpFixture server = CacheHttpFixture.startOn("localhost")) {
            server.bytes("/pass-0001.ogg", 200, audio);
            CatalogTrackV1 entry = libraryPassEntry(server.url("/pass-0001.ogg"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            SessionTrackCache cache = authorizedCache(clock, "127.0.0.1");
            cache.start();
            try {
                CacheTestSupport.join(cache.download(entry, transport));
                assertNull(server.lastAuthorization.get());
            } finally {
                transport.close();
            }
        }
    }

    private SessionTrackCache authorizedCache(MutableCacheClock clock, String apiHost) {
        return new SessionTrackCache(
                SessionTrackCache.cacheDirectory(tempDir),
                200,
                clock,
                System::nanoTime,
                () -> TOKEN,
                apiHost);
    }

    private static CatalogTrackV1 libraryPassEntry(String url, String sha) throws Exception {
        CatalogV1 catalog = CacheTestSupport.parseFixture(
                "contracts/v1/examples/catalog.library-pass.valid.json");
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
