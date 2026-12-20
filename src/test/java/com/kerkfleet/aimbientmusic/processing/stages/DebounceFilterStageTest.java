package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.processing.context.ContextComparison;
import com.kerkfleet.aimbientmusic.processing.context.GameContext;
import com.kerkfleet.aimbientmusic.processing.context.IContextComparator;
import com.kerkfleet.aimbientmusic.processing.context.IContextComparator.ChangeMagnitude;
import com.kerkfleet.aimbientmusic.processing.context.PropertyChange;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.strategy.debouncing.DebounceStrategyManager;

/**
 * Comprehensive tests for refactored DebounceFilterStage using strategies.
 * 
 * Tests pipeline stage logic, strategy delegation, and event publishing.
 * 
 * @author KerkFleet
 */
class DebounceFilterStageTest {

    @Mock
    private IContextComparator contextComparator;

    @Mock
    private DebounceStrategyManager strategyManager;

    @Mock
    private com.kerkfleet.aimbientmusic.state.IContextStateManager contextStateManager;

    @Mock
    private IGameContext context;

    @Mock
    private PipelineContext pipelineContext;

    @Mock
    private IMusicEventBus eventBus;

    @Mock
    private ContextComparison comparison;

    private DebounceFilterStage stage;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        when(pipelineContext.getEventBus()).thenReturn(eventBus);

        // Mock context state manager to return null for first call (no previous
        // context)
        when(contextStateManager.getPreviousContext()).thenReturn(null);

        stage = new DebounceFilterStage(contextComparator, strategyManager, contextStateManager);
    }

    @Test
    @DisplayName("Should throw NullPointerException when dependencies are null")
    void shouldThrowWhenDependenciesAreNull() {
        assertThrows(NullPointerException.class, () -> {
            new DebounceFilterStage(null, strategyManager, contextStateManager);
        });

        assertThrows(NullPointerException.class, () -> {
            new DebounceFilterStage(contextComparator, null, contextStateManager);
        });

        assertThrows(NullPointerException.class, () -> {
            new DebounceFilterStage(contextComparator, strategyManager, null);
        });
    }

    @Test
    @DisplayName("Should pass first context without debouncing")
    void shouldPassFirstContext() {
        PipelineResult<IGameContext> result = stage.process(context, pipelineContext);

        assertTrue(result.shouldContinue(), "First context should pass");
        assertTrue(result.getData().isPresent());
        assertEquals(context, result.getData().get());
        verify(contextComparator, never()).compare(any(), any());
    }

    @Test
    @DisplayName("Should stop pipeline when input is null")
    void shouldStopWhenInputIsNull() {
        PipelineResult<IGameContext> result = stage.process(null, pipelineContext);

        assertFalse(result.shouldContinue());
        assertTrue(result.getMessage().isPresent());
        assertTrue(result.getMessage().get().contains("Cannot process input"));
    }

    @Test
    @DisplayName("Should stop when no changes detected")
    void shouldStopWhenNoChanges() {
        // First call to establish baseline
        stage.process(context, pipelineContext);

        // For second call, mock that there is a previous context
        IGameContext previousContext = mock(IGameContext.class);
        when(contextStateManager.getPreviousContext()).thenReturn(previousContext);

        // Set up no changes
        when(contextComparator.compare(any(), any())).thenReturn(comparison);
        when(comparison.hasChanges()).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(context, pipelineContext);

        assertTrue(result.shouldStop(), "Unchanged context should stop");
        verify(contextStateManager, org.mockito.Mockito.times(1)).updateContext(any());
    }

    @Test
    @DisplayName("Should delegate to strategy manager for debouncing")
    void shouldDelegateToStrategyManager() {
        // First call
        stage.process(context, pipelineContext);

        // For second call, mock that there is a previous context
        IGameContext previousContext = mock(IGameContext.class);
        when(contextStateManager.getPreviousContext()).thenReturn(previousContext);

        // Second call with changes
        Map<String, PropertyChange> changes = new HashMap<>();
        changes.put("biomeCategory",
                new PropertyChange("biomeCategory", "FORESTS", "DESERTS", ChangeMagnitude.MAJOR, true));

        when(contextComparator.compare(any(), any())).thenReturn(comparison);
        when(comparison.hasChanges()).thenReturn(true);
        when(comparison.getChangedPropertyNames()).thenReturn(Set.of("biomeCategory"));
        when(comparison.getPropertyChange("biomeCategory"))
                .thenReturn(java.util.Optional.of(changes.get("biomeCategory")));
        when(strategyManager.shouldAllowChange(eq("biomeCategory"), any(), any(), anyLong())).thenReturn(true);

        PipelineResult<IGameContext> result = stage.process(context, pipelineContext);

        assertTrue(result.shouldContinue(), "Allowed change should pass");
        verify(strategyManager).shouldAllowChange(eq("biomeCategory"), any(), any(), anyLong());
    }

    @Test
    @DisplayName("Should stop pipeline when all changes are debounced")
    void shouldStopWhenAllChangesDebounced() {
        // First call
        stage.process(context, pipelineContext);

        // For second call, mock that there is a previous context
        IGameContext previousContext = mock(IGameContext.class);
        when(contextStateManager.getPreviousContext()).thenReturn(previousContext);

        // Second call with debounced changes
        when(contextComparator.compare(any(), any())).thenReturn(comparison);
        when(comparison.hasChanges()).thenReturn(true);
        when(comparison.getChangedPropertyNames()).thenReturn(Set.of("biomeCategory"));
        when(strategyManager.shouldAllowChange(any(), any(), any(), anyLong())).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(context, pipelineContext);

        assertFalse(result.shouldContinue(), "Debounced changes should stop pipeline");
        assertTrue(result.getData().isPresent(), "Should still have context data");
    }

    @Test
    @DisplayName("Should pass when at least one change is allowed")
    void shouldPassWhenAtLeastOneChangeAllowed() {
        // First call
        stage.process(context, pipelineContext);

        // For second call, mock that there is a previous context
        IGameContext previousContext = mock(IGameContext.class);
        when(contextStateManager.getPreviousContext()).thenReturn(previousContext);

        // Second call with mixed changes
        PropertyChange biomeChange = new PropertyChange("biomeCategory", "FORESTS", "DESERTS",
                ChangeMagnitude.MAJOR, true);
        PropertyChange heightChange = new PropertyChange("heightBand", "LOW", "MEDIUM",
                ChangeMagnitude.MINOR, true);

        when(contextComparator.compare(any(), any())).thenReturn(comparison);
        when(comparison.hasChanges()).thenReturn(true);
        when(comparison.getChangedPropertyNames()).thenReturn(Set.of("biomeCategory", "heightBand"));
        when(comparison.getPropertyChange("biomeCategory")).thenReturn(java.util.Optional.of(biomeChange));
        when(comparison.getPropertyChange("heightBand")).thenReturn(java.util.Optional.of(heightChange));
        when(strategyManager.shouldAllowChange(eq("biomeCategory"), any(), any(), anyLong())).thenReturn(false);
        when(strategyManager.shouldAllowChange(eq("heightBand"), any(), any(), anyLong())).thenReturn(true);

        PipelineResult<IGameContext> result = stage.process(context, pipelineContext);

        assertTrue(result.shouldContinue(), "Should pass if any change is allowed");
    }

    @Test
    @DisplayName("Should publish PipelineStageCompletedEvent on success")
    void shouldPublishCompletedEvent() {
        stage.process(context, pipelineContext);

        verify(eventBus, atLeastOnce()).publish(any());
    }

    @Test
    @DisplayName("Should publish PipelineErrorEvent on exception")
    void shouldPublishErrorEventOnException() {
        // First call
        stage.process(context, pipelineContext);

        // For second call, mock that there is a previous context
        IGameContext previousContext = mock(IGameContext.class);
        when(contextStateManager.getPreviousContext()).thenReturn(previousContext);

        when(contextComparator.compare(any(), any())).thenThrow(new RuntimeException("Test exception"));

        // Second call triggers comparison
        PipelineResult<IGameContext> result = stage.process(context, pipelineContext);

        assertFalse(result.shouldContinue());
        assertTrue(result.isError());
    }

    @Test
    @DisplayName("Should reset all state correctly")
    void shouldResetAllState() {
        // Process some contexts
        stage.process(context, pipelineContext);

        // Reset
        stage.resetState();

        // Next context should be treated as first
        verify(strategyManager).resetAll();
    }

    @Test
    @DisplayName("Should have correct stage name")
    void shouldHaveCorrectStageName() {
        assertEquals("DebounceFilterStage", stage.getStageName());
    }

    @Test
    @DisplayName("Should support canProcess check")
    void shouldSupportCanProcessCheck() {
        assertTrue(stage.canProcess(context));
        assertFalse(stage.canProcess(null));
    }

    @Test
    @DisplayName("Should not support async execution")
    void shouldNotSupportAsyncExecution() {
        assertFalse(stage.supportsAsyncExecution(),
                "Debouncing requires sequential processing");
    }

    @Test
    @DisplayName("Should have correct priority")
    void shouldHaveCorrectPriority() {
        assertEquals(9, stage.getPriority(), "Should have high priority after validation");
    }

    @Test
    @DisplayName("Should set shared data correctly")
    void shouldSetSharedData() {
        stage.process(context, pipelineContext);

        verify(pipelineContext, atLeastOnce()).setSharedData(anyString(), any());
    }

    @Test
    @DisplayName("Should handle multiple sequential contexts correctly")
    void shouldHandleMultipleSequentialContexts() {
        IGameContext context2 = mock(IGameContext.class);
        IGameContext context3 = mock(IGameContext.class);

        // First context
        PipelineResult<IGameContext> result1 = stage.process(context, pipelineContext);
        assertTrue(result1.shouldContinue());

        // For second call, mock that there is a previous context
        IGameContext previousContext = mock(IGameContext.class);
        when(contextStateManager.getPreviousContext()).thenReturn(previousContext);

        // Second context - no changes
        when(contextComparator.compare(any(), any())).thenReturn(comparison);
        when(comparison.hasChanges()).thenReturn(false);
        PipelineResult<IGameContext> result2 = stage.process(context2, pipelineContext);
        assertTrue(result2.shouldStop());

        // Third context - with allowed changes
        PropertyChange dimensionChange = new PropertyChange("dimension", "OVERWORLD", "NETHER",
                ChangeMagnitude.MAJOR, true);
        when(comparison.hasChanges()).thenReturn(true);
        when(comparison.getChangedPropertyNames()).thenReturn(Set.of("dimension"));
        when(comparison.getPropertyChange("dimension")).thenReturn(java.util.Optional.of(dimensionChange));
        when(strategyManager.shouldAllowChange(any(), any(), any(), anyLong())).thenReturn(true);
        PipelineResult<IGameContext> result3 = stage.process(context3, pipelineContext);
        assertTrue(result3.shouldContinue());
    }

    @Test
    @DisplayName("Should keep the previous baseline when a change is still inside the debounce window")
    void shouldKeepPreviousBaselineWhenChangeIsDebounced() {
        stage.process(context, pipelineContext);

        IGameContext previous = GameContext.builder()
                .withBiomeCategory(BiomeCategory.FOREST)
                .withHeightBand("surface")
                .build();
        IGameContext current = GameContext.builder()
                .withBiomeCategory(BiomeCategory.DESERT)
                .withHeightBand("low")
                .build();
        when(contextStateManager.getPreviousContext()).thenReturn(previous);

        PropertyChange biomeChange = new PropertyChange("biomeCategory", BiomeCategory.FOREST,
                BiomeCategory.DESERT, ChangeMagnitude.MAJOR, true);
        when(contextComparator.compare(any(), any())).thenReturn(comparison);
        when(comparison.hasChanges()).thenReturn(true);
        when(comparison.getChangedPropertyNames()).thenReturn(Set.of("biomeCategory"));
        when(comparison.getPropertyChange("biomeCategory")).thenReturn(java.util.Optional.of(biomeChange));
        when(strategyManager.shouldAllowChange(eq("biomeCategory"), any(), any(), anyLong())).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(current, pipelineContext);

        assertTrue(result.shouldStop());
        ArgumentCaptor<IGameContext> stored = ArgumentCaptor.forClass(IGameContext.class);
        verify(contextStateManager, times(2)).updateContext(stored.capture());
        assertEquals(BiomeCategory.FOREST, stored.getAllValues().get(1).getBiomeCategory());
    }

    @Test
    @DisplayName("Should keep critical health when hysteresis has not exited")
    void shouldKeepCriticalHealthWhenHysteresisRejectsRecovery() {
        stage.process(context, pipelineContext);

        IGameContext previous = GameContext.builder()
                .withHealthLevel("critical")
                .withBiomeCategory(BiomeCategory.PLAINS)
                .build();
        IGameContext current = GameContext.builder()
                .withHealthLevel("low")
                .withBiomeCategory(BiomeCategory.PLAINS)
                .build();
        when(contextStateManager.getPreviousContext()).thenReturn(previous);

        PropertyChange healthChange = new PropertyChange("healthLevel", "critical", "low",
                ChangeMagnitude.MINOR, false);
        when(contextComparator.compare(any(), any())).thenReturn(comparison);
        when(comparison.hasChanges()).thenReturn(true);
        when(comparison.getChangedPropertyNames()).thenReturn(Set.of("healthLevel"));
        when(comparison.getPropertyChange("healthLevel")).thenReturn(java.util.Optional.of(healthChange));
        when(strategyManager.shouldAllowChange(eq("healthLevel"), any(), any(), anyLong())).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(current, pipelineContext);

        assertTrue(result.shouldStop());
        ArgumentCaptor<IGameContext> stored = ArgumentCaptor.forClass(IGameContext.class);
        verify(contextStateManager, times(2)).updateContext(stored.capture());
        assertEquals("critical", stored.getAllValues().get(1).getHealthLevel());
        verify(strategyManager).shouldAllowChange(eq("healthLevel"), any(), any(), anyLong());
    }

    @Test
    @DisplayName("Should advance health after hysteresis accepts recovery")
    void shouldAdvanceHealthAfterHysteresisAcceptsRecovery() {
        stage.process(context, pipelineContext);

        IGameContext previous = GameContext.builder()
                .withHealthLevel("critical")
                .withBiomeCategory(BiomeCategory.PLAINS)
                .build();
        IGameContext current = GameContext.builder()
                .withHealthLevel("high")
                .withBiomeCategory(BiomeCategory.PLAINS)
                .build();
        when(contextStateManager.getPreviousContext()).thenReturn(previous);

        PropertyChange healthChange = new PropertyChange("healthLevel", "critical", "high",
                ChangeMagnitude.MINOR, false);
        when(contextComparator.compare(any(), any())).thenReturn(comparison);
        when(comparison.hasChanges()).thenReturn(true);
        when(comparison.getChangedPropertyNames()).thenReturn(Set.of("healthLevel"));
        when(comparison.getPropertyChange("healthLevel")).thenReturn(java.util.Optional.of(healthChange));
        when(strategyManager.shouldAllowChange(eq("healthLevel"), any(), any(), anyLong())).thenReturn(true);

        PipelineResult<IGameContext> result = stage.process(current, pipelineContext);

        assertTrue(result.shouldStop());
        ArgumentCaptor<IGameContext> stored = ArgumentCaptor.forClass(IGameContext.class);
        verify(contextStateManager, times(2)).updateContext(stored.capture());
        assertEquals("high", stored.getAllValues().get(1).getHealthLevel());
    }
}
