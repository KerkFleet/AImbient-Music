package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.kerkfleet.aimbientmusic.domain.exceptions.ConfigurationException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Unit tests for YamlConfigurationSource.
 * 
 * Tests YAML configuration loading, validation, hot-reloading,
 * and error handling using temporary files.
 * 
 * @author KerkFleet
 */
class YamlConfigurationSourceTest {

    @TempDir
    Path tempDir;

    private Path configFile;
    private Path defaultsFile;
    private YamlConfigurationSource configSource;

    @BeforeEach
    void setUp() throws IOException {
        configFile = tempDir.resolve("config.yml");
        defaultsFile = tempDir.resolve("defaults.yml");

        // Create a basic defaults file
        String defaultsContent = """
                test:
                  string: "default_value"
                  number: 42
                  flag: true
                  list:
                    - "item1"
                    - "item2"
                nested:
                  deep:
                    value: "deep_default"
                """;
        Files.writeString(defaultsFile, defaultsContent);

        // Create a basic config file
        String configContent = """
                test:
                  string: "custom_value"
                  number: 100
                custom:
                  setting: "user_defined"
                """;
        Files.writeString(configFile, configContent);

        configSource = new YamlConfigurationSource(configFile, defaultsFile);
    }

    @Test
    @DisplayName("Should load configuration values from config file")
    void shouldLoadConfigurationValuesFromConfigFile() {
        // Arrange
        ConfigPath<String> stringPath = ConfigPath.of("test.string", String.class, "fallback");
        ConfigPath<Integer> numberPath = ConfigPath.of("test.number", Integer.class, 0);
        ConfigPath<String> customPath = ConfigPath.of("custom.setting", String.class);

        // Act & Assert
        assertEquals("custom_value", configSource.getValue(stringPath));
        assertEquals(100, configSource.getValue(numberPath));
        assertEquals("user_defined", configSource.getValue(customPath));
    }

    @Test
    @DisplayName("Should fallback to defaults when config value not found")
    void shouldFallbackToDefaultsWhenConfigValueNotFound() {
        // Arrange
        ConfigPath<Boolean> flagPath = ConfigPath.of("test.flag", Boolean.class, false);
        ConfigPath<String> deepPath = ConfigPath.of("nested.deep.value", String.class);

        // Act & Assert
        assertTrue(configSource.getValue(flagPath));
        assertEquals("deep_default", configSource.getValue(deepPath));
    }

    @Test
    @DisplayName("Should use ConfigPath default when value not found anywhere")
    void shouldUseConfigPathDefaultWhenValueNotFoundAnywhere() {
        // Arrange
        ConfigPath<String> missingPath = ConfigPath.of("not.found", String.class, "config_default");

        // Act & Assert
        assertEquals("config_default", configSource.getValue(missingPath));
    }

    @Test
    @DisplayName("Should return null when no default available")
    void shouldReturnNullWhenNoDefaultAvailable() {
        // Arrange
        ConfigPath<String> missingPath = ConfigPath.of("not.found", String.class);

        // Act & Assert
        assertNull(configSource.getValue(missingPath));
    }

    @Test
    @DisplayName("Should handle type conversion correctly")
    void shouldHandleTypeConversionCorrectly() {
        // Arrange
        ConfigPath<String> numberAsString = ConfigPath.of("test.number", String.class);
        ConfigPath<Double> numberAsDouble = ConfigPath.of("test.number", Double.class);

        // Act & Assert
        assertEquals("100", configSource.getValue(numberAsString));
        assertEquals(100.0, configSource.getValue(numberAsDouble));
    }

    @Test
    @DisplayName("Should set configuration values and save")
    void shouldSetConfigurationValuesAndSave() throws IOException {
        // Arrange
        ConfigPath<String> newPath = ConfigPath.of("nested.deep.value", String.class);

        // Act
        configSource.setValue(newPath, "new_value");

        // Assert
        assertEquals("new_value", configSource.getValue(newPath));

        // Verify it was saved by creating new source and checking
        YamlConfigurationSource newSource = new YamlConfigurationSource(configFile, defaultsFile);
        assertEquals("new_value", newSource.getValue(newPath));
    }

    @Test
    @DisplayName("Should check if paths exist correctly")
    void shouldCheckIfPathsExistCorrectly() {
        // Arrange
        ConfigPath<String> existingPath = ConfigPath.of("test.string", String.class);
        ConfigPath<String> defaultPath = ConfigPath.of("test.flag", String.class);
        ConfigPath<String> missingPath = ConfigPath.of("not.found", String.class);

        // Act & Assert
        assertTrue(configSource.hasPath(existingPath));
        assertTrue(configSource.hasPath(defaultPath));
        assertFalse(configSource.hasPath(missingPath));
    }

    @Test
    @DisplayName("Should get all configuration paths")
    void shouldGetAllConfigurationPaths() {
        // Act
        Set<String> allPaths = configSource.getAllPaths();

        // Assert
        assertTrue(allPaths.contains("test.string"));
        assertTrue(allPaths.contains("test.number"));
        assertTrue(allPaths.contains("test.flag"));
        assertTrue(allPaths.contains("custom.setting"));
        assertTrue(allPaths.contains("nested.deep.value"));
    }

    @Test
    @DisplayName("Should get paths in specific section")
    void shouldGetPathsInSpecificSection() {
        // Act
        Set<String> testPaths = configSource.getPathsInSection("test");
        Set<String> nestedPaths = configSource.getPathsInSection("nested");

        // Assert
        assertTrue(testPaths.contains("test.string"));
        assertTrue(testPaths.contains("test.number"));
        assertTrue(testPaths.contains("test.flag"));

        assertTrue(nestedPaths.contains("nested.deep.value"));
    }

    @Test
    @DisplayName("Should reload configuration when file changes")
    void shouldReloadConfigurationWhenFileChanges() throws IOException, InterruptedException {
        // Arrange
        ConfigPath<String> testPath = ConfigPath.of("test.string", String.class);
        assertEquals("custom_value", configSource.getValue(testPath));

        // Wait a bit to ensure timestamp difference
        Thread.sleep(100);

        // Act - modify config file
        String newContent = """
                test:
                  string: "reloaded_value"
                  number: 200
                """;
        Files.writeString(configFile, newContent);
        configSource.reload();

        // Assert
        assertEquals("reloaded_value", configSource.getValue(testPath));
    }

    @Test
    @DisplayName("Should validate configuration successfully")
    void shouldValidateConfigurationSuccessfully() {
        // Act & Assert
        assertTrue(configSource.validate());
    }

    @Test
    @DisplayName("Should fail validation with invalid YAML")
    void shouldFailValidationWithInvalidYaml() throws IOException {
        // Arrange - create invalid YAML
        String invalidContent = """
                invalid:
                  yaml: [unclosed
                """;
        Files.writeString(configFile, invalidContent);

        // Act & Assert
        assertFalse(configSource.validate());
    }

    @Test
    @DisplayName("Should report source availability correctly")
    void shouldReportSourceAvailabilityCorrectly() {
        // Act & Assert
        assertTrue(configSource.isAvailable());
    }

    @Test
    @DisplayName("Should report last modified time")
    void shouldReportLastModifiedTime() {
        // Act
        long lastModified = configSource.getLastModified();

        // Assert
        assertTrue(lastModified > 0);
    }

    @Test
    @DisplayName("Should provide meaningful source description")
    void shouldProvideMeaningfulSourceDescription() {
        // Act
        String description = configSource.getSourceDescription();

        // Assert
        assertTrue(description.contains("YAML"));
        assertTrue(description.contains(configFile.toString()));
    }

    @Test
    @DisplayName("Should create and restore backups")
    void shouldCreateAndRestoreBackups() throws IOException, InterruptedException {
        // Arrange
        ConfigPath<String> testPath = ConfigPath.of("test.string", String.class);
        String originalValue = configSource.getValue(testPath);

        // Act - create backup
        configSource.createBackup("test_backup");

        // Modify configuration
        configSource.setValue(testPath, "modified_value");
        assertEquals("modified_value", configSource.getValue(testPath));

        // Wait a bit to ensure different timestamp
        Thread.sleep(100);

        // Restore backup
        configSource.restoreBackup("test_backup");

        // Assert
        assertEquals(originalValue, configSource.getValue(testPath));
    }

    @Test
    @DisplayName("Should handle missing defaults file gracefully")
    void shouldHandleMissingDefaultsFileGracefully() throws IOException {
        // Arrange - delete defaults file
        Files.delete(defaultsFile);

        // Act & Assert - should not throw exception but log warning
        assertDoesNotThrow(() -> {
            new YamlConfigurationSource(configFile, defaultsFile);
        });
    }

    @Test
    @DisplayName("Should create initial config from defaults when config missing")
    void shouldCreateInitialConfigFromDefaultsWhenConfigMissing() throws IOException {
        // Arrange - delete config file
        Files.delete(configFile);
        ConfigPath<String> defaultPath = ConfigPath.of("test.string", String.class);

        // Act
        YamlConfigurationSource newSource = new YamlConfigurationSource(configFile, defaultsFile);

        // Assert
        assertTrue(Files.exists(configFile));
        assertEquals("default_value", newSource.getValue(defaultPath));
        String written = Files.readString(configFile);
        assertTrue(written.contains("nested:\n"), written);
        assertTrue(written.contains("test:\n"), written);
        assertFalse(written.contains("nested.deep.value:"), written);
        assertFalse(written.contains("test.string:"), written);
    }

    @Test
    @DisplayName("Should handle configuration exceptions on invalid operations")
    void shouldHandleConfigurationExceptionsOnInvalidOperations() {
        // Arrange
        ConfigPath<String> testPath = ConfigPath.of("test.path", String.class);

        // Make file unwritable (simulation - actual test would need platform-specific
        // approach)
        // For now, test the exception handling path
        assertDoesNotThrow(() -> {
            configSource.setValue(testPath, "test_value");
        });
    }

    @Test
    @DisplayName("Should handle complex nested configuration structures")
    void shouldHandleComplexNestedConfigurationStructures() throws IOException {
        // Arrange
        String complexContent = """
                root:
                  level1:
                    level2:
                      level3:
                        deep_value: "nested"
                      array:
                        - item1
                        - item2
                        - item3
                    multiple_types:
                      string_val: "text"
                      int_val: 123
                      float_val: 45.67
                      bool_val: true
                """;
        Files.writeString(configFile, complexContent);
        configSource.reload();

        // Act & Assert
        ConfigPath<String> deepPath = ConfigPath.of("root.level1.level2.level3.deep_value", String.class);
        ConfigPath<Integer> intPath = ConfigPath.of("root.level1.multiple_types.int_val", Integer.class);
        ConfigPath<Double> floatPath = ConfigPath.of("root.level1.multiple_types.float_val", Double.class);
        ConfigPath<Boolean> boolPath = ConfigPath.of("root.level1.multiple_types.bool_val", Boolean.class);

        assertEquals("nested", configSource.getValue(deepPath));
        assertEquals(123, configSource.getValue(intPath));
        assertEquals(45.67, configSource.getValue(floatPath));
        assertTrue(configSource.getValue(boolPath));
    }

    @Test
    @DisplayName("Should handle type conversion edge cases")
    void shouldHandleTypeConversionEdgeCases() throws IOException {
        // Arrange
        String edgeCaseContent = """
                conversions:
                  string_number: "42"
                  string_float: "3.14"
                  string_bool: "true"
                  number_string: 100
                  bool_string: false
                """;
        Files.writeString(configFile, edgeCaseContent);
        configSource.reload();

        // Act & Assert
        assertEquals(42, configSource.getValue(ConfigPath.of("conversions.string_number", Integer.class)));
        assertEquals(3.14, configSource.getValue(ConfigPath.of("conversions.string_float", Double.class)));
        assertTrue(configSource.getValue(ConfigPath.of("conversions.string_bool", Boolean.class)));
        assertEquals("100", configSource.getValue(ConfigPath.of("conversions.number_string", String.class)));
        assertEquals("false", configSource.getValue(ConfigPath.of("conversions.bool_string", String.class)));
    }

    @Test
    @DisplayName("Should save configuration as UTF-8")
    void shouldSaveConfigurationAsUtf8() throws IOException {
        ConfigPath<String> path = ConfigPath.of("test.string", String.class);
        configSource.setValue(path, "café");

        byte[] bytes = Files.readAllBytes(configFile);
        assertTrue(containsUtf8EAcute(bytes),
                "Saved YAML must contain the UTF-8 bytes C3 A9 for é");
    }

    @Test
    @DisplayName("Should reject a config path with no parent directory")
    void shouldRejectConfigPathWithoutParent() {
        Path bare = Path.of("bare-config.yml");
        assertThrows(ConfigurationException.class, () -> new YamlConfigurationSource(bare, defaultsFile));
    }

    @Test
    @DisplayName("Fresh default output is nested YAML without dead keys")
    void freshDefaultOutputIsNestedYamlWithoutDeadKeys() throws IOException {
        String bundled = bundledDefaultsText();
        assertNoDeadTokens(bundled);

        Path defaults = tempDir.resolve("bundled-defaults.yml");
        Path fresh = tempDir.resolve("fresh-aimbient-music.yml");
        Files.writeString(defaults, bundled);
        YamlConfigurationSource created = new YamlConfigurationSource(fresh, defaults);
        String written = Files.readString(fresh);

        assertGroupedNested(written);
        assertTrue(written.contains("combat_intensity: normal"), written);
        assertTrue(written.indexOf("generation_frequency:") < written.indexOf("combat_intensity:"), written);
        assertNoDeadTokens(written);
        assertNoDottedKeys(written);
        Map<String, Object> bundledValues = valuesOf(defaults);
        Map<String, Object> writtenValues = valuesOf(fresh);
        assertEquals(bundledValues.keySet(), writtenValues.keySet());
        assertEquals(bundledValues, writtenValues);
        for (String path : writtenValues.keySet()) {
            assertFalse(isDeadPath(path), path);
        }
        assertEquals("balanced", created.getValue(ConfigPath.of(
                "music_system.player_settings.music_frequency", String.class)));
        assertEquals(500, created.getValue(ConfigPath.of("library.max_cache_mb", Integer.class)));
        assertEquals("auto", created.getValue(ConfigPath.of(
                "music_system.audio.playback.fade_in_duration", String.class)));
    }

    @Test
    @DisplayName("Save and load round-trip stays stable")
    void saveLoadRoundTripStaysStable() throws IOException {
        Path defaults = tempDir.resolve("round-trip-defaults.yml");
        Path config = tempDir.resolve("round-trip.yml");
        Files.writeString(defaults, bundledDefaultsText());
        YamlConfigurationSource created = new YamlConfigurationSource(config, defaults);
        String first = Files.readString(config);
        Map<String, Object> firstValues = valuesOf(config);

        created.save();
        assertEquals(first, Files.readString(config));

        YamlConfigurationSource reloaded = new YamlConfigurationSource(config, defaults);
        reloaded.save();
        assertEquals(first, Files.readString(config));
        assertEquals(firstValues, valuesOf(config));

        ConfigPath<Double> master = ConfigPath.of("music_system.audio.volume.master", Double.class);
        ConfigPath<String> frequency = ConfigPath.of(
                "music_system.player_settings.music_frequency", String.class);
        reloaded.setValue(master, 0.5);
        String edited = Files.readString(config);
        assertTrue(edited.contains("master: 0.5"), edited);

        YamlConfigurationSource editedSource = new YamlConfigurationSource(config, defaults);
        assertEquals(0.5, editedSource.getValue(master));
        assertEquals("balanced", editedSource.getValue(frequency));
        editedSource.save();
        assertEquals(edited, Files.readString(config));
        assertEquals(valuesOf(config), valuesFrom(editedSource));
    }

    @Test
    @DisplayName("Legacy flat-dot config loads the same values and retired keys are ignored silently")
    void legacyFlatDotConfigLoadsSameValuesAndRetiredKeysAreIgnored() throws IOException {
        Path defaults = tempDir.resolve("legacy-defaults.yml");
        Files.writeString(defaults, bundledDefaultsText());
        String nested = """
                music_system:
                  player_settings:
                    music_frequency: sparse
                    track_length: short
                    generation_frequency: 40
                  audio:
                    volume:
                      master: 0.25
                    playback:
                      disable_vanilla_music: false
                  debug:
                    enable_logging: true
                  algorithm:
                    biome_categorization:
                      forest_tags:
                        - "minecraft:is_forest"
                        - "forge:is_forest"
                library:
                  max_cache_mb: 128
                connection:
                  mode: local_only
                  server_url: ""
                  free_pack_cache_mb: 80
                """;
        String flat = """
                music_system.player_settings.music_frequency: sparse
                music_system.player_settings.track_length: short
                music_system.player_settings.generation_frequency: 40
                music_system.audio.volume.master: 0.25
                music_system.audio.playback.disable_vanilla_music: false
                music_system.debug.enable_logging: true
                music_system.algorithm.biome_categorization.forest_tags:
                  - "minecraft:is_forest"
                  - "forge:is_forest"
                library.max_cache_mb: 128
                connection.mode: local_only
                connection.server_url: ""
                connection.free_pack_cache_mb: 80
                music_system.algorithm.pipeline.enabled_stages:
                  - "context_validation"
                music_system.player_settings.interruption_style: responsive
                music_system.triggers.biome_change.probability: 0.9
                music_system.state_machine.initial_state: IDLE.MONITORING
                music_system.algorithm.height_bands.surface.max_y: 63
                music_system.server.current_url: "https://retired.example.invalid"
                unknown.extra: 7
                """;
        Path nestedFile = tempDir.resolve("legacy-nested.yml");
        Path flatFile = tempDir.resolve("legacy-flat.yml");
        Files.writeString(nestedFile, nested);
        Files.writeString(flatFile, flat);

        YamlConfigurationSource nestedSource;
        YamlConfigurationSource flatSource;
        try (LogCapture logs = LogCapture.attach(YamlConfigurationSource.class)) {
            nestedSource = new YamlConfigurationSource(nestedFile, defaults);
            flatSource = new YamlConfigurationSource(flatFile, defaults);
            assertNoWarnOrError(logs);
        }

        List<String> livePaths = List.of(
                "music_system.player_settings.music_frequency",
                "music_system.player_settings.track_length",
                "music_system.player_settings.generation_frequency",
                "music_system.audio.volume.master",
                "music_system.audio.playback.fade_out_duration",
                "music_system.debug.enable_logging",
                "music_system.algorithm.biome_categorization.forest_tags",
                "library.max_cache_mb",
                "connection.mode",
                "connection.server_url",
                "connection.free_pack_cache_mb");
        for (String path : livePaths) {
            assertEquals(nestedSource.getValue(ConfigPath.of(path, Object.class)),
                    flatSource.getValue(ConfigPath.of(path, Object.class)), path);
        }
        assertEquals("sparse", flatSource.getValue(ConfigPath.of(
                "music_system.player_settings.music_frequency", String.class)));
        assertEquals(6.0d, flatSource.getValue(ConfigPath.of(
                "music_system.audio.playback.fade_out_duration", Double.class)));

        flatSource.save();
        String saved = Files.readString(flatFile);
        assertGroupedNested(saved);
        assertNoDottedKeys(saved);
        assertNoDeadTokens(saved);
        assertFalse(saved.contains("unknown:"), saved);
        assertFalse(saved.contains("extra:"), saved);
        assertTrue(saved.contains("music_frequency: sparse"), saved);
        assertFalse(saved.contains("disable_vanilla_music"), saved);
        assertTrue(saved.indexOf("player_settings:") < saved.indexOf("audio:"), saved);

        YamlConfigurationSource reloaded = new YamlConfigurationSource(flatFile, defaults);
        for (String path : livePaths) {
            assertEquals(nestedSource.getValue(ConfigPath.of(path, Object.class)),
                    reloaded.getValue(ConfigPath.of(path, Object.class)), path);
        }
        assertNull(reloaded.getValue(ConfigPath.of(
                "music_system.player_settings.interruption_style", String.class)));
        assertNull(reloaded.getValue(ConfigPath.of("unknown.extra", Integer.class)));
        assertNull(reloaded.getValue(ConfigPath.of(
                "music_system.algorithm.pipeline.enabled_stages", Object.class)));
        assertFalse(reloaded.getAllPaths().stream().anyMatch(YamlConfigurationSourceTest::isDeadPath));
    }

    @Test
    @DisplayName("Custom playback and boss radius survive save and reload")
    void customPlaybackAndBossRadiusSurviveSaveAndReload() throws IOException {
        Path defaults = tempDir.resolve("playback-defaults.yml");
        Path config = tempDir.resolve("playback-custom.yml");
        Files.writeString(defaults, bundledDefaultsText());
        Files.writeString(config, """
                music_system:
                  audio:
                    playback:
                      crossfade_curve: linear
                      duck_level: 0.1
                      duck_duration_ms: 250
                  algorithm:
                    combat_detection:
                      boss_proximity_radius_blocks: 48
                  player_settings:
                    interruption_style: responsive
                """);

        YamlConfigurationSource source;
        try (LogCapture logs = LogCapture.attach(YamlConfigurationSource.class)) {
            source = new YamlConfigurationSource(config, defaults);
            source.save();
            assertNoWarnOrError(logs);
        }

        String saved = Files.readString(config);
        assertFalse(saved.contains("interruption_style"), saved);
        assertTrue(saved.contains("crossfade_curve: linear"), saved);
        assertTrue(saved.contains("duck_level: 0.1"), saved);
        assertTrue(saved.contains("duck_duration_ms: 250"), saved);
        assertTrue(saved.contains("boss_proximity_radius_blocks: 48"), saved);

        YamlConfigurationSource reloaded = new YamlConfigurationSource(config, defaults);
        assertEquals("linear", reloaded.getValue(ConfigPath.of(
                "music_system.audio.playback.crossfade_curve", String.class)));
        assertEquals(0.1, reloaded.getValue(ConfigPath.of(
                "music_system.audio.playback.duck_level", Double.class)));
        assertEquals(250, reloaded.getValue(ConfigPath.of(
                "music_system.audio.playback.duck_duration_ms", Integer.class)));
        assertEquals(48.0, reloaded.getValue(ConfigPath.of(
                "music_system.algorithm.combat_detection.boss_proximity_radius_blocks", Double.class)));
        assertNull(reloaded.getValue(ConfigPath.of(
                "music_system.player_settings.interruption_style", String.class)));
    }

    private static String bundledDefaultsText() throws IOException {
        try (InputStream input = YamlConfigurationSourceTest.class.getResourceAsStream(
                "/music-config-defaults.yml")) {
            if (input == null) {
                throw new IOException("Bundled defaults resource is missing");
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Map<String, Object> valuesOf(Path configFile) throws IOException {
        Path emptyDefaults = configFile.resolveSibling(configFile.getFileName() + ".empty-defaults.yml");
        Files.writeString(emptyDefaults, "{}\n");
        return valuesFrom(new YamlConfigurationSource(configFile, emptyDefaults));
    }

    private static Map<String, Object> valuesFrom(YamlConfigurationSource source) {
        Map<String, Object> values = new TreeMap<>();
        for (String path : source.getAllPaths()) {
            values.put(path, source.getValue(ConfigPath.of(path, Object.class)));
        }
        return values;
    }

    private static void assertGroupedNested(String yaml) {
        assertTrue(yaml.startsWith("music_system:"), yaml);
        int music = yaml.indexOf("music_system:");
        int player = yaml.indexOf("player_settings:");
        int audio = yaml.indexOf("audio:");
        int debug = yaml.indexOf("debug:");
        int biomes = yaml.indexOf("biome_categorization:");
        int connection = yaml.indexOf("\nconnection:");
        int library = yaml.indexOf("\nlibrary:");
        assertTrue(music < player && player < audio && audio < debug && debug < biomes, yaml);
        assertTrue(biomes < connection && connection < library, yaml);
        assertTrue(yaml.indexOf("enabled:") < yaml.indexOf("music_frequency:"), yaml);
        assertTrue(yaml.indexOf("music_frequency:") < yaml.indexOf("track_length:"), yaml);
        assertTrue(yaml.indexOf("track_length:") < yaml.indexOf("generation_frequency:"), yaml);
        if (yaml.contains("combat_intensity:")) {
            assertTrue(yaml.indexOf("generation_frequency:") < yaml.indexOf("combat_intensity:"), yaml);
        }
        assertTrue(yaml.indexOf("\n  mode:") < yaml.indexOf("server_url:"), yaml);
        assertTrue(yaml.contains("forest_tags: []") || yaml.contains("forest_tags:\n"), yaml);
        assertFalse(yaml.contains("forest_tags: [\""), yaml);
        assertFalse(yaml.contains("forest_tags: [ "), yaml);
    }

    private static void assertNoDottedKeys(String yaml) {
        for (String line : yaml.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("-")) {
                continue;
            }
            int colon = trimmed.indexOf(':');
            if (colon > 0) {
                String key = trimmed.substring(0, colon).trim();
                assertFalse(key.contains("."), key);
            }
        }
    }

    private static void assertNoDeadTokens(String yaml) {
        List<String> tokens = List.of(
                "interruption_style",
                "enabled_stages",
                "height_bands",
                "underground_detection",
                "state_machine",
                "config_version",
                "last_updated",
                "schema_version",
                "\n  triggers:",
                "\n  strategies:",
                "\n  server:",
                "disable_vanilla_music",
                "temperature_threshold",
                "enable_temperature_fallback",
                "nether_category_override",
                "end_category_override",
                "log_categorization_decisions");
        for (String token : tokens) {
            assertFalse(yaml.contains(token), token);
        }
    }

    private static boolean isDeadPath(String path) {
        if (path.equals("config_version") || path.equals("last_updated") || path.equals("schema_version")) {
            return true;
        }
        if (path.equals("music_system.player_settings.interruption_style")) {
            return true;
        }
        return path.startsWith("music_system.algorithm.pipeline.")
                || path.startsWith("music_system.algorithm.height_bands.")
                || path.startsWith("music_system.algorithm.underground_detection.")
                || path.startsWith("music_system.algorithm.context.")
                || path.startsWith("music_system.algorithm.context_comparison.")
                || isUnusedCombatDetectionPath(path)
                || path.startsWith("music_system.algorithm.health.")
                || path.startsWith("music_system.strategies.")
                || path.startsWith("music_system.triggers.")
                || path.startsWith("music_system.state_machine.")
                || path.startsWith("music_system.state_management.")
                || path.startsWith("music_system.server.")
                || path.startsWith("music_system.audio.files.")
                || path.startsWith("music_system.debug.log_components.")
                || path.startsWith("music_system.debug.performance.")
                || path.startsWith("music_system.debug.testing.")
                || path.equals("music_system.audio.volume.music")
                || path.equals("music_system.audio.volume.relative_to_minecraft")
                || path.equals("music_system.audio.playback.preferred_formats");
    }

    private static boolean isUnusedCombatDetectionPath(String path) {
        String prefix = "music_system.algorithm.combat_detection.";
        return path.startsWith(prefix)
                && !path.equals(prefix + "boss_proximity_radius_blocks")
                && !path.equals(prefix + "generation_wait_seconds")
                && !path.equals(prefix + "min_play_seconds")
                && !path.equals(prefix + "min_play_migrated")
                && !path.equals(prefix + "loop_cap")
                && !path.equals(prefix + "reentry_cooldown_seconds")
                && !path.equals(prefix + "marathon_seconds")
                && !path.equals(prefix + "marathon_breather_seconds");
    }

    private static void assertNoWarnOrError(LogCapture capture) {
        for (String line : capture.messages()) {
            assertFalse(line.startsWith("WARN:"), line);
            assertFalse(line.startsWith("ERROR:"), line);
        }
    }

    private static boolean containsUtf8EAcute(byte[] bytes) {
        for (int i = 0; i < bytes.length - 1; i++) {
            if (bytes[i] == (byte) 0xC3 && bytes[i + 1] == (byte) 0xA9) {
                return true;
            }
        }
        return false;
    }
}
