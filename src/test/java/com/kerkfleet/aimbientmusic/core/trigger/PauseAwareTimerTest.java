package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fake-clock tests for {@link PauseAwareTimer}.
 *
 * Dwell, warm-up, cooldown, combat-exit, and loading timers all use this type,
 * so freezing and clamping here covers those uses.
 */
class PauseAwareTimerTest {

    @Test
    @DisplayName("Unpaused ticks accumulate elapsed time")
    void unpausedTicksAccumulateElapsedTime() {
        MutableClock clock = new MutableClock(0L);
        PauseAwareTimer timer = new PauseAwareTimer(clock);

        clock.advance(1_000L);
        timer.tick(false);
        clock.advance(1_000L);
        timer.tick(false);

        assertEquals(2_000L, timer.elapsedMillis());
        assertTrue(timer.hasReached(2_000L));
        assertFalse(timer.hasReached(2_001L));
    }

    @Test
    @DisplayName("Dwell, warm-up, cooldown, combat-exit, and loading timers freeze while paused")
    void timersFreezeWhilePausedAndResumeAfter() {
        MutableClock clock = new MutableClock(0L);
        PauseAwareTimer dwell = new PauseAwareTimer(clock);
        PauseAwareTimer warmup = new PauseAwareTimer(clock);
        PauseAwareTimer cooldown = new PauseAwareTimer(clock);
        PauseAwareTimer combatExit = new PauseAwareTimer(clock);
        PauseAwareTimer loading = new PauseAwareTimer(clock);

        clock.advance(3_000L);
        tickAll(false, dwell, warmup, cooldown, combatExit, loading);

        clock.advance(10_000L);
        tickAll(true, dwell, warmup, cooldown, combatExit, loading);

        assertEquals(3_000L, dwell.elapsedMillis());
        assertEquals(3_000L, warmup.elapsedMillis());
        assertEquals(3_000L, cooldown.elapsedMillis());
        assertEquals(3_000L, combatExit.elapsedMillis());
        assertEquals(3_000L, loading.elapsedMillis());

        clock.advance(2_000L);
        tickAll(false, dwell, warmup, cooldown, combatExit, loading);

        assertEquals(5_000L, dwell.elapsedMillis());
        assertEquals(5_000L, warmup.elapsedMillis());
        assertEquals(5_000L, cooldown.elapsedMillis());
        assertEquals(5_000L, combatExit.elapsedMillis());
        assertEquals(5_000L, loading.elapsedMillis());
    }

    @Test
    @DisplayName("Lag spikes clamp elapsed time to 5 s per tick")
    void lagSpikeClampsElapsedToFiveSeconds() {
        MutableClock clock = new MutableClock(0L);
        PauseAwareTimer timer = new PauseAwareTimer(clock);

        clock.advance(20_000L);
        timer.tick(false);

        assertEquals(5_000L, timer.elapsedMillis());
        assertEquals(5_000L, PauseAwareTimer.clampElapsed(20_000L));
    }

    @Test
    @DisplayName("A clock that goes backwards contributes zero elapsed time")
    void clockGoingBackwardsAddsZero() {
        MutableClock clock = new MutableClock(5_000L);
        PauseAwareTimer timer = new PauseAwareTimer(clock);

        clock.advance(2_000L);
        timer.tick(false);
        clock.setMillis(1_000L);
        timer.tick(false);

        assertEquals(2_000L, timer.elapsedMillis());
        assertEquals(0L, PauseAwareTimer.clampElapsed(-4_000L));
    }

    @Test
    @DisplayName("Reset clears elapsed time")
    void resetClearsElapsedTime() {
        MutableClock clock = new MutableClock(0L);
        PauseAwareTimer timer = new PauseAwareTimer(clock);
        clock.advance(1_000L);
        timer.tick(false);

        timer.reset();

        assertEquals(0L, timer.elapsedMillis());
        clock.advance(1_000L);
        timer.tick(false);
        assertEquals(1_000L, timer.elapsedMillis());
    }

    private static void tickAll(boolean paused, PauseAwareTimer... timers) {
        for (PauseAwareTimer timer : timers) {
            timer.tick(paused);
        }
    }
}
