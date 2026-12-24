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
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.configuration.HostAllowlist;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.library.CachedTrackSupport.CachedTrack;
import com.kerkfleet.aimbientmusic.remote.RemoteDownload;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteRequest;

/**
 * Session-only Library Pass cache at {@code config/aimbient-music/cache/session/}.
 *
 * Files are deleted on session end. Leftovers from a crash are removed on the
 * next startup. The cache never writes {@code tracks/}, {@code library-index.json},
 * or {@code cache/free-pack/}. Disk and HTTP stay off the caller thread when
 * {@link #download} is used.
 */
public final class SessionTrackCache {

    /** Default YAML {@code connection.session_cache_mb}. */
    public static final int DEFAULT_CACHE_MB = 200;

    private static final Logger LOGGER = LogManager.getLogger(SessionTrackCache.class);
    private final Path cacheDirectory;
    private final Clock clock;
    private final long maxCacheBytes;
    private final AtomicBoolean warnedReadOnly = new AtomicBoolean(false);
    private final Map<String, CachedTrack> tracks = new LinkedHashMap<>();
    private final Set<String> unplayable = new HashSet<>();
    private final Map<String, CompletableFuture<Optional<LibraryTrack>>> inFlight = new ConcurrentHashMap<>();
    private final CatalogDownloadRetry retry;
    private final Supplier<String> bearerToken;
    private final String apiHost;

    private boolean writable = true;
    private boolean sessionOpen;
    private String currentlyPlayingId;

    /**
     * Creates a cache with the default 200 MB cap.
     *
     * @param cacheDirectory {@code cache/session} directory
     */
    public SessionTrackCache(Path cacheDirectory) {
        this(cacheDirectory, DEFAULT_CACHE_MB, Clock.systemUTC());
    }

    /**
     * Creates a cache with a megabyte cap.
     *
     * @param cacheDirectory cache directory
     * @param cacheMb        YAML {@code connection.session_cache_mb}
     * @param clock          clock used for last-played timestamps
     */
    public SessionTrackCache(Path cacheDirectory, int cacheMb, Clock clock) {
        this(cacheDirectory, cacheMb, clock, System::nanoTime);
    }

    /**
     * Creates a cache with a megabyte cap and a monotonic retry clock.
     *
     * @param cacheDirectory cache directory
     * @param cacheMb        YAML {@code connection.session_cache_mb}
     * @param clock          clock used for last-played timestamps
     * @param nanoTime       monotonic nanosecond clock for retry cooldown
     */
    public SessionTrackCache(Path cacheDirectory, int cacheMb, Clock clock, LongSupplier nanoTime) {
        this(cacheDirectory, cacheMb, clock, nanoTime, () -> "", HostAllowlist.API_HOST);
    }

    /**
     * Creates a cache that can authorize API-host Library Pass downloads.
     *
     * {@code Authorization} is attached only when the download URL host matches
     * {@code apiHost}. CDN hosts never receive the token.
     *
     * @param cacheDirectory cache directory
     * @param cacheMb        YAML {@code connection.session_cache_mb}
     * @param clock          clock used for last-played timestamps
     * @param nanoTime       monotonic nanosecond clock for retry cooldown
     * @param bearerToken    hosted account token source, or blank
     * @param apiHost        hosted API host that may receive the token
     */
    public SessionTrackCache(
            Path cacheDirectory,
            int cacheMb,
            Clock clock,
            LongSupplier nanoTime,
            Supplier<String> bearerToken,
            String apiHost) {
        this(
                cacheDirectory,
                Math.max(1, cacheMb) * 1024L * 1024L,
                clock,
                nanoTime,
                bearerToken,
                apiHost);
    }

    SessionTrackCache(Path cacheDirectory, long maxCacheBytes, Clock clock) {
        this(cacheDirectory, maxCacheBytes, clock, System::nanoTime);
    }

    SessionTrackCache(Path cacheDirectory, long maxCacheBytes, Clock clock, LongSupplier nanoTime) {
        this(cacheDirectory, maxCacheBytes, clock, nanoTime, () -> "", HostAllowlist.API_HOST);
    }

    SessionTrackCache(
            Path cacheDirectory,
            long maxCacheBytes,
            Clock clock,
            LongSupplier nanoTime,
            Supplier<String> bearerToken,
            String apiHost) {
        this.cacheDirectory = Objects.requireNonNull(cacheDirectory, "cacheDirectory")
                .toAbsolutePath()
                .normalize();
        this.clock = Objects.requireNonNull(clock, "clock");
        this.maxCacheBytes = Math.max(0L, maxCacheBytes);
        this.retry = new CatalogDownloadRetry(nanoTime == null ? System::nanoTime : nanoTime);
        this.bearerToken = bearerToken == null ? () -> "" : bearerToken;
        this.apiHost = apiHost == null || apiHost.isBlank()
                ? HostAllowlist.API_HOST
                : AsciiText.lower(apiHost);
    }

    /**
     * Default cache path under a Minecraft {@code config} directory.
     *
     * @param configDir Minecraft {@code config} directory
     * @return {@code aimbient-music/cache/session}
     */
    public static Path cacheDirectory(Path configDir) {
        return CachedTrackSupport.cacheDirectory(configDir, "session");
    }

    /**
     * Deletes leftover session files from a previous crash, then opens a session.
     */
    public synchronized void start() {
        writable = CachedTrackSupport.probeWritable(cacheDirectory, warnedReadOnly, false);
        CachedTrackSupport.deleteContents(cacheDirectory);
        tracks.clear();
        unplayable.clear();
        retry.clear();
        currentlyPlayingId = null;
        sessionOpen = true;
    }

    /**
     * True when session audio can be written.
     *
     * @return writable cache
     */
    public synchronized boolean cachingEnabled() {
        return writable;
    }

    /**
     * Downloads {@code entry} through the remote transport into this session cache.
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
            if (!sessionOpen
                    || unplayable.contains(entry.trackId())
                    || retry.coolingDown(entry.trackId())) {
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
            LOGGER.debug("Could not dispatch session download for {}: {}", entry.trackId(), ex.getMessage());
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
        transport.download(audioRequest(URI.create(entry.url()), expected), destination)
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
     * Playable session tracks. Missing or corrupt files are marked unplayable.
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
     * Looks up one playable session track.
     *
     * @param trackId catalog track id
     * @return track when present and playable
     */
    public synchronized Optional<LibraryTrack> findTrack(String trackId) {
        if (trackId == null || unplayable.contains(trackId)) {
            return Optional.empty();
        }
        CachedTrack track = tracks.get(trackId);
        if (track == null) {
            return Optional.empty();
        }
        if (!isPlayableFile(track)) {
            dropTrack(track);
            unplayable.add(trackId);
            return Optional.empty();
        }
        return Optional.of(CachedTrackSupport.toLibraryTrack(track));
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
     * Deletes every session file. Library Pass audio is never kept after exit.
     */
    public synchronized void endSession() {
        sessionOpen = false;
        currentlyPlayingId = null;
        tracks.clear();
        retry.clear();
        CachedTrackSupport.deleteContents(cacheDirectory);
    }

    /**
     * Cache directory used by this instance.
     *
     * @return absolute cache directory
     */
    public Path cacheDirectory() {
        return cacheDirectory;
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
        return removed;
    }

    private Optional<LibraryTrack> finishDownload(
            CatalogTrackV1 entry, Path destination, RemoteDownload result, Throwable error) {
        synchronized (this) {
            if (!sessionOpen) {
                CachedTrackSupport.deleteQuietly(destination);
                return Optional.empty();
            }
            if (error != null || result == null) {
                LOGGER.debug("Session download failed for {}", entry.trackId());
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
                retry.recordSuccess(entry.trackId());
                return Optional.of(CachedTrackSupport.toLibraryTrack(stored));
            } catch (IOException | RuntimeException ex) {
                LOGGER.debug("Could not store session track {}: {}", entry.trackId(), ex.getMessage());
                CachedTrackSupport.discardDownload(destination);
                retry.recordTransient(entry.trackId());
                return Optional.empty();
            }
        }
    }

    private RemoteRequest audioRequest(URI uri, String expected) {
        RemoteRequest request = RemoteRequest.audio(uri, expected);
        String token = apiHostBearer(uri);
        return token == null ? request : request.withBearerToken(token);
    }

    /**
     * Bearer token for an API-host Library Pass download, or null when the
     * request must stay unauthenticated. CDN hosts never receive the token.
     *
     * @param uri download URL
     * @return token, or null
     */
    private String apiHostBearer(URI uri) {
        if (uri == null || uri.getHost() == null) {
            return null;
        }
        String host = AsciiText.lower(uri.getHost());
        if (HostAllowlist.CDN_HOST.equals(host) || !apiHost.equals(host)) {
            return null;
        }
        String token = bearerToken.get();
        return token == null || token.isBlank() ? null : token;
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
        for (CachedTrack track : snapshot) {
            if (!isPlayableFile(track)) {
                dropTrack(track);
                unplayable.add(track.id);
            }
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
}
