package com.kerkfleet.aimbientmusic.processing.stages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineErrorEvent;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineContext;
import com.kerkfleet.aimbientmusic.processing.pipeline.PipelineResult;
import com.kerkfleet.aimbientmusic.state.IMusicStateManager;
import com.kerkfleet.aimbientmusic.state.MusicState;
import com.kerkfleet.aimbientmusic.state.MusicStateManager;
import com.kerkfleet.aimbientmusic.state.StateTransitionValidator;
import com.kerkfleet.aimbientmusic.strategy.cooldown.ICooldownStrategy;

/**
 * Unit tests for cooldown and preemption gating.
 *
 * @author KerkFleet
 */
class CooldownCheckStageTest {

    private CooldownCheckStage stage;

    @Mock
    private ICooldownStrategy cooldown;

    @Mock
    private IGameContext gameContext;

    @Mock
    private PipelineContext pipelineContext;

    @Mock
    private IMusicEventBus eventBus;

    @Mock
    private IMusicStateManager stateManager;

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private ITrigger trigger;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        stage = new CooldownCheckStage(cooldown);
        when(pipelineContext.getEventBus()).thenReturn(eventBus);
        when(pipelineContext.getStateMachine()).thenReturn(stateManager);
        when(pipelineContext.getConfigManager()).thenReturn(configManager);
        when(pipelineContext.getSharedData(CooldownCheckStage.SHARED_DATA_SELECTED_TRIGGER, ITrigger.class))
                .thenReturn(trigger);
        when(stateManager.getCurrentState()).thenReturn(MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN);
        when(stateManager.transitionTo(any(MusicState.class), anyString())).thenReturn(true);
        when(trigger.getDescription()).thenReturn("biome changed");
        when(trigger.isPreemptive()).thenReturn(false);
        when(cooldown.getRemainingMillis(anyLong())).thenReturn(30_000L);
    }

    @Test
    @DisplayName("Should continue when the cooldown is complete without recording a window")
    void shouldContinueWhenCooldownIsComplete() {
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(true);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        assertEquals(gameContext, result.getData().orElse(null));
        verify(pipelineContext).setSharedData(CooldownCheckStage.SHARED_DATA_COMPLETE, Boolean.TRUE);
        verify(pipelineContext).setSharedData(CooldownCheckStage.SHARED_DATA_PREEMPTED, Boolean.FALSE);
        verify(pipelineContext).setSharedData(CooldownCheckStage.SHARED_DATA_REMAINING_MILLIS, 0L);
        verify(stateManager, never()).transitionTo(any(MusicState.class), anyString());
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should stop and restore cooldown for a non-preemptive trigger")
    void shouldRestoreCooldownWhenBlocked() {
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        assertEquals(CooldownCheckStage.BLOCKED_REASON, result.getMessage().orElse(null));
        verify(stateManager).transitionTo(
                MusicState.IDLE_COOLDOWN_WAITING, CooldownCheckStage.BLOCKED_REASON);
        verify(pipelineContext).setSharedData(CooldownCheckStage.SHARED_DATA_COMPLETE, Boolean.FALSE);
        verify(pipelineContext).setSharedData(CooldownCheckStage.SHARED_DATA_REMAINING_MILLIS, 30_000L);
        verify(pipelineContext).setSharedData(CooldownCheckStage.SHARED_DATA_REMAINING_SECONDS, 30L);
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should continue a preemptive trigger without recording a window")
    void shouldContinuePreemptiveTrigger() {
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);
        when(trigger.isPreemptive()).thenReturn(true);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        assertTrue(result.getMessage().orElse("").contains("preemptive"));
        verify(pipelineContext).setSharedData(CooldownCheckStage.SHARED_DATA_PREEMPTED, Boolean.TRUE);
        verify(stateManager, never()).transitionTo(any(MusicState.class), anyString());
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should block a preemptive trigger when preemption is disabled")
    void shouldBlockPreemptionWhenDisabled() {
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);
        when(trigger.isPreemptive()).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION)).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        verify(stateManager).transitionTo(
                MusicState.IDLE_COOLDOWN_WAITING, CooldownCheckStage.BLOCKED_REASON);
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should allow preemption when the configuration value is missing")
    void shouldAllowPreemptionWhenConfigIsMissing() {
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);
        when(trigger.isPreemptive()).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION)).thenReturn(null);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
        verify(stateManager, never()).transitionTo(any(MusicState.class), anyString());
    }

    @Test
    @DisplayName("Should allow preemption when reading configuration throws")
    void shouldAllowPreemptionWhenConfigThrows() {
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);
        when(trigger.isPreemptive()).thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION))
                .thenThrow(new IllegalStateException("missing"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldContinue());
    }

    @Test
    @DisplayName("Should restore cooldown when the trigger is missing and the window is active")
    void shouldRestoreCooldownWhenTriggerIsMissing() {
        when(pipelineContext.getSharedData(CooldownCheckStage.SHARED_DATA_SELECTED_TRIGGER, ITrigger.class))
                .thenReturn(null);
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        verify(stateManager).transitionTo(
                MusicState.IDLE_COOLDOWN_WAITING, CooldownCheckStage.MISSING_TRIGGER_COOLDOWN_REASON);
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should return to monitoring when the trigger is missing and the clock is clear")
    void shouldReturnToMonitoringWhenTriggerIsMissingAndClockIsClear() {
        when(pipelineContext.getSharedData(CooldownCheckStage.SHARED_DATA_SELECTED_TRIGGER, ITrigger.class))
                .thenReturn(null);
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(true);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        verify(stateManager).transitionTo(
                MusicState.IDLE_MONITORING, CooldownCheckStage.MISSING_TRIGGER_MONITORING_REASON);
    }

    @Test
    @DisplayName("Should leave a playing state unchanged when blocked")
    void shouldLeavePlayingStateUnchanged() {
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);
        when(stateManager.getCurrentState()).thenReturn(MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        verify(stateManager, never()).transitionTo(any(MusicState.class), anyString());
    }

    @Test
    @DisplayName("Should still stop when the state machine is missing")
    void shouldStopWhenStateMachineIsMissing() {
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);
        when(pipelineContext.getStateMachine()).thenReturn(null);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should restore cooldown from checking-cooldown on a real state machine")
    void shouldRestoreCooldownOnRealStateMachine() {
        IMusicEventBus bus = org.mockito.Mockito.mock(IMusicEventBus.class);
        IConfigurationManager config = org.mockito.Mockito.mock(IConfigurationManager.class);
        MusicStateManager manager = new MusicStateManager(bus, new StateTransitionValidator(), config);
        assertTrue(manager.transitionTo(
                MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN, "trigger detected"));
        when(pipelineContext.getStateMachine()).thenReturn(manager);
        when(pipelineContext.getEventBus()).thenReturn(bus);
        when(cooldown.isCooldownComplete(anyLong())).thenReturn(false);
        when(trigger.isPreemptive()).thenReturn(false);

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.shouldStop());
        assertEquals(MusicState.IDLE_COOLDOWN_WAITING, manager.getCurrentState());
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should stop when the input is null")
    void shouldStopWhenInputIsNull() {
        PipelineResult<IGameContext> result = stage.process(null, pipelineContext);

        assertTrue(result.shouldStop());
        assertFalse(stage.canProcess(null));
        verify(cooldown, never()).isCooldownComplete(anyLong());
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should reject null dependencies")
    void shouldRejectNullDependencies() {
        assertThrows(NullPointerException.class, () -> new CooldownCheckStage(null));
        assertThrows(NullPointerException.class, () -> stage.process(gameContext, null));
    }

    @Test
    @DisplayName("Should publish an error when the cooldown strategy fails")
    void shouldPublishErrorWhenStrategyFails() {
        when(cooldown.isCooldownComplete(anyLong())).thenThrow(new IllegalStateException("clock"));

        PipelineResult<IGameContext> result = stage.process(gameContext, pipelineContext);

        assertTrue(result.isError());
        assertTrue(result.getMessage().orElse("").contains("Processing failed"));
        ArgumentCaptor<PipelineErrorEvent> captor = ArgumentCaptor.forClass(PipelineErrorEvent.class);
        verify(eventBus).publish(captor.capture());
        assertEquals("CooldownCheckStage", captor.getValue().getStageName());
        verifyNeverRecords();
    }

    @Test
    @DisplayName("Should describe itself as the cooldown check")
    void shouldDescribeItself() {
        assertEquals("CooldownCheckStage", stage.getStageName());
        assertEquals(50, stage.getPriority());
        assertFalse(stage.supportsAsyncExecution());
        assertEquals(cooldown, stage.getCooldownStrategy());
        assertTrue(stage.getMetadata().getRequiredConfigPaths()
                .contains(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION.getPath()));
    }

    private void verifyNeverRecords() {
        verify(cooldown, never()).recordSuccessfulPlay(anyLong());
        verify(cooldown, never()).recordSuccessfulPlay(anyLong(), anyBoolean());
    }
}
