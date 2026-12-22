package com.kerkfleet.aimbientmusic.remote;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Remote responses keep one decoded body array so large WAV saves do not copy
 * the payload again.
 */
class RemoteResponseTest {

    @Test
    @DisplayName("Decoded body is kept without a second copy")
    void decodedBodyIsKeptWithoutASecondCopy() {
        byte[] payload = new byte[] {1, 2, 3, 4};
        RemoteResponse response = new RemoteResponse(200, payload, "etag-1", "3");
        assertSame(payload, response.body());
        assertSame(response.body(), response.body());
        assertArrayEquals(new byte[] {1, 2, 3, 4}, response.body());
        assertEquals(200, response.statusCode());
        assertEquals("etag-1", response.etag());
        assertEquals("3", response.retryAfter());
    }

    @Test
    @DisplayName("Missing body becomes an empty array")
    void missingBodyBecomesEmptyArray() {
        RemoteResponse response = new RemoteResponse(204, null, null);
        assertEquals(0, response.body().length);
    }
}
