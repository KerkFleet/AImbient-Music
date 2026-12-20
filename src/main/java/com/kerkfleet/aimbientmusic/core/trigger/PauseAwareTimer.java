package com.kerkfleet.aimbientmusic.core.trigger;

import java.time.Clock;
import java.util.Objects;

/**
 * Accumulates only unpaused elapsed time from an injected monotonic clock.
 *
 * Dwell, warm-up, cooldown, combat-exit, and loading timers use this type.
 * Each {@link #tick(boolean)} adds at most {@value #MAX_ELAPSED_PER_TICK_MILLIS}
 * milliseconds so a lag spike or a clock that jumps forward cannot skip a
 * dwell. A clock that goes backwards contributes zero.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PauseAwareTimer {

    /**
     * Maximum elapsed time credited by a single tick.
     */
    public static final long MAX_ELAPSED_PER_TICK_MILLIS = 5_000L;

    private final Clock clock;
    private long lastClockMillis;
    private long elapsedMillis;

    /**
     * Creates a timer that reads {@code clock}.
     *
     * @param clock monotonic clock; must not be null
     */
    public PauseAwareTimer(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
        this.lastClockMillis = clock.millis();
    }

    /**
     * Credits unpaused time since the previous tick or construction.
     *
     * Paused ticks still move the clock cursor so paused wall time is not
     * credited after resume.
     *
     * @param paused true when the game is paused
     */
    public void tick(boolean paused) {
        long now = clock.millis();
        long delta = now - lastClockMillis;
        lastClockMillis = now;
        if (paused) {
            return;
        }
        elapsedMillis += clampElapsed(delta);
    }

    /**
     * Clamps a raw clock delta to {@code [0, MAX_ELAPSED_PER_TICK_MILLIS]}.
     *
     * @param deltaMillis raw difference between two clock readings
     * @return clamped elapsed milliseconds
     */
    public static long clampElapsed(long deltaMillis) {
        if (deltaMillis <= 0L) {
            return 0L;
        }
        if (deltaMillis > MAX_ELAPSED_PER_TICK_MILLIS) {
            return MAX_ELAPSED_PER_TICK_MILLIS;
        }
        return deltaMillis;
    }

    /**
     * Returns accumulated unpaused time.
     *
     * @return elapsed milliseconds
     */
    public long elapsedMillis() {
        return elapsedMillis;
    }

    /**
     * Checks whether accumulated time has reached {@code durationMillis}.
     *
     * @param durationMillis threshold
     * @return true when elapsed time is at least the threshold
     */
    public boolean hasReached(long durationMillis) {
        return elapsedMillis >= durationMillis;
    }

    /**
     * Clears accumulated time and resyncs the clock cursor to now.
     */
    public void reset() {
        elapsedMillis = 0L;
        lastClockMillis = clock.millis();
    }
}
