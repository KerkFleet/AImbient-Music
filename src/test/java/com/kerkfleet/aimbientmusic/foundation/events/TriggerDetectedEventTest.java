package com.kerkfleet.aimbientmusic.foundation.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.ITrigger;
import com.kerkfleet.aimbientmusic.domain.models.TriggerType;

/**
 * Unit tests for TriggerDetectedEvent.
 * 
 * Tests the specific functionality of trigger detected events including:
 * - Event creation and validation
 * - Trigger and context preservation
 * - Trigger strength validation
 * - First context detection
 * 
 * @author KerkFleet
 */
class TriggerDetectedEventTest {

    private TestTrigger testTrigger;
    private TestGameContext currentContext;
    private TestGameContext previousContext;

    @BeforeEach
    void setUp() {
        testTrigger = new TestTrigger();
        currentContext = new TestGameContext("forest", "clear", "day");
        previousContext = new TestGameContext("desert", "rain", "night");
    }

    @Test
    @DisplayName("Should create event with trigger, contexts, and strength")
    void shouldCreateEventWithTriggerContextsAndStrength() {
        // Act
        TriggerDetectedEvent event = new TriggerDetectedEvent(
                testTrigger,
                currentContext,
                previousContext,
                0.75);

        // Assert
        assertEquals(testTrigger, event.getTrigger());
        assertEquals(currentContext, event.getCurrentContext());
        assertEquals(previousContext, event.getPreviousContext());
        assertEquals(0.75, event.getTriggerStrength(), 0.001);
        assertFalse(event.isFirstContext());
    }

    @Test
    @DisplayName("Should handle first context with null previous context")
    void shouldHandleFirstContextWithNullPreviousContext() {
        // Act
        TriggerDetectedEvent event = new TriggerDetectedEvent(
                testTrigger,
                currentContext,
                null,
                0.9);

        // Assert
        assertEquals(testTrigger, event.getTrigger());
        assertEquals(currentContext, event.getCurrentContext());
        assertNull(event.getPreviousContext());
        assertEquals(0.9, event.getTriggerStrength(), 0.001);
        assertTrue(event.isFirstContext());
    }

    @Test
    @DisplayName("Should throw exception for null trigger")
    void shouldThrowExceptionForNullTrigger() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new TriggerDetectedEvent(null, currentContext, previousContext, 0.5),
                "Should throw IllegalArgumentException for null trigger");
        assertEquals("Trigger cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for null current context")
    void shouldThrowExceptionForNullCurrentContext() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new TriggerDetectedEvent(testTrigger, null, previousContext, 0.5),
                "Should throw IllegalArgumentException for null current context");
        assertEquals("Current context cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for trigger strength below 0.0")
    void shouldThrowExceptionForTriggerStrengthBelowZero() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new TriggerDetectedEvent(testTrigger, currentContext, previousContext, -0.1),
                "Should throw IllegalArgumentException for negative trigger strength");
        assertEquals("Trigger strength must be between 0.0 and 1.0", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for trigger strength above 1.0")
    void shouldThrowExceptionForTriggerStrengthAboveOne() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new TriggerDetectedEvent(testTrigger, currentContext, previousContext, 1.1),
                "Should throw IllegalArgumentException for trigger strength above 1.0");
        assertEquals("Trigger strength must be between 0.0 and 1.0", exception.getMessage());
    }

    @Test
    @DisplayName("Should handle edge trigger strength values")
    void shouldHandleEdgeTriggerStrengthValues() {
        // Act & Assert - Should not throw exceptions
        TriggerDetectedEvent event1 = new TriggerDetectedEvent(testTrigger, currentContext, previousContext, 0.0);
        TriggerDetectedEvent event2 = new TriggerDetectedEvent(testTrigger, currentContext, previousContext, 1.0);

        assertEquals(0.0, event1.getTriggerStrength(), 0.001);
        assertEquals(1.0, event2.getTriggerStrength(), 0.001);
    }

    @Test
    @DisplayName("Should preserve trigger reference exactly")
    void shouldPreserveTriggerReferenceExactly() {
        // Act
        TriggerDetectedEvent event = new TriggerDetectedEvent(
                testTrigger, currentContext, previousContext, 0.5);

        // Assert
        assertSame(testTrigger, event.getTrigger());
    }

    @Test
    @DisplayName("Should preserve context references exactly")
    void shouldPreserveContextReferencesExactly() {
        // Act
        TriggerDetectedEvent event = new TriggerDetectedEvent(
                testTrigger, currentContext, previousContext, 0.5);

        // Assert
        assertSame(currentContext, event.getCurrentContext());
        assertSame(previousContext, event.getPreviousContext());
    }

    @Test
    @DisplayName("Should provide meaningful toString representation")
    void shouldProvideMeaningfulToStringRepresentation() {
        // Arrange
        TriggerDetectedEvent event = new TriggerDetectedEvent(
                testTrigger, currentContext, previousContext, 0.85);

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("TriggerDetectedEvent"));
        assertTrue(toString.contains("TestTrigger"));
        assertTrue(toString.contains("0.85"));
        assertTrue(toString.contains("firstContext=false"));
        assertTrue(toString.contains(event.getEventId().toString().substring(0, 8)));
    }

    @Test
    @DisplayName("Should provide meaningful toString for first context")
    void shouldProvideMeaningfulToStringForFirstContext() {
        // Arrange
        TriggerDetectedEvent event = new TriggerDetectedEvent(
                testTrigger, currentContext, null, 0.6);

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("TriggerDetectedEvent"));
        assertTrue(toString.contains("TestTrigger"));
        assertTrue(toString.contains("0.60"));
        assertTrue(toString.contains("firstContext=true"));
    }

    @Test
    @DisplayName("Should be immutable after creation")
    void shouldBeImmutableAfterCreation() {
        // Arrange
        TriggerDetectedEvent event = new TriggerDetectedEvent(
                testTrigger, currentContext, previousContext, 0.7);

        ITrigger originalTrigger = event.getTrigger();
        IGameContext originalCurrentContext = event.getCurrentContext();
        IGameContext originalPreviousContext = event.getPreviousContext();
        double originalTriggerStrength = event.getTriggerStrength();
        boolean originalIsFirstContext = event.isFirstContext();

        // Act - Multiple calls to getters
        ITrigger trigger1 = event.getTrigger();
        ITrigger trigger2 = event.getTrigger();
        IGameContext currentContext1 = event.getCurrentContext();
        IGameContext currentContext2 = event.getCurrentContext();
        IGameContext previousContext1 = event.getPreviousContext();
        IGameContext previousContext2 = event.getPreviousContext();
        double triggerStrength1 = event.getTriggerStrength();
        double triggerStrength2 = event.getTriggerStrength();
        boolean isFirstContext1 = event.isFirstContext();
        boolean isFirstContext2 = event.isFirstContext();

        // Assert
        assertSame(originalTrigger, trigger1);
        assertSame(originalTrigger, trigger2);
        assertSame(originalCurrentContext, currentContext1);
        assertSame(originalCurrentContext, currentContext2);
        assertSame(originalPreviousContext, previousContext1);
        assertSame(originalPreviousContext, previousContext2);
        assertEquals(originalTriggerStrength, triggerStrength1, 0.001);
        assertEquals(originalTriggerStrength, triggerStrength2, 0.001);
        assertEquals(originalIsFirstContext, isFirstContext1);
        assertEquals(originalIsFirstContext, isFirstContext2);
    }

    @Test
    @DisplayName("Should work with different trigger types")
    void shouldWorkWithDifferentTriggerTypes() {
        // Test different trigger implementations
        TestTrigger biomeChangeTrigger = new TestTrigger(TriggerType.BIOME_CHANGE, 0.8);
        TestTrigger combatTrigger = new TestTrigger(TriggerType.COMBAT_START, 0.5);
        TestTrigger bossTrigger = new TestTrigger(TriggerType.BOSS_PROXIMITY, 1.0);

        TriggerDetectedEvent event1 = new TriggerDetectedEvent(biomeChangeTrigger, currentContext, previousContext,
                0.3);
        TriggerDetectedEvent event2 = new TriggerDetectedEvent(combatTrigger, currentContext, previousContext, 0.6);
        TriggerDetectedEvent event3 = new TriggerDetectedEvent(bossTrigger, currentContext, previousContext, 0.9);

        // Assert
        assertEquals(TriggerType.BIOME_CHANGE, event1.getTrigger().getType());
        assertEquals(TriggerType.COMBAT_START, event2.getTrigger().getType());
        assertEquals(TriggerType.BOSS_PROXIMITY, event3.getTrigger().getType());

        assertEquals(0.3, event1.getTriggerStrength(), 0.001);
        assertEquals(0.6, event2.getTriggerStrength(), 0.001);
        assertEquals(0.9, event3.getTriggerStrength(), 0.001);
    }

    @Test
    @DisplayName("Should inherit base event functionality")
    void shouldInheritBaseEventFunctionality() {
        // Act
        TriggerDetectedEvent event = new TriggerDetectedEvent(
                testTrigger, currentContext, previousContext, 0.5);

        // Assert
        assertNotNull(event.getEventId());
        assertNotNull(event.getTimestamp());
        assertTrue(event.getAgeMillis() >= 0);
        assertEquals("TriggerDetectedEvent", event.getEventType());
    }

    @Test
    @DisplayName("Should handle context comparison scenarios")
    void shouldHandleContextComparisonScenarios() {
        // Test same context references (edge case)
        TriggerDetectedEvent sameContextEvent = new TriggerDetectedEvent(
                testTrigger, currentContext, currentContext, 0.1);

        // Test different context instances with same data
        TestGameContext identicalContext = new TestGameContext("forest", "clear", "day");
        TriggerDetectedEvent identicalContextEvent = new TriggerDetectedEvent(
                testTrigger, currentContext, identicalContext, 0.1);

        // Assert
        assertSame(currentContext, sameContextEvent.getCurrentContext());
        assertSame(currentContext, sameContextEvent.getPreviousContext());
        assertFalse(sameContextEvent.isFirstContext());

        assertSame(currentContext, identicalContextEvent.getCurrentContext());
        assertSame(identicalContext, identicalContextEvent.getPreviousContext());
        assertFalse(identicalContextEvent.isFirstContext());
    }

    /**
     * Test implementation of ITrigger.
     */
    private static class TestTrigger implements ITrigger {
        private final TriggerType type;
        private final double strength;

        public TestTrigger() {
            this(TriggerType.BIOME_CHANGE, 0.5);
        }

        public TestTrigger(TriggerType type, double strength) {
            this.type = type;
            this.strength = strength;
        }

        @Override
        public TriggerType getType() {
            return type;
        }

        @Override
        public double getStrength() {
            return strength;
        }

        @Override
        public double getProbability() {
            return 0.3;
        }

        @Override
        public String getDescription() {
            return "Test trigger";
        }

        @Override
        public String getChangedProperty() {
            return "biome";
        }

        @Override
        public String getPreviousValue() {
            return "desert";
        }

        @Override
        public String getCurrentValue() {
            return "forest";
        }

        @Override
        public long getTimestamp() {
            return System.currentTimeMillis();
        }

        @Override
        public boolean shouldStopCurrentMusic() {
            return true;
        }

        @Override
        public boolean shouldStartNewMusic() {
            return true;
        }

        @Override
        public int getPriority() {
            return 50;
        }
    }

    /**
     * Test implementation of IGameContext.
     */
    private static class TestGameContext implements IGameContext {
        private final String biome;
        private final String weather;
        private final String timeOfDay;

        public TestGameContext(String biome, String weather, String timeOfDay) {
            this.biome = biome;
            this.weather = weather;
            this.timeOfDay = timeOfDay;
        }

        @Override
        public BiomeCategory getBiomeCategory() {
            return biome.equals("forest") ? BiomeCategory.FOREST : BiomeCategory.DESERT;
        }

        @Override
        public String getWeather() {
            return weather;
        }

        @Override
        public String getTimeOfDay() {
            return timeOfDay;
        }

        @Override
        public String getDimension() {
            return "overworld";
        }

        @Override
        public boolean isUnderground() {
            return false;
        }

        @Override
        public String getCurrentActivity() {
            return "exploring";
        }

        @Override
        public String getHeightBand() {
            return "surface";
        }

        @Override
        public String getNearbyStructure() {
            return null;
        }

        @Override
        public boolean isInCombat() {
            return false;
        }

        @Override
        public boolean isNearBoss() {
            return false;
        }

        @Override
        public String getHealthLevel() {
            return "high";
        }

        @Override
        public int getNearbyMobCount() {
            return 0;
        }

        @Override
        public int getLightLevel() {
            return 15;
        }

        @Override
        public String getEquipment() {
            return "exploration";
        }

        @Override
        public boolean isMounted() {
            return false;
        }

        @Override
        public int getContextHash() {
            return (biome + weather + timeOfDay).hashCode();
        }

        @Override
        public long getTimestamp() {
            return System.currentTimeMillis();
        }
    }
}
