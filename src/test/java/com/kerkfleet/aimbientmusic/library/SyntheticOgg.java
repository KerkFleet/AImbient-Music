package com.kerkfleet.aimbientmusic.library;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes a tiny Ogg Vorbis container with stream info only. These fixtures are
 * a few hundred bytes and are created in temp directories, never committed.
 */
public final class SyntheticOgg {

    private SyntheticOgg() {
    }

    public static Path write(Path file, long durationMillis) throws IOException {
        return write(file, durationMillis, 0);
    }

    public static Path write(Path file, long durationMillis, int paddingBytes) throws IOException {
        Files.write(file, bytes(durationMillis, paddingBytes));
        return file;
    }

    public static byte[] bytes(long durationMillis, int paddingBytes) {
        int sampleRate = 48_000;
        long granule = Math.max(0L, durationMillis) * sampleRate / 1000L;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writePage(out, 0x02, 0L, 1, 0, identPacket(sampleRate));
        writePage(out, 0x04, granule, 1, 1, new byte[] {0});
        byte[] raw = out.toByteArray();
        if (paddingBytes <= 0) {
            return raw;
        }
        byte[] padded = new byte[raw.length + paddingBytes];
        System.arraycopy(raw, 0, padded, 0, raw.length);
        return padded;
    }

    private static byte[] identPacket(int sampleRate) {
        byte[] packet = new byte[30];
        packet[0] = 1;
        packet[1] = 'v';
        packet[2] = 'o';
        packet[3] = 'r';
        packet[4] = 'b';
        packet[5] = 'i';
        packet[6] = 's';
        packet[11] = 1;
        writeIntLE(packet, 12, sampleRate);
        packet[29] = 1;
        return packet;
    }

    private static void writePage(
            ByteArrayOutputStream out,
            int headerType,
            long granule,
            int serial,
            int sequence,
            byte[] payload) {
        out.write('O');
        out.write('g');
        out.write('g');
        out.write('S');
        out.write(0);
        out.write(headerType);
        writeLongLE(out, granule);
        writeIntLE(out, serial);
        writeIntLE(out, sequence);
        writeIntLE(out, 0);
        out.write(1);
        out.write(payload.length);
        out.writeBytes(payload);
    }

    private static void writeIntLE(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >> 8) & 0xff);
        out.write((value >> 16) & 0xff);
        out.write((value >> 24) & 0xff);
    }

    private static void writeIntLE(byte[] dest, int offset, int value) {
        dest[offset] = (byte) (value & 0xff);
        dest[offset + 1] = (byte) ((value >> 8) & 0xff);
        dest[offset + 2] = (byte) ((value >> 16) & 0xff);
        dest[offset + 3] = (byte) ((value >> 24) & 0xff);
    }

    private static void writeLongLE(ByteArrayOutputStream out, long value) {
        for (int i = 0; i < 8; i++) {
            out.write((int) ((value >> (8 * i)) & 0xff));
        }
    }
}
