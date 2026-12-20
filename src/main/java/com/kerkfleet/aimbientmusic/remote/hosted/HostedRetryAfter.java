package com.kerkfleet.aimbientmusic.remote.hosted;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.concurrent.TimeUnit;

/**
 * Parses {@code Retry-After} as delay-seconds or an HTTP-date.
 */
final class HostedRetryAfter {

    static final long DEFAULT_DELAY_MS = 30_000L;

    private HostedRetryAfter() {
    }

    static long delayMs(String header, Clock wallClock) {
        if (header == null || header.isBlank()) {
            return DEFAULT_DELAY_MS;
        }
        String trimmed = header.trim();
        try {
            long seconds = Long.parseLong(trimmed);
            if (seconds < 0L) {
                return DEFAULT_DELAY_MS;
            }
            return TimeUnit.SECONDS.toMillis(seconds);
        } catch (NumberFormatException ignored) {
            return httpDateDelayMs(trimmed, wallClock);
        }
    }

    private static long httpDateDelayMs(String header, Clock wallClock) {
        try {
            ZonedDateTime when = ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME);
            long delay = when.toInstant().toEpochMilli() - wallClock.millis();
            return Math.max(0L, delay);
        } catch (DateTimeParseException ex) {
            return DEFAULT_DELAY_MS;
        }
    }
}
