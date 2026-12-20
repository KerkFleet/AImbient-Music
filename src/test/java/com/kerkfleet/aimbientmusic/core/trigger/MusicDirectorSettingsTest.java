package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.InterruptionStyle;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Settings apply at the next transition, except Interruption Style.
 */
class MusicDirectorSettingsTest {

    private static final long SEED = 23L;

    @Test
    @DisplayName("Interruption Style applies immediately while a track is playing")
    void interruptionStyleAppliesImmediately() {
        DirectorHarness harness = playingBalanced();
        harness.director.updateSettings(
                DirectorSettings.defaults().withInterruptionStyle(InterruptionStyle.RESPONSIVE));
        assertEquals(InterruptionStyle.RESPONSIVE, harness.director.settings().interruptionStyle());

        String first = harness.audio.currentTrackId;
        ContextSnapshot forest = Snapshots.builder().biomeId("minecraft:forest").build();
        harness.observe(forest);
        harness.holdUntilForest(forest);
        assertTrue(!first.equals(harness.audio.currentTrackId)
                || harness.director.waitingForEntryDelay());
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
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
