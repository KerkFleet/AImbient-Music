package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.AccountTier;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Spec DW-10: hosted account status, Library Pass catalog URL, invalid token, unknown fields.
 */
class HostedAccountStatusContractTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("No token stays Free Music Pack and never calls account status")
    void noTokenIsFreeMusicPack() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), "", clock);
            try {
                HostedAccountSnapshot snapshot = client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertFalse(snapshot.authenticated());
                assertEquals(AccountTier.FREE, snapshot.tier());
                assertFalse(snapshot.generationAllowed());
                assertNull(snapshot.catalogUrl());
                assertEquals(0, server.statusRequests.get());
                assertEquals(0, EffectiveGenerationClamp.effectiveFrequency(100, snapshot));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Library Pass uses the returned catalog_url and reports generation available")
    void libraryPassUsesReturnedCatalogUrl() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            String catalogUrl = server.url("/library-pass.json");
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(catalogUrl));
            server.json("/library-pass.json", 200, HostedTestSupport.fixture(
                    "contracts/v1/examples/catalog.library-pass.valid.json")
                    .replace("https://api.aimbientmusic.com/v1/audio/pass-0001",
                            server.url("/pass-0001.ogg")));
            server.json("/free-pack.json", 200, HostedTestSupport.fixture(
                    "contracts/v1/examples/catalog.free-pack.valid.json")
                    .replace("https://cdn.aimbientmusic.com/free-pack/free-0001.ogg",
                            server.url("/free-0001.ogg")));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            Path tracks = tempDir.resolve("tracks");
            LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
            HostedGenerationPort port = new HostedGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    HostedTestSupport.TOKEN,
                    tracks,
                    library,
                    clock,
                    clock);
            try {
                HostedAccountSnapshot snapshot = port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(AccountTier.LIBRARY_PASS, snapshot.tier());
                assertEquals(catalogUrl, snapshot.catalogUrl());
                assertTrue(snapshot.generationAllowed());
                assertEquals(GenerationAvailability.AVAILABLE, port.availability());
                assertEquals("Bearer " + HostedTestSupport.TOKEN, server.lastAuthorization.get());
                Optional<CatalogV1> catalog = port.accounts()
                        .fetchActiveCatalog(URI.create(server.url("/free-pack.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertTrue(catalog.isPresent());
                assertEquals("pass-0001", catalog.get().tracks().get(0).trackId());
                assertEquals(1, server.catalogRequests.get());
                assertEquals("Bearer " + HostedTestSupport.TOKEN, server.lastCatalogAuthorization.get());
            } finally {
                port.close();
                library.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("401 treats the account as free with status account token invalid")
    void invalidTokenIsTreatedAsFree() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 401, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.invalid-token.valid.json"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock);
            try {
                HostedAccountSnapshot snapshot = client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertTrue(snapshot.tokenInvalid());
                assertEquals(AccountTier.FREE, snapshot.tier());
                assertEquals("account token invalid", snapshot.statusLine());
                assertEquals(0, EffectiveGenerationClamp.effectiveFrequency(75, snapshot));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Unknown account-status fields are ignored")
    void unknownFieldsAreIgnored() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.fixture(
                    "contracts/v1/examples/account-status.unknown-fields.valid.json")
                    .replace("https://api.aimbientmusic.com/v1/catalog", server.url("/library-pass.json")));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock);
            try {
                HostedAccountSnapshot snapshot = client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(AccountTier.LIBRARY_PASS, snapshot.tier());
                assertTrue(snapshot.generationAllowed());
                assertEquals(Integer.valueOf(42), snapshot.creditsRemaining());
                assertEquals(server.url("/library-pass.json"), snapshot.catalogUrl());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Token with FREE tier uses the free-pack catalog and clamps generation")
    void freeTierWithTokenUsesFreePackCatalog() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.freeStatus());
            server.json("/free-pack.json", 200, HostedTestSupport.fixture(
                    "contracts/v1/examples/catalog.free-pack.valid.json")
                    .replace("https://cdn.aimbientmusic.com/free-pack/free-0001.ogg",
                            server.url("/free-0001.ogg")));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock);
            try {
                HostedAccountSnapshot snapshot = client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertTrue(snapshot.authenticated());
                assertEquals(AccountTier.FREE, snapshot.tier());
                assertNull(snapshot.catalogUrl());
                assertEquals(0, EffectiveGenerationClamp.effectiveFrequency(100, snapshot));
                Optional<CatalogV1> catalog = client
                        .fetchActiveCatalog(URI.create(server.url("/free-pack.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals("free-0001", catalog.orElseThrow().tracks().get(0).trackId());
                assertNull(server.lastCatalogAuthorization.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Library Pass catalog_url fetch sends the hosted bearer token")
    void libraryPassCatalogSendsBearerToken() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            String catalogUrl = server.url("/v1/catalog");
            String catalogBody = HostedTestSupport.fixture(
                    "contracts/v1/examples/catalog.library-pass.valid.json")
                    .replace("https://api.aimbientmusic.com/v1/audio/pass-0001",
                            server.url("/pass-0001.ogg"));
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(catalogUrl));
            server.on("/v1/catalog", exchange -> {
                String authorization = exchange.getRequestHeaders().getFirst("Authorization");
                if (!("Bearer " + HostedTestSupport.TOKEN).equals(authorization)) {
                    HostedHttpFixture.write(
                            exchange,
                            401,
                            "application/json",
                            HostedHttpFixture.utf8("{\"error\":\"unauthorized\"}"),
                            null);
                    return;
                }
                HostedHttpFixture.write(
                        exchange, 200, "application/json", HostedHttpFixture.utf8(catalogBody), null);
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                Optional<CatalogV1> catalog = client
                        .fetchActiveCatalog(URI.create(server.url("/free-pack.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertTrue(catalog.isPresent());
                assertEquals("pass-0001", catalog.get().tracks().get(0).trackId());
                assertEquals("Bearer " + HostedTestSupport.TOKEN, server.lastCatalogAuthorization.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Free Music Pack catalog fetch stays unauthenticated")
    void freePackCatalogStaysUnauthenticated() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            String catalogBody = HostedTestSupport.fixture(
                    "contracts/v1/examples/catalog.free-pack.valid.json")
                    .replace("https://cdn.aimbientmusic.com/free-pack/free-0001.ogg",
                            server.url("/free-0001.ogg"));
            server.json("/v1/account/status", 200, HostedTestSupport.freeStatus());
            server.on("/free-pack.json", exchange -> {
                String authorization = exchange.getRequestHeaders().getFirst("Authorization");
                if (authorization != null && !authorization.isBlank()) {
                    HostedHttpFixture.write(
                            exchange,
                            401,
                            "application/json",
                            HostedHttpFixture.utf8("{\"error\":\"unexpected-auth\"}"),
                            null);
                    return;
                }
                HostedHttpFixture.write(
                        exchange, 200, "application/json", HostedHttpFixture.utf8(catalogBody), null);
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                Optional<CatalogV1> catalog = client
                        .fetchActiveCatalog(URI.create(server.url("/free-pack.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals("free-0001", catalog.orElseThrow().tracks().get(0).trackId());
                assertNull(server.lastCatalogAuthorization.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Library Pass catalog fetch never sends the bearer token to the CDN host")
    void libraryPassCatalogNeverSendsBearerToCdn() {
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
        HostedAccountStatusClient client = new HostedAccountStatusClient(
                transport, URI.create("https://api.aimbientmusic.com"), HostedTestSupport.TOKEN, clock);
        try {
            assertEquals(
                    HostedTestSupport.TOKEN,
                    client.catalogBearerToken(URI.create("https://api.aimbientmusic.com/v1/catalog")));
            assertNull(client.catalogBearerToken(
                    URI.create("https://cdn.aimbientmusic.com/library-pass/catalog.json")));
            assertNull(client.catalogBearerToken(
                    URI.create("https://cdn.aimbientmusic.com/free-pack/catalog.json")));
        } finally {
            transport.close();
        }
    }

    @Test
    @DisplayName("Expired Library Pass catalog_url re-fetches status once then falls back")
    void expiredCatalogUrlRefetchesOnceThenFallsBack() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.on("/v1/account/status", exchange -> HostedHttpFixture.write(
                    exchange,
                    200,
                    "application/json",
                    HostedHttpFixture.utf8(HostedTestSupport.libraryPassStatus(server.url("/expired.json"))),
                    null));
            server.json("/expired.json", 403, "{\"error\":\"expired\"}");
            server.json("/free-pack.json", 200, HostedTestSupport.fixture(
                    "contracts/v1/examples/catalog.free-pack.valid.json")
                    .replace("https://cdn.aimbientmusic.com/free-pack/free-0001.ogg",
                            server.url("/free-0001.ogg")));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                Optional<CatalogV1> catalog = client
                        .fetchActiveCatalog(URI.create(server.url("/free-pack.json")))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals("free-0001", catalog.orElseThrow().tracks().get(0).trackId());
                assertEquals(2, server.statusRequests.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Account status is re-checked at most every 15 minutes")
    void statusRefreshIsLimitedToFifteenMinutes() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                clock.advanceMillis(HostedAccountStatusClient.REFRESH_INTERVAL_MS - 1L);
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

    @Test
    @DisplayName("A delayed older status response must not restore a cleared spend cap")
    void delayedOlderStatusDoesNotRestoreClearedSpendCap() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicBoolean capped = new AtomicBoolean(false);
            AtomicInteger statusCalls = new AtomicInteger();
            CountDownLatch staleStarted = new CountDownLatch(1);
            CountDownLatch releaseStale = new CountDownLatch(1);
            server.on("/v1/account/status", exchange -> {
                int call = statusCalls.incrementAndGet();
                boolean allowed = !capped.get();
                String body = allowed
                        ? HostedTestSupport.libraryPassStatus(server.url("/pass.json"))
                        : """
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": false,
                                  "credits_remaining": 4,
                                  "catalog_url": "%s"
                                }
                                """.formatted(server.url("/pass.json"));
                if (call == 2) {
                    staleStarted.countDown();
                    awaitLatch(releaseStale);
                }
                HostedHttpFixture.write(
                        exchange, 200, "application/json", HostedHttpFixture.utf8(body), null);
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), HostedTestSupport.TOKEN, clock);
            try {
                client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                capped.set(true);
                CompletableFuture<HostedAccountSnapshot> stale = client.refreshAfterPaymentRequired();
                assertTrue(staleStarted.await(5, TimeUnit.SECONDS));
                capped.set(false);
                HostedAccountSnapshot latest = client.refreshAfterPaymentRequired()
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertTrue(latest.generationAllowed());
                releaseStale.countDown();
                stale.orTimeout(5, TimeUnit.SECONDS).join();
                assertTrue(
                        client.snapshot().generationAllowed(),
                        "a delayed older status body must not clamp generation again");
                assertFalse(EffectiveGenerationClamp.mustClamp(client.snapshot()));
            } finally {
                releaseStale.countDown();
                transport.close();
            }
        }
    }

    private static void awaitLatch(CountDownLatch latch) throws IOException {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IOException("status fixture latch timed out");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("status fixture latch interrupted", interrupted);
        }
    }
}
