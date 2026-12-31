package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.gui.AccountSignInSession;
import com.kerkfleet.aimbientmusic.client.gui.AccountSignInSnapshot;
import com.kerkfleet.aimbientmusic.client.gui.AccountSignInView;
import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.configuration.CredentialsWriter;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Mid-session hosted token save and clear take effect immediately. Fake HTTP
 * only; no live generation credits.
 */
class HostedCredentialsReloadTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-30T00:00:00Z"), ZoneOffset.UTC);
    private static final String OLD_TOKEN = "hosted-old-token-value";
    private static final String NEW_TOKEN = "hosted-device-flow-token-value";
    private static final AtomicReference<String> CLIPBOARD = new AtomicReference<>();

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Hosted mid-session save uses the new token on GET /v1/account/status")
    void hostedSaveMidSessionUsesNewTokenForAccountStatus() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            writeHostedConfig(server, OLD_TOKEN, "accepted");
            MusicSystemManager manager = startManager();
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeNanoClock signInClock = new FakeNanoClock(1_700_000_000_000L);
            server.json("/v1/auth/device/start", 200, startBody(server.baseUrl()));
            server.json("/v1/auth/device/poll", 200, fixture("device-poll.approved.json"));
            AccountSignInSession session = new AccountSignInSession(
                    transport,
                    URI.create(server.baseUrl()),
                    signInClock,
                    tempDir,
                    true,
                    false,
                    uri -> true,
                    CLIPBOARD::set,
                    manager::reloadHostedCredentials);
            try {
                manager.onClientSessionStarted();
                waitForStatusBearer(server, "Bearer " + OLD_TOKEN);
                assertTrue(manager.productionRuntime().hostedGeneration().accounts().hasToken());

                session.open();
                await(session.startSignIn());
                signInClock.advanceMillis(5_000L);
                await(session.tickFuture());
                AccountSignInSnapshot saved = await(session.tickFuture());
                assertEquals(AccountSignInView.SUCCESS, saved.view());
                assertEquals(NEW_TOKEN, CredentialsFile.load(tempDir).hostedAccountToken());

                waitForStatusBearer(server, "Bearer " + NEW_TOKEN);
                assertTrue(manager.productionRuntime().hostedGeneration().accounts().hasToken());
                assertEquals("Bearer " + NEW_TOKEN, server.lastStatusAuthorization());
            } finally {
                session.close();
                transport.close();
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Director ticks during a mid-session Hosted reload keep the session and use the new token")
    void ticksDuringHostedReloadKeepSessionAndUseNewToken() throws Exception {
        try (HostedMockServer server = HostedMockServer.start();
                LogCapture logs = LogCapture.attach(MusicSystemManager.class)) {
            writeHostedConfig(server, OLD_TOKEN, "accepted");
            MusicSystemManager manager = startManager();
            AtomicBoolean ticking = new AtomicBoolean(true);
            AtomicInteger ticks = new AtomicInteger();
            AtomicReference<Throwable> tickError = new AtomicReference<>();
            Thread ticker = new Thread(() -> {
                while (ticking.get()) {
                    try {
                        manager.onTick(plains());
                        ticks.incrementAndGet();
                    } catch (Throwable failure) {
                        tickError.compareAndSet(null, failure);
                    }
                }
            }, "hosted-reload-tick");
            ticker.setDaemon(true);
            try {
                manager.onClientSessionStarted();
                waitForStatusBearer(server, "Bearer " + OLD_TOKEN);
                waitForRemoteRefreshSettled(manager);
                ticker.start();
                long tickDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (ticks.get() < 1 && System.nanoTime() < tickDeadline) {
                    Thread.sleep(10L);
                }
                assertTrue(ticks.get() >= 1, "director ticks must run before reload");

                CredentialsWriter.Result saved =
                        CredentialsWriter.writeHostedAccountToken(tempDir, NEW_TOKEN);
                assertTrue(saved.success());
                for (int i = 0; i < 8; i++) {
                    manager.reloadHostedCredentials();
                    waitForStatusBearer(server, "Bearer " + NEW_TOKEN);
                    waitForRemoteRefreshSettled(manager);
                }

                ticking.set(false);
                ticker.join(TimeUnit.SECONDS.toMillis(5));
                assertFalse(ticker.isAlive(), "tick thread must finish");
                assertEquals(null, tickError.get());
                assertTrue(ticks.get() > 8, "ticks must continue during reload");
                assertTrue(manager.productionRuntime().sessionActive());
                assertTrue(manager.productionRuntime().hostedGeneration().accounts().hasToken());
                assertEquals("Bearer " + NEW_TOKEN, server.lastStatusAuthorization());
                assertFalse(logs.joined().contains("Error during director tick processing"),
                        logs.joined());
            } finally {
                ticking.set(false);
                ticker.join(TimeUnit.SECONDS.toMillis(5));
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Title Screen session end during reload returns without waiting")
    void titleScreenSessionEndDuringReloadDoesNotWait() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            writeHostedConfig(server, NEW_TOKEN, "accepted");
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                waitForStatusBearer(server, "Bearer " + NEW_TOKEN);
                waitForRemoteRefreshSettled(manager);
                manager.onClientSessionEnded();
                assertFalse(manager.productionRuntime().sessionActive());
                int statusAfterLeave = server.statusRequests.get();

                ReentrantLock sessionLock = sessionLock(manager);
                CountDownLatch held = new CountDownLatch(1);
                CountDownLatch release = new CountDownLatch(1);
                Thread holder = new Thread(
                        () -> holdLockUntilReleased(sessionLock, held, release),
                        "hosted-reload-lock-holder");
                holder.setDaemon(true);
                holder.start();
                assertTrue(held.await(5L, TimeUnit.SECONDS), "lock holder must start");

                AtomicBoolean ended = new AtomicBoolean();
                Thread titleTick = new Thread(() -> {
                    manager.onClientSessionEnded();
                    ended.set(true);
                }, "title-screen-session-end");
                titleTick.setDaemon(true);
                titleTick.start();
                titleTick.join(200L);
                assertTrue(ended.get(), "already-ended Title Screen session end must not wait");
                assertFalse(titleTick.isAlive());

                release.countDown();
                holder.join(TimeUnit.SECONDS.toMillis(5));

                AtomicBoolean ticking = new AtomicBoolean(true);
                AtomicInteger ends = new AtomicInteger();
                AtomicReference<Throwable> tickError = new AtomicReference<>();
                Thread ticker = new Thread(() -> {
                    while (ticking.get()) {
                        try {
                            manager.onClientSessionEnded();
                            ends.incrementAndGet();
                        } catch (Throwable failure) {
                            tickError.compareAndSet(null, failure);
                        }
                    }
                }, "title-screen-reload-tick");
                ticker.setDaemon(true);
                ticker.start();
                long endDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (ends.get() < 1 && System.nanoTime() < endDeadline) {
                    Thread.sleep(10L);
                }
                assertTrue(ends.get() >= 1, "Title Screen session end must run before reload");

                CredentialsWriter.Result saved =
                        CredentialsWriter.writeHostedAccountToken(tempDir, OLD_TOKEN);
                assertTrue(saved.success());
                for (int i = 0; i < 8; i++) {
                    manager.reloadHostedCredentials();
                }

                ticking.set(false);
                ticker.join(TimeUnit.SECONDS.toMillis(5));
                assertFalse(ticker.isAlive(), "Title Screen tick thread must finish");
                assertEquals(null, tickError.get());
                assertTrue(ends.get() > 8, "Title Screen session end must continue during reload");
                assertFalse(manager.productionRuntime().sessionActive());
                assertEquals(statusAfterLeave, server.statusRequests.get(),
                        "Title Screen reload must not start a hosted session");
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("World leave during reload retries and ends the session after the lock is free")
    void worldLeaveDuringReloadRetriesAndEndsSession() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            writeHostedConfig(server, OLD_TOKEN, "accepted");
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                waitForStatusBearer(server, "Bearer " + OLD_TOKEN);
                waitForRemoteRefreshSettled(manager);
                assertTrue(manager.productionRuntime().sessionActive());

                ReentrantLock sessionLock = sessionLock(manager);
                CountDownLatch held = new CountDownLatch(1);
                CountDownLatch release = new CountDownLatch(1);
                Thread holder = new Thread(
                        () -> holdLockUntilReleased(sessionLock, held, release),
                        "world-leave-lock-holder");
                holder.setDaemon(true);
                holder.start();
                assertTrue(held.await(5L, TimeUnit.SECONDS), "lock holder must start");

                AtomicBoolean returned = new AtomicBoolean();
                Thread leaveTick = new Thread(() -> {
                    manager.onClientSessionEnded();
                    returned.set(true);
                }, "world-leave-session-end");
                leaveTick.setDaemon(true);
                leaveTick.start();
                leaveTick.join(200L);
                assertTrue(returned.get(), "world leave must not wait for the session lock");
                assertFalse(leaveTick.isAlive());
                assertTrue(manager.productionRuntime().sessionActive(),
                        "world leave must retry after the lock is free");

                release.countDown();
                holder.join(TimeUnit.SECONDS.toMillis(5));

                long retryDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (manager.productionRuntime().sessionActive()
                        && System.nanoTime() < retryDeadline) {
                    manager.onClientSessionEnded();
                    Thread.sleep(10L);
                }
                assertFalse(manager.productionRuntime().sessionActive());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Clearing the token drops the bearer and returns Creator-Funded Catalog")
    void clearMidSessionDropsBearerAndShowsFreeMusicPack() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            writeHostedConfig(server, OLD_TOKEN, "accepted");
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                waitForStatusBearer(server, "Bearer " + OLD_TOKEN);
                waitForRemoteRefreshSettled(manager);
                int requestsAfterStart = server.requests.size();

                CredentialsWriter.Result cleared = CredentialsWriter.clearHostedAccountToken(tempDir);
                assertTrue(cleared.success());
                manager.reloadHostedCredentials();
                waitForCatalogAfter(server, requestsAfterStart);
                waitForRemoteRefreshSettled(manager);
                waitForModeLine(manager, "Mode: Hosted (Creator-Funded Catalog)");

                assertFalse(CredentialsFile.load(tempDir).hasHostedAccountToken());
                assertNotNull(manager.productionRuntime().hostedGeneration());
                assertFalse(manager.productionRuntime().hostedGeneration().accounts().hasToken());
                assertEquals("Mode: Hosted (Creator-Funded Catalog)", manager.statusModeLine());
                for (RecordedRequest request : server.requests.subList(
                        requestsAfterStart, server.requests.size())) {
                    assertTrue(request.authorization == null || request.authorization.isBlank(),
                            request.path + " carried " + request.authorization);
                }
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("BYOK save reloads the snapshot and makes no hosted request")
    void byokSaveMakesNoHostedRequest() throws Exception {
        try (HostedMockServer hosted = HostedMockServer.start();
                CountingServer stability = CountingServer.start()) {
            writeModeConfig("byok_stability", hosted, "");
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, CLOCK, new Random(30L), new FakeAudio(), stability.uri());
            try {
                manager.onClientSessionStarted();
                Thread.sleep(150L);
                int hostedBefore = hosted.requests.size();

                CredentialsWriter.Result saved =
                        CredentialsWriter.writeHostedAccountToken(tempDir, NEW_TOKEN);
                assertTrue(saved.success());
                manager.reloadHostedCredentials();
                Thread.sleep(200L);

                assertEquals(ConnectionMode.BYOK_STABILITY, manager.productionRuntime().mode());
                assertEquals(NEW_TOKEN, CredentialsFile.load(tempDir).hostedAccountToken());
                assertEquals(hostedBefore, hosted.requests.size());
                assertEquals(0, hosted.statusRequests.get());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Local Only save reloads the snapshot and makes no hosted request")
    void localSaveMakesNoHostedRequest() throws Exception {
        try (HostedMockServer hosted = HostedMockServer.start()) {
            writeModeConfig("local_only", hosted, "");
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                Thread.sleep(150L);

                CredentialsWriter.Result saved =
                        CredentialsWriter.writeHostedAccountToken(tempDir, NEW_TOKEN);
                assertTrue(saved.success());
                manager.reloadHostedCredentials();
                Thread.sleep(200L);

                assertEquals(ConnectionMode.LOCAL_ONLY, manager.productionRuntime().mode());
                assertEquals(NEW_TOKEN, CredentialsFile.load(tempDir).hostedAccountToken());
                assertEquals(0, hosted.requests.size());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Title Screen save with no world reloads the snapshot for the next join")
    void noSessionSaveReloadsSnapshotWithoutHostedCall() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            writeHostedConfig(server, "", "accepted");
            MusicSystemManager manager = startManager();
            try {
                CredentialsWriter.Result saved =
                        CredentialsWriter.writeHostedAccountToken(tempDir, NEW_TOKEN);
                assertTrue(saved.success());
                manager.reloadHostedCredentials();
                Thread.sleep(200L);
                assertEquals(0, server.requests.size(),
                        "reload with no session must not call the hosted service");

                manager.onClientSessionStarted();
                waitForStatusBearer(server, "Bearer " + NEW_TOKEN);
                assertEquals("Bearer " + NEW_TOKEN, server.lastStatusAuthorization());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Hosted credential reload leaves Free Music Pack consent unchanged")
    void reloadLeavesFreePackConsentUnchanged() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            writeHostedConfig(server, "", "unset");
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                Thread.sleep(150L);
                assertTrue(manager.needsFreePackDownloadConsent());
                assertEquals(0, server.catalogRequests.get());

                CredentialsWriter.Result saved =
                        CredentialsWriter.writeHostedAccountToken(tempDir, NEW_TOKEN);
                assertTrue(saved.success());
                manager.reloadHostedCredentials();
                Thread.sleep(200L);

                String yaml = Files.readString(tempDir.resolve("aimbient-music.yml"));
                assertTrue(yaml.contains("free_pack_download_consent: unset"), yaml);
                assertTrue(manager.needsFreePackDownloadConsent());
                assertEquals(0, server.catalogRequests.get());
                assertEquals(0, server.statusRequests.get());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Account sign-in screen applies saved credentials through the reload hook")
    void signInScreenCallsReloadHookAfterSave() throws Exception {
        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AccountSignInScreen.java"));
        String session = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AccountSignInSession.java"));
        assertTrue(screen.contains("reloadHostedCredentials"));
        assertTrue(screen.contains("manager.reloadHostedCredentials()"));
        assertTrue(session.contains("afterSuccessfulSave.run()"));
    }

    private MusicSystemManager startManager() {
        return MusicSystemManager.startProduction(
                tempDir, CLOCK, new Random(30L), new FakeAudio());
    }

    private static ReentrantLock sessionLock(MusicSystemManager manager) throws Exception {
        Field field = MusicSystemManager.class.getDeclaredField("sessionLock");
        field.setAccessible(true);
        return (ReentrantLock) field.get(manager);
    }

    private static void holdLockUntilReleased(
            ReentrantLock sessionLock, CountDownLatch held, CountDownLatch release) {
        sessionLock.lock();
        try {
            held.countDown();
            if (!release.await(5L, TimeUnit.SECONDS)) {
                throw new IllegalStateException("session lock was not released");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            sessionLock.unlock();
        }
    }

    private static <T> T await(CompletableFuture<T> future) {
        return future.orTimeout(5, TimeUnit.SECONDS).join();
    }

    private static String fixture(String name) throws IOException {
        String path = "/device-flow/" + name;
        try (InputStream in = HostedCredentialsReloadTest.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("Missing fixture " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String startBody(String baseUrl) throws IOException {
        return fixture("device-start.valid.json")
                .replace("https://api.aimbientmusic.com/link?code=BCDF-GHJK",
                        baseUrl + "/link?code=BCDF-GHJK")
                .replace("https://api.aimbientmusic.com/link", baseUrl + "/link");
    }

    private void writeHostedConfig(HostedMockServer server, String token, String consent)
            throws IOException {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: "%s"
                  free_pack_catalog_url: "%s"
                  free_pack_download_consent: %s
                """.formatted(server.baseUrl(), server.url("/free-pack.json"), consent));
        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                hosted_account_token: "%s"
                stability_api_key: ""
                llm_api_key: ""
                """.formatted(token));
    }

    private void writeModeConfig(String mode, HostedMockServer hosted, String token) throws IOException {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: %s
                  server_url: "%s"
                  free_pack_catalog_url: "%s"
                """.formatted(mode, hosted.baseUrl(), hosted.url("/free-pack.json")));
        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                hosted_account_token: "%s"
                stability_api_key: "byok-test-key"
                llm_api_key: ""
                """.formatted(token));
    }

    private static void waitForStatusBearer(HostedMockServer server, String bearer) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (bearer.equals(server.lastStatusAuthorization())) {
                return;
            }
            Thread.sleep(20L);
        }
        assertEquals(bearer, server.lastStatusAuthorization(),
                "expected account status with " + bearer + ", saw " + server.statusAuthorizations());
    }

    private static void waitForCatalogAfter(HostedMockServer server, int previousCount) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (server.requests.size() > previousCount && server.catalogRequests.get() >= 1) {
                boolean sawCatalog = false;
                for (int i = previousCount; i < server.requests.size(); i++) {
                    String path = server.requests.get(i).path;
                    if ("/free-pack.json".equals(path) || "/v1/catalog".equals(path)) {
                        sawCatalog = true;
                    }
                }
                if (sawCatalog) {
                    return;
                }
            }
            Thread.sleep(20L);
        }
        assertTrue(server.requests.size() > previousCount,
                "expected a hosted request after clearing the token");
    }

    private static ContextSnapshot plains() {
        return new ContextSnapshot(
                "session-reload",
                "overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                20.0f,
                -1L,
                -1L,
                0,
                Double.POSITIVE_INFINITY,
                false,
                false,
                List.of(),
                true,
                false);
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

    private static final class HostedMockServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        private final Map<String, Handler> handlers = new ConcurrentHashMap<>();
        final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        final AtomicInteger statusRequests = new AtomicInteger();
        final AtomicInteger catalogRequests = new AtomicInteger();

        private HostedMockServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static HostedMockServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            HostedMockServer fixture = new HostedMockServer(server, executor);
            server.createContext("/", fixture::handle);
            server.start();
            return fixture;
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        String url(String path) {
            return baseUrl() + path;
        }

        void json(String path, int status, String body) {
            handlers.put(path, exchange -> write(exchange, status, body));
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

        List<String> statusAuthorizations() {
            List<String> values = new ArrayList<>();
            for (RecordedRequest request : requests) {
                if ("/v1/account/status".equals(request.path)) {
                    values.add(request.authorization);
                }
            }
            return values;
        }

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            exchange.getRequestBody().readAllBytes();
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            requests.add(new RecordedRequest(path, authorization));
            Handler handler = handlers.get(path);
            if (handler != null) {
                handler.handle(exchange);
                return;
            }
            byte[] body;
            if ("/v1/account/status".equals(path)) {
                statusRequests.incrementAndGet();
                body = """
                        {"schema_version":1,"tier":"LIBRARY_PASS","generation_allowed":true,\
                        "credits_remaining":42,"catalog_url":"%s"}
                        """.formatted(url("/v1/catalog")).getBytes(StandardCharsets.UTF_8);
            } else if ("/v1/catalog".equals(path) || "/free-pack.json".equals(path)) {
                catalogRequests.incrementAndGet();
                body = """
                        {"schema_version":1,"catalog_version":"test","generated_at":"2026-12-20T00:00:00Z","tracks":[]}
                        """.getBytes(StandardCharsets.UTF_8);
            } else {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }
            write(exchange, 200, new String(body, StandardCharsets.UTF_8));
        }

        private static void write(HttpExchange exchange, int status, String body) throws IOException {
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

    private static final class CountingServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;

        private CountingServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static CountingServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            server.createContext("/", exchange -> {
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
            });
            server.start();
            return new CountingServer(server, executor);
        }

        URI uri() {
            return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    private static final class FakeNanoClock implements LongSupplier {
        private final AtomicLong nanos;

        FakeNanoClock(long startEpochMillis) {
            this.nanos = new AtomicLong(TimeUnit.MILLISECONDS.toNanos(startEpochMillis));
        }

        void advanceMillis(long deltaMillis) {
            nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(deltaMillis));
        }

        @Override
        public long getAsLong() {
            return nanos.get();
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
