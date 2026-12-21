package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

/**
 * Spec 2 DW-6: gain is Master × Music × fade × duck; sliders, pause, and duck apply.
 */
class PlaybackGainTest {

    @Test
    @DisplayName("Shared gain multiplies Master and Music and duck reaches the configured level")
    void gainFollowsSlidersAndDuck() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.volume.set(0.5f, 0.4f);
            harness.play("gain", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            harness.advance(1000L);
            assertEquals(0.2f, harness.playback.sharedGain(), 0.0001f);
            assertEquals(0.2f, harness.al.maxGain(), 0.0001f);

            harness.volume.set(1.0f, 1.0f);
            harness.advance(999L);
            assertEquals(0.2f, harness.playback.sharedGain(), 0.0001f);
            harness.advance(1L);
            assertEquals(1.0f, harness.playback.sharedGain(), 0.0001f);

            harness.playback.setDucked(true);
            harness.playback.pump();
            harness.advance(500L);
            assertEquals(0.25f, harness.playback.sharedGain(), 0.0001f);
            assertEquals(0.25f, harness.al.maxGain(), 0.0001f);
        }
    }

    @Test
    @DisplayName("music_system.audio.volume.master changes effective playback gain")
    void configuredMasterVolumeChangesEffectiveGain() {
        IConfigurationManager halfConfig = mock(IConfigurationManager.class);
        when(halfConfig.getConfig(MusicConfigDefaults.Audio.VOLUME_MASTER)).thenReturn(0.5d);
        IConfigurationManager fullConfig = mock(IConfigurationManager.class);
        when(fullConfig.getConfig(MusicConfigDefaults.Audio.VOLUME_MASTER)).thenReturn(1.0d);
        StreamingSettings halfSettings = ClientAudioPlaybackFactory.settingsFrom(halfConfig);
        StreamingSettings fullSettings = ClientAudioPlaybackFactory.settingsFrom(fullConfig);

        try (PlaybackHarness half = new PlaybackHarness(halfSettings);
                PlaybackHarness full = new PlaybackHarness(fullSettings)) {
            half.play("half", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            full.play("full", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));

            assertEquals(0.5f, half.playback.sharedGain(), 0.0001f);
            assertEquals(1.0f, full.playback.sharedGain(), 0.0001f);
            assertEquals(0.5f, half.al.maxGain(), 0.0001f);
            assertEquals(1.0f, full.al.maxGain(), 0.0001f);
            assertTrue(half.playback.sharedGain() < full.playback.sharedGain());
        }
    }

    @Test
    @DisplayName("setPaused pauses OpenAL sources")
    void pausePausesSources() {
        try (PlaybackHarness harness = new PlaybackHarness()) {
            harness.play("pause", "tiny-loop-44100.ogg", PlaybackHarness.start(0L, 0L, true));
            assertTrue(harness.al.anySourcePlaying());
            harness.playback.setPaused(true);
            harness.playback.pump();
            assertTrue(harness.playback.snapshot().paused());
            assertTrue(harness.al.anySourcePaused());
        }
    }
}
