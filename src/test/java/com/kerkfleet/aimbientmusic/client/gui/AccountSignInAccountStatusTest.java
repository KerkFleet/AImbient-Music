package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.contract.v1.AccountTier;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountSnapshot;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedAccountStatusClient;

/**
 * Signed-in and success views follow the live hosted account snapshot.
 * Fake HTTP only.
 */
class AccountSignInAccountStatusTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-30T00:00:00Z"), ZoneOffset.UTC);
    private static final String TOKEN = "hosted-account-status-token";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Signed-in Free tier shows Account: Free")
    void signedInFreeTierShowsAccountFree() throws Exception {
        assertSignedInFromStatus(200, freeStatus(), AccountSignInSession.ACCOUNT_FREE, false);
    }

    @Test
    @DisplayName("Signed-in Library Pass shows Account: Library Pass")
    void signedInLibraryPassShowsAccountLibraryPass() throws Exception {
        assertSignedInFromStatus(
                200, libraryPassStatus(), AccountSignInSession.ACCOUNT_LIBRARY_PASS, false);
    }

    @Test
    @DisplayName("Status 401 shows the invalid-token message and Sign In Again")
    void signedInInvalidTokenShowsSignInAgain() throws Exception {
        assertSignedInFromStatus(401, invalidTokenBody(), AccountSignInSession.TOKEN_INVALID, true);
    }

    @Test
    @DisplayName("Failed status fetch shows Account status unavailable")
    void signedInStatusUnavailableWhenStatusFails() throws Exception {
        assertSignedInFromStatus(
                500, "{\"error\":\"unavailable\"}", AccountSignInSession.STATUS_UNAVAILABLE, false);
    }

    @Test
    @DisplayName("Success screen shows the Free tier after status refresh")
    void successScreenShowsFreeTierAfterStatusRefresh() throws Exception {
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            server.json("/v1/auth/device/start", 200, AccountSignInTestSupport.startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200,
                    AccountSignInTestSupport.fixture("device-poll.approved.json"));
            AtomicInteger statusRequests = new AtomicInteger();
            server.on("/v1/account/status", exchange -> {
                statusRequests.incrementAndGet();
                AccountSignInTestSupport.LoopbackServer.write(exchange, 200, freeStatus());
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            HostedAccountStatusClient statusClient = new HostedAccountStatusClient(
                    transport,
                    URI.create(server.baseUrl()),
                    AccountSignInTestSupport.TOKEN,
                    clock);
            AccountSignInSession session = new AccountSignInSession(
                    transport,
                    URI.create(server.baseUrl()),
                    clock,
                    tempDir,
                    true,
                    false,
                    uri -> true,
                    AccountSignInTestSupport.copied::set,
                    () -> statusClient.startSession().orTimeout(5, TimeUnit.SECONDS).join());
            session.useHostedAccount(statusClient::snapshot);
            try {
                session.open();
                assertEquals(0, statusRequests.get());
                AccountSignInTestSupport.await(session.startSignIn());
                clock.advanceMillis(5_000L);
                AccountSignInTestSupport.await(session.tickFuture());
                AccountSignInSnapshot saved = AccountSignInTestSupport.await(session.tickFuture());
                assertEquals(AccountSignInView.SUCCESS, saved.view());
                AccountSignInSnapshot shown = waitForStatus(session, AccountSignInSession.ACCOUNT_FREE);
                assertEquals(AccountSignInView.SUCCESS, shown.view());
                assertTrue(shown.visibleText().contains(AccountSignInSession.SUCCESS_SAVED));
                assertTrue(shown.visibleText().contains(AccountSignInSession.ACCOUNT_FREE));
                assertEquals(1, statusRequests.get());
                assertFalse(shown.visibleText().contains(AccountSignInTestSupport.TOKEN));
            } finally {
                session.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Live manager snapshot seeds Free and invalid-token Account views")
    void managerSnapshotSeedsSignedInAccountViews() throws Exception {
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            AtomicInteger statusRequests = new AtomicInteger();
            server.on("/v1/account/status", exchange -> {
                statusRequests.incrementAndGet();
                AccountSignInTestSupport.LoopbackServer.write(exchange, 200, freeStatus());
            });
            server.json("/free-pack.json", 200, emptyCatalog());
            writeHostedConfig(server.baseUrl(), TOKEN);
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, CLOCK, new Random(17L), new FakeAudio());
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), System::nanoTime, tempDir, false);
            session.useHostedAccount(manager::hostedAccountSnapshot);
            try {
                manager.onClientSessionStarted();
                waitForAuthenticated(manager, AccountTier.FREE, false);
                int afterJoin = statusRequests.get();
                AccountSignInSnapshot opened = session.open();
                assertEquals(afterJoin, statusRequests.get());
                assertEquals(AccountSignInView.SIGNED_IN, opened.view());
                assertTrue(opened.visibleText().contains(AccountSignInSession.ACCOUNT_FREE));
                assertFalse(opened.buttonLabels().contains("Sign In Again"));

                server.on("/v1/account/status", exchange -> {
                    statusRequests.incrementAndGet();
                    AccountSignInTestSupport.LoopbackServer.write(exchange, 401, invalidTokenBody());
                });
                manager.reloadHostedCredentials();
                waitForAuthenticated(manager, AccountTier.FREE, true);
                AccountSignInSnapshot invalid = session.tick();
                assertEquals(AccountSignInView.SIGNED_IN, invalid.view());
                assertTrue(invalid.tokenInvalid());
                assertTrue(invalid.visibleText().contains(AccountSignInSession.TOKEN_INVALID));
                assertTrue(invalid.buttonLabels().contains("Sign In Again"));
            } finally {
                session.close();
                transport.close();
                manager.shutdown();
            }
        }
    }

    private void assertSignedInFromStatus(
            int status, String body, String expectedLine, boolean tokenInvalid) throws Exception {
        writeToken();
        try (AccountSignInTestSupport.LoopbackServer server =
                AccountSignInTestSupport.LoopbackServer.start()) {
            AtomicInteger statusRequests = new AtomicInteger();
            server.on("/v1/account/status", exchange -> {
                statusRequests.incrementAndGet();
                AccountSignInTestSupport.LoopbackServer.write(exchange, status, body);
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInTestSupport.FakeClock clock =
                    new AccountSignInTestSupport.FakeClock(1_700_000_000_000L);
            HostedAccountStatusClient client = new HostedAccountStatusClient(
                    transport, URI.create(server.baseUrl()), TOKEN, clock);
            AccountSignInSession session = AccountSignInTestSupport.session(
                    transport, server.baseUrl(), clock, tempDir, false);
            session.useHostedAccount(client::snapshot);
            try {
                HostedAccountSnapshot hosted =
                        client.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                if (status == 200) {
                    assertTrue(hosted.authenticated());
                }
                int afterStatus = statusRequests.get();
                assertEquals(1, afterStatus);
                AccountSignInSnapshot opened = session.open();
                assertEquals(afterStatus, statusRequests.get());
                assertEquals(AccountSignInView.SIGNED_IN, opened.view());
                assertEquals(tokenInvalid, opened.tokenInvalid());
                assertTrue(opened.visibleText().contains("Account linked"));
                assertTrue(opened.visibleText().contains(expectedLine), opened.visibleText());
                assertEquals(tokenInvalid, opened.buttonLabels().contains("Sign In Again"));
                assertFalse(opened.visibleText().contains(TOKEN));
            } finally {
                session.close();
                transport.close();
            }
        }
    }

    private void writeToken() throws Exception {
        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                hosted_account_token: "%s"
                stability_api_key: ""
                llm_api_key: ""
                """.formatted(TOKEN));
    }

    private void writeHostedConfig(String baseUrl, String token) throws Exception {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: "%s"
                  free_pack_catalog_url: "%s"
                  free_pack_download_consent: accepted
                """.formatted(baseUrl, baseUrl + "/free-pack.json"));
        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                hosted_account_token: "%s"
                stability_api_key: ""
                llm_api_key: ""
                """.formatted(token));
    }

    private static AccountSignInSnapshot waitForStatus(AccountSignInSession session, String line)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        AccountSignInSnapshot current = session.snapshot();
        while (System.nanoTime() < deadline) {
            current = session.tick();
            if (current.visibleText().contains(line)) {
                return current;
            }
            Thread.sleep(20L);
        }
        assertTrue(current.visibleText().contains(line), current.visibleText());
        return current;
    }

    private static void waitForAuthenticated(
            MusicSystemManager manager, AccountTier tier, boolean tokenInvalid) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            HostedAccountSnapshot snapshot = manager.hostedAccountSnapshot();
            if (snapshot.tokenInvalid() == tokenInvalid
                    && (tokenInvalid || (snapshot.authenticated() && snapshot.tier() == tier))) {
                return;
            }
            Thread.sleep(20L);
        }
        HostedAccountSnapshot snapshot = manager.hostedAccountSnapshot();
        assertEquals(tokenInvalid, snapshot.tokenInvalid());
        assertEquals(tier, snapshot.tier());
        assertTrue(tokenInvalid || snapshot.authenticated());
    }

    private static String freeStatus() {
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

    private static String libraryPassStatus() {
        return """
                {
                  "schema_version": 1,
                  "tier": "LIBRARY_PASS",
                  "generation_allowed": true,
                  "credits_remaining": 42,
                  "catalog_url": "https://api.aimbientmusic.com/v1/catalog"
                }
                """;
    }

    private static String invalidTokenBody() {
        return """
                {
                  "schema_version": 1,
                  "error": "invalid_token",
                  "message": "account token invalid"
                }
                """;
    }

    private static String emptyCatalog() {
        return """
                {"schema_version":1,"catalog_version":"test","generated_at":"2026-12-20T00:00:00Z","tracks":[]}
                """;
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
        }

        @Override
        public void setLooping(boolean loop) {
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
        }

        @Override
        public void setPaused(boolean paused) {
        }

        @Override
        public void setDucked(boolean ducked) {
        }

        @Override
        public void stopAll(FadeReason reason) {
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(false, false, null, 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
        }
    }
}
