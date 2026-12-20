package com.kerkfleet.aimbientmusic.library;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Classifies catalog download failures into session quarantine or retry.
 *
 * Quarantine is limited to corrupt, undecodable, hash-mismatch, and HTTP
 * 404/410 results. Timeouts, connection errors, 5xx, 429, and interrupted
 * downloads retry after backoff.
 */
final class CatalogDownloadFailure {

    private static final Pattern HTTP_STATUS = Pattern.compile("HTTP (\\d{3})");

    private CatalogDownloadFailure() {
    }

    /**
     * True when {@code error} means the catalog file is gone or unusable.
     *
     * @param error download failure, may be null
     * @return whether the entry should be quarantined for the session
     */
    static boolean quarantines(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (shaMismatch(current) || goneStatus(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean shaMismatch(Throwable error) {
        String message = error.getMessage();
        return message != null && message.contains("SHA-256 mismatch");
    }

    private static boolean goneStatus(Throwable error) {
        String message = error.getMessage();
        if (message == null) {
            return false;
        }
        Matcher matcher = HTTP_STATUS.matcher(message);
        if (!matcher.find()) {
            return false;
        }
        int status = Integer.parseInt(matcher.group(1));
        return status == 404 || status == 410;
    }
}
