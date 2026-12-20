package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.FadeReason;

/**
 * Fake-clock tests for death and spectator: fade out and start no new triggers.
 */
class MusicDirectorDeathTest {

    private static final long SEED = 19L;

    @Test
    @DisplayName("Death fades out and starts no new triggers")
    void deathFadesOutAndBlocksTriggers() {
        DirectorHarness harness = playingAmbient();
        int plays = harness.audio.plays.size();

        harness.observe(Snapshots.builder().health(0.0f).activity("dead").build());
        assertFalse(harness.audio.fades.isEmpty());
        assertEquals(FadeReason.HARD_STOP, harness.audio.fades.get(0).reason());
        assertEquals(MusicDirectorState.IDLE, harness.director.state());

        harness.observe(Snapshots.builder()
                .health(0.0f)
                .activity("dead")
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(MusicDirectorState.IDLE, harness.director.state());
    }

    @Test
    @DisplayName("Spectator fades out and starts no new triggers")
    void spectatorFadesOutAndBlocksTriggers() {
        DirectorHarness harness = playingAmbient();
        int plays = harness.audio.plays.size();

        harness.observe(Snapshots.builder().activity("spectator").build());
        assertFalse(harness.audio.fades.isEmpty());
        assertEquals(MusicDirectorState.IDLE, harness.director.state());

        harness.observe(Snapshots.builder()
                .activity("spectator")
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build());
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.audio.currentTrackId == null);
    }

    private static DirectorHarness playingAmbient() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }
}
