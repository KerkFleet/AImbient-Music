package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Deterministic clock for fade, delay, duck, and slider tests.
 */
final class FakeClock implements PlaybackClock {

    private long now;

    FakeClock(long startMillis) {
        this.now = startMillis;
    }

    @Override
    public long millis() {
        return now;
    }

    void advance(long deltaMillis) {
        now += deltaMillis;
    }
}
