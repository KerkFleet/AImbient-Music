package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Shared disk helpers for the free-pack and session track caches.
 *
 * Downloads still go through the remote transport. This class only hashes,
 * reads duration, sanitizes file names, and writes JSON indexes.
 */
final class CachedTrackSupport {

    private static final Logger LOGGER = LogManager.getLogger(CachedTrackSupport.class);

    static final int SCHEMA_VERSION = 1;
    static final String INDEX_FILE_NAME = "index.json";

    private CachedTrackSupport() {
    }

    static Path cacheDirectory(Path configDir, String leaf) {
        Objects.requireNonNull(configDir, "configDir cannot be null");
        return configDir.resolve("aimbient-music").resolve("cache").resolve(leaf);
    }

    static boolean probeWritable(Path directory, AtomicBoolean warned, boolean freePack) {
        try {
            Files.createDirectories(directory);
            if (!Files.isWritable(directory)) {
                warnOnce(warned, freePack);
                return false;
            }
            return true;
        } catch (IOException ex) {
            warnOnce(warned, freePack);
            return false;
        }
    }

    static void warnOnce(AtomicBoolean warned, boolean freePack) {
        if (warned.compareAndSet(false, true)) {
            if (freePack) {
                LOGGER.warn("Free-pack caching disabled; config directory is not writable");
            } else {
                LOGGER.warn("Session caching disabled; config directory is not writable");
            }
        }
    }

    static String safeFileName(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < trackId.length(); i++) {
            char ch = trackId.charAt(i);
            if (isSafe(ch)) {
                out.append(ch);
            } else {
                out.append('_');
            }
        }
        String name = out.toString();
        if (name.isBlank() || ".".equals(name) || "..".equals(name)) {
            return null;
        }
        return name + ".ogg";
    }

    static Path trackFile(Path directory, String trackId) {
        String fileName = safeFileName(trackId);
        if (fileName == null) {
            return null;
        }
        Path file = directory.resolve(fileName).normalize();
        if (!file.startsWith(directory.toAbsolutePath().normalize())
                && !file.startsWith(directory.normalize())) {
            return null;
        }
        return file;
    }

    static String sha256Hex(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    digest.update(buffer, 0, read);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required", ex);
        }
    }

    static boolean shaMatches(String expected, String actual) {
        if (expected == null || expected.isBlank()) {
            return true;
        }
        if (actual == null) {
            return false;
        }
        return AsciiText.equalsIgnoreCase(expected.trim(), actual.trim());
    }

    static long durationMillis(Path file, CatalogTrackV1 entry) {
        try {
            return VorbisDurationReader.durationMillis(file);
        } catch (IOException ex) {
            if (entry != null && entry.durationSec() > 0.0d) {
                return Math.round(entry.durationSec() * 1000.0d);
            }
            return -1L;
        }
    }

    /**
     * True when {@code file} has a readable Ogg Vorbis identification header.
     *
     * @param file downloaded audio
     * @return whether the header and duration can be read
     */
    static boolean readableVorbis(Path file) {
        try {
            return file != null
                    && Files.isRegularFile(file)
                    && VorbisDurationReader.durationMillis(file) >= 0L;
        } catch (IOException ex) {
            return false;
        }
    }

    static void discardDownload(Path destination) {
        if (destination == null) {
            return;
        }
        deleteQuietly(destination);
        Path fileName = destination.getFileName();
        if (fileName != null) {
            deleteQuietly(destination.resolveSibling(fileName + ".part"));
        }
    }

    static TrackLengthBucket bucket(CatalogTrackV1 entry, long durationMillis) {
        if (entry != null && entry.lengthBucket() != null) {
            return entry.lengthBucket();
        }
        return TrackBuckets.fromDuration(Math.max(0L, durationMillis));
    }

    static ContextFingerprint tags(CatalogTrackV1 entry) {
        if (entry == null || entry.fingerprint() == null) {
            return NeutralTags.INSTANCE;
        }
        return entry.fingerprint().toDomain();
    }

    static LibraryTrack toLibraryTrack(CachedTrack entry) {
        return new LibraryTrack(
                entry.id,
                entry.file,
                entry.durationMillis,
                entry.bucket,
                entry.tags,
                false,
                false);
    }

    static void writeIndex(Path indexFile, List<CachedTrack> tracks) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", Integer.valueOf(SCHEMA_VERSION));
        List<Object> rows = new ArrayList<>();
        for (CachedTrack track : tracks) {
            rows.add(writeTrack(track));
        }
        root.put("tracks", rows);
        Path temp = indexFile.resolveSibling(INDEX_FILE_NAME + ".tmp");
        Files.writeString(temp, IndexJson.stringify(root));
        moveAtomically(temp, indexFile);
    }

    static List<CachedTrack> readIndex(Path cacheDirectory, Path indexFile) {
        if (!Files.isRegularFile(indexFile)) {
            return List.of();
        }
        try {
            String text = Files.readString(indexFile);
            Map<String, Object> root = IndexJson.asObject(IndexJson.parse(text));
            int version = IndexJson.asInt(root.get("schemaVersion"), -1);
            if (version != SCHEMA_VERSION) {
                LOGGER.debug("Ignoring free-pack index with unsupported schema version");
                return List.of();
            }
            List<CachedTrack> loaded = new ArrayList<>();
            Object tracksValue = root.get("tracks");
            if (tracksValue != null) {
                for (Object item : IndexJson.asArray(tracksValue)) {
                    CachedTrack track = readTrack(cacheDirectory, IndexJson.asObject(item));
                    if (track != null) {
                        loaded.add(track);
                    }
                }
            }
            return loaded;
        } catch (IOException | RuntimeException ex) {
            LOGGER.debug("Could not read cache index: {}", ex.getMessage());
            return List.of();
        }
    }

    static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            LOGGER.debug("Could not delete {}: {}", path, ex.getMessage());
        }
    }

    static void deleteContents(Path directory) {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path child : stream) {
                deleteRecursively(child);
            }
        } catch (IOException ex) {
            LOGGER.debug("Could not clear cache directory {}: {}", directory, ex.getMessage());
        }
    }

    static void moveAtomically(Path temp, Path destination) throws IOException {
        try {
            Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
                for (Path child : stream) {
                    deleteRecursively(child);
                }
            }
        }
        Files.deleteIfExists(path);
    }

    private static Map<String, Object> writeTrack(CachedTrack track) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", track.id);
        Path fileName = track.file.getFileName();
        row.put("fileName", fileName == null ? track.id + ".ogg" : fileName.toString());
        row.put("sha256", track.sha256);
        row.put("durationMillis", Long.valueOf(track.durationMillis));
        row.put("bucket", track.bucket.name());
        row.put("sizeBytes", Long.valueOf(track.sizeBytes));
        row.put("lastPlayedMillis", Long.valueOf(track.lastPlayedMillis));
        row.put("playCount", Integer.valueOf(track.playCount));
        row.put("tags", writeTags(track.tags));
        return row;
    }

    private static Map<String, Object> writeTags(ContextFingerprint tags) {
        ContextFingerprint value = tags == null ? NeutralTags.INSTANCE : tags;
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("dimension", value.dimension());
        json.put("biomeId", value.biomeId());
        json.put("biomeTags", new ArrayList<>(value.biomeTags()));
        json.put("underground", Boolean.valueOf(value.underground()));
        json.put("timeOfDay", value.timeOfDay());
        json.put("weather", value.weather());
        json.put("activity", value.activity());
        json.put("inCombat", Boolean.valueOf(value.inCombat()));
        json.put("nearBoss", Boolean.valueOf(value.nearBoss()));
        json.put("structureId", value.structureId());
        json.put("bossEntityId", value.bossEntityId());
        json.put("environment", value.environment());
        json.put("biomeTemperature", value.biomeTemperature());
        json.put("biomePrecipitation", value.biomePrecipitation());
        json.put("bossBarActive", Boolean.valueOf(value.bossBarActive()));
        json.put("highAltitude", Boolean.valueOf(value.highAltitude()));
        json.put("sheltered", Boolean.valueOf(value.sheltered()));
        json.put("deepUnderground", Boolean.valueOf(value.deepUnderground()));
        json.put("nearSettlement", Boolean.valueOf(value.nearSettlement()));
        json.put("raidActive", Boolean.valueOf(value.raidActive()));
        json.put("inDanger", Boolean.valueOf(value.inDanger()));
        json.put("dangerReason", value.dangerReason());
        json.put("moonPhase", value.moonPhase());
        return json;
    }

    private static CachedTrack readTrack(Path cacheDirectory, Map<String, Object> row) {
        String id = IndexJson.asString(row.get("id"), "");
        if (id.isBlank()) {
            return null;
        }
        String fileName = IndexJson.asString(row.get("fileName"), id + ".ogg");
        Path file = cacheDirectory.resolve(fileName).normalize();
        long duration = IndexJson.asLong(row.get("durationMillis"), 0L);
        TrackLengthBucket bucket = TrackBuckets.fromToken(IndexJson.asString(row.get("bucket"), null));
        if (bucket == null) {
            bucket = TrackBuckets.fromDuration(duration);
        }
        ContextFingerprint tags = row.get("tags") == null
                ? NeutralTags.INSTANCE
                : TagParser.fromJson(IndexJson.asObject(row.get("tags")));
        CachedTrack track = new CachedTrack(
                id,
                file,
                IndexJson.asString(row.get("sha256"), ""),
                duration,
                bucket,
                tags,
                IndexJson.asLong(row.get("sizeBytes"), 0L),
                IndexJson.asInt(row.get("playCount"), 0),
                IndexJson.asLong(row.get("lastPlayedMillis"), 0L));
        return track;
    }

    private static boolean isSafe(char ch) {
        return (ch >= 'a' && ch <= 'z')
                || (ch >= 'A' && ch <= 'Z')
                || (ch >= '0' && ch <= '9')
                || ch == '-'
                || ch == '_'
                || ch == '.';
    }

    /**
     * In-memory row for one cached audio file.
     */
    static final class CachedTrack {
        final String id;
        final Path file;
        final String sha256;
        final long durationMillis;
        final TrackLengthBucket bucket;
        final ContextFingerprint tags;
        final long sizeBytes;
        int playCount;
        long lastPlayedMillis;

        CachedTrack(
                String id,
                Path file,
                String sha256,
                long durationMillis,
                TrackLengthBucket bucket,
                ContextFingerprint tags,
                long sizeBytes,
                int playCount,
                long lastPlayedMillis) {
            this.id = id;
            this.file = file;
            this.sha256 = sha256 == null ? "" : sha256;
            this.durationMillis = durationMillis;
            this.bucket = bucket;
            this.tags = tags == null ? NeutralTags.INSTANCE : tags;
            this.sizeBytes = sizeBytes;
            this.playCount = Math.max(0, playCount);
            this.lastPlayedMillis = Math.max(0L, lastPlayedMillis);
        }

        void recordPlayed(long playedAtMillis) {
            playCount++;
            lastPlayedMillis = playedAtMillis;
        }

        CachedTrack withFileStats(String newSha256, long newDuration, TrackLengthBucket newBucket,
                ContextFingerprint newTags, long newSizeBytes) {
            return new CachedTrack(
                    id,
                    file,
                    newSha256,
                    newDuration,
                    newBucket,
                    newTags,
                    newSizeBytes,
                    playCount,
                    lastPlayedMillis);
        }
    }
}
