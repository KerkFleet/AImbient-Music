package com.kerkfleet.aimbientmusic.library;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads Vorbis duration from Ogg stream info without decoding PCM.
 *
 * Duration is {@code last granule position * 1000 / sampleRate}. The reader
 * walks Ogg pages and the Vorbis identification header only.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
final class VorbisDurationReader {

    private static final byte[] OGG_CAPTURE = {'O', 'g', 'g', 'S'};
    private static final byte[] VORBIS_MAGIC = {'v', 'o', 'r', 'b', 'i', 's'};
    private static final int PAGE_HEADER_SIZE = 27;
    private static final int IDENT_PACKET_SIZE = 30;

    private VorbisDurationReader() {
    }

    /**
     * Reads duration in milliseconds from {@code oggFile}.
     *
     * @param oggFile path to an Ogg Vorbis file
     * @return duration in milliseconds
     * @throws IOException if the file is missing, truncated, or not Vorbis
     */
    static long durationMillis(Path oggFile) throws IOException {
        try (InputStream in = Files.newInputStream(oggFile)) {
            return durationMillis(in);
        }
    }

    static long durationMillis(InputStream in) throws IOException {
        int sampleRate = -1;
        long lastGranule = -1L;
        byte[] header = new byte[PAGE_HEADER_SIZE];
        while (true) {
            int headerRead = readAvailable(in, header, PAGE_HEADER_SIZE);
            if (headerRead == 0) {
                break;
            }
            if (headerRead < PAGE_HEADER_SIZE) {
                if (sampleRate > 0 && lastGranule >= 0L) {
                    break;
                }
                throw new IOException("Truncated Ogg stream");
            }
            if (!startsWith(header, OGG_CAPTURE)) {
                if (sampleRate > 0 && lastGranule >= 0L) {
                    break;
                }
                throw new IOException("Not an Ogg stream");
            }
            long granule = readLongLE(header, 6);
            int segmentCount = header[26] & 0xff;
            byte[] segments = new byte[segmentCount];
            if (!readFully(in, segments, segmentCount)) {
                throw new IOException("Truncated Ogg segment table");
            }
            int payloadSize = 0;
            for (byte segment : segments) {
                payloadSize += segment & 0xff;
            }
            byte[] payload = new byte[payloadSize];
            if (payloadSize > 0 && !readFully(in, payload, payloadSize)) {
                throw new IOException("Truncated Ogg payload");
            }
            if (sampleRate < 0) {
                sampleRate = sampleRateFromIdent(payload);
            }
            if (granule >= 0L) {
                lastGranule = granule;
            }
        }
        if (sampleRate <= 0) {
            throw new IOException("Missing Vorbis identification header");
        }
        if (lastGranule < 0L) {
            throw new IOException("Missing Ogg granule position");
        }
        return (lastGranule * 1000L) / sampleRate;
    }

    private static int sampleRateFromIdent(byte[] payload) throws IOException {
        if (payload.length < IDENT_PACKET_SIZE) {
            return -1;
        }
        if (payload[0] != 1) {
            return -1;
        }
        for (int i = 0; i < VORBIS_MAGIC.length; i++) {
            if (payload[1 + i] != VORBIS_MAGIC[i]) {
                return -1;
            }
        }
        int sampleRate = readIntLE(payload, 12);
        if (sampleRate <= 0) {
            throw new IOException("Invalid Vorbis sample rate");
        }
        return sampleRate;
    }

    private static int readAvailable(InputStream in, byte[] dest, int length) throws IOException {
        int offset = 0;
        while (offset < length) {
            int read = in.read(dest, offset, length - offset);
            if (read < 0) {
                return offset;
            }
            offset += read;
        }
        return offset;
    }

    private static boolean readFully(InputStream in, byte[] dest, int length) throws IOException {
        return length == 0 || readAvailable(in, dest, length) == length;
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static int readIntLE(byte[] data, int offset) {
        return (data[offset] & 0xff)
                | ((data[offset + 1] & 0xff) << 8)
                | ((data[offset + 2] & 0xff) << 16)
                | ((data[offset + 3] & 0xff) << 24);
    }

    private static long readLongLE(byte[] data, int offset) {
        return (data[offset] & 0xffL)
                | ((data[offset + 1] & 0xffL) << 8)
                | ((data[offset + 2] & 0xffL) << 16)
                | ((data[offset + 3] & 0xffL) << 24)
                | ((data[offset + 4] & 0xffL) << 32)
                | ((data[offset + 5] & 0xffL) << 40)
                | ((data[offset + 6] & 0xffL) << 48)
                | ((data[offset + 7] & 0xffL) << 56);
    }
}
