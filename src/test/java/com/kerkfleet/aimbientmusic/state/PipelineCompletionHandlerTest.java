package com.kerkfleet.aimbientmusic.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.eventbus.ForgeEventBusAdapter;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;
import com.kerkfleet.aimbientmusic.foundation.events.PipelineExecutionCompletedEvent;

/**
 * Tests that completion handling treats stop, success, and error differently.
 */
class PipelineCompletionHandlerTest {

    @Mock
    private IContextStateManager contextStateManager;

    @Mock
    private IConfigurationManager configManager;

    private IMusicEventBus eventBus;
    private MusicStateManager stateManager;
    private PipelineCompletionHandler handler;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        eventBus = new ForgeEventBusAdapter();
        stateManager = new MusicStateManager(eventBus, new StateTransitionValidator(), configManager);
        handler = new PipelineCompletionHandler(stateManager, contextStateManager, configManager, eventBus);
    }

    @Test
    @DisplayName("Graceful stop does not reset context or leave monitoring")
    void gracefulStopLeavesStateAlone() {
        handler.handle(PipelineExecutionCompletedEvent.stopped("exec-1", "debounced", 4L, null));

        assertEquals(MusicState.IDLE_MONITORING, stateManager.getCurrentState());
        verify(contextStateManager, never()).resetContext();
        eventBus.shutdown();
    }

    @Test
    @DisplayName("Success while playing resets context and stays playing")
    void successWhilePlayingStaysPlaying() {
        walkToPlaying();

        handler.handle(new PipelineExecutionCompletedEvent("exec-2", 12L, "track"));

        assertEquals(MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE, stateManager.getCurrentState());
        verify(contextStateManager).resetContext();
        eventBus.shutdown();
    }

    @Test
    @DisplayName("Success while monitoring enters cooldown")
    void successWhileMonitoringEntersCooldown() {
        handler.handle(new PipelineExecutionCompletedEvent("exec-3", 8L, null));

        assertEquals(MusicState.IDLE_COOLDOWN_WAITING, stateManager.getCurrentState());
        verify(contextStateManager).resetContext();
        eventBus.shutdown();
    }

    @Test
    @DisplayName("Error still uses the error fallback")
    void errorUsesFallback() {
        handler.handle(new PipelineExecutionCompletedEvent("exec-4", "stage failed", 3L));

        assertEquals(MusicState.IDLE_COOLDOWN_WAITING, stateManager.getCurrentState());
        verify(contextStateManager).resetContext();
        eventBus.shutdown();
    }

    @Test
    @DisplayName("Disabled reset_on_success uses the music_system path and skips reset")
    void disabledSuccessResetUsesConfiguredPath() {
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.RESET_ON_SUCCESS)).thenReturn(false);

        handler.handle(new PipelineExecutionCompletedEvent("exec-5", 5L, null));

        verify(contextStateManager, never()).resetContext();
        assertEquals(MusicState.IDLE_COOLDOWN_WAITING, stateManager.getCurrentState());
        eventBus.shutdown();
    }

    @Test
    @DisplayName("Disabled reset_on_error uses the music_system path and skips reset")
    void disabledErrorResetUsesConfiguredPath() {
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.RESET_ON_ERROR)).thenReturn(false);

        handler.handle(new PipelineExecutionCompletedEvent("exec-6", "stage failed", 5L));

        verify(contextStateManager, never()).resetContext();
        assertEquals(MusicState.IDLE_COOLDOWN_WAITING, stateManager.getCurrentState());
        eventBus.shutdown();
    }

    private void walkToPlaying() {
        assertTrue(stateManager.transitionTo(MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN, "trigger"));
        assertTrue(stateManager.transitionTo(MusicState.ACTIVE_EVALUATING_ROLLING_PROBABILITY, "roll"));
        assertTrue(stateManager.transitionTo(MusicState.ACTIVE_EVALUATING_SELECTING_TRACK, "select"));
        assertTrue(stateManager.transitionTo(MusicState.ACTIVE_PROCESSING_GENERATING_TRACK, "generate"));
        assertTrue(stateManager.transitionTo(MusicState.ACTIVE_PROCESSING_PREPARING_PLAYBACK, "prepare"));
        assertTrue(stateManager.transitionTo(MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE, "play"));
    }
}
