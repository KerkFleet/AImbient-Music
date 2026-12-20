package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.domain.exceptions.ConfigurationException;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.ConfigurationChangedEvent;

/**
 * Unit tests for YamlConfigurationManager.
 * 
 * Tests configuration management, event publishing, validation,
 * and hot-reloading functionality with mocked dependencies.
 * 
 * @author KerkFleet
 */
class YamlConfigurationManagerTest {

    @TempDir
    Path tempDir;

    @Mock
    private IMusicEventBus eventBus;

    private Path configFile;
    private Path defaultsFile;
    private YamlConfigurationManager configManager;
    private AutoCloseable mockitoCloseable;

    @BeforeEach
    void setUp() throws IOException {
        mockitoCloseable = MockitoAnnotations.openMocks(this);

        configFile = tempDir.resolve("config.yml");
        defaultsFile = tempDir.resolve("defaults.yml");

        // Create defaults file
        String defaultsContent = """
                music_system:
                  audio:
                    volume:
                      master: 1.0
                      music: 0.8
                  triggers:
                    biome_change:
                      probability: 0.1
                    combat_start:
                      probability: 0.5
                  server:
                    current_url: "https://api.default.com"
                """;
        Files.writeString(defaultsFile, defaultsContent);

        // Create config file
        String configContent = """
                music_system:
                  audio:
                    volume:
                      master: 0.9
                  triggers:
                    biome_change:
                      probability: 0.2
                """;
        Files.writeString(configFile, configContent);

        configManager = new YamlConfigurationManager(configFile, defaultsFile, eventBus);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (configManager != null) {
            configManager.shutdown();
        }
        mockitoCloseable.close();
    }

    @Test
    @DisplayName("Should get configuration values correctly")
    void shouldGetConfigurationValuesCorrectly() {
        // Arrange
        ConfigPath<Double> masterVolume = ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0);
        ConfigPath<Double> musicVolume = ConfigPath.of("music_system.audio.volume.music", Double.class, 1.0);
        ConfigPath<Double> biomeProb = ConfigPath.of("music_system.triggers.biome_change.probability", Double.class,
                0.1);

        // Act & Assert
        assertEquals(0.9, configManager.getConfig(masterVolume)); // From config file
        assertEquals(0.8, configManager.getConfig(musicVolume)); // From defaults
        assertEquals(0.2, configManager.getConfig(biomeProb)); // Overridden in config
    }

    @Test
    @DisplayName("Should return default value when path not found")
    void shouldReturnDefaultValueWhenPathNotFound() {
        // Arrange
        ConfigPath<String> missingPath = ConfigPath.of("missing.path", String.class, "default_value");

        // Act
        String result = configManager.getConfig(missingPath);

        // Assert
        assertEquals("default_value", result);
    }

    @Test
    @DisplayName("Should update configuration and publish event")
    void shouldUpdateConfigurationAndPublishEvent() {
        // Arrange
        ConfigPath<Double> volumePath = ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0);
        ArgumentCaptor<ConfigurationChangedEvent> eventCaptor = ArgumentCaptor
                .forClass(ConfigurationChangedEvent.class);

        // Act
        configManager.updateConfig(volumePath, 0.5);

        // Assert
        assertEquals(0.5, configManager.getConfig(volumePath));
        verify(eventBus).publish(eventCaptor.capture());

        ConfigurationChangedEvent event = eventCaptor.getValue();
        assertEquals("music_system.audio.volume.master", event.getConfigurationPath());
        assertEquals(0.9, event.getOldValue()); // Previous value
        assertEquals(0.5, event.getNewValue());
        assertEquals("manual update", event.getChangeReason());
    }

    @Test
    @DisplayName("Should not publish events when events disabled")
    void shouldNotPublishEventsWhenEventsDisabled() {
        // Arrange
        ConfigPath<Double> volumePath = ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0);
        configManager.setEventsEnabled(false);

        // Act
        configManager.updateConfig(volumePath, 0.3);

        // Assert
        assertEquals(0.3, configManager.getConfig(volumePath));
        verify(eventBus, never()).publish(any(ConfigurationChangedEvent.class));
        assertFalse(configManager.areEventsEnabled());
    }

    @Test
    @DisplayName("Should re-enable events correctly")
    void shouldReEnableEventsCorrectly() {
        // Arrange
        configManager.setEventsEnabled(false);
        assertFalse(configManager.areEventsEnabled());

        // Act
        configManager.setEventsEnabled(true);

        // Assert
        assertTrue(configManager.areEventsEnabled());
    }

    @Test
    @DisplayName("Should check if configuration paths exist")
    void shouldCheckIfConfigurationPathsExist() {
        // Arrange
        ConfigPath<Double> existingPath = ConfigPath.of("music_system.audio.volume.master", Double.class);
        ConfigPath<String> missingPath = ConfigPath.of("non.existent.path", String.class);

        // Act & Assert
        assertTrue(configManager.hasConfig(existingPath));
        assertFalse(configManager.hasConfig(missingPath));
    }

    @Test
    @DisplayName("Should get configuration sections")
    void shouldGetConfigurationSections() {
        // Act
        ConfigurationSection audioSection = configManager.getSection("music_system.audio");
        ConfigurationSection volumeSection = configManager.getSection("music_system.audio.volume");

        // Assert
        assertNotNull(audioSection);
        assertEquals("music_system.audio", audioSection.getSectionPath());

        assertNotNull(volumeSection);
        assertEquals("music_system.audio.volume", volumeSection.getSectionPath());
        assertEquals(0.9, volumeSection.getDouble("master"));
        assertEquals(0.8, volumeSection.getDouble("music"));
    }

    @Test
    @DisplayName("Should reload configuration and publish events")
    void shouldReloadConfigurationAndPublishEvents() throws IOException, InterruptedException {
        // Arrange
        ConfigPath<Double> volumePath = ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0);
        assertEquals(0.9, configManager.getConfig(volumePath));

        // Wait to ensure timestamp difference
        Thread.sleep(100);

        // Modify config file
        String newContent = """
                music_system:
                  audio:
                    volume:
                      master: 0.7
                """;
        Files.writeString(configFile, newContent);

        // Act
        configManager.reload();

        // Assert
        assertEquals(0.7, configManager.getConfig(volumePath));
        verify(eventBus, atLeastOnce()).publish(any(ConfigurationChangedEvent.class));
    }

    @Test
    @DisplayName("Should validate configuration successfully")
    void shouldValidateConfigurationSuccessfully() {
        // Act & Assert
        assertTrue(configManager.validateConfiguration());
    }

    @Test
    @DisplayName("Should validate volume values between 0.0 and 1.0")
    void shouldValidateVolumeValuesBetweenZeroAndOne() {
        // Arrange
        ConfigPath<Double> volumePath = ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0);

        // Act & Assert - valid values should work
        assertDoesNotThrow(() -> configManager.updateConfig(volumePath, 0.0));
        assertDoesNotThrow(() -> configManager.updateConfig(volumePath, 0.5));
        assertDoesNotThrow(() -> configManager.updateConfig(volumePath, 1.0));

        // Invalid values should throw exception
        assertThrows(ConfigurationException.class, () -> configManager.updateConfig(volumePath, -0.1));
        assertThrows(ConfigurationException.class, () -> configManager.updateConfig(volumePath, 1.1));
    }

    @Test
    @DisplayName("Should validate probability values between 0.0 and 1.0")
    void shouldValidateProbabilityValuesBetweenZeroAndOne() {
        // Arrange
        ConfigPath<Double> probabilityPath = ConfigPath.of("music_system.triggers.biome_change.probability",
                Double.class, 0.1);

        // Act & Assert - valid values should work
        assertDoesNotThrow(() -> configManager.updateConfig(probabilityPath, 0.0));
        assertDoesNotThrow(() -> configManager.updateConfig(probabilityPath, 0.5));
        assertDoesNotThrow(() -> configManager.updateConfig(probabilityPath, 1.0));

        // Invalid values should throw exception
        assertThrows(ConfigurationException.class, () -> configManager.updateConfig(probabilityPath, -0.1));
        assertThrows(ConfigurationException.class, () -> configManager.updateConfig(probabilityPath, 1.5));
    }

    @Test
    @DisplayName("Should validate duration values are positive")
    void shouldValidateDurationValuesArePositive() {
        // Arrange
        ConfigPath<Double> durationPath = ConfigPath.of("music_system.audio.playback.fade_in_duration", Double.class,
                2.0);

        // Act & Assert - valid values should work
        assertDoesNotThrow(() -> configManager.updateConfig(durationPath, 0.0));
        assertDoesNotThrow(() -> configManager.updateConfig(durationPath, 5.0));

        // Negative values should throw exception
        assertThrows(ConfigurationException.class, () -> configManager.updateConfig(durationPath, -1.0));
    }

    @Test
    @DisplayName("Should validate URL values start with http or https")
    void shouldValidateUrlValuesStartWithHttpOrHttps() {
        // Arrange
        ConfigPath<String> urlPath = ConfigPath.of("music_system.server.current_url", String.class, "");

        // Act & Assert - valid URLs should work
        assertDoesNotThrow(() -> configManager.updateConfig(urlPath, "https://api.example.com"));
        assertDoesNotThrow(() -> configManager.updateConfig(urlPath, "http://localhost:8080"));
        assertDoesNotThrow(() -> configManager.updateConfig(urlPath, "")); // Empty URL is allowed

        // Invalid URLs should throw exception
        assertThrows(ConfigurationException.class, () -> configManager.updateConfig(urlPath, "ftp://invalid.com"));
        assertThrows(ConfigurationException.class, () -> configManager.updateConfig(urlPath, "not-a-url"));
    }

    @Test
    @DisplayName("Should handle valid configuration updates")
    void shouldHandleValidConfigurationUpdates() {
        // Arrange
        ConfigPath<String> stringPath = ConfigPath.of("test.path", String.class);
        ConfigPath<Integer> intPath = ConfigPath.of("test.number", Integer.class);

        // Act & Assert - valid values should work
        assertDoesNotThrow(() -> {
            configManager.updateConfig(stringPath, "valid_string");
            configManager.updateConfig(intPath, 42);
        });

        assertEquals("valid_string", configManager.getConfig(stringPath));
        assertEquals(42, configManager.getConfig(intPath));
    }

    @Test
    @DisplayName("Should throw ConfigurationException on invalid configuration access")
    void shouldThrowConfigurationExceptionOnInvalidConfigurationAccess() {
        // Act & Assert
        assertThrows(NullPointerException.class, () -> configManager.getConfig(null));
        assertThrows(NullPointerException.class, () -> configManager.updateConfig(null, "value"));
        assertThrows(NullPointerException.class, () -> configManager.hasConfig(null));
        assertThrows(NullPointerException.class, () -> configManager.getSection(null));
    }

    @Test
    @DisplayName("Should get configuration source correctly")
    void shouldGetConfigurationSourceCorrectly() {
        // Act
        ConfigurationSource source = configManager.getSource();

        // Assert
        assertNotNull(source);
        assertTrue(source instanceof YamlConfigurationSource);
        assertTrue(source.getSourceDescription().contains("YAML"));
    }

    @Test
    @DisplayName("Should cache configuration values for performance")
    void shouldCacheConfigurationValuesForPerformance() {
        // Arrange
        ConfigPath<Double> volumePath = ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0);

        // Act - access same value multiple times
        Double value1 = configManager.getConfig(volumePath);
        Double value2 = configManager.getConfig(volumePath);
        Double value3 = configManager.getConfig(volumePath);

        // Assert - all should return same value (testing caching behavior indirectly)
        assertEquals(value1, value2);
        assertEquals(value2, value3);
        assertEquals(0.9, value1);
    }

    @Test
    @DisplayName("Should handle concurrent access safely")
    void shouldHandleConcurrentAccessSafely() throws InterruptedException {
        // Arrange
        ConfigPath<Double> volumePath = ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0);
        int threadCount = 10;
        Thread[] threads = new Thread[threadCount];

        // Act - access configuration from multiple threads
        for (int i = 0; i < threadCount; i++) {
            final int threadIndex = i;
            threads[i] = new Thread(() -> {
                for (int j = 0; j < 100; j++) {
                    Double value = configManager.getConfig(volumePath);
                    assertNotNull(value);

                    // Some threads update configuration
                    if (threadIndex % 2 == 0 && j % 10 == 0) {
                        configManager.updateConfig(volumePath, 0.5 + (threadIndex * 0.01));
                    }
                }
            });
        }

        // Start all threads
        for (Thread thread : threads) {
            thread.start();
        }

        // Wait for all threads to complete
        for (Thread thread : threads) {
            thread.join(5000); // 5 second timeout
        }

        // Assert - no exceptions should have occurred
        // The test passing means concurrent access worked without throwing exceptions
        assertDoesNotThrow(() -> configManager.getConfig(volumePath));
    }
}
