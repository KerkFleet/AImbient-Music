package com.kerkfleet.aimbientmusic.contract.v1;

import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * One catalog track entry.
 *
 * {@code tier} is {@code null} when the JSON omitted it so later routing can
 * default by source catalog. Unknown {@code length_bucket} values become
 * {@code null}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record CatalogTrackV1(
        String trackId,
        CatalogTier tier,
        String url,
        String sha256,
        double durationSec,
        TrackLengthBucket lengthBucket,
        boolean loopable,
        ContextFingerprintV1 fingerprint,
        String licenseSource) {

    /**
     * Replaces a null license with an empty string.
     */
    public CatalogTrackV1 {
        sha256 = sha256 == null ? "" : sha256;
        licenseSource = licenseSource == null ? "" : licenseSource;
    }
}
