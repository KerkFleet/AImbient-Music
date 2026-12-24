package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.client.gui.StatusScreenLayout;
import com.kerkfleet.aimbientmusic.client.gui.StatusSnapshot;
import com.kerkfleet.aimbientmusic.client.notice.HostedLimitNotice;
import com.kerkfleet.aimbientmusic.client.notice.NoticeSink;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * One client chat notice per Hosted rate-limit or spend-cap trip.
 * Uses fake HTTP responses and a fake clock. No Minecraft chat and no
 * generation credits.
 */
class HostedLimitNoticeTest {

    private static final long JANUARY_31_2026_UTC = Instant.parse("2026-01-31T12:00:00Z").toEpochMilli();
    private static final long TWO_HOURS_MS = TimeUnit.HOURS.toMillis(2);

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("429 rate_limited posts exactly one notice; later ticks and retries add none")
    void rateLimitedTripPostsOneNotice() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 429, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.rate-limited.valid.json"), "5");
            Harness harness = open(server);
            HostedLimitNotice notice = new HostedLimitNotice();
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429");
                HostedTestSupport.await(harness.port, "req-429");
                assertTrue(harness.port.rateLimited());
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(List.of(HostedLimitNotice.RATE_LIMITED_KEY), sink.keys);

                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429-again");
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                harness.clock.advanceMillis(1_000L);
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(1, sink.keys.size(), "later ticks and retries must not post another rate-limit notice");
                assertEquals(1, server.generateRequests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("After Retry-After clears, a new 429 trip posts one more notice")
    void rateLimitedClearAndRetripPostsAgain() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, HostedTestSupport.libraryPassStatus(server.url("/pass.json")));
            server.json("/v1/generate", 429, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.rate-limited.valid.json"), "5");
            Harness harness = open(server);
            HostedLimitNotice notice = new HostedLimitNotice();
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429");
                HostedTestSupport.await(harness.port, "req-429");
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(List.of(HostedLimitNotice.RATE_LIMITED_KEY), sink.keys);

                harness.clock.advanceMillis(5_000L);
                assertFalse(harness.port.rateLimited());
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(1, sink.keys.size());

                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429-retrip");
                HostedTestSupport.await(harness.port, "req-429-retrip");
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(
                        List.of(HostedLimitNotice.RATE_LIMITED_KEY, HostedLimitNotice.RATE_LIMITED_KEY),
                        sink.keys);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("402 spend_cap_reached posts exactly one notice; later ticks and retries add none")
    void spendCapTripPostsOneNotice() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicBoolean capped = new AtomicBoolean(false);
            serveSpendCapStatus(server, capped);
            server.json("/v1/generate", 402, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.spend-cap.valid.json"));
            Harness harness = open(server);
            HostedLimitNotice notice = new HostedLimitNotice();
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                capped.set(true);
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cap");
                HostedTestSupport.await(harness.port, "req-cap");
                harness.port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertTrue(harness.port.spendCapReached());
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(List.of(HostedLimitNotice.SPEND_CAP_KEY), sink.keys);

                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cap-again");
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                harness.clock.advanceMillis(1_000L);
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(1, sink.keys.size(), "later ticks and retries must not post another spend-cap notice");
                assertEquals(1, server.generateRequests.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("After month rollover clears the spend cap, a new trip posts one more notice")
    void spendCapMonthRolloverAndRetripPostsAgain() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicBoolean capped = new AtomicBoolean(false);
            serveSpendCapStatus(server, capped);
            server.json("/v1/generate", 402, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.spend-cap.valid.json"));
            Harness harness = open(server, JANUARY_31_2026_UTC);
            HostedLimitNotice notice = new HostedLimitNotice();
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                capped.set(true);
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cap");
                HostedTestSupport.await(harness.port, "req-cap");
                harness.port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(List.of(HostedLimitNotice.SPEND_CAP_KEY), sink.keys);

                harness.clock.advanceMillis(TWO_HOURS_MS);
                capped.set(false);
                harness.port.accounts().refreshIfStale().orTimeout(5, TimeUnit.SECONDS).join();
                assertFalse(harness.port.spendCapReached());
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(1, sink.keys.size());

                capped.set(true);
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cap-retrip");
                HostedTestSupport.await(harness.port, "req-cap-retrip");
                harness.port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertEquals(
                        List.of(HostedLimitNotice.SPEND_CAP_KEY, HostedLimitNotice.SPEND_CAP_KEY),
                        sink.keys);
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Leave and rejoin after 429 or 402 does not reprint a stale notice; a fresh trip posts once")
    void leaveAndRejoinDoesNotReprintStaleLimitNotice() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicBoolean capped = new AtomicBoolean(false);
            serveSpendCapStatus(server, capped);
            server.json("/v1/generate", 429, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.rate-limited.valid.json"), "300");
            server.json("/pass.json", 200, HostedTestSupport.fixture(
                    "contracts/v1/examples/catalog.library-pass.valid.json")
                    .replace("https://api.aimbientmusic.com/v1/audio/pass-0001",
                            server.url("/pass-0001.ogg")));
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
                    """.formatted(HostedTestSupport.TOKEN));
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, Clock.systemUTC(), new Random(25L), new SilentAudio());
            HostedLimitNotice notice = new HostedLimitNotice();
            RecordingSink sink = new RecordingSink();
            try {
                manager.onClientSessionStarted();
                waitForGenerationAvailable(manager);
                manager.generation().requestAsync(HostedTestSupport.canonicalRequest(), "req-429");
                waitForRateLimited(manager, true);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(List.of(HostedLimitNotice.RATE_LIMITED_KEY), sink.keys);

                manager.onClientSessionEnded();
                notice.reset();
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(1, sink.keys.size(), "rejoin must not reprint a stale rate-limit notice");
                assertFalse(manager.hostedRateLimited());

                manager.onClientSessionStarted();
                waitForGenerationAvailable(manager);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(1, sink.keys.size());
                manager.generation().requestAsync(HostedTestSupport.canonicalRequest(), "req-429-fresh");
                waitForRateLimited(manager, true);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(
                        List.of(HostedLimitNotice.RATE_LIMITED_KEY, HostedLimitNotice.RATE_LIMITED_KEY),
                        sink.keys);

                manager.onClientSessionEnded();
                notice.reset();
                server.json("/v1/generate", 402, HostedTestSupport.fixture(
                        "contracts/v1/examples/error.spend-cap.valid.json"));
                manager.onClientSessionStarted();
                waitForGenerationAvailable(manager);
                capped.set(true);
                manager.generation().requestAsync(HostedTestSupport.canonicalRequest(), "req-cap");
                waitForSpendCap(manager, true);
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

                capped.set(false);
                manager.onClientSessionStarted();
                waitForGenerationAvailable(manager);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(3, sink.keys.size());
                capped.set(true);
                manager.generation().requestAsync(HostedTestSupport.canonicalRequest(), "req-cap-fresh");
                waitForSpendCap(manager, true);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                notice.observe(manager.hostedRateLimited(), manager.hostedSpendCapReached(), sink);
                assertEquals(
                        List.of(
                                HostedLimitNotice.RATE_LIMITED_KEY,
                                HostedLimitNotice.RATE_LIMITED_KEY,
                                HostedLimitNotice.SPEND_CAP_KEY,
                                HostedLimitNotice.SPEND_CAP_KEY),
                        sink.keys);
            } finally {
                manager.shutdown();
            }
        }
    }

    @Test
    @DisplayName("402 insufficient_credits does not post a Hosted limit notice")
    void insufficientCreditsDoesNotPostLimitNotice() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.on("/v1/account/status", exchange -> {
                String body = server.generateRequests.get() > 0
                        ? """
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": true,
                                  "credits_remaining": 0,
                                  "catalog_url": "%s"
                                }
                                """.formatted(server.url("/pass.json"))
                        : HostedTestSupport.libraryPassStatus(server.url("/pass.json"));
                HostedHttpFixture.write(exchange, 200, "application/json", HostedHttpFixture.utf8(body), null);
            });
            server.json("/v1/generate", 402, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.insufficient-credits.valid.json"));
            Harness harness = open(server);
            HostedLimitNotice notice = new HostedLimitNotice();
            RecordingSink sink = new RecordingSink();
            try {
                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-402");
                HostedTestSupport.await(harness.port, "req-402");
                harness.port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertFalse(harness.port.spendCapReached());
                notice.observe(harness.port.rateLimited(), harness.port.spendCapReached(), sink);
                assertTrue(sink.keys.isEmpty());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Status screen shows the Hosted limited state for rate limit and spend cap")
    void statusScreenShowsLimitedState() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DISABLE_VANILLA_MUSIC)).thenReturn(true);
        when(config.getConfig(MusicConfigDefaults.Debug.ENABLE_LOGGING)).thenReturn(false);

        StatusSnapshot rateLimited = StatusSnapshot.read(
                config, true, false, false, "Mode: Hosted (Library Pass)", true,
                false, false, true, false);
        assertTrue(rateLimited.messageKeys().contains("aimbientmusic.status.hostedRateLimited"));
        assertFalse(rateLimited.messageKeys().contains("aimbientmusic.status.hostedSpendCap"));
        assertEquals(5, rateLimited.messageKeys().size());
        assertTrue(rateLimited.messageKeys().size() <= StatusScreenLayout.MAX_STATUS_MESSAGES);
        assertTrue(StatusScreenLayout.doneBottom(rateLimited.messageKeys().size())
                <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);

        StatusSnapshot spendCap = StatusSnapshot.read(
                config, true, false, false, "Mode: Hosted (Library Pass)", true,
                false, false, false, true);
        assertTrue(spendCap.messageKeys().contains("aimbientmusic.status.hostedSpendCap"));
        assertFalse(spendCap.messageKeys().contains("aimbientmusic.status.hostedRateLimited"));
        assertEquals(5, spendCap.messageKeys().size());
        assertTrue(StatusScreenLayout.doneBottom(spendCap.messageKeys().size())
                <= StatusScreenLayout.COMPACT_VIEWPORT_HEIGHT);
    }

    @Test
    @DisplayName("Saved tracks stay playable after a Hosted rate-limit or spend-cap trip")
    void savedTracksStayPlayableAfterLimit() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            AtomicBoolean capped = new AtomicBoolean(false);
            serveSpendCapStatus(server, capped);
            server.json("/v1/generate", 429, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.rate-limited.valid.json"), "5");
            Path tracks = tempDir.resolve("tracks");
            Files.createDirectories(tracks);
            Files.write(tracks.resolve("saved.ogg"), HostedTestSupport.oggBytes());
            Harness harness = open(server, tracks, 1_700_000_000_000L);
            try {
                harness.library.scanNow();
                assertFalse(harness.library.indexedTracks().isEmpty());
                assertTrue(harness.library.select(HostedTestSupport.canonicalRequest()).isPresent());

                harness.port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-429");
                HostedTestSupport.await(harness.port, "req-429");
                assertTrue(harness.port.rateLimited());
                assertEquals(GenerationAvailability.AVAILABLE, harness.port.availability());
                assertTrue(Files.isRegularFile(tracks.resolve("saved.ogg")));
                assertFalse(harness.library.indexedTracks().isEmpty());
                assertTrue(harness.library.select(HostedTestSupport.canonicalRequest()).isPresent());

                harness.clock.advanceMillis(5_000L);
                capped.set(true);
                server.json("/v1/generate", 402, HostedTestSupport.fixture(
                        "contracts/v1/examples/error.spend-cap.valid.json"));
                harness.port.requestAsync(HostedTestSupport.canonicalRequest(), "req-cap");
                HostedTestSupport.await(harness.port, "req-cap");
                harness.port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertTrue(harness.port.spendCapReached());
                assertTrue(Files.isRegularFile(tracks.resolve("saved.ogg")));
                assertFalse(harness.library.indexedTracks().isEmpty());
                assertTrue(harness.library.select(HostedTestSupport.canonicalRequest()).isPresent());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Chat posting stays on the client notice helper, not the hosted port")
    void chatStaysOffTheHostedPort() throws Exception {
        String port = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/remote/hosted/HostedGenerationPort.java"));
        String chat = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/notice/ClientChatNoticeSink.java"));
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        String lang = Files.readString(Path.of(
                "src/main/resources/assets/aimbientmusic/lang/en_us.json"));
        String pacing = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/core/trigger/PacingPolicy.java"));

        assertFalse(port.contains("displayClientMessage"));
        assertFalse(port.contains("net.minecraft.client"));
        assertTrue(chat.contains("@OnlyIn(Dist.CLIENT)"));
        assertTrue(chat.contains("displayClientMessage"));
        assertTrue(events.contains("HostedLimitNotice"));
        assertTrue(events.contains("ClientChatNoticeSink"));
        assertTrue(lang.contains("\"aimbientmusic.notice.hostedRateLimited\""));
        assertTrue(lang.contains("\"aimbientmusic.notice.hostedSpendCap\""));
        assertTrue(lang.contains("\"aimbientmusic.status.hostedRateLimited\""));
        assertTrue(lang.contains("\"aimbientmusic.status.hostedSpendCap\""));
        assertFalse(pacing.contains("HostedLimitNotice"));
        assertFalse(pacing.contains("hostedRateLimited"));
    }

    private static void waitForGenerationAvailable(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (manager.generation() != null
                    && manager.generation().availability() == GenerationAvailability.AVAILABLE) {
                return;
            }
            Thread.sleep(20L);
        }
        assertEquals(GenerationAvailability.AVAILABLE, manager.generation().availability());
    }

    private static void waitForRateLimited(MusicSystemManager manager, boolean expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (manager.hostedRateLimited() == expected) {
                return;
            }
            Thread.sleep(20L);
        }
        assertEquals(expected, manager.hostedRateLimited());
    }

    private static void waitForSpendCap(MusicSystemManager manager, boolean expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (manager.hostedSpendCapReached() == expected) {
                return;
            }
            Thread.sleep(20L);
        }
        assertEquals(expected, manager.hostedSpendCapReached());
    }

    private static void serveSpendCapStatus(HostedHttpFixture server, AtomicBoolean capped) {
        server.on("/v1/account/status", exchange -> {
            String body = capped.get()
                    ? """
                            {
                              "schema_version": 1,
                              "tier": "LIBRARY_PASS",
                              "generation_allowed": false,
                              "credits_remaining": 4,
                              "catalog_url": "%s"
                            }
                            """.formatted(server.url("/pass.json"))
                    : HostedTestSupport.libraryPassStatus(server.url("/pass.json"));
            HostedHttpFixture.write(exchange, 200, "application/json", HostedHttpFixture.utf8(body), null);
        });
    }

    private Harness open(HostedHttpFixture server) throws Exception {
        return open(server, tempDir.resolve("tracks"), 1_700_000_000_000L);
    }

    private Harness open(HostedHttpFixture server, long startEpochMillis) throws Exception {
        return open(server, tempDir.resolve("tracks"), startEpochMillis);
    }

    private Harness open(HostedHttpFixture server, Path tracks, long startEpochMillis) throws Exception {
        LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FakeHostedClock clock = new FakeHostedClock(startEpochMillis);
        HostedGenerationPort port = new HostedGenerationPort(
                transport,
                URI.create(server.baseUrl()),
                HostedTestSupport.TOKEN,
                tracks,
                library,
                clock,
                clock);
        return new Harness(port, library, transport, clock);
    }

    private record Harness(
            HostedGenerationPort port,
            LocalTrackLibrary library,
            RemoteHttpTransport transport,
            FakeHostedClock clock) {
        void close() {
            port.close();
            library.close();
            transport.close();
        }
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
}
