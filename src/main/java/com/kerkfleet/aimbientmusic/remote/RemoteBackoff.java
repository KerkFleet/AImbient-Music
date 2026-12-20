package com.kerkfleet.aimbientmusic.remote;

import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Exponential backoff using monotonic elapsed time.
 *
 * Delays start at 30 s, double each attempt, and cap at 15 min by default.
 * Catalog download retries use {@link #DOWNLOAD_MAX_DELAY_MS} (10 min).
 */
public final class RemoteBackoff {

    public static final long INITIAL_DELAY_MS = 30_000L;
    public static final long MAX_DELAY_MS = 15L * 60L * 1000L;
    public static final long DOWNLOAD_MAX_DELAY_MS = 10L * 60L * 1000L;

    private final LongSupplier nanoTime;
    private final long maxDelayMs;
    private int failures;
    private long lastFailureNanos;

    /**
     * Uses {@link System#nanoTime()} so wall-clock jumps do not shorten waits.
     */
    public RemoteBackoff() {
        this(System::nanoTime);
    }

    /**
     * @param nanoTime monotonic nanosecond clock
     */
    public RemoteBackoff(LongSupplier nanoTime) {
        this(nanoTime, MAX_DELAY_MS);
    }

    /**
     * @param nanoTime   monotonic nanosecond clock
     * @param maxDelayMs cap for the doubled delay
     */
    public RemoteBackoff(LongSupplier nanoTime, long maxDelayMs) {
        this.nanoTime = nanoTime;
        this.maxDelayMs = maxDelayMs <= 0L ? MAX_DELAY_MS : maxDelayMs;
    }

    /**
     * Records a failure at the current monotonic time.
     */
    public synchronized void recordFailure() {
        recordFailureAt(nanoTime.getAsLong());
    }

    /**
     * Records a failure at {@code failureNanos} so a retry wait can start
     * when the attempt began rather than when a late response arrived.
     *
     * @param failureNanos monotonic timestamp for this failure
     */
    public synchronized void recordFailureAt(long failureNanos) {
        failures++;
        lastFailureNanos = failureNanos;
    }

    /**
     * Clears the failure count after a success.
     */
    public synchronized void reset() {
        failures = 0;
        lastFailureNanos = 0L;
    }

    /**
     * Delay for the current failure streak.
     *
     * @return delay in milliseconds
     */
    public synchronized long currentDelayMs() {
        if (failures <= 0) {
            return 0L;
        }
        int shift = Math.min(failures - 1, 16);
        long delay = INITIAL_DELAY_MS << shift;
        if (delay < 0L || delay > maxDelayMs) {
            return maxDelayMs;
        }
        return delay;
    }

    /**
     * True when the current delay has elapsed on the monotonic clock.
     *
     * @return whether a retry may proceed
     */
    public synchronized boolean isReady() {
        if (failures <= 0) {
            return true;
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(nanoTime.getAsLong() - lastFailureNanos);
        return elapsedMs >= currentDelayMs();
    }

    synchronized int failureCount() {
        return failures;
    }
}
