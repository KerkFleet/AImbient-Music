package com.kerkfleet.aimbientmusic.processing.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests for PipelineResult class.
 * 
 * This test ensures that PipelineResult correctly encapsulates stage
 * execution results and provides proper factory methods.
 * 
 * @author KerkFleet
 */
class PipelineResultTest {

    @Test
    @DisplayName("Should create successful continue result with data")
    void shouldCreateSuccessfulContinueResultWithData() {
        String data = "test-data";

        PipelineResult<String> result = PipelineResult.continueWith(data);

        assertEquals(PipelineResult.ResultType.CONTINUE, result.getType());
        assertTrue(result.shouldContinue());
        assertFalse(result.shouldStop());
        assertFalse(result.isError());
        assertTrue(result.isSuccess());

        assertTrue(result.getData().isPresent());
        assertEquals(data, result.getData().get());

        assertFalse(result.getMessage().isPresent());
        assertFalse(result.getCause().isPresent());
    }

    @Test
    @DisplayName("Should create successful continue result with data and message")
    void shouldCreateSuccessfulContinueResultWithDataAndMessage() {
        String data = "test-data";
        String message = "Processing completed successfully";

        PipelineResult<String> result = PipelineResult.continueWith(data, message);

        assertEquals(PipelineResult.ResultType.CONTINUE, result.getType());
        assertTrue(result.shouldContinue());
        assertTrue(result.isSuccess());

        assertTrue(result.getData().isPresent());
        assertEquals(data, result.getData().get());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());
    }

    @Test
    @DisplayName("Should create stop result with message")
    void shouldCreateStopResultWithMessage() {
        String message = "Pipeline stopped due to cooldown";

        PipelineResult<String> result = PipelineResult.stop(message);

        assertEquals(PipelineResult.ResultType.STOP, result.getType());
        assertFalse(result.shouldContinue());
        assertTrue(result.shouldStop());
        assertFalse(result.isError());
        assertTrue(result.isSuccess());

        assertFalse(result.getData().isPresent());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());

        assertFalse(result.getCause().isPresent());
    }

    @Test
    @DisplayName("Should create stop result with data and message")
    void shouldCreateStopResultWithDataAndMessage() {
        String data = "partial-data";
        String message = "Pipeline stopped with partial results";

        PipelineResult<String> result = PipelineResult.stop(data, message);

        assertEquals(PipelineResult.ResultType.STOP, result.getType());
        assertTrue(result.shouldStop());
        assertTrue(result.isSuccess());

        assertTrue(result.getData().isPresent());
        assertEquals(data, result.getData().get());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());
    }

    @Test
    @DisplayName("Should create error result with message")
    void shouldCreateErrorResultWithMessage() {
        String message = "Processing failed";

        PipelineResult<String> result = PipelineResult.error(message);

        assertEquals(PipelineResult.ResultType.ERROR, result.getType());
        assertFalse(result.shouldContinue());
        assertFalse(result.shouldStop());
        assertTrue(result.isError());
        assertFalse(result.isSuccess());

        assertFalse(result.getData().isPresent());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());

        assertFalse(result.getCause().isPresent());
    }

    @Test
    @DisplayName("Should create error result with message and cause")
    void shouldCreateErrorResultWithMessageAndCause() {
        String message = "Processing failed due to exception";
        Exception cause = new RuntimeException("Test exception");

        PipelineResult<String> result = PipelineResult.error(message, cause);

        assertEquals(PipelineResult.ResultType.ERROR, result.getType());
        assertTrue(result.isError());
        assertFalse(result.isSuccess());

        assertTrue(result.getMessage().isPresent());
        assertEquals(message, result.getMessage().get());

        assertTrue(result.getCause().isPresent());
        assertEquals(cause, result.getCause().get());
    }

    @Test
    @DisplayName("Should handle null data gracefully")
    void shouldHandleNullDataGracefully() {
        PipelineResult<String> result = PipelineResult.continueWith(null);

        assertTrue(result.shouldContinue());
        assertFalse(result.getData().isPresent());
    }

    @Test
    @DisplayName("Should have proper toString implementation")
    void shouldHaveProperToStringImplementation() {
        PipelineResult<String> continueResult = PipelineResult.continueWith("data", "message");
        String continueString = continueResult.toString();

        assertTrue(continueString.contains("CONTINUE"));
        assertTrue(continueString.contains("data"));
        assertTrue(continueString.contains("message"));

        PipelineResult<String> errorResult = PipelineResult.error("error message", new RuntimeException());
        String errorString = errorResult.toString();

        assertTrue(errorString.contains("ERROR"));
        assertTrue(errorString.contains("error message"));
        assertTrue(errorString.contains("RuntimeException"));
    }

    @Test
    @DisplayName("Should implement equals and hashCode correctly")
    void shouldImplementEqualsAndHashCodeCorrectly() {
        PipelineResult<String> result1 = PipelineResult.continueWith("data", "message");
        PipelineResult<String> result2 = PipelineResult.continueWith("data", "message");
        PipelineResult<String> result3 = PipelineResult.continueWith("different", "message");

        assertEquals(result1, result2);
        assertEquals(result1.hashCode(), result2.hashCode());

        assertNotEquals(result1, result3);
        assertNotEquals(result1.hashCode(), result3.hashCode());

        assertNotEquals(result1, null);
        assertNotEquals(result1, "not a pipeline result");
    }

    @Test
    @DisplayName("Should handle different data types")
    void shouldHandleDifferentDataTypes() {
        PipelineResult<Integer> intResult = PipelineResult.continueWith(42);
        PipelineResult<Boolean> boolResult = PipelineResult.continueWith(true);

        assertTrue(intResult.getData().isPresent());
        assertEquals(42, intResult.getData().get());

        assertTrue(boolResult.getData().isPresent());
        assertEquals(true, boolResult.getData().get());
    }

}