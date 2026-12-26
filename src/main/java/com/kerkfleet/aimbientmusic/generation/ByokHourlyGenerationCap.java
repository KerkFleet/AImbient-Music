package com.kerkfleet.aimbientmusic.generation;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.GenerationPort;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Rolling-hour limit in front of the BYOK generation port.
 *
 * A request is counted only when it is forwarded to the inner port, because
 * that forward is what can reach the remote API. The request that fills the
 * cap is forwarded. The next request in the same window is refused and is not
 * counted. When the oldest forward ages out of the hour, sending resumes.
 * {@link #availability()} stays with the inner port so saved-track playback
 * and the status line keep their existing availability.
 */
public final class ByokHourlyGenerationCap implements GenerationPort {

    /** Default maximum forwards per rolling hour when configuration is missing. */
    public static final int DEFAULT_LIMIT = 20;

    private static final Logger LOGGER = LogManager.getLogger(ByokHourlyGenerationCap.class);
    private static final long WINDOW_MILLIS = TimeUnit.HOURS.toMillis(1);

    private final Clock clock;
    private final IntSupplier hourlyLimit;
    private final ArrayDeque<Long> sentAtMillis = new ArrayDeque<>();
    private final ArrayDeque<String> refusedRequestIds = new ArrayDeque<>();

    private GenerationPort inner;

    /**
     * Wraps {@code inner}. {@code hourlyLimit} is read on each request so a
     * YAML change applies without rebuilding the port. A negative reading
     * uses {@link #DEFAULT_LIMIT}. Zero forwards nothing.
     *
     * @param inner       BYOK generation port
     * @param clock       injected clock; tests pass a fake
     * @param hourlyLimit live cap, including zero
     */
    public ByokHourlyGenerationCap(GenerationPort inner, Clock clock, IntSupplier hourlyLimit) {
        this.inner = Objects.requireNonNull(inner, "inner cannot be null");
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
        this.hourlyLimit = Objects.requireNonNull(hourlyLimit, "hourlyLimit cannot be null");
    }

    /**
     * Replaces the inner port and keeps the rolling window.
     *
     * Refused ids from the previous port are dropped. Counted forwards stay,
     * so rebuilding the BYOK port does not open a new hour.
     *
     * @param next replacement BYOK port
     */
    public synchronized void rebind(GenerationPort next) {
        this.inner = Objects.requireNonNull(next, "inner cannot be null");
        refusedRequestIds.clear();
    }

    /**
     * Whether a request made now would be refused.
     *
     * The flag follows the clock and the live cap. Callers cannot set it.
     *
     * @return true when the rolling window is already full
     */
    public synchronized boolean capped() {
        prune(clock.millis());
        return sentAtMillis.size() >= currentLimit();
    }

    /**
     * Request ids refused since the last drain.
     *
     * A refused id was not forwarded and was not counted. The caller can
     * release an in-flight mark recorded after {@link #requestAsync} returned.
     *
     * @return refused ids, oldest first
     */
    public synchronized List<String> drainRefusedRequestIds() {
        if (refusedRequestIds.isEmpty()) {
            return List.of();
        }
        List<String> drained = new ArrayList<>(refusedRequestIds);
        refusedRequestIds.clear();
        return List.copyOf(drained);
    }

    /**
     * Whether {@code requestId} was refused and has not yet been drained.
     *
     * @param requestId request id passed to {@link #requestAsync}
     * @return true when that request was not forwarded
     */
    public synchronized boolean refused(String requestId) {
        return requestId != null && refusedRequestIds.contains(requestId);
    }

    @Override
    public synchronized GenerationAvailability availability() {
        return inner.availability();
    }

    @Override
    public synchronized void requestAsync(TrackRequest request, String requestId) {
        if (request == null || requestId == null || requestId.isBlank()) {
            return;
        }
        long now = clock.millis();
        prune(now);
        int limit = currentLimit();
        if (sentAtMillis.size() >= limit) {
            refusedRequestIds.addLast(requestId);
            LOGGER.debug(
                    "BYOK hourly generation cap reached ({}); request {} was not sent",
                    Integer.valueOf(limit),
                    requestId);
            return;
        }
        inner.requestAsync(request, requestId);
        sentAtMillis.addLast(Long.valueOf(now));
    }

    @Override
    public synchronized void cancel(String requestId) {
        inner.cancel(requestId);
    }

    private void prune(long now) {
        long oldestKept = now - WINDOW_MILLIS;
        Long oldest = sentAtMillis.peekFirst();
        while (oldest != null && oldest.longValue() <= oldestKept) {
            sentAtMillis.removeFirst();
            oldest = sentAtMillis.peekFirst();
        }
    }

    private int currentLimit() {
        int configured;
        try {
            configured = hourlyLimit.getAsInt();
        } catch (RuntimeException ex) {
            LOGGER.debug("BYOK hourly generation cap could not be read; using {}", Integer.valueOf(DEFAULT_LIMIT));
            return DEFAULT_LIMIT;
        }
        if (configured < 0) {
            return DEFAULT_LIMIT;
        }
        return configured;
    }
}
