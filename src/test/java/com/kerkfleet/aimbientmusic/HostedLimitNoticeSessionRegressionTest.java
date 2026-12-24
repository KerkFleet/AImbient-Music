package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.notice.HostedLimitNotice;
import com.kerkfleet.aimbientmusic.client.notice.NoticeSink;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedGenerationPort;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Session leave and rejoin must not reprint a stale Hosted limit notice.
 * Uses a localhost mock, {@link HostedGenerationPort#await}, and status futures.
 * No Minecraft chat and no generation credits.
 */
class HostedLimitNoticeSessionRegressionTest {

    private static final String TOKEN = "hosted-test-token-value";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Leave and rejoin after 429 or 402 does not reprint a stale notice; a fresh trip posts once")
    void leaveAndRejoinDoesNotReprintStaleLimitNotice() throws Exception {
        try (HostedSessionServer server = HostedSessionServer.start()) {
            writeHostedConfig(server);
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, Clock.systemUTC(), new Random(25L), new SilentAudio());
            HostedLimitNotice notice = new HostedLimitNotice();
            RecordingSink sink = new RecordingSink();
            try {
                startAndAwaitGeneration(manager);
                manager.generation().requestAsync(canonicalRequest(), "req-429");
                awaitGenerate(manager, "req-429");
                assertTrue(manager.hostedRateLimited());
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(List.of(HostedLimitNotice.RATE_LIMITED_KEY), sink.keys);

                manager.onClientSessionEnded();
                notice.reset();
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(1, sink.keys.size(), "rejoin must not reprint a stale rate-limit notice");
                assertFalse(manager.hostedRateLimited());
                assertEquals(1, server.generateRequests.get());

                startAndAwaitGeneration(manager);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(1, sink.keys.size());
                manager.generation().requestAsync(canonicalRequest(), "req-429-fresh");
                awaitGenerate(manager, "req-429-fresh");
                assertTrue(manager.hostedRateLimited());
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(
                        List.of(HostedLimitNotice.RATE_LIMITED_KEY, HostedLimitNotice.RATE_LIMITED_KEY),
                        sink.keys);
                assertEquals(2, server.generateRequests.get());

                manager.onClientSessionEnded();
                notice.reset();
                server.generateStatus = 402;
                server.generateBody = """
                        {"schema_version":1,"error":"spend_cap_reached","message":"spend cap reached"}
                        """;
                startAndAwaitGeneration(manager);
                server.capped.set(true);
                manager.generation().requestAsync(canonicalRequest(), "req-cap");
                awaitGenerate(manager, "req-cap");
                hostedPort(manager).accounts().refreshAfterPaymentRequired()
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertTrue(manager.hostedSpendCapReached());
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(
                        List.of(
                                HostedLimitNotice.RATE_LIMITED_KEY,
                                HostedLimitNotice.RATE_LIMITED_KEY,
                                HostedLimitNotice.SPEND_CAP_KEY),
                        sink.keys);

                manager.onClientSessionEnded();
                notice.reset();
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(3, sink.keys.size(), "rejoin must not reprint a stale spend-cap notice");
                assertFalse(manager.hostedSpendCapReached());
                assertEquals(3, server.generateRequests.get());

                server.capped.set(false);
                startAndAwaitGeneration(manager);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(3, sink.keys.size());
                server.capped.set(true);
                manager.generation().requestAsync(canonicalRequest(), "req-cap-fresh");
                awaitGenerate(manager, "req-cap-fresh");
                hostedPort(manager).accounts().refreshAfterPaymentRequired()
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertTrue(manager.hostedSpendCapReached());
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(
                        List.of(
                                HostedLimitNotice.RATE_LIMITED_KEY,
                                HostedLimitNotice.RATE_LIMITED_KEY,
                                HostedLimitNotice.SPEND_CAP_KEY,
                                HostedLimitNotice.SPEND_CAP_KEY),
                        sink.keys);
                assertEquals(4, server.generateRequests.get());
            } finally {
                manager.shutdown();
            }
        }
    }

    private void writeHostedConfig(HostedSessionServer server) throws IOException {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: "%s"
                  free_pack_catalog_url: "%s"
                  free_pack_download_consent: accepted
                music_system:
                  player_settings:
                    generation_frequency: 100
                """.formatted(server.baseUrl(), server.url("/free-pack.json")));
        Files.writeString(tempDir.resolve("aimbient-music-credentials.yml"), """
                hosted_account_token: "%s"
                stability_api_key: ""
                """.formatted(TOKEN));
    }

    private static void startAndAwaitGeneration(MusicSystemManager manager) {
        manager.onClientSessionStarted();
        HostedGenerationPort port = hostedPort(manager);
        port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
        assertEquals(GenerationAvailability.AVAILABLE, manager.generation().availability());
    }

    private static void awaitGenerate(MusicSystemManager manager, String requestId) {
        assertTrue(hostedPort(manager).await(requestId, 10, TimeUnit.SECONDS));
    }

    private static HostedGenerationPort hostedPort(MusicSystemManager manager) {
        HostedGenerationPort port = manager.productionRuntime().hostedGeneration();
        assertNotNull(port);
        return port;
    }

    private static TrackRequest canonicalRequest() {
        ContextFingerprint context = new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:cherry_grove",
                Set.of("minecraft:is_overworld", "aimbientmusic:forest"),
                false,
                "dusk",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.SHORT, PlaybackPriority.AMBIENT, true);
    }

    private static final class RecordingSink implements NoticeSink {
        private final List<String> keys = new ArrayList<>();

        @Override
        public void post(String langKey) {
            keys.add(langKey);
        }
    }

    private static final class SilentAudio implements AudioPlaybackPort {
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

    private static final class HostedSessionServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        final AtomicInteger generateRequests = new AtomicInteger();
        final AtomicBoolean capped = new AtomicBoolean(false);
        volatile int generateStatus = 429;
        volatile String generateBody = """
                {"schema_version":1,"error":"rate_limited","message":"slow down"}
                """;

        private HostedSessionServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static HostedSessionServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            HostedSessionServer fixture = new HostedSessionServer(server, executor);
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

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            exchange.getRequestBody().readAllBytes();
            if ("/v1/account/status".equals(path)) {
                String body = capped.get()
                        ? """
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": false,
                                  "credits_remaining": 4,
                                  "catalog_url": "%s"
                                }
                                """.formatted(url("/v1/catalog"))
                        : """
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": true,
                                  "credits_remaining": 42,
                                  "catalog_url": "%s"
                                }
                                """.formatted(url("/v1/catalog"));
                write(exchange, 200, body, null);
                return;
            }
            if ("/v1/generate".equals(path)) {
                generateRequests.incrementAndGet();
                write(exchange, generateStatus, generateBody, generateStatus == 429 ? "300" : null);
                return;
            }
            if ("/v1/catalog".equals(path) || "/free-pack.json".equals(path)) {
                write(exchange, 200, """
                        {"schema_version":1,"catalog_version":"test","generated_at":"2026-12-20T00:00:00Z","tracks":[]}
                        """, null);
                return;
            }
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        }

        private static void write(HttpExchange exchange, int status, String body, String retryAfter)
                throws IOException {
            byte[] payload = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            if (retryAfter != null) {
                exchange.getResponseHeaders().add("Retry-After", retryAfter);
            }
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
    }
}
