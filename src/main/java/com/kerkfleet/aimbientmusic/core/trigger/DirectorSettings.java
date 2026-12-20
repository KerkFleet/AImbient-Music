package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Objects;

import com.kerkfleet.aimbientmusic.domain.models.InterruptionStyle;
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
 * @param interruptionStyle    Gentle / Balanced / Responsive
 * @param generationFrequency  0-100; 0 never requests generation
 * @param softTriggerRoll      IDLE soft-trigger play chance, default 0.70
 * @param vignetteChance       ambient Medium/Long step-down chance, default 0.17
 * @param ambientNudgeChance   dawn/dusk/thunderstorm IDLE nudge, default 0.45
 * @param warmupMillis         unpaused world-join warm-up, default 12 s
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record DirectorSettings(
        MusicFrequency musicFrequency,
        TrackLengthPreference trackLength,
        InterruptionStyle interruptionStyle,
        int generationFrequency,
        double softTriggerRoll,
        double vignetteChance,
        double ambientNudgeChance,
        long warmupMillis) {

    static final double DEFAULT_SOFT_TRIGGER_ROLL = 0.70;
    static final double DEFAULT_VIGNETTE_CHANCE = 0.17;
    static final double DEFAULT_AMBIENT_NUDGE_CHANCE = 0.45;
    static final long DEFAULT_WARMUP_MILLIS = 12_000L;
    static final int DEFAULT_GENERATION_FREQUENCY = 100;

    /**
     * Rejects missing enums and clamps numeric ranges.
     */
    public DirectorSettings {
        Objects.requireNonNull(musicFrequency, "musicFrequency cannot be null");
        Objects.requireNonNull(trackLength, "trackLength cannot be null");
        Objects.requireNonNull(interruptionStyle, "interruptionStyle cannot be null");
        generationFrequency = clamp(generationFrequency, 0, 100);
        softTriggerRoll = clamp(softTriggerRoll, 0.0, 1.0);
        vignetteChance = clamp(vignetteChance, 0.0, 1.0);
        ambientNudgeChance = clamp(ambientNudgeChance, 0.0, 1.0);
        if (warmupMillis < 0L) {
            warmupMillis = 0L;
        }
    }

    /**
     * Spec defaults used when tests do not override settings.
     *
     * @return Balanced / Dynamic / Balanced settings
     */
    public static DirectorSettings defaults() {
        return new DirectorSettings(
                MusicFrequency.BALANCED,
                TrackLengthPreference.DYNAMIC,
                InterruptionStyle.BALANCED,
                DEFAULT_GENERATION_FREQUENCY,
                DEFAULT_SOFT_TRIGGER_ROLL,
                DEFAULT_VIGNETTE_CHANCE,
                DEFAULT_AMBIENT_NUDGE_CHANCE,
                DEFAULT_WARMUP_MILLIS);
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
                interruptionStyle,
                generationFrequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis);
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
                interruptionStyle,
                generationFrequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis);
    }

    /**
     * Returns a copy with a different Interruption Style.
     *
     * @param style new style
     * @return updated settings
     */
    public DirectorSettings withInterruptionStyle(InterruptionStyle style) {
        return new DirectorSettings(
                musicFrequency,
                trackLength,
                style,
                generationFrequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis);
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
                interruptionStyle,
                frequency,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis);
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

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
