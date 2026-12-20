package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Playback callbacks produced by Spec 2 and handled by Spec 1.
 *
 * Callbacks may arrive off the client thread.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface PlaybackListener {

    /**
     * Called when a track starts playing.
     *
     * @param trackId started track id
     */
    void onPlaybackStarted(String trackId);

    /**
     * Called when a track ends.
     *
     * @param trackId ended track id
     * @param reason  finish, stop, or failure
     */
    void onPlaybackEnded(String trackId, PlaybackEndReason reason);
}
