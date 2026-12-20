package com.kerkfleet.aimbientmusic.remote.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Spec DW-6: malformed catalogs, wrong schema versions, and bad entries never crash.
 */
class CatalogParseTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Malformed JSON is ignored without throwing")
    void malformedJsonIsIgnored() throws Exception {
        Optional<CatalogV1> parsed = CatalogParse.parse(CatalogFixtures.malformed());
        assertTrue(parsed.isEmpty());
        assertTrue(CatalogParse.parse((String) null).isEmpty());
        assertTrue(CatalogParse.parse(new byte[0]).isEmpty());
    }

    @Test
    @DisplayName("Wrong schema_version is ignored without throwing")
    void wrongSchemaVersionIsIgnored() throws Exception {
        Optional<CatalogV1> parsed = CatalogParse.parse(CatalogFixtures.schemaVersion2());
        assertTrue(parsed.isEmpty());
    }

    @Test
    @DisplayName("Entries missing track_id or url, or with a non-https url, are skipped")
    void badEntriesAreSkipped() throws Exception {
        CatalogV1 catalog = CatalogParse.parse(CatalogFixtures.skipUnusable()).orElseThrow();
        assertEquals(1, catalog.tracks().size());
        assertEquals("free-0003", catalog.tracks().get(0).trackId());
    }

    @Test
    @DisplayName("localhost http catalog urls are kept for tests")
    void localhostHttpUrlsAreKept() {
        CatalogV1 catalog = CatalogParse.parse(CatalogFixtures.localhostHttpCatalog()).orElseThrow();
        assertEquals(1, catalog.tracks().size());
        assertEquals("local-0001", catalog.tracks().get(0).trackId());
        assertTrue(catalog.tracks().get(0).url().startsWith("http://127.0.0.1"));
    }

    @Test
    @DisplayName("A later malformed catalog retains the last good catalog")
    void lastGoodCatalogIsRetainedAfterMalformedRefresh() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.json("/catalog.json", 200, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()), "\"v1\"");
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            Path cacheFile = FreePackCatalogClient.cacheFile(tempDir);
            FreePackCatalogClient client = new FreePackCatalogClient(transport, cacheFile, clock, clock);
            try {
                CatalogFetchResult first = client.refresh(URI.create(server.url("/catalog.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertFalse(first.isOffline());
                assertEquals("free-0001", first.catalog().orElseThrow().tracks().get(0).trackId());

                clock.advanceMillis(FreePackCatalogClient.REFRESH_INTERVAL_MS);
                server.json("/bad.json", 200, CatalogHttpFixture.utf8(CatalogFixtures.malformed()), "\"v2\"");
                CatalogFetchResult second = client.refresh(URI.create(server.url("/bad.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertFalse(second.isOffline());
                assertEquals("free-0001", second.catalog().orElseThrow().tracks().get(0).trackId());
                assertEquals("free-0001", client.lastGoodCatalog().orElseThrow().tracks().get(0).trackId());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("A later wrong schema_version retains the last good catalog")
    void lastGoodCatalogIsRetainedAfterWrongSchema() throws Exception {
        try (CatalogHttpFixture server = CatalogHttpFixture.start()) {
            server.json("/catalog.json", 200, CatalogHttpFixture.utf8(CatalogFixtures.validCatalog()), "\"v1\"");
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeCatalogClock clock = new FakeCatalogClock(1_700_000_000_000L);
            FreePackCatalogClient client = new FreePackCatalogClient(
                    transport, FreePackCatalogClient.cacheFile(tempDir), clock, clock);
            try {
                client.refresh(URI.create(server.url("/catalog.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                clock.advanceMillis(FreePackCatalogClient.REFRESH_INTERVAL_MS);
                server.json(
                        "/v2.json",
                        200,
                        CatalogHttpFixture.utf8(CatalogFixtures.schemaVersion2()),
                        "\"v2\"");
                CatalogFetchResult second = client.refresh(URI.create(server.url("/v2.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals("free-0001", second.catalog().orElseThrow().tracks().get(0).trackId());
            } finally {
                transport.close();
            }
        }
    }
}
