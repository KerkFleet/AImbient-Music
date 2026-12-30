package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Timing and error handling: 429 waits, 400, offline/timeout retries, and local expiry.
 */
class DeviceFlowTimingErrorTest {

    @Test
    @DisplayName("Start 429 shows rate-limit text and does not retry")
    void startRateLimitDoesNotRetry() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 429,
                    DeviceFlowTestSupport.fixture("device-start.rate-limited.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.start());
                assertEquals(DeviceFlowState.ERROR, snapshot.state());
                assertEquals(DeviceFlowMessages.START_RATE_LIMITED, snapshot.statusText());
                clock.advanceMillis(60_000L);
                DeviceFlowTestSupport.await(client.tick());
                assertEquals(1, server.deviceStartRequests.get());
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Poll 429 waits 60 seconds then retries")
    void pollRateLimitWaitsSixtySeconds() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicInteger polls = new AtomicInteger();
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.on("/v1/auth/device/poll", exchange -> {
                int n = polls.incrementAndGet();
                if (n == 1) {
                    HostedHttpFixture.write(
                            exchange,
                            429,
                            "application/json",
                            HostedHttpFixture.utf8(DeviceFlowTestSupport.fixture("device-poll.rate-limited.json")),
                            null);
                    return;
                }
                HostedHttpFixture.write(
                        exchange,
                        200,
                        "application/json",
                        HostedHttpFixture.utf8(DeviceFlowTestSupport.fixture("device-poll.pending.json")),
                        null);
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot limited = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.AUTHORIZING, limited.state());
                assertEquals(DeviceFlowMessages.POLL_RATE_LIMITED, limited.statusText());
                assertEquals(1, server.devicePollRequests.get());

                clock.advanceMillis(59_999L);
                DeviceFlowTestSupport.await(client.tick());
                assertEquals(1, server.devicePollRequests.get());

                clock.advanceMillis(1L);
                DeviceFlowSnapshot retried = DeviceFlowTestSupport.await(client.tick());
                assertEquals(2, server.devicePollRequests.get());
                assertEquals(DeviceFlowState.AUTHORIZING, retried.state());
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Poll 400 ends in ERROR")
    void pollBadRequestIsError() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 400,
                    DeviceFlowTestSupport.fixture("device-poll.invalid-request.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.ERROR, snapshot.state());
                assertEquals(1, server.devicePollRequests.get());
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Poll network errors retry at most 3 times then ERROR")
    void pollNetworkErrorsRetryThenError() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                server.close();
                for (int attempt = 0; attempt < 3; attempt++) {
                    clock.advanceMillis(5_000L);
                    DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.tick());
                    assertEquals(DeviceFlowState.AUTHORIZING, snapshot.state());
                }
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot failed = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.ERROR, failed.state());
                assertEquals(DeviceFlowMessages.UNREACHABLE, failed.statusText());
            } finally {
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Poll timeout retries then ERROR")
    void pollTimeoutRetriesThenError() throws Exception {
        CountDownLatch hang = new CountDownLatch(1);
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/auth/device/start", 200, DeviceFlowTestSupport.startBody(server.baseUrl()));
            server.on("/v1/auth/device/poll", exchange -> {
                try {
                    hang.await();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock, Duration.ofMillis(250));
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot first = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.AUTHORIZING, first.state());
                for (int retry = 0; retry < 2; retry++) {
                    clock.advanceMillis(5_000L);
                    DeviceFlowSnapshot snapshot = DeviceFlowTestSupport.await(client.tick());
                    assertEquals(DeviceFlowState.AUTHORIZING, snapshot.state());
                }
                clock.advanceMillis(5_000L);
                DeviceFlowSnapshot failed = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.ERROR, failed.state());
            } finally {
                hang.countDown();
                client.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Local countdown expiry ends the session without more polls")
    void localExpiryStopsPolling() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            String start = DeviceFlowTestSupport.startBody(server.baseUrl())
                    .replace("\"expires_in\": 900", "\"expires_in\": 6");
            server.json("/v1/auth/device/start", 200, start);
            server.json("/v1/auth/device/poll", 200, DeviceFlowTestSupport.fixture("device-poll.pending.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedDeviceFlowClient client = new HostedDeviceFlowClient(
                    transport, URI.create(server.baseUrl()), clock);
            try {
                DeviceFlowTestSupport.await(client.start());
                clock.advanceMillis(5_000L);
                DeviceFlowTestSupport.await(client.tick());
                assertEquals(1, server.devicePollRequests.get());

                clock.advanceMillis(1_000L);
                DeviceFlowSnapshot expired = DeviceFlowTestSupport.await(client.tick());
                assertEquals(DeviceFlowState.EXPIRED, expired.state());
                assertEquals(DeviceFlowMessages.EXPIRED, expired.statusText());
                assertEquals(1, server.devicePollRequests.get());
            } finally {
                client.close();
                transport.close();
            }
        }
    }
}
