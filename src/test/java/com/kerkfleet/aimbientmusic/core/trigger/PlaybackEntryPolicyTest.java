package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;

/**
 * Fixed-seed tests for fade-in and entry delay.
 */
class PlaybackEntryPolicyTest {

    private static final long SEED = 17L;

    @Test
    @DisplayName("Ambient starts use 2-6 s fade-in and 0-2 s entry delay")
    void ambientStartsUseGentleFadeAndDelay() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmup();
        assertTrue(harness.director.waitingForEntryDelay()
                || harness.director.entryDelayDurationMillis() >= 0L);
        long delay = harness.director.entryDelayDurationMillis();
        assertTrue(delay >= 0L && delay <= 2_000L, "delay " + delay);
        harness.completeEntryDelay();
        PlaybackOptions options = harness.audio.lastOptions();
        assertTrue(options.fadeInMillis() >= 2_000L && options.fadeInMillis() <= 6_000L);
        assertEquals(0L, options.entryDelayMillis());
        assertEquals(delay, harness.director.entryDelayDurationMillis());
    }

    @Test
    @DisplayName("Boss and combat starts use 0.5-1 s fade-in and zero entry delay")
    void hardStartsUseFastFadeAndNoDelay() {
        DirectorHarness combat = new DirectorHarness(SEED);
        combat.finishWarmupWithoutAmbient();
        combat.library.matchAvailable = true;
        combat.observe(Snapshots.builder()
                .lastDamageTakenMillis(combat.clock.millis())
                .hostileNearby()
                .build());
        PlaybackOptions combatOptions = combat.audio.lastOptions();
        assertTrue(combatOptions.fadeInMillis() >= 500L && combatOptions.fadeInMillis() <= 1_000L);
        assertEquals(0L, combatOptions.entryDelayMillis());

        DirectorHarness boss = new DirectorHarness(SEED);
        boss.finishWarmupWithoutAmbient();
        boss.library.matchAvailable = true;
        ContextSnapshot bossSnap = Snapshots.builder().bossBarVisible(true).build();
        boss.observe(bossSnap);
        boss.hold(bossSnap, 5_000L);
        PlaybackOptions bossOptions = boss.audio.lastOptions();
        assertTrue(bossOptions.fadeInMillis() >= 500L && bossOptions.fadeInMillis() <= 1_000L);
        assertEquals(0L, bossOptions.entryDelayMillis());
    }

    @Test
    @DisplayName("Entry delay pauses with the game")
    void entryDelayPausesWithTheGame() {
        DirectorHarness harness = harnessWithPositiveEntryDelay();
        assertTrue(harness.director.waitingForEntryDelay());
        long elapsed = harness.director.entryDelayElapsedMillis();
        harness.hold(Snapshots.builder().paused(true).build(), 5_000L);
        assertEquals(elapsed, harness.director.entryDelayElapsedMillis());
        assertTrue(harness.audio.plays.isEmpty());
        harness.completeEntryDelay();
        assertTrue(!harness.audio.plays.isEmpty());
    }

    @Test
    @DisplayName("Ambient start waits the drawn delay once and plays with zero playback delay")
    void ambientStartWaitsDrawnDelayOnceAndPlaysWithZeroDelay() {
        DirectorHarness harness = harnessWithPositiveEntryDelay();
        long delay = harness.director.entryDelayDurationMillis();
        assertTrue(harness.director.waitingForEntryDelay());
        assertTrue(harness.audio.plays.isEmpty());

        if (delay > 1L) {
            harness.holdCurrent(delay - 1L);
            assertTrue(harness.director.waitingForEntryDelay());
            assertTrue(harness.audio.plays.isEmpty());
            harness.holdCurrent(1L);
        } else {
            harness.holdCurrent(delay);
        }

        assertEquals(1, harness.audio.plays.size());
        PlaybackOptions options = harness.audio.lastOptions();
        assertEquals(0L, options.entryDelayMillis());
        assertTrue(options.fadeInMillis() >= 2_000L && options.fadeInMillis() <= 6_000L);
        assertTrue(!options.loop());
        assertEquals(delay, harness.director.entryDelayDurationMillis());
    }

    @Test
    @DisplayName("Pause during ambient entry delay does not count toward the wait")
    void pauseDuringAmbientEntryDelayDoesNotCount() {
        DirectorHarness harness = harnessWithPositiveEntryDelay();
        long delay = harness.director.entryDelayDurationMillis();
        long elapsed = harness.director.entryDelayElapsedMillis();

        harness.hold(Snapshots.builder().paused(true).build(), 5_000L);
        assertEquals(elapsed, harness.director.entryDelayElapsedMillis());
        assertTrue(harness.director.waitingForEntryDelay());
        assertTrue(harness.audio.plays.isEmpty());

        harness.completeEntryDelay();
        assertEquals(1, harness.audio.plays.size());
        assertEquals(0L, harness.audio.lastOptions().entryDelayMillis());
        assertEquals(delay, harness.director.entryDelayDurationMillis());
    }

    private static DirectorHarness harnessWithPositiveEntryDelay() {
        for (long seed = 1L; seed <= 50L; seed++) {
            DirectorHarness harness = new DirectorHarness(seed);
            harness.finishWarmup();
            if (harness.director.entryDelayDurationMillis() > 0L) {
                return harness;
            }
        }
        throw new AssertionError("expected a seed that draws a positive entry delay");
    }
}
