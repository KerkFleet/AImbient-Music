package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * One-time migration of the old 25 s combat play floor to 15 s.
 */
class CombatMinPlayMigrationTest {

    @TempDir
    Path tempDir;

    private Path configFile;
    private Path defaultsFile;
    private YamlConfigurationManager configManager;

    @BeforeEach
    void setUp() throws IOException {
        CombatMinPlay.resetWarnFlagsForTests();
        configFile = tempDir.resolve("aimbient-music.yml");
        defaultsFile = tempDir.resolve("music-config-defaults.yml");
        copyBundledDefaults(defaultsFile);
    }

    @AfterEach
    void tearDown() throws IOException {
        if (configManager != null) {
            configManager.shutdown();
        }
        if (Files.exists(configFile) && posixSupported()) {
            Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("rw-------"));
        }
    }

    @Test
    @DisplayName("Bundled defaults use 15 s and an unset migration marker")
    void bundledDefaultsUseFifteenSeconds() throws IOException {
        String defaults = Files.readString(defaultsFile);
        assertTrue(defaults.contains("min_play_seconds: 15.0"), defaults);
        assertTrue(defaults.contains("min_play_migrated: false"), defaults);
        Files.writeString(configFile, Files.readString(defaultsFile));
        configManager = newManager();
        assertEquals(15.0d, CombatMinPlay.loadSeconds(configManager));
        assertEquals(Boolean.TRUE,
                configManager.getConfig(MusicConfigDefaults.CombatDetection.MIN_PLAY_MIGRATED));
        assertEquals(15_000L, CombatLoopLimits.minPlayMillis(null));
        assertEquals(15_000L, CombatLoopLimits.DEFAULT_MIN_PLAY_MILLIS);
    }

    @Test
    @DisplayName("Missing min-play uses 15 s")
    void missingKeyUsesFifteenSeconds() throws IOException {
        Files.writeString(configFile, combatYaml("loop_cap: 3"));
        configManager = newManager();
        assertEquals(15.0d, CombatMinPlay.loadSeconds(configManager));
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("min_play_seconds: 15.0"), saved);
        assertTrue(saved.contains("min_play_migrated: true"), saved);
    }

    @Test
    @DisplayName("Old file with 25.0 and no marker migrates to 15.0")
    void oldDefaultMigratesToFifteen() throws IOException {
        Files.writeString(configFile, combatYaml("min_play_seconds: 25.0"));
        configManager = newManager();
        assertEquals(15.0d, CombatMinPlay.loadSeconds(configManager));
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("min_play_seconds: 15.0"), saved);
        assertTrue(saved.contains("min_play_migrated: true"), saved);
    }

    @Test
    @DisplayName("Old file with 25.0 and marker false migrates to 15.0")
    void markerFalseMigratesOldDefault() throws IOException {
        Files.writeString(configFile, combatYaml(
                "min_play_seconds: 25.0\n      min_play_migrated: false"));
        configManager = newManager();
        assertEquals(15.0d, CombatMinPlay.loadSeconds(configManager));
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("min_play_seconds: 15.0"), saved);
        assertTrue(saved.contains("min_play_migrated: true"), saved);
    }

    @ParameterizedTest
    @ValueSource(strings = {"15.0", "20.0", "30.0", "45.0"})
    @DisplayName("Custom min-play values stay unchanged and get the marker")
    void customValuesAreKept(String yamlValue) throws IOException {
        Files.writeString(configFile, combatYaml("min_play_seconds: " + yamlValue));
        configManager = newManager();
        assertEquals(Double.parseDouble(yamlValue), CombatMinPlay.loadSeconds(configManager));
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("min_play_seconds: " + yamlValue), saved);
        assertTrue(saved.contains("min_play_migrated: true"), saved);
    }

    @Test
    @DisplayName("After migration a player-set 25.0 stays 25.0")
    void postMigrationTwentyFiveIsKept() throws IOException {
        Files.writeString(configFile, combatYaml(
                "min_play_seconds: 25.0\n      min_play_migrated: true"));
        configManager = newManager();
        assertEquals(25.0d, CombatMinPlay.loadSeconds(configManager));
        assertEquals(25_000L, CombatLoopLimits.minPlayMillis(25.0d));
    }

    @Test
    @DisplayName("Read-only 25.0 config uses 15.0 in memory with one WARN")
    void readOnlyOldDefaultUsesFifteenInMemory() throws IOException {
        if (!posixSupported()) {
            return;
        }
        Files.writeString(configFile, combatYaml("min_play_seconds: 25.0"));
        Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("r--------"));
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(CombatMinPlay.class)) {
            assertEquals(15.0d, CombatMinPlay.loadSeconds(configManager));
            CombatMinPlay.loadSeconds(configManager);
            assertEquals(1, logs.warnCount());
            assertTrue(logs.joined().contains(
                    "Could not save music_system.algorithm.combat_detection.min_play_migrated"),
                    logs.joined());
        } finally {
            Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("rw-------"));
        }
        String disk = Files.readString(configFile);
        assertTrue(disk.contains("min_play_seconds: 25.0"), disk);
        assertFalse(disk.contains("min_play_migrated: true"), disk);

        configManager.shutdown();
        CombatMinPlay.resetWarnFlagsForTests();
        configManager = newManager();
        Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("r--------"));
        try (LogCapture retryLogs = LogCapture.attach(CombatMinPlay.class)) {
            assertEquals(15.0d, CombatMinPlay.loadSeconds(configManager));
            assertEquals(1, retryLogs.warnCount());
        }
    }

    @Test
    @DisplayName("Read-only custom min-play keeps the custom value")
    void readOnlyCustomValueIsKept() throws IOException {
        if (!posixSupported()) {
            return;
        }
        Files.writeString(configFile, combatYaml("min_play_seconds: 20.0"));
        Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("r--------"));
        configManager = newManager();
        assertEquals(20.0d, CombatMinPlay.loadSeconds(configManager));
        String disk = Files.readString(configFile);
        assertTrue(disk.contains("min_play_seconds: 20.0"), disk);
        assertFalse(disk.contains("min_play_migrated: true"), disk);
    }

    private YamlConfigurationManager newManager() {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private static String combatYaml(String combatBody) {
        return """
                music_system:
                  algorithm:
                    combat_detection:
                      %s
                """.formatted(combatBody);
    }

    private static boolean posixSupported() {
        return FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = CombatMinPlayMigrationTest.class.getResourceAsStream(
                "/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
