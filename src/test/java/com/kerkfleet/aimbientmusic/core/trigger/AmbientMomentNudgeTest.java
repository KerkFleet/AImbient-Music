package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fixed-seed tests for dawn, dusk, and thunderstorm nudges.
 */
class AmbientMomentNudgeTest {

    private static final int SAMPLES = 400;

    @Test
    @DisplayName("Dawn rolls once at about 45% only when IDLE")
    void dawnRollsOnceWhenIdle() {
        assertIdleOneShotRate(seed -> {
            DirectorHarness harness = idleAfterWarmup(seed);
            harness.observe(Snapshots.builder().timeOfDay("dawn").build());
            return harness;
        }, harness -> harness.observe(Snapshots.builder().timeOfDay("dawn").build()));
    }

    @Test
    @DisplayName("Dusk rolls once at about 45% only when IDLE")
    void duskRollsOnceWhenIdle() {
        assertIdleOneShotRate(seed -> {
            DirectorHarness harness = idleAfterWarmup(seed);
            harness.observe(Snapshots.builder().timeOfDay("dusk").build());
            return harness;
        }, harness -> harness.observe(Snapshots.builder().timeOfDay("dusk").build()));
    }

    @Test
    @DisplayName("No dawn roll while PLAYING or COOLDOWN")
    void noDawnRollWhilePlayingOrCooldown() {
        assertNoRollWhilePlayingOrCooldown(
                Snapshots.builder()
                        .dimension("the_nether")
                        .biomeId("minecraft:nether_wastes")
                        .timeOfDay("dawn")
                        .build());
    }

    @Test
    @DisplayName("No dusk roll while PLAYING or COOLDOWN")
    void noDuskRollWhilePlayingOrCooldown() {
        assertNoRollWhilePlayingOrCooldown(
                Snapshots.builder()
                        .dimension("the_nether")
                        .biomeId("minecraft:nether_wastes")
                        .timeOfDay("dusk")
                        .build());
    }

    @Test
    @DisplayName("Thunderstorm start can nudge only from IDLE")
    void thunderstormNudgesFromIdle() {
        int plays = 0;
        for (int i = 0; i < 200; i++) {
            DirectorHarness harness = idleAfterWarmup(4000L + i);
            harness.observe(Snapshots.builder().weather("thunderstorm").build());
            if (harness.director.state() == MusicDirectorState.PLAYING) {
                plays++;
            }
        }
        double rate = plays / 200.0;
        assertTrue(rate >= 0.35 && rate <= 0.55, "thunderstorm nudge rate " + rate);
    }

    @Test
    @DisplayName("No thunderstorm roll while PLAYING or COOLDOWN")
    void noThunderstormRollWhilePlayingOrCooldown() {
        assertNoRollWhilePlayingOrCooldown(
                Snapshots.builder()
                        .dimension("the_nether")
                        .biomeId("minecraft:nether_wastes")
                        .weather("thunderstorm")
                        .build());
    }

    private static void assertIdleOneShotRate(IdleStart start, IdleHold hold) {
        int plays = 0;
        for (int i = 0; i < SAMPLES; i++) {
            DirectorHarness harness = start.begin(3000L + i);
            if (harness.director.state() == MusicDirectorState.PLAYING) {
                plays++;
            }
            int playsAfterFirst = harness.audio.plays.size();
            boolean waiting = harness.director.waitingForEntryDelay();
            hold.again(harness);
            if (harness.director.state() == MusicDirectorState.PLAYING && !waiting) {
                assertEquals(playsAfterFirst, harness.audio.plays.size());
            }
        }
        double rate = plays / (double) SAMPLES;
        assertTrue(rate >= 0.38 && rate <= 0.52, "nudge rate " + rate);
    }

    private static void assertNoRollWhilePlayingOrCooldown(ContextSnapshot moment) {
        DirectorHarness playing = playingNether(11L);
        int plays = playing.audio.plays.size();
        playing.observe(moment);
        assertEquals(MusicDirectorState.PLAYING, playing.director.state());
        assertEquals(plays, playing.audio.plays.size());

        DirectorHarness cooldown = playingNether(12L);
        cooldown.finishCurrentTrack();
        assertEquals(MusicDirectorState.COOLDOWN, cooldown.director.state());
        int cooldownPlays = cooldown.audio.plays.size();
        cooldown.observe(moment);
        assertEquals(MusicDirectorState.COOLDOWN, cooldown.director.state());
        assertEquals(cooldownPlays, cooldown.audio.plays.size());
    }

    private static DirectorHarness playingNether(long seed) {
        DirectorHarness harness = idleAfterWarmup(seed);
        harness.observe(Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build());
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static DirectorHarness idleAfterWarmup(long seed) {
        DirectorHarness harness = new DirectorHarness(seed);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        return harness;
    }

    @FunctionalInterface
    private interface IdleStart {
        DirectorHarness begin(long seed);
    }

    @FunctionalInterface
    private interface IdleHold {
        void again(DirectorHarness harness);
    }
}
