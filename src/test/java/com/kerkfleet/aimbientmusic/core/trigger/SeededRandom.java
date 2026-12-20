package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Random;

/**
 * Fixed-seed {@link Random} for deterministic pacing tests.
 */
final class SeededRandom {

    private SeededRandom() {
    }

    static Random of(long seed) {
        return new Random(seed);
    }
}
