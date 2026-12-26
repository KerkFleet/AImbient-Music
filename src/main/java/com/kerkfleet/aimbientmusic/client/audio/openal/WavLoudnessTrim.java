package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;

/**
 * Lightweight RMS and peak gain trim for 16-bit PCM WAV tracks.
 *
 * RMS dBFS stands in for vanilla Minecraft loudness (about -22 LUFS). The
 * gain is reduced when the sample peak would exceed full scale. Non-WAV
 * files keep unity gain. The scan reads PCM in chunks on the caller, which
 * is the OpenAL streaming thread. Measured gain is cached by absolute path,
 * byte size, and last-modified time so a later open of the same identity
 * skips the full-file scan. Callers must keep the first measure off the
 * Minecraft tick and render threads.
 *
 * OpenAL clamps {@code AL_GAIN} at {@code AL_MAX_GAIN} (1.0 by default), so a
 * boost above unity is applied to decoded PCM with a full-scale clipping guard.
 * Attenuation at or below unity stays on the OpenAL source gain.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class WavLoudnessTrim {

    static final double TARGET_DBFS = -22.0d;

    private static final Logger LOGGER = LogManager.getLogger(WavLoudnessTrim.class);
    private static final double FULL_SCALE = 32768.0d;
    private static final double PEAK_LIMIT = 1.0d;
    private static final ConcurrentHashMap<Path, CachedGain> CACHE = new ConcurrentHashMap<>();
    private static final AtomicLong FULL_FILE_DECODES = new AtomicLong();

    private WavLoudnessTrim() {
    }

    /**
     * Linear gain that brings a WAV near {@link #TARGET_DBFS} without clipping.
     * A cache hit for the same path, size, and last-modified time returns the
     * stored gain without decoding the file.
     *
     * @param file track path, or null
     * @return gain in {@code (0, +inf)}, or 1 when the file is not a WAV or cannot be measured
     */
    static float gainFor(Path file) {
        if (!FormatSelectingDecoder.isWav(file)) {
            return 1.0f;
        }
        FileStats stats = statsOf(file);
        if (stats != null) {
            CachedGain cached = CACHE.get(stats.path());
            if (cached != null && cached.matches(stats)) {
                return cached.gain();
            }
        }
        try (WavStreamDecoder decoder = new WavStreamDecoder()) {
            decoder.open(file);
            FULL_FILE_DECODES.incrementAndGet();
            float gain = gainForOpenWav(decoder);
            if (stats != null) {
                CACHE.put(stats.path(), new CachedGain(stats.sizeBytes(), stats.modifiedMillis(), gain));
            }
            return gain;
        } catch (IOException | RuntimeException ex) {
            LOGGER.warn("WAV loudness trim skipped: {}", LogSanitizer.sanitize(String.valueOf(ex)));
            return 1.0f;
        }
    }

    /**
     * Full-file loudness scans performed since the last {@link #resetCache()}.
     * Tests use this to prove cache hits skip decoding.
     *
     * @return scan count
     */
    static long fullFileDecodeCount() {
        return FULL_FILE_DECODES.get();
    }

    /**
     * Drops cached gains and the decode counter. Tests call this between cases.
     */
    static void resetCache() {
        CACHE.clear();
        FULL_FILE_DECODES.set(0L);
    }

    private static FileStats statsOf(Path file) {
        try {
            Path path = file.toAbsolutePath().normalize();
            return new FileStats(path, Files.size(path), Files.getLastModifiedTime(path).toMillis());
        } catch (IOException | RuntimeException ex) {
            LOGGER.debug("WAV loudness cache identity skipped: {}", LogSanitizer.sanitize(String.valueOf(ex)));
            return null;
        }
    }

    private static float gainForOpenWav(WavStreamDecoder decoder) throws IOException {
        int channels = Math.max(1, decoder.channels());
        int chunk = Math.max(1, decoder.sampleRate() / 10);
        int remaining = decoder.totalFrames();
        double sumSquares = 0.0d;
        double peak = 0.0d;
        long count = 0L;
        while (remaining > 0) {
            short[] pcm = decoder.decodeFrames(Math.min(chunk, remaining));
            if (pcm.length == 0) {
                break;
            }
            for (short sample : pcm) {
                double unit = sample / FULL_SCALE;
                double absolute = Math.abs(unit);
                if (absolute > peak) {
                    peak = absolute;
                }
                sumSquares += unit * unit;
            }
            count += pcm.length;
            remaining -= pcm.length / channels;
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

    /**
     * OpenAL source gain for a loudness trim. Boosts above unity are applied to PCM.
     *
     * @param trimGain measured loudness trim
     * @return trim when it attenuates, otherwise 1
     */
    static float openAlGain(float trimGain) {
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
    static void applyBoost(short[] pcm, float gain) {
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

    private record FileStats(Path path, long sizeBytes, long modifiedMillis) {
    }

    private record CachedGain(long sizeBytes, long modifiedMillis, float gain) {
        boolean matches(FileStats stats) {
            return sizeBytes == stats.sizeBytes() && modifiedMillis == stats.modifiedMillis();
        }
    }
}
