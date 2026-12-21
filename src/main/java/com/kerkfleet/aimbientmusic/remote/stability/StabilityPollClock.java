package com.kerkfleet.aimbientmusic.remote.stability;

/**
 * Monotonic clock for Stable Audio 3 poll backoff.
 *
 * {@link #sleep(long)} runs on the remote executor, never on the tick or
 * render thread. Tests supply a clock whose sleep advances time without waiting.
 */
interface StabilityPollClock {

    /**
     * Elapsed milliseconds on this clock.
     *
     * @return monotonic milliseconds
     */
    long millis();

    /**
     * Waits {@code delayMillis} on this clock. A positive delay must be
     * interruptible.
     *
     * @param delayMillis delay, zero or negative returns immediately
     * @throws InterruptedException when the wait is cancelled
     */
    void sleep(long delayMillis) throws InterruptedException;
}
