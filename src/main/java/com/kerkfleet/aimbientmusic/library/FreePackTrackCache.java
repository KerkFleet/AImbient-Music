package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.library.CachedTrackSupport.CachedTrack;
import com.kerkfleet.aimbientmusic.remote.RemoteDownload;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;

/**
 * Persistent Free Music Pack cache at {@code config/aimbient-music/cache/free-pack/}.
 *
 * Downloaded {@code tier: free_pack} audio survives session end and client
 * restart. The cache never writes {@code tracks/} or {@code library-index.json}.
 * Disk and HTTP stay off the caller thread when {@link #download} is used.
 */
public final class FreePackTrackCache {

    /** Default YAML {@code connection.free_pack_cache_mb}. {@code 0} is unlimited. */
    public static final int DEFAULT_CACHE_MB = 0;

    private static final Logger LOGGER = LogManager.getLogger(FreePackTrackCache.class);
    private final Path cacheDirectory;
    private final Path indexFile;
    private final Clock clock;
    private final long maxCacheBytes;
    private final AtomicBoolean warnedReadOnly = new AtomicBoolean(false);
    private final Map<String, CachedTrack> tracks = new LinkedHashMap<>();
    private final Set<String> unplayable = new HashSet<>();
    private final Map<String, CompletableFuture<Optional<LibraryTrack>>> inFlight = new ConcurrentHashMap<>();
    private final CatalogDownloadRetry retry;

    private boolean writable = true;
    private String currentlyPlayingId;

    /**
     * Creates a cache with the default unlimited cap.
     *
     * @param cacheDirectory {@code cache/free-pack} directory
     */
    public FreePackTrackCache(Path cacheDirectory) {
        this(cacheDirectory, DEFAULT_CACHE_MB, Clock.systemUTC());
    }

    /**
     * Creates a cache with a megabyte cap.
     *
     * @param cacheDirectory cache directory
     * @param cacheMb        YAML {@code connection.free_pack_cache_mb}
     * @param clock          clock used for last-played timestamps
     */
    public FreePackTrackCache(Path cacheDirectory, int cacheMb, Clock clock) {
        this(cacheDirectory, cacheMb, clock, System::nanoTime);
    }

    /**
     * Creates a cache with a megabyte cap and a monotonic retry clock.
     *
     * @param cacheDirectory cache directory
     * @param cacheMb        YAML {@code connection.free_pack_cache_mb}
     * @param clock          clock used for last-played timestamps
     * @param nanoTime       monotonic nanosecond clock for retry cooldown
     */
    public FreePackTrackCache(Path cacheDirectory, int cacheMb, Clock clock, LongSupplier nanoTime) {
        this(cacheDirectory, maxCacheBytesForMb(cacheMb), clock, nanoTime);
    }

    FreePackTrackCache(Path cacheDirectory, long maxCacheBytes, Clock clock) {
        this(cacheDirectory, maxCacheBytes, clock, System::nanoTime);
    }

    FreePackTrackCache(Path cacheDirectory, long maxCacheBytes, Clock clock, LongSupplier nanoTime) {
        this.cacheDirectory = Objects.requireNonNull(cacheDirectory, "cacheDirectory")
                .toAbsolutePath()
                .normalize();
        this.indexFile = this.cacheDirectory.resolve(CachedTrackSupport.INDEX_FILE_NAME);
        this.clock = Objects.requireNonNull(clock, "clock");
        this.maxCacheBytes = Math.max(0L, maxCacheBytes);
        this.retry = new CatalogDownloadRetry(nanoTime == null ? System::nanoTime : nanoTime);
    }

    /**
     * {@code cacheMb <= 0} is unlimited. A positive value is a megabyte cap.
     */
    static long maxCacheBytesForMb(int cacheMb) {
        if (cacheMb <= 0) {
            return 0L;
        }
        return cacheMb * 1024L * 1024L;
    }

    /**
     * Default cache path under a Minecraft {@code config} directory.
     *
     * @param configDir Minecraft {@code config} directory
     * @return {@code aimbient-music/cache/free-pack}
     */
    public static Path cacheDirectory(Path configDir) {
        return CachedTrackSupport.cacheDirectory(configDir, "free-pack");
    }

    /**
     * Loads {@code index.json} and drops missing or corrupt files.
     */
    public synchronized void start() {
        writable = CachedTrackSupport.probeWritable(cacheDirectory, warnedReadOnly, true);
        tracks.clear();
        retry.clear();
        for (CachedTrack loaded : CachedTrackSupport.readIndex(cacheDirectory, indexFile)) {
            tracks.put(loaded.id, loaded);
        }
        dropCorruptOrMissing();
        persistIndex();
    }

    /**
     * True when audio and {@code index.json} can be written.
     *
     * @return writable cache
     */
    public synchronized boolean cachingEnabled() {
        return writable;
    }

    /**
     * Downloads {@code entry} through the remote transport into this cache.
     *
     * HTTP starts on the remote executor so the caller thread never sends the
     * request. SHA-256 mismatch, undecodable audio, invalid header, and HTTP
     * 404/410 mark the entry unplayable for the session. Transient network
     * failures delete any {@code .part} file and start a retry cooldown.
     *
     * @param entry     catalog entry
     * @param transport HTTP transport
     * @return playable track, or empty on failure
     */
    public CompletableFuture<Optional<LibraryTrack>> download(
            CatalogTrackV1 entry, RemoteHttpTransport transport) {
        Objects.requireNonNull(entry, "entry cannot be null");
        Objects.requireNonNull(transport, "transport cannot be null");
        synchronized (this) {
            if (unplayable.contains(entry.trackId()) || retry.coolingDown(entry.trackId())) {
                return CompletableFuture.completedFuture(Optional.empty());
            }
            Optional<LibraryTrack> existing = findTrack(entry.trackId());
            if (existing.isPresent()) {
                return CompletableFuture.completedFuture(existing);
            }
            if (!writable) {
                return CompletableFuture.completedFuture(Optional.empty());
            }
        }
        Path destination = CachedTrackSupport.trackFile(cacheDirectory, entry.trackId());
        if (destination == null) {
            markUnplayable(entry.trackId());
            return CompletableFuture.completedFuture(Optional.empty());
        }
        CompletableFuture<Optional<LibraryTrack>> pending = inFlight.get(entry.trackId());
        if (pending != null && !pending.isDone()) {
            return pending;
        }
        if (pending != null) {
            inFlight.remove(entry.trackId(), pending);
        }
        CompletableFuture<Optional<LibraryTrack>> created = new CompletableFuture<>();
        CompletableFuture<Optional<LibraryTrack>> raced = inFlight.putIfAbsent(entry.trackId(), created);
        if (raced != null) {
            return raced;
        }
        String expected = entry.sha256() == null || entry.sha256().isBlank() ? null : entry.sha256();
        try {
            transport.execute(() -> startDownload(entry, transport, destination, expected, created));
        } catch (RuntimeException ex) {
            LOGGER.debug("Could not dispatch free-pack download for {}: {}", entry.trackId(), ex.getMessage());
            retry.recordTransient(entry.trackId());
            inFlight.remove(entry.trackId(), created);
            created.complete(Optional.empty());
        }
        return created;
    }

    private void startDownload(
            CatalogTrackV1 entry,
            RemoteHttpTransport transport,
            Path destination,
            String expected,
            CompletableFuture<Optional<LibraryTrack>> created) {
        transport.download(RemoteRequest.audio(URI.create(entry.url()), expected), destination)
                .whenComplete((result, error) -> {
                    Optional<LibraryTrack> stored = Optional.empty();
                    RuntimeException failure = null;
                    try {
                        stored = finishDownload(entry, destination, result, error);
                    } catch (RuntimeException ex) {
                        failure = ex;
                    }
                    inFlight.remove(entry.trackId(), created);
                    if (failure != null) {
                        created.completeExceptionally(failure);
                    } else {
                        created.complete(stored);
                    }
                });
    }

    /**
     * Playable cached tracks. Missing files are dropped first.
     *
     * @return snapshot of playable tracks
     */
    public synchronized List<LibraryTrack> playableTracks() {
        dropCorruptOrMissing();
        List<LibraryTrack> playable = new ArrayList<>();
        for (CachedTrack track : tracks.values()) {
            if (!unplayable.contains(track.id)) {
                playable.add(CachedTrackSupport.toLibraryTrack(track));
            }
        }
        return List.copyOf(playable);
    }

    /**
     * Looks up one playable cached track.
     *
     * @param trackId catalog track id
     * @return track when present and playable
     */
    public synchronized Optional<LibraryTrack> findTrack(String trackId) {
        if (trackId == null || unplayable.contains(trackId)) {
            return Optional.empty();
        }
        CachedTrack track = tracks.get(trackId);
        if (track == null || !isPlayableFile(track)) {
            if (track != null) {
                dropTrack(track);
                persistIndex();
            }
            return Optional.empty();
        }
        return Optional.of(CachedTrackSupport.toLibraryTrack(track));
    }

    /**
     * Finds a persisted track by SHA-256.
     *
     * @param sha256 hex digest
     * @return matching track
     */
    public synchronized Optional<LibraryTrack> findBySha256(String sha256) {
        if (sha256 == null || sha256.isBlank()) {
            return Optional.empty();
        }
        dropCorruptOrMissing();
        for (CachedTrack track : tracks.values()) {
            if (CachedTrackSupport.shaMatches(sha256, track.sha256) && isPlayableFile(track)
                    && !unplayable.contains(track.id)) {
                return Optional.of(CachedTrackSupport.toLibraryTrack(track));
            }
        }
        return Optional.empty();
    }

    /**
     * True when this id or digest is already persisted.
     *
     * @param trackId catalog id
     * @param sha256  hex digest, may be blank
     * @return whether a playable copy exists
     */
    public synchronized boolean containsPersisted(String trackId, String sha256) {
        return findTrack(trackId).isPresent() || findBySha256(sha256).isPresent();
    }

    /**
     * Records a play for least-recently-played eviction.
     *
     * @param trackId catalog track id
     */
    public synchronized void recordPlayed(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return;
        }
        CachedTrack track = tracks.get(trackId);
        if (track != null) {
            track.recordPlayed(clock.millis());
        }
    }

    /**
     * Marks the track that is currently playing so it is never evicted.
     *
     * @param trackId playing id, or null to clear
     */
    public synchronized void setCurrentlyPlaying(String trackId) {
        currentlyPlayingId = trackId == null || trackId.isBlank() ? null : trackId;
    }

    /**
     * True when the entry failed download or SHA-256 this session.
     *
     * @param trackId catalog track id
     * @return unplayable flag
     */
    public synchronized boolean isUnplayable(String trackId) {
        return trackId != null && unplayable.contains(trackId);
    }

    /**
     * True while a transient failure is still inside the retry cooldown.
     *
     * @param trackId catalog track id
     * @return whether a download retry must wait
     */
    public synchronized boolean isCoolingDown(String trackId) {
        return retry.coolingDown(trackId);
    }

    synchronized long retryDelayMs(String trackId) {
        return retry.currentDelayMs(trackId);
    }

    /**
     * Marks an entry unplayable for the rest of the session.
     *
     * @param trackId catalog track id
     */
    public synchronized void markUnplayable(String trackId) {
        if (trackId != null && !trackId.isBlank()) {
            unplayable.add(trackId);
        }
    }

    /**
     * Persists last-played metadata. Files stay on disk.
     */
    public synchronized void endSession() {
        persistIndex();
        currentlyPlayingId = null;
        retry.clear();
    }

    /**
     * Cache directory used by this instance.
     *
     * @return absolute cache directory
     */
    public Path cacheDirectory() {
        return cacheDirectory;
    }

    /**
     * {@code index.json} path.
     *
     * @return index file
     */
    public Path indexFile() {
        return indexFile;
    }

    synchronized int enforceCacheCap() {
        if (maxCacheBytes <= 0L) {
            return 0;
        }
        List<CachedTrack> evictable = new ArrayList<>();
        long total = 0L;
        for (CachedTrack track : tracks.values()) {
            total += track.sizeBytes;
            if (!track.id.equals(currentlyPlayingId)) {
                evictable.add(track);
            }
        }
        evictable.sort(Comparator
                .comparingLong((CachedTrack track) -> track.lastPlayedMillis)
                .thenComparing(track -> track.id));
        int removed = 0;
        int cursor = 0;
        while (total > maxCacheBytes && cursor < evictable.size()) {
            CachedTrack victim = evictable.get(cursor++);
            dropTrack(victim);
            total -= victim.sizeBytes;
            removed++;
        }
        if (removed > 0) {
            persistIndex();
        }
        return removed;
    }

    private Optional<LibraryTrack> finishDownload(
            CatalogTrackV1 entry, Path destination, RemoteDownload result, Throwable error) {
        synchronized (this) {
            if (error != null || result == null) {
                LOGGER.debug("Free-pack download failed for {}", entry.trackId());
                CachedTrackSupport.discardDownload(destination);
                noteDownloadFailure(entry.trackId(), error);
                return Optional.empty();
            }
            try {
                if (!Files.isRegularFile(destination)) {
                    CachedTrackSupport.discardDownload(destination);
                    retry.recordTransient(entry.trackId());
                    return Optional.empty();
                }
                String digest = result.sha256() == null
                        ? CachedTrackSupport.sha256Hex(destination)
                        : result.sha256();
                if (!CachedTrackSupport.shaMatches(entry.sha256(), digest)) {
                    CachedTrackSupport.discardDownload(destination);
                    unplayable.add(entry.trackId());
                    return Optional.empty();
                }
                if (!CachedTrackSupport.readableVorbis(destination)) {
                    CachedTrackSupport.discardDownload(destination);
                    unplayable.add(entry.trackId());
                    return Optional.empty();
                }
                long duration = CachedTrackSupport.durationMillis(destination, entry);
                if (duration < 0L) {
                    CachedTrackSupport.discardDownload(destination);
                    unplayable.add(entry.trackId());
                    return Optional.empty();
                }
                CachedTrack stored = new CachedTrack(
                        entry.trackId(),
                        destination,
                        digest,
                        duration,
                        CachedTrackSupport.bucket(entry, duration),
                        CachedTrackSupport.tags(entry),
                        Files.size(destination),
                        0,
                        clock.millis());
                tracks.put(stored.id, stored);
                enforceCacheCap();
                persistIndex();
                retry.recordSuccess(entry.trackId());
                return Optional.of(CachedTrackSupport.toLibraryTrack(stored));
            } catch (IOException | RuntimeException ex) {
                LOGGER.debug("Could not store free-pack track {}: {}", entry.trackId(), ex.getMessage());
                CachedTrackSupport.discardDownload(destination);
                retry.recordTransient(entry.trackId());
                return Optional.empty();
            }
        }
    }

    private void noteDownloadFailure(String trackId, Throwable error) {
        if (CatalogDownloadFailure.quarantines(error)) {
            unplayable.add(trackId);
            return;
        }
        retry.recordTransient(trackId);
    }

    private void dropCorruptOrMissing() {
        List<CachedTrack> snapshot = new ArrayList<>(tracks.values());
        boolean changed = false;
        for (CachedTrack track : snapshot) {
            if (!isPlayableFile(track)) {
                dropTrack(track);
                changed = true;
            }
        }
        if (changed) {
            persistIndex();
        }
    }

    private boolean isPlayableFile(CachedTrack track) {
        try {
            if (!Files.isRegularFile(track.file)) {
                return false;
            }
            if (track.sha256 != null && !track.sha256.isBlank()) {
                String actual = CachedTrackSupport.sha256Hex(track.file);
                if (!CachedTrackSupport.shaMatches(track.sha256, actual)) {
                    return false;
                }
            }
            return CachedTrackSupport.durationMillis(track.file, null) >= 0L;
        } catch (IOException ex) {
            return false;
        }
    }

    private void dropTrack(CachedTrack track) {
        tracks.remove(track.id);
        CachedTrackSupport.deleteQuietly(track.file);
    }

    private void persistIndex() {
        if (!writable) {
            return;
        }
        try {
            Files.createDirectories(cacheDirectory);
            CachedTrackSupport.writeIndex(indexFile, new ArrayList<>(tracks.values()));
        } catch (IOException ex) {
            writable = false;
            CachedTrackSupport.warnOnce(warnedReadOnly, true);
        }
    }
}
