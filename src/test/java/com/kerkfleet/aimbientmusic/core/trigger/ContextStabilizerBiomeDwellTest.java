package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fake-clock and fixed-seed tests for trailing-edge biome dwell.
 */
class ContextStabilizerBiomeDwellTest {

    private static final long SEED = 42L;

    @Test
    @DisplayName("Biome settles only after its drawn dwell")
    void biomeSettlesOnlyAfterDrawnDwell() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();

        harness.observe(Snapshots.plains());
        harness.observe(forest);
        assertEquals("minecraft:plains", harness.stabilizer.settled().biomeId());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.BIOME_CHANGE));

        harness.hold(forest, 7_000L);
        assertEquals("minecraft:plains", harness.stabilizer.settled().biomeId());

        long remaining = harness.holdUntil(
                forest,
                12_000L,
                current -> "minecraft:forest".equals(current.stabilizer.settled().biomeId()));
        long drawn = 7_000L + remaining;
        assertEquals("minecraft:forest", harness.stabilizer.settled().biomeId());
        assertTrue(drawn >= 8_000L && drawn <= 18_000L);
    }

    @Test
    @DisplayName("Border bounce does not fire a biome trigger")
    void borderBounceDoesNotFire() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();

        harness.observe(Snapshots.plains());
        harness.hold(forest, 2_000L);
        harness.hold(Snapshots.plains(), 1_000L);
        harness.hold(Snapshots.plains(), 20_000L);

        assertEquals("minecraft:plains", harness.stabilizer.settled().biomeId());
        assertFalse(harness.lastTick.triggers().contains(StabilizedTrigger.BIOME_CHANGE));
    }

    @Test
    @DisplayName("Elytra flight pauses biome dwell without resetting it")
    void elytraPausesBiomeDwellWithoutReset() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot flyingForest = Snapshots.builder()
                .biomeId("minecraft:forest")
                .elytraFlying(true)
                .build();
        ContextSnapshot landedForest = Snapshots.builder().biomeId("minecraft:forest").build();

        harness.observe(Snapshots.plains());
        harness.observe(flyingForest);
        harness.hold(flyingForest, 20_000L);
        assertEquals("minecraft:plains", harness.stabilizer.settled().biomeId());

        harness.hold(landedForest, 7_000L);
        assertEquals("minecraft:plains", harness.stabilizer.settled().biomeId());

        harness.holdUntil(
                landedForest,
                12_000L,
                current -> "minecraft:forest".equals(current.stabilizer.settled().biomeId()));
        assertEquals("minecraft:forest", harness.stabilizer.settled().biomeId());
    }

    @Test
    @DisplayName("Same seed draws the same biome dwell")
    void sameSeedDrawsSameBiomeDwell() {
        long first = millisUntilBiomeSettles(SEED);
        long second = millisUntilBiomeSettles(SEED);
        assertEquals(first, second);
        assertTrue(first >= 8_000L && first <= 18_000L);
    }

    @Test
    @DisplayName("Recently visited biome uses the longer 16-28 s dwell")
    void recentlyVisitedBiomeUsesLongerDwell() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();
        ContextSnapshot desert = Snapshots.builder().biomeId("minecraft:desert").build();

        harness.observe(Snapshots.plains());
        harness.observe(forest);
        harness.hold(forest, 18_000L);
        assertEquals("minecraft:forest", harness.stabilizer.settled().biomeId());

        harness.observe(desert);
        harness.hold(desert, 18_000L);
        assertEquals("minecraft:desert", harness.stabilizer.settled().biomeId());

        harness.observe(forest);
        harness.hold(forest, 15_000L);
        assertEquals("minecraft:desert", harness.stabilizer.settled().biomeId());

        harness.hold(forest, 13_000L);
        assertEquals("minecraft:forest", harness.stabilizer.settled().biomeId());
    }

    private static long millisUntilBiomeSettles(long seed) {
        StabilizerHarness harness = new StabilizerHarness(seed);
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();
        harness.observe(Snapshots.plains());
        harness.observe(forest);
        return harness.holdUntil(
                forest,
                30_000L,
                current -> "minecraft:forest".equals(current.stabilizer.settled().biomeId()));
    }
}
