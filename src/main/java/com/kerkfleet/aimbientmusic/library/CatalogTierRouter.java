package com.kerkfleet.aimbientmusic.library;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTier;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Routes catalog downloads to the persistent free-pack cache or the session cache.
 *
 * Missing {@code tier} defaults by source catalog. Unknown values are treated as
 * {@code library_pass} by the v1 codec and stay session-only. A free-pack track
 * that is already persisted is not copied into the session cache.
 */
public final class CatalogTierRouter {

    private final FreePackTrackCache freePackCache;
    private final SessionTrackCache sessionCache;

    /**
     * @param freePackCache persistent Free Music Pack cache
     * @param sessionCache  session-only Library Pass cache
     */
    public CatalogTierRouter(FreePackTrackCache freePackCache, SessionTrackCache sessionCache) {
        this.freePackCache = Objects.requireNonNull(freePackCache, "freePackCache cannot be null");
        this.sessionCache = Objects.requireNonNull(sessionCache, "sessionCache cannot be null");
    }

    /**
     * Resolves the storage tier for {@code entry}.
     *
     * @param entry  catalog entry
     * @param source catalog that produced the entry
     * @return {@link CatalogTier#FREE_PACK} or {@link CatalogTier#LIBRARY_PASS}
     */
    public CatalogTier resolveTier(CatalogTrackV1 entry, CatalogSource source) {
        Objects.requireNonNull(entry, "entry cannot be null");
        Objects.requireNonNull(source, "source cannot be null");
        if (entry.tier() == CatalogTier.FREE_PACK) {
            return CatalogTier.FREE_PACK;
        }
        if (entry.tier() == CatalogTier.LIBRARY_PASS) {
            return CatalogTier.LIBRARY_PASS;
        }
        return source == CatalogSource.FREE_PACK ? CatalogTier.FREE_PACK : CatalogTier.LIBRARY_PASS;
    }

    /**
     * Downloads {@code entry} into the cache selected by {@link #resolveTier}.
     *
     * @param entry     catalog entry
     * @param source    catalog that produced the entry
     * @param transport AIM-21 HTTP transport
     * @return playable track, or empty on failure
     */
    public CompletableFuture<Optional<LibraryTrack>> download(
            CatalogTrackV1 entry, CatalogSource source, RemoteHttpTransport transport) {
        Objects.requireNonNull(entry, "entry cannot be null");
        Objects.requireNonNull(transport, "transport cannot be null");
        CatalogTier tier = resolveTier(entry, source);
        if (tier == CatalogTier.FREE_PACK) {
            return freePackCache.download(entry, transport);
        }
        Optional<LibraryTrack> persisted = persistedFreePack(entry);
        if (persisted.isPresent()) {
            return CompletableFuture.completedFuture(persisted);
        }
        return sessionCache.download(entry, transport);
    }

    /**
     * True when a free-pack copy of this entry is already on disk.
     *
     * @param entry catalog entry
     * @return persisted free-pack copy
     */
    public Optional<LibraryTrack> persistedFreePack(CatalogTrackV1 entry) {
        Objects.requireNonNull(entry, "entry cannot be null");
        Optional<LibraryTrack> byId = freePackCache.findTrack(entry.trackId());
        if (byId.isPresent()) {
            return byId;
        }
        return freePackCache.findBySha256(entry.sha256());
    }
}
