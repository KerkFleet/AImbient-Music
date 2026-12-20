package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.PlaybackEndReason;

/**
 * Listener callbacks apply on the next director tick.
 */
class MusicDirectorListenerQueueTest {

    private static final long SEED = 5L;

    @Test
    @DisplayName("Playback ended is applied on the next director tick")
    void endedCallbackAppliesOnNextTick() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        harness.observe(Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build());
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        String trackId = harness.audio.currentTrackId;
        harness.audio.currentTrackId = null;
        harness.director.onPlaybackEnded(trackId, PlaybackEndReason.FINISHED);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        harness.observe(harness.current);
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
    }
}
