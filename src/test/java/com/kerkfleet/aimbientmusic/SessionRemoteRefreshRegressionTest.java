package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.library.SyntheticOgg;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Regression: session start must not reload YAML or hammer
 * hosted account/catalog endpoints, and remote HTTP must stay off the caller.
 */
class SessionRemoteRefreshRegressionTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("A second onClientSessionStarted while active does not reload YAML")
    void secondSessionStartDoesNotReloadYaml() throws Exception {
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        Files.createDirectories(tracks);
        SyntheticOgg.write(tracks.resolve("local.ogg"), 105_000L);
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: local_only
                """);
        MusicSystemManager manager = MusicSystemManager.startProduction(
                tempDir, Clock.systemUTC(), new Random(25L), new FakeAudio());
        try (LogCapture logs = LogCapture.attach(YamlConfigurationManager.class)) {
            manager.onClientSessionStarted();
            waitForLocalScan(manager);
            int afterFirst = reloadCount(logs);
            assertTrue(afterFirst >= 1, "first session start reloads YAML once");
            for (int i = 0; i < 5; i++) {
                manager.onClientSessionStarted();
                manager.onTick(plains());
            }
            assertEquals(afterFirst, reloadCount(logs),
                    "a second onClientSessionStarted while the session is active must not reload config");
        } finally {
            manager.shutdown();
        }
    }

    @Test
    @DisplayName("LOCAL_ONLY director ticks never reload YAML every second")
    void localOnlyTicksDoNotSpamConfigReload() throws Exception {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: local_only
                """);
        MusicSystemManager manager = MusicSystemManager.startProduction(
                tempDir, Clock.systemUTC(), new Random(25L), new FakeAudio());
        try (LogCapture logs = LogCapture.attach(YamlConfigurationManager.class)) {
            manager.onClientSessionStarted();
            int afterFirst = reloadCount(logs);
            for (int i = 0; i < 10; i++) {
                manager.onClientSessionStarted();
                manager.onTick(plains());
            }
            assertEquals(afterFirst, reloadCount(logs),
                    "LOCAL_ONLY must not log Manually reloading configuration every tick");
        } finally {
            manager.shutdown();
        }
    }

    @Test
    @DisplayName("Hosted library_pass ticks do not re-fetch account status or catalog every second")
    void hostedLibraryPassRespectsRefreshIntervals() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            writeHostedTokenYaml(server);
            MutableClock clock = new MutableClock(1_700_000_000_000L);
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, clock, new Random(25L), new FakeAudio());
            try {
                manager.onClientSessionStarted();
                waitForCounts(server, 1, 1);
                int statusAfterStart = server.statusRequests.get();
                int catalogAfterStart = server.catalogRequests.get();
                assertEquals(1, statusAfterStart);
                assertEquals(1, catalogAfterStart);

                for (int i = 0; i < 86; i++) {
                    clock.advance(1_000L);
                    manager.onClientSessionStarted();
                    manager.onTick(plains());
                }
                Thread.sleep(200L);
                assertEquals(statusAfterStart, server.statusRequests.get(),
                        "account status must not re-check every second");
                assertEquals(catalogAfterStart, server.catalogRequests.get(),
                        "catalog must not re-fetch every second");

                clock.advance(TimeUnit.MINUTES.toMillis(15));
                manager.onTick(plains());
                waitForCounts(server, statusAfterStart + 1, catalogAfterStart);
                assertEquals(statusAfterStart + 1, server.statusRequests.get());
                assertEquals(catalogAfterStart, server.catalogRequests.get(),
                        "catalog stays on the 24 h window when only account status is due");
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Hosted remote GET work does not run on the session caller thread")
    void hostedHttpDoesNotRunOnCallerThread() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            writeHostedTokenYaml(server);
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, Clock.systemUTC(), new Random(25L), new FakeAudio());
            ThreadCapture capture = ThreadCapture.attach(RemoteHttpTransport.class);
            try {
                String caller = Thread.currentThread().getName();
                manager.onClientSessionStarted();
                waitForCounts(server, 1, 1);
                List<String> threads = capture.remoteGetThreads();
                assertFalse(threads.isEmpty(), "expected Remote GET debug lines");
                for (String thread : threads) {
                    assertFalse(caller.equals(thread),
                            "remote HTTP must not start on the tick/caller thread, saw " + thread);
                    assertTrue(thread.startsWith("aimbient-remote-"),
                            "remote HTTP must run on the remote executor, saw " + thread);
                }
            } finally {
                capture.close();
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("LOCAL_ONLY session start and ticks make zero HTTP requests")
    void localOnlyStaysAtZeroHttp() throws Exception {
        try (HostedMockServer server = HostedMockServer.start()) {
            Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
            Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                    connection:
                      mode: local_only
                      server_url: "%s"
                      free_pack_catalog_url: "%s"
                    """.formatted(server.baseUrl(), server.url("/v1/catalog")));
            Files.writeString(tempDir.resolve("aimbient-music-credentials.yml"), """
                    hosted_account_token: "should-not-be-used"
                    stability_api_key: ""
                    """);
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, Clock.systemUTC(), new Random(25L), new FakeAudio());
            try {
                manager.onClientSessionStarted();
                for (int i = 0; i < 5; i++) {
                    manager.onClientSessionStarted();
                    manager.onTick(plains());
                }
                Thread.sleep(150L);
                assertEquals(0, server.statusRequests.get());
                assertEquals(0, server.catalogRequests.get());
            } finally {
                manager.shutdown();
            }
        }
    }

    private void writeHostedTokenYaml(HostedMockServer server) throws IOException {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: "%s"
                  free_pack_catalog_url: "%s"
                  free_pack_download_consent: accepted
                """.formatted(server.baseUrl(), server.url("/free-pack.json")));
        Files.writeString(tempDir.resolve("aimbient-music-credentials.yml"), """
                hosted_account_token: "hosted-test-token-value"
                stability_api_key: ""
                """);
    }

    private static int reloadCount(LogCapture logs) {
        int count = 0;
        for (String line : logs.messages()) {
            if (line.contains("Manually reloading configuration")) {
                count++;
            }
        }
        return count;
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

    private static void waitForCounts(HostedMockServer server, int status, int catalog) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (server.statusRequests.get() >= status && server.catalogRequests.get() >= catalog) {
                return;
            }
            Thread.sleep(20L);
        }
        assertTrue(server.statusRequests.get() >= status,
                "expected at least " + status + " status requests, got " + server.statusRequests.get());
        assertTrue(server.catalogRequests.get() >= catalog,
                "expected at least " + catalog + " catalog requests, got " + server.catalogRequests.get());
    }

    private static ContextSnapshot plains() {
        return new ContextSnapshot(
                "session-aim25",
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

    private static final class MutableClock extends Clock {
        private long millis;

        MutableClock(long startMillis) {
            this.millis = startMillis;
        }

        void advance(long deltaMillis) {
            millis += deltaMillis;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }
    }

    private static final class HostedMockServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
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

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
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
            exchange.getResponseHeaders().add("Content-Type", "application/json");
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

    private static final class ThreadCapture extends AbstractAppender implements AutoCloseable {
        private final Logger logger;
        private final List<String> threads = new ArrayList<>();

        private ThreadCapture(Logger logger) {
            super("aimbient-thread-capture", null, null, true, Property.EMPTY_ARRAY);
            this.logger = logger;
            start();
            logger.addAppender(this);
        }

        static ThreadCapture attach(Class<?> type) {
            return new ThreadCapture((Logger) LogManager.getLogger(type));
        }

        synchronized List<String> remoteGetThreads() {
            return List.copyOf(threads);
        }

        @Override
        public synchronized void append(LogEvent event) {
            String message = event.getMessage().getFormattedMessage();
            if (message.startsWith("Remote GET")) {
                threads.add(event.getThreadName());
            }
        }

        @Override
        public void close() {
            logger.removeAppender(this);
            stop();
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
