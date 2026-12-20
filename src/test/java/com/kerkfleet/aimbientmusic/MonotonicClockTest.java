package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Production director and adapter wiring share this monotonic clock.
 */
class MonotonicClockTest {

    @Test
    @DisplayName("millis never goes backwards")
    void millisIsMonotonic() {
        MonotonicClock clock = new MonotonicClock();
        long previous = clock.millis();
        assertTrue(previous >= 0L);
        for (int i = 0; i < 50; i++) {
            long now = clock.millis();
            assertTrue(now >= previous, "clock moved backwards from " + previous + " to " + now);
            previous = now;
        }
        assertEquals(ZoneOffset.UTC, clock.getZone());
        assertSame(clock, clock.withZone(ZoneOffset.UTC));
        long millis = clock.millis();
        long instantMillis = clock.instant().toEpochMilli();
        assertTrue(instantMillis >= millis);
        assertTrue(instantMillis - millis <= 5L);
    }
}
