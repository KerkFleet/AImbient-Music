package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Scans the tracks directory for {@code .ogg} and {@code .wav} files and builds index rows.
 *
 * Folder import accepts untagged files, same-name {@code .json} tags, and
 * {@code <bucket>_<tag>_name.ogg} / {@code .wav}. Existing {@code .properties} sidecars are
 * read for one-time migration and are not deleted.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class LibraryScanner {

    private static final Logger LOGGER = LogManager.getLogger(LibraryScanner.class);

    private final Path tracksDirectory;

    /**
     * Creates a scanner for {@code tracksDirectory}.
     *
     * @param tracksDirectory directory that holds imported tracks
     */
    public LibraryScanner(Path tracksDirectory) {
        this.tracksDirectory = tracksDirectory.toAbsolutePath().normalize();
    }

    /**
     * Lists {@code .ogg} files currently in the tracks directory.
     *
     * @return audio files, or an empty list when the directory is missing
     */
    public List<Path> listOggFiles() {
        return listAudioFiles().stream()
                .filter(path -> {
                    Path name = path.getFileName();
                    return name != null && isOgg(name.toString());
                })
                .toList();
    }

    /**
     * Lists {@code .ogg} and {@code .wav} files currently in the tracks directory.
     *
     * @return audio files, or an empty list when the directory is missing
     */
    public List<Path> listAudioFiles() {
        if (!Files.isDirectory(tracksDirectory)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(tracksDirectory)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(path -> {
                        Path name = path.getFileName();
                        return name != null && isAudio(name.toString());
                    })
                    .map(path -> path.toAbsolutePath().normalize())
                    .toList();
        } catch (IOException ex) {
            LOGGER.warn("Could not list tracks directory: {}", ex.getMessage());
            return List.of();
        }
    }

    /**
     * Builds an index row for {@code oggFile}.
     *
     * @param oggFile audio file to import
     * @param migrateProperties when true, read a same-name {@code .properties} sidecar
     * @return indexed track, or null when the file cannot be read
     */
    public IndexedTrack importFile(Path oggFile, boolean migrateProperties) {
        try {
            Path file = oggFile.toAbsolutePath().normalize();
            Path fileNamePath = file.getFileName();
            if (fileNamePath == null) {
                LOGGER.warn("Skipping track with no file name: {}", oggFile);
                return null;
            }
            String fileName = fileNamePath.toString();
            String base = TagParser.stripExtension(fileName);
            Path jsonTags = file.resolveSibling(base + ".json");
            Path properties = file.resolveSibling(base + ".properties");

            TagParser.FilenameTags filenameTags = TagParser.fromFileName(fileName);
            ContextFingerprint tags = filenameTags.tags();
            TrackLengthBucket namedBucket = filenameTags.bucket();
            boolean local = true;
            String id = base;

            if (migrateProperties && Files.isRegularFile(properties)) {
                tags = TagParser.fromProperties(properties);
                local = !TagParser.generatedFromProperties(properties);
                String sidecarId = TagParser.idFromProperties(properties);
                if (sidecarId != null) {
                    id = sidecarId;
                }
            }
            TrackLengthBucket sidecarBucket = null;
            if (Files.isRegularFile(jsonTags)) {
                Map<String, Object> sidecar = TagParser.readJsonObject(jsonTags);
                tags = TagParser.fromJson(sidecar);
                sidecarBucket = TagParser.bucketFromJson(sidecar);
            }

            long durationMillis = readDuration(file, properties, migrateProperties);
            TrackLengthBucket bucket = namedBucket != null
                    ? namedBucket
                    : sidecarBucket != null
                            ? sidecarBucket
                            : TrackBuckets.fromDuration(durationMillis);
            long sizeBytes = Files.size(file);
            long modifiedMillis = Files.getLastModifiedTime(file).toMillis();
            return new IndexedTrack(
                    id,
                    file,
                    durationMillis,
                    bucket,
                    tags,
                    false,
                    local,
                    sizeBytes,
                    modifiedMillis,
                    0,
                    0L);
        } catch (IOException | RuntimeException ex) {
            LOGGER.warn("Skipping unreadable track {}: {}", oggFile, ex.getMessage());
            return null;
        }
    }

    /**
     * Rebuilds index rows from every {@code .ogg} and {@code .wav} file on disk.
     *
     * @param migrateProperties when true, migrate {@code .properties} sidecars
     * @return imported tracks
     */
    public List<IndexedTrack> scanAll(boolean migrateProperties) {
        List<IndexedTrack> imported = new ArrayList<>();
        for (Path oggFile : listAudioFiles()) {
            IndexedTrack track = importFile(oggFile, migrateProperties);
            if (track != null) {
                imported.add(track);
            }
        }
        return imported;
    }

    static boolean isOgg(String fileName) {
        return fileName.toLowerCase(Locale.ROOT).endsWith(".ogg");
    }

    static boolean isWav(String fileName) {
        return fileName.toLowerCase(Locale.ROOT).endsWith(".wav");
    }

    static boolean isAudio(String fileName) {
        return isOgg(fileName) || isWav(fileName);
    }

    private static long readDuration(Path audioFile, Path properties, boolean migrateProperties)
            throws IOException {
        Path fileName = audioFile.getFileName();
        boolean wav = fileName != null && isWav(fileName.toString());
        try {
            return wav
                    ? WavDurationReader.durationMillis(audioFile)
                    : VorbisDurationReader.durationMillis(audioFile);
        } catch (IOException audioError) {
            if (migrateProperties && Files.isRegularFile(properties)) {
                long sidecarDuration = TagParser.durationFromProperties(properties);
                if (sidecarDuration >= 0L) {
                    return sidecarDuration;
                }
            }
            throw audioError;
        }
    }
}
