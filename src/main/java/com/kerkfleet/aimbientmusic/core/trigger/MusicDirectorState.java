package com.kerkfleet.aimbientmusic.core.trigger;

/**
 * Four playback states owned by {@link MusicDirector}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum MusicDirectorState {
    IDLE,
    PLAYING,
    LOADING_OR_GENERATING,
    COOLDOWN
}
