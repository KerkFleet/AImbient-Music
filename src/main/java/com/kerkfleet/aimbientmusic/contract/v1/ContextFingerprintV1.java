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
        String structureId) {

    /** Current contract version. */
    public static final int SCHEMA_VERSION = 1;

    /**
     * Copies {@code biomeTags} and replaces null strings with empty values.
     */
    public ContextFingerprintV1 {
        dimension = dimension == null ? "" : dimension;
        biome = biome == null ? "" : biome;
        biomeTags = biomeTags == null ? List.of() : List.copyOf(biomeTags);
        timeOfDay = timeOfDay == null ? "" : timeOfDay;
        weather = weather == null ? "" : weather;
        activity = activity == null ? "" : activity;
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
                fingerprint.structureId());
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
                structureId);
    }

    private static String emptyIfNull(String value) {
        return value == null ? "" : value;
    }
}
