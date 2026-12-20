package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fixed-seed tests that hard triggers always proceed from IDLE.
 */
class HardTriggerNeverSkippedTest {

    @Test
    @DisplayName("Boss, combat, dimension, and structure always proceed in IDLE")
    void hardTriggersAlwaysProceedAcrossSeeds() {
        for (long seed = 1L; seed <= 40L; seed++) {
            assertPlays(seed, this::combat);
            assertPlays(seed, this::boss);
            assertPlays(seed, this::dimension);
            assertPlays(seed, this::structure);
        }
    }

    private void assertPlays(long seed, Trigger trigger) {
        DirectorHarness harness = new DirectorHarness(seed);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        trigger.fire(harness);
        assertEquals(
                MusicDirectorState.PLAYING,
                harness.director.state(),
                "seed " + seed + " skipped a hard trigger");
    }

    private void combat(DirectorHarness harness) {
        harness.observe(Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build());
    }

    private void boss(DirectorHarness harness) {
        ContextSnapshot boss = Snapshots.builder().bossBarVisible(true).build();
        harness.observe(boss);
        harness.hold(boss, 5_000L);
    }

    private void dimension(DirectorHarness harness) {
        harness.observe(Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build());
    }

    private void structure(DirectorHarness harness) {
        harness.observe(Snapshots.builder()
                .structures(new StructureSighting("minecraft:village", 3, 7))
                .build());
    }

    @FunctionalInterface
    private interface Trigger {
        void fire(DirectorHarness harness);
    }
}
