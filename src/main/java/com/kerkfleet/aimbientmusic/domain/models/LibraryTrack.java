package com.kerkfleet.aimbientmusic.domain.models;

import java.nio.file.Path;

/**
 * Indexed local or cached track that the library can select for playback.
 *
 * {@code local} means the track is user-provided and must never be evicted.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record LibraryTrack(
        String id,
        Path file,
        long durationMillis,
        TrackLengthBucket bucket,
        ContextFingerprint tags,
        boolean pinned,
        boolean local) {
}
