package com.kerkfleet.aimbientmusic.domain.models;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
/**
 * Enumeration of possible audio playback actions.
 * 
 * These actions represent the different operations that can be
 * performed on audio tracks during playback.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public enum PlaybackAction {

    /**
     * Start playing a track from the beginning.
     */
    PLAY("play"),

    /**
     * Stop playing the current track.
     */
    STOP("stop"),

    /**
     * Pause the current track (can be resumed).
     */
    PAUSE("pause"),

    /**
     * Resume playing a paused track.
     */
    RESUME("resume"),

    /**
     * Fade in a track (gradual volume increase).
     */
    FADE_IN("fade_in"),

    /**
     * Fade out a track (gradual volume decrease).
     */
    FADE_OUT("fade_out"),

    /**
     * Change the volume of the current track.
     */
    VOLUME_CHANGE("volume_change"),

    /**
     * Seek to a specific position in the track.
     */
    SEEK("seek"),

    /**
     * Loop the current track.
     */
    LOOP("loop"),

    /**
     * Crossfade from one track to another.
     */
    CROSSFADE("crossfade");

    private final String configKey;

    PlaybackAction(String configKey) {
        this.configKey = configKey;
    }

    /**
     * Gets the configuration key for this playback action.
     * 
     * @return the config key used in YAML files
     */
    public String getConfigKey() {
        return configKey;
    }

    /**
     * Gets a playback action by its configuration key.
     * 
     * @param configKey the configuration key
     * @return the matching playback action, or null if not found
     */
    public static PlaybackAction fromConfigKey(String configKey) {
        if (configKey == null) {
            return null;
        }

        for (PlaybackAction action : values()) {
            if (AsciiText.equalsIgnoreCase(action.configKey, configKey.trim())) {
                return action;
            }
        }

        return null;
    }

    /**
     * Checks if this action starts audio playback.
     * 
     * @return true for PLAY, RESUME, FADE_IN
     */
    public boolean isStartAction() {
        return this == PLAY || this == RESUME || this == FADE_IN;
    }

    /**
     * Checks if this action stops audio playback.
     * 
     * @return true for STOP, PAUSE, FADE_OUT
     */
    public boolean isStopAction() {
        return this == STOP || this == PAUSE || this == FADE_OUT;
    }

    /**
     * Checks if this action modifies playback parameters.
     * 
     * @return true for VOLUME_CHANGE, SEEK, LOOP
     */
    public boolean isModificationAction() {
        return this == VOLUME_CHANGE || this == SEEK || this == LOOP;
    }

    /**
     * Checks if this action involves fading effects.
     * 
     * @return true for FADE_IN, FADE_OUT, CROSSFADE
     */
    public boolean isFadeAction() {
        return this == FADE_IN || this == FADE_OUT || this == CROSSFADE;
    }
}
