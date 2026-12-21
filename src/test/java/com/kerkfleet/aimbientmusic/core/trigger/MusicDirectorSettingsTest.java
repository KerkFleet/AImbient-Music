package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Queued settings apply at the next transition.
 */
class MusicDirectorSettingsTest {

    private static final long SEED = 23L;

    @Test
    @DisplayName("Queued settings stay unchanged until the next transition")
    void queuedSettingsApplyAtNextTransition() {
        DirectorHarness harness = playingBalanced();
        DirectorSettings before = harness.director.settings();
        harness.director.updateSettings(DirectorSettings.defaults()
                .withMusicFrequency(MusicFrequency.CONTINUOUS)
                .withTrackLength(TrackLengthPreference.LONG)
                .withGenerationFrequency(25));
        assertEquals(before, harness.director.settings());

        harness.finishCurrentTrack();
        assertEquals(MusicFrequency.CONTINUOUS, harness.director.settings().musicFrequency());
        assertEquals(TrackLengthPreference.LONG, harness.director.settings().trackLength());
        assertEquals(25, harness.director.settings().generationFrequency());
    }

    @Test
    @DisplayName("Music Frequency applies at the next transition")
    void musicFrequencyAppliesAtNextTransition() {
        DirectorHarness harness = playingBalanced();
        harness.director.updateSettings(
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
        assertEquals(MusicFrequency.BALANCED, harness.director.settings().musicFrequency());

        harness.finishCurrentTrack();
        assertEquals(MusicFrequency.CONTINUOUS, harness.director.settings().musicFrequency());
        assertTrue(harness.director.cooldownDurationMillis() <= 3_000L);
    }

    private static DirectorHarness playingBalanced() {
        DirectorHarness harness = new DirectorHarness(SEED);
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        return harness;
    }
}
