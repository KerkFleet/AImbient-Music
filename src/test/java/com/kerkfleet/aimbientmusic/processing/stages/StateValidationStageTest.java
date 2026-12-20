package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;

/**
 * Unit tests for the state gate.
 *
 * @author KerkFleet
 */
class StateValidationStageTest {

    private StateValidationStage stage;

    @Mock
    private IGameContext gameContext;

    @Mock
    private PipelineContext pipelineContext;

    @Mock
    private IMusicEventBus eventBus;

    @Mock
    private IMusicStateManager stateManager;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        stage = new StateValidationStage();
        when(pipelineContext.getEventBus()).thenReturn(eventBus);
        when(pipelineContext.getStateMachine()).thenReturn(stateManager);
    }

    @Test
    @DisplayName("Should allow monitoring, cooldown waiting, and checking cooldown")
    void shouldAllowIdleAndCheckingCooldown() {
        assertContinues(MusicState.IDLE_MONITORING);
        assertContinues(MusicState.IDLE_COOLDOWN_WAITING);
        assertContinues(MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN);
    }

    @Test
    @DisplayName("Should refuse playing, processing, and later evaluation")
    void shouldRefusePlayingAndInProgressWork() {
        assertStops(MusicState.ACTIVE_EVALUATING_ROLLING_PROBABILITY);
        assertStops(MusicState.ACTIVE_EVALUATING_SELECTING_TRACK);
        assertStops(MusicState.ACTIVE_PROCESSING_GENERATING_TRACK);
        assertStops(MusicState.ACTIVE_PROCESSING_LOADING_TRACK);
        assertStops(MusicState.ACTIVE_PROCESSING_PREPARING_PLAYBACK);
        assertStops(MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE);
        assertStops(MusicState.ACTIVE_PLAYING_TRANSITIONING);
    }

    @Test
    @DisplayName("Should cover every music state exactly once")
    void shouldClassifyEveryState() {
        for (MusicState state : MusicState.values()) {
            if (StateValidationStage.isStateAllowed(state)) {
                assertContinues(state);
            } else {
                assertStops(state);
            }
        }
        verify(stateManager, never()).transitionTo(any(MusicState.class), anyString());
    }

    @Test
    @DisplayName("Should stop when the state machine is missing")
    void shouldStopWhenStateMachineIsMissing() {
        when(pipelineContext.getStateMachine()).thenReturn(null);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        assertTrue(result.getMessage().orElse("").contains("not available"));
        verify(pipelineContext).setSharedData(StateValidationStage.SHARED_DATA_ALLOWED, Boolean.FALSE);
    }

    @Test
    @DisplayName("Should stop when the current state is null")
    void shouldStopWhenCurrentStateIsNull() {
        when(stateManager.getCurrentState()).thenReturn(null);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        assertTrue(result.getMessage().orElse("").contains("does not allow"));
    }

    @Test
    @DisplayName("Should stop when the input is null")
    void shouldStopWhenInputIsNull() {
        PipelineResult<IGameContext> result = stage.process(null, pipelineContext);

        assertTrue(result.shouldStop());
        assertFalse(stage.canProcess(null));
        assertTrue(stage.canProcess(gameContext));
        verify(eventBus, never()).publish(any());
    }

    @Test
    @DisplayName("Should reject a null pipeline context")
    void shouldRejectNullContext() {
        assertThrows(NullPointerException.class, () -> stage.process(gameContext, null));
    }

    @Test
    @DisplayName("Should publish an error when the state query fails")
    void shouldPublishErrorWhenStateQueryFails() {
        when(stateManager.getCurrentState()).thenThrow(new IllegalStateException("boom"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.isError());
        assertTrue(result.getMessage().orElse("").contains("Processing failed"));
        ArgumentCaptor<PipelineErrorEvent> captor = ArgumentCaptor.forClass(PipelineErrorEvent.class);
        verify(eventBus).publish(captor.capture());
        assertEquals("StateValidationStage", captor.getValue().getStageName());
    }

    @Test
    @DisplayName("Should describe itself as the state gate")
    void shouldDescribeItself() {
        assertEquals("StateValidationStage", stage.getStageName());
        assertEquals(40, stage.getPriority());
        assertFalse(stage.supportsAsyncExecution());
        assertEquals("StateValidationStage", stage.getMetadata().getName());
        assertFalse(stage.getMetadata().isAsync());
    }

    private void assertContinues(MusicState state) {
        clearInvocations(pipelineContext, eventBus);
        when(stateManager.getCurrentState()).thenReturn(state);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue(), state.toString());
        assertEquals(gameContext, result.getData().orElse(null));
        verify(pipelineContext).setSharedData(StateValidationStage.SHARED_DATA_ALLOWED, Boolean.TRUE);
        verify(pipelineContext).setSharedData(StateValidationStage.SHARED_DATA_CURRENT_STATE, state.toString());
    }

    private void assertStops(MusicState state) {
        clearInvocations(pipelineContext, eventBus);
        when(stateManager.getCurrentState()).thenReturn(state);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop(), state.toString());
        assertTrue(result.getMessage().orElse("").contains(state.toString()));
        verify(pipelineContext).setSharedData(StateValidationStage.SHARED_DATA_ALLOWED, Boolean.FALSE);
        verify(pipelineContext).setSharedData(StateValidationStage.SHARED_DATA_CURRENT_STATE, state.toString());

        ArgumentCaptor<PipelineStageCompletedEvent> captor = ArgumentCaptor.forClass(PipelineStageCompletedEvent.class);
        verify(eventBus, org.mockito.Mockito.atLeastOnce()).publish(captor.capture());
        assertTrue(captor.getAllValues().stream()
                .filter(PipelineStageCompletedEvent.class::isInstance)
                .map(PipelineStageCompletedEvent.class::cast)
                .anyMatch(event -> !event.isSuccessful() && event.getStageName().equals("StateValidationStage")));
    }
}
