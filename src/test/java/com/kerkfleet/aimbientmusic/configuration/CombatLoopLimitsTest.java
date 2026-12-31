package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

import static org.mockito.Mockito.mock;

/**
 * YAML defaults and preservation for combat loop and cooldown keys.
 */
class CombatLoopLimitsTest {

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
    @DisplayName("Missing combat loop keys use the locked defaults")
    void missingKeysUseLockedDefaults() throws IOException {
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

        assertEquals(15.0d, configManager.getConfig(MusicConfigDefaults.CombatDetection.MIN_PLAY_SECONDS));
        assertEquals(3, configManager.getConfig(MusicConfigDefaults.CombatDetection.LOOP_CAP));
        assertEquals(60.0d, configManager.getConfig(
                MusicConfigDefaults.CombatDetection.REENTRY_COOLDOWN_SECONDS));
        assertEquals(420.0d, configManager.getConfig(MusicConfigDefaults.CombatDetection.MARATHON_SECONDS));
        assertEquals(150.0d, configManager.getConfig(
                MusicConfigDefaults.CombatDetection.MARATHON_BREATHER_SECONDS));
        assertEquals(15_000L, CombatLoopLimits.minPlayMillis(null));
        assertEquals(3, CombatLoopLimits.loopCap(null));
        assertEquals(60_000L, CombatLoopLimits.reentryCooldownMillis(null));
        assertEquals(420_000L, CombatLoopLimits.marathonMillis(null));
        assertEquals(150_000L, CombatLoopLimits.marathonBreatherMillis(null));
    }

    @Test
    @DisplayName("Explicit combat loop YAML values are preserved")
    void explicitValuesArePreserved() throws IOException {
        Path defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
        Path configFile = tempDir.resolve("aimbient-music.yml");
        Files.writeString(configFile, """
                music_system:
                  algorithm:
                    combat_detection:
                      min_play_seconds: 30.0
                      loop_cap: 4
                      reentry_cooldown_seconds: 50.0
                      marathon_seconds: 400.0
                      marathon_breather_seconds: 130.0
                """);
        configManager = newManager(configFile, defaultsFile);

        assertEquals(30.0d, configManager.getConfig(MusicConfigDefaults.CombatDetection.MIN_PLAY_SECONDS));
        assertEquals(4, configManager.getConfig(MusicConfigDefaults.CombatDetection.LOOP_CAP));
        assertEquals(50.0d, configManager.getConfig(
                MusicConfigDefaults.CombatDetection.REENTRY_COOLDOWN_SECONDS));
        assertEquals(400.0d, configManager.getConfig(MusicConfigDefaults.CombatDetection.MARATHON_SECONDS));
        assertEquals(130.0d, configManager.getConfig(
                MusicConfigDefaults.CombatDetection.MARATHON_BREATHER_SECONDS));
        assertEquals(30_000L, CombatLoopLimits.minPlayMillis(30.0d));
        assertEquals(4, CombatLoopLimits.loopCap(4));
        assertEquals(50_000L, CombatLoopLimits.reentryCooldownMillis(50.0d));
        assertEquals(400_000L, CombatLoopLimits.marathonMillis(400.0d));
        assertEquals(130_000L, CombatLoopLimits.marathonBreatherMillis(130.0d));
    }

    @Test
    @DisplayName("Bundled defaults write combat loop keys for new installs")
    void bundledDefaultsWriteCombatLoopKeys() throws IOException {
        try (InputStream input = CombatLoopLimitsTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            String yaml = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(yaml.contains("min_play_seconds: 15.0"));
            assertTrue(yaml.contains("min_play_migrated: false"));
            assertTrue(yaml.contains("loop_cap: 3"));
            assertTrue(yaml.contains("reentry_cooldown_seconds: 60.0"));
            assertTrue(yaml.contains("marathon_seconds: 420.0"));
            assertTrue(yaml.contains("marathon_breather_seconds: 150.0"));
        }
    }

    @Test
    @DisplayName("Out-of-range combat loop values clamp to the allowed range")
    void outOfRangeValuesClamp() {
        assertEquals(15_000L, CombatLoopLimits.minPlayMillis(5.0d));
        assertEquals(45_000L, CombatLoopLimits.minPlayMillis(90.0d));
        assertEquals(1, CombatLoopLimits.loopCap(0));
        assertEquals(10, CombatLoopLimits.loopCap(99));
        assertEquals(45_000L, CombatLoopLimits.reentryCooldownMillis(10.0d));
        assertEquals(60_000L, CombatLoopLimits.reentryCooldownMillis(90.0d));
        assertEquals(360_000L, CombatLoopLimits.marathonMillis(100.0d));
        assertEquals(480_000L, CombatLoopLimits.marathonMillis(900.0d));
        assertEquals(120_000L, CombatLoopLimits.marathonBreatherMillis(30.0d));
        assertEquals(180_000L, CombatLoopLimits.marathonBreatherMillis(300.0d));
    }

    private static YamlConfigurationManager newManager(Path configFile, Path defaultsFile) {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private static void copyBundledDefaults(Path defaultsFile) throws IOException {
        try (InputStream input = CombatLoopLimitsTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            Files.copy(input, defaultsFile);
        }
    }
}
