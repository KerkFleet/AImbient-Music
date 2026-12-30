package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.SecretRedactor;

/**
 * Device codes and approved tokens never appear in logs or exception messages.
 */
class DeviceFlowSecretRedactionTest {

    @Test
    @DisplayName("SecretRedactor covers device_code in plain and JSON text")
    void redactorCoversDeviceCode() {
        String deviceCode = DeviceFlowTestSupport.DEVICE_CODE;
        assertFalse(SecretRedactor.redact("device_code=" + deviceCode).contains(deviceCode));
        assertFalse(SecretRedactor.redact("{\"device_code\":\"" + deviceCode + "\"}").contains(deviceCode));
        assertFalse(SecretRedactor.redact(
                DeviceFlowJson.pollRequestBody(deviceCode), List.of(deviceCode))
                .contains(deviceCode));
    }

    @Test
    @DisplayName("Start, poll, and approved bodies stay out of logs and exception text")
    void logsAndExceptionsOmitDeviceCodeAndToken() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start();
                LogCapture clientLogs = LogCapture.attach(HostedDeviceFlowClient.class);
                LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class)) {
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    DeviceFlowTestSupport.fixture("device-poll.approved.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.SAVING, snapshot.state());
                String captured = clientLogs.joined() + "\n" + transportLogs.joined()
                        + "\n" + snapshot + "\n" + client.snapshot();
                assertFalse(captured.contains(DeviceFlowTestSupport.DEVICE_CODE));
                assertFalse(captured.contains(DeviceFlowTestSupport.TOKEN));
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Failed start does not leak the device code through exception text")
    void failedStartOmitsSecrets() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start();
                LogCapture logs = LogCapture.attach(HostedDeviceFlowClient.class)) {
            server.json("/v1/auth/device/start", 500, DeviceFlowTestSupport.startBody(server.baseUrl()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.start());
                assertEquals(DeviceFlowState.ERROR, snapshot.state());
                String captured = logs.joined() + "\n" + snapshot.statusText();
                assertFalse(captured.contains(DeviceFlowTestSupport.DEVICE_CODE));
            } finally {
                client.close();
                transport.close();
            }
        }
    }
}
