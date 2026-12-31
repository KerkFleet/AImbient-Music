package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.audio.MusicSourceControl;
import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSuppressionPolicy;
import com.kerkfleet.aimbientmusic.client.events.ClientEvents;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.generation.GenerationBudgetGate;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.client.event.sound.PlaySoundEvent;

/**
 * Spec DW-17: generation availability alone must not claim vanilla music, and
 * session end must complete an in-flight budget-gate request.
 */
class GenerationEmptyLibraryHandBackTest {

    private static final String BYOK_KEY = "stability-test-key-value";
    private static final String HOSTED_TOKEN = "hosted-test-token-value";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("BYOK with a key and empty tracks hands vanilla music back")
    void byokEmptyTracksHandVanillaMusicBack() throws Exception {
        try (HangingServer stability = HangingServer.start()) {
            writeByokConfig();
            MutableClock clock = new MutableClock(0L);
            RecordingAudio audio = new RecordingAudio();
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, clock, new Random(28L), audio, URI.create(stability.baseUrl()));
            ClientMusicShell shell = installShell();
            try {
                manager.onClientSessionStarted();
                scanLocal(manager);
                assertEquals(GenerationAvailability.AVAILABLE, manager.generation().availability());
                assertFalse(manager.hasPlayableMusic());
                assertVanillaHandBack(manager, shell);
                tickDirectorPastWarmup(manager, clock);
                assertTrue(audio.plays.isEmpty());
                assertEquals(MusicDirectorState.LOADING_OR_GENERATING, manager.getDirector().state());
            } finally {
                manager.shutdown();
                shell.releaseClaimWithoutStopping();
            }
        }
    }

    @Test
    @DisplayName("Hosted generation with empty tracks and no catalog hands vanilla music back")
    void hostedGenerationEmptyTracksHandVanillaMusicBack() throws Exception {
        try (HostedEmptyServer hosted = HostedEmptyServer.start()) {
            writeHostedConfig(hosted.baseUrl());
            MutableClock clock = new MutableClock(0L);
            RecordingAudio audio = new RecordingAudio();
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, clock, new Random(28L), audio);
            ClientMusicShell shell = installShell();
            try {
                manager.onClientSessionStarted();
                scanLocal(manager);
                waitForGenerationAvailable(manager);
                assertEquals(GenerationAvailability.AVAILABLE, manager.generation().availability());
                assertFalse(manager.hasPlayableMusic());
                assertVanillaHandBack(manager, shell);
                tickDirectorPastWarmup(manager, clock);
                assertTrue(audio.plays.isEmpty());
            } finally {
                manager.shutdown();
                shell.releaseClaimWithoutStopping();
            }
        }
    }

    @Test
    @DisplayName("Session end completes the budget gate after close cancels in-flight generation")
    void sessionEndCompletesBudgetGateAfterCancel() throws Exception {
        try (HangingServer stability = HangingServer.start()) {
            writeByokConfig();
            MutableClock clock = new MutableClock(0L);
            MusicSystemManager manager = MusicSystemManager.startProduction(
                    tempDir, clock, new Random(28L), new RecordingAudio(), URI.create(stability.baseUrl()));
            try {
                manager.onClientSessionStarted();
                scanLocal(manager);
                tickDirectorPastWarmup(manager, clock);
                GenerationBudgetGate gate = manager.productionRuntime().budgetGate();
                waitUntilInFlight(gate);
                assertTrue(gate.inFlight());
                manager.productionRuntime().endSession();
                assertFalse(gate.inFlight());
            } finally {
                manager.shutdown();
            }
        }
    }

    private void writeByokConfig() throws IOException {
        Files.createDirectories(tempDir.resolve("aimbient-music").resolve("tracks"));
        Files.writeString(tempDir.resolve("aimbient-music.yml"), """
                connection:
                  mode: byok_stability
                music_system:
                  player_settings:
                    generation_frequency: 100
                """);
        Files.writeString(tempDir.resolve("aimbient-music-credentials.yml"), """
                hosted_account_token: ""
                stability_api_key: "%s"
                """.formatted(BYOK_KEY));
    }

    private void writeHostedConfig(String serverUrl) throws IOException {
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
                """.formatted(serverUrl, serverUrl + "/catalog"));
        Files.writeString(tempDir.resolve("aimbient-music-credentials.yml"), """
                hosted_account_token: "%s"
                stability_api_key: ""
                """.formatted(HOSTED_TOKEN));
    }

    private static ClientMusicShell installShell() {
        ClientMusicShell shell = new ClientMusicShell(modId -> false, new YieldPreference());
        ClientMusicShell.install(shell);
        return shell;
    }

    private static void assertVanillaHandBack(MusicSystemManager manager, ClientMusicShell shell) {
        boolean claim = manager.isInitialized() && manager.hasPlayableMusic();
        shell.acceptClientTick(true, true, 20L, true, claim, new NoopControl(), () -> {
        });
        assertFalse(shell.ownsMusic());
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel(
                "minecraft:music.game", "MUSIC", shell.ownsMusic()));
        PlaySoundEvent event = playEvent();
        ClientEvents.onPlaySound(event);
        verify(event, never()).setSound(null);
    }

    private static void tickDirectorPastWarmup(MusicSystemManager manager, MutableClock clock) {
        manager.onTick(combatSnapshot(clock.millis()));
        for (int i = 0; i < 14; i++) {
            clock.advance(1_000L);
            manager.onTick(combatSnapshot(clock.millis()));
        }
    }

    private static void waitForGenerationAvailable(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (manager.generation().availability() == GenerationAvailability.AVAILABLE
                    && !manager.hasPlayableMusic()) {
                return;
            }
            Thread.sleep(20L);
        }
        assertEquals(GenerationAvailability.AVAILABLE, manager.generation().availability());
        assertFalse(manager.hasPlayableMusic());
    }

    private static void waitUntilInFlight(GenerationBudgetGate gate) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (gate != null && gate.inFlight()) {
                return;
            }
            Thread.sleep(20L);
        }
        assertTrue(gate != null && gate.inFlight(), "generation should be in flight before session end");
    }

    private static void scanLocal(MusicSystemManager manager) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (manager.productionRuntime() != null
                    && manager.productionRuntime().localLibrary() != null
                    && manager.productionRuntime().localLibrary().scannersRunning()) {
                manager.productionRuntime().localLibrary().scanNow();
                return;
            }
            Thread.sleep(20L);
        }
        if (manager.productionRuntime() != null && manager.productionRuntime().localLibrary() != null) {
            manager.productionRuntime().localLibrary().scanNow();
        }
    }

    private static ContextSnapshot combatSnapshot(long now) {
        return new ContextSnapshot(
                "session-empty-gen",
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
                20.0f,
                now,
                -1L,
                3,
                8.0,
                false,
                false,
                List.of(),
                true,
                false,
                "SURFACE",
                "",
                0.8f,
                "",
                false,
                false,
                false,
                0,
                3);
    }

    private static PlaySoundEvent playEvent() {
        SoundInstance sound = mock(SoundInstance.class);
        when(sound.getLocation()).thenReturn(ResourceLocation.fromNamespaceAndPath("minecraft", "music.game"));
        when(sound.getSource()).thenReturn(SoundSource.MUSIC);
        PlaySoundEvent event = mock(PlaySoundEvent.class);
        when(event.getSound()).thenReturn(sound);
        return event;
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

    private static final class HangingServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;
        private final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger requests = new AtomicInteger();

        private HangingServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static HangingServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            HangingServer fixture = new HangingServer(server, executor);
            server.createContext("/", fixture::hang);
            server.start();
            return fixture;
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        private void hang(HttpExchange exchange) throws IOException {
            requests.incrementAndGet();
            try {
                if (!release.await(30L, TimeUnit.SECONDS)) {
                    exchange.sendResponseHeaders(503, -1);
                    exchange.close();
                    return;
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        }

        @Override
        public void close() {
            release.countDown();
            server.stop(0);
            executor.shutdownNow();
        }
    }

    private static final class HostedEmptyServer implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor;

        private HostedEmptyServer(HttpServer server, ExecutorService executor) {
            this.server = server;
            this.executor = executor;
        }

        static HostedEmptyServer start() throws IOException {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            ExecutorService executor = Executors.newCachedThreadPool();
            server.setExecutor(executor);
            HostedEmptyServer fixture = new HostedEmptyServer(server, executor);
            server.createContext("/", fixture::handle);
            server.start();
            return fixture;
        }

        String baseUrl() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        private void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String body;
            if ("/v1/account/status".equals(path)) {
                body = """
                        {"schema_version":1,"tier":"LIBRARY_PASS","generation_allowed":true,\
                        "credits_remaining":42,"catalog_url":"%s"}
                        """.formatted(baseUrl() + "/pass.json");
            } else if (path.endsWith(".json") || path.endsWith("/catalog")) {
                body = """
                        {"schema_version":1,"catalog_version":"test",\
                        "generated_at":"2026-12-20T00:00:00Z","tracks":[]}
                        """;
            } else if ("/v1/generate".equals(path)) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            } else {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    private static final class NoopControl implements MusicSourceControl {
        @Override
        public void stopMusic() {
        }
    }

    private static final class RecordingAudio implements AudioPlaybackPort {
        final List<String> plays = new ArrayList<>();

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            plays.add(track.id());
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
            return new PlaybackSnapshot(!plays.isEmpty(), false, plays.isEmpty() ? null : plays.get(0), 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
        }
    }
}
