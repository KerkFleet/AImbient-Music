package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.exceptions.ConfigurationException;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineStageCompletedEvent;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.state.IContextStateManager;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;
import com.kerkfleet.aimbientmusic.strategy.cooldown.ICooldownStrategy;
import com.kerkfleet.aimbientmusic.strategy.probability.IProbabilityStrategy;

/**
 * Tests for the playback and new-versus-reuse rolls.
 *
 * @author KerkFleet
 */
class ProbabilityRollStageTest {

    @Mock
    private IProbabilityStrategy probabilityStrategy;

    @Mock
    private ICooldownStrategy cooldownStrategy;

    @Mock
    private IContextStateManager contextStateManager;

    @Mock
    private IGameContext gameContext;

    @Mock
    private ITrigger trigger;

    @Mock
    private PipelineContext pipelineContext;

    @Mock
    private IMusicEventBus eventBus;

    @Mock
    private IMusicStateManager stateManager;

    @Mock
    private IConfigurationManager configManager;

    private ProbabilityRollStage stage;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        stage = new ProbabilityRollStage(probabilityStrategy, cooldownStrategy, contextStateManager);
        when(pipelineContext.getEventBus()).thenReturn(eventBus);
        when(pipelineContext.getStateMachine()).thenReturn(stateManager);
        when(pipelineContext.getConfigManager()).thenReturn(configManager);
        when(trigger.getType()).thenReturn(TriggerType.BIOME_CHANGE);
        when(trigger.getProbability()).thenReturn(0.5);
        when(pipelineContext.getSharedData(ProbabilityRollStage.SHARED_DATA_TRIGGER, ITrigger.class))
                .thenReturn(trigger);
        when(stateManager.getCurrentState()).thenReturn(MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN);
        when(stateManager.transitionTo(any(), any())).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.NEW_GENERATION_PROBABILITY))
                .thenReturn(0.3);
    }

    @Test
    @DisplayName("Should reject null dependencies")
    void shouldRejectNullDependencies() {
        assertThrows(NullPointerException.class,
                () -> new ProbabilityRollStage(null, cooldownStrategy, contextStateManager));
        assertThrows(NullPointerException.class,
                () -> new ProbabilityRollStage(probabilityStrategy, null, contextStateManager));
        assertThrows(NullPointerException.class,
                () -> new ProbabilityRollStage(probabilityStrategy, cooldownStrategy, null));
    }

    @Test
    @DisplayName("Should stop when no trigger was selected and skip the roll")
    void shouldStopWhenTriggerIsMissing() {
        when(pipelineContext.getSharedData(ProbabilityRollStage.SHARED_DATA_TRIGGER, ITrigger.class))
                .thenReturn(null);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        verify(probabilityStrategy, never()).rollForPlayback(anyDouble());
        verify(contextStateManager, never()).resetContext();
        verify(cooldownStrategy, never()).isCooldownIncomplete();
    }

    @Test
    @DisplayName("Should return to cooldown waiting when the play roll fails on an open clock")
    void shouldReturnToCooldownWhenPlayRollFails() {
        when(probabilityStrategy.rollForPlayback(0.5)).thenReturn(false);
        when(cooldownStrategy.isCooldownIncomplete()).thenReturn(true);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        assertEquals(ProbabilityRollStage.PLAY_ROLL_FAILED, result.getMessage().orElseThrow());
        InOrder order = inOrder(contextStateManager, probabilityStrategy, stateManager);
        order.verify(stateManager).transitionTo(
                MusicState.ACTIVE_EVALUATING_ROLLING_PROBABILITY, ProbabilityRollStage.STARTING_ROLL);
        order.verify(contextStateManager).resetContext();
        order.verify(probabilityStrategy).rollForPlayback(0.5);
        order.verify(stateManager).transitionTo(
                MusicState.IDLE_COOLDOWN_WAITING, ProbabilityRollStage.PLAY_ROLL_FAILED);
        verify(pipelineContext, never()).setSharedData(
                eq(ProbabilityRollStage.SHARED_DATA_GENERATE_NEW), any());
        verify(probabilityStrategy, never()).rollForNewGeneration(anyDouble());
    }

    @Test
    @DisplayName("Should return to monitoring when the play roll fails and the clock is complete")
    void shouldReturnToMonitoringWhenClockIsComplete() {
        when(probabilityStrategy.rollForPlayback(0.5)).thenReturn(false);
        when(cooldownStrategy.isCooldownIncomplete()).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        verify(stateManager).transitionTo(
                MusicState.IDLE_MONITORING, ProbabilityRollStage.PLAY_ROLL_FAILED);
    }

    @Test
    @DisplayName("Should store a new-track choice and move to selecting")
    void shouldContinueWhenGeneratingNewTrack() {
        when(probabilityStrategy.rollForPlayback(0.5)).thenReturn(true);
        when(probabilityStrategy.rollForNewGeneration(0.3)).thenReturn(true);
        when(stateManager.getCurrentState())
                .thenReturn(MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN)
                .thenReturn(MusicState.ACTIVE_EVALUATING_ROLLING_PROBABILITY);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        assertEquals(gameContext, result.getData().orElseThrow());
        verify(pipelineContext).setSharedData(ProbabilityRollStage.SHARED_DATA_GENERATE_NEW, Boolean.TRUE);
        verify(stateManager).transitionTo(
                MusicState.ACTIVE_EVALUATING_SELECTING_TRACK, ProbabilityRollStage.PLAY_ROLL_PASSED);
        verify(cooldownStrategy, never()).isCooldownIncomplete();
        verify(contextStateManager).resetContext();
    }

    @Test
    @DisplayName("Should store a reuse choice when the new-track roll fails")
    void shouldStoreReuseWhenGenerationRollFails() {
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.NEW_GENERATION_PROBABILITY))
                .thenReturn(0.8);
        when(probabilityStrategy.rollForPlayback(0.5)).thenReturn(true);
        when(probabilityStrategy.rollForNewGeneration(0.8)).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        verify(probabilityStrategy).rollForNewGeneration(0.8);
        verify(pipelineContext).setSharedData(ProbabilityRollStage.SHARED_DATA_GENERATE_NEW, Boolean.FALSE);
    }

    @Test
    @DisplayName("Should use the configuration default when the new-track probability is missing")
    void shouldUseDefaultGenerationProbability() {
        when(configManager.getConfig(MusicConfigDefaults.TrackSelection.NEW_GENERATION_PROBABILITY))
                .thenThrow(new ConfigurationException("missing"));
        when(probabilityStrategy.rollForPlayback(0.5)).thenReturn(true);
        when(probabilityStrategy.rollForNewGeneration(0.3)).thenReturn(false);

        stage.process(gameContext, pipelineContext);

        verify(probabilityStrategy).rollForNewGeneration(0.3);
    }

    @Test
    @DisplayName("Should publish an error when the roll throws")
    void shouldPublishErrorWhenRollThrows() {
        when(probabilityStrategy.rollForPlayback(0.5)).thenThrow(new IllegalStateException("boom"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.isError());
        assertTrue(result.getMessage().orElseThrow().contains("boom"));
        ArgumentCaptor<PipelineErrorEvent> captor = ArgumentCaptor.forClass(PipelineErrorEvent.class);
        verify(eventBus).publish(captor.capture());
        assertEquals("ProbabilityRollStage", captor.getValue().getStageName());
    }

    @Test
    @DisplayName("Should stop for a null context and ignore a null state machine on success")
    void shouldHandleNullInputAndMissingStateMachine() {
        assertFalse(stage.canProcess(null));
        assertTrue(stage.process(null, pipelineContext).shouldStop());

        when(pipelineContext.getStateMachine()).thenReturn(null);
        when(probabilityStrategy.rollForPlayback(0.5)).thenReturn(true);
        when(probabilityStrategy.rollForNewGeneration(0.3)).thenReturn(true);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        ArgumentCaptor<PipelineStageCompletedEvent> captor = ArgumentCaptor.forClass(PipelineStageCompletedEvent.class);
        verify(eventBus).publish(captor.capture());
        assertTrue(captor.getValue().isSuccessful());
        assertEquals("ProbabilityRollStage", stage.getStageName());
    }
}
