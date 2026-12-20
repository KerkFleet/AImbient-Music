package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Phase 1a {@link GenerationPort} that reports {@link GenerationAvailability#UNAVAILABLE}
 * and never opens a network connection.
 *
 * {@link #requestAsync(TrackRequest, String)} and {@link #cancel(String)} are
 * no-ops. They do not contact a backend, spend generation credits, or block.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class NoGeneration implements GenerationPort {

    @Override
    public GenerationAvailability availability() {
        return GenerationAvailability.UNAVAILABLE;
    }

    @Override
    public void requestAsync(TrackRequest request, String requestId) {
        // Phase 1a has no generation connector. Ignore the request.
    }

    @Override
    public void cancel(String requestId) {
        // There is no in-flight generation to cancel.
    }
}
