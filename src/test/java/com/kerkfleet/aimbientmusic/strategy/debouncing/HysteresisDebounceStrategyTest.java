package com.kerkfleet.aimbientmusic.strategy.debouncing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Comprehensive tests for HysteresisDebounceStrategy.
 * 
 * Tests hysteresis logic for continuous values near thresholds,
 * specifically health state transitions.
 * 
 * @author KerkFleet
 */
class HysteresisDebounceStrategyTest {

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IGameContext oldContext;

    @Mock
    private IGameContext newContext;

    private HysteresisDebounceStrategy strategy;

    HysteresisDebounceStrategyTest() {
        initialize();
    }

    @BeforeEach
    void setUp() {
        initialize();
    }

    private void initialize() {
        MockitoAnnotations.openMocks(this);

        // Set up default configuration values
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.HEALTH_MIN_STATE_DURATION_SECONDS))
                .thenReturn(2.0);
        when(oldContext.getHealthFraction()).thenReturn(null);
        when(newContext.getHealthFraction()).thenReturn(null);

        strategy = new HysteresisDebounceStrategy(configManager);
    }

    @Test
    @DisplayName("Should throw NullPointerException when configManager is null")
    void shouldThrowWhenConfigManagerIsNull() {
        assertThrows(NullPointerException.class, () -> {
            new HysteresisDebounceStrategy(null);
        });
    }

    @Test
    @DisplayName("Should allow first context with normal health")
    void shouldAllowFirstContextWithNormalHealth() {
        when(newContext.getHealthLevel()).thenReturn("normal");
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("healthLevel", null, newContext, currentTime);

        assertTrue(allowed, "First context should be allowed");
        assertFalse(strategy.isInCriticalHealthState(), "Should not be in critical state");
    }

    @Test
    @DisplayName("Should allow first context with critical health")
    void shouldAllowFirstContextWithCriticalHealth() {
        when(newContext.getHealthLevel()).thenReturn("critical");
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("healthLevel", null, newContext, currentTime);

        assertTrue(allowed, "First context should be allowed");
        assertTrue(strategy.isInCriticalHealthState(), "Should be in critical state");
    }

    @Test
    @DisplayName("Should allow transition to critical health after minimum duration")
    void shouldAllowTransitionToCriticalHealth() {
        long startTime = System.currentTimeMillis();

        // Start with normal health
        when(oldContext.getHealthLevel()).thenReturn("normal");
        when(newContext.getHealthLevel()).thenReturn("normal");
        strategy.shouldAllow("healthLevel", null, newContext, startTime);

        // Try to transition to critical before minimum duration - debounced
        when(newContext.getHealthLevel()).thenReturn("critical");
        assertFalse(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 1000),
                "Should debounce transition before minimum duration");

        // Transition after minimum duration - allowed
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 2100),
                "Should allow transition after minimum duration");
        assertTrue(strategy.isInCriticalHealthState());
    }

    @Test
    @DisplayName("Should allow transition from critical to normal after minimum duration")
    void shouldAllowTransitionFromCriticalToNormal() {
        long startTime = System.currentTimeMillis();

        // Start with critical health
        when(newContext.getHealthLevel()).thenReturn("critical");
        strategy.shouldAllow("healthLevel", null, newContext, startTime);
        assertTrue(strategy.isInCriticalHealthState());

        // Try to transition before minimum duration - debounced
        when(oldContext.getHealthLevel()).thenReturn("critical");
        when(newContext.getHealthLevel()).thenReturn("normal");
        assertFalse(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 1000),
                "Should debounce transition before minimum duration");

        // Transition after minimum duration - allowed
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 2100),
                "Should allow transition after minimum duration");
        assertFalse(strategy.isInCriticalHealthState());
    }

    @Test
    @DisplayName("Should prevent flickering near threshold")
    void shouldPreventFlickeringNearThreshold() {
        long startTime = System.currentTimeMillis();

        // Start in normal health
        when(newContext.getHealthLevel()).thenReturn("normal");
        strategy.shouldAllow("healthLevel", null, newContext, startTime);

        // Rapid transitions - all should be debounced except after duration
        when(oldContext.getHealthLevel()).thenReturn("normal");
        when(newContext.getHealthLevel()).thenReturn("critical");

        assertFalse(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 500));
        assertFalse(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 1000));
        assertFalse(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 1500));

        // Only after minimum duration
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 2100));
    }

    @Test
    @DisplayName("Should correctly identify supported properties")
    void shouldIdentifySupportedProperties() {
        assertTrue(strategy.canHandle("healthLevel"));
        assertFalse(strategy.canHandle("biomeCategory"));
        assertFalse(strategy.canHandle("heightBand"));
        assertFalse(strategy.canHandle("nearbyStructure"));
    }

    @Test
    @DisplayName("Should return true for unsupported properties")
    void shouldAllowUnsupportedProperties() {
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("unknownProperty", oldContext, newContext, currentTime);

        assertTrue(allowed, "Unsupported properties should be allowed by default");
    }

    @Test
    @DisplayName("Should reset all state")
    void shouldResetAllState() {
        long startTime = System.currentTimeMillis();

        // Set up critical health state
        when(newContext.getHealthLevel()).thenReturn("critical");
        strategy.shouldAllow("healthLevel", null, newContext, startTime);
        assertTrue(strategy.isInCriticalHealthState());

        // Reset
        strategy.reset();

        assertFalse(strategy.isInCriticalHealthState(), "Critical state should be reset");
        assertEquals(0, strategy.getLastHealthStateChangeTime(), "Timestamp should be reset");
    }

    @Test
    @DisplayName("Should have correct strategy name")
    void shouldHaveCorrectStrategyName() {
        assertEquals("HysteresisDebounceStrategy", strategy.getStrategyName());
    }

    @Test
    @DisplayName("Should have meaningful description")
    void shouldHaveMeaningfulDescription() {
        assertNotNull(strategy.getDescription());
        assertFalse(strategy.getDescription().isEmpty());
    }

    @Test
    @DisplayName("Should handle no state change correctly")
    void shouldHandleNoStateChange() {
        long startTime = System.currentTimeMillis();

        // Start in normal health
        when(newContext.getHealthLevel()).thenReturn("normal");
        strategy.shouldAllow("healthLevel", null, newContext, startTime);

        // An unchanged non-critical label is not a suppressed sample.
        when(oldContext.getHealthLevel()).thenReturn("normal");
        when(newContext.getHealthLevel()).thenReturn("normal");
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 5000),
                "A label outside the critical band should not be held");
    }

    @Test
    @DisplayName("Should track last state change time")
    void shouldTrackLastStateChangeTime() {
        long startTime = System.currentTimeMillis();

        when(newContext.getHealthLevel()).thenReturn("normal");
        strategy.shouldAllow("healthLevel", null, newContext, startTime);

        long timeAfterFirstChange = strategy.getLastHealthStateChangeTime();
        assertTrue(timeAfterFirstChange >= startTime);

        // Trigger another state change
        when(oldContext.getHealthLevel()).thenReturn("normal");
        when(newContext.getHealthLevel()).thenReturn("critical");
        strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 3000);

        long timeAfterSecondChange = strategy.getLastHealthStateChangeTime();
        assertTrue(timeAfterSecondChange > timeAfterFirstChange);
    }

    @Test
    @DisplayName("Should handle case-insensitive health level strings")
    void shouldHandleCaseInsensitiveHealthLevel() {
        long startTime = System.currentTimeMillis();

        when(newContext.getHealthLevel()).thenReturn("CRITICAL");
        strategy.shouldAllow("healthLevel", null, newContext, startTime);

        assertTrue(strategy.isInCriticalHealthState(), "Should recognize uppercase CRITICAL");

        when(oldContext.getHealthLevel()).thenReturn("CRITICAL");
        when(newContext.getHealthLevel()).thenReturn("Normal");
        strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 3000);

        assertFalse(strategy.isInCriticalHealthState(), "Should recognize mixed-case Normal");
    }

    @Test
    @DisplayName("Should allow rapid health changes when debounce is disabled")
    void shouldAllowRapidHealthChangesWhenDebounceDisabled() {
        when(configManager.getConfig(MusicConfigDefaults.Triggers.CRITICAL_HEALTH_DEBOUNCE_ENABLED))
                .thenReturn(false);
        when(oldContext.getHealthLevel()).thenReturn("high");
        when(newContext.getHealthLevel()).thenReturn("critical");
        long startTime = 2_000L;

        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime));
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 100));
        assertFalse(strategy.isInCriticalHealthState());
    }

    @Test
    @DisplayName("Should keep critical health when the label is still below the exit threshold")
    void shouldNotExitCriticalUntilExitThreshold() {
        long startTime = 10_000L;
        when(newContext.getHealthLevel()).thenReturn("critical");
        when(newContext.getHealthFraction()).thenReturn(0.20d);
        strategy.shouldAllow("healthLevel", null, newContext, startTime);
        assertTrue(strategy.isInCriticalHealthState());

        when(oldContext.getHealthLevel()).thenReturn("critical");
        when(newContext.getHealthLevel()).thenReturn("low");
        when(newContext.getHealthFraction()).thenReturn(0.40d);
        assertFalse(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 5_000L));
        assertTrue(strategy.isInCriticalHealthState());

        // 5.5 hearts on a 10-heart bar is the medium band, still under the 60% exit.
        when(newContext.getHealthLevel()).thenReturn("medium");
        when(newContext.getHealthFraction()).thenReturn(0.55d);
        assertFalse(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 5_000L));
        assertTrue(strategy.isInCriticalHealthState());

        when(newContext.getHealthFraction()).thenReturn(0.60d);
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 5_000L));
        assertFalse(strategy.isInCriticalHealthState());
    }

    @Test
    @DisplayName("Should not enter critical health at exactly the enter threshold")
    void shouldNotEnterCriticalHealthAtExactThreshold() {
        when(newContext.getHealthLevel()).thenReturn("critical");
        when(newContext.getHealthFraction()).thenReturn(0.30d);

        assertTrue(strategy.shouldAllow("healthLevel", null, newContext, 1_000L));
        assertFalse(strategy.isInCriticalHealthState());
    }

    @Test
    @DisplayName("Should enter critical health only below the enter threshold")
    void shouldEnterCriticalHealthBelowThreshold() {
        when(newContext.getHealthLevel()).thenReturn("low");
        when(newContext.getHealthFraction()).thenReturn(0.299d);

        assertTrue(strategy.shouldAllow("healthLevel", null, newContext, 1_000L));
        assertTrue(strategy.isInCriticalHealthState());
    }

    @Test
    @DisplayName("Should stay latched until the configured exit percentage")
    void shouldStayLatchedUntilConfiguredExit() {
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.HEALTH_EXIT_THRESHOLD)).thenReturn(0.70d);
        long startTime = 30_000L;
        when(newContext.getHealthLevel()).thenReturn("critical");
        when(newContext.getHealthFraction()).thenReturn(0.20d);
        assertTrue(strategy.shouldAllow("healthLevel", null, newContext, startTime));
        assertTrue(strategy.isInCriticalHealthState());

        when(oldContext.getHealthLevel()).thenReturn("critical");
        when(newContext.getHealthLevel()).thenReturn("medium");
        when(newContext.getHealthFraction()).thenReturn(0.60d);
        assertFalse(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 3_000L));
        assertTrue(strategy.isInCriticalHealthState());

        when(newContext.getHealthFraction()).thenReturn(0.70d);
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 3_000L));
        assertFalse(strategy.isInCriticalHealthState());
    }

    @Test
    @DisplayName("Should allow another critical episode after recovery past the exit threshold")
    void shouldAllowAnotherCriticalEpisodeAfterRecovery() {
        long startTime = 20_000L;
        when(newContext.getHealthLevel()).thenReturn("critical");
        assertTrue(strategy.shouldAllow("healthLevel", null, newContext, startTime));
        assertTrue(strategy.isInCriticalHealthState());

        when(oldContext.getHealthLevel()).thenReturn("critical");
        when(newContext.getHealthLevel()).thenReturn("high");
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 3_000L));
        assertFalse(strategy.isInCriticalHealthState());

        when(oldContext.getHealthLevel()).thenReturn("high");
        when(newContext.getHealthLevel()).thenReturn("critical");
        assertTrue(strategy.shouldAllow("healthLevel", oldContext, newContext, startTime + 6_000L));
        assertTrue(strategy.isInCriticalHealthState());
    }
}
