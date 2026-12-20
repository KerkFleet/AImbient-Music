package com.kerkfleet.aimbientmusic.foundation.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// No longer importing MusicState since Foundation layer events use String representations
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for StateTransitionEvent.
 * 
 * Tests the specific functionality of state transition events including:
 * - Event creation and validation
 * - State transition tracking
 * - Success/failure handling
 * - Special transition types (initial, no-op)
 * 
 * @author KerkFleet
 */
class StateTransitionEventTest {

    @Test
    @DisplayName("Should create event with valid states and reason")
    void shouldCreateEventWithValidStatesAndReason() {
        // Act
        StateTransitionEvent event = new StateTransitionEvent(
                "idle.monitoring",
                "active.evaluating.checking_cooldown",
                "Context change detected",
                true);

        // Assert
        assertEquals("idle.monitoring", event.getFromState());
        assertEquals("active.evaluating.checking_cooldown", event.getToState());
        assertEquals("Context change detected", event.getReason());
        assertTrue(event.isSuccessful());
        assertFalse(event.isInitialTransition());
        assertTrue(event.isStateChange());
    }

    @Test
    @DisplayName("Should create event using convenience constructor for successful transitions")
    void shouldCreateEventUsingConvenienceConstructorForSuccessfulTransitions() {
        // Act
        StateTransitionEvent event = new StateTransitionEvent(
                "idle.monitoring",
                "active.evaluating.checking_cooldown",
                "Context change detected");

        // Assert
        assertEquals("idle.monitoring", event.getFromState());
        assertEquals("active.evaluating.checking_cooldown", event.getToState());
        assertEquals("Context change detected", event.getReason());
        assertTrue(event.isSuccessful(), "Convenience constructor should default to successful");
    }

    @Test
    @DisplayName("Should handle initial state transition with null fromState")
    void shouldHandleInitialStateTransitionWithNullFromState() {
        // Act
        StateTransitionEvent event = new StateTransitionEvent(
                null,
                "idle.monitoring",
                "System initialization");

        // Assert
        assertNull(event.getFromState());
        assertEquals("idle.monitoring", event.getToState());
        assertEquals("System initialization", event.getReason());
        assertTrue(event.isInitialTransition());
        assertTrue(event.isStateChange()); // null to something is a change
    }

    @Test
    @DisplayName("Should handle failed state transition")
    void shouldHandleFailedStateTransition() {
        // Act
        StateTransitionEvent event = new StateTransitionEvent(
                "idle.monitoring",
                "idle.cooldown_waiting",
                "Transition blocked by cooldown",
                false);

        // Assert
        assertEquals("idle.monitoring", event.getFromState());
        assertEquals("idle.cooldown_waiting", event.getToState());
        assertEquals("Transition blocked by cooldown", event.getReason());
        assertFalse(event.isSuccessful());
        assertFalse(event.isInitialTransition());
        assertTrue(event.isStateChange());
    }

    @Test
    @DisplayName("Should handle no-op transition (same state)")
    void shouldHandleNoOpTransition() {
        // Act
        StateTransitionEvent event = new StateTransitionEvent(
                "idle.monitoring",
                "idle.monitoring",
                "No state change needed");

        // Assert
        assertEquals("idle.monitoring", event.getFromState());
        assertEquals("idle.monitoring", event.getToState());
        assertEquals("No state change needed", event.getReason());
        assertTrue(event.isSuccessful());
        assertFalse(event.isInitialTransition());
        assertFalse(event.isStateChange(), "Same state should not be considered a change");
    }

    @Test
    @DisplayName("Should throw exception for null toState")
    void shouldThrowExceptionForNullToState() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new StateTransitionEvent("idle.monitoring", null, "Invalid transition"),
                "Should throw IllegalArgumentException for null toState");
        assertEquals("To state cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for null reason")
    void shouldThrowExceptionForNullReason() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new StateTransitionEvent(
                        "idle.monitoring",
                        "active.evaluating.checking_cooldown",
                        null),
                "Should throw IllegalArgumentException for null reason");
        assertEquals("Reason cannot be null or empty", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for empty reason")
    void shouldThrowExceptionForEmptyReason() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new StateTransitionEvent(
                        "idle.monitoring",
                        "active.evaluating.checking_cooldown",
                        ""),
                "Should throw IllegalArgumentException for empty reason");
        assertEquals("Reason cannot be null or empty", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for whitespace-only reason")
    void shouldThrowExceptionForWhitespaceOnlyReason() {
        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new StateTransitionEvent(
                        "idle.monitoring",
                        "active.evaluating.checking_cooldown",
                        "   \t\n  "),
                "Should throw IllegalArgumentException for whitespace-only reason");
        assertEquals("Reason cannot be null or empty", exception.getMessage());
    }

    @Test
    @DisplayName("Should provide meaningful toString for regular transition")
    void shouldProvideMeaningfulToStringForRegularTransition() {
        // Arrange
        StateTransitionEvent event = new StateTransitionEvent(
                "idle.monitoring",
                "active.evaluating.checking_cooldown",
                "Context change detected",
                true);

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("StateTransitionEvent"));
        assertTrue(toString.contains("idle.monitoring"));
        assertTrue(toString.contains("active.evaluating.checking_cooldown"));
        assertTrue(toString.contains("Context change detected"));
        assertTrue(toString.contains("successful=true"));
        assertTrue(toString.contains(event.getEventId().toString().substring(0, 8)));
    }

    @Test
    @DisplayName("Should provide meaningful toString for initial transition")
    void shouldProvideMeaningfulToStringForInitialTransition() {
        // Arrange
        StateTransitionEvent event = new StateTransitionEvent(
                null,
                "idle.monitoring",
                "System initialization");

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("StateTransitionEvent"));
        assertTrue(toString.contains("INITIAL ->"));
        assertTrue(toString.contains("idle.monitoring"));
        assertTrue(toString.contains("System initialization"));
        assertTrue(toString.contains("successful=true"));
    }

    @Test
    @DisplayName("Should provide meaningful toString for failed transition")
    void shouldProvideMeaningfulToStringForFailedTransition() {
        // Arrange
        StateTransitionEvent event = new StateTransitionEvent(
                "idle.monitoring",
                "idle.cooldown_waiting",
                "Transition blocked",
                false);

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("StateTransitionEvent"));
        assertTrue(toString.contains("idle.monitoring"));
        assertTrue(toString.contains("idle.cooldown_waiting"));
        assertTrue(toString.contains("Transition blocked"));
        assertTrue(toString.contains("successful=false"));
    }

    @Test
    @DisplayName("Should be immutable after creation")
    void shouldBeImmutableAfterCreation() {
        // Arrange
        StateTransitionEvent event = new StateTransitionEvent(
                "idle.monitoring",
                "active.evaluating.checking_cooldown",
                "Test transition");

        String originalFromState = event.getFromState();
        String originalToState = event.getToState();
        String originalReason = event.getReason();
        boolean originalSuccessful = event.isSuccessful();

        // Act - Multiple calls to getters
        String fromState1 = event.getFromState();
        String fromState2 = event.getFromState();
        String toState1 = event.getToState();
        String toState2 = event.getToState();
        String reason1 = event.getReason();
        String reason2 = event.getReason();
        boolean successful1 = event.isSuccessful();
        boolean successful2 = event.isSuccessful();

        // Assert
        assertSame(originalFromState, fromState1);
        assertSame(originalFromState, fromState2);
        assertSame(originalToState, toState1);
        assertSame(originalToState, toState2);
        assertSame(originalReason, reason1);
        assertSame(originalReason, reason2);
        assertEquals(originalSuccessful, successful1);
        assertEquals(originalSuccessful, successful2);
    }

    @Test
    @DisplayName("Should handle all state transition types")
    void shouldHandleAllStateTransitionTypes() {
        // Test transitions between different state categories
        StateTransitionEvent idleToEvaluating = new StateTransitionEvent(
                "idle.monitoring",
                "active.evaluating.checking_cooldown",
                "Start evaluation");

        StateTransitionEvent evaluatingToProcessing = new StateTransitionEvent(
                "active.evaluating.selecting_track",
                "active.processing.generating_track",
                "Begin processing");

        StateTransitionEvent processingToPlaying = new StateTransitionEvent(
                "active.processing.preparing_playback",
                "active.playing.audio_active",
                "Start playback");

        StateTransitionEvent playingToIdle = new StateTransitionEvent(
                "active.playing.audio_active",
                "idle.monitoring",
                "Music finished");

        // Assert all transitions are valid
        assertTrue(idleToEvaluating.isStateChange());
        assertTrue(evaluatingToProcessing.isStateChange());
        assertTrue(processingToPlaying.isStateChange());
        assertTrue(playingToIdle.isStateChange());

        // All should be successful by default
        assertTrue(idleToEvaluating.isSuccessful());
        assertTrue(evaluatingToProcessing.isSuccessful());
        assertTrue(processingToPlaying.isSuccessful());
        assertTrue(playingToIdle.isSuccessful());
    }

    @Test
    @DisplayName("Should inherit base event functionality")
    void shouldInheritBaseEventFunctionality() {
        // Act
        StateTransitionEvent event = new StateTransitionEvent(
                "idle.monitoring",
                "active.evaluating.checking_cooldown",
                "Test transition");

        // Assert
        assertNotNull(event.getEventId());
        assertNotNull(event.getTimestamp());
        assertTrue(event.getAgeMillis() >= 0);
        assertEquals("StateTransitionEvent", event.getEventType());
    }
}
