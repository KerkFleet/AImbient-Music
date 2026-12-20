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
}
