package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineStageMetadata;
import com.kerkfleet.aimbientmusic.strategy.validation.ContextValidationResult;
import com.kerkfleet.aimbientmusic.strategy.validation.IContextValidationStrategy;

/**
 * Unit tests for ContextValidationStage.
 * 
 * Tests the pipeline stage functionality in isolation using mocks
 * for dependencies to ensure proper stage behavior and event publishing.
 * 
 * @author KerkFleet
 */
class ContextValidationStageTest {

    // Test subject
    private ContextValidationStage stage;

    // Mocked dependencies
    @Mock
    private IContextValidationStrategy validationStrategy;

    @Mock
    private IGameContext gameContext;

    @Mock
    private PipelineContext pipelineContext;

    @Mock
    private IMusicEventBus eventBus;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        stage = new ContextValidationStage(validationStrategy);

        // Set up basic pipeline context
        when(pipelineContext.getEventBus()).thenReturn(eventBus);
        when(gameContext.getContextHash()).thenReturn(12345);
    }

    @Test
    @DisplayName("Should process valid context successfully")
    void shouldProcessValidContextSuccessfully() {
        // Arrange
        ContextValidationResult validResult = ContextValidationResult.success(
                "All checks passed", 15L);
        when(validationStrategy.canValidate(gameContext)).thenReturn(true);
        when(validationStrategy.validate(gameContext)).thenReturn(validResult);

        // Act
        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        // Assert
        assertTrue(result.shouldContinue());
        assertTrue(result.getData().isPresent());
        assertEquals(gameContext, result.getData().get());

        // Verify shared data was stored
        verify(pipelineContext).setSharedData(ContextValidationStage.SHARED_DATA_VALIDATION_RESULT, validResult);
        verify(pipelineContext).setSharedData(ContextValidationStage.SHARED_DATA_VALIDATION_TIME, 15L);

        // Verify success event was published
        ArgumentCaptor<PipelineStageCompletedEvent> eventCaptor = ArgumentCaptor
                .forClass(PipelineStageCompletedEvent.class);
        verify(eventBus).publish(eventCaptor.capture());

        PipelineStageCompletedEvent publishedEvent = eventCaptor.getValue();
        assertEquals("ContextValidationStage", publishedEvent.getStageName());
        assertTrue(publishedEvent.isSuccessful());
        assertEquals(15L, publishedEvent.getProcessingTimeMs());
    }

    @Test
    @DisplayName("Should process context with warnings successfully")
    void shouldProcessContextWithWarningsSuccessfully() {
        // Arrange
        List<String> warnings = Arrays.asList("Optional field missing", "Context is old");
        ContextValidationResult warningResult = ContextValidationResult.successWithWarnings(
                warnings, "Passed with warnings", 25L);
        when(validationStrategy.canValidate(gameContext)).thenReturn(true);
        when(validationStrategy.validate(gameContext)).thenReturn(warningResult);

        // Act
        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        // Assert
        assertTrue(result.shouldContinue());
        assertTrue(result.getData().isPresent());
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("warnings"));

        // Verify warnings were stored in shared data
        verify(pipelineContext).setSharedData(ContextValidationStage.SHARED_DATA_VALIDATION_WARNINGS, warnings);

        // Verify success event was published
        ArgumentCaptor<PipelineStageCompletedEvent> eventCaptor = ArgumentCaptor
                .forClass(PipelineStageCompletedEvent.class);
        verify(eventBus).publish(eventCaptor.capture());

        PipelineStageCompletedEvent publishedEvent = eventCaptor.getValue();
        assertTrue(publishedEvent.isSuccessful());
        assertTrue(publishedEvent.getMessage().contains("warnings"));
    }

    @Test
    @DisplayName("Should stop pipeline for invalid context")
    void shouldStopPipelineForInvalidContext() {
        // Arrange
        List<String> errors = Arrays.asList("Required field missing", "Invalid range");
        ContextValidationResult invalidResult = ContextValidationResult.failure(
                errors, "Validation failed", 30L);
        when(validationStrategy.canValidate(gameContext)).thenReturn(true);
        when(validationStrategy.validate(gameContext)).thenReturn(invalidResult);

        // Act
        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        // Assert
        assertTrue(result.shouldStop());
        assertTrue(result.getData().isPresent()); // Context is still returned even on failure
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("failed"));

        // Verify failure event was published
        ArgumentCaptor<PipelineStageCompletedEvent> eventCaptor = ArgumentCaptor
                .forClass(PipelineStageCompletedEvent.class);
        verify(eventBus).publish(eventCaptor.capture());

        PipelineStageCompletedEvent publishedEvent = eventCaptor.getValue();
        assertFalse(publishedEvent.isSuccessful());
        assertTrue(publishedEvent.getMessage().contains("failed"));
    }

    @Test
    @DisplayName("Should stop pipeline when canProcess returns false")
    void shouldStopPipelineWhenCanProcessReturnsFalse() {
        // Arrange
        when(validationStrategy.canValidate(gameContext)).thenReturn(false);

        // Act
        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        // Assert
        assertTrue(result.shouldStop());
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("Cannot process"));

        // Verify strategy validation was not called
        verify(validationStrategy, never()).validate(any());

        // Verify no events were published
        verify(eventBus, never()).publish(any());
    }

    @Test
    @DisplayName("Should handle null context gracefully")
    void shouldHandleNullContextGracefully() {
        // Act
        PipelineResult<IGameContext> result = stage.process(null, pipelineContext);

        // Assert
        assertTrue(result.shouldStop());
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("Cannot process"));

        // Verify no validation was attempted
        verify(validationStrategy, never()).validate(any());
    }

    @Test
    @DisplayName("Should handle validation strategy exceptions")
    void shouldHandleValidationStrategyExceptions() {
        // Arrange
        when(validationStrategy.canValidate(gameContext)).thenReturn(true);
        when(validationStrategy.validate(gameContext))
                .thenThrow(new RuntimeException("Strategy error"));

        // Act
        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        // Assert
        assertTrue(result.isError());
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("Strategy error"));

        // Verify error event was published
        ArgumentCaptor<PipelineErrorEvent> eventCaptor = ArgumentCaptor.forClass(PipelineErrorEvent.class);
        verify(eventBus).publish(eventCaptor.capture());

        PipelineErrorEvent publishedEvent = eventCaptor.getValue();
        assertEquals("ContextValidationStage", publishedEvent.getStageName());
        assertNotNull(publishedEvent.getException());
    }

    @Test
    @DisplayName("Should implement canProcess correctly")
    void shouldImplementCanProcessCorrectly() {
        // Test with valid context
        when(validationStrategy.canValidate(gameContext)).thenReturn(true);
        assertTrue(stage.canProcess(gameContext));
        verify(validationStrategy).canValidate(gameContext);

        // Test with invalid context
        when(validationStrategy.canValidate(gameContext)).thenReturn(false);
        assertFalse(stage.canProcess(gameContext));

        // Test with null context
        assertFalse(stage.canProcess(null));
    }

    @Test
    @DisplayName("Should return correct stage name")
    void shouldReturnCorrectStageName() {
        // Act & Assert
        assertEquals("ContextValidationStage", stage.getStageName());
    }

    @Test
    @DisplayName("Should return high priority")
    void shouldReturnHighPriority() {
        // Act & Assert
        assertEquals(10, stage.getPriority());
    }

    @Test
    @DisplayName("Should not support async execution")
    void shouldNotSupportAsyncExecution() {
        // Act & Assert
        assertFalse(stage.supportsAsyncExecution());
    }

    @Test
    @DisplayName("Should provide comprehensive metadata")
    void shouldProvideComprehensiveMetadata() {
        // Act
        PipelineStageMetadata metadata = stage.getMetadata();

        // Assert
        assertNotNull(metadata);
        assertEquals("ContextValidationStage", metadata.getName());
        assertTrue(metadata.getDescription().contains("context"));
        assertFalse(metadata.getRequiredConfigPaths().isEmpty());
        assertTrue(metadata.getPublishedEventTypes().contains("PipelineStageCompletedEvent"));
        assertTrue(metadata.getPublishedEventTypes().contains("PipelineErrorEvent"));
        assertFalse(metadata.isAsync());
        assertEquals(10, metadata.getPriority());
    }

    @Test
    @DisplayName("Should provide access to validation strategy")
    void shouldProvideAccessToValidationStrategy() {
        // Act & Assert
        assertEquals(validationStrategy, stage.getValidationStrategy());
    }

    @Test
    @DisplayName("Should provide static helper methods")
    void shouldProvideStaticHelperMethods() {
        // Arrange
        ContextValidationResult validResult = ContextValidationResult.success("Test", 10L);
        List<String> warnings = Arrays.asList("Warning 1", "Warning 2");

        when(pipelineContext.getSharedData(ContextValidationStage.SHARED_DATA_VALIDATION_RESULT,
                ContextValidationResult.class))
                .thenReturn(validResult);
        when(pipelineContext.getSharedData(ContextValidationStage.SHARED_DATA_VALIDATION_WARNINGS,
                List.class))
                .thenReturn(warnings);

        // Act & Assert
        assertTrue(ContextValidationStage.wasLastValidationSuccessful(pipelineContext));
        assertEquals(warnings, ContextValidationStage.getValidationWarnings(pipelineContext));

        // Test with invalid result
        ContextValidationResult invalidResult = ContextValidationResult.failure(
                Collections.singletonList("Error"), "Failed", 20L);
        when(pipelineContext.getSharedData(ContextValidationStage.SHARED_DATA_VALIDATION_RESULT,
                ContextValidationResult.class))
                .thenReturn(invalidResult);

        assertFalse(ContextValidationStage.wasLastValidationSuccessful(pipelineContext));
    }

    @Test
    @DisplayName("Should require non-null validation strategy")
    void shouldRequireNonNullValidationStrategy() {
        // Act & Assert
        assertThrows(NullPointerException.class, () -> {
            new ContextValidationStage(null);
        });
    }

    @Test
    @DisplayName("Should handle missing shared data gracefully in helper methods")
    void shouldHandleMissingSharedDataGracefullyInHelperMethods() {
        // Arrange - no shared data available
        when(pipelineContext.getSharedData(any(), any())).thenReturn(null);

        // Act & Assert
        assertFalse(ContextValidationStage.wasLastValidationSuccessful(pipelineContext));
        assertNull(ContextValidationStage.getValidationWarnings(pipelineContext));
    }
}
