package com.kerkfleet.aimbientmusic.foundation.events;

import java.util.Objects;

/**
 * Event published when a pipeline stage completes processing (successfully or
 * with failure).
 * 
 * This event is part of the Foundation Layer and enables monitoring and
 * debugging
 * of pipeline execution by providing stage-specific completion information.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class PipelineStageCompletedEvent extends MusicEvent {

    private final String stageName;
    private final boolean successful;
    private final String message;
    private final long processingTimeMs;

    /**
     * Creates a new PipelineStageCompletedEvent.
     * 
     * @param stageName        the name of the pipeline stage that completed
     * @param successful       whether the stage completed successfully
     * @param message          optional completion message or error description
     * @param processingTimeMs time taken for stage processing in milliseconds
     */
    public PipelineStageCompletedEvent(String stageName, boolean successful,
            String message, long processingTimeMs) {
        super();
        this.stageName = Objects.requireNonNull(stageName, "stageName cannot be null");
        this.successful = successful;
        this.message = message;
        this.processingTimeMs = processingTimeMs;
    }

    /**
     * Gets the name of the pipeline stage that completed.
     * 
     * @return stage name
     */
    public String getStageName() {
        return stageName;
    }

    /**
     * Checks if the stage completed successfully.
     * 
     * @return true if successful, false if failed
     */
    public boolean isSuccessful() {
        return successful;
    }

    /**
     * Gets the completion message.
     * 
     * @return completion message or error description, may be null
     */
    public String getMessage() {
        return message;
    }

    /**
     * Gets the processing time for the stage.
     * 
     * @return processing time in milliseconds
     */
    public long getProcessingTimeMs() {
        return processingTimeMs;
    }

    @Override
    public String toString() {
        return "PipelineStageCompletedEvent{" +
                "stageName='" + stageName + '\'' +
                ", successful=" + successful +
                ", message='" + message + '\'' +
                ", processingTimeMs=" + processingTimeMs +
                ", timestamp=" + getTimestamp() +
                ", eventId=" + getEventId() +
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

        PipelineStageCompletedEvent that = (PipelineStageCompletedEvent) obj;
        return successful == that.successful &&
                processingTimeMs == that.processingTimeMs &&
                Objects.equals(stageName, that.stageName) &&
                Objects.equals(message, that.message) &&
                Objects.equals(getEventId(), that.getEventId());
    }

    @Override
    public int hashCode() {
        return Objects.hash(stageName, successful, message, processingTimeMs, getEventId());
    }
}
