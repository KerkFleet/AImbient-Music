package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Parsed 16-bit PCM WAV header. Other encodings are rejected.
 */
public final class WavPcmHeader {

    private static final int PCM_FORMAT = 1;
    private static final int HEADER_SCAN_LIMIT = 64 * 1024;

    private final int channels;
    private final int sampleRate;
    private final int bitsPerSample;
    private final int dataOffset;
    private final int dataSize;

    private WavPcmHeader(int channels, int sampleRate, int bitsPerSample, int dataOffset, int dataSize) {
        this.channels = channels;
        this.sampleRate = sampleRate;
        this.bitsPerSample = bitsPerSample;
        this.dataOffset = dataOffset;
        this.dataSize = dataSize;
    }

    /**
     * Parses a 16-bit PCM WAV header from {@code wavFile}.
     *
     * @param wavFile WAV path
     * @return parsed header
     * @throws IOException when the file is missing, truncated, or not 16-bit PCM
     */
    public static WavPcmHeader parse(Path wavFile) throws IOException {
        try (InputStream in = Files.newInputStream(wavFile)) {
            return parse(in, Files.size(wavFile));
        }
    }

    /**
     * Parses a 16-bit PCM WAV header from {@code bytes}.
     *
     * @param bytes WAV bytes
     * @return parsed header
     * @throws IOException when the bytes are truncated or not 16-bit PCM
     */
    public static WavPcmHeader parse(byte[] bytes) throws IOException {
        if (bytes == null) {
            throw new IOException("WAV bytes are missing");
        }
        return parse(new java.io.ByteArrayInputStream(bytes), bytes.length);
    }

    /**
     * True when {@code bytes} start with a valid 16-bit PCM WAV header.
     *
     * @param bytes candidate audio
     * @return whether the header is usable
     */
    public static boolean isValidPcmWav(byte[] bytes) {
        try {
            parse(bytes);
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    /**
     * True when {@code wavFile} starts with a valid 16-bit PCM WAV header.
     *
     * @param wavFile candidate audio
     * @return whether the header is usable
     */
    public static boolean isValidPcmWav(Path wavFile) {
        try {
            parse(wavFile);
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    public int channels() {
        return channels;
    }

    public int sampleRate() {
        return sampleRate;
    }

    public int bitsPerSample() {
        return bitsPerSample;
    }

    public int dataOffset() {
        return dataOffset;
    }

    public int dataSize() {
        return dataSize;
    }

    /**
     * PCM frame count derived from the data chunk.
     *
     * @return frames
     */
    public int totalFrames() {
        int frameSize = channels * (bitsPerSample / 8);
        if (frameSize <= 0) {
            return 0;
        }
        return dataSize / frameSize;
    }

    /**
     * Duration in milliseconds from PCM frames and sample rate.
     *
     * @return duration
     */
    public long durationMillis() {
        if (sampleRate <= 0) {
            return 0L;
        }
        return (totalFrames() * 1000L) / sampleRate;
    }

    private static WavPcmHeader parse(InputStream in, long fileSize) throws IOException {
        byte[] riff = readExact(in, 12);
        if (!startsWith(riff, 0, "RIFF") || !startsWith(riff, 8, "WAVE")) {
            throw new IOException("Not a RIFF WAVE stream");
        }
        int offset = 12;
        Integer channels = null;
        Integer sampleRate = null;
        Integer bits = null;
        Integer format = null;
        while (offset + 8 <= fileSize && offset < HEADER_SCAN_LIMIT) {
            byte[] chunkHead = readExact(in, 8);
            offset += 8;
            int chunkSize = readIntLE(chunkHead, 4);
            if (chunkSize < 0) {
                throw new IOException("Invalid WAV chunk size");
            }
            if (startsWith(chunkHead, 0, "fmt ")) {
                if (chunkSize < 16) {
                    throw new IOException("Truncated WAV fmt chunk");
                }
                byte[] fmt = readExact(in, 16);
                format = readShortLE(fmt, 0);
                channels = readShortLE(fmt, 2);
                sampleRate = readIntLE(fmt, 4);
                bits = readShortLE(fmt, 14);
                skipFully(in, chunkSize - 16);
                offset += chunkSize;
            } else if (startsWith(chunkHead, 0, "data")) {
                if (format == null || channels == null || sampleRate == null || bits == null) {
                    throw new IOException("WAV data chunk appeared before fmt");
                }
                if (format != PCM_FORMAT || bits != 16 || channels < 1 || channels > 2 || sampleRate <= 0) {
                    throw new IOException("Unsupported WAV encoding");
                }
                int available = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, fileSize - offset));
                int dataSize = Math.min(chunkSize, available);
                if (dataSize <= 0) {
                    throw new IOException("WAV data chunk is empty");
                }
                return new WavPcmHeader(channels, sampleRate, bits, offset, dataSize);
            } else {
                skipFully(in, chunkSize);
                offset += chunkSize;
            }
            if ((chunkSize & 1) == 1) {
                skipFully(in, 1);
                offset += 1;
            }
        }
        throw new IOException("WAV data chunk is missing");
    }

    private static byte[] readExact(InputStream in, int length) throws IOException {
        byte[] dest = new byte[length];
        int offset = 0;
        while (offset < length) {
            int read = in.read(dest, offset, length - offset);
            if (read < 0) {
                throw new IOException("Truncated WAV header");
            }
            offset += read;
        }
        return dest;
    }

    private static void skipFully(InputStream in, int length) throws IOException {
        int remaining = Math.max(0, length);
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0L) {
                if (in.read() < 0) {
                    throw new IOException("Truncated WAV chunk");
                }
                remaining--;
            } else {
                remaining -= (int) skipped;
            }
        }
    }

    private static boolean startsWith(byte[] data, int offset, String token) {
        if (data.length < offset + token.length()) {
            return false;
        }
        for (int i = 0; i < token.length(); i++) {
            if (data[offset + i] != token.charAt(i)) {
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
}
