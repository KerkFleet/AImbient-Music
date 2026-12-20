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
 * Comprehensive tests for TimeWindowDebounceStrategy.
 * 
 * Tests the time window debouncing logic for rapid property changes
 * including biome, height band, combat, and dimension changes.
 * 
 * @author KerkFleet
 */
class TimeWindowDebounceStrategyTest {

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IGameContext oldContext;

    @Mock
    private IGameContext newContext;

    private TimeWindowDebounceStrategy strategy;

    TimeWindowDebounceStrategyTest() {
        initialize();
    }

    @BeforeEach
    void setUp() {
        initialize();
    }

    private void initialize() {
        MockitoAnnotations.openMocks(this);

        // Set up default configuration values
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.BIOME_WINDOW_SECONDS))
                .thenReturn(3.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.HEIGHT_BAND_WINDOW_SECONDS))
                .thenReturn(2.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.COMBAT_WINDOW_SECONDS))
                .thenReturn(5.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.DIMENSION_WINDOW_SECONDS))
                .thenReturn(10.0);

        strategy = new TimeWindowDebounceStrategy(configManager);
    }

    @Test
    @DisplayName("Should throw NullPointerException when configManager is null")
    void shouldThrowWhenConfigManagerIsNull() {
        assertThrows(NullPointerException.class, () -> {
            new TimeWindowDebounceStrategy(null);
        });
    }

    @Test
    @DisplayName("Should allow first biome change")
    void shouldAllowFirstBiomeChange() {
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("biomeCategory", oldContext, newContext, currentTime);

        assertTrue(allowed, "First biome change should be allowed");
        assertEquals(1, strategy.getTrackedPropertyCount());
    }

    @Test
    @DisplayName("Should debounce rapid biome changes within window")
    void shouldDebounceRapidBiomeChanges() {
        long startTime = System.currentTimeMillis();

        // First change - allowed
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime));

        // Second change 1 second later - debounced (window is 3 seconds)
        long secondTime = startTime + 1000;
        assertFalse(strategy.shouldAllow("biomeCategory", oldContext, newContext, secondTime),
                "Change within window should be debounced");
    }

    @Test
    @DisplayName("Should allow biome change after window expires")
    void shouldAllowBiomeChangeAfterWindow() {
        long startTime = System.currentTimeMillis();

        // First change
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime));

        // Second change 3.5 seconds later - allowed (window is 3 seconds)
        long secondTime = startTime + 3500;
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, secondTime),
                "Change after window should be allowed");
    }

    @Test
    @DisplayName("Should handle height band changes with different window")
    void shouldHandleHeightBandChanges() {
        long startTime = System.currentTimeMillis();

        // First change - allowed
        assertTrue(strategy.shouldAllow("heightBand", oldContext, newContext, startTime));

        // Second change 1 second later - debounced (window is 2 seconds)
        assertFalse(strategy.shouldAllow("heightBand", oldContext, newContext, startTime + 1000));

        // Third change 2.5 seconds later - allowed
        assertTrue(strategy.shouldAllow("heightBand", oldContext, newContext, startTime + 2500));
    }

    @Test
    @DisplayName("Should handle combat changes independently")
    void shouldHandleCombatChangesIndependently() {
        long startTime = System.currentTimeMillis();

        // Biome change
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime));

        // Combat change immediately after - should be allowed (different property)
        assertTrue(strategy.shouldAllow("inCombat", oldContext, newContext, startTime + 100),
                "Different property changes should be independent");

        assertEquals(2, strategy.getTrackedPropertyCount(), "Should track both properties");
    }

    @Test
    @DisplayName("Should handle dimension changes with longest window")
    void shouldHandleDimensionChanges() {
        long startTime = System.currentTimeMillis();

        assertTrue(strategy.shouldAllow("dimension", oldContext, newContext, startTime));
        assertFalse(strategy.shouldAllow("dimension", oldContext, newContext, startTime + 5000),
                "Should debounce within 10 second window");
        assertTrue(strategy.shouldAllow("dimension", oldContext, newContext, startTime + 10100),
                "Should allow after 10 second window");
    }

    @Test
    @DisplayName("Should return true for unsupported properties")
    void shouldAllowUnsupportedProperties() {
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("unknownProperty", oldContext, newContext, currentTime);

        assertTrue(allowed, "Unsupported properties should be allowed by default");
    }

    @Test
    @DisplayName("Should correctly identify supported properties")
    void shouldIdentifySupportedProperties() {
        assertTrue(strategy.canHandle("biomeCategory"));
        assertTrue(strategy.canHandle("heightBand"));
        assertTrue(strategy.canHandle("inCombat"));
        assertTrue(strategy.canHandle("dimension"));
        assertTrue(strategy.canHandle("weather"));
        assertTrue(strategy.canHandle("timeOfDay"));
        assertFalse(strategy.canHandle("healthLevel"));
        assertFalse(strategy.canHandle("nearbyStructure"));
    }

    @Test
    @DisplayName("Should reset all tracked state")
    void shouldResetAllTrackedState() {
        long startTime = System.currentTimeMillis();

        // Track several properties
        strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime);
        strategy.shouldAllow("heightBand", oldContext, newContext, startTime);
        strategy.shouldAllow("inCombat", oldContext, newContext, startTime);

        assertEquals(3, strategy.getTrackedPropertyCount());

        // Reset
        strategy.reset();

        assertEquals(0, strategy.getTrackedPropertyCount(), "All state should be cleared");

        // After reset, should allow immediately
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime + 100),
                "After reset, changes should be allowed immediately");
    }

    @Test
    @DisplayName("Should have correct strategy name")
    void shouldHaveCorrectStrategyName() {
        assertEquals("TimeWindowDebounceStrategy", strategy.getStrategyName());
    }

    @Test
    @DisplayName("Should have meaningful description")
    void shouldHaveMeaningfulDescription() {
        assertNotNull(strategy.getDescription());
        assertFalse(strategy.getDescription().isEmpty());
    }

    @Test
    @DisplayName("Should handle edge case of exact window boundary")
    void shouldHandleExactWindowBoundary() {
        long startTime = System.currentTimeMillis();

        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime));

        // Exactly 3 seconds later (window boundary)
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime + 3000),
                "Change at exact window boundary should be allowed");
    }

    @Test
    @DisplayName("Should handle multiple properties in rapid succession")
    void shouldHandleMultiplePropertiesRapidly() {
        long startTime = System.currentTimeMillis();

        // All different properties - all should be allowed
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime));
        assertTrue(strategy.shouldAllow("heightBand", oldContext, newContext, startTime + 10));
        assertTrue(strategy.shouldAllow("inCombat", oldContext, newContext, startTime + 20));
        assertTrue(strategy.shouldAllow("dimension", oldContext, newContext, startTime + 30));

        assertEquals(4, strategy.getTrackedPropertyCount());
    }

    @Test
    @DisplayName("Should debounce weather and time of day inside the default window")
    void shouldDebounceWeatherAndTimeOfDay() {
        long startTime = 5_000L;

        assertTrue(strategy.shouldAllow("weather", oldContext, newContext, startTime));
        assertFalse(strategy.shouldAllow("weather", oldContext, newContext, startTime + 1_000));
        assertTrue(strategy.shouldAllow("weather", oldContext, newContext, startTime + 30_000));

        assertTrue(strategy.shouldAllow("timeOfDay", oldContext, newContext, startTime));
        assertFalse(strategy.shouldAllow("timeOfDay", oldContext, newContext, startTime + 1_000));
        assertTrue(strategy.shouldAllow("timeOfDay", oldContext, newContext, startTime + 30_000));
    }

    @Test
    @DisplayName("Should debounce dimension changes for the configured 30 second window")
    void shouldDebounceDimensionForThirtySeconds() {
        when(configManager.getConfig(MusicConfigDefaults.Triggers.DIMENSION_CHANGE_DEBOUNCE_ENABLED))
                .thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.DIMENSION_WINDOW_SECONDS))
                .thenReturn(30.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.DIMENSION_MIN_TIME_BETWEEN_TRIGGERS))
                .thenReturn(5.0);

        long startTime = 10_000L;
        assertTrue(strategy.shouldAllow("dimension", oldContext, newContext, startTime));
        assertFalse(strategy.shouldAllow("dimension", oldContext, newContext, startTime + 5_000L),
                "min_time_between_triggers is not the window the strategy reads");
        assertFalse(strategy.shouldAllow("dimension", oldContext, newContext, startTime + 29_000L));
        assertTrue(strategy.shouldAllow("dimension", oldContext, newContext, startTime + 30_000L));
        assertEquals(Boolean.TRUE, MusicConfigDefaults.Triggers.DIMENSION_CHANGE_DEBOUNCE_ENABLED.getDefaultValue());
    }

    @Test
    @DisplayName("Should skip the window when debounce is explicitly disabled")
    void shouldSkipWindowWhenDebounceDisabled() {
        when(configManager.getConfig(MusicConfigDefaults.Triggers.DIMENSION_CHANGE_DEBOUNCE_ENABLED))
                .thenReturn(false);
        when(configManager.getConfig(MusicConfigDefaults.Triggers.BIOME_CHANGE_DEBOUNCE_ENABLED))
                .thenReturn(false);

        long startTime = 1_000L;
        assertTrue(strategy.shouldAllow("dimension", oldContext, newContext, startTime));
        assertTrue(strategy.shouldAllow("dimension", oldContext, newContext, startTime + 100));
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime));
        assertTrue(strategy.shouldAllow("biomeCategory", oldContext, newContext, startTime + 100));
        assertEquals(0, strategy.getTrackedPropertyCount());
    }
}
