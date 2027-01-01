package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Hosted account status 503 cooldown, Retry-After, and refresh entry points.
 */
class HostedAccountStatusBackoffTest {

    private static final long[] BACKOFF_MS = {
        2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 64_000L, 128_000L, 256_000L, 300_000L, 300_000L
    };

    @Test
    @DisplayName("Repeated 503 responses wait 2/4/8/16/32/64/128/256 then 300 seconds")
    void repeatedServiceUnavailableUsesCappedBackoff() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 503, "{\"error\":\"unavailable\"}");
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
                int expected = 1;
                for (long delayMs : BACKOFF_MS) {
                    clock.advanceMillis(delayMs - 1L);
                    client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                    assertEquals(expected, server.statusRequests.get());
                    clock.advanceMillis(1L);
                    client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                    expected++;
                    assertEquals(expected, server.statusRequests.get());
                }
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("One status call per second for 60 seconds sends at most 6 requests")
    void oneCallPerSecondForSixtySecondsSendsAtMostSixRequests() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 503, "{\"error\":\"unavailable\"}");
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                for (int second = 1; second < 60; second++) {
                    clock.advanceMillis(1_000L);
                    client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                }
                int requests = server.statusRequests.get();
                assertTrue(requests >= 1, "the first status check still runs");
                assertTrue(requests <= 6, "60 one-second calls sent " + requests + " status requests");
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Retry-After delay-seconds longer than backoff is honored")
    void retryAfterDelaySecondsLongerThanBackoff() throws Exception {
        assertRetryAfterBlocksUntil("10", 10_000L);
    }

    @Test
    @DisplayName("Retry-After HTTP-date longer than backoff is honored")
    void retryAfterHttpDateLongerThanBackoff() throws Exception {
        FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
        String httpDate = DateTimeFormatter.RFC_1123_DATE_TIME.format(
                clock.instant().plusSeconds(12).atZone(clock.getZone()));
        assertRetryAfterBlocksUntil(httpDate, 12_000L, clock);
    }

    @Test
    @DisplayName("Retry-After shorter than backoff still waits the normal delay")
    void retryAfterShorterThanBackoffUsesNormalDelay() throws Exception {
        assertRetryAfterBlocksUntil("1", 2_000L);
    }

    @Test
    @DisplayName("Retry-After longer than 300 seconds is honored past the mod cap")
    void retryAfterLongerThanCapIsHonored() throws Exception {
        assertRetryAfterBlocksUntil("400", 400_000L);
    }

    @Test
    @DisplayName("Huge Retry-After saturates and does not overflow")
    void hugeRetryAfterSaturatesWithoutOverflow() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json(
                    "/v1/account/status",
                    503,
                    "{\"error\":\"unavailable\"}",
                    Long.toString(Long.MAX_VALUE));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
                clock.advanceMillis(300_000L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                client.refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
                clock.advanceMillis(3_600_000L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Missing, invalid, negative, and past Retry-After use the normal backoff")
    void invalidRetryAfterUsesNormalBackoff() throws Exception {
        FakeHostedClock pastClock = new FakeHostedClock(1_700_000_000_000L);
        String pastDate = DateTimeFormatter.RFC_1123_DATE_TIME.format(
                pastClock.instant().minusSeconds(30).atZone(pastClock.getZone()));
        assertInvalidRetryAfterUsesTwoSeconds(null);
        assertInvalidRetryAfterUsesTwoSeconds("soon");
        assertInvalidRetryAfterUsesTwoSeconds("-5");
        assertInvalidRetryAfterUsesTwoSeconds(pastDate);
    }

    @Test
    @DisplayName("During cooldown, normal and forced refreshes skip status and catalog falls back")
    void cooldownBlocksRefreshEntryPointsAndKeepsCatalogFallback() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicInteger statusCalls = new AtomicInteger();
            server.on("/v1/account/status", exchange -> {
                int call = statusCalls.incrementAndGet();
                if (call == 1) {
                    HostedHttpFixture.write(
                            exchange,
                            200,
                            "application/json",
                            HostedHttpFixture.utf8(HostedTestSupport.libraryPassStatus(
                                    server.url("/expired.json"))),
                            null);
                    return;
                }
                HostedHttpFixture.write(
                        exchange,
                        503,
                        "application/json",
                        HostedHttpFixture.utf8("{\"error\":\"unavailable\"}"),
                        null);
            });
            server.json("/expired.json", 403, "{\"error\":\"expired\"}");
            server.json("/free-pack.json", 200, HostedTestSupport.fixture(
                    "contracts/v1/examples/catalog.free-pack.valid.json")
                    .replace("https://cdn.aimbientmusic.com/free-pack/free-0001.ogg",
                            server.url("/free-0001.ogg")));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                clock.advanceMillis(HostedAccountStatusClient.REFRESH_INTERVAL_MS);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(2, server.statusRequests.get());
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                client.refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                Optional<CatalogV1> catalog = client
                        .fetchActiveCatalog(URI.create(server.url("/free-pack.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals(2, server.statusRequests.get());
                assertEquals("free-0001", catalog.orElseThrow().tracks().get(0).trackId());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Overlapping status calls share one in-flight request")
    void overlappingCallsSendOneRequest() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            server.on("/v1/account/status", exchange -> {
                started.countDown();
                awaitLatch(release);
                HostedHttpFixture.write(
                        exchange,
                        200,
                        "application/json",
                        HostedHttpFixture.utf8(HostedTestSupport.libraryPassStatus(
                                server.url("/pass.json"))),
                        null);
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                CompletableFuture<HostedAccountSnapshot> first = client.startSession();
                assertTrue(started.await(5, TimeUnit.SECONDS));
                CompletableFuture<HostedAccountSnapshot> stale = client.refreshIfStale();
                CompletableFuture<HostedAccountSnapshot> forced = client.refreshAfterPaymentRequired();
                release.countDown();
                first.orTimeout(5, TimeUnit.SECONDS).join();
                stale.orTimeout(5, TimeUnit.SECONDS).join();
                forced.orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
                assertTrue(client.snapshot().authenticated());
            } finally {
                release.countDown();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Success restores the 15-minute refresh and the next 503 starts at 2 seconds")
    void successResetsBackoffToFifteenMinuteRefresh() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicInteger statusCalls = new AtomicInteger();
            server.on("/v1/account/status", exchange -> {
                int call = statusCalls.incrementAndGet();
                int status = call == 1 || call >= 3 ? 503 : 200;
                String body = status == 200
                        ? HostedTestSupport.libraryPassStatus(server.url("/pass.json"))
                        : "{\"error\":\"unavailable\"}";
                HostedHttpFixture.write(
                        exchange, status, "application/json", HostedHttpFixture.utf8(body), null);
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
                clock.advanceMillis(2_000L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(2, server.statusRequests.get());
                assertTrue(client.snapshot().authenticated());
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(2, server.statusRequests.get());
                clock.advanceMillis(HostedAccountStatusClient.REFRESH_INTERVAL_MS - 1L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(2, server.statusRequests.get());
                clock.advanceMillis(1L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(3, server.statusRequests.get());
                clock.advanceMillis(1_999L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(3, server.statusRequests.get());
                clock.advanceMillis(1L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(4, server.statusRequests.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("A later 503 cooldown is not shortened by waiting only the first delay")
    void laterCooldownIsNotShortenedToTheFirstDelay() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 503, "{\"error\":\"unavailable\"}");
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                clock.advanceMillis(2_000L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(2, server.statusRequests.get());
                clock.advanceMillis(2_000L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                client.refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(2, server.statusRequests.get());
            } finally {
                transport.close();
            }
        }
    }

    private static void assertRetryAfterBlocksUntil(String retryAfter, long waitMs) throws Exception {
        assertRetryAfterBlocksUntil(retryAfter, waitMs, new FakeHostedClock(1_700_000_000_000L));
    }

    private static void assertRetryAfterBlocksUntil(
            String retryAfter, long waitMs, FakeHostedClock clock) throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 503, "{\"error\":\"unavailable\"}", retryAfter);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
                clock.advanceMillis(waitMs - 1L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                client.refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
                clock.advanceMillis(1L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(2, server.statusRequests.get());
            } finally {
                transport.close();
            }
        }
    }

    private static void assertInvalidRetryAfterUsesTwoSeconds(String retryAfter) throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            if (retryAfter == null) {
                server.json("/v1/account/status", 503, "{\"error\":\"unavailable\"}");
            } else {
                server.json("/v1/account/status", 503, "{\"error\":\"unavailable\"}", retryAfter);
            }
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = newClient(transport, server, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                clock.advanceMillis(1_999L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(1, server.statusRequests.get());
                clock.advanceMillis(1L);
                client.refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(2, server.statusRequests.get());
            } finally {
                transport.close();
            }
        }
    }

    private static HostedAccountStatusClient newClient(
            RemoteHttpTransport transport, HostedHttpFixture server, FakeHostedClock clock) {
        return new HostedAccountStatusClient(
                transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock, clock);
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("status fixture latch timed out");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("status fixture latch interrupted", interrupted);
        }
    }
}
