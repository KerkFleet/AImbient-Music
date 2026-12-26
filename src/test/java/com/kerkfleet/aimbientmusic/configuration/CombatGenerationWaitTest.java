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
 * YAML defaults and preservation for {@code generation_wait_seconds}.
 */
class CombatGenerationWaitTest {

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
    @DisplayName("Missing or unset combat generation wait defaults to 8.0 s")
    void missingCombatGenerationWaitDefaultsToEightSeconds() throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Files.writeString(configFile, """
                music_system:
                  algorithm:
                    combat_detection:
                      boss_proximity_radius_blocks: 32.0
                """);
        configManager = newManager(configFile, defaultsFile);

        assertEquals(8.0d, configManager.getConfig(MusicConfigDefaults.CombatDetection.GENERATION_WAIT_SECONDS));
        assertEquals(8_000L, CombatGenerationWait.toMillis(null));
        assertEquals(8.0d, MusicConfigDefaults.CombatDetection.GENERATION_WAIT_SECONDS.getDefaultValue());
    }

    @Test
    @DisplayName("An explicit combat generation wait of 3.0 s is preserved")
    void explicitCombatGenerationWaitIsPreserved() throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Files.writeString(configFile, """
                music_system:
                  algorithm:
                    combat_detection:
                      generation_wait_seconds: 3.0
                """);
        configManager = newManager(configFile, defaultsFile);

        assertEquals(3.0d, configManager.getConfig(MusicConfigDefaults.CombatDetection.GENERATION_WAIT_SECONDS));
        assertEquals(3_000L, CombatGenerationWait.toMillis(3.0d));
    }

    @Test
    @DisplayName("Bundled defaults write combat generation wait 8.0 for new installs")
    void bundledDefaultsWriteEightSeconds() throws IOException {
        try (InputStream input = CombatGenerationWaitTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            String yaml = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(yaml.contains("generation_wait_seconds: 8.0"));
        }

        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
        Path configFile = tempDir.resolve("aimbient-music.yml");
        configManager = newManager(configFile, defaultsFile);

        assertEquals(8.0d, configManager.getConfig(MusicConfigDefaults.CombatDetection.GENERATION_WAIT_SECONDS));
        String written = Files.readString(configFile);
        assertTrue(written.contains("generation_wait_seconds"));
    }

    private static YamlConfigurationManager newManager(Path configFile, Path defaultsFile) {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private static void copyBundledDefaults(Path defaultsFile) throws IOException {
        try (InputStream input = CombatGenerationWaitTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            Files.copy(input, defaultsFile);
        }
    }
}
