package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Streaming, fade, and duck settings for {@link OpenAlStreamingPlayback}.
 *
 * @param curve                 fade curve
 * @param duckLevel             ducked gain multiplier, default 0.25
 * @param duckDurationMillis    duck ramp duration, default 500
 * @param buffersPerSlot        streaming buffers per slot
 * @param bufferMillis          target duration of one streaming buffer
 * @param sliderRefreshMillis   how often Master/Music sliders are re-read
 * @param volumeMaster          configured {@code music_system.audio.volume.master}, default 1
 * @param fadeOutDurationMillis configured fade-out length, default 6 s
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record StreamingSettings(
        CrossfadeCurve curve,
        float duckLevel,
        long duckDurationMillis,
        int buffersPerSlot,
        int bufferMillis,
        long sliderRefreshMillis,
        float volumeMaster,
        long fadeOutDurationMillis) {

    static final long DEFAULT_FADE_OUT_MILLIS = 6_000L;
    static final long MIN_FADE_OUT_MILLIS = 1_000L;
    static final long MAX_FADE_OUT_MILLIS = 15_000L;

    /**
     * Spec defaults: equal-power curve, 25% duck over 0.5 s, 4 x 0.25 s buffers.
     *
     * @return default settings
     */
    public static StreamingSettings defaults() {
        return new StreamingSettings(
                new CrossfadeCurve(CrossfadeCurve.Type.EQUAL_POWER),
                0.25f,
                500L,
                4,
                250,
                1000L,
                1.0f,
                DEFAULT_FADE_OUT_MILLIS);
    }

    /**
     * Compact constructor that fills in missing defaults.
     */
    public StreamingSettings {
        curve = curve == null ? new CrossfadeCurve(CrossfadeCurve.Type.EQUAL_POWER) : curve;
        duckLevel = clamp01(duckLevel);
        duckDurationMillis = Math.max(0L, duckDurationMillis);
        buffersPerSlot = Math.max(2, buffersPerSlot);
        bufferMillis = Math.max(20, bufferMillis);
        sliderRefreshMillis = Math.max(1L, sliderRefreshMillis);
        volumeMaster = clampVolume(volumeMaster);
        fadeOutDurationMillis = clampFadeOut(fadeOutDurationMillis);
    }

    private static float clampVolume(float value) {
        if (!Float.isFinite(value)) {
            return 1.0f;
        }
        return clamp01(value);
    }

    private static float clamp01(float value) {
        if (value < 0.0f) {
            return 0.0f;
        }
        if (value > 1.0f) {
            return 1.0f;
        }
        return value;
    }

    private static long clampFadeOut(long millis) {
        if (millis < MIN_FADE_OUT_MILLIS) {
            return MIN_FADE_OUT_MILLIS;
        }
        if (millis > MAX_FADE_OUT_MILLIS) {
            return MAX_FADE_OUT_MILLIS;
        }
        return millis;
    }
}
