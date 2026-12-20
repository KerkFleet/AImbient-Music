package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import java.util.concurrent.CompletableFuture;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Interface for connecting to external music generation servers.
 * 
 * This interface abstracts the communication with external AI music
 * generation services, allowing for different implementations and
 * easy testing with mock servers.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface ServerConnector {

    /**
     * Generates a new music track based on the provided game context.
     * 
     * @param context         the current game context
     * @param durationSeconds desired track duration in seconds
     * @return future containing the generated track data
     */
    CompletableFuture<byte[]> generateTrack(IGameContext context, int durationSeconds);

    /**
     * Checks if the music generation server is available.
     * 
     * @return future containing true if server is reachable and responsive
     */
    CompletableFuture<Boolean> isServerAvailable();

    /**
     * Gets the current server status information.
     * 
     * @return future containing server status details
     */
    CompletableFuture<ServerStatus> getServerStatus();

    /**
     * Estimates the time required to generate a track.
     * 
     * @param durationSeconds the desired track duration
     * @return future containing estimated generation time in milliseconds
     */
    CompletableFuture<Long> estimateGenerationTime(int durationSeconds);

    /**
     * Cancels an ongoing track generation request.
     * 
     * @param requestId the ID of the request to cancel
     * @return future containing true if cancellation was successful
     */
    CompletableFuture<Boolean> cancelGeneration(String requestId);

    /**
     * Gets the maximum supported track duration.
     * 
     * @return maximum duration in seconds
     */
    int getMaxTrackDuration();

    /**
     * Gets the server connection timeout in milliseconds.
     * 
     * @return timeout in milliseconds
     */
    long getConnectionTimeout();

    /**
     * Closes the connection and releases resources.
     */
    void close();

    /**
     * Server status information.
     */
    class ServerStatus {
        private final boolean available;
        private final int queueLength;
        private final long averageGenerationTime;
        private final String version;

        public ServerStatus(boolean available, int queueLength, long averageGenerationTime, String version) {
            this.available = available;
            this.queueLength = queueLength;
            this.averageGenerationTime = averageGenerationTime;
            this.version = version;
        }

        public boolean isAvailable() {
            return available;
        }

        public int getQueueLength() {
            return queueLength;
        }

        public long getAverageGenerationTime() {
            return averageGenerationTime;
        }

        public String getVersion() {
            return version;
        }

        @Override
        public String toString() {
            return String.format("ServerStatus{available=%s, queue=%d, avgTime=%dms, version='%s'}",
                    available, queueLength, averageGenerationTime, version);
        }
    }
}
