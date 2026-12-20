package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Millisecond clock used by fades, delays, ducking, and slider refresh.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public interface PlaybackClock {

    /**
     * Returns the current time in milliseconds.
     *
     * @return monotonic or wall-clock milliseconds
     */
    long millis();
}
