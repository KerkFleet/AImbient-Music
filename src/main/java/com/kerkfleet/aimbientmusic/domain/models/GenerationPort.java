package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Generation seam. Phase 1a wires this to {@link NoGeneration}.
 *
 * {@link #requestAsync(TrackRequest, String)} never blocks. A completed
 * generation result arrives later through a library update.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface GenerationPort {

    /**
     * Reports whether generation can accept requests.
     *
     * @return current availability
     */
    GenerationAvailability availability();

    /**
     * Starts a generation request without blocking.
     *
     * @param request   track request to generate
     * @param requestId caller-assigned request id
     */
    void requestAsync(TrackRequest request, String requestId);

    /**
     * Cancels an in-flight generation request.
     *
     * @param requestId request id previously passed to {@link #requestAsync}
     */
    void cancel(String requestId);
}
