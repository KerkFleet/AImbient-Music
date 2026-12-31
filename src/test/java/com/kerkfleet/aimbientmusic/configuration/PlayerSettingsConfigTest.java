package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * YAML coverage for the player-facing settings.
 */
class PlayerSettingsConfigTest {

    @TempDir
    Path tempDir;

    private Path configFile;
    private Path defaultsFile;
    private YamlConfigurationManager configManager;

    @BeforeEach
    void setUp() throws IOException {
        PlayerSettings.resetOldPipelineLogForTests();
        PlayerSettings.resetCombatIntensityWarnForTests();
        configFile = tempDir.resolve("aimbient-music.yml");
        defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
    }

    @AfterEach
    void tearDown() {
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @Test
    @DisplayName("Fresh config defaults Generation Frequency to 100% and the other settings")
    void freshConfigUsesSpecDefaults() {
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.BALANCED, settings.musicFrequency());
        assertEquals(TrackLengthPreference.DYNAMIC, settings.trackLength());
        assertEquals(100, settings.generationFrequency());
        assertEquals("normal", settings.combatIntensity());
        assertTrue(settings.enabled());
        assertTrue(settings.requestsGeneration());
        assertEquals(Boolean.TRUE, configManager.getConfig(MusicConfigDefaults.Player.ENABLED));
        assertEquals("balanced", configManager.getConfig(MusicConfigDefaults.Player.MUSIC_FREQUENCY));
        assertEquals("dynamic", configManager.getConfig(MusicConfigDefaults.Player.TRACK_LENGTH));
        assertEquals(100, configManager.getConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY));
        assertEquals("normal", configManager.getConfig(MusicConfigDefaults.Player.COMBAT_INTENSITY));
    }

    @Test
    @DisplayName("Player settings load from YAML")
    void loadsPlayerSettingsFromYaml() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    music_frequency: sparse
                    track_length: long
                    generation_frequency: 37
                    combat_intensity: high
                """);
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.SPARSE, settings.musicFrequency());
        assertEquals(TrackLengthPreference.LONG, settings.trackLength());
        assertEquals(37, settings.generationFrequency());
        assertEquals("high", settings.combatIntensity());
    }

    @Test
    @DisplayName("Invalid values fall back to defaults")
    void invalidValuesFallBackToDefaults() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    music_frequency: loud
                    track_length: tiny
                    generation_frequency: 150
                    combat_intensity: loud
                """);
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.BALANCED, settings.musicFrequency());
        assertEquals(TrackLengthPreference.DYNAMIC, settings.trackLength());
        assertEquals(100, settings.generationFrequency());
        assertEquals("normal", settings.combatIntensity());
    }

    @Test
    @DisplayName("Generation Frequency 0% never requests generation")
    void zeroGenerationFrequencyDoesNotRequestGeneration() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    generation_frequency: 0
                """);
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals(0, settings.generationFrequency());
        assertFalse(settings.requestsGeneration());
        assertEquals(GenerationAvailability.UNAVAILABLE, new NoGeneration().availability());
    }

    @Test
    @DisplayName("Screen cycle buttons persist changes to YAML")
    void cycleButtonsPersistChanges() {
        configManager = newManager();

        PlayerSettings afterFrequency = PlayerSettings.cycleMusicFrequency(configManager);
        PlayerSettings afterLength = PlayerSettings.cycleTrackLength(configManager);
        PlayerSettings afterGeneration = PlayerSettings.cycleGenerationFrequency(configManager);
        PlayerSettings afterIntensity = PlayerSettings.cycleCombatIntensity(configManager);

        assertEquals(MusicFrequency.FREQUENT, afterFrequency.musicFrequency());
        assertEquals(TrackLengthPreference.LONG, afterLength.trackLength());
        assertEquals(0, afterGeneration.generationFrequency());
        assertEquals("high", afterIntensity.combatIntensity());

        configManager.shutdown();
        configManager = newManager();
        PlayerSettings reloaded = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.FREQUENT, reloaded.musicFrequency());
        assertEquals(TrackLengthPreference.LONG, reloaded.trackLength());
        assertEquals(0, reloaded.generationFrequency());
        assertEquals("high", reloaded.combatIntensity());
        assertFalse(reloaded.requestsGeneration());
    }

    @Test
    @DisplayName("Persisted changes are visible on the next read without restart")
    void persistedChangesApplyOnNextRead() {
        configManager = newManager();
        assertEquals(MusicFrequency.BALANCED, PlayerSettings.load(configManager).musicFrequency());

        PlayerSettings.cycleMusicFrequency(configManager);

        assertEquals(MusicFrequency.FREQUENT, PlayerSettings.load(configManager).musicFrequency());
    }

    @Test
    @DisplayName("Old pipeline YAML keys do not block player settings")
    void oldPipelineKeysAreIgnored() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  algorithm:
                    pipeline:
                      enabled_stages:
                        - probability_roll
                  strategies:
                    probability:
                      type: adaptive
                    track_selection:
                      generation:
                        new_generation_probability: 0.3
                  player_settings:
                    music_frequency: continuous
                    generation_frequency: 50
                """);
        configManager = newManager();

        PlayerSettings first = PlayerSettings.load(configManager);
        PlayerSettings second = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.CONTINUOUS, first.musicFrequency());
        assertEquals(50, first.generationFrequency());
        assertEquals(first.musicFrequency(), second.musicFrequency());
        assertEquals(TrackLengthPreference.DYNAMIC, first.trackLength());
    }

    @Test
    @DisplayName("A retired player key with a known value is ignored")
    void retiredPlayerKeyWithKnownValueIsIgnored() throws IOException {
        Files.writeString(configFile, playerYaml("responsive"));
        assertRetiredPlayerKeyLoadsOtherSettings();
    }

    @Test
    @DisplayName("A retired player key with an unknown value is ignored")
    void retiredPlayerKeyWithUnknownValueIsIgnored() throws IOException {
        Files.writeString(configFile, playerYaml("chaotic"));
        assertRetiredPlayerKeyLoadsOtherSettings();
    }

    @Test
    @DisplayName("Bundled defaults omit the retired player key")
    void bundledDefaultsOmitRetiredPlayerKey() throws IOException {
        String leaf = retiredPlayerLeaf();
        String source = Files.readString(Path.of("src/main/resources/music-config-defaults.yml"));
        String bundled;
        try (InputStream input = PlayerSettingsConfigTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            bundled = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        assertFalse(source.contains(leaf), leaf);
        assertFalse(bundled.contains(leaf), leaf);
    }

    @Test
    @DisplayName("Generation Frequency screen cycle uses steps of 25")
    void generationFrequencyCyclesInStepsOf25() {
        assertEquals(25, PlayerSettings.nextGenerationScreenStep(0));
        assertEquals(50, PlayerSettings.nextGenerationScreenStep(37));
        assertEquals(100, PlayerSettings.nextGenerationScreenStep(75));
        assertEquals(0, PlayerSettings.nextGenerationScreenStep(100));
    }

    private YamlConfigurationManager newManager() {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private void assertRetiredPlayerKeyLoadsOtherSettings() {
        try (LogCapture player = LogCapture.attach(PlayerSettings.class);
                LogCapture manager = LogCapture.attach(YamlConfigurationManager.class);
                LogCapture source = LogCapture.attach(YamlConfigurationSource.class)) {
            configManager = newManager();
            PlayerSettings first = PlayerSettings.load(configManager);
            PlayerSettings second = PlayerSettings.load(configManager);

            assertEquals(MusicFrequency.SPARSE, first.musicFrequency());
            assertEquals(TrackLengthPreference.LONG, first.trackLength());
            assertEquals(37, first.generationFrequency());
            assertEquals(first.musicFrequency(), second.musicFrequency());
            assertEquals(first.trackLength(), second.trackLength());
            assertEquals(first.generationFrequency(), second.generationFrequency());
            assertTrue(first.requestsGeneration());
            assertNoWarnOrError(player);
            assertNoWarnOrError(manager);
            assertNoWarnOrError(source);
            long debugs = player.messages().stream().filter(line -> line.startsWith("DEBUG:")).count();
            assertEquals(1L, debugs);
        }
    }

    private static void assertNoWarnOrError(LogCapture capture) {
        for (String line : capture.messages()) {
            assertFalse(line.startsWith("WARN:"), line);
            assertFalse(line.startsWith("ERROR:"), line);
        }
    }

    private static String playerYaml(String retiredValue) {
        return """
                music_system:
                  player_settings:
                    music_frequency: sparse
                    track_length: long
                    generation_frequency: 37
                    %s: %s
                """.formatted(retiredPlayerLeaf(), retiredValue);
    }

    private static String retiredPlayerLeaf() {
        String prefix = "music_system.player_settings.";
        for (String key : PlayerSettings.ignoredLegacyKeys()) {
            if (key.startsWith(prefix)) {
                return key.substring(prefix.length());
            }
        }
        throw new IllegalStateException("missing retired player key");
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = PlayerSettingsConfigTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
