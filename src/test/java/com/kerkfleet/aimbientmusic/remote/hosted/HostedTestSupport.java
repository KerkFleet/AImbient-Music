package com.kerkfleet.aimbientmusic.remote.hosted;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import com.kerkfleet.aimbientmusic.contract.v1.ContractJson;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;

/**
 * Shared hosted-generation test fixtures. Audio bytes stay in temp directories.
 */
final class HostedTestSupport {

    static final String TOKEN = "hosted-test-token-value";

    private HostedTestSupport() {
    }

    static TrackRequest canonicalRequest() {
        ContextFingerprint context = new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:cherry_grove",
                Set.of("minecraft:is_overworld", "aimbientmusic:forest"),
                false,
                "dusk",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.SHORT, PlaybackPriority.AMBIENT, true);
    }

    static byte[] oggBytes() {
        return oggBytes(58_200L);
    }

    static byte[] oggBytes(long durationMillis) {
        int sampleRate = 48_000;
        long granule = Math.max(0L, durationMillis) * sampleRate / 1000L;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writePage(out, 0x02, 0L, 1, 0, identPacket(sampleRate));
        writePage(out, 0x04, granule, 1, 1, new byte[] {0});
        return out.toByteArray();
    }

    static String sha256Hex(byte[] body) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(body));
    }

    static String generateSuccessJson(String downloadUrl, String sha256) {
        return """
                {
                  "schema_version": 1,
                  "track_id": "gen-abc123",
                  "download_url": "%s",
                  "sha256": "%s",
                  "duration_sec": 58.2,
                  "length_bucket": "SHORT",
                  "loopable": true,
                  "fingerprint": {
                    "schema_version": 1,
                    "dimension": "minecraft:overworld",
                    "biome": "minecraft:cherry_grove",
                    "biome_tags": ["minecraft:is_overworld", "aimbientmusic:forest"],
                    "underground": false,
                    "time_of_day": "dusk",
                    "weather": "clear",
                    "activity": "exploring",
                    "in_combat": false,
                    "boss": false,
                    "structure_id": null
                  },
                  "credits_remaining": 41,
                  "extra": "ignored"
                }
                """.formatted(downloadUrl, sha256);
    }

    static String libraryPassStatus(String catalogUrl) {
        return """
                {
                  "schema_version": 1,
                  "tier": "LIBRARY_PASS",
                  "generation_allowed": true,
                  "credits_remaining": 42,
                  "catalog_url": "%s"
                }
                """.formatted(catalogUrl);
    }

    static String freeStatus() {
        return """
                {
                  "schema_version": 1,
                  "tier": "FREE",
                  "generation_allowed": false,
                  "credits_remaining": null,
                  "catalog_url": null
                }
                """;
    }

    static LocalTrackLibrary newLibrary(Path tracks) throws Exception {
        Files.createDirectories(tracks);
        LocalTrackLibrary library = new LocalTrackLibrary(tracks);
        library.scanNow();
        return library;
    }

    static void await(HostedGenerationPort port, String requestId) {
        port.await(requestId, 10, TimeUnit.SECONDS);
    }

    static String fixture(String relative) throws Exception {
        return Files.readString(Path.of(relative), StandardCharsets.UTF_8);
    }

    static java.util.Map<String, Object> parseObject(String json) {
        Object parsed = ContractJson.parse(json);
        if (!(parsed instanceof java.util.Map<?, ?> map)) {
            throw new IllegalArgumentException("Expected JSON object");
        }
        java.util.Map<String, Object> copy = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
            copy.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return copy;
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
