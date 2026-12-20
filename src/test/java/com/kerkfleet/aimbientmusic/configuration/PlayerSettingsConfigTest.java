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
import com.kerkfleet.aimbientmusic.domain.models.InterruptionStyle;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * YAML coverage for the four player-facing settings (Spec DW-12 and DW-28).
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
    @DisplayName("Fresh config defaults Generation Frequency to 100% and the other three settings")
    void freshConfigUsesSpecDefaults() {
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.BALANCED, settings.musicFrequency());
        assertEquals(TrackLengthPreference.DYNAMIC, settings.trackLength());
        assertEquals(InterruptionStyle.BALANCED, settings.interruptionStyle());
        assertEquals(100, settings.generationFrequency());
        assertTrue(settings.requestsGeneration());
        assertEquals("balanced", configManager.getConfig(MusicConfigDefaults.Player.MUSIC_FREQUENCY));
        assertEquals("dynamic", configManager.getConfig(MusicConfigDefaults.Player.TRACK_LENGTH));
        assertEquals("balanced", configManager.getConfig(MusicConfigDefaults.Player.INTERRUPTION_STYLE));
        assertEquals(100, configManager.getConfig(MusicConfigDefaults.Player.GENERATION_FREQUENCY));
    }

    @Test
    @DisplayName("All four settings load from YAML")
    void loadsAllFourSettingsFromYaml() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    music_frequency: sparse
                    track_length: long
                    interruption_style: responsive
                    generation_frequency: 37
                """);
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.SPARSE, settings.musicFrequency());
        assertEquals(TrackLengthPreference.LONG, settings.trackLength());
        assertEquals(InterruptionStyle.RESPONSIVE, settings.interruptionStyle());
        assertEquals(37, settings.generationFrequency());
    }

    @Test
    @DisplayName("Invalid values fall back to defaults")
    void invalidValuesFallBackToDefaults() throws IOException {
        Files.writeString(configFile, """
                music_system:
                  player_settings:
                    music_frequency: loud
                    track_length: tiny
                    interruption_style: chaotic
                    generation_frequency: 150
                """);
        configManager = newManager();

        PlayerSettings settings = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.BALANCED, settings.musicFrequency());
        assertEquals(TrackLengthPreference.DYNAMIC, settings.trackLength());
        assertEquals(InterruptionStyle.BALANCED, settings.interruptionStyle());
        assertEquals(100, settings.generationFrequency());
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
        PlayerSettings afterStyle = PlayerSettings.cycleInterruptionStyle(configManager);
        PlayerSettings afterGeneration = PlayerSettings.cycleGenerationFrequency(configManager);

        assertEquals(MusicFrequency.FREQUENT, afterFrequency.musicFrequency());
        assertEquals(TrackLengthPreference.LONG, afterLength.trackLength());
        assertEquals(InterruptionStyle.RESPONSIVE, afterStyle.interruptionStyle());
        assertEquals(0, afterGeneration.generationFrequency());

        configManager.shutdown();
        configManager = newManager();
        PlayerSettings reloaded = PlayerSettings.load(configManager);

        assertEquals(MusicFrequency.FREQUENT, reloaded.musicFrequency());
        assertEquals(TrackLengthPreference.LONG, reloaded.trackLength());
        assertEquals(InterruptionStyle.RESPONSIVE, reloaded.interruptionStyle());
        assertEquals(0, reloaded.generationFrequency());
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
        assertEquals(InterruptionStyle.BALANCED, first.interruptionStyle());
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

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = PlayerSettingsConfigTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
