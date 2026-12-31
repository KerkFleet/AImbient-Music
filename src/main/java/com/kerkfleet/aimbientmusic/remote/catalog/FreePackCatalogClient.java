package com.kerkfleet.aimbientmusic.remote.catalog;

import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;
import com.kerkfleet.aimbientmusic.remote.RemoteResponse;
import com.kerkfleet.aimbientmusic.remote.catalog.CatalogCacheStore.CachedCatalog;

/**
 * Fetches the static Free Music Pack catalog and keeps the last good metadata.
 *
 * Refresh runs on the shared HTTP transport. A stored ETag is sent as
 * {@code If-None-Match}. Successful refreshes are limited to once per 24 h of
 * monotonic elapsed time. HTTP and disk I/O stay off the caller thread.
 */
public final class FreePackCatalogClient {

    static final long REFRESH_INTERVAL_MS = TimeUnit.HOURS.toMillis(24);

    private static final Logger LOGGER = LogManager.getLogger(FreePackCatalogClient.class);

    private final RemoteHttpTransport transport;
    private final CatalogCacheStore cacheStore;
    private final LongSupplier nanoTime;
    private final Clock wallClock;

    private CatalogV1 lastGood;
    private String etag;
    private Long lastRefreshNanos;
    private long lastFetchEpochMs;

    /**
     * Production client using {@link System#nanoTime()} and UTC wall time.
     *
     * @param transport HTTP transport
     * @param cacheFile {@code config/aimbient-music/cache/free-pack-catalog.json}
     */
    public FreePackCatalogClient(RemoteHttpTransport transport, Path cacheFile) {
        this(transport, cacheFile, System::nanoTime, Clock.systemUTC());
    }

    /**
     * Testable client with injected clocks.
     *
     * @param transport HTTP transport
     * @param cacheFile catalog metadata path
     * @param nanoTime  monotonic nanosecond clock
     * @param wallClock wall clock used only to restore the 24 h window after restart
     */
    public FreePackCatalogClient(
            RemoteHttpTransport transport, Path cacheFile, LongSupplier nanoTime, Clock wallClock) {
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.cacheStore = new CatalogCacheStore(cacheFile);
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime cannot be null");
        this.wallClock = Objects.requireNonNull(wallClock, "wallClock cannot be null");
        restoreCache();
    }

    /**
     * Default cache path under a Minecraft {@code config} directory.
     *
     * @param configDir Minecraft {@code config} directory
     * @return {@code aimbient-music/cache/free-pack-catalog.json}
     */
    public static Path cacheFile(Path configDir) {
        Objects.requireNonNull(configDir, "configDir cannot be null");
        return configDir.resolve("aimbient-music").resolve("cache").resolve("free-pack-catalog.json");
    }

    /**
     * Last good catalog, if one has been fetched or loaded from disk.
     *
     * @return catalog
     */
    public synchronized Optional<CatalogV1> lastGoodCatalog() {
        return Optional.ofNullable(lastGood);
    }

    /**
     * Stored ETag, if the last successful response included one.
     *
     * @return ETag
     */
    public synchronized Optional<String> storedEtag() {
        return Optional.ofNullable(etag);
    }

    /**
     * True when catalog metadata can be written to disk.
     *
     * @return writable cache
     */
    public boolean cachingEnabled() {
        return cacheStore.writable();
    }

    /**
     * Refreshes the catalog when the 24 h window has elapsed.
     *
     * Failures complete normally. Callers treat a missing catalog as offline.
     *
     * @param catalogUrl {@code connection.free_pack_catalog_url}
     * @return result future
     */
    public CompletableFuture<CatalogFetchResult> refresh(URI catalogUrl) {
        Objects.requireNonNull(catalogUrl, "catalogUrl cannot be null");
        synchronized (this) {
            if (withinRefreshWindow()) {
                if (lastGood != null) {
                    return CompletableFuture.completedFuture(
                            CatalogFetchResult.available(lastGood, true, false));
                }
            }
        }
        String stored;
        synchronized (this) {
            stored = etag;
        }
        RemoteRequest request = RemoteRequest.catalog(catalogUrl, stored);
        return transport.send(request).handleAsync(this::finishRefresh, transport::execute);
    }

    private CatalogFetchResult finishRefresh(RemoteResponse response, Throwable error) {
        if (error != null || response == null) {
            LOGGER.debug("Creator-Funded Catalog request failed");
            return currentOrOffline();
        }
        int status = response.statusCode();
        if (status == 304) {
            return keepCachedAfterNotModified();
        }
        if (status < 200 || status >= 300) {
            LOGGER.debug("Creator-Funded Catalog catalog returned HTTP {}", Integer.valueOf(status));
            return currentOrOffline();
        }
        Optional<CatalogV1> parsed = CatalogParse.parse(response.body());
        if (parsed.isEmpty()) {
            LOGGER.debug("Creator-Funded Catalog catalog body was not usable");
            return currentOrOffline();
        }
        return storeSuccess(parsed.get(), response.etag());
    }

    private synchronized CatalogFetchResult keepCachedAfterNotModified() {
        if (lastGood == null) {
            return CatalogFetchResult.offline();
        }
        markRefreshed();
        persist();
        return CatalogFetchResult.available(lastGood, true, true);
    }

    private synchronized CatalogFetchResult storeSuccess(CatalogV1 catalog, String responseEtag) {
        lastGood = catalog;
        etag = blankToNull(responseEtag);
        markRefreshed();
        persist();
        return CatalogFetchResult.available(catalog, false, false);
    }

    private synchronized CatalogFetchResult currentOrOffline() {
        if (lastGood == null) {
            return CatalogFetchResult.offline();
        }
        return CatalogFetchResult.available(lastGood, true, false);
    }

    private synchronized boolean withinRefreshWindow() {
        if (lastRefreshNanos == null) {
            return false;
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(nanoTime.getAsLong() - lastRefreshNanos.longValue());
        return elapsedMs >= 0L && elapsedMs < REFRESH_INTERVAL_MS;
    }

    private synchronized void markRefreshed() {
        lastRefreshNanos = Long.valueOf(nanoTime.getAsLong());
        lastFetchEpochMs = wallClock.millis();
    }

    private synchronized void persist() {
        if (lastGood != null) {
            cacheStore.save(lastGood, etag, lastFetchEpochMs);
        }
    }

    private synchronized void restoreCache() {
        Optional<CachedCatalog> cached = cacheStore.load();
        if (cached.isEmpty()) {
            return;
        }
        CachedCatalog snapshot = cached.get();
        lastGood = snapshot.catalog();
        etag = snapshot.etag();
        lastFetchEpochMs = snapshot.fetchedAtEpochMs();
        restoreRefreshWindow(snapshot.fetchedAtEpochMs());
    }

    private synchronized void restoreRefreshWindow(long fetchedAtEpochMs) {
        if (fetchedAtEpochMs <= 0L) {
            return;
        }
        long wallElapsed = wallClock.millis() - fetchedAtEpochMs;
        if (wallElapsed < 0L || wallElapsed >= REFRESH_INTERVAL_MS) {
            return;
        }
        lastRefreshNanos = Long.valueOf(nanoTime.getAsLong() - TimeUnit.MILLISECONDS.toNanos(wallElapsed));
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }
}
