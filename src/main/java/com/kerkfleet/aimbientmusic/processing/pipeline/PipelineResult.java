package com.kerkfleet.aimbientmusic.processing.pipeline;

import java.util.Objects;
import java.util.Optional;

/**
 * Represents the result of a pipeline stage execution.
 * 
 * PipelineResult encapsulates both the outcome of stage processing and
 * any data produced. It supports three main result types:
 * - CONTINUE: Stage succeeded, pipeline should continue with output
 * - STOP: Stage determined pipeline should stop (not an error)
 * - ERROR: Stage failed due to an error condition
 * 
 * This class is immutable and thread-safe.
 * 
 * @param <T> the type of data produced by the stage
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PipelineResult<T> {

    /**
     * Enumeration of possible pipeline result types.
     */
    public enum ResultType {
        /** Stage succeeded, pipeline should continue with the provided output */
        CONTINUE,

        /**
         * Stage determined pipeline should stop (graceful termination, not an error)
         */
        STOP,

        /** Stage failed due to an error condition */
        ERROR
    }

    private final ResultType type;
    private final T data;
    private final String message;
    private final Throwable cause;

    /**
     * Private constructor - use static factory methods.
     */
    private PipelineResult(ResultType type, T data, String message, Throwable cause) {
        this.type = Objects.requireNonNull(type, "type cannot be null");
        this.data = data;
        this.message = message;
        this.cause = cause;
    }

    /**
     * Creates a successful result that continues the pipeline with the given data.
     * 
     * @param <T>  the data type
     * @param data the output data from the stage
     * @return PipelineResult indicating success with data
     */
    public static <T> PipelineResult<T> continueWith(T data) {
        return new PipelineResult<>(ResultType.CONTINUE, data, null, null);
    }

    /**
     * Creates a successful result that continues the pipeline with the given data
     * and message.
     * 
     * @param <T>     the data type
     * @param data    the output data from the stage
     * @param message descriptive message about the processing
     * @return PipelineResult indicating success with data and message
     */
    public static <T> PipelineResult<T> continueWith(T data, String message) {
        return new PipelineResult<>(ResultType.CONTINUE, data, message, null);
    }

    /**
     * Creates a result that stops the pipeline gracefully.
     * 
     * This is used when a stage determines that processing should not continue,
     * but this is not an error condition (e.g., cooldown not ready, probability
     * roll failed).
     * 
     * @param <T>     the data type
     * @param message reason why the pipeline should stop
     * @return PipelineResult indicating graceful termination
     */
    public static <T> PipelineResult<T> stop(String message) {
        return new PipelineResult<>(ResultType.STOP, null, message, null);
    }

    /**
     * Creates a result that stops the pipeline gracefully with data.
     * 
     * @param <T>     the data type
     * @param data    any data to include with the stop result
     * @param message reason why the pipeline should stop
     * @return PipelineResult indicating graceful termination with data
     */
    public static <T> PipelineResult<T> stop(T data, String message) {
        return new PipelineResult<>(ResultType.STOP, data, message, null);
    }

    /**
     * Creates an error result due to an exception.
     * 
     * @param <T>     the data type
     * @param message error message describing what went wrong
     * @param cause   the exception that caused the error
     * @return PipelineResult indicating an error condition
     */
    public static <T> PipelineResult<T> error(String message, Throwable cause) {
        return new PipelineResult<>(ResultType.ERROR, null, message, cause);
    }

    /**
     * Creates an error result with just a message.
     * 
     * @param <T>     the data type
     * @param message error message describing what went wrong
     * @return PipelineResult indicating an error condition
     */
    public static <T> PipelineResult<T> error(String message) {
        return new PipelineResult<>(ResultType.ERROR, null, message, null);
    }

    /**
     * Gets the result type.
     * 
     * @return the type of this result (CONTINUE, STOP, or ERROR)
     */
    public ResultType getType() {
        return type;
    }

    /**
     * Gets the data produced by the stage, if any.
     * 
     * @return Optional containing the data, or empty if no data was produced
     */
    public Optional<T> getData() {
        return Optional.ofNullable(data);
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
     * Checks if this result indicates the pipeline should continue.
     * 
     * @return true if type is CONTINUE, false otherwise
     */
    public boolean shouldContinue() {
        return type == ResultType.CONTINUE;
    }

    /**
     * Checks if this result indicates the pipeline should stop gracefully.
     * 
     * @return true if type is STOP, false otherwise
     */
    public boolean shouldStop() {
        return type == ResultType.STOP;
    }

    /**
     * Checks if this result indicates an error occurred.
     * 
     * @return true if type is ERROR, false otherwise
     */
    public boolean isError() {
        return type == ResultType.ERROR;
    }

    /**
     * Checks if this result is successful (either CONTINUE or STOP).
     * 
     * @return true if not an error, false if error occurred
     */
    public boolean isSuccess() {
        return type != ResultType.ERROR;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("PipelineResult{type=").append(type);

        if (data != null) {
            sb.append(", data=").append(data);
        }

        if (message != null) {
            sb.append(", message='").append(message).append('\'');
        }

        if (cause != null) {
            sb.append(", cause=").append(cause.getClass().getSimpleName());
        }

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

        PipelineResult<?> that = (PipelineResult<?>) obj;
        return type == that.type &&
                Objects.equals(data, that.data) &&
                Objects.equals(message, that.message) &&
                Objects.equals(cause, that.cause);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, data, message, cause);
    }
}