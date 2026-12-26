package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Objects;

import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthPreference;

/**
 * Injected player and pacing settings for {@link MusicDirector}.
 *
 * YAML loading stays in the configuration layer. Tests construct this record
 * directly so the director never reads files.
 *
 * @param musicFrequency       Sparse / Balanced / Frequent / Continuous
 * @param trackLength          Short / Dynamic / Long
 * @param generationFrequency  0-100; 0 never requests generation
 * @param softTriggerRoll      IDLE soft-trigger play chance, default 0.70
 * @param vignetteChance       retained ambient setting, default 0.17; length policy ignores it
 * @param ambientNudgeChance   dawn/dusk/thunderstorm IDLE nudge, default 0.45
 * @param warmupMillis                 unpaused world-join warm-up, default 12 s
 * @param fadeOutMillis                interrupt, combat-end, and stark-change fade-out, default 6 s
 * @param combatGenerationWaitMillis   combat generation wait before saved-track fallback, default 8 s
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record DirectorSettings(
        MusicFrequency musicFrequency,
        TrackLengthPreference trackLength,
        int generationFrequency,
        double softTriggerRoll,
        double vignetteChance,
        double ambientNudgeChance,
        long warmupMillis,
        long fadeOutMillis,
        long combatGenerationWaitMillis) {

    static final double DEFAULT_SOFT_TRIGGER_ROLL = 0.70;
    static final double DEFAULT_VIGNETTE_CHANCE = 0.17;
    static final double DEFAULT_AMBIENT_NUDGE_CHANCE = 0.45;
    static final long DEFAULT_WARMUP_MILLIS = 12_000L;
    static final int DEFAULT_GENERATION_FREQUENCY = 100;
    static final long DEFAULT_FADE_OUT_MILLIS = 6_000L;
    static final long MIN_FADE_OUT_MILLIS = 1_000L;
    static final long MAX_FADE_OUT_MILLIS = 15_000L;
    static final long DEFAULT_COMBAT_GENERATION_WAIT_MILLIS = 8_000L;

    /**
     * Rejects missing enums and clamps numeric ranges.
     */
    public DirectorSettings {
        Objects.requireNonNull(musicFrequency, "musicFrequency cannot be null");
        Objects.requireNonNull(trackLength, "trackLength cannot be null");
        generationFrequency = clamp(generationFrequency, 0, 100);
        softTriggerRoll = clamp(softTriggerRoll, 0.0, 1.0);
        vignetteChance = clamp(vignetteChance, 0.0, 1.0);
        ambientNudgeChance = clamp(ambientNudgeChance, 0.0, 1.0);
        if (warmupMillis < 0L) {
            warmupMillis = 0L;
        }
        fadeOutMillis = clamp(fadeOutMillis, MIN_FADE_OUT_MILLIS, MAX_FADE_OUT_MILLIS);
        if (combatGenerationWaitMillis < 0L) {
            combatGenerationWaitMillis = DEFAULT_COMBAT_GENERATION_WAIT_MILLIS;
        }
    }

    /**
     * Defaults used when tests do not override settings.
     *
     * @return Balanced frequency and Dynamic length
     */
    public static DirectorSettings defaults() {
        return new DirectorSettings(
                MusicFrequency.BALANCED,
                TrackLengthPreference.DYNAMIC,
                DEFAULT_GENERATION_FREQUENCY,
                DEFAULT_SOFT_TRIGGER_ROLL,
                DEFAULT_VIGNETTE_CHANCE,
                DEFAULT_AMBIENT_NUDGE_CHANCE,
                DEFAULT_WARMUP_MILLIS,
                DEFAULT_FADE_OUT_MILLIS,
                DEFAULT_COMBAT_GENERATION_WAIT_MILLIS);
    }

    /**
     * Returns a copy with a different Music Frequency.
     *
     * @param frequency new frequency
     * @return updated settings
     */
    public DirectorSettings withMusicFrequency(MusicFrequency frequency) {
        return new DirectorSettings(
                frequency,
                trackLength,
                generationFrequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis,
                fadeOutMillis,
                combatGenerationWaitMillis);
    }

    /**
     * Returns a copy with a different Track Length preference.
     *
     * @param preference new preference
     * @return updated settings
     */
    public DirectorSettings withTrackLength(TrackLengthPreference preference) {
        return new DirectorSettings(
                musicFrequency,
                preference,
                generationFrequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis,
                fadeOutMillis,
                combatGenerationWaitMillis);
    }

    /**
     * Returns a copy with a different Generation Frequency.
     *
     * @param frequency 0-100
     * @return updated settings
     */
    public DirectorSettings withGenerationFrequency(int frequency) {
        return new DirectorSettings(
                musicFrequency,
                trackLength,
                frequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis,
                fadeOutMillis,
                combatGenerationWaitMillis);
    }

    /**
     * Returns a copy with a different fade-out duration.
     *
     * @param millis fade-out milliseconds, clamped to 1-15 s
     * @return updated settings
     */
    public DirectorSettings withFadeOutMillis(long millis) {
        return new DirectorSettings(
                musicFrequency,
                trackLength,
                generationFrequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis,
                millis,
                combatGenerationWaitMillis);
    }

    /**
     * Returns a copy with a different combat generation wait.
     *
     * @param millis wait milliseconds; negative values use the 8 s default
     * @return updated settings
     */
    public DirectorSettings withCombatGenerationWaitMillis(long millis) {
        return new DirectorSettings(
                musicFrequency,
                trackLength,
                generationFrequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis,
                fadeOutMillis,
                millis);
    }

    /**
     * {@code 0%} is library-only and never requests generation.
     *
     * @return true when generation may be requested
     */
    public boolean requestsGeneration() {
        return generationFrequency > 0;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
