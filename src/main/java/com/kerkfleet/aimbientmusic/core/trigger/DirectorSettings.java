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
 * @param combatMinPlayMillis          combat minimum play floor, default 25 s
 * @param combatLoopCap                full plays of one looping combat or boss track, default 3
 * @param combatReentryCooldownMillis  post-combat re-entry cooldown, default 60 s
 * @param combatMarathonMillis         continuous combat-music stretch, default 7 min
 * @param combatMarathonBreatherMillis combat-music cooldown after a marathon stretch, default 150 s
 * @param fadeInMillis                 fixed ambient start fade, or 0 for auto 2-6 s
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
        long combatGenerationWaitMillis,
        long combatMinPlayMillis,
        int combatLoopCap,
        long combatReentryCooldownMillis,
        long combatMarathonMillis,
        long combatMarathonBreatherMillis,
        long fadeInMillis) {

    static final double DEFAULT_SOFT_TRIGGER_ROLL = 0.70;
    static final double DEFAULT_VIGNETTE_CHANCE = 0.17;
    static final double DEFAULT_AMBIENT_NUDGE_CHANCE = 0.45;
    static final long DEFAULT_WARMUP_MILLIS = 12_000L;
    static final int DEFAULT_GENERATION_FREQUENCY = 100;
    static final long DEFAULT_FADE_OUT_MILLIS = 6_000L;
    static final long MIN_FADE_OUT_MILLIS = 1_000L;
    static final long MAX_FADE_OUT_MILLIS = 15_000L;
    static final long DEFAULT_COMBAT_GENERATION_WAIT_MILLIS = 8_000L;
    static final long DEFAULT_COMBAT_MIN_PLAY_MILLIS = 25_000L;
    static final long MIN_COMBAT_MIN_PLAY_MILLIS = 15_000L;
    static final long MAX_COMBAT_MIN_PLAY_MILLIS = 45_000L;
    static final int DEFAULT_COMBAT_LOOP_CAP = 3;
    static final int MIN_COMBAT_LOOP_CAP = 1;
    static final int MAX_COMBAT_LOOP_CAP = 10;
    static final long DEFAULT_COMBAT_REENTRY_COOLDOWN_MILLIS = 60_000L;
    static final long MIN_COMBAT_REENTRY_COOLDOWN_MILLIS = 45_000L;
    static final long MAX_COMBAT_REENTRY_COOLDOWN_MILLIS = 60_000L;
    static final long DEFAULT_COMBAT_MARATHON_MILLIS = 420_000L;
    static final long MIN_COMBAT_MARATHON_MILLIS = 360_000L;
    static final long MAX_COMBAT_MARATHON_MILLIS = 480_000L;
    static final long DEFAULT_COMBAT_MARATHON_BREATHER_MILLIS = 150_000L;
    static final long MIN_COMBAT_MARATHON_BREATHER_MILLIS = 120_000L;
    static final long MAX_COMBAT_MARATHON_BREATHER_MILLIS = 180_000L;
    public static final long AUTO_FADE_IN_MILLIS = 0L;
    static final long MIN_FADE_IN_MILLIS = 500L;
    static final long MAX_FADE_IN_MILLIS = 15_000L;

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
        combatMinPlayMillis = clamp(
                combatMinPlayMillis, MIN_COMBAT_MIN_PLAY_MILLIS, MAX_COMBAT_MIN_PLAY_MILLIS);
        combatLoopCap = clamp(combatLoopCap, MIN_COMBAT_LOOP_CAP, MAX_COMBAT_LOOP_CAP);
        combatReentryCooldownMillis = clamp(
                combatReentryCooldownMillis,
                MIN_COMBAT_REENTRY_COOLDOWN_MILLIS,
                MAX_COMBAT_REENTRY_COOLDOWN_MILLIS);
        combatMarathonMillis = clamp(
                combatMarathonMillis, MIN_COMBAT_MARATHON_MILLIS, MAX_COMBAT_MARATHON_MILLIS);
        combatMarathonBreatherMillis = clamp(
                combatMarathonBreatherMillis,
                MIN_COMBAT_MARATHON_BREATHER_MILLIS,
                MAX_COMBAT_MARATHON_BREATHER_MILLIS);
        if (fadeInMillis <= 0L) {
            fadeInMillis = AUTO_FADE_IN_MILLIS;
        } else {
            fadeInMillis = clamp(fadeInMillis, MIN_FADE_IN_MILLIS, MAX_FADE_IN_MILLIS);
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
                DEFAULT_COMBAT_GENERATION_WAIT_MILLIS,
                DEFAULT_COMBAT_MIN_PLAY_MILLIS,
                DEFAULT_COMBAT_LOOP_CAP,
                DEFAULT_COMBAT_REENTRY_COOLDOWN_MILLIS,
                DEFAULT_COMBAT_MARATHON_MILLIS,
                DEFAULT_COMBAT_MARATHON_BREATHER_MILLIS,
                AUTO_FADE_IN_MILLIS);
    }

    /**
     * Returns a copy with a different Music Frequency.
     *
     * @param frequency new frequency
     * @return updated settings
     */
    public DirectorSettings withMusicFrequency(MusicFrequency frequency) {
        return copy(
                frequency,
                trackLength,
                generationFrequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                combatLoopCap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different Track Length preference.
     *
     * @param preference new preference
     * @return updated settings
     */
    public DirectorSettings withTrackLength(TrackLengthPreference preference) {
        return copy(
                musicFrequency,
                preference,
                generationFrequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                combatLoopCap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different Generation Frequency.
     *
     * @param frequency 0-100
     * @return updated settings
     */
    public DirectorSettings withGenerationFrequency(int frequency) {
        return copy(
                musicFrequency,
                trackLength,
                frequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                combatLoopCap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different fade-out duration.
     *
     * @param millis fade-out milliseconds, clamped to 1-15 s
     * @return updated settings
     */
    public DirectorSettings withFadeOutMillis(long millis) {
        return copy(
                musicFrequency,
                trackLength,
                generationFrequency,
                millis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                combatLoopCap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different combat generation wait.
     *
     * @param millis wait milliseconds; negative values use the 8 s default
     * @return updated settings
     */
    public DirectorSettings withCombatGenerationWaitMillis(long millis) {
        return copy(
                musicFrequency,
                trackLength,
                generationFrequency,
                fadeOutMillis,
                millis,
                combatMinPlayMillis,
                combatLoopCap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different combat minimum play floor.
     *
     * @param millis floor milliseconds, clamped to 15-45 s
     * @return updated settings
     */
    public DirectorSettings withCombatMinPlayMillis(long millis) {
        return copy(
                musicFrequency,
                trackLength,
                generationFrequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                millis,
                combatLoopCap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different combat and boss loop cap.
     *
     * @param cap full plays, clamped to 1-10
     * @return updated settings
     */
    public DirectorSettings withCombatLoopCap(int cap) {
        return copy(
                musicFrequency,
                trackLength,
                generationFrequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                cap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different post-combat re-entry cooldown.
     *
     * @param millis cooldown milliseconds, clamped to 45-60 s
     * @return updated settings
     */
    public DirectorSettings withCombatReentryCooldownMillis(long millis) {
        return copy(
                musicFrequency,
                trackLength,
                generationFrequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                combatLoopCap,
                millis,
                combatMarathonMillis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different continuous-combat stretch.
     *
     * @param millis stretch milliseconds, clamped to 6-8 min
     * @return updated settings
     */
    public DirectorSettings withCombatMarathonMillis(long millis) {
        return copy(
                musicFrequency,
                trackLength,
                generationFrequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                combatLoopCap,
                combatReentryCooldownMillis,
                millis,
                combatMarathonBreatherMillis);
    }

    /**
     * Returns a copy with a different marathon combat-music breather.
     *
     * @param millis breather milliseconds, clamped to 2-3 min
     * @return updated settings
     */
    public DirectorSettings withCombatMarathonBreatherMillis(long millis) {
        return copy(
                musicFrequency,
                trackLength,
                generationFrequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                combatLoopCap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                millis);
    }

    /**
     * Returns a copy with a different ambient start fade.
     *
     * @param millis fixed fade milliseconds, or 0 for auto
     * @return updated settings
     */
    public DirectorSettings withFadeInMillis(long millis) {
        return copy(
                musicFrequency,
                trackLength,
                generationFrequency,
                fadeOutMillis,
                combatGenerationWaitMillis,
                combatMinPlayMillis,
                combatLoopCap,
                combatReentryCooldownMillis,
                combatMarathonMillis,
                combatMarathonBreatherMillis,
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

    /**
     * True when ambient starts keep the random 2.0-6.0 s fade.
     *
     * @return whether fade-in is auto
     */
    public boolean fadeInAuto() {
        return fadeInMillis <= 0L;
    }

    private DirectorSettings copy(
            MusicFrequency frequency,
            TrackLengthPreference length,
            int generation,
            long fadeOut,
            long combatWait,
            long minPlay,
            int loopCap,
            long reentry,
            long marathon,
            long marathonBreather) {
        return copy(
                frequency,
                length,
                generation,
                fadeOut,
                combatWait,
                minPlay,
                loopCap,
                reentry,
                marathon,
                marathonBreather,
                fadeInMillis);
    }

    private DirectorSettings copy(
            MusicFrequency frequency,
            TrackLengthPreference length,
            int generation,
            long fadeOut,
            long combatWait,
            long minPlay,
            int loopCap,
            long reentry,
            long marathon,
            long marathonBreather,
            long fadeIn) {
        return new DirectorSettings(
                frequency,
                length,
                generation,
                softTriggerRoll,
                vignetteChance,
                ambientNudgeChance,
                warmupMillis,
                fadeOut,
                combatWait,
                minPlay,
                loopCap,
                reentry,
                marathon,
                marathonBreather,
                fadeIn);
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
