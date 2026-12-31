package com.kerkfleet.aimbientmusic.generation;

import java.util.Objects;
import java.util.OptionalInt;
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
 * when {@code random.nextInt(100) < rollFrequency}, nothing is in flight, and
 * at least one track start separates two generations. Rungs 1-2 roll against
 * the effective generation frequency. Rungs 3-4 roll against
 * {@code min(100, 2 x effective)} when the effective frequency is greater than
 * {@code 0}. A no-match {@code LOADING_OR_GENERATING} request is always sent
 * unless a generation is already in flight or the effective frequency is
 * {@code 0%}. A passed roll that actually forwards is visible through
 * {@link #lastRequestSent()} so the director can wait for the new track
 * instead of starting a saved match. This class never calls
 * {@code TrackLibraryPort.select}.
 */
public final class GenerationBudgetGate implements GenerationPort {

    private final GenerationPort inner;
    private final Random random;
    private final IntSupplier effectiveGenerationFrequency;
    private final PlayableMatchSignal playableMatch;

    private String inFlightRequestId;
    private boolean generationSent;
    private boolean trackStartedSinceLastGeneration = true;
    private boolean lastRequestSent;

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

    /**
     * Whether the most recent {@link #requestAsync} forwarded a generation.
     *
     * Failed rolls, {@code 0%} frequency, unavailability, an already in-flight
     * request, and hourly-cap refusals all leave this false.
     *
     * @return true when the last request was forwarded to the inner port
     */
    public synchronized boolean lastRequestSent() {
        return lastRequestSent;
    }

    @Override
    public GenerationAvailability availability() {
        return inner.availability();
    }

    @Override
    public synchronized void requestAsync(TrackRequest request, String requestId) {
        lastRequestSent = false;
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
        boolean noMatch = !playableMatch.lastSelectHadPlayableMatch()
                && !playableMatch.lastSelectAllMatchingFlagged();
        if (noMatch) {
            send(request, requestId);
            return;
        }
        if (generationSent && !trackStartedSinceLastGeneration) {
            return;
        }
        if (random.nextInt(100) >= backgroundRollFrequency(frequency)) {
            return;
        }
        send(request, requestId);
    }

    @Override
    public synchronized void cancel(String requestId) {
        inner.cancel(requestId);
        if (requestId != null && requestId.equals(inFlightRequestId)) {
            inFlightRequestId = null;
            trackStartedSinceLastGeneration = true;
        }
    }

    private void send(TrackRequest request, String requestId) {
        inner.requestAsync(request, requestId);
        if (refusedByHourlyCap(requestId)) {
            return;
        }
        inFlightRequestId = requestId;
        generationSent = true;
        trackStartedSinceLastGeneration = false;
        lastRequestSent = true;
    }

    /**
     * Hourly-cap refusals stay {@code AVAILABLE} on the inner port, so the gate
     * has to notice a refused forward and leave the director on saved playback.
     */
    private boolean refusedByHourlyCap(String requestId) {
        GenerationPort port = inner;
        if (port instanceof CompletingGenerationPort completing) {
            port = completing.wrapped();
        }
        return port instanceof ByokHourlyGenerationCap cap && cap.refused(requestId);
    }

    /**
     * Rungs 3-4 double the already-clamped effective frequency, capped at 100.
     * Missing or stronger rungs keep the normal roll. The boost never runs when
     * {@code frequency} is {@code 0}, because that case returns earlier.
     */
    private int backgroundRollFrequency(int frequency) {
        OptionalInt rung = playableMatch.lastSelectionRung();
        if (rung.isPresent() && rung.getAsInt() >= 3 && rung.getAsInt() <= 4) {
            return Math.min(100, frequency * 2);
        }
        return frequency;
    }

    private static int clampFrequency(int frequency) {
        return Math.max(0, Math.min(100, frequency));
    }
}
