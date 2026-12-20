package com.kerkfleet.aimbientmusic.processing.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests for PipelineExecutionResult class.
 * 
 * This test ensures that PipelineExecutionResult correctly encapsulates
 * the final outcome of pipeline execution with proper factory methods.
 * 
 * @author KerkFleet
 */
class PipelineExecutionResultTest {

    @Test
    @DisplayName("Should create successful result with output and execution time")
    void shouldCreateSuccessfulResultWithOutputAndExecutionTime() {
        Object output = "final-output";
        long executionTime = 1500L;

        PipelineExecutionResult result = PipelineExecutionResult.success(output, executionTime);

        assertEquals(PipelineExecutionResult.ExecutionStatus.SUCCESS, result.getStatus());
        assertTrue(result.isSuccess());
        assertFalse(result.isStopped());
        assertFalse(result.isError());
        assertTrue(result.isCompleted());

        assertTrue(result.getFinalOutput().isPresent());
        assertEquals(output, result.getFinalOutput().get());

        assertEquals(executionTime, result.getExecutionTimeMs());
        assertFalse(result.getMessage().isPresent());
        assertFalse(result.getCause().isPresent());
    }

    @Test
    @DisplayName("Should create successful result with output, execution time, and message")
    void shouldCreateSuccessfulResultWithOutputExecutionTimeAndMessage() {
        Object output = "final-output";
        long executionTime = 2000L;
        String message = "Pipeline completed successfully";

        PipelineExecutionResult result = PipelineExecutionResult.success(output, executionTime, message);

        assertEquals(PipelineExecutionResult.ExecutionStatus.SUCCESS, result.getStatus());
        assertTrue(result.isSuccess());
        assertTrue(result.isCompleted());

        assertTrue(result.getFinalOutput().isPresent());
        assertEquals(output, result.getFinalOutput().get());

        assertEquals(executionTime, result.getExecutionTimeMs());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());
    }

    @Test
    @DisplayName("Should create stopped result with message and partial output")
    void shouldCreateStoppedResultWithMessageAndPartialOutput() {
        Object partialOutput = "partial-data";
        String message = "Pipeline stopped due to cooldown";

        PipelineExecutionResult result = PipelineExecutionResult.stopped(message, partialOutput);

        assertEquals(PipelineExecutionResult.ExecutionStatus.STOPPED, result.getStatus());
        assertFalse(result.isSuccess());
        assertTrue(result.isStopped());
        assertFalse(result.isError());
        assertTrue(result.isCompleted());

        assertTrue(result.getFinalOutput().isPresent());
        assertEquals(partialOutput, result.getFinalOutput().get());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());

        assertEquals(0L, result.getExecutionTimeMs()); // Stopped results have 0 execution time
    }

    @Test
    @DisplayName("Should create error result with message")
    void shouldCreateErrorResultWithMessage() {
        String message = "Pipeline execution failed";

        PipelineExecutionResult result = PipelineExecutionResult.error(message);

        assertEquals(PipelineExecutionResult.ExecutionStatus.ERROR, result.getStatus());
        assertFalse(result.isSuccess());
        assertFalse(result.isStopped());
        assertTrue(result.isError());
        assertFalse(result.isCompleted());

        assertFalse(result.getFinalOutput().isPresent());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());

        assertFalse(result.getCause().isPresent());
        assertEquals(0L, result.getExecutionTimeMs());
    }

    @Test
    @DisplayName("Should create error result with message and cause")
    void shouldCreateErrorResultWithMessageAndCause() {
        String message = "Pipeline failed due to exception";
        Exception cause = new RuntimeException("Test exception");

        PipelineExecutionResult result = PipelineExecutionResult.error(message, cause);

        assertEquals(PipelineExecutionResult.ExecutionStatus.ERROR, result.getStatus());
        assertTrue(result.isError());
        assertFalse(result.isCompleted());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());

        assertTrue(result.getCause().isPresent());
        assertEquals(cause, result.getCause().get());
    }

    @Test
    @DisplayName("Should track timestamp when result is created")
    void shouldTrackTimestampWhenResultIsCreated() {
        long beforeCreation = System.currentTimeMillis();

        PipelineExecutionResult result = PipelineExecutionResult.success("output", 1000L);

        long afterCreation = System.currentTimeMillis();
        long timestamp = result.getTimestamp();

        assertTrue(timestamp >= beforeCreation);
        assertTrue(timestamp <= afterCreation);
    }

    @Test
    @DisplayName("Should handle null output gracefully")
    void shouldHandleNullOutputGracefully() {
        PipelineExecutionResult result = PipelineExecutionResult.success(null, 500L);

        assertTrue(result.isSuccess());
        assertFalse(result.getFinalOutput().isPresent());
    }

    @Test
    @DisplayName("Should provide proper summary for different result types")
    void shouldProvideProperSummaryForDifferentResultTypes() {
        PipelineExecutionResult successResult = PipelineExecutionResult.success("output", 1500L, "All good");
        String successSummary = successResult.getSummary();
        assertTrue(successSummary.contains("success"));
        assertTrue(successSummary.contains("1500ms"));
        assertTrue(successSummary.contains("All good"));

        PipelineExecutionResult stoppedResult = PipelineExecutionResult.stopped("Cooldown not ready", null);
        String stoppedSummary = stoppedResult.getSummary();
        assertTrue(stoppedSummary.contains("stopped"));
        assertTrue(stoppedSummary.contains("Cooldown not ready"));

        PipelineExecutionResult errorResult = PipelineExecutionResult.error("Something went wrong");
        String errorSummary = errorResult.getSummary();
        assertTrue(errorSummary.contains("error"));
        assertTrue(errorSummary.contains("Something went wrong"));
    }

    @Test
    @DisplayName("Should have proper toString implementation")
    void shouldHaveProperToStringImplementation() {
        PipelineExecutionResult result = PipelineExecutionResult.success("test-output", 1200L, "Success message");
        String toString = result.toString();

        assertNotNull(toString);
        assertTrue(toString.contains("PipelineExecutionResult"));
        assertTrue(toString.contains("SUCCESS"));
        assertTrue(toString.contains("test-output"));
        assertTrue(toString.contains("Success message"));
        assertTrue(toString.contains("1200ms"));
        assertTrue(toString.contains("timestamp"));

        // Test error result toString
        Exception cause = new RuntimeException("Test error");
        PipelineExecutionResult errorResult = PipelineExecutionResult.error("Error message", cause);
        String errorToString = errorResult.toString();

        assertTrue(errorToString.contains("ERROR"));
        assertTrue(errorToString.contains("Error message"));
        assertTrue(errorToString.contains("RuntimeException"));
    }

    @Test
    @DisplayName("Should implement equals and hashCode correctly")
    void shouldImplementEqualsAndHashCodeCorrectly() {
        Object output = "test-output";
        long executionTime = 1000L;
        String message = "Test message";

        PipelineExecutionResult result1 = PipelineExecutionResult.success(output, executionTime, message);

        // Create second result with same parameters but different timestamp
        try {
            Thread.sleep(1); // Ensure different timestamp
        } catch (InterruptedException e) {
            // Ignore
        }
        PipelineExecutionResult result2 = PipelineExecutionResult.success(output, executionTime, message);

        // Results should not be equal due to different timestamps
        assertNotEquals(result1, result2);
        assertNotEquals(result1.hashCode(), result2.hashCode());

        // Test with null
        assertNotEquals(result1, null);
        assertNotEquals(result1, "not a result");

        // Test self-equality
        assertEquals(result1, result1);
        assertEquals(result1.hashCode(), result1.hashCode());
    }

    @Test
    @DisplayName("Should handle different output types")
    void shouldHandleDifferentOutputTypes() {
        PipelineExecutionResult stringResult = PipelineExecutionResult.success("string-output", 100L);
        PipelineExecutionResult intResult = PipelineExecutionResult.success(42, 200L);
        PipelineExecutionResult boolResult = PipelineExecutionResult.success(true, 300L);

        assertTrue(stringResult.getFinalOutput().isPresent());
        assertEquals("string-output", stringResult.getFinalOutput().get());

        assertTrue(intResult.getFinalOutput().isPresent());
        assertEquals(42, intResult.getFinalOutput().get());

        assertTrue(boolResult.getFinalOutput().isPresent());
        assertEquals(true, boolResult.getFinalOutput().get());
    }

    @Test
    @DisplayName("Should handle execution status enumeration correctly")
    void shouldHandleExecutionStatusEnumerationCorrectly() {
        // Test all status values
        PipelineExecutionResult successResult = PipelineExecutionResult.success("output", 1000L);
        assertEquals(PipelineExecutionResult.ExecutionStatus.SUCCESS, successResult.getStatus());

        PipelineExecutionResult stoppedResult = PipelineExecutionResult.stopped("stopped", null);
        assertEquals(PipelineExecutionResult.ExecutionStatus.STOPPED, stoppedResult.getStatus());

        PipelineExecutionResult errorResult = PipelineExecutionResult.error("error");
        assertEquals(PipelineExecutionResult.ExecutionStatus.ERROR, errorResult.getStatus());

        // Test status checking methods
        assertTrue(successResult.isSuccess());
        assertFalse(successResult.isStopped());
        assertFalse(successResult.isError());
        assertTrue(successResult.isCompleted());

        assertFalse(stoppedResult.isSuccess());
        assertTrue(stoppedResult.isStopped());
        assertFalse(stoppedResult.isError());
        assertTrue(stoppedResult.isCompleted());

        assertFalse(errorResult.isSuccess());
        assertFalse(errorResult.isStopped());
        assertTrue(errorResult.isError());
        assertFalse(errorResult.isCompleted());
    }
}