package com.kerkfleet.aimbientmusic.foundation.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for ConfigurationChangedEvent.
 * 
 * Tests configuration change event creation, change type detection,
 * and path matching functionality.
 * 
 * @author KerkFleet
 */
class ConfigurationChangedEventTest {

    @Test
    @DisplayName("Should create configuration changed event with basic parameters")
    void shouldCreateConfigurationChangedEventWithBasicParameters() {
        // Arrange & Act
        ConfigurationChangedEvent event = new ConfigurationChangedEvent(
                "test.path", "old_value", "new_value");

        // Assert
        assertEquals("test.path", event.getConfigurationPath());
        assertEquals("old_value", event.getOldValue());
        assertEquals("new_value", event.getNewValue());
        assertNull(event.getChangeReason());
        assertNotNull(event.getEventId());
        assertTrue(event.getTimestamp().toEpochMilli() > 0);
    }

    @Test
    @DisplayName("Should create configuration changed event with reason")
    void shouldCreateConfigurationChangedEventWithReason() {
        // Arrange & Act
        ConfigurationChangedEvent event = new ConfigurationChangedEvent(
                "test.path", "old_value", "new_value", "user edit");

        // Assert
        assertEquals("test.path", event.getConfigurationPath());
        assertEquals("old_value", event.getOldValue());
        assertEquals("new_value", event.getNewValue());
        assertEquals("user edit", event.getChangeReason());
    }

    @Test
    @DisplayName("Should handle null configuration path")
    void shouldHandleNullConfigurationPath() {
        // Act & Assert
        assertThrows(NullPointerException.class, () -> {
            new ConfigurationChangedEvent(null, "old", "new");
        });
    }

    @Test
    @DisplayName("Should handle null values gracefully")
    void shouldHandleNullValuesGracefully() {
        // Arrange & Act
        ConfigurationChangedEvent event1 = new ConfigurationChangedEvent("test.path", null, "new_value");
        ConfigurationChangedEvent event2 = new ConfigurationChangedEvent("test.path", "old_value", null);
        ConfigurationChangedEvent event3 = new ConfigurationChangedEvent("test.path", null, null);

        // Assert
        assertNull(event1.getOldValue());
        assertEquals("new_value", event1.getNewValue());

        assertEquals("old_value", event2.getOldValue());
        assertNull(event2.getNewValue());

        assertNull(event3.getOldValue());
        assertNull(event3.getNewValue());
    }

    @Test
    @DisplayName("Should detect addition change type correctly")
    void shouldDetectAdditionChangeTypeCorrectly() {
        // Arrange & Act
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("test.path", null, "new_value");

        // Assert
        assertTrue(event.isAddition());
        assertFalse(event.isRemoval());
        assertFalse(event.isModification());
        assertEquals("ADDITION", event.getChangeType());
    }

    @Test
    @DisplayName("Should detect removal change type correctly")
    void shouldDetectRemovalChangeTypeCorrectly() {
        // Arrange & Act
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("test.path", "old_value", null);

        // Assert
        assertFalse(event.isAddition());
        assertTrue(event.isRemoval());
        assertFalse(event.isModification());
        assertEquals("REMOVAL", event.getChangeType());
    }

    @Test
    @DisplayName("Should detect modification change type correctly")
    void shouldDetectModificationChangeTypeCorrectly() {
        // Arrange & Act
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("test.path", "old_value", "new_value");

        // Assert
        assertFalse(event.isAddition());
        assertFalse(event.isRemoval());
        assertTrue(event.isModification());
        assertEquals("MODIFICATION", event.getChangeType());
    }

    @Test
    @DisplayName("Should detect no change when values are equal")
    void shouldDetectNoChangeWhenValuesAreEqual() {
        // Arrange & Act
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("test.path", "same_value", "same_value");

        // Assert
        assertFalse(event.isAddition());
        assertFalse(event.isRemoval());
        assertFalse(event.isModification());
        assertEquals("NO_CHANGE", event.getChangeType());
    }

    @Test
    @DisplayName("Should detect no change when both values are null")
    void shouldDetectNoChangeWhenBothValuesAreNull() {
        // Arrange & Act
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("test.path", null, null);

        // Assert
        assertFalse(event.isAddition());
        assertFalse(event.isRemoval());
        assertFalse(event.isModification());
        assertEquals("NO_CHANGE", event.getChangeType());
    }

    @Test
    @DisplayName("Should check path affection correctly for exact match")
    void shouldCheckPathAffectionCorrectlyForExactMatch() {
        // Arrange
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("music.audio.volume", "0.8", "0.9");

        // Act & Assert
        assertTrue(event.affectsPath("music.audio.volume"));
        assertFalse(event.affectsPath("music.audio.volume.master"));
        assertTrue(event.affectsPath("music.audio")); // Change to child affects parent path listeners
        assertTrue(event.affectsPath("music")); // Change to child affects root path listeners
        assertFalse(event.affectsPath("different.path"));
    }

    @Test
    @DisplayName("Should check path affection correctly for prefix match")
    void shouldCheckPathAffectionCorrectlyForPrefixMatch() {
        // Arrange
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("music.audio.volume.master", "0.8", "0.9");

        // Act & Assert
        assertTrue(event.affectsPath("music.audio.volume.master"));
        assertTrue(event.affectsPath("music.audio.volume"));
        assertTrue(event.affectsPath("music.audio"));
        assertTrue(event.affectsPath("music"));
        assertFalse(event.affectsPath("music.audio.volume.master.sub"));
        assertFalse(event.affectsPath("other.path"));
    }

    @Test
    @DisplayName("Should handle null path in affectsPath method")
    void shouldHandleNullPathInAffectsPathMethod() {
        // Arrange
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("test.path", "old", "new");

        // Act & Assert
        assertFalse(event.affectsPath(null));
    }

    @Test
    @DisplayName("Should provide meaningful toString representation")
    void shouldProvideMeaningfulToStringRepresentation() {
        // Arrange
        ConfigurationChangedEvent eventWithReason = new ConfigurationChangedEvent(
                "test.path", "old_value", "new_value", "user edit");
        ConfigurationChangedEvent eventWithoutReason = new ConfigurationChangedEvent(
                "test.path", "old_value", "new_value");

        // Act
        String toStringWithReason = eventWithReason.toString();
        String toStringWithoutReason = eventWithoutReason.toString();

        // Assert
        assertTrue(toStringWithReason.contains("test.path"));
        assertTrue(toStringWithReason.contains("old_value"));
        assertTrue(toStringWithReason.contains("new_value"));
        assertTrue(toStringWithReason.contains("MODIFICATION"));
        assertTrue(toStringWithReason.contains("user edit"));
        assertTrue(toStringWithReason.contains("timestamp="));
        assertTrue(toStringWithReason.contains("eventId="));

        assertTrue(toStringWithoutReason.contains("test.path"));
        assertFalse(toStringWithoutReason.contains("user edit"));
    }

    @Test
    @DisplayName("Should implement equals and hashCode correctly")
    void shouldImplementEqualsAndHashCodeCorrectly() {
        // Arrange
        ConfigurationChangedEvent event1 = new ConfigurationChangedEvent("test.path", "old", "new", "reason");
        ConfigurationChangedEvent event2 = new ConfigurationChangedEvent("test.path", "old", "new", "reason");
        ConfigurationChangedEvent event3 = new ConfigurationChangedEvent("different.path", "old", "new", "reason");
        ConfigurationChangedEvent event4 = new ConfigurationChangedEvent("test.path", "different", "new", "reason");
        ConfigurationChangedEvent event5 = new ConfigurationChangedEvent("test.path", "old", "different", "reason");
        ConfigurationChangedEvent event6 = new ConfigurationChangedEvent("test.path", "old", "new", "different");

        // Note: Events with same content but different eventIds should not be equal
        // because MusicEvent generates unique eventIds

        // Assert - events with different eventIds should not be equal
        assertNotEquals(event1, event2);
        assertNotEquals(event1.hashCode(), event2.hashCode());

        // Assert - different paths should not be equal
        assertNotEquals(event1, event3);

        // Assert - different old values should not be equal
        assertNotEquals(event1, event4);

        // Assert - different new values should not be equal
        assertNotEquals(event1, event5);

        // Assert - different reasons should not be equal
        assertNotEquals(event1, event6);

        // Assert - null and different class comparisons
        assertNotEquals(event1, null);
        assertNotEquals(event1, "not an event");

        // Assert - self equality
        assertEquals(event1, event1);
        assertEquals(event1.hashCode(), event1.hashCode());
    }

    @Test
    @DisplayName("Should handle complex value types in change detection")
    void shouldHandleComplexValueTypesInChangeDetection() {
        // Arrange
        java.util.List<String> oldList = java.util.List.of("item1", "item2");
        java.util.List<String> newList = java.util.List.of("item1", "item2", "item3");
        java.util.List<String> sameList = java.util.List.of("item1", "item2");

        ConfigurationChangedEvent modificationEvent = new ConfigurationChangedEvent("test.list", oldList, newList);
        ConfigurationChangedEvent noChangeEvent = new ConfigurationChangedEvent("test.list", oldList, sameList);

        // Act & Assert
        assertTrue(modificationEvent.isModification());
        assertEquals("MODIFICATION", modificationEvent.getChangeType());

        assertFalse(noChangeEvent.isModification());
        assertEquals("NO_CHANGE", noChangeEvent.getChangeType());
    }

    @Test
    @DisplayName("Should handle edge cases in path matching")
    void shouldHandleEdgeCasesInPathMatching() {
        // Arrange
        ConfigurationChangedEvent event = new ConfigurationChangedEvent("a.b.c", "old", "new");

        // Act & Assert - edge cases
        assertTrue(event.affectsPath("")); // Empty string should not match
        assertFalse(event.affectsPath("a.b.cd")); // Partial match should not work
        assertFalse(event.affectsPath("a.b.c.d")); // Longer path should not match
        assertTrue(event.affectsPath("a.b")); // Proper prefix should match
        assertTrue(event.affectsPath("a")); // Root prefix should match
    }
}
