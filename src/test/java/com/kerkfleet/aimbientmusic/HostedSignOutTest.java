package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.gui.AccountSignInSession;
import com.kerkfleet.aimbientmusic.client.gui.AccountSignInSnapshot;
import com.kerkfleet.aimbientmusic.client.gui.AccountSignInView;
import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.configuration.CredentialsWriter;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.RemoteLimits;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedTokenRevokeClient;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Hosted Sign Out revokes the current bearer off-thread, then always clears
 * the local token. Fake HTTP only; no live generation credits.
 */
class HostedSignOutTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-30T00:00:00Z"), ZoneOffset.UTC);
    private static final String TOKEN = "hosted-sign-out-token-value";
    private static final String STABILITY = "stability-key-value";
    private static final String LLM = "llm-key-value";
    private static final AtomicReference<String> CLIPBOARD = new AtomicReference<>();

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Revoke timeout is 15 seconds")
    void revokeTimeoutIsFifteenSeconds() {
        assertEquals(Duration.ofSeconds(15), RemoteLimits.REQUEST_TIMEOUT);
        assertEquals(RemoteLimits.REQUEST_TIMEOUT, HostedTokenRevokeClient.defaultTimeout());
    }

    @Test
    @DisplayName("Sign Out revokes once with the bearer and clears the token on HTTP 200")
    void signOutRevokesOnceAndClearsOn200() throws Exception {
        assertSignOutClears(200, "{\"revoked\":true}", Duration.ofSeconds(15), false);
    }

    @Test
    @DisplayName("Sign Out clears the local token on HTTP 401")
    void signOutClearsOn401() throws Exception {
        assertSignOutClears(401, "{\"error\":\"invalid_token\"}", Duration.ofSeconds(15), false);
    }

    @Test
    @DisplayName("Sign Out clears the local token on HTTP 500")
    void signOutClearsOn500() throws Exception {
        assertSignOutClears(500, "{\"error\":\"server\"}", Duration.ofSeconds(15), false);
    }

    @Test
    @DisplayName("Sign Out clears the local token after a revoke timeout")
    void signOutClearsOnTimeout() throws Exception {
        assertSignOutClears(200, "{\"revoked\":true}", Duration.ofMillis(250), true);
    }

    @Test
    @DisplayName("Sign Out clears the local token when the hosted service refuses the connection")
    void signOutClearsOnConnectionRefused() throws Exception {
        writeCredentials();
        int port;
        try (RevokeServer server = RevokeServer.start()) {
            port = server.port();
        }
        RemoteHttpTransport transport = new RemoteHttpTransport();
        AccountSignInSession session = session(
                transport, "http://127.0.0.1:" + port, Duration.ofSeconds(15), () -> { });
        try (LogCapture sessionLogs = LogCapture.attach(AccountSignInSession.class);
                LogCapture revokeLogs = LogCapture.attach(HostedTokenRevokeClient.class);
                LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class)) {
            session.open();
            AccountSignInSnapshot signedOut = await(session.signOut());
            assertEquals(AccountSignInView.SIGNED_OUT, signedOut.view());
            assertEquals("Signed out", signedOut.statusText());
            assertTrue(signedOut.visibleText().contains("Signed out"));
            assertFalse(signedOut.visibleText().contains(TOKEN));
            CredentialsFile loaded = CredentialsFile.load(tempDir);
            assertFalse(loaded.hasHostedAccountToken());
            assertEquals(STABILITY, loaded.stabilityApiKey());
            assertEquals(LLM, loaded.llmApiKey());
            String logs = sessionLogs.joined() + "\n" + revokeLogs.joined() + "\n" + transportLogs.joined();
            assertFalse(logs.contains(TOKEN), logs);
        } finally {
            session.close();
            transport.close();
        }
    }

    @Test
    @DisplayName("Sign Out on the Minecraft client thread returns without waiting for revoke")
    void signOutDoesNotBlockClientThread() throws Exception {
        writeCredentials();
        CountDownLatch hang = new CountDownLatch(1);
        CountDownLatch entered = new CountDownLatch(1);
        try (RevokeServer server = RevokeServer.start()) {
            server.onRevoke(exchange -> {
                entered.countDown();
                try {
                    if (!hang.await(5L, TimeUnit.SECONDS)) {
                        throw new IOException("client-thread hang was not released");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                RevokeServer.write(exchange, 200, "{\"revoked\":true}");
            });
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInSession session = session(
                    transport, server.baseUrl(), Duration.ofSeconds(15), () -> { });
            try {
                session.open();
                AtomicBoolean returned = new AtomicBoolean();
                Thread client = new Thread(() -> {
                    session.signOut();
                    returned.set(true);
                }, "Render thread");
                client.start();
                client.join(300L);
                assertTrue(returned.get(), "Sign Out must return without waiting for revoke");
                assertFalse(client.isAlive());
                assertTrue(entered.await(5L, TimeUnit.SECONDS), "revoke must start off the client thread");
                assertTrue(CredentialsFile.load(tempDir).hasHostedAccountToken(),
                        "token stays until revoke finishes");
                hang.countDown();
                await(session.signOut());
                assertFalse(CredentialsFile.load(tempDir).hasHostedAccountToken());
            } finally {
                hang.countDown();
                session.close();
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Sign Out reloads Hosted mode to Creator-Funded Catalog after the local clear")
    void signOutReloadShowsFreeMusicPack() throws Exception {
        try (RevokeServer server = RevokeServer.start();
                LogCapture logs = LogCapture.attach(AccountSignInSession.class)) {
            writeHostedConfig(server);
            server.jsonRevoke(200, "{\"revoked\":true}");
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, CLOCK, new Random(30L), new FakeAudio());
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInSession session = session(
                    transport, server.baseUrl(), Duration.ofSeconds(15), manager::reloadHostedCredentials);
            try {
                manager.onClientSessionStarted();
                waitForStatusBearer(server, "Bearer " + TOKEN);
                waitForRemoteRefreshSettled(manager);
                int requestsAfterStart = server.requests.size();

                session.open();
                AccountSignInSnapshot signedOut = await(session.signOut());
                assertEquals(AccountSignInView.SIGNED_OUT, signedOut.view());
                assertEquals("Signed out", signedOut.statusText());
                waitForCatalogAfter(server, requestsAfterStart);
                waitForRemoteRefreshSettled(manager);
                waitForModeLine(manager, "Mode: Hosted (Creator-Funded Catalog)");

                assertEquals(1, server.revokeRequests.get());
                assertEquals("Bearer " + TOKEN, server.lastRevokeAuthorization.get());
                assertFalse(CredentialsFile.load(tempDir).hasHostedAccountToken());
                assertEquals(STABILITY, CredentialsFile.load(tempDir).stabilityApiKey());
                assertEquals(LLM, CredentialsFile.load(tempDir).llmApiKey());
                assertFalse(manager.productionRuntime().hostedGeneration().accounts().hasToken());
                assertEquals("Mode: Hosted (Creator-Funded Catalog)", manager.statusModeLine());
                for (RecordedRequest request : server.requests.subList(
                        requestsAfterStart, server.requests.size())) {
                    if ("/v1/auth/token/revoke".equals(request.path)) {
                        continue;
                    }
                    assertTrue(request.authorization == null || request.authorization.isBlank(),
                            request.path + " carried " + request.authorization);
                }
                assertFalse(logs.joined().contains(TOKEN), logs.joined());
            } finally {
                session.close();
                transport.close();
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Credentials writer sign-out still clears only the hosted token")
    void writerSignOutClearsOnlyTheToken() throws IOException {
        String original = """
                # Keep this file private. Never share it or include it in modpack exports.
                hosted_account_token: "hosted-sign-out-token-value"
                stability_api_key: "stability-key-value"
                llm_api_key: "llm-key-value"
                extra_key: stay
                """;
        Path file = tempDir.resolve(CredentialsFile.FILE_NAME);
        Files.writeString(file, original);
        assertTrue(CredentialsWriter.clearHostedAccountToken(tempDir).success());
        String updated = Files.readString(file);
        assertEquals(original.replace(
                "hosted_account_token: \"hosted-sign-out-token-value\"",
                "hosted_account_token: \"\""), updated);
        CredentialsFile loaded = CredentialsFile.load(tempDir);
        assertEquals("", loaded.hostedAccountToken());
        assertEquals(STABILITY, loaded.stabilityApiKey());
        assertEquals(LLM, loaded.llmApiKey());
    }

    @Test
    @DisplayName("Account screen Sign Out is wired and the placeholder is gone")
    void screenSignOutReplacesPlaceholder() throws Exception {
        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AccountSignInScreen.java"));
        String session = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AccountSignInSession.java"));
        assertTrue(screen.contains("session.signOut()"));
        assertFalse(screen.contains("signOutPlaceholder"));
        assertFalse(session.contains("signOutPlaceholder"));
        assertTrue(session.contains("CredentialsWriter.clearHostedAccountToken"));
        assertTrue(session.contains("revokeClient.revoke"));
        assertTrue(screen.contains("session.whenSignOutFinished(transport::close)"));
    }

    private void assertSignOutClears(int status, String body, Duration timeout, boolean hang)
            throws Exception {
        writeCredentials();
        CountDownLatch hold = new CountDownLatch(1);
        try (RevokeServer server = RevokeServer.start();
                LogCapture sessionLogs = LogCapture.attach(AccountSignInSession.class);
                LogCapture revokeLogs = LogCapture.attach(HostedTokenRevokeClient.class);
                LogCapture writerLogs = LogCapture.attach(CredentialsWriter.class);
                LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class)) {
            if (hang) {
                server.onRevoke(exchange -> {
                    try {
                        if (!hold.await(5L, TimeUnit.SECONDS)) {
                            throw new IOException("revoke hang was not released");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                    RevokeServer.write(exchange, status, body);
                });
            } else {
                server.jsonRevoke(status, body);
            }
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AccountSignInSession session = session(transport, server.baseUrl(), timeout, () -> { });
            try {
                session.open();
                assertEquals(AccountSignInView.SIGNED_IN, session.snapshot().view());
                AccountSignInSnapshot signedOut = await(session.signOut());
                assertEquals(1, server.revokeRequests.get());
                assertEquals("Bearer " + TOKEN, server.lastRevokeAuthorization.get());
                assertEquals(AccountSignInView.SIGNED_OUT, signedOut.view());
                assertEquals("Signed out", signedOut.statusText());
                assertTrue(signedOut.visibleText().contains("Signed out"));
                assertFalse(signedOut.visibleText().contains(TOKEN));
                CredentialsFile loaded = CredentialsFile.load(tempDir);
                assertFalse(loaded.hasHostedAccountToken());
                assertEquals("", loaded.hostedAccountToken());
                assertEquals(STABILITY, loaded.stabilityApiKey());
                assertEquals(LLM, loaded.llmApiKey());
                String logs = sessionLogs.joined() + "\n" + revokeLogs.joined() + "\n"
                        + writerLogs.joined() + "\n" + transportLogs.joined();
                assertFalse(logs.contains(TOKEN), logs);
            } finally {
                hold.countDown();
                session.close();
                transport.close();
            }
        }
    }

    private AccountSignInSession session(
            RemoteHttpTransport transport,
            String baseUrl,
            Duration timeout,
            Runnable afterChange) {
        return new AccountSignInSession(
                transport,
                URI.create(baseUrl),
                System::nanoTime,
                tempDir,
                true,
                false,
                uri -> true,
                CLIPBOARD::set,
                afterChange,
                timeout);
    }

    private void writeCredentials() throws IOException {
        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                hosted_account_token: "%s"
                stability_api_key: "%s"
                llm_api_key: "%s"
                """.formatted(TOKEN, STABILITY, LLM));
    }

    private void writeHostedConfig(RevokeServer server) throws IOException {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: "%s"
                  free_pack_catalog_url: "%s"
                  free_pack_download_consent: accepted
                """.formatted(server.baseUrl(), server.url("/free-pack.json")));
        writeCredentials();
    }

    private static AccountSignInSnapshot await(
            java.util.concurrent.CompletableFuture<AccountSignInSnapshot> future) {
        return await(future, 5);
    }

    private static AccountSignInSnapshot await(
            java.util.concurrent.CompletableFuture<AccountSignInSnapshot> future, int seconds) {
        return future.orTimeout(seconds, TimeUnit.SECONDS).join();
    }

    private static void waitForStatusBearer(RevokeServer server, String bearer) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (bearer.equals(server.lastStatusAuthorization())) {
                return;
            }
            Thread.sleep(20L);
        }
        assertEquals(bearer, server.lastStatusAuthorization());
    }

    private static void waitForCatalogAfter(RevokeServer server, int previousCount) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (server.requests.size() > previousCount && server.catalogRequests.get() >= 1) {
                return;
            }
            Thread.sleep(20L);
        }
        assertTrue(server.requests.size() > previousCount,
                "expected a hosted request after clearing the token");
    }

    private static void waitForRemoteRefreshSettled(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            ProductionMusicRuntime runtime = manager.productionRuntime();
            if (runtime != null && runtime.remoteRefreshSettled()) {
                return;
            }
            Thread.sleep(20L);
        }
        ProductionMusicRuntime runtime = manager.productionRuntime();
        assertTrue(runtime != null && runtime.remoteRefreshSettled(),
                "hosted remote refresh did not settle");
    }

    private static void waitForModeLine(MusicSystemManager manager, String expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (expected.equals(manager.statusModeLine())) {
                return;
            }
            Thread.sleep(20L);
        }
        assertEquals(expected, manager.statusModeLine());
    }

    private record RecordedRequest(String path, String authorization) {
    }

    private static final class RevokeServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        private volatile Handler revokeHandler;
        final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        final AtomicInteger revokeRequests = new AtomicInteger();
        final AtomicInteger catalogRequests = new AtomicInteger();
        final AtomicReference<String> lastRevokeAuthorization = new AtomicReference<>();

        private RevokeServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static RevokeServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            RevokeServer fixture = new RevokeServer(server, executor);
            server.createContext("/", fixture::handle);
            server.start();
            return fixture;
        }

        int port() {
            return server.getAddress().getPort();
        }

        String baseUrl() {
            return "http://127.0.0.1:" + port();
        }

        String url(String path) {
            return baseUrl() + path;
        }

        void jsonRevoke(int status, String body) {
            onRevoke(exchange -> write(exchange, status, body));
        }

        void onRevoke(Handler handler) {
            this.revokeHandler = handler;
        }

        String lastStatusAuthorization() {
            String last = null;
            for (RecordedRequest request : requests) {
                if ("/v1/account/status".equals(request.path)) {
                    last = request.authorization;
                }
            }
            return last;
        }

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            exchange.getRequestBody().readAllBytes();
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            requests.add(new RecordedRequest(path, authorization));
            if ("/v1/auth/token/revoke".equals(path)) {
                revokeRequests.incrementAndGet();
                lastRevokeAuthorization.set(authorization);
                Handler handler = revokeHandler;
                if (handler == null) {
                    write(exchange, 404, "{\"error\":\"missing\"}");
                    return;
                }
                handler.handle(exchange);
                return;
            }
            if ("/v1/account/status".equals(path)) {
                write(exchange, 200, """
                        {"schema_version":1,"tier":"LIBRARY_PASS","generation_allowed":true,\
                        "credits_remaining":42,"catalog_url":"%s"}
                        """.formatted(url("/v1/catalog")));
                return;
            }
            if ("/v1/catalog".equals(path) || "/free-pack.json".equals(path)) {
                catalogRequests.incrementAndGet();
                write(exchange, 200, """
                        {"schema_version":1,"catalog_version":"test","generated_at":"2026-12-20T00:00:00Z","tracks":[]}
                        """);
                return;
            }
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        }

        static void write(HttpExchange exchange, int status, String body) throws IOException {
            byte[] payload = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, payload.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(payload);
            }
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }

        @FunctionalInterface
        private interface Handler {
            void handle(HttpExchange exchange) throws IOException;
        }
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
