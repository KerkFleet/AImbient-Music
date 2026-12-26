package com.kerkfleet.aimbientmusic.generation;

import java.util.Objects;
import java.util.function.Consumer;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedGenerationPort;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityGenerationPort;

/**
 * Forwards {@link GenerationPort} calls and reports finish or cancel so
 * {@link GenerationBudgetGate#complete(String)} can run. The gate does not
 * complete itself.
 */
public final class CompletingGenerationPort implements GenerationPort {

    private final GenerationPort inner;

    /**
     * Wraps {@code inner} and wires finish notifications when the inner port
     * supports them.
     *
     * @param inner    hosted, BYOK, or other generation port
     * @param finished callback with the request id
     */
    public CompletingGenerationPort(GenerationPort inner, Consumer<String> finished) {
        this.inner = Objects.requireNonNull(inner, "inner cannot be null");
        Consumer<String> listener = finished == null ? requestId -> {
        } : finished;
        if (inner instanceof HostedGenerationPort hosted) {
            hosted.setFinishedListener(listener);
        } else if (inner instanceof StabilityGenerationPort stability) {
            stability.setFinishedListener(listener);
        }
    }

    /**
     * Inner port this wrapper forwards to.
     *
     * @return wrapped generation port
     */
    GenerationPort wrapped() {
        return inner;
    }

    @Override
    public GenerationAvailability availability() {
        return inner.availability();
    }

    @Override
    public void requestAsync(TrackRequest request, String requestId) {
        inner.requestAsync(request, requestId);
    }

    @Override
    public void cancel(String requestId) {
        inner.cancel(requestId);
    }
}
