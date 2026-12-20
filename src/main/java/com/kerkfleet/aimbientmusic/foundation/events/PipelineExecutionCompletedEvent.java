package com.kerkfleet.aimbientmusic.foundation.events;

/**
 * Event published when pipeline execution completes (successfully or with
 * errors).
 * 
 * This event allows state layer and other components to react to pipeline
 * completion, implementing algorithm requirements such as context resets
 * (Algorithm.md:76).
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class PipelineExecutionCompletedEvent extends MusicEvent {

    private final String executionId;
    private final boolean success;
    private final String message;
    private final long durationMs;
    private final Object resultData;
    private final boolean gracefulStop;

    /**
     * Creates a new pipeline execution completed event.
     * 
     * @param executionId unique identifier for the pipeline execution
     * @param success     whether pipeline completed successfully
     * @param message     completion message (error details or success info)
     * @param durationMs  execution duration in milliseconds
     * @param resultData  result data from pipeline (may be null)
     */
    public PipelineExecutionCompletedEvent(
            String executionId,
            boolean success,
            String message,
            long durationMs,
            Object resultData) {
        this(executionId, success, message, durationMs, resultData, false);
    }

    /**
     * Creates a completion event, including a graceful stop that is neither
     * success nor an error.
     * 
     * @param executionId  unique identifier for the pipeline execution
     * @param success      whether pipeline completed successfully
     * @param message      completion message
     * @param durationMs   execution duration in milliseconds
     * @param resultData   result data from pipeline (may be null)
     * @param gracefulStop true when a stage stopped the pipeline without failing
     */
    public PipelineExecutionCompletedEvent(
            String executionId,
            boolean success,
            String message,
            long durationMs,
            Object resultData,
            boolean gracefulStop) {
        super();
        this.executionId = executionId;
        this.success = success;
        this.message = message;
        this.durationMs = durationMs;
        this.resultData = resultData;
        this.gracefulStop = gracefulStop;
    }

    /**
     * Creates a graceful stop event. The pipeline halted without playback and
     * without an error, so listeners must leave state and context unchanged.
     * 
     * @param executionId unique identifier for the pipeline execution
     * @param message     why the pipeline stopped
     * @param durationMs  execution duration in milliseconds
     * @param resultData  partial result data (may be null)
     * @return a completion event that is neither success nor error
     */
    public static PipelineExecutionCompletedEvent stopped(
            String executionId,
            String message,
            long durationMs,
            Object resultData) {
        return new PipelineExecutionCompletedEvent(executionId, false, message, durationMs, resultData, true);
    }

    /**
     * Convenience constructor for successful completion.
     * 
     * @param executionId unique identifier for the pipeline execution
     * @param durationMs  execution duration in milliseconds
     * @param resultData  result data from pipeline
     */
    public PipelineExecutionCompletedEvent(String executionId, long durationMs, Object resultData) {
        this(executionId, true, "Pipeline completed successfully", durationMs, resultData);
    }

    /**
     * Convenience constructor for error completion.
     * 
     * @param executionId  unique identifier for the pipeline execution
     * @param errorMessage error message describing what went wrong
     * @param durationMs   execution duration in milliseconds
     */
    public PipelineExecutionCompletedEvent(String executionId, String errorMessage, long durationMs) {
        this(executionId, false, errorMessage, durationMs, null);
    }

    /**
     * Gets the pipeline execution identifier.
     * 
     * @return execution ID
     */
    public String getExecutionId() {
        return executionId;
    }

    /**
     * Checks if pipeline completed successfully.
     * 
     * @return true if successful, false if errors occurred
     */
    public boolean isSuccess() {
        return success && !gracefulStop;
    }

    /**
     * Checks whether the pipeline stopped gracefully.
     * 
     * A graceful stop is not a successful playback and not an error. Listeners
     * must not reset context or enter cooldown for this outcome.
     * 
     * @return true if a stage stopped the pipeline without failing
     */
    public boolean isGracefulStop() {
        return gracefulStop;
    }

    /**
     * Gets the completion message.
     * 
     * @return message describing completion status
     */
    public String getMessage() {
        return message;
    }

    /**
     * Gets the execution duration.
     * 
     * @return duration in milliseconds
     */
    public long getDurationMs() {
        return durationMs;
    }

    /**
     * Gets the result data from pipeline execution.
     * 
     * @return result data, or null if no data or execution failed
     */
    public Object getResultData() {
        return resultData;
    }

    @Override
    public String toString() {
        return String.format("PipelineExecutionCompletedEvent{executionId='%s', success=%b, " +
                "gracefulStop=%b, duration=%dms, message='%s', eventId=%s}",
                executionId,
                isSuccess(),
                gracefulStop,
                durationMs,
                message,
                getEventId().toString().substring(0, 8));
    }
}
