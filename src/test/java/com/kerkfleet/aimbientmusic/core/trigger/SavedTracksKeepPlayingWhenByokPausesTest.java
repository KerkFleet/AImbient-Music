package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.GenerationAvailability;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;

/**
 * Saved-track playback continues after BYOK generation becomes unavailable.
 * Fake clock, fixed seed, and a fake generation port. No network.
 */
class SavedTracksKeepPlayingWhenByokPausesTest {

    private static final long SEED = 54L;

    @Test
    @DisplayName("A playing saved track keeps playing after generation becomes unavailable")
    void savedTrackKeepsPlayingAfterGenerationUnavailable() {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults()
                        .withMusicFrequency(MusicFrequency.BALANCED)
                        .withGenerationFrequency(0));
        harness.generation.availability = GenerationAvailability.AVAILABLE;
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        String playing = harness.audio.currentTrackId;
        assertTrue(playing != null && !playing.isBlank());

        harness.generation.availability = GenerationAvailability.UNAVAILABLE;
        harness.holdCurrent(5_000L);

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(playing, harness.audio.currentTrackId);
        assertTrue(harness.audio.fades.isEmpty(), "pausing generation must not fade the saved track");
    }
}
