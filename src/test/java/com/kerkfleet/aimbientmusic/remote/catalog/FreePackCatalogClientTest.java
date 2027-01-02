package com.kerkfleet.aimbientmusic.remote.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;

/**
 * Spec DW-5: Free Music Pack catalog fetch, ETag, 24 h refresh, gzip, and size cap.
 */
class FreePackCatalogClientTest {

    private static final String ETAG = "\"pack-1\"";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("First fetch stores catalog metadata and ETag")
    void firstFetchStoresCatalogAndEtag() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.gzipCatalog("/catalog.json", ETAG, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            Path cacheFile = FreePackCatalogClient.cacheFile(tempDir);
            FreePackCatalogClient client = new FreePackCatalogClient(transport, cacheFile, clock, clock);
            try {
                CatalogFetchResult result = refresh(client, server.url("/catalog.json"));
                assertFalse(result.isOffline());
                assertFalse(result.fromCache());
                CatalogV1 catalog = result.catalog().orElseThrow();
                assertEquals("free-0001", catalog.tracks().get(0).trackId());
                assertEquals(ETAG, client.storedEtag().orElseThrow());
                assertTrue(Files.isRegularFile(cacheFile));
                String stored = Files.readString(cacheFile, StandardCharsets.UTF_8);
                assertTrue(stored.contains("\"etag\""));
                assertTrue(stored.contains("free-0001"));
                assertEquals(1, server.requests.get());
                assertNull(server.lastIfNoneMatch.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Refresh within 24 h makes no request")
    void refreshWithin24HoursMakesNoRequest() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.gzipCatalog("/catalog.json", ETAG, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            FreePackCatalogClient client = new FreePackCatalogClient(
                    transport, FreePackCatalogClient.cacheFile(tempDir), clock, clock);
            try {
                refresh(client, server.url("/catalog.json"));
                clock.advanceMillis(FreePackCatalogClient.REFRESH_INTERVAL_MS - 1L);
                CatalogFetchResult cached = refresh(client, server.url("/catalog.json"));
                assertTrue(cached.fromCache());
                assertEquals(1, server.requests.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("After 24 h the client sends If-None-Match and 304 keeps the cache")
    void after24HoursSendsIfNoneMatchAndKeepsCacheOn304() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.gzipCatalog("/catalog.json", ETAG, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            Path cacheFile = FreePackCatalogClient.cacheFile(tempDir);
            FreePackCatalogClient client = new FreePackCatalogClient(transport, cacheFile, clock, clock);
            try {
                refresh(client, server.url("/catalog.json"));
                clock.advanceMillis(FreePackCatalogClient.REFRESH_INTERVAL_MS);
                CatalogFetchResult result = refresh(client, server.url("/catalog.json"));
                assertTrue(result.notModified());
                assertTrue(result.fromCache());
                assertEquals("free-0001", result.catalog().orElseThrow().tracks().get(0).trackId());
                assertEquals(ETAG, server.lastIfNoneMatch.get());
                assertEquals(2, server.requests.get());
                assertTrue(Files.readString(cacheFile).contains("free-0001"));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Missing ETag uses a full GET at most once per 24 h")
    void missingEtagUsesFullGetAtMostOncePerDay() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.gzipCatalog("/catalog.json", null, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            FreePackCatalogClient client = new FreePackCatalogClient(
                    transport, FreePackCatalogClient.cacheFile(tempDir), clock, clock);
            try {
                CatalogFetchResult first = refresh(client, server.url("/catalog.json"));
                assertTrue(client.storedEtag().isEmpty());
                assertFalse(first.isOffline());
                clock.advanceMillis(FreePackCatalogClient.REFRESH_INTERVAL_MS - 1L);
                refresh(client, server.url("/catalog.json"));
                assertEquals(1, server.requests.get());
                clock.advanceMillis(1L);
                refresh(client, server.url("/catalog.json"));
                assertEquals(2, server.requests.get());
                assertNull(server.lastIfNoneMatch.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Gzip catalog JSON is decoded")
    void gzipCatalogIsDecoded() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.gzipCatalog("/catalog.json", ETAG, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            FreePackCatalogClient client = new FreePackCatalogClient(
                    transport, FreePackCatalogClient.cacheFile(tempDir), clock, clock);
            try {
                CatalogFetchResult result = refresh(client, server.url("/catalog.json"));
                assertEquals("2026-12-20.1", result.catalog().orElseThrow().catalogVersion());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Oversize decoded catalog body is aborted and last good catalog is kept")
    void oversizeBodyIsAborted() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.gzipCatalog("/catalog.json", ETAG, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            FreePackCatalogClient client = new FreePackCatalogClient(
                    transport, FreePackCatalogClient.cacheFile(tempDir), clock, clock);
            try {
                refresh(client, server.url("/catalog.json"));
                clock.advanceMillis(FreePackCatalogClient.REFRESH_INTERVAL_MS);
                byte[] huge = new byte[RemoteLimits.CATALOG_JSON_MAX_BYTES + 1];
                server.gzipBytes("/huge.json", huge);
                CatalogFetchResult result = refresh(client, server.url("/huge.json"));
                assertFalse(result.isOffline());
                assertEquals("free-0001", result.catalog().orElseThrow().tracks().get(0).trackId());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Unreachable catalog on first launch does not crash and is treated as offline")
    void unreachableCatalogOnFirstLaunchIsOffline() throws Exception {
        CatalogHttpFixture server = CatalogHttpFixture.start();
        String url = server.url("/catalog.json");
        server.close();
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
        Path cacheFile = FreePackCatalogClient.cacheFile(tempDir);
        FreePackCatalogClient client = new FreePackCatalogClient(transport, cacheFile, clock, clock);
        try {
            CatalogFetchResult result = refresh(client, url);
            assertTrue(result.isOffline());
            assertTrue(result.catalog().isEmpty());
            assertTrue(client.lastGoodCatalog().isEmpty());
            assertFalse(Files.exists(cacheFile));
        } finally {
            transport.close();
        }
    }

    @Test
    @DisplayName("Read-only config directory disables catalog caching with one WARN")
    void readOnlyConfigDirectoryDisablesCachingWithOneWarn() throws Exception {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return;
        }
        Path configDir = tempDir.resolve("readonly-config");
        Files.createDirectories(configDir);
        Set<PosixFilePermission> readOnly = PosixFilePermissions.fromString("r-xr-xr-x");
        Files.setPosixFilePermissions(configDir, readOnly);
        try (CatalogHttpFixture server = CatalogHttpFixture.start();
                LogCapture logs = LogCapture.attach(CatalogCacheStore.class)) {
            server.gzipCatalog("/catalog.json", ETAG, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            Path cacheFile = FreePackCatalogClient.cacheFile(configDir);
            try {
                FreePackCatalogClient client = new FreePackCatalogClient(transport, cacheFile, clock, clock);
                CatalogFetchResult result = refresh(client, server.url("/catalog.json"));
                assertFalse(result.isOffline());
                assertFalse(client.cachingEnabled());
                assertFalse(Files.exists(cacheFile));
                assertEquals(1, logs.warnCount());
                assertTrue(logs.joined().contains("Creator-Funded Catalog caching disabled"));
            } finally {
                transport.close();
            }
        } finally {
            Files.setPosixFilePermissions(configDir, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    @DisplayName("Wall-clock jumps do not bypass the monotonic 24 h window")
    void wallClockJumpDoesNotBypassMonotonicWindow() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.gzipCatalog("/catalog.json", ETAG, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            FreePackCatalogClient client = new FreePackCatalogClient(
                    transport, FreePackCatalogClient.cacheFile(tempDir), clock, clock);
            try {
                refresh(client, server.url("/catalog.json"));
                clock.jumpWallClockMillis(FreePackCatalogClient.REFRESH_INTERVAL_MS * 2L);
                CatalogFetchResult cached = refresh(client, server.url("/catalog.json"));
                assertTrue(cached.fromCache());
                assertEquals(1, server.requests.get());
            } finally {
                transport.close();
            }
        }
    }

    private static CatalogFetchResult refresh(FreePackCatalogClient client, String url) {
        return client.refresh(URI.create(url)).orTimeout(10, TimeUnit.SECONDS).join();
    }
}
