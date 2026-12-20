package com.kerkfleet.aimbientmusic.library;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

import com.kerkfleet.aimbientmusic.remote.RemoteBackoff;

/**
 * Per-entry retry cooldown for transient catalog download failures.
 *
 * Each failure records {@link RemoteBackoff} with a 30 s start, doubling, and
 * a 10 min cap on the supplied monotonic clock.
 */
final class CatalogDownloadRetry {

    private final LongSupplier nanoTime;
    private final Map<String, RemoteBackoff> backoff = new HashMap<>();

    CatalogDownloadRetry(LongSupplier nanoTime) {
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime cannot be null");
    }

    synchronized boolean coolingDown(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return false;
        }
        RemoteBackoff entry = backoff.get(trackId);
        return entry != null && !entry.isReady();
    }

    synchronized void recordTransient(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return;
        }
        RemoteBackoff entry = backoff.computeIfAbsent(
                trackId, ignored -> new RemoteBackoff(nanoTime, RemoteBackoff.DOWNLOAD_MAX_DELAY_MS));
        entry.recordFailure();
    }

    synchronized void recordSuccess(String trackId) {
        if (trackId == null || trackId.isBlank()) {
            return;
        }
        backoff.remove(trackId);
    }

    synchronized void clear() {
        backoff.clear();
    }

    synchronized long currentDelayMs(String trackId) {
        RemoteBackoff entry = backoff.get(trackId);
        return entry == null ? 0L : entry.currentDelayMs();
    }
}
