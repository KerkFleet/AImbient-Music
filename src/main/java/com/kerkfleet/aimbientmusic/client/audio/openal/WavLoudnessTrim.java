package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.io.IOException;
import java.nio.file.Path;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;

/**
 * Lightweight RMS and peak gain trim for 16-bit PCM WAV tracks.
 *
 * RMS dBFS stands in for vanilla Minecraft loudness (about -22 LUFS). The
 * gain is reduced when the sample peak would exceed full scale. Non-WAV
 * files keep unity gain. The scan reads PCM in chunks on the caller, which
 * is the OpenAL streaming thread.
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

    private WavLoudnessTrim() {
    }

    /**
     * Linear gain that brings a WAV near {@link #TARGET_DBFS} without clipping.
     *
     * @param file track path, or null
     * @return gain in {@code (0, +inf)}, or 1 when the file is not a WAV or cannot be measured
     */
    static float gainFor(Path file) {
        if (!FormatSelectingDecoder.isWav(file)) {
            return 1.0f;
        }
        try (WavStreamDecoder decoder = new WavStreamDecoder()) {
            decoder.open(file);
            return gainForOpenWav(decoder);
        } catch (IOException | RuntimeException ex) {
            LOGGER.warn("WAV loudness trim skipped: {}", LogSanitizer.sanitize(String.valueOf(ex)));
            return 1.0f;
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
}
