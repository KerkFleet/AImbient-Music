package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Lightweight RMS and peak gain trim for 16-bit PCM WAV tracks.
 *
 * RMS dBFS stands in for vanilla Minecraft loudness (about -22 LUFS). The
 * gain is reduced when the sample peak would exceed full scale. Non-WAV
 * files keep unity gain. Generated tracks store the measured gain in the
 * same-name JSON sidecar. Playback reads that stored gain or the in-memory
 * cache and does not full-file decode on the start path. Older files without
 * a stored gain are measured once off the start path and cached by absolute
 * path, byte size, and last-modified time.
 *
 * OpenAL clamps {@code AL_GAIN} at {@code AL_MAX_GAIN} (1.0 by default), so a
 * boost above unity is applied to decoded PCM with a full-scale clipping guard.
 * Attenuation at or below unity stays on the OpenAL source gain.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class WavLoudnessTrim {

    static final double TARGET_DBFS = -22.0d;

    /** Sidecar key written when a generated WAV is saved. */
    public static final String SIDECAR_GAIN_KEY = "loudnessGain";

    private static final Logger LOGGER = LogManager.getLogger(WavLoudnessTrim.class);
    private static final double FULL_SCALE = 32768.0d;
    private static final double PEAK_LIMIT = 1.0d;
    private static final ConcurrentHashMap<Path, CachedGain> CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Path, CompletableFuture<Float>> IN_FLIGHT = new ConcurrentHashMap<>();
    private static final AtomicLong FULL_FILE_DECODES = new AtomicLong();
    private static final ExecutorService PREPARE_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "aimbient-loudness");
        thread.setDaemon(true);
        return thread;
    });

    private WavLoudnessTrim() {
    }

    /**
     * Linear gain that brings a WAV near {@link #TARGET_DBFS} without clipping.
     * A cache hit for the same path, size, and last-modified time returns the
     * stored gain without decoding the file. A cache miss full-file scans on
     * the caller. Save, scan, and tests use this; playback start uses
     * {@link #gainForPlayback(Path)}.
     *
     * @param file track path, or null
     * @return gain in {@code (0, +inf)}, or 1 when the file is not a WAV or cannot be measured
     */
    public static float gainFor(Path file) {
        if (!isWav(file)) {
            return 1.0f;
        }
        FileStats stats = statsOf(file);
        if (stats != null) {
            CachedGain cached = CACHE.get(stats.path());
            if (cached != null && cached.matches(stats)) {
                return cached.gain();
            }
        }
        try {
            FULL_FILE_DECODES.incrementAndGet();
            float gain = measureFile(file);
            if (stats != null) {
                CACHE.put(stats.path(), new CachedGain(stats.sizeBytes(), stats.modifiedMillis(), gain));
            }
            return gain;
        } catch (IOException | RuntimeException ex) {
            LOGGER.warn("WAV loudness trim skipped: {}", sanitize(String.valueOf(ex)));
            return 1.0f;
        }
    }

    /**
     * Gain for the playback start path. Reads the in-memory cache or a valid
     * sidecar value and never full-file decodes. A miss returns unity until an
     * off-path measure fills the cache.
     *
     * @param file track path, or null
     * @return stored or cached gain, otherwise 1
     */
    public static float gainForPlayback(Path file) {
        if (!isWav(file)) {
            return 1.0f;
        }
        Float ready = readyGain(file);
        return ready == null ? 1.0f : ready.floatValue();
    }

    /**
     * Measures {@code file} when needed, fills the cache, and writes sidecar
     * gain when a sidecar already exists and the tracks folder is writable.
     * Safe to call from scan or save threads. Does not run on the playback
     * start path.
     *
     * @param file track path, or null
     * @return prepared gain, or 1 when the file is not a WAV
     */
    public static float prepareNow(Path file) {
        if (!isWav(file)) {
            return 1.0f;
        }
        Float ready = readyGain(file);
        float gain = ready != null ? ready.floatValue() : gainFor(file);
        writeSidecarGainIfPresent(file, gain);
        return gain;
    }

    /**
     * Schedules {@link #prepareNow(Path)} on the loudness thread when the
     * cache and sidecar do not already hold a usable gain.
     *
     * @param file track path, or null
     * @return future that completes with the prepared gain
     */
    public static CompletableFuture<Float> schedulePrepare(Path file) {
        if (!isWav(file)) {
            return CompletableFuture.completedFuture(Float.valueOf(1.0f));
        }
        Path key = absolute(file);
        if (key == null) {
            return CompletableFuture.completedFuture(Float.valueOf(1.0f));
        }
        Float ready = readyGain(file);
        if (ready != null) {
            return CompletableFuture.completedFuture(ready);
        }
        return IN_FLIGHT.computeIfAbsent(key, ignored -> CompletableFuture.supplyAsync(() -> {
            try {
                return Float.valueOf(prepareNow(file));
            } finally {
                IN_FLIGHT.remove(key);
            }
        }, PREPARE_EXECUTOR));
    }

    /**
     * Waits until a scheduled prepare finishes. Tests use this instead of sleeps.
     *
     * @param file track path
     * @param timeoutMillis wait bound
     * @return true when prepare completed in time
     */
    public static boolean awaitPrepare(Path file, long timeoutMillis) {
        if (!isWav(file)) {
            return true;
        }
        Path key = absolute(file);
        if (key == null) {
            return true;
        }
        CompletableFuture<Float> pending = IN_FLIGHT.get(key);
        if (pending == null) {
            return readyGain(file) != null;
        }
        try {
            pending.get(Math.max(1L, timeoutMillis), TimeUnit.MILLISECONDS);
            return true;
        } catch (Exception ex) {
            LOGGER.debug("WAV loudness prepare wait ended: {}", sanitize(String.valueOf(ex)));
            return false;
        }
    }

    /**
     * Full-file loudness scans performed since the last {@link #resetCache()}.
     * Tests use this to prove cache hits skip decoding.
     *
     * @return scan count
     */
    public static long fullFileDecodeCount() {
        return FULL_FILE_DECODES.get();
    }

    /**
     * Drops cached gains, waits out in-flight prepares, and clears the decode
     * counter. Tests call this between cases.
     */
    public static void resetCache() {
        for (CompletableFuture<Float> pending : IN_FLIGHT.values()) {
            try {
                pending.get(5L, TimeUnit.SECONDS);
            } catch (Exception ex) {
                LOGGER.debug("WAV loudness prepare reset wait ended: {}", sanitize(String.valueOf(ex)));
            }
        }
        IN_FLIGHT.clear();
        CACHE.clear();
        FULL_FILE_DECODES.set(0L);
    }

    /**
     * OpenAL source gain for a loudness trim. Boosts above unity are applied to PCM.
     *
     * @param trimGain measured loudness trim
     * @return trim when it attenuates, otherwise 1
     */
    public static float openAlGain(float trimGain) {
        if (!Float.isFinite(trimGain) || trimGain < 0.0f) {
            return 1.0f;
        }
        return trimGain > 1.0f ? 1.0f : trimGain;
    }

    /**
     * Multiplies decoded PCM by a boost above unity and clamps to 16-bit full scale.
     * Gains at or below unity leave the samples unchanged.
     *
     * @param pcm  interleaved samples, mutated in place
     * @param gain loudness trim
     */
    public static void applyBoost(short[] pcm, float gain) {
        if (pcm == null || pcm.length == 0 || !Float.isFinite(gain) || gain <= 1.0f) {
            return;
        }
        for (int i = 0; i < pcm.length; i++) {
            long scaled = Math.round(pcm[i] * (double) gain);
            if (scaled > Short.MAX_VALUE) {
                scaled = Short.MAX_VALUE;
            } else if (scaled < Short.MIN_VALUE) {
                scaled = Short.MIN_VALUE;
            }
            pcm[i] = (short) scaled;
        }
    }

    /**
     * Reads a usable sidecar gain for {@code file}, or null when missing or malformed.
     *
     * @param file WAV path
     * @return stored gain, or null
     */
    public static Float sidecarGain(Path file) {
        if (!isWav(file)) {
            return null;
        }
        Path sidecar = sidecarFile(file);
        if (sidecar == null || !Files.isRegularFile(sidecar)) {
            return null;
        }
        try {
            Map<String, Object> json = TagParser.readJsonObject(sidecar);
            Float gain = parseGain(first(json, SIDECAR_GAIN_KEY, "loudness_gain"));
            if (gain == null) {
                return null;
            }
            FileStats stats = statsOf(file);
            if (stats != null && !sidecarIdentityMatches(json, stats)) {
                return null;
            }
            return gain;
        } catch (IOException | RuntimeException ex) {
            LOGGER.debug("WAV loudness sidecar skipped: {}", sanitize(String.valueOf(ex)));
            return null;
        }
    }

    static Path sidecarFile(Path audioFile) {
        if (audioFile == null) {
            return null;
        }
        Path fileName = audioFile.getFileName();
        if (fileName == null) {
            return null;
        }
        String name = fileName.toString();
        int dot = name.lastIndexOf('.');
        String base = dot <= 0 ? name : name.substring(0, dot);
        return audioFile.resolveSibling(base + ".json");
    }

    private static Float readyGain(Path file) {
        FileStats stats = statsOf(file);
        if (stats != null) {
            CachedGain cached = CACHE.get(stats.path());
            if (cached != null && cached.matches(stats)) {
                return Float.valueOf(cached.gain());
            }
        }
        Float stored = sidecarGain(file);
        if (stored == null) {
            return null;
        }
        if (stats != null) {
            CACHE.put(stats.path(), new CachedGain(stats.sizeBytes(), stats.modifiedMillis(), stored.floatValue()));
        }
        return stored;
    }

    private static void writeSidecarGainIfPresent(Path file, float gain) {
        Path sidecar = sidecarFile(file);
        if (sidecar == null || !Files.isRegularFile(sidecar)) {
            return;
        }
        Path parent = sidecar.getParent();
        if (parent == null || !Files.isWritable(parent) || !Files.isWritable(sidecar)) {
            return;
        }
        try {
            Map<String, Object> json = new LinkedHashMap<>(TagParser.readJsonObject(sidecar));
            Float existing = parseGain(first(json, SIDECAR_GAIN_KEY, "loudness_gain"));
            FileStats stats = statsOf(file);
            if (existing != null && stats != null && sidecarIdentityMatches(json, stats)
                    && Math.abs(existing.floatValue() - gain) < 0.0001f) {
                return;
            }
            json.put(SIDECAR_GAIN_KEY, Float.valueOf(gain));
            if (stats != null) {
                json.put("loudnessSizeBytes", Long.valueOf(stats.sizeBytes()));
                json.put("loudnessModifiedMillis", Long.valueOf(stats.modifiedMillis()));
            }
            Files.writeString(sidecar, IndexJson.stringify(json), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ex) {
            LOGGER.debug("WAV loudness sidecar write skipped: {}", sanitize(String.valueOf(ex)));
        }
    }

    private static boolean sidecarIdentityMatches(Map<String, Object> json, FileStats stats) {
        Object size = first(json, "loudnessSizeBytes", "loudness_size_bytes");
        Object modified = first(json, "loudnessModifiedMillis", "loudness_modified_millis");
        if (size == null && modified == null) {
            return true;
        }
        long storedSize = IndexJson.asLong(size, Long.MIN_VALUE);
        long storedModified = IndexJson.asLong(modified, Long.MIN_VALUE);
        return storedSize == stats.sizeBytes() && storedModified == stats.modifiedMillis();
    }

    private static Float parseGain(Object value) {
        Double parsed = IndexJson.asDouble(value);
        if (parsed == null || !Double.isFinite(parsed.doubleValue()) || parsed.doubleValue() <= 0.0d) {
            return null;
        }
        return Float.valueOf(parsed.floatValue());
    }

    private static Object first(Map<String, Object> json, String primary, String secondary) {
        if (json.containsKey(primary) && json.get(primary) != null) {
            return json.get(primary);
        }
        return json.get(secondary);
    }

    private static float measureFile(Path file) throws IOException {
        WavPcmHeader header = WavPcmHeader.parse(file);
        int channels = Math.max(1, header.channels());
        int sampleRate = Math.max(1, header.sampleRate());
        int frameSize = channels * 2;
        int chunkFrames = Math.max(1, sampleRate / 10);
        int remainingFrames = header.totalFrames();
        double sumSquares = 0.0d;
        double peak = 0.0d;
        long count = 0L;
        byte[] buffer = new byte[chunkFrames * frameSize];
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            raf.seek(header.dataOffset());
            while (remainingFrames > 0) {
                int frames = Math.min(chunkFrames, remainingFrames);
                int bytes = frames * frameSize;
                raf.readFully(buffer, 0, bytes);
                for (int i = 0; i < bytes; i += 2) {
                    int sample = (buffer[i] & 0xff) | (buffer[i + 1] << 8);
                    double unit = ((short) sample) / FULL_SCALE;
                    double absolute = Math.abs(unit);
                    if (absolute > peak) {
                        peak = absolute;
                    }
                    sumSquares += unit * unit;
                    count++;
                }
                remainingFrames -= frames;
            }
        }
        if (count <= 0L || peak <= 0.0d) {
            return 1.0f;
        }
        double rms = Math.sqrt(sumSquares / (double) count);
        if (rms <= 0.0d) {
            return 1.0f;
        }
        double measured = 20.0d * Math.log10(rms);
        double unclamped = Math.pow(10.0d, (TARGET_DBFS - measured) / 20.0d);
        boolean peakClamped = peak * unclamped > PEAK_LIMIT;
        double gain = peakClamped ? PEAK_LIMIT / peak : unclamped;
        if (!Double.isFinite(gain) || gain < 0.0d) {
            return 1.0f;
        }
        LOGGER.debug(
                "WAV loudness trim measured {} dBFS, target {} dBFS, gain {}, peak clamped {}",
                measured,
                TARGET_DBFS,
                gain,
                peakClamped);
        return (float) gain;
    }

    private static FileStats statsOf(Path file) {
        try {
            Path path = file.toAbsolutePath().normalize();
            return new FileStats(path, Files.size(path), Files.getLastModifiedTime(path).toMillis());
        } catch (IOException | RuntimeException ex) {
            LOGGER.debug("WAV loudness cache identity skipped: {}", sanitize(String.valueOf(ex)));
            return null;
        }
    }

    private static Path absolute(Path file) {
        if (file == null) {
            return null;
        }
        try {
            return file.toAbsolutePath().normalize();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static boolean isWav(Path file) {
        if (file == null) {
            return false;
        }
        Path fileName = file.getFileName();
        if (fileName == null) {
            return false;
        }
        return fileName.toString().toLowerCase(Locale.ROOT).endsWith(".wav");
    }

    private static String sanitize(String value) {
        if (value == null) {
            return null;
        }
        return value.replace('\r', '_').replace('\n', '_');
    }

    private record FileStats(Path path, long sizeBytes, long modifiedMillis) {
    }

    private record CachedGain(long sizeBytes, long modifiedMillis, float gain) {
        boolean matches(FileStats stats) {
            return sizeBytes == stats.sizeBytes() && modifiedMillis == stats.modifiedMillis();
        }
    }
}
