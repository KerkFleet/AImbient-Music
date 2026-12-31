package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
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
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.select.RecencyHistory;
import com.kerkfleet.aimbientmusic.library.select.TrackSelector;

/**
 * Local track library with an in-memory JSON index, folder import, and cache cap.
 *
 * Startup scan and incremental file checks run off the caller thread when
 * {@link #start()} is used. {@link #select(TrackRequest)} and
 * {@link #recordPlayed(String)} never write the tracks directory. Selection
 * uses {@link TrackSelector} against the in-memory index.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class LocalTrackLibrary implements TrackLibraryPort, AutoCloseable {

    /** Default YAML {@code library.max_cache_mb}. */
    public static final int DEFAULT_MAX_CACHE_MB = 500;

    static final long INCREMENTAL_SCAN_SECONDS = 60L;

    private static final Logger LOGGER = LogManager.getLogger(LocalTrackLibrary.class);

    private final Path tracksDirectory;
    private final TrackIndex index;
    private final LibraryScanner scanner;
    private final Clock clock;
    private final long maxCacheBytes;
    private final boolean backgroundScan;
    private final Set<String> unplayable = new HashSet<>();
    private FlaggedTrackIndex flaggedTracks = new FlaggedTrackIndex();
    private boolean lastSelectAllMatchingFlagged;
    private final RecencyHistory recencyHistory;
    private final TrackSelector selector;

    private ExecutorService scanExecutor;
    private ScheduledExecutorService incrementalExecutor;
    private volatile boolean started;
    private volatile String lastDiskIoThread = "";
    private int indexWriteCount;
    private volatile boolean closed;
    private boolean sessionPersisted;

    /**
     * Creates a library with the default 500 MB cache cap.
     *
     * @param tracksDirectory existing {@code config/aimbient-music/tracks/} directory
     */
    public LocalTrackLibrary(Path tracksDirectory) {
        this(tracksDirectory, DEFAULT_MAX_CACHE_MB);
    }

    /**
     * Creates a library with a cache cap in megabytes.
     *
     * @param tracksDirectory tracks directory
     * @param maxCacheMb YAML {@code library.max_cache_mb}
     */
    public LocalTrackLibrary(Path tracksDirectory, int maxCacheMb) {
        this(tracksDirectory, Math.max(0, maxCacheMb) * 1024L * 1024L, Clock.systemUTC(), true);
    }

    LocalTrackLibrary(Path tracksDirectory, long maxCacheBytes, Clock clock, boolean backgroundScan) {
        this(tracksDirectory, maxCacheBytes, clock, backgroundScan, new Random());
    }

    LocalTrackLibrary(
            Path tracksDirectory,
            long maxCacheBytes,
            Clock clock,
            boolean backgroundScan,
            Random random) {
        this(tracksDirectory, maxCacheBytes, clock, backgroundScan, random,
                TrackSelector.DEFAULT_TOP_K, TrackSelector.DEFAULT_RECENCY_N);
    }

    LocalTrackLibrary(
            Path tracksDirectory,
            long maxCacheBytes,
            Clock clock,
            boolean backgroundScan,
            Random random,
            int topK,
            int recencyN) {
        this.tracksDirectory = Objects.requireNonNull(tracksDirectory, "tracksDirectory")
                .toAbsolutePath()
                .normalize();
        this.index = new TrackIndex(this.tracksDirectory);
        this.scanner = new LibraryScanner(this.tracksDirectory);
        this.clock = Objects.requireNonNull(clock, "clock");
        this.maxCacheBytes = Math.max(0L, maxCacheBytes);
        this.backgroundScan = backgroundScan;
        this.recencyHistory = new RecencyHistory();
        this.selector = new TrackSelector(
                Objects.requireNonNull(random, "random"),
                topK,
                recencyN);
    }

    /**
     * Starts the background startup scan and the 60 s incremental check.
     *
     * @return future that completes when the first scan finishes
     */
    public synchronized CompletableFuture<Void> start() {
        if (closed || started) {
            return CompletableFuture.completedFuture(null);
        }
        started = true;
        sessionPersisted = false;
        if (!backgroundScan) {
            scanNow();
            return CompletableFuture.completedFuture(null);
        }
        scanExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "aimbient-library-scan");
            thread.setDaemon(true);
            return thread;
        });
        incrementalExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "aimbient-library-incremental");
            thread.setDaemon(true);
            return thread;
        });
        CompletableFuture<Void> firstScan = CompletableFuture.runAsync(this::scanInBackground, scanExecutor);
        incrementalExecutor.scheduleAtFixedRate(
                this::scanIncremental,
                INCREMENTAL_SCAN_SECONDS,
                INCREMENTAL_SCAN_SECONDS,
                TimeUnit.SECONDS);
        return firstScan;
    }

    /**
     * Builds or loads the index on the calling thread. Tests use this instead of
     * waiting on the background executor.
     */
    public synchronized void scanNow() {
        if (closed) {
            return;
        }
        recordDiskIo();
        refreshWritable();
        boolean loaded = false;
        try {
            loaded = index.loadIfPresent();
        } catch (TrackIndex.CorruptIndexException ex) {
            LOGGER.warn("Library index is corrupt; rebuilding from files: {}", ex.getMessage());
            loaded = false;
        }
        if (loaded) {
            applyIncrementalChanges();
        } else {
            boolean migrate = hasPropertiesSidecars();
            index.replaceAll(scanner.scanAll(migrate));
        }
        enforceCacheCap();
        prepareIndexedLoudness();
        if (index.save()) {
            indexWriteCount++;
        }
    }

    /**
     * Picks up added, removed, or changed files by size and modified time.
     */
    public synchronized void scanIncremental() {
        if (closed || (backgroundScan && !started)) {
            return;
        }
        recordDiskIo();
        refreshWritable();
        applyIncrementalChanges();
        enforceCacheCap();
        prepareIndexedLoudness();
        if (index.save()) {
            indexWriteCount++;
        }
    }

    /**
     * Returns indexed tracks. Empty when the library has no playable files.
     *
     * @return snapshot of indexed tracks
     */
    public synchronized List<LibraryTrack> indexedTracks() {
        List<LibraryTrack> tracks = new ArrayList<>();
        for (IndexedTrack track : index.snapshot()) {
            if (!unplayable.contains(track.id())) {
                tracks.add(track.toLibraryTrack());
            }
        }
        return List.copyOf(tracks);
    }

    /**
     * Looks up one indexed track by id.
     *
     * @param trackId track id
     * @return the track when present
     */
    public synchronized Optional<LibraryTrack> findTrack(String trackId) {
        return index.get(trackId).map(IndexedTrack::toLibraryTrack);
    }

    /**
     * Marks a cached track as remote or pinned. Spec 3 uses this when downloads land.
     *
     * @param trackId track id
     * @param local true for user-provided tracks that must never be evicted
     * @param pinned true when the track is pinned
     */
    public synchronized void setCacheFlags(String trackId, boolean local, boolean pinned) {
        index.get(trackId).ifPresent(track -> index.put(track.withCacheFlags(local, pinned)));
    }

    /**
     * Persists play counts and shuts down background scanners.
     *
     * A later {@link #endSession()} writes again only after {@link #start()}.
     */
    public void endSession() {
        ExecutorService scan;
        ScheduledExecutorService incremental;
        synchronized (this) {
            recordDiskIo();
            if (!sessionPersisted) {
                if (index.save()) {
                    indexWriteCount++;
                }
                sessionPersisted = true;
            }
            started = false;
            scan = scanExecutor;
            incremental = incrementalExecutor;
            scanExecutor = null;
            incrementalExecutor = null;
            if (incremental != null) {
                incremental.shutdownNow();
            }
            if (scan != null) {
                scan.shutdownNow();
            }
        }
        awaitStopped(incremental);
        awaitStopped(scan);
    }

    /**
     * True while the background startup or incremental scanners are running.
     *
     * @return whether scanners are active
     */
    public boolean scannersRunning() {
        return started;
    }

    /**
     * Cache cap in megabytes, derived from the constructor value.
     *
     * @return configured cache cap in MB
     */
    public int maxCacheMb() {
        return (int) (maxCacheBytes / (1024L * 1024L));
    }

    /**
     * Thread that last scanned or saved the index. Tests use this to prove
     * tick-thread work stays off disk.
     *
     * @return last disk I/O thread name, or empty when none has run
     */
    public String lastDiskIoThread() {
        return lastDiskIoThread;
    }

    /**
     * Number of successful {@code library-index.json} writes.
     *
     * @return write count
     */
    public synchronized int indexWriteCount() {
        return indexWriteCount;
    }

    @Override
    public synchronized Optional<LibraryTrack> select(TrackRequest request) {
        Objects.requireNonNull(request, "request");
        lastSelectAllMatchingFlagged = false;
        List<LibraryTrack> open = selectableTracks();
        Optional<LibraryTrack> chosen = selector.select(request, open, recencyHistory);
        if (chosen.isEmpty() && !flaggedTracks.isEmpty()) {
            lastSelectAllMatchingFlagged = selector.hasEligibleMatch(
                    request, indexedTracks(), recencyHistory);
        }
        return chosen;
    }

    @Override
    public synchronized void setFlaggedTracks(FlaggedTrackIndex index) {
        this.flaggedTracks = index == null ? new FlaggedTrackIndex() : index;
    }

    @Override
    public synchronized Optional<String> sha256Of(String trackId) {
        return findTrack(trackId).flatMap(track -> {
            if (track.file() == null || !Files.isRegularFile(track.file())) {
                return Optional.empty();
            }
            try {
                return Optional.of(CachedTrackSupport.sha256Hex(track.file()));
            } catch (IOException ex) {
                LOGGER.debug("Could not hash local track {}: {}", trackId, ex.getMessage());
                return Optional.empty();
            }
        });
    }

    @Override
    public synchronized boolean lastSelectAllMatchingFlagged() {
        return lastSelectAllMatchingFlagged;
    }

    private List<LibraryTrack> selectableTracks() {
        List<LibraryTrack> open = new ArrayList<>();
        for (LibraryTrack track : indexedTracks()) {
            if (!flaggedTracks.excludes(track, digestOf(track))) {
                open.add(track);
            }
        }
        return open;
    }

    private String digestOf(LibraryTrack track) {
        if (track == null || track.file() == null || !Files.isRegularFile(track.file())) {
            return "";
        }
        try {
            return CachedTrackSupport.sha256Hex(track.file());
        } catch (IOException ex) {
            LOGGER.debug("Could not hash local track {}: {}", track.id(), ex.getMessage());
            return "";
        }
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
        index.get(trackId).ifPresent(track -> {
            track.recordPlayed(clock.millis());
            recencyHistory.record(trackId);
        });
    }

    @Override
    public synchronized void markUnplayable(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return;
        }
        unplayable.add(trackId);
    }

    /**
     * Evicts least-recently-played cached remote tracks until the cache is under
     * the cap. Pinned and local tracks are never removed.
     *
     * @return number of evicted tracks
     */
    public synchronized int enforceCacheCap() {
        if (maxCacheBytes <= 0L) {
            return 0;
        }
        List<IndexedTrack> evictable = new ArrayList<>();
        long total = 0L;
        for (IndexedTrack track : index.snapshot()) {
            total += track.sizeBytes();
            if (track.evictable()) {
                evictable.add(track);
            }
        }
        evictable.sort(Comparator
                .comparingLong(IndexedTrack::lastPlayedMillis)
                .thenComparing(IndexedTrack::id));
        int removed = 0;
        int cursor = 0;
        while (total > maxCacheBytes && cursor < evictable.size()) {
            IndexedTrack victim = evictable.get(cursor++);
            if (deleteTrackFiles(victim)) {
                index.remove(victim.id());
                total -= victim.sizeBytes();
                removed++;
            }
        }
        return removed;
    }

    @Override
    public void close() {
        closed = true;
        endSession();
    }

    /**
     * True after {@link #close()}. Session-end persist does not set this flag.
     *
     * @return whether {@link #close()} has run
     */
    public boolean isClosed() {
        return closed;
    }

    Path tracksDirectory() {
        return tracksDirectory;
    }

    TrackIndex index() {
        return index;
    }

    List<String> recencyHistory() {
        return recencyHistory.snapshot();
    }

    TrackSelector selector() {
        return selector;
    }

    private void applyIncrementalChanges() {
        Map<Path, IndexedTrack> byFile = new LinkedHashMap<>();
        for (IndexedTrack track : index.snapshot()) {
            byFile.put(track.file(), track);
        }
        Set<Path> seen = new HashSet<>();
        for (Path oggFile : scanner.listAudioFiles()) {
            seen.add(oggFile);
            IndexedTrack existing = byFile.get(oggFile);
            try {
                long sizeBytes = Files.size(oggFile);
                long modifiedMillis = Files.getLastModifiedTime(oggFile).toMillis();
                if (existing == null) {
                    IndexedTrack imported = scanner.importFile(oggFile, false);
                    if (imported != null) {
                        index.put(imported);
                    }
                    continue;
                }
                if (existing.sizeBytes() != sizeBytes || existing.modifiedMillis() != modifiedMillis) {
                    IndexedTrack imported = scanner.importFile(oggFile, false);
                    if (imported != null) {
                        index.put(existing.withFileStats(
                                imported.sizeBytes(),
                                imported.modifiedMillis(),
                                imported.durationMillis(),
                                imported.bucket(),
                                imported.tags()));
                    }
                }
            } catch (IOException ex) {
                LOGGER.warn("Could not stat {}: {}", oggFile, ex.getMessage());
            }
        }
        for (IndexedTrack track : index.snapshot()) {
            if (!seen.contains(track.file())) {
                index.remove(track.id());
            }
        }
    }

    private boolean hasPropertiesSidecars() {
        if (!Files.isDirectory(tracksDirectory)) {
            return false;
        }
        try (var stream = Files.list(tracksDirectory)) {
            return stream.anyMatch(path -> {
                Path name = path.getFileName();
                return name != null && name.toString().endsWith(".properties");
            });
        } catch (IOException ex) {
            LOGGER.debug("Could not look for properties sidecars: {}", ex.getMessage());
            return false;
        }
    }

    private void refreshWritable() {
        try {
            Files.createDirectories(tracksDirectory);
            index.setWritable(Files.isWritable(tracksDirectory));
        } catch (IOException ex) {
            index.setWritable(false);
            LOGGER.warn("Tracks directory is not writable; index stays in memory: {}", ex.getMessage());
        }
    }

    private boolean deleteTrackFiles(IndexedTrack track) {
        try {
            Files.deleteIfExists(track.file());
            Path fileName = track.file().getFileName();
            if (fileName != null) {
                String base = TagParser.stripExtension(fileName.toString());
                Files.deleteIfExists(track.file().resolveSibling(base + ".json"));
            }
            return true;
        } catch (IOException ex) {
            LOGGER.warn("Could not evict cached track {}: {}", track.id(), ex.getMessage());
            return false;
        }
    }

    private void prepareIndexedLoudness() {
        for (IndexedTrack track : index.snapshot()) {
            WavLoudnessTrim.prepareNow(track.file());
        }
    }

    private void scanInBackground() {
        if (closed || !started) {
            return;
        }
        scanNow();
    }

    private void recordDiskIo() {
        lastDiskIoThread = Thread.currentThread().getName();
    }

    private static void awaitStopped(ExecutorService executor) {
        if (executor == null) {
            return;
        }
        try {
            if (!executor.awaitTermination(5L, TimeUnit.SECONDS)) {
                LOGGER.warn("Library scanner did not stop within 5 seconds");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while waiting for library scanners to stop");
        }
    }
}
