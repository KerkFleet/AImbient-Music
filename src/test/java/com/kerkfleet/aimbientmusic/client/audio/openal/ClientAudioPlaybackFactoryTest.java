package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

/**
 * YAML volume, fade, and duck keys reach OpenAL streaming settings.
 */
class ClientAudioPlaybackFactoryTest {

    @Test
    @DisplayName("YAML crossfade curve and duck settings map onto StreamingSettings")
    void yamlSettingsReachStreamingSettings() {
        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_CROSSFADE_CURVE)).thenReturn("linear");
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DUCK_LEVEL)).thenReturn(0.4);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_DUCK_DURATION_MS)).thenReturn(750);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_FADE_OUT_DURATION)).thenReturn(8.0d);

        StreamingSettings settings = ClientAudioPlaybackFactory.settingsFrom(config);

        assertEquals(0.4f, settings.duckLevel());
        assertEquals(750L, settings.duckDurationMillis());
        assertEquals(0.5f, settings.curve().fadeIn(0.5f), 0.0001f);
        assertEquals(1.0f, settings.volumeMaster(), 0.0001f);
        assertEquals(8_000L, settings.fadeOutDurationMillis());
    }

    @Test
    @DisplayName("Missing fade-out duration uses the 6 s default")
    void missingFadeOutDurationUsesDefault() {
        assertEquals(6_000L, ClientAudioPlaybackFactory.settingsFrom(null).fadeOutDurationMillis());

        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.PLAYBACK_FADE_OUT_DURATION)).thenReturn(null);

        StreamingSettings settings = ClientAudioPlaybackFactory.settingsFrom(config);

        assertEquals(6_000L, settings.fadeOutDurationMillis());
    }

    @Test
    @DisplayName("YAML master volume maps onto streaming settings")
    void yamlMasterVolumeMapsOntoStreamingSettings() {
        assertEquals(1.0f, ClientAudioPlaybackFactory.settingsFrom(null).volumeMaster(), 0.0001f);

        IConfigurationManager config = mock(IConfigurationManager.class);
        when(config.getConfig(MusicConfigDefaults.Audio.VOLUME_MASTER)).thenReturn(0.5d);

        StreamingSettings settings = ClientAudioPlaybackFactory.settingsFrom(config);

        assertEquals(0.5f, settings.volumeMaster(), 0.0001f);
    }
}
