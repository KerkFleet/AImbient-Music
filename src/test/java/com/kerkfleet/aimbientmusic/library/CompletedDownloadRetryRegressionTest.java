package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.remote.RemoteBackoff;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * A finished catalog download must leave the in-flight map before waiters retry.
 *
 * Completing the download future before clearing in-flight lets a retry
 * started from that completion reuse the finished future and skip HTTP.
 */
class CompletedDownloadRetryRegressionTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Free-pack retry from the completion callback starts a new HTTP request")
    void freePackRetryFromCompletionCallbackStartsNewRequest() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 40);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-retry-503.ogg", 503, new byte[0]);
            CatalogTrackV1 entry = rewriteFreePack(server.url("/free-retry-503.ogg"), audio);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            Clock clock = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
            AtomicLong nanos = new AtomicLong();
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(tempDir), 250, clock, nanos::get);
            cache.start();
            try {
                assertRetryFromCompletionStartsNewRequest(
                        server,
                        nanos,
                        () -> cache.download(entry, transport),
                        () -> cache.retryDelayMs(entry.trackId()));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Session retry from the completion callback starts a new HTTP request")
    void sessionRetryFromCompletionCallbackStartsNewRequest() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 33);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/session-retry-503.ogg", 503, new byte[0]);
            CatalogTrackV1 entry = rewriteLibraryPass(server.url("/session-retry-503.ogg"), audio);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            Clock clock = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
            AtomicLong nanos = new AtomicLong();
            SessionTrackCache cache = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(tempDir), 200, clock, nanos::get);
            cache.start();
            try {
                assertRetryFromCompletionStartsNewRequest(
                        server,
                        nanos,
                        () -> cache.download(entry, transport),
                        () -> cache.retryDelayMs(entry.trackId()));
            } finally {
                transport.close();
            }
        }
    }

    private static void assertRetryFromCompletionStartsNewRequest(
            CacheHttpFixture server,
            AtomicLong nanos,
            DownloadCall download,
            DelayCall delayMs) {
        CompletableFuture<Optional<LibraryTrack>> first = download.start();
        AtomicReference<CompletableFuture<Optional<LibraryTrack>>> retry = new AtomicReference<>();
        CompletableFuture<Optional<LibraryTrack>> chained = first.thenCompose(stored -> {
            long waitMs = delayMs.current();
            if (waitMs <= 0L) {
                waitMs = RemoteBackoff.INITIAL_DELAY_MS;
            }
            nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(waitMs));
            CompletableFuture<Optional<LibraryTrack>> second = download.start();
            retry.set(second);
            return second;
        });
        assertTrue(CacheTestSupport.joinEmpty(chained));
        CompletableFuture<Optional<LibraryTrack>> second = retry.get();
        assertNotNull(second);
        assertNotSame(first, second, "retry reused the completed download future");
        assertEquals(2, server.requests.get());
    }

    private static CatalogTrackV1 rewriteFreePack(String url, byte[] audio) throws Exception {
        CatalogV1 catalog = CacheTestSupport.parseFixture(
                "contracts/v1/examples/catalog.free-pack.valid.json");
        return CacheTestSupport.rewrite(
                catalog.tracks().get(0), url, CacheTestSupport.sha256Hex(audio));
    }

    private static CatalogTrackV1 rewriteLibraryPass(String url, byte[] audio) throws Exception {
        CatalogV1 catalog = CacheTestSupport.parseFixture(
                "contracts/v1/examples/catalog.library-pass.valid.json");
        return CacheTestSupport.rewrite(
                catalog.tracks().get(0), url, CacheTestSupport.sha256Hex(audio));
    }

    @FunctionalInterface
    private interface DownloadCall {
        CompletableFuture<Optional<LibraryTrack>> start();
    }

    @FunctionalInterface
    private interface DelayCall {
        long current();
    }
}
