package com.kerkfleet.aimbientmusic.foundation.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Unit tests for ContextTickEvent.
 * 
 * Tests the specific functionality of context tick events including:
 * - Event creation and validation
 * - Game context preservation
 * - Tick number handling
 * - Error cases
 * 
 * @author KerkFleet
 */
class ContextTickEventTest {

    private TestGameContext testContext;

    @BeforeEach
    void setUp() {
        testContext = new TestGameContext();
    }

    @Test
    @DisplayName("Should create event with valid game context and tick number")
    void shouldCreateEventWithValidGameContextAndTickNumber() {
        // Act
        ContextTickEvent event = new ContextTickEvent(testContext, 42L);

        // Assert
        assertNotNull(event.getGameContext(), "Game context should not be null");
        assertEquals(testContext, event.getGameContext(), "Game context should be preserved");
        assertEquals(42L, event.getTickNumber(), "Tick number should be preserved");
        assertEquals("ContextTickEvent", event.getEventType(), "Event type should be correct");
    }

    @Test
    @DisplayName("Should throw exception for null game context")
    void shouldThrowExceptionForNullGameContext() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new ContextTickEvent(null, 42L),
                "Should throw IllegalArgumentException for null game context");
        assertEquals("Game context cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should handle zero tick number")
    void shouldHandleZeroTickNumber() {
        // Act
        ContextTickEvent event = new ContextTickEvent(testContext, 0L);

        // Assert
        assertEquals(0L, event.getTickNumber(), "Should handle zero tick number");
        assertEquals(testContext, event.getGameContext(), "Game context should be preserved");
    }

    @Test
    @DisplayName("Should handle negative tick number")
    void shouldHandleNegativeTickNumber() {
        // Act
        ContextTickEvent event = new ContextTickEvent(testContext, -1L);

        // Assert
        assertEquals(-1L, event.getTickNumber(), "Should handle negative tick number");
        assertEquals(testContext, event.getGameContext(), "Game context should be preserved");
    }

    @Test
    @DisplayName("Should handle very large tick number")
    void shouldHandleVeryLargeTickNumber() {
        // Arrange
        long largeTickNumber = Long.MAX_VALUE;

        // Act
        ContextTickEvent event = new ContextTickEvent(testContext, largeTickNumber);

        // Assert
        assertEquals(largeTickNumber, event.getTickNumber(), "Should handle very large tick number");
        assertEquals(testContext, event.getGameContext(), "Game context should be preserved");
    }

    @Test
    @DisplayName("Should provide meaningful toString representation")
    void shouldProvideMeaningfulToStringRepresentation() {
        // Arrange
        ContextTickEvent event = new ContextTickEvent(testContext, 123L);

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString, "toString should not return null");
        assertTrue(toString.contains("ContextTickEvent"), "toString should contain event type");
        assertTrue(toString.contains("123"), "toString should contain tick number");
        assertTrue(toString.contains("TestGameContext"), "toString should contain context class name");
        assertTrue(toString.contains(event.getEventId().toString().substring(0, 8)),
                "toString should contain truncated event ID");
    }

    @Test
    @DisplayName("Should preserve game context reference exactly")
    void shouldPreserveGameContextReferenceExactly() {
        // Act
        ContextTickEvent event = new ContextTickEvent(testContext, 42L);

        // Assert
        assertSame(testContext, event.getGameContext(),
                "Game context should be the exact same reference");
    }

    @Test
    @DisplayName("Should inherit base event functionality")
    void shouldInheritBaseEventFunctionality() {
        // Act
        ContextTickEvent event = new ContextTickEvent(testContext, 42L);

        // Assert
        assertNotNull(event.getEventId(), "Should have event ID from base class");
        assertNotNull(event.getTimestamp(), "Should have timestamp from base class");
        assertTrue(event.getAgeMillis() >= 0, "Should calculate age from base class");
        assertEquals("ContextTickEvent", event.getEventType(), "Should have correct event type");
    }

    @Test
    @DisplayName("Should be immutable after creation")
    void shouldBeImmutableAfterCreation() {
        // Arrange
        ContextTickEvent event = new ContextTickEvent(testContext, 42L);
        IGameContext originalContext = event.getGameContext();
        long originalTickNumber = event.getTickNumber();

        // Act - Multiple calls to getters
        IGameContext context1 = event.getGameContext();
        IGameContext context2 = event.getGameContext();
        long tick1 = event.getTickNumber();
        long tick2 = event.getTickNumber();

        // Assert
        assertSame(originalContext, context1, "Game context should be same reference on repeated calls");
        assertSame(originalContext, context2, "Game context should be same reference on repeated calls");
        assertEquals(originalTickNumber, tick1, "Tick number should be same on repeated calls");
        assertEquals(originalTickNumber, tick2, "Tick number should be same on repeated calls");
    }

    @Test
    @DisplayName("Should work with different game context implementations")
    void shouldWorkWithDifferentGameContextImplementations() {
        // Arrange
        IGameContext customContext = new IGameContext() {
            @Override
            public BiomeCategory getBiomeCategory() {
                return BiomeCategory.DESERT;
            }

            @Override
            public String getWeather() {
                return "rain";
            }

            @Override
            public String getTimeOfDay() {
                return "night";
            }

            @Override
            public String getDimension() {
                return "nether";
            }

            @Override
            public boolean isUnderground() {
                return true;
            }

            @Override
            public String getCurrentActivity() {
                return "mining";
            }

            @Override
            public String getHeightBand() {
                return "stone";
            }

            @Override
            public String getNearbyStructure() {
                return "fortress";
            }

            @Override
            public boolean isInCombat() {
                return true;
            }

            @Override
            public boolean isNearBoss() {
                return true;
            }

            @Override
            public String getHealthLevel() {
                return "low";
            }

            @Override
            public int getNearbyMobCount() {
                return 5;
            }

            @Override
            public int getLightLevel() {
                return 0;
            }

            @Override
            public String getEquipment() {
                return "combat";
            }

            @Override
            public boolean isMounted() {
                return true;
            }

            @Override
            public int getContextHash() {
                return 54321;
            }

            @Override
            public long getTimestamp() {
                return System.currentTimeMillis();
            }
        };

        // Act
        ContextTickEvent event = new ContextTickEvent(customContext, 999L);

        // Assert
        assertEquals(customContext, event.getGameContext(), "Should work with custom context implementation");
        assertEquals(999L, event.getTickNumber(), "Tick number should be preserved");
        assertEquals(BiomeCategory.DESERT, event.getGameContext().getBiomeCategory(),
                "Custom context properties should be accessible");
    }

    /**
     * Test implementation of IGameContext.
     */
    private static class TestGameContext implements IGameContext {
        @Override
        public BiomeCategory getBiomeCategory() {
            return BiomeCategory.FOREST;
        }

        @Override
        public String getWeather() {
            return "clear";
        }

        @Override
        public String getTimeOfDay() {
            return "day";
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
            return 12345;
        }

        @Override
        public long getTimestamp() {
            return System.currentTimeMillis();
        }
    }
}
