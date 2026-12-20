package com.kerkfleet.aimbientmusic.foundation.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for PipelineErrorEvent.
 * 
 * Tests the specific functionality of pipeline error events including:
 * - Event creation and validation
 * - Exception handling and metadata
 * - Error recovery flags
 * - Error classification
 * 
 * @author KerkFleet
 */
class PipelineErrorEventTest {

    @Test
    @DisplayName("Should create event with stage name and exception")
    void shouldCreateEventWithStageNameAndException() {
        // Arrange
        Exception testException = new RuntimeException("Test error");

        // Act
        PipelineErrorEvent event = new PipelineErrorEvent("TestStage", testException);

        // Assert
        assertEquals("TestStage", event.getStageName());
        assertSame(testException, event.getException());
        assertEquals("Test error", event.getErrorMessage());
        assertTrue(event.isRecoverable(), "Default should be recoverable");
        assertFalse(event.isCritical(), "Should not be critical if recoverable");
        assertEquals("RuntimeException", event.getExceptionType());
    }

    @Test
    @DisplayName("Should create event with custom message and recovery flag")
    void shouldCreateEventWithCustomMessageAndRecoveryFlag() {
        // Arrange
        Exception testException = new IllegalArgumentException("Original message");

        // Act
        PipelineErrorEvent event = new PipelineErrorEvent(
                "ValidationStage",
                testException,
                "Custom error description",
                false);

        // Assert
        assertEquals("ValidationStage", event.getStageName());
        assertSame(testException, event.getException());
        assertEquals("Custom error description", event.getErrorMessage());
        assertFalse(event.isRecoverable());
        assertTrue(event.isCritical(), "Should be critical if not recoverable");
        assertEquals("IllegalArgumentException", event.getExceptionType());
    }

    @Test
    @DisplayName("Should throw exception for null stage name")
    void shouldThrowExceptionForNullStageName() {
        // Arrange
        Exception testException = new RuntimeException("Test error");

        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new PipelineErrorEvent(null, testException),
                "Should throw IllegalArgumentException for null stage name");
        assertEquals("Stage name cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should throw exception for null exception")
    void shouldThrowExceptionForNullException() {
        // Act & Assert
        // The constructor tries to call exception.getMessage() which will throw
        // NullPointerException first
        assertThrows(
                NullPointerException.class,
                () -> new PipelineErrorEvent("TestStage", null),
                "Should throw NullPointerException when trying to get message from null exception");
    }

    @Test
    @DisplayName("Should throw exception for null error message in full constructor")
    void shouldThrowExceptionForNullErrorMessageInFullConstructor() {
        // Arrange
        Exception testException = new RuntimeException("Test error");

        // Act & Assert
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new PipelineErrorEvent("TestStage", testException, null, true),
                "Should throw IllegalArgumentException for null error message");
        assertEquals("Error message cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should handle different exception types correctly")
    void shouldHandleDifferentExceptionTypesCorrectly() {
        // Test various exception types
        Exception runtimeException = new RuntimeException("Runtime error");
        Exception illegalArgumentException = new IllegalArgumentException("Illegal argument");
        Exception ioException = new java.io.IOException("IO error");
        Exception customException = new CustomTestException("Custom error");

        PipelineErrorEvent event1 = new PipelineErrorEvent("Stage1", runtimeException);
        PipelineErrorEvent event2 = new PipelineErrorEvent("Stage2", illegalArgumentException);
        PipelineErrorEvent event3 = new PipelineErrorEvent("Stage3", ioException);
        PipelineErrorEvent event4 = new PipelineErrorEvent("Stage4", customException);

        // Assert
        assertEquals("RuntimeException", event1.getExceptionType());
        assertEquals("IllegalArgumentException", event2.getExceptionType());
        assertEquals("IOException", event3.getExceptionType());
        assertEquals("CustomTestException", event4.getExceptionType());

        assertEquals("Runtime error", event1.getErrorMessage());
        assertEquals("Illegal argument", event2.getErrorMessage());
        assertEquals("IO error", event3.getErrorMessage());
        assertEquals("Custom error", event4.getErrorMessage());
    }

    @Test
    @DisplayName("Should handle exception with null message")
    void shouldHandleExceptionWithNullMessage() {
        // Arrange
        Exception exceptionWithNullMessage = new RuntimeException((String) null);

        // Act & Assert
        // The convenience constructor calls the full constructor which validates the
        // error message cannot be null
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> new PipelineErrorEvent("TestStage", exceptionWithNullMessage),
                "Should throw IllegalArgumentException when exception message is null");
        assertEquals("Error message cannot be null", exception.getMessage());
    }

    @Test
    @DisplayName("Should correctly identify critical vs recoverable errors")
    void shouldCorrectlyIdentifyCriticalVsRecoverableErrors() {
        // Arrange
        Exception testException = new RuntimeException("Test error");

        // Act
        PipelineErrorEvent recoverableEvent = new PipelineErrorEvent(
                "TestStage", testException, "Recoverable error", true);
        PipelineErrorEvent criticalEvent = new PipelineErrorEvent(
                "TestStage", testException, "Critical error", false);

        // Assert
        assertTrue(recoverableEvent.isRecoverable());
        assertFalse(recoverableEvent.isCritical());

        assertFalse(criticalEvent.isRecoverable());
        assertTrue(criticalEvent.isCritical());
    }

    @Test
    @DisplayName("Should provide meaningful toString representation")
    void shouldProvideMeaningfulToStringRepresentation() {
        // Arrange
        Exception testException = new IllegalStateException("Invalid state");
        PipelineErrorEvent event = new PipelineErrorEvent(
                "StateValidationStage",
                testException,
                "State validation failed",
                false);

        // Act
        String toString = event.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("PipelineErrorEvent"));
        assertTrue(toString.contains("StateValidationStage"));
        assertTrue(toString.contains("IllegalStateException"));
        assertTrue(toString.contains("recoverable=false"));
        assertTrue(toString.contains("State validation failed"));
        assertTrue(toString.contains(event.getEventId().toString().substring(0, 8)));
    }

    @Test
    @DisplayName("Should be immutable after creation")
    void shouldBeImmutableAfterCreation() {
        // Arrange
        Exception testException = new RuntimeException("Test error");
        PipelineErrorEvent event = new PipelineErrorEvent(
                "TestStage",
                testException,
                "Test message",
                true);

        String originalStageName = event.getStageName();
        Exception originalException = event.getException();
        String originalErrorMessage = event.getErrorMessage();
        boolean originalRecoverable = event.isRecoverable();
        String originalExceptionType = event.getExceptionType();

        // Act - Multiple calls to getters
        String stageName1 = event.getStageName();
        String stageName2 = event.getStageName();
        Exception exception1 = event.getException();
        Exception exception2 = event.getException();
        String errorMessage1 = event.getErrorMessage();
        String errorMessage2 = event.getErrorMessage();
        boolean recoverable1 = event.isRecoverable();
        boolean recoverable2 = event.isRecoverable();
        String exceptionType1 = event.getExceptionType();
        String exceptionType2 = event.getExceptionType();

        // Assert
        assertSame(originalStageName, stageName1);
        assertSame(originalStageName, stageName2);
        assertSame(originalException, exception1);
        assertSame(originalException, exception2);
        assertSame(originalErrorMessage, errorMessage1);
        assertSame(originalErrorMessage, errorMessage2);
        assertEquals(originalRecoverable, recoverable1);
        assertEquals(originalRecoverable, recoverable2);
        assertEquals(originalExceptionType, exceptionType1);
        assertEquals(originalExceptionType, exceptionType2);
    }

    @Test
    @DisplayName("Should handle nested exceptions correctly")
    void shouldHandleNestedExceptionsCorrectly() {
        // Arrange
        Exception rootCause = new IllegalArgumentException("Root cause");
        Exception wrapperException = new RuntimeException("Wrapper exception", rootCause);

        // Act
        PipelineErrorEvent event = new PipelineErrorEvent("TestStage", wrapperException);

        // Assert
        assertEquals("TestStage", event.getStageName());
        assertSame(wrapperException, event.getException());
        assertEquals("Wrapper exception", event.getErrorMessage());
        assertEquals("RuntimeException", event.getExceptionType());

        // The root cause should be accessible through the exception
        assertSame(rootCause, event.getException().getCause());
    }

    @Test
    @DisplayName("Should inherit base event functionality")
    void shouldInheritBaseEventFunctionality() {
        // Arrange
        Exception testException = new RuntimeException("Test error");

        // Act
        PipelineErrorEvent event = new PipelineErrorEvent("TestStage", testException);

        // Assert
        assertNotNull(event.getEventId());
        assertNotNull(event.getTimestamp());
        assertTrue(event.getAgeMillis() >= 0);
        assertEquals("PipelineErrorEvent", event.getEventType());
    }

    @Test
    @DisplayName("Should handle empty stage name")
    void shouldHandleEmptyStageNameGracefully() {
        // Arrange
        Exception testException = new RuntimeException("Test error");

        // Act
        PipelineErrorEvent event = new PipelineErrorEvent("", testException);

        // Assert
        assertEquals("", event.getStageName());
        assertSame(testException, event.getException());
    }

    /**
     * Custom exception class for testing.
     */
    private static class CustomTestException extends Exception {
        public CustomTestException(String message) {
            super(message);
        }
    }
}
