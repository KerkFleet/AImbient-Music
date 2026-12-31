package com.kerkfleet.aimbientmusic.configuration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex;
import com.kerkfleet.aimbientmusic.domain.models.FlaggedTrackIndex.FlaggedTrack;

/**
 * Loads and atomically writes {@code config/aimbient-music/flagged-tracks.yml}.
 *
 * A missing file means no flags. A malformed file logs one WARN, is treated as
 * empty, and is never overwritten. Writes run on the supplied executor so the
 * tick and render threads never touch the disk.
 */
public final class FlaggedTracksStore {

    static final String FILE_NAME = "flagged-tracks.yml";
    static final String HEADER =
            "# Tracks flagged with the Flag & Skip hotkey. Delete an entry to allow it again.\n";

    private static final Logger LOGGER = LogManager.getLogger(FlaggedTracksStore.class);

    private final Path file;
    private final FlaggedTrackIndex index;
    private final Executor executor;
    private final AtomicMover mover;
    private final AtomicBoolean malformedWarned = new AtomicBoolean(false);
    private volatile boolean malformed;
    private volatile boolean loaded;

    /**
     * Store for {@code configDirectory/aimbient-music/flagged-tracks.yml}.
     *
     * @param configDirectory Minecraft {@code config} directory
     * @param index           in-memory flags shared with the library
     * @param executor        disk executor; writes never run on the caller
     */
    public FlaggedTracksStore(Path configDirectory, FlaggedTrackIndex index, Executor executor) {
        this(configDirectory, index, executor, FlaggedTracksStore::moveAtomically);
    }

    FlaggedTracksStore(
            Path configDirectory, FlaggedTrackIndex index, Executor executor, AtomicMover mover) {
        Objects.requireNonNull(configDirectory, "configDirectory");
        this.file = configDirectory.resolve("aimbient-music").resolve(FILE_NAME);
        this.index = Objects.requireNonNull(index, "index");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.mover = Objects.requireNonNull(mover, "mover");
    }

    /**
     * Flagged-tracks file path.
     *
     * @return yaml path
     */
    public Path file() {
        return file;
    }

    /**
     * True when the on-disk file could not be parsed. New flags stay in memory
     * for the skip, but the file is left untouched.
     *
     * @return malformed state
     */
    public boolean malformed() {
        return malformed;
    }

    /**
     * Loads flags from disk. Missing file → empty. Malformed → WARN once and
     * empty. Safe to call from session start; not from the tick thread.
     */
    public synchronized void load() {
        loaded = true;
        malformed = false;
        if (!Files.exists(file)) {
            index.replaceAll(List.of());
            return;
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            List<FlaggedTrack> parsed = parse(text);
            index.replaceAll(parsed);
        } catch (IOException | RuntimeException failure) {
            malformed = true;
            index.replaceAll(List.of());
            warnMalformedOnce(failure.getMessage());
        }
    }

    /**
     * Records a flag in memory immediately. Persistence is queued on the disk
     * executor unless the file is malformed.
     *
     * @param trackId library track id
     * @param sha256  digest when known
     * @return true when this id was newly stored
     */
    public boolean flag(String trackId, String sha256) {
        if (!loaded) {
            load();
        }
        boolean changed = index.flag(trackId, sha256);
        if (malformed) {
            return changed;
        }
        persistAsync();
        return changed;
    }

    /**
     * Reloads from disk after a player edits or deletes the file. Tests call
     * this to prove that removing an entry restores the track.
     */
    public synchronized void reload() {
        load();
    }

    void persistAsync() {
        executor.execute(this::persistNow);
    }

    synchronized void persistNow() {
        if (malformed) {
            return;
        }
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path temp = file.resolveSibling(FILE_NAME + ".tmp");
            Files.writeString(temp, render(index.snapshot()), StandardCharsets.UTF_8);
            mover.move(temp, file);
        } catch (IOException failure) {
            LOGGER.warn("Could not write flagged tracks: {}", failure.getMessage());
            try {
                Files.deleteIfExists(file.resolveSibling(FILE_NAME + ".tmp"));
            } catch (IOException cleanup) {
                LOGGER.debug("Could not delete flagged-tracks temp file: {}", cleanup.getMessage());
            }
        }
    }

    static List<FlaggedTrack> parse(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("flagged-tracks.yml is empty");
        }
        Yaml yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
        Object loadedYaml = yaml.load(text);
        if (!(loadedYaml instanceof Map<?, ?> root)) {
            throw new IllegalArgumentException("flagged-tracks.yml must be a mapping");
        }
        Object flagged = root.get("flagged");
        if (flagged == null) {
            return List.of();
        }
        if (!(flagged instanceof List<?> rows)) {
            throw new IllegalArgumentException("flagged must be a list");
        }
        List<FlaggedTrack> entries = new ArrayList<>();
        for (Object row : rows) {
            if (!(row instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("flagged entries must be mappings");
            }
            Object idValue = map.get("id");
            if (!(idValue instanceof String id) || id.isBlank()) {
                throw new IllegalArgumentException("flagged entry is missing id");
            }
            Object shaValue = map.get("sha256");
            String sha = shaValue instanceof String textSha ? textSha : "";
            entries.add(new FlaggedTrack(id.trim(), sha));
        }
        return entries;
    }

    static String render(List<FlaggedTrack> entries) {
        StringBuilder out = new StringBuilder(HEADER);
        out.append("flagged:\n");
        if (entries == null || entries.isEmpty()) {
            return out.toString();
        }
        for (FlaggedTrack entry : entries) {
            out.append("  - id: \"").append(escape(entry.id())).append("\"\n");
            if (entry.sha256() != null && !entry.sha256().isBlank()) {
                out.append("    sha256: \"").append(escape(entry.sha256())).append("\"\n");
            }
        }
        return out.toString();
    }

    private void warnMalformedOnce(String detail) {
        if (malformedWarned.compareAndSet(false, true)) {
            LOGGER.warn("flagged-tracks.yml is malformed; treating as empty and leaving the file unchanged: {}",
                    detail);
        }
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static void moveAtomically(Path temp, Path destination) throws IOException {
        try {
            Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temp, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Atomic replace used by tests to simulate a failed write.
     */
    @FunctionalInterface
    interface AtomicMover {
        void move(Path temp, Path destination) throws IOException;
    }
}
