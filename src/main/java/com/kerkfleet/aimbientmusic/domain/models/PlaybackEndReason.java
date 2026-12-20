package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Why a playback session ended.
 *
 * {@link #FAILED} covers corrupt, missing, or unreadable audio.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum PlaybackEndReason {
    FINISHED,
    STOPPED,
    FAILED
}
