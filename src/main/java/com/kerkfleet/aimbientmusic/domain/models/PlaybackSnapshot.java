package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Point-in-time playback state returned by {@link AudioPlaybackPort#snapshot()}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record PlaybackSnapshot(
        boolean playing,
        boolean paused,
        String trackId,
        long positionMillis) {
}
