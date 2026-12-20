package com.kerkfleet.aimbientmusic.strategy.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Unit tests for BasicContextValidationStrategy.
 * 
 * Tests the context validation logic in isolation using mocks
 * for dependencies to ensure proper validation behavior.
 * 
 * @author KerkFleet
 */
class BasicContextValidationStrategyTest {

    // Test subject
    private BasicContextValidationStrategy strategy;

    // Mocked dependencies
    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IGameContext validContext;

    @Mock
    private IGameContext invalidContext;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        strategy = new BasicContextValidationStrategy(configManager);

        // Set up default configuration values
        setupDefaultConfiguration();
        setupValidContext();
        setupInvalidContext();
    }

    private void setupDefaultConfiguration() {
        // Context validation configuration
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.STRICT_MODE))
                .thenReturn(false);
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.MAX_CONTEXT_AGE_SECONDS))
                .thenReturn(10);
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.ALLOW_INCOMPLETE_WITH_WARNINGS))
                .thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.MIN_LIGHT_LEVEL))
                .thenReturn(0);
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.MAX_LIGHT_LEVEL))
                .thenReturn(15);
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.MIN_HEIGHT))
                .thenReturn(-64);
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.MAX_HEIGHT))
                .thenReturn(320);
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.REQUIRED_FIELDS))
                .thenReturn(Arrays.asList("biomeCategory", "dimension", "timeOfDay"));
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.OPTIONAL_FIELDS))
                .thenReturn(Arrays.asList("weather", "currentActivity"));
    }

    private void setupValidContext() {
        when(validContext.getTimestamp()).thenReturn(System.currentTimeMillis() - 5000); // 5 seconds ago
        when(validContext.getBiomeCategory()).thenReturn(BiomeCategory.FOREST);
        when(validContext.getDimension()).thenReturn("overworld");
        when(validContext.getTimeOfDay()).thenReturn("day");
        when(validContext.getWeather()).thenReturn("clear");
        when(validContext.getCurrentActivity()).thenReturn("exploring");
        when(validContext.getLightLevel()).thenReturn(10);
        when(validContext.getHeightBand()).thenReturn("surface");
        when(validContext.getNearbyMobCount()).thenReturn(2);
        when(validContext.isUnderground()).thenReturn(false);
        when(validContext.isInCombat()).thenReturn(false);
        when(validContext.isNearBoss()).thenReturn(false);
        when(validContext.getHealthLevel()).thenReturn("high");
        when(validContext.getNearbyStructure()).thenReturn(null);
        when(validContext.getEquipment()).thenReturn("exploration");
    }

    private void setupInvalidContext() {
        when(invalidContext.getTimestamp()).thenReturn(System.currentTimeMillis() - 15000); // 15 seconds ago (stale)
        when(invalidContext.getBiomeCategory()).thenReturn(null); // Missing required field
        when(invalidContext.getDimension()).thenReturn(""); // Empty required field
        when(invalidContext.getTimeOfDay()).thenReturn("day");
        when(invalidContext.getLightLevel()).thenReturn(20); // Out of range
        when(invalidContext.getHeightBand()).thenReturn("invalid_band"); // Invalid height band
        when(invalidContext.getNearbyMobCount()).thenReturn(-1); // Invalid negative
    }

    @Test
    @DisplayName("Should validate valid context successfully")
    void shouldValidateValidContextSuccessfully() {
        // Act
        ContextValidationResult result = strategy.validate(validContext);

        // Assert
        assertNotNull(result);
        assertTrue(result.isValid());
        assertFalse(result.hasErrors());
        assertEquals(ContextValidationResult.ValidationStatus.VALID, result.getStatus());
        assertTrue(result.getValidationTimeMs() >= 0);
    }

    @Test
    @DisplayName("Should validate context with warnings in lenient mode")
    void shouldValidateContextWithWarningsInLenientMode() {
        // Arrange - context with missing optional fields
        when(validContext.getWeather()).thenReturn(null);
        when(validContext.getCurrentActivity()).thenReturn("");

        // Act
        ContextValidationResult result = strategy.validate(validContext);

        // Assert
        assertTrue(result.isValid());
        assertTrue(result.hasWarnings());
        assertEquals(ContextValidationResult.ValidationStatus.VALID_WITH_WARNINGS, result.getStatus());
        assertEquals(2, result.getWarnings().size());
    }

    @Test
    @DisplayName("Should fail validation for invalid context")
    void shouldFailValidationForInvalidContext() {
        // Act
        ContextValidationResult result = strategy.validate(invalidContext);

        // Assert
        assertNotNull(result);
        assertTrue(result.isInvalid());
        assertTrue(result.hasErrors());
        assertEquals(ContextValidationResult.ValidationStatus.INVALID, result.getStatus());
        assertTrue(result.getErrors().size() > 0);
    }

    @Test
    @DisplayName("Should handle strict mode correctly")
    void shouldHandleStrictModeCorrectly() {
        // Arrange - enable strict mode
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.STRICT_MODE))
                .thenReturn(true);

        // Context with stale timestamp
        when(validContext.getTimestamp()).thenReturn(System.currentTimeMillis() - 15000);

        // Act
        ContextValidationResult result = strategy.validate(validContext);

        // Assert
        assertTrue(result.isInvalid());
        assertTrue(result.hasErrors());
        assertTrue(result.getErrors().stream().anyMatch(error -> error.contains("stale")));
    }

    @Test
    @DisplayName("Should validate numeric ranges correctly")
    void shouldValidateNumericRangesCorrectly() {
        // Test light level validation
        when(validContext.getLightLevel()).thenReturn(-1); // Below minimum
        ContextValidationResult result1 = strategy.validate(validContext);
        assertTrue(result1.hasErrors());
        assertTrue(result1.getErrors().stream().anyMatch(error -> error.contains("Light level")));

        when(validContext.getLightLevel()).thenReturn(16); // Above maximum
        ContextValidationResult result2 = strategy.validate(validContext);
        assertTrue(result2.hasErrors());
        assertTrue(result2.getErrors().stream().anyMatch(error -> error.contains("Light level")));

        // Test height band validation
        when(validContext.getLightLevel()).thenReturn(10); // Reset to valid
        when(validContext.getHeightBand()).thenReturn("invalid_height_band"); // Invalid height band
        ContextValidationResult result3 = strategy.validate(validContext);
        assertTrue(result3.hasErrors());
        assertTrue(result3.getErrors().stream().anyMatch(error -> error.contains("Height band")));
    }

    @Test
    @DisplayName("Should validate required fields correctly")
    void shouldValidateRequiredFieldsCorrectly() {
        // Test missing biome category
        when(validContext.getBiomeCategory()).thenReturn(null);
        ContextValidationResult result1 = strategy.validate(validContext);
        assertTrue(result1.hasWarnings()); // In non-strict mode
        assertTrue(result1.getWarnings().stream()
                .anyMatch(warning -> warning.contains("biomeCategory")));

        // Test empty dimension
        when(validContext.getBiomeCategory()).thenReturn(BiomeCategory.FOREST); // Reset
        when(validContext.getDimension()).thenReturn("");
        ContextValidationResult result2 = strategy.validate(validContext);
        assertTrue(result2.hasWarnings());
        assertTrue(result2.getWarnings().stream()
                .anyMatch(warning -> warning.contains("dimension")));
    }

    @Test
    @DisplayName("Should validate data consistency")
    void shouldValidateDataConsistency() {
        // Test underground with high light level
        when(validContext.isUnderground()).thenReturn(true);
        when(validContext.getLightLevel()).thenReturn(14);
        ContextValidationResult result1 = strategy.validate(validContext);
        assertTrue(result1.hasWarnings());
        assertTrue(result1.getWarnings().stream()
                .anyMatch(warning -> warning.contains("underground")));

        // Test in combat but no mobs
        when(validContext.isUnderground()).thenReturn(false); // Reset
        when(validContext.getLightLevel()).thenReturn(10); // Reset
        when(validContext.isInCombat()).thenReturn(true);
        when(validContext.getNearbyMobCount()).thenReturn(0);
        when(validContext.isNearBoss()).thenReturn(false);
        ContextValidationResult result2 = strategy.validate(validContext);
        assertTrue(result2.hasWarnings());
        assertTrue(result2.getWarnings().stream()
                .anyMatch(warning -> warning.contains("combat")));
    }

    @Test
    @DisplayName("Should handle context age validation")
    void shouldHandleContextAgeValidation() {
        // Test fresh context
        when(validContext.getTimestamp()).thenReturn(System.currentTimeMillis() - 2000); // 2 seconds ago
        ContextValidationResult result1 = strategy.validate(validContext);
        assertTrue(result1.isValid());
        assertFalse(result1.hasWarnings());

        // Test stale context in lenient mode
        when(validContext.getTimestamp()).thenReturn(System.currentTimeMillis() - 15000); // 15 seconds ago
        ContextValidationResult result2 = strategy.validate(validContext);
        assertTrue(result2.hasWarnings());
        assertTrue(result2.getWarnings().stream()
                .anyMatch(warning -> warning.contains("stale")));
    }

    @Test
    @DisplayName("Should throw IllegalArgumentException for null context")
    void shouldThrowIllegalArgumentExceptionForNullContext() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            strategy.validate(null);
        });
    }

    @Test
    @DisplayName("Should handle configuration errors gracefully")
    void shouldHandleConfigurationErrorsGracefully() {
        // Arrange - mock configuration to throw exception
        when(configManager.getConfig(any())).thenThrow(new RuntimeException("Config error"));

        // Act
        ContextValidationResult result = strategy.validate(validContext);

        // Assert
        assertTrue(result.isInvalid());
        assertTrue(result.hasErrors());
        assertTrue(result.getErrors().stream()
                .anyMatch(error -> error.contains("internal error")));
    }

    @Test
    @DisplayName("Should implement canValidate correctly")
    void shouldImplementCanValidateCorrectly() {
        // Test valid context
        assertTrue(strategy.canValidate(validContext));

        // Test null context
        assertFalse(strategy.canValidate(null));

        // Test context with invalid timestamp
        when(validContext.getTimestamp()).thenReturn(0L);
        assertFalse(strategy.canValidate(validContext));
    }

    @Test
    @DisplayName("Should return proper configuration metadata")
    void shouldReturnProperConfigurationMetadata() {
        // Act
        StrategyConfiguration config = strategy.getConfiguration();

        // Assert
        assertNotNull(config);
        assertEquals("BasicContextValidation", config.getName());
        assertTrue(config.getDescription().contains("context"));
        assertEquals("strategies.context_validation", config.getConfigurationSection());
        assertFalse(config.getRequiredSettings().isEmpty());
        assertTrue(config.isThreadSafe());
    }

    @Test
    @DisplayName("Should validate unknown fields gracefully")
    void shouldValidateUnknownFieldsGracefully() {
        // Arrange - add unknown field to required fields
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.REQUIRED_FIELDS))
                .thenReturn(Arrays.asList("unknownField"));

        // Act
        ContextValidationResult result = strategy.validate(validContext);

        // Assert - should not fail on unknown fields
        assertTrue(result.isValid());
    }
}
