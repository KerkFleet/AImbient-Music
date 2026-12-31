package com.kerkfleet.aimbientmusic.library;

import java.nio.file.Path;
import java.util.Objects;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * In-memory index row for one library file.
 *
 * Recency and play counts live here. Selection and playback never write them
 * to disk.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class IndexedTrack {

    private final String id;
    private final Path file;
    private final long durationMillis;
    private final TrackLengthBucket bucket;
    private final ContextFingerprint tags;
    private final boolean pinned;
    private final boolean local;
    private final long sizeBytes;
    private final long modifiedMillis;
    private int playCount;
    private long lastPlayedMillis;

    IndexedTrack(
            String id,
            Path file,
            long durationMillis,
            TrackLengthBucket bucket,
            ContextFingerprint tags,
            boolean pinned,
            boolean local,
            long sizeBytes,
            long modifiedMillis,
            int playCount,
            long lastPlayedMillis) {
        this.id = Objects.requireNonNull(id, "id");
        this.file = Objects.requireNonNull(file, "file");
        this.durationMillis = durationMillis;
        this.bucket = Objects.requireNonNull(bucket, "bucket");
        this.tags = tags == null ? NeutralTags.INSTANCE : tags;
        this.pinned = pinned;
        this.local = local;
        this.sizeBytes = sizeBytes;
        this.modifiedMillis = modifiedMillis;
        this.playCount = Math.max(0, playCount);
        this.lastPlayedMillis = Math.max(0L, lastPlayedMillis);
    }

    String id() {
        return id;
    }

    Path file() {
        return file;
    }

    long durationMillis() {
        return durationMillis;
    }

    TrackLengthBucket bucket() {
        return bucket;
    }

    ContextFingerprint tags() {
        return tags;
    }

    boolean pinned() {
        return pinned;
    }

    boolean local() {
        return local;
    }

    long sizeBytes() {
        return sizeBytes;
    }

    long modifiedMillis() {
        return modifiedMillis;
    }

    int playCount() {
        return playCount;
    }

    long lastPlayedMillis() {
        return lastPlayedMillis;
    }

    boolean evictable() {
        return !local && !pinned;
    }

    void recordPlayed(long playedAtMillis) {
        playCount++;
        lastPlayedMillis = playedAtMillis;
    }

    LibraryTrack toLibraryTrack() {
        return new LibraryTrack(id, file, durationMillis, bucket, tags, pinned, local);
    }

    IndexedTrack withFileStats(long newSizeBytes, long newModifiedMillis, long newDurationMillis,
            TrackLengthBucket newBucket, ContextFingerprint newTags) {
        return new IndexedTrack(
                id,
                file,
                newDurationMillis,
                newBucket,
                newTags,
                pinned,
                local,
                newSizeBytes,
                newModifiedMillis,
                playCount,
                lastPlayedMillis);
    }

    IndexedTrack withCacheFlags(boolean newLocal, boolean newPinned) {
        return new IndexedTrack(
                id,
                file,
                durationMillis,
                bucket,
                tags,
                newPinned,
                newLocal,
                sizeBytes,
                modifiedMillis,
                playCount,
                lastPlayedMillis);
    }

    IndexedTrack withLiveStats(int livePlayCount, long liveLastPlayedMillis, boolean liveLocal,
            boolean livePinned) {
        return new IndexedTrack(
                id,
                file,
                durationMillis,
                bucket,
                tags,
                livePinned,
                liveLocal,
                sizeBytes,
                modifiedMillis,
                Math.max(playCount, livePlayCount),
                Math.max(lastPlayedMillis, liveLastPlayedMillis));
    }
}
