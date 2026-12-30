package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Start-response parsing: valid fixture, missing field, wrong type, non-JSON,
 * and interval/expires_in below 1.
 */
class DeviceFlowStartParseTest {

    @Test
    @DisplayName("Valid start fixture parses device code, user code, URIs, interval, and expiry")
    void validStartFixtureParses() throws Exception {
        DeviceFlowStart parsed = DeviceFlowJson.parseStart(
                DeviceFlowTestSupport.fixture("device-start.valid.json"));
        assertEquals(DeviceFlowTestSupport.DEVICE_CODE, parsed.deviceCode());
        assertEquals(DeviceFlowTestSupport.USER_CODE, parsed.userCode());
        assertEquals("https://api.aimbientmusic.com/link", parsed.verificationUri());
        assertEquals("https://api.aimbientmusic.com/link?code=BCDF-GHJK", parsed.verificationUriComplete());
        assertEquals(5, parsed.intervalSeconds());
        assertEquals(900, parsed.expiresInSeconds());
    }

    @Test
    @DisplayName("Missing field, wrong type, non-JSON, and values below 1 are rejected")
    void invalidStartBodiesAreRejected() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> DeviceFlowJson.parseStart(
                DeviceFlowTestSupport.fixture("device-start.missing-field.invalid.json")));
        assertThrows(IllegalArgumentException.class, () -> DeviceFlowJson.parseStart(
                DeviceFlowTestSupport.fixture("device-start.wrong-type.invalid.json")));
        assertThrows(IllegalArgumentException.class, () -> DeviceFlowJson.parseStart(
                DeviceFlowTestSupport.fixture("device-start.not-json.invalid.txt")));
        assertThrows(IllegalArgumentException.class, () -> DeviceFlowJson.parseStart(
                DeviceFlowTestSupport.fixture("device-start.interval-zero.invalid.json")));
        assertThrows(IllegalArgumentException.class, () -> DeviceFlowJson.parseStart(
                DeviceFlowTestSupport.fixture("device-start.expires-in-zero.invalid.json")));
    }

    @Test
    @DisplayName("Client maps a bad start body to ERROR")
    void clientMapsBadStartBodyToError() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 200,
                    DeviceFlowTestSupport.fixture("device-start.missing-field.invalid.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.start());
                assertEquals(DeviceFlowState.ERROR, snapshot.state());
            } finally {
                client.close();
                transport.close();
            }
        }
    }
}
