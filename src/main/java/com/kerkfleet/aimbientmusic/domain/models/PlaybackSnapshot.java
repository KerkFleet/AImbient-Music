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
        long positionMillis,
        int completedLoops) {

    /**
     * Snapshot with no completed loop wraps.
     *
     * @param playing         true when a track is playing
     * @param paused          true when playback is paused
     * @param trackId         current track id, or null
     * @param positionMillis  playback position
     */
    public PlaybackSnapshot(boolean playing, boolean paused, String trackId, long positionMillis) {
        this(playing, paused, trackId, positionMillis, 0);
    }
}
