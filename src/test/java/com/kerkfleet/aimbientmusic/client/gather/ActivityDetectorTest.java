package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fake-clock coverage for sustained sneaking and building/mining windows.
 */
class ActivityDetectorTest {

    private MutableMillis clock;
    private ActivityDetector detector;

    @BeforeEach
    void setUp() {
        clock = new MutableMillis(0L);
        detector = new ActivityDetector(clock::millis);
    }

    @Test
    @DisplayName("Shift taps of 1 s, 2 s, and 4.9 s do not emit sneaking")
    void briefShiftTapsDoNotEmitSneaking() {
        holdShift(1_000L);
        assertFalse(detector.sneaking());
        detector.observeSneak(false);
        clock.advance(100L);

        holdShift(2_000L);
        assertFalse(detector.sneaking());
        detector.observeSneak(false);
        clock.advance(100L);

        holdShift(4_900L);
        assertFalse(detector.sneaking());
    }

    @Test
    @DisplayName("Shift held continuously for 5 s emits sneaking")
    void fiveSecondHoldEmitsSneaking() {
        detector.observeSneak(true);
        clock.advance(4_999L);
        detector.observeSneak(true);
        assertFalse(detector.sneaking());
        clock.advance(1L);
        detector.observeSneak(true);
        assertTrue(detector.sneaking());
    }

    @Test
    @DisplayName("Releasing Shift before sneaking starts restarts the hold timer")
    void releaseBeforeStartRestartsHoldTimer() {
        holdShift(4_000L);
        detector.observeSneak(false);
        clock.advance(200L);
        detector.observeSneak(true);
        clock.advance(4_000L);
        detector.observeSneak(true);
        assertFalse(detector.sneaking());
        clock.advance(1_000L);
        detector.observeSneak(true);
        assertTrue(detector.sneaking());
    }

    @Test
    @DisplayName("After sneaking starts, a 2 s release then crouch keeps sneaking active")
    void twoSecondReleaseKeepsSneaking() {
        startSneaking();
        detector.observeSneak(false);
        clock.advance(2_000L);
        assertTrue(detector.sneaking());
        detector.observeSneak(true);
        assertTrue(detector.sneaking());
    }

    @Test
    @DisplayName("After sneaking starts, a 4.9 s release then crouch stays active with no new hold")
    void releaseCooldownKeepsSneakingWithoutRestart() {
        startSneaking();
        detector.observeSneak(false);
        clock.advance(4_900L);
        assertTrue(detector.sneaking());
        detector.observeSneak(true);
        assertTrue(detector.sneaking());
        clock.advance(100L);
        detector.observeSneak(true);
        assertTrue(detector.sneaking());
    }

    @Test
    @DisplayName("Staying uncrouched for 5 s clears sneaking and the next hold must last 5 s")
    void fiveSecondUncrouchClearsSneaking() {
        startSneaking();
        detector.observeSneak(false);
        clock.advance(5_000L);
        detector.observeSneak(false);
        assertFalse(detector.sneaking());

        detector.observeSneak(true);
        clock.advance(4_900L);
        detector.observeSneak(true);
        assertFalse(detector.sneaking());
        clock.advance(100L);
        detector.observeSneak(true);
        assertTrue(detector.sneaking());
    }

    @Test
    @DisplayName("Four placements in 15 s are not building; five are")
    void fivePlacementsStartBuilding() {
        place(4);
        assertFalse(detector.building());
        detector.recordPlacement();
        assertTrue(detector.building());
    }

    @Test
    @DisplayName("Building stays active 9 s after the last placement and ends after 11 s")
    void buildingLingerThenExpires() {
        place(5);
        clock.advance(9_000L);
        assertTrue(detector.building());
        clock.advance(2_000L);
        assertFalse(detector.building());
    }

    @Test
    @DisplayName("Placements older than 15 s drop out of the building window")
    void oldPlacementsDropOutOfBuildingWindow() {
        place(4);
        clock.advance(15_001L);
        detector.recordPlacement();
        assertFalse(detector.building());
        place(4);
        assertTrue(detector.building());
    }

    @Test
    @DisplayName("Four breaks in 15 s are not mining; five are")
    void fiveBreaksStartMining() {
        brk(4);
        assertFalse(detector.mining());
        detector.recordBreak();
        assertTrue(detector.mining());
    }

    @Test
    @DisplayName("Mining stays active 9 s after the last break and ends after 11 s")
    void miningLingerThenExpires() {
        brk(5);
        clock.advance(9_000L);
        assertTrue(detector.mining());
        clock.advance(2_000L);
        assertFalse(detector.mining());
    }

    @Test
    @DisplayName("Breaks older than 15 s drop out of the mining window")
    void oldBreaksDropOutOfMiningWindow() {
        brk(4);
        clock.advance(15_001L);
        detector.recordBreak();
        assertFalse(detector.mining());
        brk(4);
        assertTrue(detector.mining());
    }

    @Test
    @DisplayName("Six seconds of sustained breaking emits mining")
    void sustainedBreakingEmitsMining() {
        detector.observeBreaking(true);
        clock.advance(5_999L);
        detector.observeBreaking(true);
        assertFalse(detector.mining());
        clock.advance(1L);
        detector.observeBreaking(true);
        assertTrue(detector.mining());
    }

    @Test
    @DisplayName("Session end clears sneak, building, and mining counters")
    void sessionEndResetsCounters() {
        startSneaking();
        place(5);
        brk(5);
        detector.observeBreaking(true);
        clock.advance(6_000L);
        detector.observeBreaking(true);
        assertTrue(detector.sneaking());
        assertTrue(detector.building());
        assertTrue(detector.mining());

        detector.reset();
        assertFalse(detector.sneaking());
        assertFalse(detector.building());
        assertFalse(detector.mining());
    }

    private void startSneaking() {
        detector.observeSneak(true);
        clock.advance(ActivityDetector.SNEAK_HOLD_MS);
        detector.observeSneak(true);
        assertTrue(detector.sneaking());
    }

    private void holdShift(long durationMs) {
        detector.observeSneak(true);
        clock.advance(durationMs);
        detector.observeSneak(true);
    }

    private void place(int count) {
        for (int i = 0; i < count; i++) {
            detector.recordPlacement();
        }
    }

    private void brk(int count) {
        for (int i = 0; i < count; i++) {
            detector.recordBreak();
        }
    }

    private static final class MutableMillis {
        private long millis;

        private MutableMillis(long startMillis) {
            this.millis = startMillis;
        }

        private long millis() {
            return millis;
        }

        private void advance(long deltaMillis) {
            millis += deltaMillis;
        }
    }
}
