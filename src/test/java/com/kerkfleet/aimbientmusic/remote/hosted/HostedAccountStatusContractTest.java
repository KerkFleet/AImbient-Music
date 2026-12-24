package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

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
                    .replace("https://cdn.aimbientmusic.com/library-pass/pass-0001.ogg",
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
            } finally {
                transport.close();
            }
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
}
