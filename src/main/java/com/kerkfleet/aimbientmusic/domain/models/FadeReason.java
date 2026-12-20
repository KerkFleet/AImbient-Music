package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Why playback is fading out or stopping.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum FadeReason {
    TRACK_END,
    SOFT_INTERRUPT,
    HARD_STOP,
    SESSION_END
}
