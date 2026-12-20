package com.kerkfleet.aimbientmusic.foundation.events;

/**
 * Event published when an error occurs in the processing pipeline.
 * 
 * This event allows for centralized error handling and recovery
 * without coupling pipeline stages to specific error handling logic.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PipelineErrorEvent extends MusicEvent {

    private final String stageName;
    private final Exception exception;
    private final String errorMessage;
    private final boolean recoverable;

    /**
     * Creates a new pipeline error event.
     * 
     * @param stageName the name of the pipeline stage where error occurred (must
     *                  not be null)
     * @param exception the exception that caused the error (must not be null)
     * @throws IllegalArgumentException if stageName or exception is null
     */
    public PipelineErrorEvent(String stageName, Exception exception) {
        this(stageName, exception, exception.getMessage(), true);
    }

    /**
     * Creates a new pipeline error event with custom message and recovery flag.
     * 
     * @param stageName    the name of the pipeline stage where error occurred (must
     *                     not be null)
     * @param exception    the exception that caused the error (must not be null)
     * @param errorMessage custom error message (must not be null)
     * @param recoverable  whether the pipeline can recover from this error
     * @throws IllegalArgumentException if any parameter is null
     */
    public PipelineErrorEvent(String stageName, Exception exception, String errorMessage, boolean recoverable) {
        super();
        if (stageName == null) {
            throw new IllegalArgumentException("Stage name cannot be null");
        }
        if (exception == null) {
            throw new IllegalArgumentException("Exception cannot be null");
        }
        if (errorMessage == null) {
            throw new IllegalArgumentException("Error message cannot be null");
        }

        this.stageName = stageName;
        this.exception = exception;
        this.errorMessage = errorMessage;
        this.recoverable = recoverable;
    }

    /**
     * Gets the name of the pipeline stage where the error occurred.
     * 
     * @return the stage name
     */
    public String getStageName() {
        return stageName;
    }

    /**
     * Gets the exception that caused the error.
     * 
     * @return the exception
     */
    public Exception getException() {
        return exception;
    }

    /**
     * Gets the error message.
     * 
     * @return the error message
     */
    public String getErrorMessage() {
        return errorMessage;
    }

    /**
     * Checks if the pipeline can recover from this error.
     * 
     * @return true if recoverable, false if pipeline should stop
     */
    public boolean isRecoverable() {
        return recoverable;
    }

    /**
     * Gets the exception type name.
     * 
     * @return the simple name of the exception class
     */
    public String getExceptionType() {
        return exception.getClass().getSimpleName();
    }

    /**
     * Checks if this is a critical error that should stop the pipeline.
     * 
     * @return true if error is critical (not recoverable)
     */
    public boolean isCritical() {
        return !recoverable;
    }

    @Override
    public String toString() {
        return String.format("PipelineErrorEvent{stage='%s', exception=%s, recoverable=%b, message='%s', id=%s}",
                stageName,
                getExceptionType(),
                recoverable,
                errorMessage,
                getEventId().toString().substring(0, 8));
    }
}
