package com.kerkfleet.aimbientmusic.remote.stability;

import java.util.concurrent.TimeUnit;

/**
 * Production poll clock. Elapsed time follows {@link System#nanoTime()} so a
 * wall-clock jump does not shorten the poll timeout.
 */
final class SystemStabilityPollClock implements StabilityPollClock {

    static final SystemStabilityPollClock INSTANCE = new SystemStabilityPollClock();

    private final long startNanos = System.nanoTime();

    private SystemStabilityPollClock() {
    }

    @Override
    public long millis() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    @Override
    public void sleep(long delayMillis) throws InterruptedException {
        if (delayMillis > 0L) {
            Thread.sleep(delayMillis);
        }
    }
}
