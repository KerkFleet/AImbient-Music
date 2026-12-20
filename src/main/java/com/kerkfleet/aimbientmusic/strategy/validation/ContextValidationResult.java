package com.kerkfleet.aimbientmusic.strategy.validation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Result of context validation containing success/failure status and details.
 * 
 * This class encapsulates the outcome of context validation, including
 * any validation errors, warnings, or success information. It provides
 * detailed feedback for debugging and error handling.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContextValidationResult {

    /**
     * Enumeration of validation result types.
     */
    public enum ValidationStatus {
        /** Context is valid and ready for processing */
        VALID,

        /** Context has warnings but can still be processed */
        VALID_WITH_WARNINGS,

        /** Context is invalid and cannot be processed */
        INVALID
    }

    private final ValidationStatus status;
    private final List<String> errors;
    private final List<String> warnings;
    private final String summary;
    private final long validationTimeMs;

    /**
     * Private constructor - use static factory methods.
     */
    private ContextValidationResult(ValidationStatus status, List<String> errors,
            List<String> warnings, String summary, long validationTimeMs) {
        this.status = Objects.requireNonNull(status, "status cannot be null");
        this.errors = Collections.unmodifiableList(new ArrayList<>(errors));
        this.warnings = Collections.unmodifiableList(new ArrayList<>(warnings));
        this.summary = summary;
        this.validationTimeMs = validationTimeMs;
    }

    /**
     * Creates a successful validation result.
     * 
     * @param summary          optional summary message
     * @param validationTimeMs time taken for validation
     * @return successful validation result
     */
    public static ContextValidationResult success(String summary, long validationTimeMs) {
        return new ContextValidationResult(ValidationStatus.VALID,
                Collections.emptyList(),
                Collections.emptyList(),
                summary, validationTimeMs);
    }

    /**
     * Creates a successful validation result with warnings.
     * 
     * @param warnings         list of warning messages
     * @param summary          optional summary message
     * @param validationTimeMs time taken for validation
     * @return successful validation result with warnings
     */
    public static ContextValidationResult successWithWarnings(List<String> warnings,
            String summary, long validationTimeMs) {
        return new ContextValidationResult(ValidationStatus.VALID_WITH_WARNINGS,
                Collections.emptyList(),
                warnings, summary, validationTimeMs);
    }

    /**
     * Creates a failed validation result.
     * 
     * @param errors           list of error messages
     * @param summary          optional summary message
     * @param validationTimeMs time taken for validation
     * @return failed validation result
     */
    public static ContextValidationResult failure(List<String> errors,
            String summary, long validationTimeMs) {
        return new ContextValidationResult(ValidationStatus.INVALID,
                errors, Collections.emptyList(),
                summary, validationTimeMs);
    }

    /**
     * Creates a failed validation result with both errors and warnings.
     * 
     * @param errors           list of error messages
     * @param warnings         list of warning messages
     * @param summary          optional summary message
     * @param validationTimeMs time taken for validation
     * @return failed validation result with warnings
     */
    public static ContextValidationResult failure(List<String> errors, List<String> warnings,
            String summary, long validationTimeMs) {
        return new ContextValidationResult(ValidationStatus.INVALID,
                errors, warnings, summary, validationTimeMs);
    }

    /**
     * Gets the validation status.
     * 
     * @return validation status (VALID, VALID_WITH_WARNINGS, or INVALID)
     */
    public ValidationStatus getStatus() {
        return status;
    }

    /**
     * Gets the list of validation errors.
     * 
     * @return immutable list of error messages
     */
    public List<String> getErrors() {
        return List.copyOf(errors);
    }

    /**
     * Gets the list of validation warnings.
     * 
     * @return immutable list of warning messages
     */
    public List<String> getWarnings() {
        return List.copyOf(warnings);
    }

    /**
     * Gets the validation summary message.
     * 
     * @return summary message, or null if not provided
     */
    public String getSummary() {
        return summary;
    }

    /**
     * Gets the time taken for validation.
     * 
     * @return validation time in milliseconds
     */
    public long getValidationTimeMs() {
        return validationTimeMs;
    }

    /**
     * Checks if the validation was successful (VALID or VALID_WITH_WARNINGS).
     * 
     * @return true if validation succeeded, false if invalid
     */
    public boolean isValid() {
        return status == ValidationStatus.VALID || status == ValidationStatus.VALID_WITH_WARNINGS;
    }

    /**
     * Checks if the validation failed.
     * 
     * @return true if validation failed, false if valid
     */
    public boolean isInvalid() {
        return status == ValidationStatus.INVALID;
    }

    /**
     * Checks if there are validation warnings.
     * 
     * @return true if warnings exist, false otherwise
     */
    public boolean hasWarnings() {
        return !warnings.isEmpty();
    }

    /**
     * Checks if there are validation errors.
     * 
     * @return true if errors exist, false otherwise
     */
    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    /**
     * Gets the total number of issues (errors + warnings).
     * 
     * @return total issue count
     */
    public int getIssueCount() {
        return errors.size() + warnings.size();
    }

    /**
     * Creates a detailed description of the validation result.
     * 
     * @return detailed validation description
     */
    public String getDetailedDescription() {
        StringBuilder sb = new StringBuilder();
        sb.append("Validation Status: ").append(status);

        if (summary != null) {
            sb.append("\nSummary: ").append(summary);
        }

        if (!errors.isEmpty()) {
            sb.append("\nErrors (").append(errors.size()).append("):");
            for (int i = 0; i < errors.size(); i++) {
                sb.append("\n  ").append(i + 1).append(". ").append(errors.get(i));
            }
        }

        if (!warnings.isEmpty()) {
            sb.append("\nWarnings (").append(warnings.size()).append("):");
            for (int i = 0; i < warnings.size(); i++) {
                sb.append("\n  ").append(i + 1).append(". ").append(warnings.get(i));
            }
        }

        sb.append("\nValidation Time: ").append(validationTimeMs).append("ms");

        return sb.toString();
    }

    @Override
    public String toString() {
        return "ContextValidationResult{" +
                "status=" + status +
                ", errors=" + errors.size() +
                ", warnings=" + warnings.size() +
                ", validationTime=" + validationTimeMs + "ms" +
                '}';
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }

        ContextValidationResult that = (ContextValidationResult) obj;
        return validationTimeMs == that.validationTimeMs &&
                status == that.status &&
                Objects.equals(errors, that.errors) &&
                Objects.equals(warnings, that.warnings) &&
                Objects.equals(summary, that.summary);
    }

    @Override
    public int hashCode() {
        return Objects.hash(status, errors, warnings, summary, validationTimeMs);
    }
}
