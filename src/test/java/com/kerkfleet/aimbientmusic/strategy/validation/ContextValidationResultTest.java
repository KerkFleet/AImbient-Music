package com.kerkfleet.aimbientmusic.strategy.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for ContextValidationResult.
 * 
 * Tests the validation result encapsulation functionality to ensure
 * proper result handling and status reporting.
 * 
 * @author KerkFleet
 */
class ContextValidationResultTest {

    @Test
    @DisplayName("Should create successful validation result")
    void shouldCreateSuccessfulValidationResult() {
        // Arrange
        String summary = "All checks passed";
        long validationTime = 15L;

        // Act
        ContextValidationResult result = ContextValidationResult.success(summary, validationTime);

        // Assert
        assertEquals(ContextValidationResult.ValidationStatus.VALID, result.getStatus());
        assertTrue(result.isValid());
        assertFalse(result.isInvalid());
        assertFalse(result.hasErrors());
        assertFalse(result.hasWarnings());
        assertEquals(summary, result.getSummary());
        assertEquals(validationTime, result.getValidationTimeMs());
        assertTrue(result.getErrors().isEmpty());
        assertTrue(result.getWarnings().isEmpty());
        assertEquals(0, result.getIssueCount());
    }

    @Test
    @DisplayName("Should create successful validation result with warnings")
    void shouldCreateSuccessfulValidationResultWithWarnings() {
        // Arrange
        List<String> warnings = Arrays.asList("Optional field missing", "Context is old");
        String summary = "Passed with warnings";
        long validationTime = 25L;

        // Act
        ContextValidationResult result = ContextValidationResult.successWithWarnings(
                warnings, summary, validationTime);

        // Assert
        assertEquals(ContextValidationResult.ValidationStatus.VALID_WITH_WARNINGS, result.getStatus());
        assertTrue(result.isValid());
        assertFalse(result.isInvalid());
        assertFalse(result.hasErrors());
        assertTrue(result.hasWarnings());
        assertEquals(summary, result.getSummary());
        assertEquals(validationTime, result.getValidationTimeMs());
        assertTrue(result.getErrors().isEmpty());
        assertEquals(warnings, result.getWarnings());
        assertEquals(2, result.getIssueCount());
    }

    @Test
    @DisplayName("Should create failed validation result")
    void shouldCreateFailedValidationResult() {
        // Arrange
        List<String> errors = Arrays.asList("Required field missing", "Invalid range");
        String summary = "Validation failed";
        long validationTime = 30L;

        // Act
        ContextValidationResult result = ContextValidationResult.failure(errors, summary, validationTime);

        // Assert
        assertEquals(ContextValidationResult.ValidationStatus.INVALID, result.getStatus());
        assertFalse(result.isValid());
        assertTrue(result.isInvalid());
        assertTrue(result.hasErrors());
        assertFalse(result.hasWarnings());
        assertEquals(summary, result.getSummary());
        assertEquals(validationTime, result.getValidationTimeMs());
        assertEquals(errors, result.getErrors());
        assertTrue(result.getWarnings().isEmpty());
        assertEquals(2, result.getIssueCount());
    }

    @Test
    @DisplayName("Should create failed validation result with warnings")
    void shouldCreateFailedValidationResultWithWarnings() {
        // Arrange
        List<String> errors = Arrays.asList("Critical error");
        List<String> warnings = Arrays.asList("Minor warning");
        String summary = "Failed with warnings";
        long validationTime = 35L;

        // Act
        ContextValidationResult result = ContextValidationResult.failure(
                errors, warnings, summary, validationTime);

        // Assert
        assertEquals(ContextValidationResult.ValidationStatus.INVALID, result.getStatus());
        assertFalse(result.isValid());
        assertTrue(result.isInvalid());
        assertTrue(result.hasErrors());
        assertTrue(result.hasWarnings());
        assertEquals(summary, result.getSummary());
        assertEquals(validationTime, result.getValidationTimeMs());
        assertEquals(errors, result.getErrors());
        assertEquals(warnings, result.getWarnings());
        assertEquals(2, result.getIssueCount());
    }

    @Test
    @DisplayName("Should be immutable and defensive")
    void shouldBeImmutableAndDefensive() {
        // Arrange
        List<String> originalErrors = new ArrayList<>(Arrays.asList("Error 1", "Error 2"));
        List<String> originalWarnings = new ArrayList<>(Arrays.asList("Warning 1"));

        // Act
        ContextValidationResult result = ContextValidationResult.failure(
                originalErrors, originalWarnings, "Test", 10L);

        // Try to modify the returned lists - should throw UnsupportedOperationException
        Exception exception1 = assertThrows(UnsupportedOperationException.class, () -> {
            result.getErrors().add("New error");
        });
        assertNotNull(exception1);

        Exception exception2 = assertThrows(UnsupportedOperationException.class, () -> {
            result.getWarnings().add("New warning");
        });
        assertNotNull(exception2);

        // Modify original lists
        originalErrors.add("New error");
        originalWarnings.add("New warning");

        // Assert - result should be unchanged
        assertEquals(2, result.getErrors().size());
        assertEquals(1, result.getWarnings().size());
    }

    @Test
    @DisplayName("Should generate detailed description")
    void shouldGenerateDetailedDescription() {
        // Arrange
        List<String> errors = Arrays.asList("Error 1", "Error 2");
        List<String> warnings = Arrays.asList("Warning 1");
        ContextValidationResult result = ContextValidationResult.failure(
                errors, warnings, "Test summary", 42L);

        // Act
        String description = result.getDetailedDescription();

        // Assert
        assertNotNull(description);
        assertTrue(description.contains("INVALID"));
        assertTrue(description.contains("Test summary"));
        assertTrue(description.contains("Error 1"));
        assertTrue(description.contains("Error 2"));
        assertTrue(description.contains("Warning 1"));
        assertTrue(description.contains("42ms"));
        assertTrue(description.contains("Errors (2)"));
        assertTrue(description.contains("Warnings (1)"));
    }

    @Test
    @DisplayName("Should generate detailed description for success")
    void shouldGenerateDetailedDescriptionForSuccess() {
        // Arrange
        ContextValidationResult result = ContextValidationResult.success("All good", 5L);

        // Act
        String description = result.getDetailedDescription();

        // Assert
        assertNotNull(description);
        assertTrue(description.contains("VALID"));
        assertTrue(description.contains("All good"));
        assertTrue(description.contains("5ms"));
        assertFalse(description.contains("Errors"));
        assertFalse(description.contains("Warnings"));
    }

    @Test
    @DisplayName("Should handle null and empty values gracefully")
    void shouldHandleNullAndEmptyValuesGracefully() {
        // Test with null summary
        ContextValidationResult result1 = ContextValidationResult.success(null, 10L);
        assertNull(result1.getSummary());

        // Test with empty collections
        ContextValidationResult result2 = ContextValidationResult.successWithWarnings(
                Collections.emptyList(), "Empty warnings", 15L);
        assertTrue(result2.getWarnings().isEmpty());
        assertFalse(result2.hasWarnings());

        // Test detailed description with null summary
        String description = result1.getDetailedDescription();
        assertNotNull(description);
        assertFalse(description.contains("Summary:"));
    }

    @Test
    @DisplayName("Should implement equals and hashCode correctly")
    void shouldImplementEqualsAndHashCodeCorrectly() {
        // Arrange
        List<String> errors = Arrays.asList("Error");
        List<String> warnings = Arrays.asList("Warning");

        ContextValidationResult result1 = ContextValidationResult.failure(
                errors, warnings, "Test", 10L);
        ContextValidationResult result2 = ContextValidationResult.failure(
                Arrays.asList("Error"), Arrays.asList("Warning"), "Test", 10L);
        ContextValidationResult result3 = ContextValidationResult.failure(
                errors, warnings, "Different", 10L);

        // Assert
        assertEquals(result1, result2);
        assertEquals(result1.hashCode(), result2.hashCode());
        assertNotEquals(result1, result3);
        assertNotEquals(result1.hashCode(), result3.hashCode());

        // Test with null
        assertNotEquals(result1, null);
        assertNotEquals(result1, "not a result");
    }

    @Test
    @DisplayName("Should generate meaningful toString")
    void shouldGenerateMeaningfulToString() {
        // Arrange
        List<String> errors = Arrays.asList("Error 1", "Error 2");
        List<String> warnings = Arrays.asList("Warning 1");
        ContextValidationResult result = ContextValidationResult.failure(
                errors, warnings, "Test", 25L);

        // Act
        String toString = result.toString();

        // Assert
        assertNotNull(toString);
        assertTrue(toString.contains("INVALID"));
        assertTrue(toString.contains("errors=2"));
        assertTrue(toString.contains("warnings=1"));
        assertTrue(toString.contains("25ms"));
    }
}
