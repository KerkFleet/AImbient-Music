package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Poll states with fake HTTP and a fake clock: pending, slow_down, approved,
 * expired, denied, and unknown status.
 */
class DeviceFlowPollStateTest {

    @Test
    @DisplayName("authorization_pending keeps polling at the start interval")
    void pendingKeepsPollingAtInterval() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200, DeviceFlowTestSupport.fixture("device-poll.pending.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowSnapshot started = DeviceFlowTestSupport.await(client.start());
                assertEquals(DeviceFlowState.AUTHORIZING, started.state());
                assertEquals(DeviceFlowMessages.WAITING, started.statusText());
                assertEquals(0, server.devicePollRequests.get());

                clock.advanceMillis(4_999L);
                DeviceFlowTestSupport.await(client.tick());
                assertEquals(0, server.devicePollRequests.get());

                clock.advanceMillis(1L);
                DeviceFlowSnapshot pending = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.AUTHORIZING, pending.state());
                assertEquals(1, server.devicePollRequests.get());
                assertTrue(server.lastDevicePollBody.get().contains(DeviceFlowTestSupport.DEVICE_CODE));

                clock.advanceMillis(5_000L);
                DeviceFlowTestSupport.await(client.tick());
                assertEquals(2, server.devicePollRequests.get());
                assertEquals(DeviceFlowState.AUTHORIZING, client.snapshot().state());
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("slow_down adopts the returned interval")
    void slowDownAdoptsReturnedInterval() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicInteger polls = new AtomicInteger();
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.on("/v1/auth/device/poll", exchange -> {
                int n = polls.incrementAndGet();
                String body = n == 1
                        ? DeviceFlowTestSupport.fixture("device-poll.slow-down.json")
                        : DeviceFlowTestSupport.fixture("device-poll.pending.json");
                HostedHttpFixture.write(exchange, 200, "application/json", HostedHttpFixture.utf8(body), null);
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot slowed = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.AUTHORIZING, slowed.state());
                assertEquals(DeviceFlowMessages.SLOWING_DOWN, slowed.statusText());
                assertEquals(10, slowed.intervalSeconds());

                clock.advanceMillis(9_999L);
                DeviceFlowTestSupport.await(client.tick());
                assertEquals(1, server.devicePollRequests.get());

                clock.advanceMillis(1L);
                DeviceFlowTestSupport.await(client.tick());
                assertEquals(2, server.devicePollRequests.get());
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("slow_down without interval falls back to current interval plus 5 seconds")
    void slowDownFallsBackToPlusFive() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    DeviceFlowTestSupport.fixture("device-poll.slow-down.no-interval.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot slowed = DeviceFlowTestSupport.await(client.tick());
                assertEquals(10, slowed.intervalSeconds());
                assertEquals(DeviceFlowMessages.SLOWING_DOWN, slowed.statusText());
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("approved moves to SAVING and expired or denied end with the matching text")
    void approvedExpiredAndDeniedEndCorrectly() throws Exception {
        assertPollTerminal("device-poll.approved.json", DeviceFlowState.SAVING, DeviceFlowMessages.WAITING);
        assertPollTerminal("device-poll.expired.json", DeviceFlowState.EXPIRED, DeviceFlowMessages.EXPIRED);
        assertPollTerminal("device-poll.denied.json", DeviceFlowState.DENIED, DeviceFlowMessages.DENIED);
    }

    @Test
    @DisplayName("Unknown poll status ends in ERROR")
    void unknownStatusIsError() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    DeviceFlowTestSupport.fixture("device-poll.unknown-status.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.ERROR, snapshot.state());
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    private static void assertPollTerminal(String fixture, DeviceFlowState state, String text)
            throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200, DeviceFlowTestSupport.fixture(fixture));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.tick());
                assertEquals(state, snapshot.state());
                if (state == DeviceFlowState.SAVING) {
                    assertEquals(DeviceFlowTestSupport.TOKEN, snapshot.token());
                } else {
                    assertEquals(text, snapshot.statusText());
                }
            } finally {
                client.close();
                transport.close();
            }
        }
    }
}
