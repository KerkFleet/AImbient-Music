package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Audio playback seam implemented by Spec 2.
 *
 * {@link #play(LibraryTrack, PlaybackOptions)} is non-blocking. Decode stays
 * off the tick thread.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface AudioPlaybackPort {

    /**
     * Starts playback of {@code track} with {@code options}.
     *
     * @param track   library track to play
     * @param options transition, fade, delay, and loop flags
     */
    void play(LibraryTrack track, PlaybackOptions options);

    /**
     * Enables or disables looping of the current track.
     *
     * @param loop true to loop
     */
    void setLooping(boolean loop);

    /**
     * Fades out and stops the current track.
     *
     * @param fadeMillis fade duration in milliseconds
     * @param reason     why playback is stopping
     */
    void fadeOutAndStop(long fadeMillis, FadeReason reason);

    /**
     * Pauses or resumes playback.
     *
     * @param paused true to pause
     */
    void setPaused(boolean paused);

    /**
     * Ducks or restores playback gain.
     *
     * @param ducked true to duck
     */
    void setDucked(boolean ducked);

    /**
     * Stops all playback, for world unload, logout, or shutdown.
     *
     * @param reason stop reason
     */
    void stopAll(FadeReason reason);

    /**
     * Returns the current playback snapshot.
     *
     * @return playing, paused, track id, and position
     */
    PlaybackSnapshot snapshot();

    /**
     * Sets the listener that receives start and end callbacks.
     *
     * @param listener playback listener, or null to clear
     */
    void setListener(PlaybackListener listener);
}
