package com.kerkfleet.aimbientmusic.remote.stability;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.contract.v1.ContractJson;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.library.WavLoudnessTrim;
import com.kerkfleet.aimbientmusic.library.WavPcmHeader;

/**
 * Writes BYOK Stability {@code .wav} results into {@code tracks/} with a fingerprint sidecar.
 *
 * Sidecars use the existing {@code TagParser} camelCase JSON keys. Invalid WAV
 * headers and disk write failures return null so the generation port can count
 * them as failed saves.
 */
public final class StabilityTrackStore {

    private static final Logger LOGGER = LogManager.getLogger(StabilityTrackStore.class);

    private final Path tracksDirectory;
    private final AtomicBoolean warnedReadOnly = new AtomicBoolean(false);
    private final AtomicBoolean warnedInvalidWav = new AtomicBoolean(false);
    private volatile SessionErrorHub sessionErrors;

    /**
     * @param tracksDirectory {@code config/aimbient-music/tracks/}
     */
    public StabilityTrackStore(Path tracksDirectory) {
        this.tracksDirectory = Objects.requireNonNull(tracksDirectory, "tracksDirectory cannot be null")
                .toAbsolutePath()
                .normalize();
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
     * Saves a validated PCM WAV and fingerprint sidecar.
     *
     * @param wavBytes    Stability WAV response
     * @param fingerprint request fingerprint
     * @return saved {@code .wav} path, or null when nothing was written
     */
    public Path persist(byte[] wavBytes, ContextFingerprint fingerprint) {
        return persist(wavBytes, fingerprint, null);
    }

    /**
     * Saves a validated PCM WAV and fingerprint sidecar, recording {@code bucket}
     * when the generation target was clamped.
     *
     * @param wavBytes    Stability WAV response
     * @param fingerprint request fingerprint
     * @param bucket      recorded length bucket, or null to omit
     * @return saved {@code .wav} path, or null when nothing was written
     */
    public Path persist(byte[] wavBytes, ContextFingerprint fingerprint, TrackLengthBucket bucket) {
        if (!WavPcmHeader.isValidPcmWav(wavBytes)) {
            warnInvalidWav();
            return null;
        }
        if (!writable()) {
            return null;
        }
        String id = "byok-" + UUID.randomUUID().toString().replace("-", "");
        Path audio = tracksDirectory.resolve(id + ".wav").normalize();
        if (!audio.startsWith(tracksDirectory)) {
            return null;
        }
        Path sidecar = audio.resolveSibling(id + ".json");
        try {
            Files.write(audio, wavBytes);
            float loudnessGain = WavLoudnessTrim.gainFor(audio);
            Files.writeString(
                    sidecar,
                    sidecarJson(fingerprint, bucket, loudnessGain, audio),
                    StandardCharsets.UTF_8);
            return audio;
        } catch (IOException | RuntimeException ex) {
            warnReadOnly();
            deleteQuietly(audio);
            deleteQuietly(sidecar);
            return null;
        }
    }

    /**
     * Temp path for a streamed generation body. The file is not created yet.
     *
     * @return {@code .part} path under {@code tracks/}, or null when unwritable
     */
    public Path incomingTempFile() {
        if (!writable()) {
            return null;
        }
        Path temp = tracksDirectory.resolve(".incoming-" + UUID.randomUUID() + ".part").normalize();
        if (!temp.startsWith(tracksDirectory)) {
            return null;
        }
        return temp;
    }

    /**
     * Moves a validated streamed WAV into {@code tracks/} and writes the sidecar.
     *
     * Invalid files and leftover temps are deleted. Nothing is indexed here.
     *
     * @param wavFile     streamed WAV temp file
     * @param fingerprint request fingerprint
     * @param bucket      recorded length bucket, or null to omit
     * @return saved {@code .wav} path, or null when nothing was kept
     */
    public Path persist(Path wavFile, ContextFingerprint fingerprint, TrackLengthBucket bucket) {
        if (wavFile == null || !WavPcmHeader.isValidPcmWav(wavFile)) {
            warnInvalidWav();
            if (wavFile != null) {
                deleteQuietly(wavFile);
            }
            return null;
        }
        if (!writable()) {
            deleteQuietly(wavFile);
            return null;
        }
        String id = "byok-" + UUID.randomUUID().toString().replace("-", "");
        Path audio = tracksDirectory.resolve(id + ".wav").normalize();
        if (!audio.startsWith(tracksDirectory)) {
            deleteQuietly(wavFile);
            return null;
        }
        Path sidecar = audio.resolveSibling(id + ".json");
        try {
            moveAtomically(wavFile, audio);
            float loudnessGain = WavLoudnessTrim.gainFor(audio);
            Files.writeString(
                    sidecar,
                    sidecarJson(fingerprint, bucket, loudnessGain, audio),
                    StandardCharsets.UTF_8);
            return audio;
        } catch (IOException | RuntimeException ex) {
            warnReadOnly();
            deleteQuietly(wavFile);
            deleteQuietly(audio);
            deleteQuietly(sidecar);
            return null;
        }
    }

    private static void moveAtomically(Path source, Path destination) throws IOException {
        try {
            Files.move(source, destination, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, destination);
        }
    }

    static String sidecarJson(ContextFingerprint fingerprint) {
        return sidecarJson(fingerprint, null);
    }

    static String sidecarJson(ContextFingerprint fingerprint, TrackLengthBucket bucket) {
        return sidecarJson(fingerprint, bucket, null, null);
    }

    static String sidecarJson(
            ContextFingerprint fingerprint,
            TrackLengthBucket bucket,
            Float loudnessGain,
            Path audioFile) {
        ContextFingerprint domain = fingerprint == null
                ? new ContextFingerprint("", "", java.util.Set.of(), false, "", "", "", false, false, null)
                : fingerprint;
        Map<String, Object> json = new LinkedHashMap<>();
        if (bucket != null) {
            json.put("bucket", bucket.name());
        }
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
        if (loudnessGain != null && Float.isFinite(loudnessGain.floatValue()) && loudnessGain.floatValue() > 0.0f) {
            json.put(WavLoudnessTrim.SIDECAR_GAIN_KEY, loudnessGain);
            putLoudnessIdentity(json, audioFile);
        }
        return ContractJson.stringify(json);
    }

    private static void putLoudnessIdentity(Map<String, Object> json, Path audioFile) {
        if (audioFile == null) {
            return;
        }
        try {
            json.put("loudnessSizeBytes", Long.valueOf(Files.size(audioFile)));
            json.put("loudnessModifiedMillis", Long.valueOf(Files.getLastModifiedTime(audioFile).toMillis()));
        } catch (IOException ex) {
            LOGGER.debug("WAV loudness sidecar identity skipped: {}", ex.getMessage());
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

    private void warnInvalidWav() {
        if (warnedInvalidWav.compareAndSet(false, true)) {
            LOGGER.warn("Stability response was not a valid PCM WAV; nothing was saved");
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            LOGGER.debug("Could not delete unsaved generated file");
        }
    }
}
