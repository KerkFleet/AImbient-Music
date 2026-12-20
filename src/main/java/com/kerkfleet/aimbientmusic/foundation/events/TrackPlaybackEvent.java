package com.kerkfleet.aimbientmusic.foundation.events;

import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackAction;

/**
 * Event published when track playback actions occur.
 * 
 * This event covers all playback-related actions including starting,
 * stopping, pausing, resuming, and volume changes.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class TrackPlaybackEvent extends MusicEvent {

    private final IAudioTrack track;
    private final PlaybackAction action;
    private final float volume;
    private final boolean successful;
    private final String errorMessage;

    /**
     * Creates a new track playback event for successful actions.
     * 
     * @param track  the audio track (must not be null)
     * @param action the playback action (must not be null)
     * @param volume the playback volume (0.0 to 1.0)
     * @throws IllegalArgumentException if track or action is null, or volume is
     *                                  invalid
     */
    public TrackPlaybackEvent(IAudioTrack track, PlaybackAction action, float volume) {
        this(track, action, volume, true, null);
    }

    /**
     * Creates a new track playback event.
     * 
     * @param track        the audio track (must not be null)
     * @param action       the playback action (must not be null)
     * @param volume       the playback volume (0.0 to 1.0)
     * @param successful   whether the action was successful
     * @param errorMessage error message if unsuccessful (may be null)
     * @throws IllegalArgumentException if track or action is null, or volume is
     *                                  invalid
     */
    public TrackPlaybackEvent(IAudioTrack track, PlaybackAction action, float volume,
            boolean successful, String errorMessage) {
        super();
        if (track == null) {
            throw new IllegalArgumentException("Track cannot be null");
        }
        if (action == null) {
            throw new IllegalArgumentException("Action cannot be null");
        }
        if (volume < 0.0f || volume > 1.0f) {
            throw new IllegalArgumentException("Volume must be between 0.0 and 1.0");
        }

        this.track = track;
        this.action = action;
        this.volume = volume;
        this.successful = successful;
        this.errorMessage = errorMessage;
    }

    /**
     * Gets the audio track.
     * 
     * @return the track
     */
    public IAudioTrack getTrack() {
        return track;
    }

    /**
     * Gets the playback action.
     * 
     * @return the action
     */
    public PlaybackAction getAction() {
        return action;
    }

    /**
     * Gets the playback volume.
     * 
     * @return volume between 0.0 and 1.0
     */
    public float getVolume() {
        return volume;
    }

    /**
     * Checks if the playback action was successful.
     * 
     * @return true if successful, false otherwise
     */
    public boolean isSuccessful() {
        return successful;
    }

    /**
     * Gets the error message if the action failed.
     * 
     * @return error message, or null if successful
     */
    public String getErrorMessage() {
        return errorMessage;
    }

    /**
     * Checks if this event represents a track starting.
     * 
     * @return true if action is PLAY or RESUME
     */
    public boolean isTrackStarting() {
        return action == PlaybackAction.PLAY || action == PlaybackAction.RESUME;
    }

    /**
     * Checks if this event represents a track stopping.
     * 
     * @return true if action is STOP or PAUSE
     */
    public boolean isTrackStopping() {
        return action == PlaybackAction.STOP || action == PlaybackAction.PAUSE;
    }

    @Override
    public String toString() {
        String status = successful ? "SUCCESS" : "FAILED";
        String error = successful ? "" : String.format(" (error: %s)", errorMessage);

        return String.format("TrackPlaybackEvent{action=%s, track=%s, volume=%.2f, %s%s, id=%s}",
                action,
                track.getClass().getSimpleName(),
                volume,
                status,
                error,
                getEventId().toString().substring(0, 8));
    }
}
