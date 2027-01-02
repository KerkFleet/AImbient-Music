package com.kerkfleet.aimbientmusic.remote.hosted;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.OptionalLong;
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

    /**
     * Valid delay-seconds or HTTP-date hint, or empty when the header is
     * missing, malformed, negative, or already past. Huge values saturate
     * instead of overflowing.
     *
     * @param header    {@code Retry-After} header, or null
     * @param wallClock wall clock for HTTP-date parsing
     * @return delay in milliseconds, or empty
     */
    static OptionalLong validDelayMs(String header, Clock wallClock) {
        if (header == null || header.isBlank()) {
            return OptionalLong.empty();
        }
        String trimmed = header.trim();
        try {
            long seconds = Long.parseLong(trimmed);
            if (seconds < 0L) {
                return OptionalLong.empty();
            }
            return OptionalLong.of(secondsToMillisSaturated(seconds));
        } catch (NumberFormatException ignored) {
            return httpDateValidDelayMs(trimmed, wallClock);
        }
    }

    static long secondsToMillisSaturated(long seconds) {
        if (seconds > Long.MAX_VALUE / 1_000L) {
            return Long.MAX_VALUE;
        }
        return seconds * 1_000L;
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

    private static OptionalLong httpDateValidDelayMs(String header, Clock wallClock) {
        try {
            ZonedDateTime when = ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME);
            long delay = when.toInstant().toEpochMilli() - wallClock.millis();
            if (delay <= 0L) {
                return OptionalLong.empty();
            }
            return OptionalLong.of(delay);
        } catch (DateTimeParseException ex) {
            return OptionalLong.empty();
        }
    }
}
