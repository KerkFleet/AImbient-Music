package com.kerkfleet.aimbientmusic.library;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes a tiny 16-bit PCM WAV. Fixtures stay in temp directories and are never committed.
 */
public final class SyntheticWav {

    private SyntheticWav() {
    }

    public static Path write(Path file, long durationMillis) throws IOException {
        Files.write(file, bytes(durationMillis, 1, 8_000, 16, 1));
        return file;
    }

    public static byte[] bytes(long durationMillis) {
        return bytes(durationMillis, 1, 8_000, 16, 1);
    }

    public static byte[] stereoBytes(long durationMillis, int sampleRate) {
        return bytes(durationMillis, 2, sampleRate, 16, 1);
    }

    public static byte[] unsupportedEncodingBytes() {
        return bytes(200L, 1, 8_000, 8, 1);
    }

    /**
     * File length of a 16-bit stereo 44.1 kHz PCM WAV lasting {@code durationSeconds}.
     *
     * @param durationSeconds positive duration
     * @return byte length including the 44-byte header
     */
    public static int stereoPcmFileBytes(int durationSeconds) {
        if (durationSeconds <= 0) {
            throw new IllegalArgumentException("durationSeconds must be positive");
        }
        long dataSize = (long) durationSeconds * 44_100L * 4L;
        long total = 44L + dataSize;
        if (total > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("WAV is larger than a byte array");
        }
        return (int) total;
    }

    /**
     * Silent 16-bit stereo 44.1 kHz PCM WAV of exactly {@code totalBytes}.
     *
     * @param totalBytes file length, header plus a positive multiple of a 4-byte frame
     * @return WAV bytes
     */
    public static byte[] stereoSilence(int totalBytes) {
        int dataSize = totalBytes - 44;
        if (dataSize <= 0 || (dataSize % 4) != 0) {
            throw new IllegalArgumentException("totalBytes must leave a positive 16-bit stereo data chunk");
        }
        byte[] wav = new byte[totalBytes];
        wav[0] = 'R';
        wav[1] = 'I';
        wav[2] = 'F';
        wav[3] = 'F';
        putIntLE(wav, 4, 36 + dataSize);
        wav[8] = 'W';
        wav[9] = 'A';
        wav[10] = 'V';
        wav[11] = 'E';
        wav[12] = 'f';
        wav[13] = 'm';
        wav[14] = 't';
        wav[15] = ' ';
        putIntLE(wav, 16, 16);
        putShortLE(wav, 20, 1);
        putShortLE(wav, 22, 2);
        putIntLE(wav, 24, 44_100);
        putIntLE(wav, 28, 44_100 * 4);
        putShortLE(wav, 32, 4);
        putShortLE(wav, 34, 16);
        wav[36] = 'd';
        wav[37] = 'a';
        wav[38] = 't';
        wav[39] = 'a';
        putIntLE(wav, 40, dataSize);
        return wav;
    }

    public static byte[] bytes(long durationMillis, int channels, int sampleRate, int bits, int format) {
        int frameSize = Math.max(1, channels * Math.max(1, bits / 8));
        int frames = (int) Math.max(1L, Math.max(0L, durationMillis) * sampleRate / 1000L);
        int dataSize = frames * frameSize;
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataSize);
        writeAscii(out, "RIFF");
        writeIntLE(out, 36 + dataSize);
        writeAscii(out, "WAVE");
        writeAscii(out, "fmt ");
        writeIntLE(out, 16);
        writeShortLE(out, format);
        writeShortLE(out, channels);
        writeIntLE(out, sampleRate);
        writeIntLE(out, sampleRate * frameSize);
        writeShortLE(out, frameSize);
        writeShortLE(out, bits);
        writeAscii(out, "data");
        writeIntLE(out, dataSize);
        for (int i = 0; i < dataSize; i++) {
            out.write(i & 0xff);
        }
        return out.toByteArray();
    }

    private static void writeAscii(ByteArrayOutputStream out, String text) {
        for (int i = 0; i < text.length(); i++) {
            out.write(text.charAt(i));
        }
    }

    private static void writeShortLE(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
    }

    private static void writeIntLE(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }

    private static void putShortLE(byte[] dest, int offset, int value) {
        dest[offset] = (byte) (value & 0xff);
        dest[offset + 1] = (byte) ((value >> 8) & 0xff);
    }

    private static void putIntLE(byte[] dest, int offset, int value) {
        dest[offset] = (byte) (value & 0xff);
        dest[offset + 1] = (byte) ((value >> 8) & 0xff);
        dest[offset + 2] = (byte) ((value >> 16) & 0xff);
        dest[offset + 3] = (byte) ((value >> 24) & 0xff);
    }
}
