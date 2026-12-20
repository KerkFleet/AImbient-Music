package com.kerkfleet.aimbientmusic.remote.hosted;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Fake monotonic and wall clocks for hosted status, Retry-After, and backoff tests.
 */
final class FakeHostedClock extends Clock implements LongSupplier {

    private long nanos;
    private long epochMillis;

    FakeHostedClock(long startEpochMillis) {
        this.epochMillis = startEpochMillis;
        this.nanos = TimeUnit.MILLISECONDS.toNanos(startEpochMillis);
    }

    void advanceMillis(long deltaMillis) {
        nanos += TimeUnit.MILLISECONDS.toNanos(deltaMillis);
        epochMillis += deltaMillis;
    }

    @Override
    public long getAsLong() {
        return nanos;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return Instant.ofEpochMilli(epochMillis);
    }

    @Override
    public long millis() {
        return epochMillis;
    }
}
