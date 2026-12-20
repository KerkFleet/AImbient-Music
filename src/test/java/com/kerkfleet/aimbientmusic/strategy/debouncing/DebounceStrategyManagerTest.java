package com.kerkfleet.aimbientmusic.strategy.debouncing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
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
 * Comprehensive tests for DebounceStrategyManager.
 * 
 * Tests strategy routing and coordination for different property types.
 * 
 * @author KerkFleet
 */
class DebounceStrategyManagerTest {

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IGameContext oldContext;

    @Mock
    private IGameContext newContext;

    private DebounceStrategyManager manager;

    DebounceStrategyManagerTest() {
        initialize();
    }

    @BeforeEach
    void setUp() {
        initialize();
    }

    private void initialize() {
        MockitoAnnotations.openMocks(this);

        // Set up default configuration values for all strategies
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.BIOME_WINDOW_SECONDS))
                .thenReturn(3.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.HEIGHT_BAND_WINDOW_SECONDS))
                .thenReturn(2.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.COMBAT_WINDOW_SECONDS))
                .thenReturn(5.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.DIMENSION_WINDOW_SECONDS))
                .thenReturn(10.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.HEALTH_MIN_STATE_DURATION_SECONDS))
                .thenReturn(2.0);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.STRUCTURE_TRACK_DISCOVERED))
                .thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.STRUCTURE_MAX_TRACKED))
                .thenReturn(100);

        manager = new DebounceStrategyManager(configManager);
    }

    @Test
    @DisplayName("Should throw NullPointerException when configManager is null")
    void shouldThrowWhenConfigManagerIsNull() {
        assertThrows(NullPointerException.class, () -> {
            new DebounceStrategyManager(null);
        });
    }

    @Test
    @DisplayName("Should initialize with standard strategies")
    void shouldInitializeWithStandardStrategies() {
        assertEquals(3, manager.getStrategies().size(), "Should have 3 standard strategies");
    }

    @Test
    @DisplayName("Should route biomeCategory to TimeWindowStrategy")
    void shouldRouteBiomeToTimeWindow() {
        long currentTime = System.currentTimeMillis();

        // First change - allowed
        assertTrue(manager.shouldAllowChange("biomeCategory", oldContext, newContext, currentTime));

        // Rapid second change - debounced by TimeWindowStrategy
        assertFalse(manager.shouldAllowChange("biomeCategory", oldContext, newContext, currentTime + 1000));
    }

    @Test
    @DisplayName("Should route nearbyStructure to OneTimeStrategy")
    void shouldRouteStructureToOneTime() {
        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");
        long currentTime = System.currentTimeMillis();

        // First discovery - allowed
        assertTrue(manager.shouldAllowChange("nearbyStructure", oldContext, newContext, currentTime));

        // Repeat discovery - debounced by OneTimeStrategy
        assertFalse(manager.shouldAllowChange("nearbyStructure", oldContext, newContext, currentTime + 1000));
    }

    @Test
    @DisplayName("Should route healthLevel to HysteresisStrategy")
    void shouldRouteHealthToHysteresis() {
        when(newContext.getHealthLevel()).thenReturn("normal");
        long currentTime = System.currentTimeMillis();

        // First context - allowed
        assertTrue(manager.shouldAllowChange("healthLevel", null, newContext, currentTime));

        // Rapid transition attempt - debounced by HysteresisStrategy
        when(oldContext.getHealthLevel()).thenReturn("normal");
        when(newContext.getHealthLevel()).thenReturn("critical");
        assertFalse(manager.shouldAllowChange("healthLevel", oldContext, newContext, currentTime + 500));
    }

    @Test
    @DisplayName("Should allow unsupported properties by default")
    void shouldAllowUnsupportedProperties() {
        long currentTime = System.currentTimeMillis();

        boolean allowed = manager.shouldAllowChange("unknownProperty", oldContext, newContext, currentTime);

        assertTrue(allowed, "Unsupported properties should be allowed by default");
    }

    @Test
    @DisplayName("Should reset all strategies")
    void shouldResetAllStrategies() {
        long currentTime = System.currentTimeMillis();

        // Trigger several properties
        manager.shouldAllowChange("biomeCategory", oldContext, newContext, currentTime);
        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");
        manager.shouldAllowChange("nearbyStructure", oldContext, newContext, currentTime);

        // Reset all
        manager.resetAll();

        // After reset, rapid changes should be allowed
        assertTrue(manager.shouldAllowChange("biomeCategory", oldContext, newContext, currentTime + 100),
                "Biome change should be allowed after reset");
        assertTrue(manager.shouldAllowChange("nearbyStructure", oldContext, newContext, currentTime + 100),
                "Structure discovery should be allowed after reset");
    }

    @Test
    @DisplayName("Should support adding custom strategies")
    void shouldSupportCustomStrategies() {
        IDebounceStrategy customStrategy = mock(IDebounceStrategy.class);
        when(customStrategy.getStrategyName()).thenReturn("CustomStrategy");

        manager.addStrategy(customStrategy);

        assertEquals(4, manager.getStrategies().size(), "Should have added custom strategy");
    }

    @Test
    @DisplayName("Should handle null property name gracefully")
    void shouldHandleNullPropertyName() {
        long currentTime = System.currentTimeMillis();

        assertThrows(NullPointerException.class, () -> {
            manager.shouldAllowChange(null, oldContext, newContext, currentTime);
        });
    }

    @Test
    @DisplayName("Should handle null newContext gracefully")
    void shouldHandleNullNewContext() {
        long currentTime = System.currentTimeMillis();

        assertThrows(NullPointerException.class, () -> {
            manager.shouldAllowChange("biomeCategory", oldContext, null, currentTime);
        });
    }

    @Test
    @DisplayName("Should route different properties to different strategies")
    void shouldRouteMultiplePropertiesIndependently() {
        long currentTime = System.currentTimeMillis();

        // Time window properties
        assertTrue(manager.shouldAllowChange("biomeCategory", oldContext, newContext, currentTime));
        assertTrue(manager.shouldAllowChange("heightBand", oldContext, newContext, currentTime));

        // One-time property
        when(newContext.getNearbyStructure()).thenReturn("structure1");
        assertTrue(manager.shouldAllowChange("nearbyStructure", oldContext, newContext, currentTime));

        // Hysteresis property
        when(newContext.getHealthLevel()).thenReturn("normal");
        assertTrue(manager.shouldAllowChange("healthLevel", null, newContext, currentTime));

        // All different strategies should work independently
        assertNotNull(manager.getStrategies());
        assertEquals(3, manager.getStrategies().size());
    }

    @Test
    @DisplayName("Should debounce weather through the time window")
    void shouldDebounceWeatherThroughTimeWindow() {
        long startTime = 10_000L;

        assertTrue(manager.shouldAllowChange("weather", oldContext, newContext, startTime));
        assertFalse(manager.shouldAllowChange("weather", oldContext, newContext, startTime + 1_000));
        assertTrue(manager.shouldAllowChange("timeOfDay", oldContext, newContext, startTime));
        assertFalse(manager.shouldAllowChange("timeOfDay", oldContext, newContext, startTime + 1_000));
    }

    @Test
    @DisplayName("Should allow rapid changes when the debounce flag is false")
    void shouldAllowRapidChangesWhenDebounceFlagIsFalse() {
        when(configManager.getConfig(MusicConfigDefaults.Triggers.BIOME_CHANGE_DEBOUNCE_ENABLED))
                .thenReturn(false);
        long startTime = 10_000L;

        assertTrue(manager.shouldAllowChange("biomeCategory", oldContext, newContext, startTime));
        assertTrue(manager.shouldAllowChange("biomeCategory", oldContext, newContext, startTime + 100));
    }
}
