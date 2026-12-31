package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Advances a fake clock in 1 s steps while feeding the stabilizer.
 */
final class StabilizerHarness {

    final MutableClock clock;
    final ContextStabilizer stabilizer;
    final List<ContextSnapshot> observed = new ArrayList<>();
    StabilizerTick lastTick;

    StabilizerHarness(long seed) {
        this(seed, CombatIntensity.DEFAULT);
    }

    StabilizerHarness(long seed, CombatIntensity intensity) {
        this.clock = new MutableClock(0L);
        this.stabilizer = new ContextStabilizer(clock, new Random(seed), intensity);
    }

    StabilizerTick observe(ContextSnapshot snapshot) {
        observed.add(snapshot);
        lastTick = stabilizer.tick(snapshot);
        return lastTick;
    }

    StabilizerTick hold(ContextSnapshot snapshot, long durationMillis) {
        StabilizerTick tick = lastTick;
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            clock.advance(step);
            tick = observe(snapshot);
            remaining -= step;
        }
        return tick;
    }

    boolean settledEqualsObserved(ContextSnapshot settled) {
        for (ContextSnapshot snapshot : observed) {
            if (snapshot.equals(settled)) {
                return true;
            }
        }
        return false;
    }

    long holdUntil(ContextSnapshot snapshot, long maxMillis, SettledCheck check) {
        long held = 0L;
        while (!check.matches(this) && held < maxMillis) {
            hold(snapshot, 1_000L);
            held += 1_000L;
        }
        return held;
    }

    @FunctionalInterface
    interface SettledCheck {
        boolean matches(StabilizerHarness harness);
    }
}
