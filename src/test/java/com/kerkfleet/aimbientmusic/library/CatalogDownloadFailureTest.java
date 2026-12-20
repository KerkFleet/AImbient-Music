package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Classification of catalog download failures.
 */
class CatalogDownloadFailureTest {

    @Test
    @DisplayName("SHA-256 mismatch and HTTP 404/410 quarantine")
    void quarantineCases() {
        assertTrue(CatalogDownloadFailure.quarantines(
                new IllegalStateException("Remote download SHA-256 mismatch")));
        assertTrue(CatalogDownloadFailure.quarantines(
                new IllegalStateException("Remote download returned HTTP 404")));
        assertTrue(CatalogDownloadFailure.quarantines(
                new IllegalStateException("Remote download returned HTTP 410")));
    }

    @Test
    @DisplayName("Timeout, connection, 5xx, and 429 retry")
    void transientCases() {
        assertFalse(CatalogDownloadFailure.quarantines(
                new IllegalStateException("Remote request failed: HTTP timeout")));
        assertFalse(CatalogDownloadFailure.quarantines(
                new IllegalStateException("Remote request failed: connection reset")));
        assertFalse(CatalogDownloadFailure.quarantines(
                new IllegalStateException("Remote download returned HTTP 503")));
        assertFalse(CatalogDownloadFailure.quarantines(
                new IllegalStateException("Remote download returned HTTP 429")));
        assertFalse(CatalogDownloadFailure.quarantines(
                new IllegalStateException(
                        "Remote request failed: java.net.UnknownHostException: catalog.invalid")));
        assertFalse(CatalogDownloadFailure.quarantines(
                new java.util.concurrent.CancellationException("Remote request cancelled")));
        assertFalse(CatalogDownloadFailure.quarantines(null));
    }
}
