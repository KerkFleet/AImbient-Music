package com.kerkfleet.aimbientmusic.domain.models;

import java.util.Set;

/**
 * Immutable context used to request and tag library tracks.
 *
 * {@code structureId} is nullable. {@code biomeTags} is stored as an
 * unmodifiable copy so callers cannot mutate the fingerprint after creation.
 * Optional Phase 1c fields default when omitted: {@code bossEntityId} is
 * empty, {@code environment} is derived from {@code underground} and
 * {@code activity}, {@code biomeTemperature} and {@code biomePrecipitation}
 * stay unknown, and the boolean flags are {@code false}. Optional settlement,
 * raid, danger, and moon fields default to absent so older tracks stay valid.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record ContextFingerprint(
        String dimension,
        String biomeId,
        Set<String> biomeTags,
        boolean underground,
        String timeOfDay,
        String weather,
        String activity,
        boolean inCombat,
        boolean nearBoss,
        String structureId,
        String bossEntityId,
        String environment,
        Double biomeTemperature,
        String biomePrecipitation,
        boolean bossBarActive,
        boolean highAltitude,
        boolean sheltered,
        boolean deepUnderground,
        boolean nearSettlement,
        boolean raidActive,
        boolean inDanger,
        String dangerReason,
        Integer moonPhase) {

    /** Surface location used when no cave or underwater signal is present. */
    public static final String ENVIRONMENT_SURFACE = "SURFACE";

    /** Cave location used when {@code underground} is true. */
    public static final String ENVIRONMENT_CAVE = "CAVE";

    /** Underwater location used when {@code activity} is {@code swimming}. */
    public static final String ENVIRONMENT_UNDERWATER = "UNDERWATER";

    /** Inclusive lower bound for {@code moonPhase}. */
    public static final int MOON_PHASE_MIN = 0;

    /** Inclusive upper bound for {@code moonPhase}. */
    public static final int MOON_PHASE_MAX = 4;

    /**
     * Copies {@code biomeTags} into an unmodifiable set. A null set becomes empty.
     * {@code structureId} may stay null. Optional fields take spec defaults.
     */
    public ContextFingerprint {
        biomeTags = biomeTags == null ? Set.of() : Set.copyOf(biomeTags);
        bossEntityId = bossEntityId == null ? "" : bossEntityId;
        environment = normalizeEnvironment(environment, underground, activity);
        biomePrecipitation = normalizePrecipitation(biomePrecipitation);
        dangerReason = normalizeDangerReason(dangerReason);
        moonPhase = normalizeMoonPhase(moonPhase);
        if (!inDanger) {
            dangerReason = "";
        }
    }

    /**
     * Builds a fingerprint with Phase 1c fields at their defaults.
     *
     * @param dimension dimension id
     * @param biomeId biome id
     * @param biomeTags biome tags
     * @param underground legacy cave flag
     * @param timeOfDay time of day
     * @param weather weather
     * @param activity activity label
     * @param inCombat combat flag
     * @param nearBoss boss flag
     * @param structureId structure id, or null
     */
    public ContextFingerprint(
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean inCombat,
            boolean nearBoss,
            String structureId) {
        this(
                dimension,
                biomeId,
                biomeTags,
                underground,
                timeOfDay,
                weather,
                activity,
                inCombat,
                nearBoss,
                structureId,
                "",
                defaultEnvironment(underground, activity),
                null,
                "",
                false,
                false,
                false,
                false);
    }

    /**
     * Builds a fingerprint with settlement, raid, danger, and moon fields absent.
     *
     * @param dimension dimension id
     * @param biomeId biome id
     * @param biomeTags biome tags
     * @param underground legacy cave flag
     * @param timeOfDay time of day
     * @param weather weather
     * @param activity activity label
     * @param inCombat combat flag
     * @param nearBoss boss flag
     * @param structureId structure id, or null
     * @param bossEntityId boss entity id
     * @param environment environment label
     * @param biomeTemperature biome temperature, or null
     * @param biomePrecipitation precipitation label
     * @param bossBarActive boss-bar flag
     * @param highAltitude high-altitude flag
     * @param sheltered sheltered flag
     * @param deepUnderground deep-underground flag
     */
    public ContextFingerprint(
            String dimension,
            String biomeId,
            Set<String> biomeTags,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean inCombat,
            boolean nearBoss,
            String structureId,
            String bossEntityId,
            String environment,
            Double biomeTemperature,
            String biomePrecipitation,
            boolean bossBarActive,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground) {
        this(
                dimension,
                biomeId,
                biomeTags,
                underground,
                timeOfDay,
                weather,
                activity,
                inCombat,
                nearBoss,
                structureId,
                bossEntityId,
                environment,
                biomeTemperature,
                biomePrecipitation,
                bossBarActive,
                highAltitude,
                sheltered,
                deepUnderground,
                false,
                false,
                false,
                "",
                null);
    }

    /**
     * Derives {@code environment} when the optional field is absent.
     *
     * @param underground legacy cave flag
     * @param activity activity label
     * @return {@code CAVE}, {@code UNDERWATER}, or {@code SURFACE}
     */
    public static String defaultEnvironment(boolean underground, String activity) {
        if (underground) {
            return ENVIRONMENT_CAVE;
        }
        if ("swimming".equals(activity)) {
            return ENVIRONMENT_UNDERWATER;
        }
        return ENVIRONMENT_SURFACE;
    }

    /**
     * Keeps a known environment value, otherwise derives the default.
     *
     * @param environment raw environment, or null
     * @param underground legacy cave flag
     * @param activity activity label
     * @return normalized environment
     */
    public static String normalizeEnvironment(String environment, boolean underground, String activity) {
        if (ENVIRONMENT_SURFACE.equals(environment)
                || ENVIRONMENT_CAVE.equals(environment)
                || ENVIRONMENT_UNDERWATER.equals(environment)) {
            return environment;
        }
        return defaultEnvironment(underground, activity);
    }

    /**
     * Keeps a known precipitation value, otherwise unknown.
     *
     * @param precipitation raw precipitation, or null
     * @return {@code none}, {@code rain}, {@code snow}, or empty
     */
    public static String normalizePrecipitation(String precipitation) {
        if ("none".equals(precipitation) || "rain".equals(precipitation) || "snow".equals(precipitation)) {
            return precipitation;
        }
        return "";
    }

    /**
     * Keeps a known danger reason, otherwise empty.
     *
     * @param reason raw reason, or null
     * @return {@code low_health}, {@code drowning}, {@code on_fire},
     *         {@code freezing}, or empty
     */
    public static String normalizeDangerReason(String reason) {
        if ("low_health".equals(reason)
                || "drowning".equals(reason)
                || "on_fire".equals(reason)
                || "freezing".equals(reason)) {
            return reason;
        }
        return "";
    }

    /**
     * Keeps a moon phase in {@code 0}–{@code 4}, otherwise absent.
     *
     * @param phase raw phase, or null
     * @return phase in range, or null
     */
    public static Integer normalizeMoonPhase(Integer phase) {
        if (phase == null) {
            return null;
        }
        int value = phase.intValue();
        if (value < MOON_PHASE_MIN || value > MOON_PHASE_MAX) {
            return null;
        }
        return Integer.valueOf(value);
    }
}
