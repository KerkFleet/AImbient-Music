package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.strategy.validation.BasicContextValidationStrategy;
import com.kerkfleet.aimbientmusic.strategy.validation.ContextValidationResult;

/**
 * Integration tests for ContextValidationStage with real strategy
 * implementation.
 * 
 * Tests the complete validation pipeline from stage through strategy to ensure
 * end-to-end functionality works correctly.
 * 
 * @author KerkFleet
 */
class ContextValidationStageIntegrationTest {

    // Test subject with real strategy
    private ContextValidationStage stage;

    // Real strategy instance
    private BasicContextValidationStrategy strategy;

    // Mocked dependencies
    @Mock
    private IConfigurationManager configManager;

    @Mock
    private PipelineContext pipelineContext;

    @Mock
    private IMusicEventBus eventBus;

    // Test context implementation
    private TestGameContext testContext;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        // Set up configuration manager with default values
        setupConfiguration();

        // Create real strategy and stage
        strategy = new BasicContextValidationStrategy(configManager);
        stage = new ContextValidationStage(strategy);

        // Set up pipeline context
        when(pipelineContext.getEventBus()).thenReturn(eventBus);

        // Create test context
        testContext = new TestGameContext();
    }

    private void setupConfiguration() {
        // Configure validation settings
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

    @Test
    @DisplayName("Should validate complete valid context end-to-end")
    void shouldValidateCompleteValidContextEndToEnd() {
        // Arrange - create completely valid context
        testContext.setBiomeCategory(BiomeCategory.FOREST);
        testContext.setDimension("overworld");
        testContext.setTimeOfDay("day");
        testContext.setWeather("clear");
        testContext.setCurrentActivity("exploring");
        testContext.setLightLevel(10);
        testContext.setHeightBand("surface");
        testContext.setTimestamp(System.currentTimeMillis() - 2000); // 2 seconds ago

        // Act
        PipelineResult<IGameContext> result = stage.process(testContext, pipelineContext);

        // Assert
        assertTrue(result.shouldContinue());
        assertEquals(testContext, result.getData().orElse(null));

        // Verify validation result was stored
        ArgumentCaptor<ContextValidationResult> resultCaptor = ArgumentCaptor.forClass(ContextValidationResult.class);
        verify(pipelineContext).setSharedData(
                eq(ContextValidationStage.SHARED_DATA_VALIDATION_RESULT), resultCaptor.capture());

        ContextValidationResult validationResult = resultCaptor.getValue();
        assertTrue(validationResult.isValid());
        assertFalse(validationResult.hasWarnings());

        // Verify success event
        ArgumentCaptor<PipelineStageCompletedEvent> eventCaptor = ArgumentCaptor
                .forClass(PipelineStageCompletedEvent.class);
        verify(eventBus).publish(eventCaptor.capture());
        assertTrue(eventCaptor.getValue().isSuccessful());
    }

    @Test
    @DisplayName("Should validate context with warnings end-to-end")
    void shouldValidateContextWithWarningsEndToEnd() {
        // Arrange - context missing optional fields
        testContext.setBiomeCategory(BiomeCategory.FOREST);
        testContext.setDimension("overworld");
        testContext.setTimeOfDay("day");
        // Missing optional fields: weather, currentActivity
        testContext.setLightLevel(10);
        testContext.setHeightBand("surface");
        testContext.setTimestamp(System.currentTimeMillis() - 2000);

        // Act
        PipelineResult<IGameContext> result = stage.process(testContext, pipelineContext);

        // Assert
        assertTrue(result.shouldContinue());
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("warnings"));

        // Verify validation result has warnings
        ArgumentCaptor<ContextValidationResult> resultCaptor = ArgumentCaptor.forClass(ContextValidationResult.class);
        verify(pipelineContext).setSharedData(
                eq(ContextValidationStage.SHARED_DATA_VALIDATION_RESULT), resultCaptor.capture());

        ContextValidationResult validationResult = resultCaptor.getValue();
        assertTrue(validationResult.isValid());
        assertTrue(validationResult.hasWarnings());
        assertEquals(2, validationResult.getWarnings().size());

        // Verify warnings were stored
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> warningsCaptor = ArgumentCaptor
                .forClass((Class<List<String>>) (Class<?>) List.class);
        verify(pipelineContext).setSharedData(
                eq(ContextValidationStage.SHARED_DATA_VALIDATION_WARNINGS), warningsCaptor.capture());
        assertEquals(2, warningsCaptor.getValue().size());
    }

    @Test
    @DisplayName("Should fail validation for invalid context end-to-end")
    void shouldFailValidationForInvalidContextEndToEnd() {
        // Arrange - context with multiple errors
        testContext.setBiomeCategory(null); // Missing required field
        testContext.setDimension(""); // Empty required field
        testContext.setTimeOfDay("day");
        testContext.setLightLevel(20); // Out of range
        testContext.setHeightBand("invalid_band"); // Invalid height band
        testContext.setTimestamp(System.currentTimeMillis() - 15000); // Stale (15 seconds)

        // Act
        PipelineResult<IGameContext> result = stage.process(testContext, pipelineContext);

        // Assert
        assertTrue(result.shouldStop());
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("failed"));

        // Verify validation result has errors
        ArgumentCaptor<ContextValidationResult> resultCaptor = ArgumentCaptor.forClass(ContextValidationResult.class);
        verify(pipelineContext).setSharedData(
                eq(ContextValidationStage.SHARED_DATA_VALIDATION_RESULT), resultCaptor.capture());

        ContextValidationResult validationResult = resultCaptor.getValue();
        assertTrue(validationResult.isInvalid());
        assertTrue(validationResult.hasErrors());
        assertTrue(validationResult.getErrors().size() > 0); // Has errors

        // Verify failure event
        ArgumentCaptor<PipelineStageCompletedEvent> eventCaptor = ArgumentCaptor
                .forClass(PipelineStageCompletedEvent.class);
        verify(eventBus).publish(eventCaptor.capture());
        assertFalse(eventCaptor.getValue().isSuccessful());
    }

    @Test
    @DisplayName("Should enforce strict mode correctly")
    void shouldEnforceStrictModeCorrectly() {
        // Arrange - enable strict mode
        when(configManager.getConfig(MusicConfigDefaults.ContextValidation.STRICT_MODE))
                .thenReturn(true);

        // Context with stale timestamp (would normally be warning)
        testContext.setBiomeCategory(BiomeCategory.FOREST);
        testContext.setDimension("overworld");
        testContext.setTimeOfDay("day");
        testContext.setLightLevel(10);
        testContext.setHeightBand("surface");
        testContext.setTimestamp(System.currentTimeMillis() - 15000); // 15 seconds ago

        // Act
        PipelineResult<IGameContext> result = stage.process(testContext, pipelineContext);

        // Assert - should fail in strict mode
        assertTrue(result.shouldStop());

        ArgumentCaptor<ContextValidationResult> resultCaptor = ArgumentCaptor.forClass(ContextValidationResult.class);
        verify(pipelineContext).setSharedData(
                eq(ContextValidationStage.SHARED_DATA_VALIDATION_RESULT), resultCaptor.capture());

        ContextValidationResult validationResult = resultCaptor.getValue();
        assertTrue(validationResult.isInvalid());
        assertTrue(validationResult.hasErrors());
        assertTrue(validationResult.getErrors().stream()
                .anyMatch(error -> error.contains("stale")));
    }

    @Test
    @DisplayName("Should store timing information correctly")
    void shouldStoreTimingInformationCorrectly() {
        // Arrange
        testContext.setBiomeCategory(BiomeCategory.FOREST);
        testContext.setDimension("overworld");
        testContext.setTimeOfDay("day");
        testContext.setTimestamp(System.currentTimeMillis() - 2000);

        // Act
        stage.process(testContext, pipelineContext);

        // Assert - timing was captured
        ArgumentCaptor<Long> timeCaptor = ArgumentCaptor.forClass(Long.class);
        verify(pipelineContext).setSharedData(
                eq(ContextValidationStage.SHARED_DATA_VALIDATION_TIME), timeCaptor.capture());

        Long validationTime = timeCaptor.getValue();
        assertNotNull(validationTime);
        assertTrue(validationTime >= 0);
        assertTrue(validationTime < 10000); // Should be reasonably fast (increased tolerance)
    }

    /**
     * Simple test implementation of IGameContext for testing.
     */
    private static class TestGameContext implements IGameContext {
        private BiomeCategory biomeCategory;
        private String weather;
        private String timeOfDay;
        private String dimension;
        private boolean underground;
        private String currentActivity;
        private String heightBand = "surface";
        private String nearbyStructure;
        private boolean inCombat;
        private boolean nearBoss;
        private String healthLevel = "high";
        private int nearbyMobCount = 0;
        private int lightLevel = 10;
        private String equipment = "exploration";
        private boolean mounted = false;
        private long timestamp = System.currentTimeMillis();

        // Setters for test setup
        public void setBiomeCategory(BiomeCategory biomeCategory) {
            this.biomeCategory = biomeCategory;
        }

        public void setWeather(String weather) {
            this.weather = weather;
        }

        public void setTimeOfDay(String timeOfDay) {
            this.timeOfDay = timeOfDay;
        }

        public void setDimension(String dimension) {
            this.dimension = dimension;
        }

        public void setCurrentActivity(String currentActivity) {
            this.currentActivity = currentActivity;
        }

        public void setHeightBand(String heightBand) {
            this.heightBand = heightBand;
        }

        public void setLightLevel(int lightLevel) {
            this.lightLevel = lightLevel;
        }

        public void setTimestamp(long timestamp) {
            this.timestamp = timestamp;
        }

        // IGameContext implementation
        @Override
        public BiomeCategory getBiomeCategory() {
            return biomeCategory;
        }

        @Override
        public String getWeather() {
            return weather;
        }

        @Override
        public String getTimeOfDay() {
            return timeOfDay;
        }

        @Override
        public String getDimension() {
            return dimension;
        }

        @Override
        public boolean isUnderground() {
            return underground;
        }

        @Override
        public String getCurrentActivity() {
            return currentActivity;
        }

        @Override
        public String getHeightBand() {
            return heightBand;
        }

        @Override
        public String getNearbyStructure() {
            return nearbyStructure;
        }

        @Override
        public boolean isInCombat() {
            return inCombat;
        }

        @Override
        public boolean isNearBoss() {
            return nearBoss;
        }

        @Override
        public String getHealthLevel() {
            return healthLevel;
        }

        @Override
        public int getNearbyMobCount() {
            return nearbyMobCount;
        }

        @Override
        public int getLightLevel() {
            return lightLevel;
        }

        @Override
        public String getEquipment() {
            return equipment;
        }

        @Override
        public boolean isMounted() {
            return mounted;
        }

        @Override
        public long getTimestamp() {
            return timestamp;
        }

        @Override
        public int getContextHash() {
            return java.util.Objects.hash(biomeCategory, weather, timeOfDay, dimension,
                    underground, currentActivity, heightBand, nearbyStructure,
                    inCombat, nearBoss, healthLevel, nearbyMobCount,
                    lightLevel, equipment, mounted);
        }
    }
}
