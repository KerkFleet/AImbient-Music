package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Request for a library or generated track that matches the current context.
 *
 * {@code insideStructure} is a local builder input, not a {@code v1} field.
 * It is {@code true} when the nearest-structure fingerprint distance is
 * {@code 0}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record TrackRequest(
        ContextFingerprint context,
        TrackLengthBucket lengthBucket,
        PlaybackPriority priority,
        boolean loop,
        boolean insideStructure) {

    /**
     * Builds a request that treats the named structure as nearby, not inside.
     *
     * @param context fingerprint
     * @param lengthBucket length bucket
     * @param priority playback priority
     * @param loop true when the track should loop
     */
    public TrackRequest(
            ContextFingerprint context,
            TrackLengthBucket lengthBucket,
            PlaybackPriority priority,
            boolean loop) {
        this(context, lengthBucket, priority, loop, false);
    }
}
