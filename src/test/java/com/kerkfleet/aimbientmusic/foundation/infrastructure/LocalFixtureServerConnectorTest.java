package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Tests that the local fixture builds a short WAV without a socket.
 *
 * @author KerkFleet
 */
class LocalFixtureServerConnectorTest {

    @Test
    @DisplayName("Should build a short in-memory WAV without a socket")
    void shouldBuildShortWavWithoutSocket() throws IOException {
        LocalFixtureServerConnector connector = new LocalFixtureServerConnector();
        assertNoNetworkReference(LocalFixtureServerConnector.class);

        long started = System.nanoTime();
        byte[] first = connector.generateTrack(null, 30).join();
        byte[] second = connector.generateTrack((IGameContext) null, 0).join();
        long elapsedMs = (System.nanoTime() - started) / 1_000_000L;

        assertTrue(elapsedMs < 1000L);
        assertArrayEquals(first, second);
        assertEquals("RIFF", ascii(first, 0, 4));
        assertEquals("WAVE", ascii(first, 8, 4));
        assertEquals("fmt ", ascii(first, 12, 4));
        assertEquals("data", ascii(first, 36, 4));
        int sampleRate = readIntLE(first, 24);
        int channels = readShortLE(first, 22);
        int bits = readShortLE(first, 34);
        int dataBytes = readIntLE(first, 40);
        assertEquals(1, channels);
        assertEquals(16, bits);
        assertEquals(sampleRate * channels * (bits / 8) * connector.getMaxTrackDuration(), dataBytes);
        assertEquals(44 + dataBytes, first.length);
        assertTrue(connector.isServerAvailable().join());
        assertTrue(connector.getServerStatus().join().isAvailable());
        assertEquals("local-fixture", connector.getServerStatus().join().getVersion());
        assertEquals(0L, connector.getConnectionTimeout());
        assertDoesNotThrow(() -> connector.estimateGenerationTime(30).join());
        assertTrue(connector.cancelGeneration("none").join());
    }

    @Test
    @DisplayName("Should refuse generation after the fixture is closed")
    void shouldRefuseGenerationWhenClosed() {
        LocalFixtureServerConnector connector = new LocalFixtureServerConnector();
        connector.close();

        CompletableFuture<byte[]> future = connector.generateTrack(null, 1);

        assertTrue(future.isCompletedExceptionally());
        assertFalse(connector.isServerAvailable().join());
        assertFalse(connector.getServerStatus().join().isAvailable());
        assertNotNull(future);
    }

    private static void assertNoNetworkReference(Class<?> type) throws IOException {
        String resource = type.getName().replace('.', '/') + ".class";
        try (InputStream in = type.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            String utf = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            assertFalse(utf.contains("java/net"));
            assertFalse(utf.contains("java.net"));
            assertFalse(utf.contains("aimbient-music.com"));
            assertFalse(utf.contains("mock_generation"));
            assertFalse(utf.contains("https://"));
        }
    }

    private static String ascii(byte[] data, int offset, int length) {
        return new String(data, offset, length, StandardCharsets.US_ASCII);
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
