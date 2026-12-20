package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;

/**
 * Fake-clock tests for pause freeze and ducking.
 */
class MusicDirectorPauseTest {

    private static final long SEED = 21L;

    @Test
    @DisplayName("Warm-up, cooldown, and loading timers freeze while paused")
    void timersFreezeWhilePaused() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        ContextSnapshot paused = Snapshots.builder().paused(true).build();

        long warmup = harness.director.warmupElapsedMillis();
        harness.hold(paused, 8_000L);
        assertEquals(warmup, harness.director.warmupElapsedMillis());

        harness.library.matchAvailable = false;
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        harness.library.matchAvailable = false;
        harness.director.updateSettings(DirectorSettings.defaults().withGenerationFrequency(100));
        harness.observe(Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build());
        assertEquals(MusicDirectorState.LOADING_OR_GENERATING, harness.director.state());
        harness.holdCurrent(5_000L);
        long loading = harness.director.loadingElapsedMillis();
        harness.hold(Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .paused(true)
                .build(), 10_000L);
        assertEquals(loading, harness.director.loadingElapsedMillis());
    }

    @Test
    @DisplayName("Unpaused join after a paused first tick starts playback unducked")
    void unpausedJoinAfterPausedFirstTickStartsUnducked() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.observe(Snapshots.builder().paused(true).build());
        assertTrue(harness.audio.ducked);

        harness.observe(Snapshots.plains());
        harness.finishWarmup();
        harness.completeEntryDelay();

        assertFalse(harness.audio.plays.isEmpty(), "first track must start");
        assertFalse(harness.audio.ducked, "unpaused join must start at the normal playback level");
        assertFalse(harness.audio.paused, "unpaused join must not leave playback paused");
        assertFalse(harness.director.ducked());
    }

    @Test
    @DisplayName("Pause ducks audio and resume restores it")
    void pauseDucksAndResumeRestores() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.observe(Snapshots.plains());
        harness.hold(Snapshots.builder().paused(true).build(), 2_000L);
        assertTrue(harness.audio.ducked);
        assertTrue(harness.director.ducked());
        assertFalse(harness.audio.paused, "Escape pause must duck without pausing playback");
        assertFalse(harness.audio.pausedHistory.contains(Boolean.TRUE),
                "Escape pause must not call setPaused(true)");

        harness.hold(Snapshots.plains(), 1_000L);
        assertFalse(harness.audio.ducked);
        assertFalse(harness.director.ducked());
        assertFalse(harness.audio.paused);
    }

    @Test
    @DisplayName("Escape pause ducks audio and does not call setPaused(true)")
    void escapePauseDucksWithoutPausingPlayback() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.observe(Snapshots.plains());
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertFalse(harness.audio.plays.isEmpty(), "playback must start before Escape pause");
        assertFalse(harness.audio.ducked);
        assertFalse(harness.audio.paused);

        harness.observe(Snapshots.builder().paused(true).build());
        assertTrue(harness.audio.ducked, "Escape pause must duck playback");
        assertTrue(harness.director.ducked());
        assertFalse(harness.audio.paused, "Escape pause must not pause OpenAL playback");
        assertFalse(harness.audio.pausedHistory.contains(Boolean.TRUE),
                "Escape pause must not call setPaused(true)");

        harness.observe(Snapshots.plains());
        assertFalse(harness.audio.ducked, "resume must restore playback gain");
        assertFalse(harness.audio.paused);
    }

    @Test
    @DisplayName("Cooldown elapsed time freezes while paused")
    void cooldownFreezesWhilePaused() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmup();
        harness.completeEntryDelay();
        harness.finishCurrentTrack();
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());

        harness.holdCurrent(3_000L);
        long cooldown = harness.director.cooldownElapsedMillis();
        harness.hold(Snapshots.builder().paused(true).build(), 9_000L);
        assertEquals(cooldown, harness.director.cooldownElapsedMillis());
    }
}
