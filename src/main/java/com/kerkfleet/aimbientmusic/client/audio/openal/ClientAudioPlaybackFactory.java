package com.kerkfleet.aimbientmusic.client.audio.openal;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;

/**
 * Dist.CLIENT factory that builds {@link OpenAlStreamingPlayback} from YAML.
 *
 * Decode and OpenAL stay on the streaming thread started by the engine.
 */
public final class ClientAudioPlaybackFactory {

    private ClientAudioPlaybackFactory() {
    }

    /**
     * Creates started OpenAL playback using Minecraft sliders and YAML fade/duck
     * settings.
     *
     * @param configManager YAML configuration, or null for spec defaults
     * @return live {@link AudioPlaybackPort}
     */
    public static AudioPlaybackPort create(IConfigurationManager configManager) {
        OpenAlStreamingPlayback playback = new OpenAlStreamingPlayback(
                new LwjglOpenAlBinding(),
                FormatSelectingDecoder.factory(),
                new MinecraftVolumeSource(),
                new SystemPlaybackClock(),
                settingsFrom(configManager),
                false);
        playback.startThread();
        return playback;
    }

    /**
     * Maps YAML crossfade and duck keys onto streaming settings.
     *
     * @param configManager YAML configuration, or null for spec defaults
     * @return streaming settings
     */
    static StreamingSettings settingsFrom(IConfigurationManager configManager) {
        StreamingSettings defaults = StreamingSettings.defaults();
        if (configManager == null) {
            return defaults;
        }
        try {
            String curveName = configManager.getConfig(
                    MusicConfigDefaults.Audio.PLAYBACK_CROSSFADE_CURVE);
            Double duckLevel = configManager.getConfig(
                    MusicConfigDefaults.Audio.PLAYBACK_DUCK_LEVEL);
            Integer duckDuration = configManager.getConfig(
                    MusicConfigDefaults.Audio.PLAYBACK_DUCK_DURATION_MS);
            float duck = duckLevel == null ? defaults.duckLevel() : duckLevel.floatValue();
            long duckMillis = duckDuration == null ? defaults.duckDurationMillis() : duckDuration.longValue();
            return new StreamingSettings(
                    new CrossfadeCurve(CrossfadeCurve.parse(curveName)),
                    duck,
                    duckMillis,
                    defaults.buffersPerSlot(),
                    defaults.bufferMillis(),
                    defaults.sliderRefreshMillis());
        } catch (RuntimeException ex) {
            return defaults;
        }
    }
}
