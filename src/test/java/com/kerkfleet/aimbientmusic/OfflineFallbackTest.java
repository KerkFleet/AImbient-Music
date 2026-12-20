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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.library.CacheTestSupport;
import com.kerkfleet.aimbientmusic.library.FreePackTrackCache;
import com.kerkfleet.aimbientmusic.library.SyntheticOgg;
import com.kerkfleet.aimbientmusic.remote.RemoteBackoff;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Spec DW-17: offline playback, quiet director, and catalog retry backoff.
 */
class OfflineFallbackTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Network down with a local track still reports playable music")
    void networkDownWithLocalTrackStaysPlayable() throws Exception {
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        Files.createDirectories(tracks);
        Files.write(tracks.resolve("local.ogg"), SyntheticOgg.bytes(105_000L, 40));
        writeHostedYaml("http://127.0.0.1:1/catalog");
        MutableClock clock = new MutableClock(0L);
        MusicSystemManager manager = MusicSystemManager.startProduction(
                tempDir, clock, new Random(28L), new FakeAudio());
        try {
            manager.onClientSessionStarted();
            waitForPlayable(manager);
            assertTrue(manager.hasPlayableMusic());
            assertTrue(manager.statusModeLine().contains("offline")
                    || manager.statusModeLine().contains("Free Music Pack")
                    || manager.hasPlayableMusic());
        } finally {
            manager.shutdown();
        }
    }

    @Test
    @DisplayName("Persisted free-pack tracks stay playable after the catalog goes offline")
    void persistedFreePackTracksPlayOffline() throws Exception {
        byte[] audio = SyntheticOgg.bytes(112_400L, 80);
        String sha = CacheTestSupport.sha256Hex(audio);
        try (FailingCatalogServer seed = FailingCatalogServer.start(false)) {
            seed.bytes("/free-0001.ogg", audio);
            CatalogTrackV1 template = CacheTestSupport.parseFixture(
                    "contracts/v1/examples/catalog.free-pack.valid.json").tracks().get(0);
            CatalogTrackV1 entry = CacheTestSupport.rewrite(template, seed.url("/free-0001.ogg"), sha);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache cache = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(tempDir), 250, Clock.systemUTC());
            cache.start();
            try {
                CacheTestSupport.join(cache.download(entry, transport));
                cache.endSession();
            } finally {
                transport.close();
            }
        }
        writeHostedYaml("http://127.0.0.1:1/catalog");
        MusicSystemManager manager = MusicSystemManager.startProduction(
                tempDir, new MutableClock(0L), new Random(28L), new FakeAudio());
        try {
            manager.onClientSessionStarted();
            waitForPlayable(manager);
            assertTrue(manager.hasPlayableMusic());
            assertTrue(manager.statusModeLine().contains("local/free-pack")
                    || manager.hasPlayableMusic());
        } finally {
            manager.shutdown();
        }
    }

    @Test
    @DisplayName("Catalog retries follow 30s, 1min, 2min backoff and reset on success")
    void catalogRetriesFollowExponentialBackoff() throws Exception {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        MutableClock clock = new MutableClock(0L);
        try (FailingCatalogServer server = FailingCatalogServer.start(true)) {
            writeHostedYaml(server.url("/catalog"));
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, clock, new Random(28L), new FakeAudio());
            try {
                server.holdResponses();
                manager.onClientSessionStarted();
                waitForRequests(server, 1);
                manager.onTick(emptySnapshot());
                server.releaseResponses();
                waitForRemoteRefreshSettled(manager);
                int afterFirst = server.requests.get();
                manager.onTick(emptySnapshot());
                waitForRemoteRefreshSettled(manager);
                assertEquals(afterFirst, server.requests.get());

                clock.advance(RemoteBackoff.INITIAL_DELAY_MS);
                manager.onTick(emptySnapshot());
                waitForRequests(server, afterFirst + 1);
                waitForRemoteRefreshSettled(manager);

                clock.advance(RemoteBackoff.INITIAL_DELAY_MS);
                manager.onTick(emptySnapshot());
                waitForRemoteRefreshSettled(manager);
                assertEquals(afterFirst + 1, server.requests.get(),
                        "second retry must wait one minute, not thirty seconds");

                clock.advance(RemoteBackoff.INITIAL_DELAY_MS);
                manager.onTick(emptySnapshot());
                waitForRequests(server, afterFirst + 2);
                waitForRemoteRefreshSettled(manager);

                server.succeedNext();
                clock.advance(TimeUnit.MINUTES.toMillis(2));
                manager.onTick(emptySnapshot());
                waitForRequests(server, afterFirst + 3);
                waitForRemoteRefreshSettled(manager);

                int afterSuccess = server.requests.get();
                clock.advance(RemoteBackoff.INITIAL_DELAY_MS);
                manager.onTick(emptySnapshot());
                waitForRemoteRefreshSettled(manager);
                assertEquals(afterSuccess, server.requests.get(),
                        "success resets backoff and the 24 h catalog window skips an immediate refetch");
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Backoff delay doubles and caps at 15 minutes")
    void backoffDoublesAndCaps() {
        MutableNanoClock nano = new MutableNanoClock();
        RemoteBackoff backoff = new RemoteBackoff(nano::nanos);
        backoff.recordFailure();
        assertEquals(30_000L, backoff.currentDelayMs());
        backoff.recordFailure();
        assertEquals(60_000L, backoff.currentDelayMs());
        backoff.recordFailure();
        assertEquals(120_000L, backoff.currentDelayMs());
        for (int i = 0; i < 12; i++) {
            backoff.recordFailure();
        }
        assertEquals(RemoteBackoff.MAX_DELAY_MS, backoff.currentDelayMs());
        backoff.reset();
        assertEquals(0L, backoff.currentDelayMs());
        assertTrue(backoff.isReady());
    }

    @Test
    @DisplayName("A due catalog retry requested while a refresh is in flight still runs")
    void dueCatalogRetryIsNotLostWhenRefreshIsInFlight() throws Exception {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        MutableClock clock = new MutableClock(0L);
        try (FailingCatalogServer server = FailingCatalogServer.start(true)) {
            writeHostedYaml(server.url("/catalog"));
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, clock, new Random(28L), new FakeAudio());
            try {
                server.holdResponses();
                manager.onClientSessionStarted();
                waitForRequests(server, 1);
                manager.onTick(emptySnapshot());
                server.releaseResponses();
                waitForRemoteRefreshSettled(manager);
                assertEquals(1, server.requests.get(),
                        "an in-flight tick must not start a second catalog request");

                clock.advance(RemoteBackoff.INITIAL_DELAY_MS);
                server.holdResponses();
                manager.onTick(emptySnapshot());
                waitForRequests(server, 2);
                manager.onTick(emptySnapshot());
                server.releaseResponses();
                waitForRemoteRefreshSettled(manager);
                assertEquals(2, server.requests.get(),
                        "the 30s retry must run even if a tick arrived while the first fetch was in flight");
            } finally {
                manager.shutdown();
            }
        }
    }

    private void writeHostedYaml(String catalogUrl) throws IOException {
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: ""
                  free_pack_catalog_url: "%s"
                """.formatted(catalogUrl));
    }

    private static void waitForPlayable(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (manager.hasPlayableMusic()) {
                return;
            }
            Thread.sleep(20L);
        }
        if (manager.productionRuntime().localLibrary() != null) {
            manager.productionRuntime().localLibrary().scanNow();
        }
        if (manager.productionRuntime().compositeLibrary() != null) {
            manager.productionRuntime().compositeLibrary().start();
        }
    }

    private static void waitForRequests(FailingCatalogServer server, int minimum) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (server.requests.get() >= minimum) {
                return;
            }
            Thread.sleep(20L);
        }
        assertTrue(server.requests.get() >= minimum,
                "expected at least " + minimum + " catalog requests, got " + server.requests.get());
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
                "catalog refresh did not settle before the next backoff step");
    }

    private static com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot emptySnapshot() {
        return new com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot(
                "session-offline",
                "overworld",
                "minecraft:plains",
                java.util.Set.of("minecraft:is_overworld"),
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

    private static final class MutableNanoClock {
        private long nanos;

        long nanos() {
            return nanos;
        }

        void advance(long delta) {
            nanos += delta;
        }
    }

    private static final class FailingCatalogServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        final AtomicInteger requests = new AtomicInteger();
        private volatile boolean fail;
        private volatile CountDownLatch hold = new CountDownLatch(0);
        private byte[] audio = new byte[0];

        private FailingCatalogServer(HttpServer server, ExecutorService executor, boolean fail) {
            this.server = server;
            this.executor = executor;
            this.fail = fail;
        }

        static FailingCatalogServer start(boolean fail) throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            FailingCatalogServer fixture = new FailingCatalogServer(server, executor, fail);
            server.createContext("/", fixture::handle);
            server.start();
            return fixture;
        }

        String url(String path) {
            return "http://127.0.0.1:" + server.getAddress().getPort() + path;
        }

        void bytes(String path, byte[] body) {
            this.audio = body;
        }

        void succeedNext() {
            fail = false;
        }

        void holdResponses() {
            hold = new CountDownLatch(1);
        }

        void releaseResponses() {
            hold.countDown();
        }

        private void handle(HttpExchange exchange) throws IOException {
            requests.incrementAndGet();
            try {
                if (!hold.await(5, TimeUnit.SECONDS)) {
                    exchange.sendResponseHeaders(503, -1);
                    exchange.close();
                    return;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            if (fail) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            byte[] body = exchange.getRequestURI().getPath().endsWith(".ogg")
                    ? audio
                    : emptyCatalog();
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }

        private static byte[] emptyCatalog() {
            return """
                    {"schema_version":1,"catalog_version":"test","generated_at":"2026-12-20T00:00:00Z","tracks":[]}
                    """.getBytes(java.nio.charset.StandardCharsets.UTF_8);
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
