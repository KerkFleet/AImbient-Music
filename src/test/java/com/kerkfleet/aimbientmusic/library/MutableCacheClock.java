package com.kerkfleet.aimbientmusic.library;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/**
 * Mutable UTC clock for last-played eviction tests.
 */
final class MutableCacheClock extends Clock {

    private Instant instant;

    MutableCacheClock(Instant instant) {
        this.instant = instant;
    }

    void advanceMillis(long millis) {
        instant = instant.plusMillis(millis);
    }

    @Override
    public ZoneOffset getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return instant;
    }
}
