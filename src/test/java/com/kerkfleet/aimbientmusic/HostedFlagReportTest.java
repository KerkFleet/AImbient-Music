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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.input.FlagSkipHotkey;
import com.kerkfleet.aimbientmusic.configuration.ConnectionMode;
import com.kerkfleet.aimbientmusic.configuration.CredentialsFile;
import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.library.CacheTestSupport;
import com.kerkfleet.aimbientmusic.library.FreePackTrackCache;
import com.kerkfleet.aimbientmusic.library.SyntheticOgg;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedFlagReporter;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedGeneratedIndex;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedGenerationPort;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Fake-HTTP coverage for signed-in hosted flag reports after a local flag.
 */
class HostedFlagReportTest {

    static final String TOKEN = "hosted-flag-report-token-secret";
    static final String HOSTED_ID = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee";
    static final String CATALOG_ID = "11111111-2222-4333-8444-555555555555";
    static final String CACHE_ID = "22222222-3333-4444-8555-666666666666";
    static final String ZIP_ID = "33333333-4444-4555-8666-777777777777";
    static final String PASS_ID = "44444444-5555-4666-8777-888888888888";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Hosted generate UUID in tracks sends one empty-body bearer flag POST")
    void hostedGeneratedUuidSendsOneBearerPost() throws Exception {
        try (FlagServer server = FlagServer.start()) {
            writeHosted(server, TOKEN, "hosted");
            Harness harness = startPlayingHostedGenerated(server);
            try {
                assertEquals(HOSTED_ID, harness.audio.currentTrackId);
                assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
                }));
                harness.manager.awaitFlagWrites();
                harness.manager.awaitFlagReports();
                waitForFlagPosts(server, 1);
                assertEquals(1, server.flagPosts.get());
                FlagCall call = server.lastFlag.get();
                assertEquals("POST", call.method);
                assertEquals("/v1/tracks/" + HOSTED_ID + "/flag", call.path);
                assertEquals("Bearer " + TOKEN, call.authorization);
                assertEquals(0, call.body.length);
                assertTrue(Files.readString(harness.flagFile).contains(HOSTED_ID));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Catalog, cache, zip copy, and session-cache UUID flags stay local")
    void catalogCacheZipAndSessionFlagsStayLocal() throws Exception {
        try (FlagServer server = FlagServer.start()) {
            flagCatalogUuid(server);
            flagFreePackCacheUuid(server);
            flagOfflineZipCopy(server);
            flagLibraryPassSessionTrack(server);
        }
    }

    @Test
    @DisplayName("BYOK, Local Only, unsigned Hosted, and filename ids send no flag POST")
    void otherModesAndFilenameIdsStayLocal() throws Exception {
        try (FlagServer server = FlagServer.start()) {
            flagInMode(server, "byok_stability", TOKEN, HOSTED_ID, true);
            flagInMode(server, "local_only", TOKEN, HOSTED_ID, true);
            flagInMode(server, "hosted", "", HOSTED_ID, true);
            flagInMode(server, "hosted", TOKEN, "forest-day", false);
        }
    }

    @Test
    @DisplayName("401, 404, 429, 500, and timeout do not retry and keep the local flag")
    void failuresDoNotRetryAndKeepLocalFlag() throws Exception {
        assertFailureKeepsFlag(401);
        assertFailureKeepsFlag(404);
        assertFailureKeepsFlag(429);
        assertFailureKeepsFlag(500);
        try (FlagServer server = FlagServer.start()) {
            server.hangFlags();
            writeHosted(server, TOKEN, "hosted");
            placeHostedTrack(HOSTED_ID);
            HostedGeneratedIndex index = new HostedGeneratedIndex(
                    tempDir, tempDir.resolve("aimbient-music").resolve("tracks"));
            index.load();
            RemoteHttpTransport transport = new RemoteHttpTransport();
            HostedFlagReporter reporter = new HostedFlagReporter(
                    transport,
                    index,
                    () -> ConnectionMode.HOSTED,
                    () -> TOKEN,
                    () -> URI.create(server.baseUrl()),
                    new SavedTrackProbe(HOSTED_ID, null),
                    Duration.ofMillis(250));
            try (LogCapture logs = LogCapture.attach(HostedFlagReporter.class)) {
                reporter.reportAfterLocalFlag(HOSTED_ID);
                waitUntilIdle(reporter);
                reporter.reportAfterLocalFlag(HOSTED_ID);
                Thread.sleep(300L);
                assertEquals(1, server.flagPosts.get());
                assertFalse(logs.joined().contains(TOKEN), logs.joined());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("At most one report per track per session")
    void oneReportPerTrackPerSession() throws Exception {
        try (FlagServer server = FlagServer.start()) {
            writeHosted(server, TOKEN, "hosted");
            Harness harness = startPlayingHostedGenerated(server);
            try {
                harness.manager.productionRuntime().reportHostedFlag(HOSTED_ID);
                harness.manager.awaitFlagReports();
                waitForFlagPosts(server, 1);
                harness.manager.productionRuntime().reportHostedFlag(HOSTED_ID);
                harness.manager.awaitFlagReports();
                Thread.sleep(150L);
                assertEquals(1, server.flagPosts.get());
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Flag report HTTP runs off the caller thread and logs never include the token")
    void reportRunsOffCallerThreadAndRedactsToken() throws Exception {
        try (FlagServer server = FlagServer.start()) {
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            server.holdFlags(entered, release);
            writeHosted(server, TOKEN, "hosted");
            Harness harness = startPlayingHostedGenerated(server);
            try (LogCapture reporterLogs = LogCapture.attach(HostedFlagReporter.class);
                    LogCapture transportLogs = LogCapture.attach(RemoteHttpTransport.class)) {
                String caller = Thread.currentThread().getName();
                assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
                }));
                harness.manager.awaitFlagWrites();
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                assertEquals(1_500L, harness.audio.fades.get(0).fadeMillis());
                assertTrue(Files.readString(harness.flagFile).contains(HOSTED_ID));
                assertFalse(caller.equals(server.flagThread.get()));
                release.countDown();
                harness.manager.awaitFlagReports();
                waitForFlagPosts(server, 1);
                assertFalse(reporterLogs.joined().contains(TOKEN), reporterLogs.joined());
                assertFalse(transportLogs.joined().contains(TOKEN), transportLogs.joined());
            } finally {
                release.countDown();
                harness.close();
            }
        }
        assertReportRunsOnRemoteExecutor();
    }

    private void assertReportRunsOnRemoteExecutor() throws Exception {
        try (FlagServer server = FlagServer.start()) {
            placeHostedTrack(HOSTED_ID);
            HostedGeneratedIndex index = new HostedGeneratedIndex(
                    tempDir, tempDir.resolve("aimbient-music").resolve("tracks"));
            index.load();
            RemoteHttpTransport transport = new RemoteHttpTransport();
            AtomicReference<String> probeThread = new AtomicReference<>("");
            HostedFlagReporter reporter = new HostedFlagReporter(
                    transport,
                    index,
                    () -> ConnectionMode.HOSTED,
                    () -> TOKEN,
                    () -> URI.create(server.baseUrl()),
                    new SavedTrackProbe(HOSTED_ID, probeThread));
            try {
                String caller = Thread.currentThread().getName();
                reporter.reportAfterLocalFlag(HOSTED_ID);
                waitUntilIdle(reporter);
                waitForFlagPosts(server, 1);
                assertFalse(caller.equals(probeThread.get()), probeThread.get());
                assertTrue(probeThread.get().startsWith("aimbient-remote-"), probeThread.get());
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("UUID shape alone is not hosted-generated origin")
    void uuidShapeAloneIsNotOrigin() throws Exception {
        try (FlagServer server = FlagServer.start()) {
            writeHosted(server, TOKEN, "hosted");
            placePlainUuidTrack(HOSTED_ID);
            Harness harness = startPlaying(server);
            try {
                assertEquals(HOSTED_ID, harness.audio.currentTrackId);
                assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
                }));
                harness.manager.awaitFlagWrites();
                harness.manager.awaitFlagReports();
                Thread.sleep(200L);
                assertEquals(0, server.flagPosts.get());
                assertTrue(Files.readString(harness.flagFile).contains(HOSTED_ID));
            } finally {
                harness.close();
            }
        }
    }

    private void flagCatalogUuid(FlagServer server) throws Exception {
        resetTemp();
        writeHosted(server, TOKEN, "hosted");
        server.catalogTrack(CATALOG_ID, "free_pack");
        Harness harness = startPlayingDownloaded(server, CATALOG_ID);
        try {
            assertEquals(CATALOG_ID, harness.audio.currentTrackId);
            assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
            }));
            harness.manager.awaitFlagWrites();
            harness.manager.awaitFlagReports();
            Thread.sleep(200L);
            assertEquals(0, server.flagPosts.get());
            assertTrue(Files.readString(harness.flagFile).contains(CATALOG_ID));
        } finally {
            harness.close();
        }
    }

    private void flagFreePackCacheUuid(FlagServer server) throws Exception {
        resetTemp();
        byte[] audio = SyntheticOgg.bytes(105_000L, 40);
        String sha = CacheTestSupport.sha256Hex(audio);
        server.bytes("/cache.ogg", audio);
        CatalogTrackV1 template = CacheTestSupport.parseFixture(
                "contracts/v1/examples/catalog.free-pack.valid.json").tracks().get(0);
        CatalogTrackV1 entry = new CatalogTrackV1(
                CACHE_ID,
                template.tier(),
                server.url("/cache.ogg"),
                sha,
                template.durationSec(),
                template.lengthBucket(),
                template.loopable(),
                template.fingerprint(),
                template.licenseSource());
        RemoteHttpTransport transport = new RemoteHttpTransport();
        FreePackTrackCache cache = new FreePackTrackCache(
                FreePackTrackCache.cacheDirectory(tempDir), 0, Clock.systemUTC());
        cache.start();
        try {
            CacheTestSupport.join(cache.download(entry, transport));
            cache.endSession();
        } finally {
            transport.close();
        }
        writeHosted(server, TOKEN, "hosted");
        Harness harness = startPlaying(server);
        try {
            assertEquals(CACHE_ID, harness.audio.currentTrackId);
            assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
            }));
            harness.manager.awaitFlagWrites();
            harness.manager.awaitFlagReports();
            Thread.sleep(200L);
            assertEquals(0, server.flagPosts.get());
            assertTrue(Files.readString(harness.flagFile).contains(CACHE_ID));
        } finally {
            harness.close();
        }
    }

    private void flagOfflineZipCopy(FlagServer server) throws Exception {
        resetTemp();
        writeHosted(server, TOKEN, "hosted");
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        Files.createDirectories(tracks);
        Files.write(tracks.resolve(ZIP_ID + ".ogg"), SyntheticOgg.bytes(105_000L, 40));
        Files.writeString(tracks.resolve(ZIP_ID + ".json"), """
                {"biomeId":"minecraft:plains","origin":"catalog"}
                """);
        Harness harness = startPlaying(server);
        try {
            assertEquals(ZIP_ID, harness.audio.currentTrackId);
            assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
            }));
            harness.manager.awaitFlagWrites();
            harness.manager.awaitFlagReports();
            Thread.sleep(200L);
            assertEquals(0, server.flagPosts.get());
            assertTrue(Files.readString(harness.flagFile).contains(ZIP_ID));
        } finally {
            harness.close();
        }
    }

    private void flagLibraryPassSessionTrack(FlagServer server) throws Exception {
        resetTemp();
        writeHosted(server, TOKEN, "hosted");
        server.catalogTrack(PASS_ID, "library_pass");
        Harness harness = startPlayingDownloaded(server, PASS_ID);
        try {
            assertEquals(PASS_ID, harness.audio.currentTrackId);
            assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
            }));
            harness.manager.awaitFlagWrites();
            harness.manager.awaitFlagReports();
            Thread.sleep(200L);
            assertEquals(0, server.flagPosts.get());
            assertTrue(Files.readString(harness.flagFile).contains(PASS_ID));
        } finally {
            harness.close();
        }
    }

    private void flagInMode(
            FlagServer server, String mode, String token, String trackId, boolean hostedOrigin)
            throws Exception {
        resetTemp();
        writeMode(server, mode, token);
        if (hostedOrigin) {
            placeHostedTrack(trackId);
        } else {
            placePlainUuidTrack(trackId);
        }
        int before = server.flagPosts.get();
        Harness harness = startPlaying(server);
        try {
            assertEquals(trackId, harness.audio.currentTrackId);
            assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
            }));
            harness.manager.awaitFlagWrites();
            harness.manager.awaitFlagReports();
            Thread.sleep(200L);
            assertEquals(before, server.flagPosts.get());
            String flagged = Files.readString(harness.flagFile);
            assertTrue(flagged.contains(trackId), flagged);
        } finally {
            harness.close();
        }
    }

    private void assertFailureKeepsFlag(int status) throws Exception {
        resetTemp();
        try (FlagServer server = FlagServer.start()) {
            server.flagStatus = status;
            writeHosted(server, TOKEN, "hosted");
            Harness harness = startPlayingHostedGenerated(server);
            try (LogCapture logs = LogCapture.attach(HostedFlagReporter.class)) {
                assertTrue(FlagSkipHotkey.handle(true, true, false, harness.manager, text -> {
                }));
                harness.manager.awaitFlagWrites();
                harness.manager.awaitFlagReports();
                waitForFlagPosts(server, 1);
                Thread.sleep(200L);
                assertEquals(1, server.flagPosts.get());
                assertTrue(Files.readString(harness.flagFile).contains(HOSTED_ID));
                assertTrue(harness.manager.flaggedTrackIndex().excludes(HOSTED_ID, ""));
                assertFalse(logs.joined().contains(TOKEN), logs.joined());
            } finally {
                harness.close();
            }
        }
    }

    private Harness startPlayingHostedGenerated(FlagServer server) throws Exception {
        byte[] ogg = SyntheticOgg.bytes(105_000L, 40);
        String sha = CacheTestSupport.sha256Hex(ogg);
        server.generateTrack(HOSTED_ID, ogg, sha);
        writeHosted(server, TOKEN, "hosted");
        Harness harness = startManager();
        harness.manager.onClientSessionStarted();
        waitForRemote(harness.manager);
        HostedGenerationPort port = harness.manager.productionRuntime().hostedGeneration();
        port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
        port.requestAsync(hostedRequest(), "flag-gen-1");
        assertTrue(port.await("flag-gen-1", 10, TimeUnit.SECONDS));
        Path generated = tempDir.resolve("aimbient-music").resolve("tracks").resolve(HOSTED_ID + ".ogg");
        assertTrue(Files.isRegularFile(generated), "hosted generate did not save " + generated);
        harness.manager.productionRuntime().localLibrary().scanNow();
        harness.playUntilPlaying();
        return harness;
    }

    private Harness startPlayingDownloaded(FlagServer server, String trackId) throws Exception {
        Harness harness = startManager();
        harness.manager.onClientSessionStarted();
        waitForPlayable(harness.manager);
        harness.playUntilPlaying();
        assertEquals(trackId, harness.audio.currentTrackId);
        return harness;
    }

    private Harness startPlaying(FlagServer server) throws Exception {
        Harness harness = startManager();
        harness.manager.onClientSessionStarted();
        waitForPlayable(harness.manager);
        harness.playUntilPlaying();
        return harness;
    }

    private Harness startManager() {
        return new Harness(tempDir);
    }

    private void writeHosted(FlagServer server, String token, String mode) throws IOException {
        writeMode(server, mode, token);
    }

    private void writeMode(FlagServer server, String mode, String token) throws IOException {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: %s
                  server_url: "%s"
                  free_pack_catalog_url: "%s"
                  free_pack_download_consent: accepted
                music_system:
                  player_settings:
                    enabled: true
                    music_frequency: balanced
                    track_length: dynamic
                    generation_frequency: 0
                """.formatted(mode, server.baseUrl(), server.url("/catalog.json")));
        Files.writeString(tempDir.resolve(CredentialsFile.FILE_NAME), """
                hosted_account_token: "%s"
                stability_api_key: "byok-test-key"
                llm_api_key: ""
                """.formatted(token));
    }

    private void placeHostedTrack(String trackId) throws IOException {
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        Files.createDirectories(tracks);
        Files.write(tracks.resolve(trackId + ".ogg"), SyntheticOgg.bytes(105_000L, 40));
        Files.writeString(tracks.resolve(trackId + ".json"), """
                {"biomeId":"minecraft:plains","origin":"hosted"}
                """);
    }

    private void placePlainUuidTrack(String trackId) throws IOException {
        Path tracks = tempDir.resolve("aimbient-music").resolve("tracks");
        Files.createDirectories(tracks);
        Files.write(tracks.resolve(trackId + ".ogg"), SyntheticOgg.bytes(105_000L, 40));
        Files.writeString(tracks.resolve(trackId + ".json"), """
                {"biomeId":"minecraft:plains"}
                """);
    }

    private void resetTemp() throws IOException {
        Path root = tempDir;
        if (!Files.isDirectory(root)) {
            return;
        }
        try (var walk = Files.walk(root)) {
            walk.sorted((left, right) -> right.compareTo(left))
                    .filter(path -> !path.equals(root))
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ex) {
                            throw new IllegalStateException("Could not reset temp dir", ex);
                        }
                    });
        }
    }

    private static com.kerkfleet.aimbientmusic.domain.models.TrackRequest hostedRequest() {
        return new com.kerkfleet.aimbientmusic.domain.models.TrackRequest(
                new com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint(
                        "minecraft:overworld",
                        "minecraft:plains",
                        java.util.Set.of("minecraft:is_overworld"),
                        false,
                        "day",
                        "clear",
                        "exploring",
                        false,
                        false,
                        null),
                com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket.MEDIUM,
                com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority.AMBIENT,
                false);
    }

    private static void waitForPlayable(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < deadline) {
            if (manager.productionRuntime() != null
                    && manager.productionRuntime().localLibrary() != null) {
                manager.productionRuntime().localLibrary().scanNow();
            }
            if (manager.hasPlayableMusic()) {
                return;
            }
            Thread.sleep(20L);
        }
        throw new AssertionError("library did not become playable");
    }

    private static void waitForRemote(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < deadline) {
            ProductionMusicRuntime runtime = manager.productionRuntime();
            if (runtime != null && runtime.hostedGeneration() != null && runtime.remoteRefreshSettled()) {
                return;
            }
            Thread.sleep(20L);
        }
        throw new AssertionError("hosted generation port did not start");
    }

    private static void waitForFlagPosts(FlagServer server, int minimum) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (server.flagPosts.get() >= minimum) {
                return;
            }
            Thread.sleep(20L);
        }
        assertEquals(minimum, server.flagPosts.get());
    }

    private static void waitUntilIdle(HostedFlagReporter reporter) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (reporter.idle()) {
                return;
            }
            Thread.sleep(20L);
        }
        throw new AssertionError("flag report did not finish");
    }

    private static ContextSnapshot plains() {
        return new ContextSnapshot(
                "session-1",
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
                List.of(),
                true,
                false);
    }

    private static final class Harness {
        final MutableClock clock = new MutableClock(0L);
        final FakeAudio audio = new FakeAudio();
        final MusicSystemManager manager;
        final Path flagFile;

        Harness(Path root) {
            this.flagFile = root.resolve("aimbient-music").resolve("flagged-tracks.yml");
            this.manager = MusicSystemManager.startProduction(
                    root, clock, new Random(17L), audio);
        }

        void playUntilPlaying() {
            ContextSnapshot snapshot = plains();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            while (System.nanoTime() < deadline) {
                manager.onTick(snapshot);
                if (manager.getDirector().waitingForEntryDelay()) {
                    long remaining = manager.getDirector().entryDelayDurationMillis();
                    while (remaining > 0L) {
                        long step = Math.min(1_000L, remaining);
                        clock.advance(step);
                        manager.onTick(snapshot);
                        remaining -= step;
                    }
                }
                if (manager.getDirector().state() == MusicDirectorState.PLAYING
                        && audio.currentTrackId != null) {
                    return;
                }
                clock.advance(1_000L);
                try {
                    Thread.sleep(20L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("interrupted while waiting for playback");
                }
            }
            throw new AssertionError("track did not start playing");
        }

        void close() {
            manager.shutdown();
        }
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

    private static final class FakeAudio implements AudioPlaybackPort {
        PlaybackListener listener;
        String currentTrackId;
        String snapshotTrackId;
        final List<FadeCall> fades = new ArrayList<>();

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            currentTrackId = track.id();
            snapshotTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            fades.add(new FadeCall(fadeMillis, reason));
            endCurrent(PlaybackEndReason.STOPPED);
        }

        @Override
        public void setPaused(boolean paused) {
        }

        @Override
        public void setDucked(boolean ducked) {
        }

        @Override
        public void stopAll(FadeReason reason) {
            endCurrent(PlaybackEndReason.STOPPED);
        }

        @Override
        public PlaybackSnapshot snapshot() {
            String id = snapshotTrackId != null ? snapshotTrackId : currentTrackId;
            return new PlaybackSnapshot(id != null, false, id, 0L, 0);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }

        private void endCurrent(PlaybackEndReason reason) {
            if (currentTrackId == null) {
                snapshotTrackId = null;
                return;
            }
            String ended = currentTrackId;
            currentTrackId = null;
            snapshotTrackId = null;
            if (listener != null) {
                listener.onPlaybackEnded(ended, reason);
            }
        }

        record FadeCall(long fadeMillis, FadeReason reason) {
        }
    }

    private record FlagCall(String method, String path, String authorization, byte[] body) {
    }

    private static final class SavedTrackProbe implements HostedFlagReporter.OriginProbe {
        private final String trackId;
        private final AtomicReference<String> thread;

        SavedTrackProbe(String trackId, AtomicReference<String> thread) {
            this.trackId = trackId;
            this.thread = thread;
        }

        @Override
        public boolean savedInTracks(String candidate) {
            if (thread != null) {
                thread.set(Thread.currentThread().getName());
            }
            return trackId.equals(candidate);
        }

        @Override
        public boolean catalogOrCacheOwns(String candidate) {
            return false;
        }
    }

    private static final class FlagServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        final AtomicInteger flagPosts = new AtomicInteger();
        final AtomicReference<FlagCall> lastFlag = new AtomicReference<>();
        final AtomicReference<String> flagThread = new AtomicReference<>("");
        volatile int flagStatus = 200;
        volatile boolean hang;
        volatile CountDownLatch entered;
        volatile CountDownLatch release;
        volatile String catalogId;
        volatile String catalogTier = "free_pack";
        volatile String generateId;
        volatile String generateSha;
        private final java.util.Map<String, byte[]> files = new java.util.concurrent.ConcurrentHashMap<>();

        private FlagServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static FlagServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            FlagServer fixture = new FlagServer(server, executor);
            server.createContext("/", fixture::dispatch);
            server.start();
            return fixture;
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        String url(String path) {
            return baseUrl() + path;
        }

        void catalogTrack(String trackId, String tier) {
            this.catalogId = trackId;
            this.catalogTier = tier;
        }

        void generateTrack(String trackId, byte[] ogg, String sha) {
            this.generateId = trackId;
            this.generateSha = sha;
            files.put("/generated.ogg", ogg);
        }

        void bytes(String path, byte[] body) {
            files.put(path, body);
        }

        void hangFlags() {
            hang = true;
        }

        void holdFlags(CountDownLatch entered, CountDownLatch release) {
            this.entered = entered;
            this.release = release;
        }

        private void dispatch(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            byte[] requestBody = exchange.getRequestBody().readAllBytes();
            if (path.startsWith("/v1/tracks/") && path.endsWith("/flag")) {
                flagPosts.incrementAndGet();
                flagThread.set(Thread.currentThread().getName());
                lastFlag.set(new FlagCall(
                        exchange.getRequestMethod(),
                        path,
                        exchange.getRequestHeaders().getFirst("Authorization"),
                        requestBody));
                CountDownLatch started = entered;
                CountDownLatch hold = release;
                if (started != null) {
                    started.countDown();
                }
                if (hold != null) {
                    try {
                        if (!hold.await(10, TimeUnit.SECONDS)) {
                            throw new IOException("flag hold timed out");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
                if (hang) {
                    try {
                        Thread.sleep(2_000L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
                write(exchange, flagStatus, "{}");
                return;
            }
            if ("/v1/account/status".equals(path)) {
                write(exchange, 200, """
                        {"schema_version":1,"tier":"LIBRARY_PASS","generation_allowed":true,
                        "credits_remaining":42,"catalog_url":"%s"}
                        """.formatted(url("/catalog.json")));
                return;
            }
            if ("/catalog.json".equals(path) || path.endsWith("/pass.json")) {
                write(exchange, 200, catalogJson());
                return;
            }
            if ("/v1/generate".equals(path)) {
                write(exchange, 200, generateJson());
                return;
            }
            byte[] file = files.get(path);
            if (file != null) {
                exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
                exchange.sendResponseHeaders(200, file.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(file);
                }
                return;
            }
            if (catalogId != null && path.contains(catalogId)) {
                byte[] audio = SyntheticOgg.bytes(105_000L, 40);
                exchange.sendResponseHeaders(200, audio.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(audio);
                }
                return;
            }
            write(exchange, 404, "{\"error\":\"missing\"}");
        }

        private String catalogJson() throws IOException {
            if (catalogId == null) {
                return """
                        {"schema_version":1,"catalog_version":"test","generated_at":"2026-12-20T00:00:00Z","tracks":[]}
                        """;
            }
            byte[] audio = SyntheticOgg.bytes(105_000L, 40);
            String sha;
            try {
                sha = CacheTestSupport.sha256Hex(audio);
            } catch (Exception ex) {
                throw new IOException(ex);
            }
            files.put("/" + catalogId + ".ogg", audio);
            return """
                    {"schema_version":1,"catalog_version":"test","generated_at":"2026-12-20T00:00:00Z",
                    "tracks":[{"track_id":"%s","tier":"%s","url":"%s","sha256":"%s",
                    "duration_sec":105.0,"length_bucket":"MEDIUM","loopable":false,
                    "fingerprint":{"schema_version":1,"dimension":"minecraft:overworld","biome":"minecraft:plains",
                    "biome_tags":["minecraft:is_overworld"],"underground":false,"time_of_day":"day",
                    "weather":"clear","activity":"exploring","in_combat":false,"boss":false,"structure_id":null},
                    "license_source":"aimbient-generated"}]}
                    """.formatted(catalogId, catalogTier, url("/" + catalogId + ".ogg"), sha);
        }

        private String generateJson() {
            return """
                    {"schema_version":1,"track_id":"%s","download_url":"%s","sha256":"%s",
                    "duration_sec":105.0,"length_bucket":"MEDIUM","loopable":false,
                    "fingerprint":{"schema_version":1,"dimension":"minecraft:overworld","biome":"minecraft:plains",
                    "biome_tags":["minecraft:is_overworld"],"underground":false,"time_of_day":"day",
                    "weather":"clear","activity":"exploring","in_combat":false,"boss":false,"structure_id":null},
                    "credits_remaining":9}
                    """.formatted(generateId, url("/generated.ogg"), generateSha);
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
    }
}
