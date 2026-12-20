package com.kerkfleet.aimbientmusic.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.eventbus.IMusicEventBus;

/**
 * The live state managers must read the music_system YAML prefix.
 * A missing preemption value uses the default, which is on.
 */
class StateConfigPathTest {

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IMusicEventBus eventBus;

    private MusicStateManager stateManager;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        stateManager = new MusicStateManager(eventBus, new StateTransitionValidator(), configManager);
        assertTrue(stateManager.transitionTo(MusicState.IDLE_COOLDOWN_WAITING, "parked after success"));
    }

    @Test
    @DisplayName("Should allow preemption from cooldown when the YAML value is missing")
    void shouldAllowPreemptionWhenValueIsMissing() {
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION)).thenReturn(null);

        assertTrue(stateManager.canProcessTrigger());
    }

    @Test
    @DisplayName("Should allow preemption from cooldown when the YAML value is true")
    void shouldAllowPreemptionWhenConfiguredOn() {
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION)).thenReturn(true);

        assertTrue(stateManager.canProcessTrigger());
    }

    @Test
    @DisplayName("Should refuse preemption from cooldown when the YAML value is false")
    void shouldRefusePreemptionWhenConfiguredOff() {
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION)).thenReturn(false);

        assertFalse(stateManager.canProcessTrigger());
    }

    @Test
    @DisplayName("Should allow preemption when the lookup throws")
    void shouldAllowPreemptionWhenLookupThrows() {
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.ALLOW_PREEMPTION))
                .thenThrow(new IllegalStateException("missing"));

        assertTrue(stateManager.canProcessTrigger());
    }

    @Test
    @DisplayName("Should read context history size from the music_system path")
    void shouldReadContextHistorySizeFromMusicSystemPath() {
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.CONTEXT_HISTORY_SIZE)).thenReturn(4);
        ContextStateManager contextStateManager = new ContextStateManager(configManager);

        assertEquals(4, contextStateManager.getMaxHistorySize());
    }

    @Test
    @DisplayName("Should use the history-size default when the value is missing")
    void shouldUseHistorySizeDefaultWhenMissing() {
        when(configManager.getConfig(MusicConfigDefaults.StateManagement.CONTEXT_HISTORY_SIZE)).thenReturn(null);
        ContextStateManager contextStateManager = new ContextStateManager(configManager);

        assertEquals(10, contextStateManager.getMaxHistorySize());
    }
}
