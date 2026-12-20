package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fake-port tests for combat and boss looping.
 */
class MusicDirectorCombatLoopTest {

    private static final long SEED = 8L;

    @Test
    @DisplayName("Combat requests use loop true and 0 s cooldown between tracks")
    void combatLoopsWithZeroCooldown() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        enterCombat(harness);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.lastOptions().loop());
        assertEquals(0L, harness.director.entryDelayDurationMillis());

        int plays = harness.audio.plays.size();
        harness.audio.finishCurrent();
        harness.observe(combatSnapshot(harness));
        harness.completeEntryDelay();
        assertEquals(plays + 1, harness.audio.plays.size());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.lastOptions().loop());
    }

    @Test
    @DisplayName("Boss requests use loop true")
    void bossRequestsLoop() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        ContextSnapshot boss = Snapshots.builder().bossBarVisible(true).build();
        harness.observe(boss);
        harness.hold(boss, 5_000L);
        harness.completeEntryDelay();

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.lastOptions().loop());
        assertTrue(harness.director.looping());
    }

    @Test
    @DisplayName("After combat exit looping clears and a normal cooldown follows")
    void combatExitClearsLoopAndStartsCooldown() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        enterCombat(harness);
        harness.completeEntryDelay();
        assertTrue(harness.director.looping());

        ContextSnapshot quiet = Snapshots.plains();
        harness.hold(quiet, 8_000L);
        assertFalse(harness.director.looping());
        assertFalse(harness.audio.looping);

        if (harness.director.state() == MusicDirectorState.PLAYING) {
            harness.finishCurrentTrack();
        }
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertTrue(harness.director.cooldownDurationMillis() > 0L);
    }

    private static void enterCombat(DirectorHarness harness) {
        ContextSnapshot fighting = combatSnapshot(harness);
        harness.observe(fighting);
    }

    private static ContextSnapshot combatSnapshot(DirectorHarness harness) {
        return Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
    }
}
