package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.prompt.ContextPromptBuilder;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityGenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.library.SyntheticWav;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityHttpFixture;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityUris;

/**
 * Production wiring sends the configured Stable Audio model through
 * {@link ProductionMusicRuntime}.
 */
class StableAudioModelWiringTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T00:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Default BYOK generation posts Stable Audio 3 and polls")
    void defaultByokPostsStableAudio3() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.wav(200, SyntheticWav.bytes(400L));
            FixtureRuntime runtime = start(server, """
                    connection:
                      mode: byok_stability
                    """);
            try {
                runtime.runtime.generation().requestAsync(request(), "wire-sa3");
                waitForWav(runtime.tracks);
                assertEquals(StabilityUris.STABLE_AUDIO_3_TEXT_TO_AUDIO_PATH, server.postedPath());
                assertTrue(server.lastRequestBody().contains("stable-audio-3"));
                assertFalse(server.lastRequestBody().contains("stable-audio-2.5"));
                assertTrue(server.pollCount() >= 1);
                assertEquals(1, server.requestCount());
            } finally {
                runtime.close();
            }
        }
    }

    @Test
    @DisplayName("Configured stable-audio-2.5 posts the synchronous text-to-audio call")
    void configuredByokPostsStableAudio25() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.stableAudio25(SyntheticWav.bytes(400L));
            FixtureRuntime runtime = start(server, """
                    connection:
                      mode: byok_stability
                      stability:
                        model: "stable-audio-2.5"
                    """);
            try {
                runtime.runtime.generation().requestAsync(request(), "wire-sa25");
                waitForWav(runtime.tracks);
                assertEquals(StabilityUris.TEXT_TO_AUDIO_PATH, server.postedPath());
                assertTrue(server.lastRequestBody().contains("stable-audio-2.5"));
                assertFalse(server.lastRequestBody().contains("stable-audio-3"));
                assertEquals(0, server.pollCount());
                assertEquals(1, server.requestCount());
            } finally {
                runtime.close();
            }
        }
    }

    @Test
    @DisplayName("An idle model change rewires the next BYOK request")
    void idleModelChangeRewiresByokRequest() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start()) {
            server.stableAudio25(SyntheticWav.bytes(400L));
            FixtureRuntime runtime = start(server, """
                    connection:
                      mode: byok_stability
                    """);
            try {
                runtime.manager.updateConfig(
                        MusicConfigDefaults.Connection.STABILITY_MODEL, "stable-audio-2.5");
                runtime.runtime.applyPendingModeIfIdle();
                runtime.runtime.generation().requestAsync(request(), "wire-rewire");
                waitForWav(runtime.tracks);
                assertEquals(StabilityUris.TEXT_TO_AUDIO_PATH, server.postedPath());
                assertTrue(server.lastRequestBody().contains("stable-audio-2.5"));
                assertEquals(0, server.pollCount());
            } finally {
                runtime.close();
            }
        }
    }

    @Test
    @DisplayName("Live BYOK wiring logs the Stable Audio 3 prompt when debug logging is on")
    void liveWiringLogsPromptWhenDebugLoggingIsOn() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start();
                LogCapture logs = LogCapture.attach(StabilityGenerationPort.class)) {
            server.wav(200, SyntheticWav.bytes(400L));
            FixtureRuntime runtime = start(server, """
                    connection:
                      mode: byok_stability
                    music_system:
                      debug:
                        enable_logging: true
                    """);
            try {
                TrackRequest request = request();
                runtime.runtime.generation().requestAsync(request, "wire-debug-on");
                waitForWav(runtime.tracks);
                String prompt = ContextPromptBuilder.build(request);
                String captured = logs.joined();
                assertTrue(captured.contains("DEBUG:"));
                Matcher duration = Pattern.compile("duration=(\\d+)").matcher(captured);
                assertTrue(duration.find(), captured);
                int seconds = Integer.parseInt(duration.group(1));
                assertTrue(seconds >= 45 && seconds <= 89, "SHORT duration " + seconds);
                assertTrue(captured.contains("model=" + StabilityUris.MODEL_STABLE_AUDIO_3));
                assertTrue(captured.contains(prompt));
                assertFalse(captured.contains("wiring-test-key"));
                assertFalse(captured.contains("Authorization"));
                assertFalse(captured.contains("Bearer"));
                assertFalse(captured.contains("Content-Type"));
            } finally {
                runtime.close();
            }
        }
    }

    @Test
    @DisplayName("Live BYOK wiring omits the stable-audio-2.5 prompt when debug logging is off")
    void liveWiringOmitsPromptWhenDebugLoggingIsOff() throws Exception {
        try (StabilityHttpFixture server = StabilityHttpFixture.start();
                LogCapture logs = LogCapture.attach(StabilityGenerationPort.class)) {
            server.stableAudio25(SyntheticWav.bytes(400L));
            FixtureRuntime runtime = start(server, """
                    connection:
                      mode: byok_stability
                      stability:
                        model: "stable-audio-2.5"
                    music_system:
                      debug:
                        enable_logging: false
                    """);
            try {
                TrackRequest request = request();
                runtime.runtime.generation().requestAsync(request, "wire-debug-off");
                waitForWav(runtime.tracks);
                String captured = logs.joined();
                assertFalse(captured.contains(ContextPromptBuilder.build(request)));
                assertFalse(captured.contains("duration="));
                assertFalse(captured.contains("model="));
                assertFalse(captured.contains(StabilityUris.MODEL_STABLE_AUDIO_2_5));
                assertFalse(captured.contains("wiring-test-key"));
                assertFalse(captured.contains("Authorization"));
                assertFalse(captured.contains("Bearer"));
            } finally {
                runtime.close();
            }
        }
    }

    private FixtureRuntime start(StabilityHttpFixture server, String config) throws IOException {
        Path defaults = tempDir.resolve("music-config-defaults.yml");
        Path configFile = tempDir.resolve("aimbient-music.yml");
        copyDefaults(defaults);
        Files.writeString(configFile, config);
        Files.writeString(tempDir.resolve("aimbient-music-credentials.yml"), """
                hosted_account_token: ""
                stability_api_key: "wiring-test-key"
                llm_api_key: ""
                """);
        YamlConfigurationManager manager = new YamlConfigurationManager(
                configFile, defaults, mock(IMusicEventBus.class));
        ProductionMusicRuntime runtime = new ProductionMusicRuntime(
                tempDir,
                manager,
                CLOCK,
                null,
                null,
                URI.create(server.baseUrl()));
        return new FixtureRuntime(manager, runtime, tempDir.resolve("aimbient-music").resolve("tracks"));
    }

    private static TrackRequest request() {
        ContextFingerprint context = new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
        return new TrackRequest(context, TrackLengthBucket.SHORT, PlaybackPriority.AMBIENT, false);
    }

    private static void waitForWav(Path tracks) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline) {
            if (wavCount(tracks) >= 1) {
                return;
            }
            Thread.sleep(20L);
        }
        fail("timed out waiting for a saved wav in " + tracks);
    }

    private static long wavCount(Path tracks) throws IOException {
        if (!Files.isDirectory(tracks)) {
            return 0L;
        }
        try (Stream<Path> files = Files.list(tracks)) {
            return files.filter(path -> {
                Path name = path.getFileName();
                return name != null && name.toString().endsWith(".wav");
            }).count();
        }
    }

    private static void copyDefaults(Path destination) throws IOException {
        try (InputStream input = StableAudioModelWiringTest.class.getResourceAsStream(
                "/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }

    private static final class FixtureRuntime implements AutoCloseable {
        final YamlConfigurationManager manager;
        final ProductionMusicRuntime runtime;
        final Path tracks;

        FixtureRuntime(YamlConfigurationManager manager, ProductionMusicRuntime runtime, Path tracks) {
            this.manager = manager;
            this.runtime = runtime;
            this.tracks = tracks;
        }

        @Override
        public void close() {
            runtime.close();
            manager.shutdown();
        }
    }
}
