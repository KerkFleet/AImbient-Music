package com.kerkfleet.aimbientmusic.contract.v1;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Hosted {@code POST /v1/generate} request. The client never sends prompt text.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record GenerateRequestV1(
        int schemaVersion,
        ContextFingerprintV1 fingerprint,
        TrackLengthBucket lengthBucket,
        boolean loopable) {

    /**
     * Builds a generate request from a domain track request.
     *
     * @param request domain request
     * @return contract request with {@code schema_version} 1
     */
    public static GenerateRequestV1 fromTrackRequest(TrackRequest request) {
        return new GenerateRequestV1(
                ContextFingerprintV1.SCHEMA_VERSION,
                ContextFingerprintV1.fromDomain(request.context()),
                request.lengthBucket(),
                request.loop());
    }

    /**
     * Builds a generate request from a domain fingerprint plus bucket and loop.
     *
     * @param fingerprint domain fingerprint
     * @param lengthBucket requested length bucket
     * @param loopable whether the track should loop
     * @return contract request
     */
    public static GenerateRequestV1 of(
            ContextFingerprint fingerprint, TrackLengthBucket lengthBucket, boolean loopable) {
        return new GenerateRequestV1(
                ContextFingerprintV1.SCHEMA_VERSION,
                ContextFingerprintV1.fromDomain(fingerprint),
                lengthBucket,
                loopable);
    }
}
