package com.kerkfleet.aimbientmusic.client.audio.openal;

import com.kerkfleet.aimbientmusic.configuration.FadeOutDuration;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.AudioPlaybackPort;

/**
 * Dist.CLIENT factory that builds {@link OpenAlStreamingPlayback} from YAML.
 *
 * Decode and OpenAL stay on the streaming thread started by the engine.
 * {@code music_system.audio.volume.master} is read here and applied with the
 * Minecraft Master and Music sliders.
 */
public final class ClientAudioPlaybackFactory {

    private ClientAudioPlaybackFactory() {
    }

    /**
     * Creates started OpenAL playback using Minecraft sliders and YAML volume,
     * fade, and duck settings.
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
     * Maps YAML master volume, crossfade, and duck keys onto streaming settings.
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
            Double volumeMaster = configManager.getConfig(MusicConfigDefaults.Audio.VOLUME_MASTER);
            float configuredMaster = volumeMaster == null
                    ? defaults.volumeMaster()
                    : volumeMaster.floatValue();
            Double fadeOutSeconds = configManager.getConfig(
                    MusicConfigDefaults.Audio.PLAYBACK_FADE_OUT_DURATION);
            return new StreamingSettings(
                    new CrossfadeCurve(CrossfadeCurve.parse(curveName)),
                    duck,
                    duckMillis,
                    defaults.buffersPerSlot(),
                    defaults.bufferMillis(),
                    defaults.sliderRefreshMillis(),
                    configuredMaster,
                    FadeOutDuration.toMillis(fadeOutSeconds));
        } catch (RuntimeException ex) {
            return defaults;
        }
    }
}
