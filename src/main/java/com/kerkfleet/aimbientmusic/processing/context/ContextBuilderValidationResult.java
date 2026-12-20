package com.kerkfleet.aimbientmusic.processing.context;

import java.util.List;
import java.util.Objects;

/**
 * Result of context builder configuration validation.
 * 
 * This immutable class contains information about whether a context builder's
 * configuration is valid and any errors or warnings found during validation.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ContextBuilderValidationResult {

    private final boolean isValid;
    private final String summary;
    private final List<String> errors;
    private final List<String> warnings;

    /**
     * Creates a new context builder validation result.
     * 
     * @param isValid  true if configuration is valid
     * @param summary  summary description of validation result
     * @param errors   list of validation errors, or null if none
     * @param warnings list of validation warnings, or null if none
     */
    public ContextBuilderValidationResult(boolean isValid, String summary,
            List<String> errors, List<String> warnings) {
        this.isValid = isValid;
        this.summary = Objects.requireNonNull(summary, "summary cannot be null");
        this.errors = errors != null ? List.copyOf(errors) : List.of();
        this.warnings = warnings != null ? List.copyOf(warnings) : List.of();
    }

    /**
     * Creates a successful validation result.
     * 
     * @param summary success summary
     * @return successful validation result
     */
    public static ContextBuilderValidationResult success(String summary) {
        return new ContextBuilderValidationResult(true, summary, null, null);
    }

    /**
     * Creates a failed validation result.
     * 
     * @param summary failure summary
     * @param errors  list of errors
     * @return failed validation result
     */
    public static ContextBuilderValidationResult failure(String summary, List<String> errors) {
        return new ContextBuilderValidationResult(false, summary, errors, null);
    }

    /**
     * Creates a validation result with warnings.
     * 
     * @param summary  validation summary
     * @param warnings list of warnings
     * @return validation result with warnings
     */
    public static ContextBuilderValidationResult withWarnings(String summary, List<String> warnings) {
        return new ContextBuilderValidationResult(true, summary, null, warnings);
    }

    /**
     * Checks if the configuration is valid.
     * 
     * @return true if configuration is valid
     */
    public boolean isValid() {
        return isValid;
    }

    /**
     * Gets the validation summary.
     * 
     * @return validation summary description
     */
    public String getSummary() {
        return summary;
    }

    /**
     * Gets the list of validation errors.
     * 
     * @return unmodifiable list of errors (empty if none)
     */
    public List<String> getErrors() {
        return errors;
    }

    /**
     * Gets the list of validation warnings.
     * 
     * @return unmodifiable list of warnings (empty if none)
     */
    public List<String> getWarnings() {
        return warnings;
    }

    /**
     * Checks if there are any validation errors.
     * 
     * @return true if errors exist
     */
    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    /**
     * Checks if there are any validation warnings.
     * 
     * @return true if warnings exist
     */
    public boolean hasWarnings() {
        return !warnings.isEmpty();
    }

    /**
     * Gets the total count of issues (errors + warnings).
     * 
     * @return total issue count
     */
    public int getTotalIssueCount() {
        return errors.size() + warnings.size();
    }

    /**
     * Gets a detailed description including errors and warnings.
     * 
     * @return detailed validation description
     */
    public String getDetailedDescription() {
        StringBuilder description = new StringBuilder(summary);

        if (hasErrors()) {
            description.append("\nErrors:");
            for (String error : errors) {
                description.append("\n  - ").append(error);
            }
        }

        if (hasWarnings()) {
            description.append("\nWarnings:");
            for (String warning : warnings) {
                description.append("\n  - ").append(warning);
            }
        }

        return description.toString();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ContextBuilderValidationResult that = (ContextBuilderValidationResult) o;
        return isValid == that.isValid &&
                Objects.equals(summary, that.summary) &&
                Objects.equals(errors, that.errors) &&
                Objects.equals(warnings, that.warnings);
    }

    @Override
    public int hashCode() {
        return Objects.hash(isValid, summary, errors, warnings);
    }

    @Override
    public String toString() {
        return "ContextBuilderValidationResult{" +
                "isValid=" + isValid +
                ", summary='" + summary + '\'' +
                ", errors=" + errors.size() +
                ", warnings=" + warnings.size() +
                '}';
    }
}