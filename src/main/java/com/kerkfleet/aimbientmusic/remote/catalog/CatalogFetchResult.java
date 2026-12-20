package com.kerkfleet.aimbientmusic.remote.catalog;

import java.util.Objects;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;

/**
 * Outcome of a Free Music Pack catalog refresh.
 *
 * When {@link #offline()} is true, no last good catalog is available and the
 * caller should treat the session as offline.
 */
public final class CatalogFetchResult {

    private final CatalogV1 catalog;
    private final boolean offline;
    private final boolean fromCache;
    private final boolean notModified;

    private CatalogFetchResult(CatalogV1 catalog, boolean offline, boolean fromCache, boolean notModified) {
        this.catalog = catalog;
        this.offline = offline;
        this.fromCache = fromCache;
        this.notModified = notModified;
    }

    /**
     * A usable catalog is available.
     *
     * @param catalog     last good catalog
     * @param fromCache   true when no new body was stored
     * @param notModified true when the server returned 304
     * @return result
     */
    public static CatalogFetchResult available(CatalogV1 catalog, boolean fromCache, boolean notModified) {
        return new CatalogFetchResult(
                Objects.requireNonNull(catalog, "catalog cannot be null"), false, fromCache, notModified);
    }

    /**
     * No last good catalog exists.
     *
     * @return offline result
     */
    public static CatalogFetchResult offline() {
        return new CatalogFetchResult(null, true, false, false);
    }

    /**
     * Last good catalog, if any.
     *
     * @return catalog
     */
    public Optional<CatalogV1> catalog() {
        return Optional.ofNullable(catalog);
    }

    /**
     * True when the caller should treat the catalog as unreachable.
     *
     * @return offline state
     */
    public boolean isOffline() {
        return offline;
    }

    /**
     * True when this result reused the last good catalog without a new body.
     *
     * @return cache hit
     */
    public boolean fromCache() {
        return fromCache;
    }

    /**
     * True when the server answered {@code 304 Not Modified}.
     *
     * @return not-modified state
     */
    public boolean notModified() {
        return notModified;
    }
}
