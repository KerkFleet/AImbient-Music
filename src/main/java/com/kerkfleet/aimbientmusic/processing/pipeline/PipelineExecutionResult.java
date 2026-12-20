package com.kerkfleet.aimbientmusic.processing.pipeline;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.Objects;
import java.util.Optional;

/**
 * Represents the final result of a complete pipeline execution.
 * 
 * This class encapsulates the outcome of running the entire algorithm pipeline,
 * including success/failure status, final output data, execution metrics,
 * and any error information.
 * 
 * Unlike PipelineResult which represents individual stage results,
 * PipelineExecutionResult represents the overall pipeline outcome.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PipelineExecutionResult {

    /**
     * Enumeration of possible pipeline execution outcomes.
     */
    public enum ExecutionStatus {
        /** Pipeline completed successfully through all stages */
        SUCCESS,

        /** Pipeline stopped gracefully before completion (not an error) */
        STOPPED,

        /** Pipeline failed due to an error condition */
        ERROR
    }

    private final ExecutionStatus status;
    private final Object finalOutput;
    private final String message;
    private final Throwable cause;
    private final long executionTimeMs;
    private final long timestamp;

    /**
     * Private constructor - use static factory methods.
     */
    private PipelineExecutionResult(
            ExecutionStatus status,
            Object finalOutput,
            String message,
            Throwable cause,
            long executionTimeMs) {

        this.status = Objects.requireNonNull(status, "status cannot be null");
        this.finalOutput = finalOutput;
        this.message = message;
        this.cause = cause;
        this.executionTimeMs = executionTimeMs;
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * Creates a successful pipeline execution result.
     * 
     * @param finalOutput     the final output produced by the pipeline
     * @param executionTimeMs total execution time in milliseconds
     * @return PipelineExecutionResult indicating successful completion
     */
    public static PipelineExecutionResult success(Object finalOutput, long executionTimeMs) {
        return new PipelineExecutionResult(ExecutionStatus.SUCCESS, finalOutput, null, null, executionTimeMs);
    }

    /**
     * Creates a successful pipeline execution result with a message.
     * 
     * @param finalOutput     the final output produced by the pipeline
     * @param executionTimeMs total execution time in milliseconds
     * @param message         descriptive message about the execution
     * @return PipelineExecutionResult indicating successful completion with message
     */
    public static PipelineExecutionResult success(Object finalOutput, long executionTimeMs, String message) {
        return new PipelineExecutionResult(ExecutionStatus.SUCCESS, finalOutput, message, null, executionTimeMs);
    }

    /**
     * Creates a pipeline execution result that stopped gracefully.
     * 
     * This indicates the pipeline terminated early but not due to an error.
     * Common scenarios include cooldown not ready, probability roll failed, etc.
     * 
     * @param message       reason why the pipeline stopped
     * @param partialOutput any output produced before stopping
     * @return PipelineExecutionResult indicating graceful termination
     */
    public static PipelineExecutionResult stopped(String message, Object partialOutput) {
        return new PipelineExecutionResult(ExecutionStatus.STOPPED, partialOutput, message, null, 0);
    }

    /**
     * Creates a pipeline execution result indicating an error occurred.
     * 
     * @param message error message describing what went wrong
     * @return PipelineExecutionResult indicating error condition
     */
    public static PipelineExecutionResult error(String message) {
        return new PipelineExecutionResult(ExecutionStatus.ERROR, null, message, null, 0);
    }

    /**
     * Creates a pipeline execution result indicating an error occurred.
     * 
     * @param message error message describing what went wrong
     * @param cause   the exception that caused the error
     * @return PipelineExecutionResult indicating error condition
     */
    public static PipelineExecutionResult error(String message, Throwable cause) {
        return new PipelineExecutionResult(ExecutionStatus.ERROR, null, message, cause, 0);
    }

    /**
     * Gets the execution status.
     * 
     * @return the status of this execution (SUCCESS, STOPPED, or ERROR)
     */
    public ExecutionStatus getStatus() {
        return status;
    }

    /**
     * Gets the final output produced by the pipeline, if any.
     * 
     * @return Optional containing the final output, or empty if no output was
     *         produced
     */
    public Optional<Object> getFinalOutput() {
        return Optional.ofNullable(finalOutput);
    }

    /**
     * Gets the message associated with this result, if any.
     * 
     * @return Optional containing the message, or empty if no message was provided
     */
    public Optional<String> getMessage() {
        return Optional.ofNullable(message);
    }

    /**
     * Gets the exception that caused an error result, if any.
     * 
     * @return Optional containing the cause exception, or empty if no exception
     *         occurred
     */
    public Optional<Throwable> getCause() {
        return Optional.ofNullable(cause);
    }

    /**
     * Gets the total execution time in milliseconds.
     * 
     * This is only meaningful for successful executions.
     * For stopped or error results, this may be 0.
     * 
     * @return execution time in milliseconds
     */
    public long getExecutionTimeMs() {
        return executionTimeMs;
    }

    /**
     * Gets the timestamp when this result was created.
     * 
     * @return timestamp in milliseconds since epoch
     */
    public long getTimestamp() {
        return timestamp;
    }

    /**
     * Checks if the pipeline execution was successful.
     * 
     * @return true if status is SUCCESS, false otherwise
     */
    public boolean isSuccess() {
        return status == ExecutionStatus.SUCCESS;
    }

    /**
     * Checks if the pipeline execution stopped gracefully.
     * 
     * @return true if status is STOPPED, false otherwise
     */
    public boolean isStopped() {
        return status == ExecutionStatus.STOPPED;
    }

    /**
     * Checks if the pipeline execution failed with an error.
     * 
     * @return true if status is ERROR, false otherwise
     */
    public boolean isError() {
        return status == ExecutionStatus.ERROR;
    }

    /**
     * Checks if the pipeline execution completed without errors.
     * 
     * This returns true for both SUCCESS and STOPPED results.
     * 
     * @return true if not an error, false if error occurred
     */
    public boolean isCompleted() {
        return status != ExecutionStatus.ERROR;
    }

    /**
     * Gets a human-readable summary of this execution result.
     * 
     * @return formatted summary string
     */
    public String getSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("Pipeline ").append(AsciiText.lower(status.toString()));

        if (executionTimeMs > 0) {
            sb.append(" in ").append(executionTimeMs).append("ms");
        }

        if (message != null) {
            sb.append(": ").append(message);
        }

        return sb.toString();
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("PipelineExecutionResult{status=").append(status);

        if (finalOutput != null) {
            sb.append(", finalOutput=").append(finalOutput);
        }

        if (message != null) {
            sb.append(", message='").append(message).append('\'');
        }

        if (cause != null) {
            sb.append(", cause=").append(cause.getClass().getSimpleName());
        }

        if (executionTimeMs > 0) {
            sb.append(", executionTime=").append(executionTimeMs).append("ms");
        }

        sb.append(", timestamp=").append(timestamp);
        sb.append('}');
        return sb.toString();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }

        PipelineExecutionResult that = (PipelineExecutionResult) obj;
        return executionTimeMs == that.executionTimeMs &&
                timestamp == that.timestamp &&
                status == that.status &&
                Objects.equals(finalOutput, that.finalOutput) &&
                Objects.equals(message, that.message) &&
                Objects.equals(cause, that.cause);
    }

    @Override
    public int hashCode() {
        return Objects.hash(status, finalOutput, message, cause, executionTimeMs, timestamp);
    }
}