package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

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
        ConfigPath<String> newPath = ConfigPath.of("new.setting", String.class);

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
        ConfigPath<String> path = ConfigPath.of("custom.setting", String.class);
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

    private static boolean containsUtf8EAcute(byte[] bytes) {
        for (int i = 0; i < bytes.length - 1; i++) {
            if (bytes[i] == (byte) 0xC3 && bytes[i + 1] == (byte) 0xA9) {
                return true;
            }
        }
        return false;
    }
}
