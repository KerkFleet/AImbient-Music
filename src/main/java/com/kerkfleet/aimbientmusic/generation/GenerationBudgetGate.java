package com.kerkfleet.aimbientmusic.generation;

import java.util.Objects;
import java.util.Random;
import java.util.function.IntSupplier;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Thin {@link GenerationPort} wrapper that spends a generation credit only when
 * the request budget allows it.
 *
 * Background requests (last library select was a playable match) are sent only
 * when {@code random.nextInt(100) < effectiveGenerationFrequency}, nothing is
 * in flight, and at least one track start separates two generations. A no-match
 * {@code LOADING_OR_GENERATING} request is always sent unless a generation is
 * already in flight or the effective frequency is {@code 0%}. This class never
 * calls {@code TrackLibraryPort.select}.
 */
public final class GenerationBudgetGate implements GenerationPort {

    private final GenerationPort inner;
    private final Random random;
    private final IntSupplier effectiveGenerationFrequency;
    private final PlayableMatchSignal playableMatch;

    private String inFlightRequestId;
    private boolean generationSent;
    private boolean trackStartedSinceLastGeneration = true;

    /**
     * Creates a gate in front of {@code inner}.
     *
     * @param inner                         real generation port
     * @param random                        dedicated RNG; must not be the director RNG
     * @param effectiveGenerationFrequency  live effective frequency, 0-100
     * @param playableMatch                 last-select signal; never selects
     */
    public GenerationBudgetGate(
            GenerationPort inner,
            Random random,
            IntSupplier effectiveGenerationFrequency,
            PlayableMatchSignal playableMatch) {
        this.inner = Objects.requireNonNull(inner, "inner cannot be null");
        this.random = Objects.requireNonNull(random, "random cannot be null");
        this.effectiveGenerationFrequency = Objects.requireNonNull(
                effectiveGenerationFrequency, "effectiveGenerationFrequency cannot be null");
        this.playableMatch = Objects.requireNonNull(playableMatch, "playableMatch cannot be null");
    }

    /**
     * Records that a track started. Background generation may send again only
     * after this call following a previous send.
     */
    public synchronized void noteTrackStarted() {
        trackStartedSinceLastGeneration = true;
    }

    /**
     * Marks the in-flight generation finished so a later request may send.
     *
     * @param requestId request id previously forwarded to the inner port
     */
    public synchronized void complete(String requestId) {
        if (requestId != null && requestId.equals(inFlightRequestId)) {
            inFlightRequestId = null;
        }
    }

    /**
     * Whether a forwarded generation has not yet completed or been cancelled.
     *
     * @return true when one generation is in flight
     */
    public synchronized boolean inFlight() {
        return inFlightRequestId != null;
    }

    @Override
    public GenerationAvailability availability() {
        return inner.availability();
    }

    @Override
    public synchronized void requestAsync(TrackRequest request, String requestId) {
        if (request == null || requestId == null || requestId.isBlank()) {
            return;
        }
        if (inner.availability() != GenerationAvailability.AVAILABLE) {
            return;
        }
        int frequency = clampFrequency(effectiveGenerationFrequency.getAsInt());
        if (frequency <= 0) {
            return;
        }
        if (inFlightRequestId != null) {
            return;
        }
        boolean noMatch = !playableMatch.lastSelectHadPlayableMatch();
        if (noMatch) {
            send(request, requestId);
            return;
        }
        if (generationSent && !trackStartedSinceLastGeneration) {
            return;
        }
        if (random.nextInt(100) >= frequency) {
            return;
        }
        send(request, requestId);
    }

    @Override
    public synchronized void cancel(String requestId) {
        inner.cancel(requestId);
        if (requestId != null && requestId.equals(inFlightRequestId)) {
            inFlightRequestId = null;
        }
    }

    private void send(TrackRequest request, String requestId) {
        inner.requestAsync(request, requestId);
        inFlightRequestId = requestId;
        generationSent = true;
        trackStartedSinceLastGeneration = false;
    }

    private static int clampFrequency(int frequency) {
        return Math.max(0, Math.min(100, frequency));
    }
}
