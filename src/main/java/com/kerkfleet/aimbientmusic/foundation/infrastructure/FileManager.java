package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Interface for managing audio files and track storage.
 * 
 * This interface handles all file system operations related to
 * audio tracks, including saving generated tracks, loading existing
 * tracks, and managing the track cache.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface FileManager {

    /**
     * Saves audio data to a file and returns a track reference.
     * 
     * @param audioData the audio data to save
     * @param trackName the name for the track file
     * @param format    the audio format (e.g., "ogg", "mp3")
     * @return future containing the saved track reference
     * @throws IOException if file operations fail
     */
    CompletableFuture<IAudioTrack> saveTrack(byte[] audioData, String trackName, String format) throws IOException;

    /**
     * Saves audio data and, when the implementation supports it, the source context.
     *
     * The default stores the bytes only and ignores {@code sourceContext}.
     * Callers that already implement {@link #saveTrack(byte[], String, String)} keep
     * working. Local storage may keep the context fields used for later similarity.
     *
     * @param audioData     the audio data to save
     * @param trackName     the name for the track file
     * @param format        the audio format (for example, "wav")
     * @param sourceContext context that produced the audio, or null
     * @return future containing the saved track reference
     * @throws IOException if file operations fail
     */
    default CompletableFuture<IAudioTrack> saveTrack(
            byte[] audioData,
            String trackName,
            String format,
            IGameContext sourceContext) throws IOException {
        return saveTrack(audioData, trackName, format);
    }

    /**
     * Loads an existing track by ID.
     * 
     * @param trackId the unique track identifier
     * @return optional containing the track, or empty if not found
     */
    Optional<IAudioTrack> loadTrack(String trackId);

    /**
     * Loads all available tracks from storage.
     * 
     * @return list of all available tracks
     */
    List<IAudioTrack> loadAllTracks();

    /**
     * Deletes a track from storage.
     * 
     * @param trackId the track to delete
     * @return true if deletion was successful
     */
    boolean deleteTrack(String trackId);

    /**
     * Gets the path to the track storage directory.
     * 
     * @return path to the tracks directory
     */
    Path getTracksDirectory();

    /**
     * Gets the path to the cache directory.
     * 
     * @return path to the cache directory
     */
    Path getCacheDirectory();

    /**
     * Cleans up old or unused tracks based on age and usage.
     * 
     * @param maxAgeHours    maximum age in hours before cleanup
     * @param maxCacheSizeMB maximum cache size in megabytes
     * @return number of tracks cleaned up
     */
    int cleanupOldTracks(int maxAgeHours, int maxCacheSizeMB);

    /**
     * Gets the total size of all stored tracks in bytes.
     * 
     * @return total storage size in bytes
     */
    long getTotalStorageSize();

    /**
     * Gets the number of tracks currently stored.
     * 
     * @return number of stored tracks
     */
    int getTrackCount();

    /**
     * Checks if a track exists in storage.
     * 
     * @param trackId the track ID to check
     * @return true if track exists
     */
    boolean trackExists(String trackId);

    /**
     * Gets metadata for a track without loading the full track.
     * 
     * @param trackId the track ID
     * @return optional containing track metadata
     */
    Optional<TrackMetadata> getTrackMetadata(String trackId);

    /**
     * Creates a backup of all tracks.
     * 
     * @param backupPath the path for the backup
     * @return future completing when backup is done
     */
    CompletableFuture<Void> createBackup(Path backupPath);

    /**
     * Restores tracks from a backup.
     * 
     * @param backupPath the path to the backup
     * @return future completing when restore is done
     */
    CompletableFuture<Void> restoreFromBackup(Path backupPath);

    /**
     * Track metadata information.
     */
    class TrackMetadata {
        private final String id;
        private final String name;
        private final long sizeBytes;
        private final long durationMillis;
        private final String format;
        private final long timestamp;

        public TrackMetadata(String id, String name, long sizeBytes, long durationMillis,
                String format, long timestamp) {
            this.id = id;
            this.name = name;
            this.sizeBytes = sizeBytes;
            this.durationMillis = durationMillis;
            this.format = format;
            this.timestamp = timestamp;
        }

        public String getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public long getSizeBytes() {
            return sizeBytes;
        }

        public long getDurationMillis() {
            return durationMillis;
        }

        public String getFormat() {
            return format;
        }

        public long getTimestamp() {
            return timestamp;
        }

        @Override
        public String toString() {
            return String.format("TrackMetadata{id='%s', name='%s', size=%d bytes, duration=%dms, format='%s'}",
                    id, name, sizeBytes, durationMillis, format);
        }
    }
}
