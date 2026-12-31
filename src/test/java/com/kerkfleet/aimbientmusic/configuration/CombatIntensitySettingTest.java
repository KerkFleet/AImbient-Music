package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.kerkfleet.aimbientmusic.MusicSystemManager;
import com.kerkfleet.aimbientmusic.core.trigger.CombatIntensity;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.MusicDirectorState;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackListener;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackLibraryPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Combat Intensity YAML, cycle persistence, docs, and live director wiring.
 * Timing uses a fake clock and a fixed seed. Generation stays on fakes.
 */
class CombatIntensitySettingTest {

    private static final long SEED = 29L;
    private static final Path README = Path.of("README.md");
    private static final Path CONFIG_README = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/configuration/README.md");
    private static final Path PLAYER_DOCS = Path.of("docs/RELEASE_CHECKLIST.md");
    private static final Path SCREEN = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/gui/AimbientStatusScreen.java");

    @TempDir
    Path tempDir;

    private Path configFile;
    private Path defaultsFile;
    private YamlConfigurationManager configManager;
    private MusicSystemManager manager;

    @BeforeEach
    void setUp() throws IOException {
        PlayerSettings.resetCombatIntensityWarnForTests();
        configFile = tempDir.resolve("aimbient-music.yml");
        defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
    }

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
    @DisplayName("Default Combat Intensity is normal")
    void defaultCombatIntensityIsNormal() {
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals("normal", settings.combatIntensity());
        assertEquals("normal", configManager.getConfig(MusicConfigDefaults.Player.COMBAT_INTENSITY));
        assertEquals(CombatIntensity.NORMAL, CombatIntensity.DEFAULT);
    }

    @Test
    @DisplayName("Missing Combat Intensity uses normal without a WARN")
    void missingCombatIntensityUsesNormalWithoutWarn() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    music_frequency: balanced
                """);
        try (LogCapture logs = LogCapture.attach(PlayerSettings.class)) {
            configManager = newManager();
            PlayerSettings first = PlayerSettings.load(configManager);
            PlayerSettings second = PlayerSettings.load(configManager);

            assertEquals("normal", first.combatIntensity());
            assertEquals("normal", second.combatIntensity());
            assertEquals(0L, logs.warnCount());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"low", "normal", "high", "LOW", "High"})
    @DisplayName("YAML Combat Intensity values load")
    void yamlCombatIntensityValuesLoad(String raw) throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    combat_intensity: %s
                """.formatted(raw));
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals(raw.toLowerCase(Locale.ROOT), settings.combatIntensity());
        assertEquals(CombatIntensity.parse(raw).orElseThrow().yamlValue(), settings.combatIntensity());
    }

    @Test
    @DisplayName("Invalid Combat Intensity falls back to normal with one WARN")
    void invalidCombatIntensityFallsBackWithOneWarn() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    combat_intensity: loud
                """);
        try (LogCapture logs = LogCapture.attach(PlayerSettings.class)) {
            configManager = newManager();
            PlayerSettings first = PlayerSettings.load(configManager);
            PlayerSettings second = PlayerSettings.load(configManager);

            assertEquals("normal", first.combatIntensity());
            assertEquals("normal", second.combatIntensity());
            assertEquals(1L, logs.warnCount());
            assertTrue(logs.joined().contains("combat_intensity"));
            assertTrue(logs.joined().contains("loud"));
        }
    }

    @Test
    @DisplayName("Status screen cycle changes and persists Combat Intensity")
    void cycleChangesAndPersistsCombatIntensity() throws IOException {
        configManager = newManager();
        assertEquals("normal", PlayerSettings.load(configManager).combatIntensity());

        PlayerSettings afterFirst = PlayerSettings.cycleCombatIntensity(configManager);
        assertEquals("high", afterFirst.combatIntensity());
        PlayerSettings afterSecond = PlayerSettings.cycleCombatIntensity(configManager);
        assertEquals("low", afterSecond.combatIntensity());
        PlayerSettings afterThird = PlayerSettings.cycleCombatIntensity(configManager);
        assertEquals("normal", afterThird.combatIntensity());

        configManager.shutdown();
        configManager = newManager();
        assertEquals("normal", PlayerSettings.load(configManager).combatIntensity());

        PlayerSettings.cycleCombatIntensity(configManager);
        configManager.shutdown();
        configManager = newManager();
        assertEquals("high", PlayerSettings.load(configManager).combatIntensity());
        assertTrue(Files.readString(configFile).contains("combat_intensity: high"));

        String screen = Files.readString(SCREEN);
        assertTrue(screen.contains("cycleCombatIntensity"));
        assertTrue(screen.contains("combatIntensityLabel"));
        assertTrue(screen.contains("COMBAT_INTENSITY_BUTTON_INDEX"));
    }

    @Test
    @DisplayName("README and docs describe Combat Intensity and the current table")
    void readmeAndDocsDescribeSettingAndTable() throws IOException {
        assertDocsDescribeTable(Files.readString(README, StandardCharsets.UTF_8), "README.md");
        assertDocsDescribeTable(Files.readString(CONFIG_README, StandardCharsets.UTF_8),
                CONFIG_README.toString());
        assertDocsDescribeTable(Files.readString(PLAYER_DOCS, StandardCharsets.UTF_8),
                PLAYER_DOCS.toString());
    }

    @Test
    @DisplayName("YAML high starts combat music for two basic mobs")
    void yamlHighStartsCombatMusicForTwoBasicMobs() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    music_frequency: continuous
                    combat_intensity: high
                """);
        PlayingHarness harness = playingAmbient();
        assertEquals(CombatIntensity.HIGH, harness.manager.getDirector().combatIntensity());

        harness.observe(twoBasicMobs());

        assertEquals(PlaybackPriority.COMBAT, harness.manager.getDirector().currentPriority());
        assertEquals(MusicDirectorState.PLAYING, harness.manager.getDirector().state());
    }

    @Test
    @DisplayName("YAML low keeps three basic mobs ambient until 12 s")
    void yamlLowKeepsThreeBasicMobsAmbientUntilTwelveSeconds() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    music_frequency: continuous
                    combat_intensity: low
                """);
        PlayingHarness harness = playingAmbient();
        ContextSnapshot fight = countingMobs(3);

        harness.observe(fight);
        assertEquals(PlaybackPriority.AMBIENT, harness.manager.getDirector().currentPriority());
        harness.hold(fight, 11_900L);
        assertEquals(PlaybackPriority.AMBIENT, harness.manager.getDirector().currentPriority());
        harness.hold(fight, 100L);
        assertEquals(PlaybackPriority.COMBAT, harness.manager.getDirector().currentPriority());
    }

    @Test
    @DisplayName("Cycling Combat Intensity mid-fight applies at the next combat decision")
    void cycleMidFightAppliesAtNextCombatDecision() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    music_frequency: continuous
                    combat_intensity: normal
                """);
        PlayingHarness harness = playingAmbient();
        ContextSnapshot fight = twoBasicMobs();

        harness.observe(fight);
        assertEquals(PlaybackPriority.AMBIENT, harness.manager.getDirector().currentPriority());

        PlayerSettings.cycleCombatIntensity(configManager);
        harness.observe(fight);

        assertEquals(CombatIntensity.HIGH, harness.manager.getDirector().combatIntensity());
        assertEquals(PlaybackPriority.COMBAT, harness.manager.getDirector().currentPriority());
        assertEquals("high", PlayerSettings.load(configManager).combatIntensity());
    }

    private PlayingHarness playingAmbient() {
        configManager = newManager();
        MutableClock clock = new MutableClock(0L);
        FakeAudio audio = new FakeAudio();
        manager = new MusicSystemManager(
                configManager, clock, new Random(SEED), new FakeLibrary(), audio, new NoGeneration());
        PlayingHarness harness = new PlayingHarness(manager, clock);
        harness.observe(plains());
        harness.hold(plains(), 12_000L);
        if (manager.getDirector().waitingForEntryDelay()) {
            harness.hold(plains(), manager.getDirector().entryDelayDurationMillis());
        }
        assertEquals(MusicDirectorState.PLAYING, manager.getDirector().state());
        assertEquals(PlaybackPriority.AMBIENT, manager.getDirector().currentPriority());
        return harness;
    }

    private YamlConfigurationManager newManager() {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private static void assertDocsDescribeTable(String text, String file) {
        assertTrue(text.contains("music_system.player_settings.combat_intensity"), file);
        assertTrue(text.contains("low"), file);
        assertTrue(text.contains("normal"), file);
        assertTrue(text.contains("high"), file);
        assertTrue(text.contains("4+") || text.contains("4+/3+/2+"), file);
        assertTrue(text.contains("3+") || text.contains("4+/3+/2+"), file);
        assertTrue(text.contains("2+") || text.contains("4+/3+/2+"), file);
        assertTrue(text.contains("12") && text.contains("10") && text.contains("8"), file);
        assertTrue(text.contains("6 s") || text.contains("6s"), file);
        assertTrue(text.contains("8") && text.contains("6") && text.contains("4"), file);
        assertTrue(text.contains("5 s") || text.contains("5s") || text.contains("within 5"), file);
        assertTrue(text.toLowerCase(Locale.ROOT).contains("tough"), file);
        assertTrue(text.toLowerCase(Locale.ROOT).contains("reset"), file);
        assertFalse(text.contains("AIM-"), file);
    }

    private static ContextSnapshot plains() {
        return snapshot(0);
    }

    private static ContextSnapshot twoBasicMobs() {
        return countingMobs(2);
    }

    private static ContextSnapshot countingMobs(int count) {
        return snapshot(count);
    }

    private static ContextSnapshot snapshot(int countingAggro) {
        return new ContextSnapshot(
                "session-1",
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
                -1L,
                -1L,
                countingAggro,
                countingAggro > 0 ? 8.0 : Double.POSITIVE_INFINITY,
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
                countingAggro);
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = CombatIntensitySettingTest.class.getResourceAsStream(
                "/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }

    private static final class PlayingHarness {
        final MusicSystemManager manager;
        final MutableClock clock;

        PlayingHarness(MusicSystemManager manager, MutableClock clock) {
            this.manager = manager;
            this.clock = clock;
        }

        void observe(ContextSnapshot snapshot) {
            manager.onTick(snapshot);
        }

        void hold(ContextSnapshot snapshot, long durationMillis) {
            long remaining = durationMillis;
            while (remaining > 0L) {
                long step = Math.min(1_000L, remaining);
                clock.advance(step);
                observe(snapshot);
                remaining -= step;
            }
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
        final List<PlaybackOptions> plays = new ArrayList<>();
        PlaybackListener listener;
        String currentTrackId;

        @Override
        public void play(LibraryTrack track, PlaybackOptions options) {
            plays.add(options);
            currentTrackId = track.id();
            if (listener != null) {
                listener.onPlaybackStarted(track.id());
            }
        }

        @Override
        public void setLooping(boolean loop) {
            // Looping is unused in these checks.
        }

        @Override
        public void fadeOutAndStop(long fadeMillis, FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public void setPaused(boolean paused) {
            // Pause is unused in these checks.
        }

        @Override
        public void setDucked(boolean ducked) {
            // Ducking is unused in these checks.
        }

        @Override
        public void stopAll(FadeReason reason) {
            currentTrackId = null;
        }

        @Override
        public PlaybackSnapshot snapshot() {
            return new PlaybackSnapshot(currentTrackId != null, false, currentTrackId, 0L);
        }

        @Override
        public void setListener(PlaybackListener listener) {
            this.listener = listener;
        }
    }
}
