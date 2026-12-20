package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Reads PCM duration from a WAV header without decoding the whole file.
 *
 * Duration is {@code frames * 1000 / sampleRate}. Only 16-bit PCM is accepted.
 */
final class WavDurationReader {

    private WavDurationReader() {
    }

    /**
     * Reads duration in milliseconds from {@code wavFile}.
     *
     * @param wavFile path to a 16-bit PCM WAV file
     * @return duration in milliseconds
     * @throws IOException if the file is missing, truncated, or not 16-bit PCM
     */
    static long durationMillis(Path wavFile) throws IOException {
        return WavPcmHeader.parse(wavFile).durationMillis();
    }
}
