package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Request for a library or generated track that matches the current context.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record TrackRequest(
        ContextFingerprint context,
        TrackLengthBucket lengthBucket,
        PlaybackPriority priority,
        boolean loop) {
}
