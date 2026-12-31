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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * Fade-in parsing, clamps, and one-time 2.0-to-auto migration.
 */
class FadeInDurationTest {

    @TempDir
    Path tempDir;

    private Path configFile;
    private Path defaultsFile;
    private YamlConfigurationManager configManager;

    @BeforeEach
    void setUp() throws IOException {
        FadeInDuration.resetWarnFlagsForTests();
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
    @DisplayName("Bundled defaults use auto fade-in and an unset migration marker")
    void bundledDefaultsUseAuto() throws IOException {
        String defaults = Files.readString(defaultsFile);
        assertTrue(defaults.contains("fade_in_duration: auto"), defaults);
        assertTrue(defaults.contains("fade_in_migrated: false"), defaults);
        Files.writeString(configFile, Files.readString(defaultsFile));
        configManager = newManager();
        FadeInDuration fade = FadeInDuration.load(configManager);
        assertTrue(fade.autoFade());
        assertEquals(Boolean.TRUE,
                configManager.getConfig(MusicConfigDefaults.Audio.PLAYBACK_FADE_IN_MIGRATED));
    }

    @ParameterizedTest
    @CsvSource({
            "4.0,4000",
            "-1,500",
            "0,500",
            "99,15000",
            "0.5,500",
            "15.0,15000"
    })
    @DisplayName("Numeric fade-in values clamp to 0.5-15.0 s")
    void numericValuesClamp(String yamlValue, long expectedMillis) throws IOException {
        Files.writeString(configFile, playbackYaml("fade_in_duration: " + yamlValue
                + "\n      fade_in_migrated: true"));
        configManager = newManager();
        FadeInDuration fade = FadeInDuration.load(configManager);
        assertFalse(fade.autoFade());
        assertEquals(expectedMillis, fade.millis());
    }

    @ParameterizedTest
    @ValueSource(strings = {"auto", "AUTO", "NaN", "nope", ""})
    @DisplayName("auto, missing, NaN, and invalid text keep auto fade-in")
    void autoMissingAndInvalidStayAuto(String yamlValue) throws IOException {
        String body = yamlValue.isEmpty()
                ? "fade_in_migrated: true"
                : "fade_in_duration: " + yamlValue + "\n      fade_in_migrated: true";
        Files.writeString(configFile, playbackYaml(body));
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(FadeInDuration.class)) {
            FadeInDuration fade = FadeInDuration.load(configManager);
            assertTrue(fade.autoFade(), yamlValue);
            if ("NaN".equals(yamlValue) || "nope".equals(yamlValue)) {
                assertTrue(logs.joined().contains("Invalid"), logs.joined());
            }
        }
    }

    @Test
    @DisplayName("A missing fade-in key keeps auto")
    void missingKeyStaysAuto() throws IOException {
        Files.writeString(configFile, playbackYaml("fade_in_migrated: true"));
        configManager = newManager();
        assertTrue(FadeInDuration.load(configManager).autoFade());
    }

    @Test
    @DisplayName("Old file with 2.0 and no marker migrates to auto")
    void oldDefaultMigratesToAuto() throws IOException {
        Files.writeString(configFile, playbackYaml("fade_in_duration: 2.0"));
        configManager = newManager();
        FadeInDuration fade = FadeInDuration.load(configManager);
        assertTrue(fade.autoFade());
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("fade_in_duration: auto"), saved);
        assertTrue(saved.contains("fade_in_migrated: true"), saved);
    }

    @Test
    @DisplayName("Old file with 5.0 keeps 5.0 and writes the marker")
    void customFiveSecondsIsKept() throws IOException {
        Files.writeString(configFile, playbackYaml("fade_in_duration: 5.0"));
        configManager = newManager();
        FadeInDuration fade = FadeInDuration.load(configManager);
        assertFalse(fade.autoFade());
        assertEquals(5_000L, fade.millis());
        String saved = Files.readString(configFile);
        assertTrue(saved.contains("fade_in_duration: 5.0"), saved);
        assertTrue(saved.contains("fade_in_migrated: true"), saved);
    }

    @Test
    @DisplayName("After migration a player-set 2.0 stays a fixed 2000 ms fade")
    void postMigrationTwoSecondsIsKept() throws IOException {
        Files.writeString(configFile, playbackYaml(
                "fade_in_duration: 2.0\n      fade_in_migrated: true"));
        configManager = newManager();
        FadeInDuration fade = FadeInDuration.load(configManager);
        assertFalse(fade.autoFade());
        assertEquals(2_000L, fade.millis());
    }

    @Test
    @DisplayName("Read-only config applies the migrated fade-in in memory with a WARN")
    void readOnlyConfigUsesMigratedValueInMemory() throws IOException {
        if (!posixSupported()) {
            return;
        }
        Files.writeString(configFile, playbackYaml("fade_in_duration: 2.0"));
        Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("r--------"));
        configManager = newManager();
        try (LogCapture logs = LogCapture.attach(FadeInDuration.class)) {
            FadeInDuration fade = FadeInDuration.load(configManager);
            assertTrue(fade.autoFade());
            assertTrue(logs.joined().contains("Could not save music_system.audio.playback.fade_in_migrated"),
                    logs.joined());
            assertTrue(logs.warnCount() >= 1);
        } finally {
            Files.setPosixFilePermissions(configFile, PosixFilePermissions.fromString("rw-------"));
        }
        String disk = Files.readString(configFile);
        assertTrue(disk.contains("fade_in_duration: 2.0"), disk);
        assertFalse(disk.contains("fade_in_migrated: true"), disk);
    }

    private YamlConfigurationManager newManager() {
        return new YamlConfigurationManager(configFile, defaultsFile, mock(IMusicEventBus.class));
    }

    private static String playbackYaml(String playbackBody) {
        return """
                music_system:
                  audio:
                    playback:
                      %s
                """.formatted(playbackBody);
    }

    private static boolean posixSupported() {
        return FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
    }

    private static void copyBundledDefaults(Path destination) throws IOException {
        try (InputStream input = FadeInDurationTest.class.getResourceAsStream("/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            Files.copy(input, destination);
        }
    }
}
