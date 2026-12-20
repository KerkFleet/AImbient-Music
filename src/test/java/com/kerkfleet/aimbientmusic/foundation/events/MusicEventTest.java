package com.kerkfleet.aimbientmusic.foundation.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for MusicEvent base class.
 * 
 * Tests the core functionality of the event system including:
 * - Event identification and timestamps
 * - Immutability guarantees
 * - Age calculations
 * - Equality and hash code behavior
 * 
 * @author KerkFleet
 */
class MusicEventTest {

    @Test
    @DisplayName("Should create event with unique ID and current timestamp")
    void shouldCreateEventWithUniqueIdAndCurrentTimestamp() {
        // Act
        TestMusicEvent event1 = new TestMusicEvent();
        TestMusicEvent event2 = new TestMusicEvent();

        // Assert
        assertNotNull(event1.getEventId(), "Event ID should not be null");
        assertNotNull(event2.getEventId(), "Event ID should not be null");
        assertNotEquals(event1.getEventId(), event2.getEventId(), "Event IDs should be unique");

        assertNotNull(event1.getTimestamp(), "Timestamp should not be null");
        assertNotNull(event2.getTimestamp(), "Timestamp should not be null");

        // Timestamps should be very close (within a few milliseconds)
        long timeDiff = Math.abs(event1.getTimestamp().toEpochMilli() - event2.getTimestamp().toEpochMilli());
        assertTrue(timeDiff < 100, "Timestamps should be within 100ms of each other");
    }

    @Test
    @DisplayName("Should return correct event type")
    void shouldReturnCorrectEventType() {
        // Act
        TestMusicEvent event = new TestMusicEvent();

        // Assert
        assertEquals("TestMusicEvent", event.getEventType(), "Event type should match class simple name");
    }

    @Test
    @DisplayName("Should calculate age correctly")
    void shouldCalculateAgeCorrectly() throws InterruptedException {
        // Arrange
        TestMusicEvent event = new TestMusicEvent();

        // Act
        Thread.sleep(50); // Wait 50ms
        long age = event.getAgeMillis();

        // Assert
        assertTrue(age >= 50, "Age should be at least 50ms");
        assertTrue(age < 200, "Age should be less than 200ms (allowing for processing time)");
    }

    @Test
    @DisplayName("Should determine if event is older than threshold")
    void shouldDetermineIfEventIsOlderThanThreshold() throws InterruptedException {
        // Arrange
        TestMusicEvent event = new TestMusicEvent();

        // Act & Assert
        assertFalse(event.isOlderThan(100), "New event should not be older than 100ms");

        Thread.sleep(50);
        assertFalse(event.isOlderThan(100), "50ms old event should not be older than 100ms");
        assertTrue(event.isOlderThan(25), "50ms old event should be older than 25ms");
    }

    @Test
    @DisplayName("Should implement equals based on event ID")
    void shouldImplementEqualsBasedOnEventId() {
        // Arrange
        TestMusicEvent event1 = new TestMusicEvent();
        TestMusicEvent event2 = new TestMusicEvent();
        TestMusicEvent event1Copy = new TestMusicEvent(event1.getEventId());

        // Act & Assert
        assertEquals(event1, event1, "Event should equal itself");
        assertNotEquals(event1, event2, "Different events should not be equal");
        assertEquals(event1, event1Copy, "Events with same ID should be equal");
        assertNotEquals(event1, null, "Event should not equal null");
        assertNotEquals(event1, "string", "Event should not equal different type");
    }

    @Test
    @DisplayName("Should implement hashCode based on event ID")
    void shouldImplementHashCodeBasedOnEventId() {
        // Arrange
        TestMusicEvent event1 = new TestMusicEvent();
        TestMusicEvent event1Copy = new TestMusicEvent(event1.getEventId());

        // Act & Assert
        assertEquals(event1.hashCode(), event1.hashCode(), "Hash code should be consistent");
        assertEquals(event1.hashCode(), event1Copy.hashCode(), "Events with same ID should have same hash code");
        // Note: Different events might have same hash code (hash collision), so we
        // don't test inequality
    }

    @Test
    @DisplayName("Should provide meaningful toString representation")
    void shouldProvideMeaningfulToStringRepresentation() {
        // Arrange
        TestMusicEvent event = new TestMusicEvent();

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString, "toString should not return null");
        assertTrue(toString.contains("TestMusicEvent"), "toString should contain event type");
        assertTrue(toString.contains(event.getEventId().toString().substring(0, 8)),
                "toString should contain truncated event ID");
        assertTrue(toString.contains(event.getTimestamp().toString()),
                "toString should contain timestamp");
    }

    @Test
    @DisplayName("Should maintain immutability of event properties")
    void shouldMaintainImmutabilityOfEventProperties() {
        // Arrange
        TestMusicEvent event = new TestMusicEvent();
        UUID originalId = event.getEventId();
        Instant originalTimestamp = event.getTimestamp();
        String originalType = event.getEventType();

        // Act - Try to modify (should not be possible due to immutability)
        // Note: We're testing that getters return the same values consistently

        // Assert
        assertSame(originalId, event.getEventId(), "Event ID should be immutable");
        assertSame(originalTimestamp, event.getTimestamp(), "Timestamp should be immutable");
        assertSame(originalType, event.getEventType(), "Event type should be immutable");

        // Verify that multiple calls return the same instances
        assertSame(event.getEventId(), event.getEventId(), "Event ID getter should return same instance");
        assertSame(event.getTimestamp(), event.getTimestamp(), "Timestamp getter should return same instance");
        assertSame(event.getEventType(), event.getEventType(), "Event type getter should return same instance");
    }

    @Test
    @DisplayName("Should handle edge cases in age calculation")
    void shouldHandleEdgeCasesInAgeCalculation() {
        // Arrange
        TestMusicEvent event = new TestMusicEvent();

        // Act & Assert
        assertTrue(event.getAgeMillis() >= 0, "Age should never be negative");
        // Note: An event IS older than a negative threshold since any positive age is
        // greater than negative values
        assertTrue(event.isOlderThan(-1), "Event should be older than negative threshold");
        // Event might be 0ms old if called immediately, which is expected
        assertTrue(event.getAgeMillis() >= 0, "Age should be non-negative");
    }

    /**
     * Test implementation of MusicEvent for testing purposes.
     */
    private static final class TestMusicEvent extends MusicEvent {

        public TestMusicEvent() {
            super();
        }

        // Constructor for testing equality with specific ID
        public TestMusicEvent(UUID eventId) {
            super();
            // Use reflection to set the event ID for testing purposes
            try {
                java.lang.reflect.Field field = MusicEvent.class.getDeclaredField("eventId");
                field.setAccessible(true);
                field.set(this, eventId);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException("Failed to set event ID for testing", e);
            }
        }
    }
}
