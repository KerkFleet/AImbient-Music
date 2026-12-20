package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EntityTickTimesTest {

    @Test
    @DisplayName("A hit on this tick is inside the five second combat window")
    void hitThisTick() {
        long millis = EntityTickTimes.millisSince(250, 250);

        assertEquals(0L, millis);
        assertTrue(EntityTickTimes.insideCombatWindow(millis));
    }

    @Test
    @DisplayName("A hit one second ago is inside the five second combat window")
    void normalRecentHit() {
        int currentTick = 400;
        int hitTick = currentTick - 20;
        long millis = EntityTickTimes.millisSince(hitTick, currentTick);

        assertEquals(1_000L, millis);
        assertTrue(millis < EntityTickTimes.COMBAT_WINDOW_MILLIS);
        assertTrue(EntityTickTimes.insideCombatWindow(millis));
    }

    @Test
    @DisplayName("Tick math does not subtract the tick count from the wall clock")
    void notWallClock() {
        long millis = EntityTickTimes.millisSince(200, 210);

        assertEquals(500L, millis);
        assertTrue(millis < System.currentTimeMillis());
    }

    @Test
    @DisplayName("A hit older than five seconds is outside the combat window")
    void oldHit() {
        long millis = EntityTickTimes.millisSince(100, 220);

        assertEquals(6_000L, millis);
        assertFalse(EntityTickTimes.insideCombatWindow(millis));
    }

    @Test
    @DisplayName("No recorded hit stays unknown")
    void neverHurt() {
        assertEquals(-1L, EntityTickTimes.millisSince(0, 250));
        assertEquals(-1L, EntityTickTimes.millisSince(-1, 250));
        assertEquals(-1L, EntityTickTimes.millisSince(300, 100));
        assertFalse(EntityTickTimes.insideCombatWindow(-1L));
    }

    @Test
    @DisplayName("Relative hit age becomes an absolute clock timestamp")
    void absoluteTimestampFromAge() {
        assertEquals(9_000L, EntityTickTimes.absoluteTimestamp(10_000L, 1_000L));
        assertEquals(-1L, EntityTickTimes.absoluteTimestamp(10_000L, -1L));
    }
}
