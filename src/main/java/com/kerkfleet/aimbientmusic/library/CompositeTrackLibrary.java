package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTier;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.select.RecencyHistory;
import com.kerkfleet.aimbientmusic.library.select.TrackSelector;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Combined library over local tracks, persisted free-pack audio, session cache,
 * and in-memory catalog candidates.
 *
 * {@link #select(TrackRequest)} scores the union with {@link TrackSelector} and
 * never waits on network or downloads. A chosen remote {@code .ogg} starts one
 * download on the remote executor. While that download is pending, the best
 * already-on-disk candidate is returned, or empty when none exists. A missing
 * placeholder file is never returned as a playable match. Transient download
 * failures skip the catalog entry until its retry cooldown elapses.
 */
public final class CompositeTrackLibrary implements TrackLibraryPort, AutoCloseable {

    static final Path PLACEHOLDER_ROOT = Path.of("aimbient-catalog-placeholder");

    private static final Logger LOGGER = LogManager.getLogger(CompositeTrackLibrary.class);

    private final LocalTrackLibrary local;
    private final FreePackTrackCache freePack;
    private final SessionTrackCache session;
    private final CatalogTierRouter router;
    private final RemoteHttpTransport transport;
    private final TrackSelector selector;
    private final RecencyHistory recencyHistory;
    private final Map<String, CatalogCandidate> catalog = new LinkedHashMap<>();
    private final Set<String> unplayable = new HashSet<>();
    private FlaggedTrackIndex flaggedTracks = new FlaggedTrackIndex();
    private boolean lastSelectAllMatchingFlagged;
    private final Map<String, String> localDigests = new LinkedHashMap<>();
    private final Map<String, CompletableFuture<Optional<LibraryTrack>>> inFlight =
            new ConcurrentHashMap<>();

    /**
     * Creates a composite library with default selector settings.
     *
     * @param local     local {@code tracks/} library
     * @param freePack  persistent Free Music Pack cache
     * @param session   session-only Library Pass cache
     * @param transport remote HTTP transport used for chosen downloads
     * @param random    injected RNG so tests can fix the seed
     */
    public CompositeTrackLibrary(
            LocalTrackLibrary local,
            FreePackTrackCache freePack,
            SessionTrackCache session,
            RemoteHttpTransport transport,
            Random random) {
        this.local = Objects.requireNonNull(local, "local cannot be null");
        this.freePack = Objects.requireNonNull(freePack, "freePack cannot be null");
        this.session = Objects.requireNonNull(session, "session cannot be null");
        this.transport = Objects.requireNonNull(transport, "transport cannot be null");
        this.router = new CatalogTierRouter(this.freePack, this.session);
        this.selector = new TrackSelector(Objects.requireNonNull(random, "random cannot be null"));
        this.recencyHistory = new RecencyHistory();
    }

    /**
     * Starts both caches and hashes local {@code tracks/} files for later
     * {@code sha256} matching. Call after the local library has scanned.
     */
    public synchronized void start() {
        freePack.start();
        session.start();
        refreshLocalDigests();
    }

    /**
     * True when a local, free-pack, or session file can play without a download.
     *
     * @return whether an on-disk playable track exists
     */
    public synchronized boolean hasOnDiskPlayable() {
        for (LibraryTrack track : local.indexedTracks()) {
            if (usableOnDisk(track)) {
                return true;
            }
        }
        for (LibraryTrack track : freePack.playableTracks()) {
            if (usableOnDisk(track) && !unplayable.contains(track.id())) {
                return true;
            }
        }
        for (LibraryTrack track : session.playableTracks()) {
            if (usableOnDisk(track) && !unplayable.contains(track.id())) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when a catalog candidate can still be downloaded this session.
     *
     * @return whether remote catalog entries remain
     */
    public synchronized boolean hasCatalogCandidates() {
        for (CatalogCandidate candidate : catalog.values()) {
            String id = candidate.entry.trackId();
            if (!unplayable.contains(id)
                    && !freePack.isUnplayable(id)
                    && !session.isUnplayable(id)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Persists the free-pack index and drops session-only Library Pass files.
     */
    public synchronized void endSession() {
        for (CompletableFuture<Optional<LibraryTrack>> future : inFlight.values()) {
            future.cancel(true);
        }
        inFlight.clear();
        freePack.endSession();
        session.endSession();
        local.endSession();
    }

    /**
     * Restarts caches after a world join. Local scanners restart with the library.
     */
    public synchronized void startSession() {
        local.start();
        start();
    }

    @Override
    public void close() {
        endSession();
        local.close();
    }

    /**
     * Replaces in-memory catalog candidates from one catalog source.
     *
     * @param source  catalog that produced the entries
     * @param entries catalog tracks; null is treated as empty
     */
    public synchronized void replaceCatalog(CatalogSource source, List<CatalogTrackV1> entries) {
        Objects.requireNonNull(source, "source cannot be null");
        catalog.entrySet().removeIf(row -> row.getValue().source == source);
        if (entries == null) {
            return;
        }
        for (CatalogTrackV1 entry : entries) {
            if (entry == null || entry.trackId() == null || entry.trackId().isBlank()) {
                continue;
            }
            if (entry.url() == null || entry.url().isBlank()) {
                continue;
            }
            catalog.put(entry.trackId(), new CatalogCandidate(entry, source));
        }
    }

    /**
     * Hashes current local tracks so a later free-pack download can prefer the
     * {@code tracks/} copy when {@code sha256} matches.
     */
    public synchronized void refreshLocalDigests() {
        localDigests.clear();
        for (LibraryTrack track : local.indexedTracks()) {
            local.sha256Of(track.id()).ifPresent(digest -> localDigests.put(track.id(), digest));
        }
    }

    /**
     * True while at least one chosen remote download is still running.
     *
     * @return in-flight download state
     */
    public boolean downloadsInFlight() {
        return !inFlight.isEmpty();
    }

    /**
     * Waits until in-flight downloads finish. Tests use this after {@code select}.
     *
     * @param timeout timeout value
     * @param unit    timeout unit
     * @return true when every download finished in time
     */
    public boolean awaitDownloads(long timeout, TimeUnit unit) {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (!inFlight.isEmpty()) {
            if (System.nanoTime() >= deadline) {
                return false;
            }
            List<CompletableFuture<Optional<LibraryTrack>>> pending = new ArrayList<>(inFlight.values());
            for (CompletableFuture<Optional<LibraryTrack>> future : pending) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0L) {
                    return false;
                }
                try {
                    future.orTimeout(remaining, TimeUnit.NANOSECONDS).join();
                } catch (RuntimeException ex) {
                    LOGGER.debug("Download wait ended: {}", ex.getMessage());
                }
            }
        }
        return true;
    }

    /**
     * Selector used for the combined candidate union.
     *
     * @return selector
     */
    TrackSelector selector() {
        return selector;
    }

    /**
     * Snapshot of composite recency history, oldest first.
     *
     * @return play order
     */
    synchronized List<String> recencyHistory() {
        return recencyHistory.snapshot();
    }

    @Override
    public synchronized void setFlaggedTracks(FlaggedTrackIndex index) {
        this.flaggedTracks = index == null ? new FlaggedTrackIndex() : index;
    }

    /**
     * True when {@code trackId} is a catalog candidate, free-pack cache entry,
     * or Library Pass session-cache entry.
     *
     * @param trackId library track id
     * @return catalog or cache origin
     */
    public synchronized boolean catalogOrCacheOwns(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return false;
        }
        if (catalog.containsKey(trackId)) {
            return true;
        }
        if (freePack.findTrack(trackId).isPresent()) {
            return true;
        }
        return session.findTrack(trackId).isPresent();
    }

    @Override
    public synchronized Optional<String> sha256Of(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return Optional.empty();
        }
        refreshLocalDigestsIfNeeded();
        String local = localDigests.get(trackId);
        if (local != null && !local.isBlank()) {
            return Optional.of(local);
        }
        Optional<LibraryTrack> cached = freePack.findTrack(trackId);
        if (cached.isEmpty()) {
            cached = session.findTrack(trackId);
        }
        if (cached.isPresent()) {
            String digest = digestOf(cached.get());
            return digest.isBlank() ? Optional.empty() : Optional.of(digest);
        }
        CatalogCandidate candidate = catalog.get(trackId);
        if (candidate != null && candidate.entry.sha256() != null
                && !candidate.entry.sha256().isBlank()) {
            return Optional.of(candidate.entry.sha256());
        }
        return Optional.empty();
    }

    @Override
    public synchronized boolean lastSelectAllMatchingFlagged() {
        return lastSelectAllMatchingFlagged;
    }

    @Override
    public synchronized Optional<LibraryTrack> select(TrackRequest request) {
        Objects.requireNonNull(request, "request");
        lastSelectAllMatchingFlagged = false;
        List<LibraryTrack> union = buildUnion();
        Optional<LibraryTrack> chosen = selector.select(request, union, recencyHistory);
        if (chosen.isEmpty()) {
            lastSelectAllMatchingFlagged = matchingCandidatesAllFlagged(request);
            return Optional.empty();
        }
        LibraryTrack match = chosen.get();
        if (isPlayableOnDisk(match)) {
            return Optional.of(match);
        }
        startChosenDownload(match.id());
        Optional<LibraryTrack> onDisk = bestOnDisk(request, union);
        if (onDisk.isEmpty()) {
            selector.noteNoMatch();
        }
        return onDisk;
    }

    @Override
    public synchronized OptionalInt lastSelectionRung() {
        return selector.lastSelectionRung();
    }

    @Override
    public synchronized void recordPlayed(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return;
        }
        recencyHistory.record(trackId);
        if (ownsLocal(trackId)) {
            local.recordPlayed(trackId);
            return;
        }
        if (freePack.findTrack(trackId).isPresent()) {
            freePack.recordPlayed(trackId);
            return;
        }
        if (session.findTrack(trackId).isPresent()) {
            session.recordPlayed(trackId);
        }
    }

    @Override
    public synchronized void markUnplayable(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return;
        }
        unplayable.add(trackId);
        if (ownsLocal(trackId)) {
            local.markUnplayable(trackId);
            return;
        }
        if (freePack.findTrack(trackId).isPresent() || freePack.isUnplayable(trackId)) {
            freePack.markUnplayable(trackId);
            return;
        }
        if (session.findTrack(trackId).isPresent() || session.isUnplayable(trackId)) {
            session.markUnplayable(trackId);
            return;
        }
        CatalogCandidate candidate = catalog.get(trackId);
        if (candidate != null) {
            if (router.resolveTier(candidate.entry, candidate.source) == CatalogTier.FREE_PACK) {
                freePack.markUnplayable(trackId);
            } else {
                session.markUnplayable(trackId);
            }
        }
    }

    private List<LibraryTrack> buildUnion() {
        refreshLocalDigestsIfNeeded();
        Map<String, LibraryTrack> byId = new LinkedHashMap<>();
        Set<String> localShas = new HashSet<>(localDigests.values());
        for (LibraryTrack track : local.indexedTracks()) {
            if (usableOnDisk(track) && !flagged(track)) {
                byId.put(track.id(), track);
            }
        }
        for (LibraryTrack track : freePack.playableTracks()) {
            if (unplayable.contains(track.id()) || byId.containsKey(track.id()) || flagged(track)) {
                continue;
            }
            if (shaOwnedByLocal(track, localShas)) {
                continue;
            }
            if (usableOnDisk(track)) {
                byId.put(track.id(), track);
            }
        }
        for (LibraryTrack track : session.playableTracks()) {
            if (unplayable.contains(track.id()) || byId.containsKey(track.id()) || flagged(track)) {
                continue;
            }
            if (shaOwnedByLocal(track, localShas) || shaOwnedByFreePack(track)) {
                continue;
            }
            if (usableOnDisk(track)) {
                byId.put(track.id(), track);
            }
        }
        for (CatalogCandidate candidate : catalog.values()) {
            CatalogTrackV1 entry = candidate.entry;
            String id = entry.trackId();
            if (unplayable.contains(id) || byId.containsKey(id)
                    || flaggedTracks.excludes(id, entry.sha256())) {
                continue;
            }
            if (freePack.isUnplayable(id) || session.isUnplayable(id)) {
                continue;
            }
            if (coolingDown(id, candidate)) {
                continue;
            }
            if (localHasSha(entry.sha256()) || freePack.containsPersisted(id, entry.sha256())) {
                continue;
            }
            if (session.findTrack(id).isPresent()) {
                continue;
            }
            byId.put(id, placeholder(entry));
        }
        return new ArrayList<>(byId.values());
    }

    private Optional<LibraryTrack> bestOnDisk(TrackRequest request, List<LibraryTrack> union) {
        List<LibraryTrack> onDisk = new ArrayList<>();
        for (LibraryTrack track : union) {
            if (isPlayableOnDisk(track)) {
                onDisk.add(track);
            }
        }
        if (onDisk.isEmpty()) {
            return Optional.empty();
        }
        Optional<LibraryTrack> best = selector.select(request, onDisk, recencyHistory);
        if (best.isPresent() && isPlayableOnDisk(best.get())) {
            return best;
        }
        return Optional.empty();
    }

    private void startChosenDownload(String trackId) {
        CatalogCandidate candidate = catalog.get(trackId);
        if (candidate == null || unplayable.contains(trackId) || coolingDown(trackId, candidate)) {
            return;
        }
        CompletableFuture<Optional<LibraryTrack>> existing = inFlight.get(trackId);
        if (existing != null && !existing.isDone()) {
            return;
        }
        if (existing != null) {
            inFlight.remove(trackId, existing);
        }
        CatalogTrackV1 entry = candidate.entry;
        if (localHasSha(entry.sha256())) {
            return;
        }
        CompletableFuture<Optional<LibraryTrack>> download =
                router.download(entry, candidate.source, transport);
        CompletableFuture<Optional<LibraryTrack>> raced = inFlight.putIfAbsent(trackId, download);
        if (raced != null) {
            return;
        }
        download.whenComplete((stored, error) -> finishDownload(trackId, stored, error));
    }

    private void finishDownload(
            String trackId, Optional<LibraryTrack> stored, Throwable error) {
        try {
            synchronized (this) {
                if (error != null || stored == null || stored.isEmpty()) {
                    if (quarantinedDownload(trackId, error)) {
                        unplayable.add(trackId);
                    }
                    return;
                }
                LibraryTrack landed = stored.get();
                if (!isPlayableOnDisk(landed)) {
                    unplayable.add(trackId);
                    return;
                }
                Optional<LibraryTrack> localCopy = localCopyForSha(digestOf(landed));
                if (localCopy.isPresent()) {
                    LOGGER.debug("Preferring tracks/ copy for {} after sha256 match", trackId);
                }
            }
        } finally {
            inFlight.remove(trackId);
        }
    }

    private boolean quarantinedDownload(String trackId, Throwable error) {
        if (freePack.isUnplayable(trackId) || session.isUnplayable(trackId)) {
            return true;
        }
        return CatalogDownloadFailure.quarantines(error);
    }

    private boolean coolingDown(String trackId, CatalogCandidate candidate) {
        if (candidate == null) {
            return freePack.isCoolingDown(trackId) || session.isCoolingDown(trackId);
        }
        if (router.resolveTier(candidate.entry, candidate.source) == CatalogTier.FREE_PACK) {
            return freePack.isCoolingDown(trackId);
        }
        return session.isCoolingDown(trackId);
    }

    private Optional<LibraryTrack> localCopyForSha(String sha256) {
        if (sha256 == null || sha256.isBlank()) {
            return Optional.empty();
        }
        for (Map.Entry<String, String> row : localDigests.entrySet()) {
            if (CachedTrackSupport.shaMatches(sha256, row.getValue())) {
                return local.findTrack(row.getKey());
            }
        }
        return Optional.empty();
    }

    private String digestOf(LibraryTrack track) {
        if (track == null) {
            return "";
        }
        if (track.id() != null) {
            String cached = localDigests.get(track.id());
            if (cached != null && !cached.isBlank()) {
                return cached;
            }
            Optional<String> localDigest = local.sha256Of(track.id());
            if (localDigest.isPresent()) {
                return localDigest.get();
            }
        }
        if (track.file() == null || !Files.isRegularFile(track.file())) {
            return "";
        }
        try {
            return CachedTrackSupport.sha256Hex(track.file());
        } catch (IOException ex) {
            LOGGER.debug("Could not hash downloaded track {}: {}", track.id(), ex.getMessage());
            return "";
        }
    }

    private boolean shaOwnedByLocal(LibraryTrack track, Set<String> localShas) {
        CatalogCandidate candidate = catalog.get(track.id());
        if (candidate != null && localHasSha(candidate.entry.sha256())) {
            return true;
        }
        String digest = digestOf(track);
        if (digest.isBlank()) {
            return false;
        }
        for (String localSha : localShas) {
            if (CachedTrackSupport.shaMatches(digest, localSha)) {
                return true;
            }
        }
        return false;
    }

    private boolean shaOwnedByFreePack(LibraryTrack track) {
        CatalogCandidate candidate = catalog.get(track.id());
        if (candidate != null && freePack.containsPersisted(track.id(), candidate.entry.sha256())) {
            return true;
        }
        String digest = digestOf(track);
        return !digest.isBlank() && freePack.findBySha256(digest).isPresent();
    }

    private boolean localHasSha(String sha256) {
        if (sha256 == null || sha256.isBlank()) {
            return false;
        }
        for (String localSha : localDigests.values()) {
            if (CachedTrackSupport.shaMatches(sha256, localSha)) {
                return true;
            }
        }
        return false;
    }

    private void refreshLocalDigestsIfNeeded() {
        Set<String> current = new HashSet<>();
        for (LibraryTrack track : local.indexedTracks()) {
            current.add(track.id());
        }
        if (!current.equals(localDigests.keySet())) {
            refreshLocalDigests();
        }
    }

    private boolean ownsLocal(String trackId) {
        return local.findTrack(trackId).isPresent();
    }

    private boolean flagged(LibraryTrack track) {
        if (flaggedTracks.isEmpty()) {
            return false;
        }
        return flaggedTracks.excludes(track, digestOf(track));
    }

    private boolean matchingCandidatesAllFlagged(TrackRequest request) {
        if (flaggedTracks.isEmpty()) {
            return false;
        }
        List<LibraryTrack> includingFlagged = buildUnionIncludingFlagged();
        return selector.hasEligibleMatch(request, includingFlagged, recencyHistory);
    }

    private List<LibraryTrack> buildUnionIncludingFlagged() {
        FlaggedTrackIndex current = flaggedTracks;
        flaggedTracks = new FlaggedTrackIndex();
        try {
            return buildUnion();
        } finally {
            flaggedTracks = current;
        }
    }

    private static boolean usableOnDisk(LibraryTrack track) {
        return track != null
                && track.id() != null
                && !track.id().isBlank()
                && isPlayableOnDisk(track);
    }

    private static boolean isPlayableOnDisk(LibraryTrack track) {
        return track != null
                && track.file() != null
                && !isPlaceholder(track.file())
                && Files.isRegularFile(track.file());
    }

    static boolean isPlaceholder(Path file) {
        return file != null && file.startsWith(PLACEHOLDER_ROOT);
    }

    private static LibraryTrack placeholder(CatalogTrackV1 entry) {
        long duration = Math.max(0L, Math.round(entry.durationSec() * 1000.0d));
        TrackLengthBucket bucket = entry.lengthBucket();
        if (bucket == null) {
            bucket = TrackBuckets.fromDuration(duration);
        }
        return new LibraryTrack(
                entry.trackId(),
                PLACEHOLDER_ROOT.resolve(safePlaceholderName(entry.trackId())),
                duration,
                bucket,
                CachedTrackSupport.tags(entry),
                false,
                false);
    }

    private static String safePlaceholderName(String trackId) {
        String fileName = CachedTrackSupport.safeFileName(trackId);
        return fileName == null ? "unknown.ogg" : fileName;
    }

    private static final class CatalogCandidate {
        private final CatalogTrackV1 entry;
        private final CatalogSource source;

        private CatalogCandidate(CatalogTrackV1 entry, CatalogSource source) {
            this.entry = entry;
            this.source = source;
        }
    }
}
