package com.kerkfleet.aimbientmusic.contract.v1;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Canonical {@code v1} context fingerprint. Maps Java {@code biomeId},
 * {@code inCombat}, and {@code nearBoss} to {@code biome}, {@code in_combat},
 * and {@code boss}.
 *
 * {@code structureId} stays nullable so {@code structure_id: null} round-trips.
 * Optional Phase 1c fields use the same defaults as {@link ContextFingerprint}.
 * Settlement, raid, danger, and moon fields stay optional.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record ContextFingerprintV1(
        int schemaVersion,
        String dimension,
        String biome,
        List<String> biomeTags,
        boolean underground,
        String timeOfDay,
        String weather,
        String activity,
        boolean inCombat,
        boolean boss,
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

    /** Current contract version. */
    public static final int SCHEMA_VERSION = 1;

    /**
     * Copies {@code biomeTags} and replaces null strings with empty values.
     * Optional fields take spec defaults.
     */
    public ContextFingerprintV1 {
        dimension = dimension == null ? "" : dimension;
        biome = biome == null ? "" : biome;
        biomeTags = biomeTags == null ? List.of() : List.copyOf(biomeTags);
        timeOfDay = timeOfDay == null ? "" : timeOfDay;
        weather = weather == null ? "" : weather;
        activity = activity == null ? "" : activity;
        bossEntityId = bossEntityId == null ? "" : bossEntityId;
        environment = ContextFingerprint.normalizeEnvironment(environment, underground, activity);
        biomePrecipitation = ContextFingerprint.normalizePrecipitation(biomePrecipitation);
        dangerReason = ContextFingerprint.normalizeDangerReason(dangerReason);
        moonPhase = ContextFingerprint.normalizeMoonPhase(moonPhase);
        if (!inDanger) {
            dangerReason = "";
        }
    }

    /**
     * Builds a {@code v1} fingerprint with Phase 1c fields at their defaults.
     *
     * @param schemaVersion contract version
     * @param dimension dimension id
     * @param biome biome id
     * @param biomeTags biome tags
     * @param underground legacy cave flag
     * @param timeOfDay time of day
     * @param weather weather
     * @param activity activity label
     * @param inCombat combat flag
     * @param boss boss flag
     * @param structureId structure id, or null
     */
    public ContextFingerprintV1(
            int schemaVersion,
            String dimension,
            String biome,
            List<String> biomeTags,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean inCombat,
            boolean boss,
            String structureId) {
        this(
                schemaVersion,
                dimension,
                biome,
                biomeTags,
                underground,
                timeOfDay,
                weather,
                activity,
                inCombat,
                boss,
                structureId,
                "",
                ContextFingerprint.defaultEnvironment(underground, activity),
                null,
                "",
                false,
                false,
                false,
                false);
    }

    /**
     * Builds a {@code v1} fingerprint with settlement, raid, danger, and moon
     * fields absent.
     *
     * @param schemaVersion contract version
     * @param dimension dimension id
     * @param biome biome id
     * @param biomeTags biome tags
     * @param underground legacy cave flag
     * @param timeOfDay time of day
     * @param weather weather
     * @param activity activity label
     * @param inCombat combat flag
     * @param boss boss flag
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
    public ContextFingerprintV1(
            int schemaVersion,
            String dimension,
            String biome,
            List<String> biomeTags,
            boolean underground,
            String timeOfDay,
            String weather,
            String activity,
            boolean inCombat,
            boolean boss,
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
                schemaVersion,
                dimension,
                biome,
                biomeTags,
                underground,
                timeOfDay,
                weather,
                activity,
                inCombat,
                boss,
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
     * Builds a {@code v1} fingerprint from the domain record.
     *
     * @param fingerprint domain fingerprint
     * @return contract fingerprint with {@code schema_version} 1
     */
    public static ContextFingerprintV1 fromDomain(ContextFingerprint fingerprint) {
        List<String> tags = new ArrayList<>(fingerprint.biomeTags());
        tags.sort(String::compareTo);
        return new ContextFingerprintV1(
                SCHEMA_VERSION,
                emptyIfNull(fingerprint.dimension()),
                emptyIfNull(fingerprint.biomeId()),
                tags,
                fingerprint.underground(),
                emptyIfNull(fingerprint.timeOfDay()),
                emptyIfNull(fingerprint.weather()),
                emptyIfNull(fingerprint.activity()),
                fingerprint.inCombat(),
                fingerprint.nearBoss(),
                fingerprint.structureId(),
                emptyIfNull(fingerprint.bossEntityId()),
                fingerprint.environment(),
                fingerprint.biomeTemperature(),
                emptyIfNull(fingerprint.biomePrecipitation()),
                fingerprint.bossBarActive(),
                fingerprint.highAltitude(),
                fingerprint.sheltered(),
                fingerprint.deepUnderground(),
                fingerprint.nearSettlement(),
                fingerprint.raidActive(),
                fingerprint.inDanger(),
                emptyIfNull(fingerprint.dangerReason()),
                fingerprint.moonPhase());
    }

    /**
     * Maps this contract fingerprint back to the domain record.
     *
     * @return domain fingerprint
     */
    public ContextFingerprint toDomain() {
        Set<String> tags = new LinkedHashSet<>(biomeTags);
        return new ContextFingerprint(
                dimension,
                biome,
                tags,
                underground,
                timeOfDay,
                weather,
                activity,
                inCombat,
                boss,
                structureId,
                bossEntityId,
                environment,
                biomeTemperature,
                biomePrecipitation,
                bossBarActive,
                highAltitude,
                sheltered,
                deepUnderground,
                nearSettlement,
                raidActive,
                inDanger,
                dangerReason,
                moonPhase);
    }

    private static String emptyIfNull(String value) {
        return value == null ? "" : value;
    }
}
