package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.client.audio.VanillaMusicSuppressionPolicy;
import com.kerkfleet.aimbientmusic.client.input.ToggleHotkey;
import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.configuration.PlayerSettings;
import com.kerkfleet.aimbientmusic.configuration.YamlConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * YAML persistence, toast guards, ownership, and mode coverage for the toggle.
 * Generation stays on {@link NoGeneration}; tests never spend credits.
 */
class ToggleHotkeyTest {

    @TempDir
    Path tempDir;

    private YamlConfigurationManager configManager;
    private MusicSystemManager manager;

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.shutdown();
        }
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @Test
    @DisplayName("Toggle off writes enabled false; a new manager starts disabled; toggle on writes true")
    void yamlPersistenceAndRestart() throws IOException {
        Harness harness = startHarness(defaultConfig());
        harness.playUntilPlaying();

        assertTrue(ToggleHotkey.handle(true, true, false, harness.manager, harness.toasts::add));
        assertFalse(harness.manager.playerEnabled());
        assertEquals(List.of(ToggleHotkey.TOAST_OFF), harness.toasts);
        harness.config.shutdown();

        String saved = Files.readString(harness.configFile);
        assertTrue(saved.contains("enabled: false"), saved);
        assertTrue(saved.contains("music_frequency:"), saved);
        assertTrue(saved.contains("generation_frequency:"), saved);

        YamlConfigurationManager reloaded = new YamlConfigurationManager(
                harness.configFile, harness.defaultsFile, mock(IMusicEventBus.class));
        MusicSystemManager restarted = new MusicSystemManager(
                reloaded, harness.clock, new Random(3L), new FakeLibrary(), new FakeAudio(), new NoGeneration());
        try {
            assertFalse(restarted.playerEnabled());
            assertFalse(PlayerSettings.load(reloaded).enabled());
            restarted.togglePlayerEnabled();
            assertTrue(restarted.playerEnabled());
        } finally {
            restarted.shutdown();
            reloaded.shutdown();
        }

        YamlConfigurationManager afterOn = new YamlConfigurationManager(
                harness.configFile, harness.defaultsFile, mock(IMusicEventBus.class));
        try {
            assertTrue(PlayerSettings.load(afterOn).enabled());
            String after = Files.readString(harness.configFile);
            assertTrue(after.contains("enabled: true"), after);
            assertTrue(after.contains("music_frequency: balanced")
                    || after.contains("music_frequency:"), after);
        } finally {
            afterOn.shutdown();
        }
    }

    @Test
    @DisplayName("Missing or invalid enabled falls back to on; other YAML keys stay unchanged")
    void missingOrInvalidEnabledMeansOn() throws IOException {
        Path defaults = tempDir.resolve("defaults.yml");
        copyBundledDefaults(defaults);
        Path missing = tempDir.resolve("missing.yml");
        Files.writeString(missing, """
                music_system:
                  player_settings:
                    music_frequency: sparse
                    track_length: long
                    generation_frequency: 40
                """);
        YamlConfigurationManager missingManager = new YamlConfigurationManager(
                missing, defaults, mock(IMusicEventBus.class));
        try {
            PlayerSettings settings = PlayerSettings.load(missingManager);
            assertTrue(settings.enabled());
            assertEquals("sparse", missingManager.getConfig(MusicConfigDefaults.Player.MUSIC_FREQUENCY));
            assertEquals(40, missingManager.getConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY));
        } finally {
            missingManager.shutdown();
        }

        Path invalid = tempDir.resolve("invalid.yml");
        Files.writeString(invalid, """
                music_system:
                  player_settings:
                    enabled: maybe
                    music_frequency: frequent
                    track_length: short
                    generation_frequency: 25
                """);
        YamlConfigurationManager invalidManager = new YamlConfigurationManager(
                invalid, defaults, mock(IMusicEventBus.class));
        try {
            assertTrue(PlayerSettings.load(invalidManager).enabled());
            PlayerSettings.writeEnabled(invalidManager, false);
            assertEquals("frequent", invalidManager.getConfig(MusicConfigDefaults.Player.MUSIC_FREQUENCY));
            assertEquals("short", invalidManager.getConfig(MusicConfigDefaults.Player.TRACK_LENGTH));
            assertEquals(25, invalidManager.getConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY));
        } finally {
            invalidManager.shutdown();
        }
    }

    @Test
    @DisplayName("Toast keys, screen guard, hold-once, and rapid presses flip state")
    void toastsGuardsHoldAndRapidPresses() throws IOException {
        Harness harness = startHarness(defaultConfig());
        List<String> toasts = harness.toasts;

        assertFalse(ToggleHotkey.handle(true, true, true, harness.manager, toasts::add));
        assertTrue(harness.manager.playerEnabled());
        assertTrue(toasts.isEmpty());

        assertFalse(ToggleHotkey.handle(true, false, false, harness.manager, toasts::add));
        assertTrue(harness.manager.playerEnabled());

        assertFalse(ToggleHotkey.handle(false, true, false, harness.manager, toasts::add));
        assertTrue(ToggleHotkey.handle(true, true, false, harness.manager, toasts::add));
        assertFalse(harness.manager.playerEnabled());
        assertEquals("aimbientmusic.toast.off", toasts.get(0));

        assertFalse(ToggleHotkey.handle(false, true, false, harness.manager, toasts::add));
        assertTrue(ToggleHotkey.handle(true, true, false, harness.manager, toasts::add));
        assertTrue(harness.manager.playerEnabled());
        assertEquals("aimbientmusic.toast.on", toasts.get(1));

        assertTrue(ToggleHotkey.handle(true, true, false, harness.manager, toasts::add));
        assertTrue(ToggleHotkey.handle(true, true, false, harness.manager, toasts::add));
        assertTrue(harness.manager.playerEnabled());
        assertEquals(List.of(
                ToggleHotkey.TOAST_OFF,
                ToggleHotkey.TOAST_ON,
                ToggleHotkey.TOAST_OFF,
                ToggleHotkey.TOAST_ON), toasts);
    }

    @Test
    @DisplayName("Toggle off releases ownership so vanilla music.game is not cancelled; discs pass")
    void toggleOffReleasesVanillaOwnershipAndLeavesDiscsAlone() throws IOException {
        Harness harness = startHarness(defaultConfig());
        ClientMusicShell shell = new ClientMusicShell(modId -> false, new YieldPreference());
        shell.acceptClientTick(true, true, 20L, true, true, () -> {
        }, () -> {
        });
        assertTrue(shell.ownsMusic());
        assertTrue(VanillaMusicSuppressionPolicy.shouldCancel(
                "minecraft:music.game", "MUSIC", shell.ownsMusic()));

        harness.manager.togglePlayerEnabled();
        shell.releasePlayerDisabled();
        shell.acceptClientTick(
                true, true, 21L, true, harness.manager.playerEnabled(), () -> {
                }, () -> {
                });

        assertFalse(shell.ownsMusic());
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel(
                "minecraft:music.game", "MUSIC", shell.ownsMusic()));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel(
                "minecraft:music_disc.cat", "MUSIC", shell.ownsMusic()));
        assertFalse(VanillaMusicSuppressionPolicy.shouldCancel(
                "minecraft:music_disc.cat", "RECORDS", true));

        harness.manager.togglePlayerEnabled();
        shell.acceptClientTick(
                true, true, 40L, true, harness.manager.playerEnabled() && harness.manager.hasPlayableMusic(),
                () -> {
                }, () -> {
                });
        assertTrue(shell.ownsMusic());
    }

    @Test
    @DisplayName("Toggle works in Hosted, BYOK, and Local Only")
    void toggleWorksInEveryConnectionMode() throws IOException {
        for (String mode : List.of("hosted", "byok_stability", "local_only")) {
            Path configFile = tempDir.resolve(mode + ".yml");
            Path defaultsFile = tempDir.resolve(mode + "-defaults.yml");
            copyBundledDefaults(defaultsFile);
            Files.writeString(configFile, """
                    music_system:
                      player_settings:
                        enabled: true
                        music_frequency: balanced
                        track_length: dynamic
                        generation_frequency: 100
                    connection:
                      mode: %s
                    """.formatted(mode));
            YamlConfigurationManager config = new YamlConfigurationManager(
                    configFile, defaultsFile, mock(IMusicEventBus.class));
            MusicSystemManager modeManager = new MusicSystemManager(
                    config, new MutableClock(0L), new Random(9L),
                    new FakeLibrary(), new FakeAudio(), new NoGeneration());
            try {
                assertTrue(modeManager.playerEnabled(), mode);
                assertFalse(modeManager.togglePlayerEnabled(), mode);
                assertTrue(Files.readString(configFile).contains("enabled: false"), mode);
                assertTrue(modeManager.togglePlayerEnabled(), mode);
                assertTrue(Files.readString(configFile).contains("enabled: true"), mode);
            } finally {
                modeManager.shutdown();
                config.shutdown();
            }
        }
    }

    @Test
    @DisplayName("Lang file has the Off and On actionbar lines")
    void langHasToggleToasts() throws Exception {
        String lang = Files.readString(Path.of(
                "src/main/resources/assets/aimbientmusic/lang/en_us.json"));
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        assertTrue(lang.contains("\"aimbientmusic.toast.off\": \"AImbient Music: Off\""));
        assertTrue(lang.contains("\"aimbientmusic.toast.on\": \"AImbient Music: On\""));
        assertTrue(events.contains("AimbientKeyMappings.TOGGLE.consumeClick()"));
        assertTrue(events.contains("minecraft.screen != null"));
        assertTrue(events.contains("displayClientMessage(Component.translatable(langKey), true)"));
        assertTrue(events.contains("systemManager.playerEnabled()"));
        assertFalse(events.contains("AimbientKeyMappings.FLAG_SKIP.consumeClick()"));
    }

    private Harness startHarness(String yaml) throws IOException {
        Harness harness = new Harness(tempDir, yaml);
        this.configManager = harness.config;
        this.manager = harness.manager;
        return harness;
    }

    private static String defaultConfig() {
        return """
                music_system:
                  player_settings:
                    enabled: true
                    music_frequency: balanced
                    track_length: dynamic
                    generation_frequency: 100
                """;
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = ToggleHotkeyTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }

    private static final class Harness {
        final Path configFile;
        final Path defaultsFile;
        final YamlConfigurationManager config;
        final MutableClock clock = new MutableClock(0L);
        final FakeAudio audio = new FakeAudio();
        final MusicSystemManager manager;
        final List<String> toasts = new ArrayList<>();

        Harness(Path tempDir, String yaml) throws IOException {
            this.configFile = tempDir.resolve("aimbient-music.yml");
            this.defaultsFile = tempDir.resolve("music-config-defaults.yml");
            copyBundledDefaults(defaultsFile);
            Files.writeString(configFile, yaml);
            this.config = new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
            this.manager = new MusicSystemManager(
                    config, clock, new Random(3L), new FakeLibrary(), audio, new NoGeneration());
        }

        void playUntilPlaying() {
            ContextSnapshot snapshot = plains();
            manager.onTick(snapshot);
            for (int i = 0; i < 30 && manager.getDirector().state() != MusicDirectorState.PLAYING; i++) {
                clock.advance(1_000L);
                manager.onTick(snapshot);
            }
        }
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

    private static final class FakeLibrary implements TrackLibraryPort {
        @Override
        public Optional<LibraryTrack> select(TrackRequest request) {
            TrackLengthBucket bucket = request.lengthBucket();
            return Optional.of(new LibraryTrack(
                    "track-1", Path.of("fake", "track-1.ogg"), 105_000L, bucket, null, false, true));
        }

        @Override
        public void recordPlayed(String trackId) {
            // Fake library keeps every track playable.
        }

        @Override
        public void markUnplayable(String trackId) {
            // Fake library keeps every track playable.
        }
    }

    private static final class FakeAudio implements AudioPlaybackPort {
        PlaybackListener listener;
        String currentTrackId;
        final List<FadeCall> fades = new ArrayList<>();

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            currentTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
            // Looping is unused in these toggle checks.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            fades.add(new FadeCall(fadeMillis, reason));
            currentTrackId = null;
        }

        @Override
        public void setPaused(boolean paused) {
            // Pause is unused in these toggle checks.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Duck is unused in these toggle checks.
        }

        @Override
        public void stopAll(FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(currentTrackId != null, false, currentTrackId, 0L, 0);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }

        record FadeCall(long fadeMillis, FadeReason reason) {
        }
    }
}
