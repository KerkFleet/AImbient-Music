package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Fake-clock tests for environment dwell.
 *
 * Surface, cave, and underwater share one fixed 10 s pause-aware dwell.
 * The settled snapshot keeps the accepted environment until that dwell ends.
 */
class ContextStabilizerUndergroundTest {

    private static final long SEED = 99L;
    private static final long DWELL = ContextStabilizer.UNDERGROUND_DWELL_MILLIS;

    @Test
    @DisplayName("Underground flag must hold the fixed 10 s dwell")
    void undergroundMustHoldFixedDwell() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot cave = Snapshots.builder().underground(true).build();

        harness.observe(Snapshots.plains());
        harness.observe(cave);
        assertFalse(harness.stabilizer.settled().underground());

        harness.hold(cave, DWELL - 1_000L);
        assertFalse(harness.stabilizer.settled().underground());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));

        harness.hold(cave, 1_000L);
        assertTrue(harness.stabilizer.settled().underground());
        assertTrue(harness.lastTick.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
    }

    @Test
    @DisplayName("Underground flicker shorter than the 10 s dwell emits nothing")
    void shortUndergroundFlickerEmitsNothing() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot cave = Snapshots.builder().underground(true).build();

        harness.observe(Snapshots.plains());
        harness.hold(cave, 2_000L);
        harness.hold(Snapshots.plains(), 1_000L);
        harness.hold(Snapshots.plains(), DWELL);

        assertFalse(harness.stabilizer.settled().underground());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, harness.stabilizer.settled().environment());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
    }

    @Test
    @DisplayName("Surface to underwater emits underground change only after the 10 s dwell")
    void surfaceToUnderwaterEmitsUndergroundChangeOnlyAfterDwell() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot underwater = environment(ContextFingerprint.ENVIRONMENT_UNDERWATER);
        harness.observe(Snapshots.plains());
        harness.observe(underwater);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());

        elapseWithoutUndergroundChange(harness, underwater, DWELL - 1_000L);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());

        StabilizerTick settled = elapse(harness, underwater, 1_000L);
        assertEquals(underwater, harness.stabilizer.settled());
        assertTrue(settled.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
    }

    @Test
    @DisplayName("Underwater to surface emits underground change only after the 10 s dwell")
    void underwaterToSurfaceEmitsUndergroundChangeOnlyAfterDwell() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot underwater = environment(ContextFingerprint.ENVIRONMENT_UNDERWATER);
        ContextSnapshot surface = Snapshots.plains();
        harness.observe(underwater);
        harness.observe(surface);
        assertEquals(underwater, harness.stabilizer.settled());

        elapseWithoutUndergroundChange(harness, surface, DWELL - 1_000L);
        assertEquals(underwater, harness.stabilizer.settled());

        StabilizerTick settled = elapse(harness, surface, 1_000L);
        assertEquals(surface, harness.stabilizer.settled());
        assertTrue(settled.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
    }

    @Test
    @DisplayName("Underwater shorter than the 10 s dwell emits nothing and keeps surface")
    void underwaterShorterThanDwellKeepsSurface() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot underwater = environment(ContextFingerprint.ENVIRONMENT_UNDERWATER);

        harness.observe(Snapshots.plains());
        harness.observe(underwater);
        elapseWithoutUndergroundChange(harness, underwater, DWELL - 1_000L);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());

        harness.observe(Snapshots.plains());
        elapseWithoutUndergroundChange(harness, Snapshots.plains(), DWELL + 1_000L);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, harness.stabilizer.settled().environment());
    }

    @Test
    @DisplayName("Cave peek shorter than the 10 s dwell emits nothing and keeps surface")
    void cavePeekShorterThanDwellKeepsSurface() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);

        harness.observe(Snapshots.plains());
        harness.observe(cave);
        elapseWithoutUndergroundChange(harness, cave, DWELL - 1_000L);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());

        harness.observe(Snapshots.plains());
        elapseWithoutUndergroundChange(harness, Snapshots.plains(), DWELL + 1_000L);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, harness.stabilizer.settled().environment());
        assertFalse(harness.stabilizer.settled().underground());
    }

    @Test
    @DisplayName("Environment dwell does not advance while paused")
    void environmentDwellDoesNotAdvanceWhilePaused() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot underwater = environment(ContextFingerprint.ENVIRONMENT_UNDERWATER);
        ContextSnapshot pausedUnderwater = Snapshots.builder()
                .environment(ContextFingerprint.ENVIRONMENT_UNDERWATER)
                .paused(true)
                .build();

        harness.observe(Snapshots.plains());
        harness.observe(underwater);

        elapseWithoutUndergroundChange(harness, underwater, 3_000L);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());

        elapseWithoutUndergroundChange(harness, pausedUnderwater, 10_000L);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());

        elapseWithoutUndergroundChange(harness, underwater, DWELL - 3_000L - 1_000L);
        assertEquals(Snapshots.plains(), harness.stabilizer.settled());

        StabilizerTick settled = elapse(harness, underwater, 1_000L);
        assertEquals(underwater, harness.stabilizer.settled());
        assertTrue(settled.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
    }

    @Test
    @DisplayName("Dimension change adopts the new environment immediately")
    void dimensionChangeAdoptsEnvironmentImmediately() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot netherUnderwater = Snapshots.builder()
                .dimension("the_nether")
                .environment(ContextFingerprint.ENVIRONMENT_UNDERWATER)
                .build();

        harness.observe(Snapshots.plains());
        StabilizerTick changed = harness.observe(netherUnderwater);

        assertTrue(changed.triggers().contains(StabilizedTrigger.DIMENSION_CHANGE));
        assertFalse(changed.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
        assertEquals(netherUnderwater, harness.stabilizer.settled());

        elapseWithoutUndergroundChange(harness, netherUnderwater, DWELL + 1_000L);
        assertEquals(netherUnderwater, harness.stabilizer.settled());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
    }

    private static ContextSnapshot environment(String environment) {
        return Snapshots.builder().environment(environment).build();
    }

    private static StabilizerTick elapse(
            StabilizerHarness harness, ContextSnapshot snapshot, long durationMillis) {
        long remaining = durationMillis;
        StabilizerTick tick = harness.lastTick;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            harness.clock.advance(step);
            tick = harness.observe(snapshot);
            remaining -= step;
        }
        return tick;
    }

    private static void elapseWithoutUndergroundChange(
            StabilizerHarness harness, ContextSnapshot snapshot, long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            harness.clock.advance(step);
            StabilizerTick tick = harness.observe(snapshot);
            assertFalse(tick.triggers().contains(StabilizedTrigger.UNDERGROUND_CHANGE));
            remaining -= step;
        }
    }
}
