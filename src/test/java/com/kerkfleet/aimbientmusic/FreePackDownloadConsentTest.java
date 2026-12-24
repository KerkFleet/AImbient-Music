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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.notice.FreePackConsentNotice;
import com.kerkfleet.aimbientmusic.client.notice.NoticeSink;
import com.kerkfleet.aimbientmusic.configuration.ConnectionConfig;
import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.configuration.FreePackDownloadConsent;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.library.SyntheticOgg;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * First-run Free Music Pack download consent. Fake config and clock keep
 * Hosted catalog HTTP off until the player accepts.
 */
class FreePackDownloadConsentTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-23T00:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("First Hosted launch does not download until consent is accepted")
    void firstHostedLaunchDoesNotDownloadUntilConsent() throws Exception {
        try (CountingCatalog catalog = CountingCatalog.start()) {
            writeHostedYaml(catalog.url("/catalog"), null);
            MusicSystemManager manager = startManager();
            RecordingSink sink = new RecordingSink();
            FreePackConsentNotice notice = new FreePackConsentNotice();
            try {
                manager.onClientSessionStarted();
                notice.observe(manager.needsFreePackDownloadConsent(), sink);
                Thread.sleep(250L);
                manager.onTick(emptySnapshot());
                Thread.sleep(150L);

                assertTrue(manager.needsFreePackDownloadConsent());
                assertEquals(0, catalog.requests.get(),
                        "first Hosted launch must not download before consent");
                assertEquals(List.of(FreePackConsentNotice.NOTICE_KEY), sink.keys);
                notice.observe(manager.needsFreePackDownloadConsent(), sink);
                assertEquals(1, sink.keys.size(), "later ticks must not post another consent notice");
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Accepted consent is persisted and then allows the catalog download")
    void acceptedConsentIsPersistedAndStartsDownload() throws Exception {
        try (CountingCatalog catalog = CountingCatalog.start()) {
            writeHostedYaml(catalog.url("/catalog"), "unset");
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                Thread.sleep(150L);
                assertEquals(0, catalog.requests.get());

                manager.acceptFreePackDownload();
                waitForRequests(catalog, 1);

                String yaml = Files.readString(tempDir.resolve("aimbient-music.yml"));
                assertTrue(yaml.contains("free_pack_download_consent: accepted"), yaml);
                assertFalse(manager.needsFreePackDownloadConsent());
                assertEquals(ConnectionMode.HOSTED, manager.productionRuntime().mode());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Declined consent falls back to LOCAL_ONLY and starts no download")
    void declinedConsentFallsBackToLocalOnly() throws Exception {
        try (CountingCatalog catalog = CountingCatalog.start()) {
            writeHostedYaml(catalog.url("/catalog"), "unset");
            Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
            Files.createDirectories(tracks);
            SyntheticOgg.write(tracks.resolve("local.ogg"), 105_000L);
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                manager.declineFreePackDownload();
                Thread.sleep(250L);
                manager.onTick(emptySnapshot());
                Thread.sleep(150L);

                String yaml = Files.readString(tempDir.resolve("aimbient-music.yml"));
                assertTrue(yaml.contains("free_pack_download_consent: declined"), yaml);
                assertTrue(yaml.contains("mode: local_only"), yaml);
                assertEquals(ConnectionMode.LOCAL_ONLY, manager.productionRuntime().mode());
                assertTrue(manager.generation() instanceof NoGeneration);
                assertEquals(0, catalog.requests.get(),
                        "declined consent must not start a pack download");
                assertFalse(manager.needsFreePackDownloadConsent());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Later launches honor persisted accepted consent and download")
    void laterLaunchHonorsAcceptedConsent() throws Exception {
        try (CountingCatalog catalog = CountingCatalog.start()) {
            writeHostedYaml(catalog.url("/catalog"), "accepted");
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                waitForRequests(catalog, 1);
                assertFalse(manager.needsFreePackDownloadConsent());
                assertEquals(ConnectionMode.HOSTED, manager.productionRuntime().mode());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Later launches honor persisted declined consent and stay LOCAL_ONLY")
    void laterLaunchHonorsDeclinedConsent() throws Exception {
        try (CountingCatalog catalog = CountingCatalog.start()) {
            Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                    connection:
                      mode: local_only
                      server_url: ""
                      free_pack_catalog_url: "%s"
                      free_pack_download_consent: declined
                    """.formatted(catalog.url("/catalog")));
            MusicSystemManager manager = startManager();
            try {
                manager.onClientSessionStarted();
                Thread.sleep(250L);
                manager.onTick(emptySnapshot());
                Thread.sleep(150L);

                assertEquals(ConnectionMode.LOCAL_ONLY, manager.productionRuntime().mode());
                assertEquals(0, catalog.requests.get());
                assertFalse(manager.needsFreePackDownloadConsent());
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Unknown consent stays unset and still blocks Hosted downloads")
    void unknownConsentStaysUnset() throws Exception {
        Path defaults = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Files.copy(Path.of("src/main/resources/music-config-defaults.yml"), defaults);
        Files.writeString(configFile, """
                connection:
                  mode: hosted
                  free_pack_download_consent: maybe
                """);
        YamlConfigurationManager config = new YamlConfigurationManager(
                configFile, defaults, org.mockito.Mockito.mock(IMusicEventBus.class));
        try {
            ConnectionConfig loaded = ConnectionConfig.load(config);
            assertEquals(FreePackDownloadConsent.UNSET, loaded.freePackDownloadConsent());
            assertTrue(loaded.needsFreePackDownloadConsent());
            assertEquals("unset",
                    MusicConfigDefaults.Connection.FREE_PACK_DOWNLOAD_CONSENT.getDefaultValue());
        } finally {
            config.shutdown();
        }
    }

    @Test
    @DisplayName("Consent UI stays on the client and PacingPolicy stays unchanged")
    void consentUiStaysOnClientAndPacingPolicyUnchanged() throws Exception {
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        String screen = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gui/FreePackConsentScreen.java"));
        String runtime = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/ProductionMusicRuntime.java"));
        String lang = Files.readString(Path.of(
                "src/main/resources/assets/aimbientmusic/lang/en_us.json"));
        String pacing = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/core/trigger/PacingPolicy.java"));

        assertTrue(events.contains("FreePackConsentNotice"));
        assertTrue(events.contains("FreePackConsentScreen"));
        assertTrue(screen.contains("@OnlyIn(Dist.CLIENT)"));
        assertTrue(screen.contains("acceptFreePackDownload"));
        assertTrue(screen.contains("declineFreePackDownload"));
        assertFalse(runtime.contains("net.minecraft.client"));
        assertTrue(lang.contains("\"aimbientmusic.notice.freePackConsent\""));
        assertTrue(lang.contains("\"aimbientmusic.consent.accept\""));
        assertTrue(lang.contains("\"aimbientmusic.consent.decline\""));
        assertFalse(pacing.contains("FreePackDownloadConsent"));
        assertFalse(pacing.contains("free_pack_download_consent"));
    }

    private MusicSystemManager startManager() {
        return MusicSystemManager.startProduction(tempDir, CLOCK, new Random(31L), new FakeAudio());
    }

    private void writeHostedYaml(String catalogUrl, String consent) throws IOException {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        String consentLine = consent == null
                ? ""
                : "  free_pack_download_consent: " + consent + "\n";
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: hosted
                  server_url: ""
                  free_pack_catalog_url: "%s"
                %s""".formatted(catalogUrl, consentLine));
    }

    private static void waitForRequests(CountingCatalog catalog, int minimum) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (catalog.requests.get() >= minimum) {
                return;
            }
            Thread.sleep(20L);
        }
        assertTrue(catalog.requests.get() >= minimum,
                "expected at least " + minimum + " catalog requests, got " + catalog.requests.get());
    }

    private static com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot emptySnapshot() {
        return new com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot(
                "session-consent",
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

    private static final class RecordingSink implements NoticeSink {
        private final java.util.ArrayList<String> keys = new java.util.ArrayList<>();

        @Override
        public void post(String langKey) {
            keys.add(langKey);
        }
    }

    private static final class CountingCatalog implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        private final AtomicInteger requests = new AtomicInteger();

        private CountingCatalog(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static CountingCatalog start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            CountingCatalog fixture = new CountingCatalog(server, executor);
            server.createContext("/", fixture::serve);
            server.start();
            return fixture;
        }

        String url(String path) {
            return "http://127.0.0.1:" + server.getAddress().getPort() + path;
        }

        private void serve(HttpExchange exchange) throws IOException {
            requests.incrementAndGet();
            byte[] body = """
                    {"schema_version":1,"catalog_version":"consent","generated_at":"2026-12-23T00:00:00Z","tracks":[]}
                    """.getBytes(StandardCharsets.UTF_8);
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
