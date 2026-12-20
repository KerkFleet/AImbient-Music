package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Fake generation port. Never opens a network connection or spends credits.
 */
final class FakeGenerationPort implements GenerationPort {

    GenerationAvailability availability = GenerationAvailability.UNAVAILABLE;
    final List<TrackRequest> requests = new ArrayList<>();
    final List<String> cancelled = new ArrayList<>();

    @Override
    public GenerationAvailability availability() {
        return availability;
    }

    @Override
    public void requestAsync(TrackRequest request, String requestId) {
        requests.add(request);
    }

    @Override
    public void cancel(String requestId) {
        cancelled.add(requestId);
    }
}
