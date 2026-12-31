package com.kerkfleet.aimbientmusic.remote.hosted;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.ContextFingerprintV1;
import com.kerkfleet.aimbientmusic.contract.v1.ContractJson;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;

/**
 * Writes hosted paid generation results into {@code tracks/} with a fingerprint sidecar.
 *
 * Sidecars use the existing {@code TagParser} camelCase JSON keys. A read-only
 * tracks directory logs one WARN and does not crash.
 */
public final class HostedTrackStore {

    private static final Logger LOGGER = LogManager.getLogger(HostedTrackStore.class);

    private final Path tracksDirectory;
    private final AtomicBoolean warnedReadOnly = new AtomicBoolean(false);
    private volatile SessionErrorHub sessionErrors;

    /**
     * @param tracksDirectory {@code config/aimbient-music/tracks/}
     */
    public HostedTrackStore(Path tracksDirectory) {
        this.tracksDirectory = Objects.requireNonNull(tracksDirectory, "tracksDirectory cannot be null")
                .toAbsolutePath()
                .normalize();
    }

    /**
     * Destination {@code .ogg} path for a generated track id.
     *
     * @param trackId generate response track id
     * @return destination, or null when the id cannot be stored
     */
    public Path audioFile(String trackId) {
        String fileName = safeFileName(trackId);
        if (fileName == null) {
            return null;
        }
        Path file = tracksDirectory.resolve(fileName).normalize();
        if (!file.startsWith(tracksDirectory)) {
            return null;
        }
        return file;
    }

    /**
     * Game-session error memory for save failures.
     *
     * @param sessionErrors shared hub, or null to skip notices
     */
    public void setSessionErrors(SessionErrorHub sessionErrors) {
        this.sessionErrors = sessionErrors;
    }

    /**
     * True when generated audio and sidecars can be written.
     *
     * @return writable tracks directory
     */
    public boolean writable() {
        try {
            Files.createDirectories(tracksDirectory);
            if (!Files.isDirectory(tracksDirectory) || !Files.isWritable(tracksDirectory)) {
                warnReadOnly();
                return false;
            }
            return true;
        } catch (IOException | RuntimeException ex) {
            warnReadOnly();
            return false;
        }
    }

    /**
     * Writes the fingerprint sidecar next to a saved {@code .ogg}.
     *
     * @param audioFile saved {@code .ogg}
     * @param fingerprint request or response fingerprint
     * @return true when the sidecar was written
     */
    public boolean persistSidecar(Path audioFile, ContextFingerprintV1 fingerprint) {
        if (audioFile == null || !Files.isRegularFile(audioFile)) {
            return false;
        }
        if (!writable()) {
            deleteQuietly(audioFile);
            return false;
        }
        Path sidecar = sidecarFile(audioFile);
        if (sidecar == null) {
            return false;
        }
        try {
            Files.writeString(sidecar, sidecarJson(fingerprint), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ex) {
            warnReadOnly();
            deleteQuietly(audioFile);
            deleteQuietly(sidecar);
            return false;
        }
        return true;
    }

    static Path sidecarFile(Path audioFile) {
        Path fileName = audioFile.getFileName();
        if (fileName == null) {
            return null;
        }
        String name = fileName.toString();
        int dot = name.lastIndexOf('.');
        String base = dot <= 0 ? name : name.substring(0, dot);
        return audioFile.resolveSibling(base + ".json");
    }

    static String sidecarJson(ContextFingerprintV1 fingerprint) {
        ContextFingerprint domain = fingerprint == null
                ? new ContextFingerprint("", "", java.util.Set.of(), false, "", "", "", false, false, null)
                : fingerprint.toDomain();
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("dimension", domain.dimension());
        json.put("biomeId", domain.biomeId());
        json.put("biomeTags", new ArrayList<>(domain.biomeTags()));
        json.put("underground", Boolean.valueOf(domain.underground()));
        json.put("timeOfDay", domain.timeOfDay());
        json.put("weather", domain.weather());
        json.put("activity", domain.activity());
        json.put("inCombat", Boolean.valueOf(domain.inCombat()));
        json.put("nearBoss", Boolean.valueOf(domain.nearBoss()));
        json.put("structureId", domain.structureId());
        json.put("bossEntityId", domain.bossEntityId());
        json.put("environment", domain.environment());
        json.put("biomeTemperature", domain.biomeTemperature());
        json.put("biomePrecipitation", domain.biomePrecipitation());
        json.put("bossBarActive", Boolean.valueOf(domain.bossBarActive()));
        json.put("highAltitude", Boolean.valueOf(domain.highAltitude()));
        json.put("sheltered", Boolean.valueOf(domain.sheltered()));
        json.put("deepUnderground", Boolean.valueOf(domain.deepUnderground()));
        json.put("nearSettlement", Boolean.valueOf(domain.nearSettlement()));
        json.put("raidActive", Boolean.valueOf(domain.raidActive()));
        json.put("inDanger", Boolean.valueOf(domain.inDanger()));
        json.put("dangerReason", domain.dangerReason());
        json.put("moonPhase", domain.moonPhase());
        json.put("origin", ORIGIN_HOSTED);
        return ContractJson.stringify(json);
    }

    /**
     * Sidecar origin written for tracks saved from a hosted generate response.
     */
    static final String ORIGIN_HOSTED = "hosted";

    /**
     * True when {@code sidecar} records hosted-generate origin.
     *
     * @param sidecar same-name JSON sidecar
     * @return whether the sidecar marks a hosted-generated track
     */
    static boolean hostedOrigin(Path sidecar) {
        if (sidecar == null || !Files.isRegularFile(sidecar)) {
            return false;
        }
        try {
            String text = Files.readString(sidecar, StandardCharsets.UTF_8);
            Object parsed = ContractJson.parse(text);
            if (!(parsed instanceof Map<?, ?> json)) {
                return false;
            }
            Object origin = json.get("origin");
            return ORIGIN_HOSTED.equals(origin);
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    static boolean looksLikeOgg(Path audioFile) {
        try {
            byte[] header = Files.readAllBytes(audioFile);
            return header.length >= 4
                    && header[0] == 'O'
                    && header[1] == 'g'
                    && header[2] == 'g'
                    && header[3] == 'S';
        } catch (IOException ex) {
            return false;
        }
    }

    private void warnReadOnly() {
        SessionErrorHub hub = sessionErrors;
        if (hub != null) {
            hub.markSaveFailed();
        }
        if (warnedReadOnly.compareAndSet(false, true)) {
            LOGGER.warn("Generated track could not be saved; tracks directory is not writable");
        }
    }

    private static String safeFileName(String trackId) {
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

    private static boolean isSafe(char ch) {
        return (ch >= 'a' && ch <= 'z')
                || (ch >= 'A' && ch <= 'Z')
                || (ch >= '0' && ch <= '9')
                || ch == '-'
                || ch == '_';
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            LOGGER.debug("Could not delete unsaved generated file");
        }
    }
}
