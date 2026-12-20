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
 * Comprehensive tests for OneTimeDebounceStrategy.
 * 
 * Tests one-time event debouncing logic for unique events like
 * structure discovery.
 * 
 * @author KerkFleet
 */
class OneTimeDebounceStrategyTest {

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IGameContext oldContext;

    @Mock
    private IGameContext newContext;

    private OneTimeDebounceStrategy strategy;

    OneTimeDebounceStrategyTest() {
        initialize();
    }

    @BeforeEach
    void setUp() {
        initialize();
    }

    private void initialize() {
        MockitoAnnotations.openMocks(this);

        // Set up default configuration values
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.STRUCTURE_TRACK_DISCOVERED))
                .thenReturn(true);
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.STRUCTURE_MAX_TRACKED))
                .thenReturn(100);

        strategy = new OneTimeDebounceStrategy(configManager);
    }

    @Test
    @DisplayName("Should throw NullPointerException when configManager is null")
    void shouldThrowWhenConfigManagerIsNull() {
        assertThrows(NullPointerException.class, () -> {
            new OneTimeDebounceStrategy(null);
        });
    }

    @Test
    @DisplayName("Should allow first discovery of a structure")
    void shouldAllowFirstDiscovery() {
        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime);

        assertTrue(allowed, "First discovery should be allowed");
        assertEquals(1, strategy.getDiscoveredItemCount());
        assertTrue(strategy.hasDiscovered("minecraft:village"));
    }

    @Test
    @DisplayName("Should debounce repeated discovery of same structure")
    void shouldDebounceRepeatedDiscovery() {
        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");
        long currentTime = System.currentTimeMillis();

        // First discovery - allowed
        assertTrue(strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime));

        // Second discovery of same structure - debounced
        assertFalse(strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 1000),
                "Repeated discovery should be debounced");

        assertEquals(1, strategy.getDiscoveredItemCount(), "Should still only track one structure");
    }

    @Test
    @DisplayName("Should allow discovery of different structures")
    void shouldAllowDifferentStructures() {
        long currentTime = System.currentTimeMillis();

        // First structure
        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");
        assertTrue(strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime));

        // Second structure
        when(newContext.getNearbyStructure()).thenReturn("minecraft:fortress");
        assertTrue(strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 100));

        // Third structure
        when(newContext.getNearbyStructure()).thenReturn("minecraft:temple");
        assertTrue(strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 200));

        assertEquals(3, strategy.getDiscoveredItemCount());
    }

    @Test
    @DisplayName("Should allow all discoveries when tracking is disabled")
    void shouldAllowAllWhenTrackingDisabled() {
        // Disable tracking
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.STRUCTURE_TRACK_DISCOVERED))
                .thenReturn(false);

        OneTimeDebounceStrategy newStrategy = new OneTimeDebounceStrategy(configManager);

        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");
        long currentTime = System.currentTimeMillis();

        // First discovery - allowed
        assertTrue(newStrategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime));

        // Second discovery of same - also allowed because tracking disabled
        assertTrue(newStrategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 1000),
                "Should allow when tracking disabled");

        assertEquals(0, newStrategy.getDiscoveredItemCount(), "Should not track when disabled");
    }

    @Test
    @DisplayName("Should forget only the oldest structure when the limit is reached")
    void shouldForgetOnlyTheOldestStructureWhenLimitReached() {
        // Set low limit
        when(configManager.getConfig(MusicConfigDefaults.Debouncing.STRUCTURE_MAX_TRACKED))
                .thenReturn(2);

        OneTimeDebounceStrategy newStrategy = new OneTimeDebounceStrategy(configManager);
        long currentTime = System.currentTimeMillis();

        // Discover first structure
        when(newContext.getNearbyStructure()).thenReturn("structure1");
        assertTrue(newStrategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime));

        // Discover second structure
        when(newContext.getNearbyStructure()).thenReturn("structure2");
        assertTrue(newStrategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 100));

        assertEquals(2, newStrategy.getDiscoveredItemCount(), "Should be at limit");

        // Discover third structure - forget structure1, keep structure2
        when(newContext.getNearbyStructure()).thenReturn("structure3");
        assertTrue(newStrategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 200),
                "A new id should be allowed by forgetting only the oldest");

        assertEquals(2, newStrategy.getDiscoveredItemCount(), "Cap should still hold two ids");
        assertFalse(newStrategy.hasDiscovered("structure1"), "Oldest id should be forgotten");
        assertTrue(newStrategy.hasDiscovered("structure2"), "Newer id should stay discovered");
        assertTrue(newStrategy.hasDiscovered("structure3"));

        when(newContext.getNearbyStructure()).thenReturn("structure2");
        assertFalse(newStrategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 300),
                "A remembered id should not fire again");

        when(newContext.getNearbyStructure()).thenReturn("structure1");
        assertTrue(newStrategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 400),
                "A forgotten id can be discovered again");
    }

    @Test
    @DisplayName("Should handle null structure names")
    void shouldHandleNullStructure() {
        when(newContext.getNearbyStructure()).thenReturn(null);
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime);

        assertFalse(allowed, "Null structure should not be allowed");
        assertEquals(0, strategy.getDiscoveredItemCount());
    }

    @Test
    @DisplayName("Should handle empty structure names")
    void shouldHandleEmptyStructure() {
        when(newContext.getNearbyStructure()).thenReturn("");
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime);

        assertFalse(allowed, "Empty structure should not be allowed");
        assertEquals(0, strategy.getDiscoveredItemCount());
    }

    @Test
    @DisplayName("Should correctly identify supported properties")
    void shouldIdentifySupportedProperties() {
        assertTrue(strategy.canHandle("nearbyStructure"));
        assertFalse(strategy.canHandle("biomeCategory"));
        assertFalse(strategy.canHandle("heightBand"));
        assertFalse(strategy.canHandle("healthLevel"));
    }

    @Test
    @DisplayName("Should return true for unsupported properties")
    void shouldAllowUnsupportedProperties() {
        long currentTime = System.currentTimeMillis();

        boolean allowed = strategy.shouldAllow("unknownProperty", oldContext, newContext, currentTime);

        assertTrue(allowed, "Unsupported properties should be allowed by default");
    }

    @Test
    @DisplayName("Should reset all discovered items")
    void shouldResetAllDiscoveredItems() {
        long currentTime = System.currentTimeMillis();

        // Discover several structures
        when(newContext.getNearbyStructure()).thenReturn("structure1");
        strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime);

        when(newContext.getNearbyStructure()).thenReturn("structure2");
        strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 100);

        assertEquals(2, strategy.getDiscoveredItemCount());

        // Reset
        strategy.reset();

        assertEquals(0, strategy.getDiscoveredItemCount(), "All discoveries should be cleared");
        assertFalse(strategy.hasDiscovered("structure1"));
        assertFalse(strategy.hasDiscovered("structure2"));
    }

    @Test
    @DisplayName("Should have correct strategy name")
    void shouldHaveCorrectStrategyName() {
        assertEquals("OneTimeDebounceStrategy", strategy.getStrategyName());
    }

    @Test
    @DisplayName("Should have meaningful description")
    void shouldHaveMeaningfulDescription() {
        assertNotNull(strategy.getDescription());
        assertFalse(strategy.getDescription().isEmpty());
    }

    @Test
    @DisplayName("Should track unique structures correctly")
    void shouldTrackUniqueStructures() {
        long currentTime = System.currentTimeMillis();

        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");
        strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime);

        when(newContext.getNearbyStructure()).thenReturn("minecraft:fortress");
        strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 100);

        when(newContext.getNearbyStructure()).thenReturn("minecraft:village"); // duplicate
        strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 200);

        // Should only track 2 unique structures
        assertEquals(2, strategy.getDiscoveredItemCount());
        assertTrue(strategy.hasDiscovered("minecraft:village"));
        assertTrue(strategy.hasDiscovered("minecraft:fortress"));
    }

    @Test
    @DisplayName("Should allow repeat discoveries when debounce is disabled")
    void shouldAllowRepeatDiscoveriesWhenDebounceDisabled() {
        when(configManager.getConfig(MusicConfigDefaults.Triggers.STRUCTURE_DISCOVERY_DEBOUNCE_ENABLED))
                .thenReturn(false);
        when(newContext.getNearbyStructure()).thenReturn("minecraft:village");
        long currentTime = 4_000L;

        assertTrue(strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime));
        assertTrue(strategy.shouldAllow("nearbyStructure", oldContext, newContext, currentTime + 10));
        assertEquals(0, strategy.getDiscoveredItemCount());
    }
}
