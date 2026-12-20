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
        int plays = 0;
        for (int i = 0; i < SAMPLES; i++) {
            DirectorHarness harness = idleAfterWarmup(3000L + i);
            harness.observe(Snapshots.builder().timeOfDay("dawn").build());
            if (harness.director.state() == MusicDirectorState.PLAYING) {
                plays++;
            }
            int playsAfterFirst = harness.audio.plays.size();
            boolean waiting = harness.director.waitingForEntryDelay();
            harness.observe(Snapshots.builder().timeOfDay("dawn").build());
            if (harness.director.state() == MusicDirectorState.PLAYING && !waiting) {
                assertEquals(playsAfterFirst, harness.audio.plays.size());
            }
        }
        double rate = plays / (double) SAMPLES;
        assertTrue(rate >= 0.38 && rate <= 0.52, "dawn nudge rate " + rate);
    }

    @Test
    @DisplayName("No dawn roll while PLAYING or COOLDOWN")
    void noRollWhilePlayingOrCooldown() {
        DirectorHarness playing = idleAfterWarmup(11L);
        playing.library.matchAvailable = true;
        playing.observe(Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build());
        playing.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, playing.director.state());
        int plays = playing.audio.plays.size();
        playing.observe(Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .timeOfDay("dawn")
                .build());
        assertEquals(plays, playing.audio.plays.size());

        DirectorHarness cooldown = idleAfterWarmup(12L);
        cooldown.observe(Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build());
        cooldown.completeEntryDelay();
        cooldown.finishCurrentTrack();
        assertEquals(MusicDirectorState.COOLDOWN, cooldown.director.state());
        int cooldownPlays = cooldown.audio.plays.size();
        cooldown.observe(Snapshots.builder().timeOfDay("dawn").build());
        assertEquals(MusicDirectorState.COOLDOWN, cooldown.director.state());
        assertEquals(cooldownPlays, cooldown.audio.plays.size());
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

    private static DirectorHarness idleAfterWarmup(long seed) {
        DirectorHarness harness = new DirectorHarness(seed);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        return harness;
    }
}
