package com.kerkfleet.aimbientmusic.remote.hosted;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Remembers track ids saved from hosted generate responses.
 *
 * Eligibility uses this origin record, not UUID shape alone. Offline-zip
 * copies and other {@code tracks/} files stay unmarked.
 */
public final class HostedGeneratedIndex {

    static final String FILE_NAME = "hosted-generated-tracks.yml";

    private static final Logger LOGGER = LogManager.getLogger(HostedGeneratedIndex.class);

    private final Path file;
    private final Path tracksDirectory;
    private final Set<String> ids = new LinkedHashSet<>();
    private boolean loaded;

    /**
     * @param configDirectory Minecraft {@code config} directory
     * @param tracksDirectory {@code config/aimbient-music/tracks/}
     */
    public HostedGeneratedIndex(Path configDirectory, Path tracksDirectory) {
        Objects.requireNonNull(configDirectory, "configDirectory");
        this.file = configDirectory.resolve("aimbient-music").resolve(FILE_NAME);
        this.tracksDirectory = Objects.requireNonNull(tracksDirectory, "tracksDirectory")
                .toAbsolutePath()
                .normalize();
    }

    /**
     * Loads recorded ids and recovers any {@code tracks/} sidecar marked hosted.
     * Call off the tick thread.
     */
    public synchronized void load() {
        ids.clear();
        readFile();
        recoverFromSidecars();
        loaded = true;
    }

    /**
     * Loads once. Safe to call from the remote executor before a flag report.
     */
    public synchronized void loadIfNeeded() {
        if (!loaded) {
            load();
        }
    }

    /**
     * Records a hosted generate-response id after the {@code .ogg} is saved.
     *
     * @param trackId generate-response track id
     */
    public synchronized void record(String trackId) {
        String id = canonicalUuid(trackId);
        if (id == null) {
            return;
        }
        if (!loaded) {
            load();
        }
        if (ids.add(id)) {
            persistNow();
        }
    }

    /**
     * True when {@code trackId} was saved from a hosted generate response.
     *
     * @param trackId library track id
     * @return hosted-generated origin
     */
    public synchronized boolean contains(String trackId) {
        String id = canonicalUuid(trackId);
        return id != null && ids.contains(id);
    }

    /**
     * Canonical UUID text, or null when {@code trackId} is not a UUID.
     *
     * @param trackId candidate id
     * @return lowercase UUID, or null
     */
    public static String canonicalUuid(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(trackId.trim()).toString();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    Path file() {
        return file;
    }

    private void readFile() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
            Object loaded = yaml.load(text);
            if (!(loaded instanceof Map<?, ?> root)) {
                return;
            }
            Object listed = root.get("hosted_generated");
            if (!(listed instanceof List<?> rows)) {
                return;
            }
            for (Object row : rows) {
                if (row instanceof String id) {
                    String canonical = canonicalUuid(id);
                    if (canonical != null) {
                        ids.add(canonical);
                    }
                }
            }
        } catch (IOException | RuntimeException ex) {
            LOGGER.debug("Could not read hosted-generated track ids: {}", ex.getMessage());
        }
    }

    private void recoverFromSidecars() {
        if (!Files.isDirectory(tracksDirectory)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(tracksDirectory, "*.ogg")) {
            for (Path audio : stream) {
                Path name = audio.getFileName();
                if (name == null) {
                    continue;
                }
                String fileName = name.toString();
                String base = fileName.substring(0, fileName.length() - 4);
                String id = canonicalUuid(base);
                if (id == null) {
                    continue;
                }
                Path sidecar = audio.resolveSibling(base + ".json");
                if (HostedTrackStore.hostedOrigin(sidecar)) {
                    ids.add(id);
                }
            }
        } catch (IOException ex) {
            LOGGER.debug("Could not scan hosted-generated sidecars: {}", ex.getMessage());
        }
    }

    private void persistNow() {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            StringBuilder out = new StringBuilder();
            out.append("# Track ids saved from hosted generate responses.\n");
            out.append("hosted_generated:\n");
            for (String id : ids) {
                out.append("  - \"").append(id).append("\"\n");
            }
            Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            LOGGER.debug("Could not write hosted-generated track ids: {}", ex.getMessage());
        }
    }
}
