package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.StoredAudioTrack;

/**
 * Stores local tracks on disk and returns {@link StoredAudioTrack}.
 *
 * Audio bytes and a sidecar of source-context fields live under the tracks
 * directory. This class does not contact a server.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public class LocalTrackFileManager implements FileManager {

    private static final Logger LOGGER = LogManager.getLogger(LocalTrackFileManager.class);

    private static final String[] AUDIO_EXTENSIONS = {"wav", "ogg", "mp3", "au", "aiff"};

    private final Path tracksDirectory;
    private final Path cacheDirectory;

    /**
     * Creates a manager that stores tracks under {@code tracksDirectory}.
     *
     * @param tracksDirectory directory for saved audio
     */
    public LocalTrackFileManager(Path tracksDirectory) {
        this.tracksDirectory = Objects.requireNonNull(tracksDirectory, "tracksDirectory cannot be null")
                .toAbsolutePath()
                .normalize();
        this.cacheDirectory = this.tracksDirectory.resolve("cache");
    }

    @Override
    public CompletableFuture<IAudioTrack> saveTrack(byte[] audioData, String trackName, String format)
            throws IOException {
        return saveTrack(audioData, trackName, format, null);
    }

    @Override
    public CompletableFuture<IAudioTrack> saveTrack(
            byte[] audioData,
            String trackName,
            String format,
            IGameContext sourceContext) throws IOException {
        if (audioData == null || audioData.length == 0) {
            throw new IOException("Audio data is empty");
        }
        String extension = extensionOf(format);
        String baseName = sanitize(trackName) + "-" + System.currentTimeMillis();
        Files.createDirectories(tracksDirectory);
        Path audioFile = resolveInside(baseName + "." + extension);
        Path metaFile = resolveInside(baseName + ".properties");
        Files.write(audioFile, audioData);

        long durationMillis = "wav".equals(extension) ? wavDurationMillis(audioData) : -1L;
        Properties meta = new Properties();
        meta.setProperty("id", baseName);
        meta.setProperty("name", trackName == null || trackName.isBlank() ? baseName : trackName.trim());
        meta.setProperty("format", extension);
        meta.setProperty("durationMillis", Long.toString(durationMillis));
        meta.setProperty("sizeBytes", Long.toString(audioData.length));
        meta.setProperty("generated", "true");
        meta.setProperty("available", "true");
        meta.setProperty("timestamp", Long.toString(System.currentTimeMillis()));
        writeContext(meta, sourceContext);
        try (OutputStream out = Files.newOutputStream(metaFile)) {
            meta.store(out, "aimbient local track");
        }

        StoredAudioTrack track = readTrack(audioFile);
        LOGGER.debug("Saved local track {}", track.getId());
        return CompletableFuture.completedFuture(track);
    }

    @Override
    public Optional<IAudioTrack> loadTrack(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return Optional.empty();
        }
        for (IAudioTrack track : loadAllTracks()) {
            if (trackId.equals(track.getId())) {
                return Optional.of(track);
            }
        }
        return Optional.empty();
    }

    @Override
    public List<IAudioTrack> loadAllTracks() {
        List<IAudioTrack> tracks = new ArrayList<>();
        try {
            for (Path audioFile : audioFiles()) {
                try {
                    tracks.add(readTrack(audioFile));
                } catch (RuntimeException | IOException ex) {
                    LOGGER.error("Skipping unreadable track {}: {}", audioFile, ex.getMessage(), ex);
                }
            }
        } catch (IOException ex) {
            LOGGER.error("Could not list local tracks: {}", ex.getMessage(), ex);
        }
        return tracks;
    }

    @Override
    public boolean deleteTrack(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return false;
        }
        try {
            boolean deleted = false;
            for (Path audioFile : audioFiles()) {
                StoredAudioTrack track = readTrack(audioFile);
                if (!trackId.equals(track.getId())) {
                    continue;
                }
                Files.deleteIfExists(audioFile);
                Files.deleteIfExists(propertiesPath(audioFile));
                deleted = true;
            }
            return deleted;
        } catch (IOException ex) {
            LOGGER.error("Could not delete track {}: {}", trackId, ex.getMessage(), ex);
            return false;
        }
    }

    @Override
    public Path getTracksDirectory() {
        return tracksDirectory;
    }

    @Override
    public Path getCacheDirectory() {
        return cacheDirectory;
    }

    @Override
    public int cleanupOldTracks(int maxAgeHours, int maxCacheSizeMB) {
        try {
            List<Path> files = audioFiles();
            int removed = 0;
            long cutoff = System.currentTimeMillis() - Math.max(0, maxAgeHours) * 3_600_000L;
            if (maxAgeHours > 0) {
                for (Path audioFile : files) {
                    FileTime modified = Files.getLastModifiedTime(audioFile);
                    if (modified.toMillis() < cutoff) {
                        deletePair(audioFile);
                        removed++;
                    }
                }
            }
            if (maxCacheSizeMB > 0) {
                long limit = maxCacheSizeMB * 1024L * 1024L;
                List<Path> remaining = new ArrayList<>(audioFiles());
                remaining.sort(Comparator.comparingLong(this::lastModified));
                while (totalSize(remaining) > limit && !remaining.isEmpty()) {
                    Path oldest = remaining.remove(0);
                    deletePair(oldest);
                    removed++;
                }
            }
            LOGGER.debug("Cleaned up {} local tracks", removed);
            return removed;
        } catch (IOException ex) {
            LOGGER.error("Could not clean local tracks: {}", ex.getMessage(), ex);
            return 0;
        }
    }

    @Override
    public long getTotalStorageSize() {
        try {
            return totalSize(audioFiles());
        } catch (IOException ex) {
            LOGGER.error("Could not measure local tracks: {}", ex.getMessage(), ex);
            return 0L;
        }
    }

    @Override
    public int getTrackCount() {
        try {
            return audioFiles().size();
        } catch (IOException ex) {
            LOGGER.error("Could not count local tracks: {}", ex.getMessage(), ex);
            return 0;
        }
    }

    @Override
    public boolean trackExists(String trackId) {
        return loadTrack(trackId).isPresent();
    }

    @Override
    public Optional<TrackMetadata> getTrackMetadata(String trackId) {
        Optional<IAudioTrack> loaded = loadTrack(trackId);
        if (loaded.isEmpty()) {
            return Optional.empty();
        }
        IAudioTrack track = loaded.get();
        return Optional.of(new TrackMetadata(
                track.getId(),
                track.getName(),
                track.getSizeBytes(),
                track.getDurationMillis(),
                track.getFormat(),
                track.getTimestamp()));
    }

    @Override
    public CompletableFuture<Void> createBackup(Path backupPath) {
        try {
            Objects.requireNonNull(backupPath, "backupPath cannot be null");
            copyTree(tracksDirectory, backupPath);
            return CompletableFuture.completedFuture(null);
        } catch (RuntimeException | IOException ex) {
            LOGGER.error("Could not back up local tracks: {}", ex.getMessage(), ex);
            return CompletableFuture.failedFuture(ex);
        }
    }

    @Override
    public CompletableFuture<Void> restoreFromBackup(Path backupPath) {
        try {
            Objects.requireNonNull(backupPath, "backupPath cannot be null");
            copyTree(backupPath, tracksDirectory);
            return CompletableFuture.completedFuture(null);
        } catch (RuntimeException | IOException ex) {
            LOGGER.error("Could not restore local tracks: {}", ex.getMessage(), ex);
            return CompletableFuture.failedFuture(ex);
        }
    }

    private void writeContext(Properties meta, IGameContext sourceContext) {
        if (sourceContext == null) {
            return;
        }
        BiomeCategory biome = sourceContext.getBiomeCategory();
        if (biome != null) {
            meta.setProperty("biomeCategory", biome.getConfigKey());
        }
        putText(meta, "weather", sourceContext.getWeather());
        putText(meta, "timeOfDay", sourceContext.getTimeOfDay());
        putText(meta, "dimension", sourceContext.getDimension());
        meta.setProperty("underground", Boolean.toString(sourceContext.isUnderground()));
        putText(meta, "currentActivity", sourceContext.getCurrentActivity());
        putText(meta, "heightBand", sourceContext.getHeightBand());
        putText(meta, "nearbyStructure", sourceContext.getNearbyStructure());
        meta.setProperty("inCombat", Boolean.toString(sourceContext.isInCombat()));
        meta.setProperty("nearBoss", Boolean.toString(sourceContext.isNearBoss()));
        putText(meta, "healthLevel", sourceContext.getHealthLevel());
    }

    private static void putText(Properties meta, String key, String value) {
        if (value != null && !value.isBlank()) {
            meta.setProperty(key, value);
        }
    }

    private StoredAudioTrack readTrack(Path audioFile) throws IOException {
        Properties meta = new Properties();
        Path metaFile = propertiesPath(audioFile);
        if (Files.isRegularFile(metaFile)) {
            try (InputStream in = Files.newInputStream(metaFile)) {
                meta.load(in);
            }
        }
        String fileName = requiredFileName(audioFile);
        String fallbackId = stripExtension(fileName);
        String id = text(meta, "id");
        if (id == null) {
            id = fallbackId;
        }
        String format = text(meta, "format");
        if (format == null) {
            format = extensionOf(extensionFromFile(fileName));
        }
        long sizeBytes = longProperty(meta, "sizeBytes", Files.size(audioFile));
        long durationMillis = longProperty(meta, "durationMillis", -1L);
        if (durationMillis < 0L && "wav".equals(format)) {
            durationMillis = wavDurationMillis(Files.readAllBytes(audioFile));
        }
        StoredAudioTrack.Builder builder = StoredAudioTrack.builder(id, audioFile.toAbsolutePath().toString())
                .withName(text(meta, "name") == null ? id : text(meta, "name"))
                .withFormat(format)
                .withSizeBytes(sizeBytes)
                .withDurationMillis(durationMillis)
                .withGenerated(booleanProperty(meta, "generated", true))
                .withAvailable(booleanProperty(meta, "available", true))
                .withTimestamp(longProperty(meta, "timestamp", Files.getLastModifiedTime(audioFile).toMillis()));
        String biome = text(meta, "biomeCategory");
        if (biome != null) {
            builder.withBiomeCategory(BiomeCategory.fromConfigKey(biome));
        }
        builder.withWeather(text(meta, "weather"));
        builder.withTimeOfDay(text(meta, "timeOfDay"));
        builder.withDimension(text(meta, "dimension"));
        if (meta.containsKey("underground")) {
            builder.withUnderground(Boolean.parseBoolean(meta.getProperty("underground")));
        }
        builder.withCurrentActivity(text(meta, "currentActivity"));
        builder.withHeightBand(text(meta, "heightBand"));
        builder.withNearbyStructure(text(meta, "nearbyStructure"));
        if (meta.containsKey("inCombat")) {
            builder.withInCombat(Boolean.parseBoolean(meta.getProperty("inCombat")));
        }
        if (meta.containsKey("nearBoss")) {
            builder.withNearBoss(Boolean.parseBoolean(meta.getProperty("nearBoss")));
        }
        builder.withHealthLevel(text(meta, "healthLevel"));
        return builder.build();
    }

    private List<Path> audioFiles() throws IOException {
        if (!Files.isDirectory(tracksDirectory)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(tracksDirectory)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(path -> isAudioFile(requiredFileName(path)))
                    .toList();
        }
    }

    private static boolean isAudioFile(String fileName) {
        String extension = extensionFromFile(fileName);
        for (String candidate : AUDIO_EXTENSIONS) {
            if (candidate.equals(extension)) {
                return true;
            }
        }
        return false;
    }

    private Path propertiesPath(Path audioFile) {
        String base = stripExtension(requiredFileName(audioFile));
        return audioFile.resolveSibling(base + ".properties");
    }

    private static String requiredFileName(Path path) {
        Path fileName = path.getFileName();
        if (fileName == null) {
            throw new IllegalArgumentException("Path has no file name: " + path);
        }
        return fileName.toString();
    }

    private Path resolveInside(String fileName) throws IOException {
        Path resolved = tracksDirectory.resolve(fileName).normalize();
        if (!resolved.startsWith(tracksDirectory)) {
            throw new IOException("Track path escapes the storage directory");
        }
        return resolved;
    }

    private void deletePair(Path audioFile) throws IOException {
        Files.deleteIfExists(audioFile);
        Files.deleteIfExists(propertiesPath(audioFile));
    }

    private long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException ex) {
            LOGGER.debug("Could not read modified time for {}: {}", path, ex.getMessage());
            return 0L;
        }
    }

    private long totalSize(List<Path> files) {
        long total = 0L;
        for (Path file : files) {
            try {
                total += Files.size(file);
            } catch (IOException ex) {
                LOGGER.debug("Could not read size for {}: {}", file, ex.getMessage());
            }
        }
        return total;
    }

    private static void copyTree(Path source, Path target) throws IOException {
        if (!Files.exists(source)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(source)) {
            List<Path> paths = walk.toList();
            for (Path path : paths) {
                Path destination = target.resolve(source.relativize(path));
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Path parent = destination.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    static long wavDurationMillis(byte[] wav) {
        if (wav == null || wav.length < 44) {
            return -1L;
        }
        if (!asciiAt(wav, 0, "RIFF") || !asciiAt(wav, 8, "WAVE")) {
            return -1L;
        }
        int channels = readShortLE(wav, 22);
        int sampleRate = readIntLE(wav, 24);
        int bits = readShortLE(wav, 34);
        int dataBytes = readIntLE(wav, 40);
        if (channels <= 0 || sampleRate <= 0 || bits < 8 || dataBytes < 0) {
            return -1L;
        }
        int bytesPerSecond = sampleRate * channels * (bits / 8);
        if (bytesPerSecond <= 0) {
            return -1L;
        }
        return (dataBytes * 1000L) / bytesPerSecond;
    }

    private static boolean asciiAt(byte[] data, int offset, String text) {
        if (offset < 0 || offset + text.length() > data.length) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (data[offset + i] != (byte) text.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static int readShortLE(byte[] data, int offset) {
        return (data[offset] & 0xff) | ((data[offset + 1] & 0xff) << 8);
    }

    private static int readIntLE(byte[] data, int offset) {
        return (data[offset] & 0xff)
                | ((data[offset + 1] & 0xff) << 8)
                | ((data[offset + 2] & 0xff) << 16)
                | ((data[offset + 3] & 0xff) << 24);
    }

    private static String text(Properties meta, String key) {
        String value = meta.getProperty(key);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static long longProperty(Properties meta, String key, long fallback) {
        String value = text(meta, key);
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static boolean booleanProperty(Properties meta, String key, boolean fallback) {
        String value = text(meta, key);
        if (value == null) {
            return fallback;
        }
        return Boolean.parseBoolean(value);
    }

    private static String sanitize(String trackName) {
        String raw = trackName == null ? "" : trackName.trim();
        StringBuilder cleaned = new StringBuilder();
        for (int i = 0; i < raw.length() && cleaned.length() < 60; i++) {
            char c = raw.charAt(i);
            boolean safe = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '-'
                    || c == '_';
            cleaned.append(safe ? c : '_');
        }
        String name = cleaned.toString();
        if (name.isBlank() || name.chars().allMatch(ch -> ch == '_')) {
            return "track";
        }
        return name;
    }

    private static String extensionOf(String format) {
        if (format == null || format.isBlank()) {
            return "wav";
        }
        String cleaned = AsciiText.lower(format.trim());
        if (cleaned.startsWith(".")) {
            cleaned = cleaned.substring(1);
        }
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                safe.append(c);
            }
        }
        if (safe.length() == 0) {
            return "wav";
        }
        return safe.toString();
    }

    private static String extensionFromFile(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return AsciiText.lower(fileName.substring(dot + 1));
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot <= 0) {
            return fileName;
        }
        return fileName.substring(0, dot);
    }
}
