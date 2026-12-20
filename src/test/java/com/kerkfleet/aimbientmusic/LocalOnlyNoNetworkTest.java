package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Spec DW-16: LOCAL_ONLY makes zero HTTP requests during a simulated session.
 */
class LocalOnlyNoNetworkTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("LOCAL_ONLY simulated session makes zero HTTP requests to mock servers")
    void localOnlySessionMakesZeroHttpRequests() throws Exception {
        try (CountingServer catalog = CountingServer.start();
                CountingServer hosted = CountingServer.start();
                CountingServer stability = CountingServer.start()) {
            Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
            Files.createDirectories(tracks);
            SyntheticWav.write(tracks.resolve("local.wav"), 105_000L);
            Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                    connection:
                      mode: local_only
                      server_url: "%s"
                      free_pack_catalog_url: "%s"
                    """.formatted(hosted.baseUrl(), catalog.baseUrl() + "/catalog"));
            Files.writeString(tempDir.resolve("aimbient-music-credentials.yml"), """
                    hosted_account_token: "should-not-be-used"
                    stability_api_key: "should-not-be-used"
                    """);

            FakeAudio audio = new FakeAudio();
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC),
                    new Random(28L), audio);
            try {
                manager.onClientSessionStarted();
                waitForLocalScan(manager);
                for (int i = 0; i < 20; i++) {
                    manager.onTick(plains());
                }
                manager.onClientSessionEnded();
                manager.onClientSessionStarted();
                manager.onTick(plains());
                manager.shutdown();
            } finally {
                if (!manager.isShutdown()) {
                    manager.shutdown();
                }
            }

            assertEquals(0, catalog.requests.get());
            assertEquals(0, hosted.requests.get());
            assertEquals(0, stability.requests.get());
            assertTrue(manager.generation() instanceof NoGeneration
                    || manager.isShutdown());
        }
    }

    private static void waitForLocalScan(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (manager.productionRuntime().localLibrary() != null
                    && !manager.productionRuntime().localLibrary().indexedTracks().isEmpty()) {
                return;
            }
            Thread.sleep(20L);
        }
        manager.productionRuntime().localLibrary().scanNow();
    }

    private static ContextSnapshot plains() {
        return new ContextSnapshot(
                "session-local",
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
                java.util.List.of(),
                true,
                false);
    }

    private static final class CountingServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        final AtomicInteger requests = new AtomicInteger();

        private CountingServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static CountingServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            CountingServer fixture = new CountingServer(server, executor);
            server.createContext("/", fixture::count);
            server.start();
            return fixture;
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        private void count(HttpExchange exchange) throws IOException {
            requests.incrementAndGet();
            byte[] body = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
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
