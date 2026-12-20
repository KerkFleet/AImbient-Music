package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Wall-clock implementation of {@link PlaybackClock}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class SystemPlaybackClock implements PlaybackClock {

    @Override
    public long millis() {
        return System.currentTimeMillis();
    }
}
