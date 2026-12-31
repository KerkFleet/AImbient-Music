package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * In-memory track metadata index backed by one {@code library-index.json}.
 *
 * Selection and playback never write this file. Play counts persist at most
 * when the session ends. A corrupt file is reported so the library can rebuild.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class TrackIndex {

    static final int SCHEMA_VERSION = 1;
    static final String INDEX_FILE_NAME = "library-index.json";

    private static final Logger LOGGER = LogManager.getLogger(TrackIndex.class);

    private final Path tracksDirectory;
    private final Path indexFile;
    private final Map<String, IndexedTrack> tracks = new LinkedHashMap<>();
    private boolean writable = true;

    /**
     * Creates an index for {@code tracksDirectory}.
     *
     * @param tracksDirectory directory that holds tracks and the JSON index
     */
    public TrackIndex(Path tracksDirectory) {
        this.tracksDirectory = tracksDirectory.toAbsolutePath().normalize();
        this.indexFile = this.tracksDirectory.resolve(INDEX_FILE_NAME);
    }

    Path indexFile() {
        return indexFile;
    }

    synchronized boolean isWritable() {
        return writable;
    }

    synchronized void setWritable(boolean writable) {
        this.writable = writable;
    }

    synchronized Optional<IndexedTrack> get(String trackId) {
        return Optional.ofNullable(tracks.get(trackId));
    }

    synchronized List<IndexedTrack> snapshot() {
        return List.copyOf(tracks.values());
    }

    synchronized int size() {
        return tracks.size();
    }

    synchronized void replaceAll(Collection<IndexedTrack> next) {
        tracks.clear();
        for (IndexedTrack track : next) {
            tracks.put(track.id(), track);
        }
    }

    /**
     * Independent copy of the current rows and writable flag. Scans mutate the
     * copy off the picker lock, then swap it in.
     *
     * @return detached index with the same directory and rows
     */
    synchronized TrackIndex copy() {
        TrackIndex next = new TrackIndex(tracksDirectory);
        next.setWritable(writable);
        next.replaceAll(snapshot());
        return next;
    }

    synchronized void put(IndexedTrack track) {
        tracks.put(track.id(), track);
    }

    synchronized IndexedTrack remove(String trackId) {
        return tracks.remove(trackId);
    }

    synchronized boolean containsFile(Path file) {
        Path normalized = file.toAbsolutePath().normalize();
        for (IndexedTrack track : tracks.values()) {
            if (track.file().equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    synchronized Optional<IndexedTrack> findByFile(Path file) {
        Path normalized = file.toAbsolutePath().normalize();
        for (IndexedTrack track : tracks.values()) {
            if (track.file().equals(normalized)) {
                return Optional.of(track);
            }
        }
        return Optional.empty();
    }

    /**
     * Loads {@code library-index.json} when it exists and is valid.
     *
     * @return true when a valid index was loaded
     * @throws CorruptIndexException when the file exists but cannot be parsed
     */
    synchronized boolean loadIfPresent() throws CorruptIndexException {
        if (!Files.isRegularFile(indexFile)) {
            return false;
        }
        try {
            String text = Files.readString(indexFile, StandardCharsets.UTF_8);
            Map<String, Object> root = IndexJson.asObject(IndexJson.parse(text));
            int version = IndexJson.asInt(root.get("schemaVersion"), -1);
            if (version != SCHEMA_VERSION) {
                throw new CorruptIndexException("Unsupported library index schema version: " + version);
            }
            List<IndexedTrack> loaded = new ArrayList<>();
            Object tracksValue = root.get("tracks");
            if (tracksValue != null) {
                for (Object item : IndexJson.asArray(tracksValue)) {
                    loaded.add(readTrack(IndexJson.asObject(item)));
                }
            }
            replaceAll(loaded);
            return true;
        } catch (CorruptIndexException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new CorruptIndexException("Corrupt library index: " + ex.getMessage(), ex);
        }
    }

    /**
     * Writes the current index when the tracks directory is writable.
     *
     * @return true when the file was written
     */
    synchronized boolean save() {
        if (!writable) {
            return false;
        }
        try {
            Files.createDirectories(tracksDirectory);
            Files.writeString(indexFile, IndexJson.stringify(toJson()), StandardCharsets.UTF_8);
            return true;
        } catch (IOException ex) {
            writable = false;
            LOGGER.warn("Could not write library index; keeping it in memory only: {}", ex.getMessage());
            return false;
        }
    }

    private Map<String, Object> toJson() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", SCHEMA_VERSION);
        List<Object> rows = new ArrayList<>();
        for (IndexedTrack track : tracks.values()) {
            rows.add(writeTrack(track));
        }
        root.put("tracks", rows);
        return root;
    }

    private Map<String, Object> writeTrack(IndexedTrack track) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", track.id());
        Path fileName = track.file().getFileName();
        row.put("fileName", fileName == null ? track.id() + fallbackExtension(track) : fileName.toString());
        row.put("durationMillis", track.durationMillis());
        row.put("bucket", track.bucket().name());
        row.put("pinned", track.pinned());
        row.put("local", track.local());
        row.put("sizeBytes", track.sizeBytes());
        row.put("modifiedMillis", track.modifiedMillis());
        row.put("playCount", track.playCount());
        row.put("lastPlayedMillis", track.lastPlayedMillis());
        row.put("tags", writeTags(track.tags()));
        return row;
    }

    private Map<String, Object> writeTags(ContextFingerprint tags) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("dimension", tags.dimension());
        json.put("biomeId", tags.biomeId());
        json.put("biomeTags", new ArrayList<>(tags.biomeTags()));
        json.put("underground", tags.underground());
        json.put("timeOfDay", tags.timeOfDay());
        json.put("weather", tags.weather());
        json.put("activity", tags.activity());
        json.put("inCombat", tags.inCombat());
        json.put("nearBoss", tags.nearBoss());
        json.put("structureId", tags.structureId());
        json.put("bossEntityId", tags.bossEntityId());
        json.put("environment", tags.environment());
        json.put("biomeTemperature", tags.biomeTemperature());
        json.put("biomePrecipitation", tags.biomePrecipitation());
        json.put("bossBarActive", tags.bossBarActive());
        json.put("highAltitude", tags.highAltitude());
        json.put("sheltered", tags.sheltered());
        json.put("deepUnderground", tags.deepUnderground());
        json.put("nearSettlement", tags.nearSettlement());
        json.put("raidActive", tags.raidActive());
        json.put("inDanger", tags.inDanger());
        json.put("dangerReason", tags.dangerReason());
        json.put("moonPhase", tags.moonPhase());
        return json;
    }

    private IndexedTrack readTrack(Map<String, Object> row) {
        String id = IndexJson.asString(row.get("id"), "");
        String fileName = IndexJson.asString(row.get("fileName"), id + ".ogg");
        if (fileName.isBlank()) {
            fileName = id + ".ogg";
        }
        Path file = tracksDirectory.resolve(fileName).normalize();
        long duration = IndexJson.asLong(row.get("durationMillis"), 0L);
        TrackLengthBucket bucket = parseBucket(IndexJson.asString(row.get("bucket"), null), duration);
        ContextFingerprint tags = row.get("tags") == null
                ? NeutralTags.INSTANCE
                : TagParser.fromJson(IndexJson.asObject(row.get("tags")));
        return new IndexedTrack(
                id,
                file,
                duration,
                bucket,
                tags,
                IndexJson.asBoolean(row.get("pinned"), false),
                IndexJson.asBoolean(row.get("local"), true),
                IndexJson.asLong(row.get("sizeBytes"), 0L),
                IndexJson.asLong(row.get("modifiedMillis"), 0L),
                IndexJson.asInt(row.get("playCount"), 0),
                IndexJson.asLong(row.get("lastPlayedMillis"), 0L));
    }

    private static String fallbackExtension(IndexedTrack track) {
        Path fileName = track.file().getFileName();
        if (fileName != null) {
            String name = fileName.toString();
            int dot = name.lastIndexOf('.');
            if (dot > 0) {
                return name.substring(dot);
            }
        }
        return ".ogg";
    }

    private static TrackLengthBucket parseBucket(String name, long durationMillis) {
        TrackLengthBucket fromName = TrackBuckets.fromToken(name);
        if (fromName != null) {
            return fromName;
        }
        return TrackBuckets.fromDuration(durationMillis);
    }

    /**
     * Signals that {@code library-index.json} exists but cannot be used.
     */
    public static final class CorruptIndexException extends Exception {
        private static final long serialVersionUID = 1L;

        CorruptIndexException(String message) {
            super(message);
        }

        CorruptIndexException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
