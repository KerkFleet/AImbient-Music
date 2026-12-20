package com.kerkfleet.aimbientmusic.foundation;

/**
 * Strips CR and LF from values interpolated into log lines so a crafted
 * string cannot split or forge a log record.
 */
public final class LogSanitizer {

    private LogSanitizer() {
    }

    /**
     * Replaces carriage return and line feed with underscores.
     *
     * @param value log text, or null
     * @return sanitized text, or null when {@code value} is null
     */
    public static String sanitize(String value) {
        if (value == null) {
            return null;
        }
        return value.replace('\r', '_').replace('\n', '_');
    }
}
