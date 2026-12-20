package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.InterruptionStyle;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Fake-clock tests for Interruption Style preemption.
 */
class MusicDirectorInterruptionTest {

    private static final long SEED = 4L;

    @Test
    @DisplayName("Gentle interruption waits for the current track to finish")
    void gentleWaitsForCurrentTrack() {
        DirectorHarness harness = playingAmbient(InterruptionStyle.GENTLE);
        String first = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();

        harness.observe(combatSnapshot(harness));
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(first, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());

        harness.finishCurrentTrack();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.plays.size() > plays);
        assertTrue(harness.audio.lastOptions().loop());
    }

    @Test
    @DisplayName("Responsive soft biome change crossfades while PLAYING")
    void responsiveSoftPreemptsWhilePlaying() {
        DirectorHarness harness = playingAmbient(InterruptionStyle.RESPONSIVE);
        String first = harness.audio.currentTrackId;
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();
        harness.observe(forest);
        harness.holdUntilForest(forest);

        assertEquals("minecraft:forest", harness.director.settled().biomeId());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(!first.equals(harness.audio.currentTrackId)
                || harness.director.waitingForEntryDelay());
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
    }

    private static DirectorHarness playingAmbient(InterruptionStyle style) {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults()
                        .withInterruptionStyle(style)
                        .withMusicFrequency(MusicFrequency.CONTINUOUS));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }

    private static ContextSnapshot combatSnapshot(DirectorHarness harness) {
        return Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
    }
}
