package com.kerkfleet.aimbientmusic.contract.v1;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Successful hosted generation response.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record GenerateResponseV1(
        int schemaVersion,
        String trackId,
        String downloadUrl,
        String sha256,
        double durationSec,
        TrackLengthBucket lengthBucket,
        boolean loopable,
        ContextFingerprintV1 fingerprint,
        Integer creditsRemaining) {

    /**
     * Replaces a null hash with an empty string.
     */
    public GenerateResponseV1 {
        sha256 = sha256 == null ? "" : sha256;
    }
}
