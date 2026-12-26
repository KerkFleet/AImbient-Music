package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * YAML defaults and preservation for {@code fade_out_duration}.
 */
class FadeOutDurationTest {

    @TempDir
    Path tempDir;

    private YamlConfigurationManager configManager;

    @AfterEach
    void tearDown() {
        if (configManager != null) {
            configManager.shutdown();
        }
    }

    @Test
    @DisplayName("Missing or unset fade-out duration defaults to 6.0 s")
    void missingFadeOutDurationDefaultsToSixSeconds() throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Files.writeString(configFile, """
                music_system:
                  audio:
                    playback:
                      disable_vanilla_music: true
                """);
        configManager = newManager(configFile, defaultsFile);

        assertEquals(6.0d, configManager.getConfig(MusicConfigDefaults.Audio.PLAYBACK_FADE_OUT_DURATION));
        assertEquals(6_000L, FadeOutDuration.toMillis(null));
        assertEquals(6.0d, MusicConfigDefaults.Audio.PLAYBACK_FADE_OUT_DURATION.getDefaultValue());
    }

    @Test
    @DisplayName("An explicit fade-out duration of 1.5 s is preserved")
    void explicitFadeOutDurationIsPreserved() throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Files.writeString(configFile, """
                music_system:
                  audio:
                    playback:
                      fade_out_duration: 1.5
                """);
        configManager = newManager(configFile, defaultsFile);

        assertEquals(1.5d, configManager.getConfig(MusicConfigDefaults.Audio.PLAYBACK_FADE_OUT_DURATION));
        assertEquals(1_500L, FadeOutDuration.toMillis(1.5d));
    }

    @Test
    @DisplayName("Bundled defaults write fade-out duration 6.0 for new installs")
    void bundledDefaultsWriteSixSeconds() throws IOException {
        try (InputStream input = FadeOutDurationTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            String yaml = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(yaml.contains("fade_out_duration: 6.0"));
        }

        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
        Path configFile = tempDir.resolve("aimbient-music.yml");
        configManager = newManager(configFile, defaultsFile);

        assertEquals(6.0d, configManager.getConfig(MusicConfigDefaults.Audio.PLAYBACK_FADE_OUT_DURATION));
        String written = Files.readString(configFile);
        assertTrue(written.contains("fade_out_duration"));
    }

    private static YamlConfigurationManager newManager(Path configFile, Path defaultsFile) {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private static void copyBundledDefaults(Path defaultsFile) throws IOException {
        try (InputStream input = FadeOutDurationTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            Files.copy(input, defaultsFile);
        }
    }
}
