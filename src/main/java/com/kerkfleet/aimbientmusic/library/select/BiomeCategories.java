package com.kerkfleet.aimbientmusic.library.select;

import com.kerkfleet.aimbientmusic.contract.v1.BiomeCategoryTable;
import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Pure-Java biome-category lookup for rung 3 matching.
 *
 * {@link BiomeCategory#UNKNOWN} is returned when no category can be derived.
 * Unknown never matches another unknown.
 */
final class BiomeCategories {

    private BiomeCategories() {
    }

    /**
     * Coarse category for a fingerprint, or {@link BiomeCategory#UNKNOWN}.
     *
     * @param fingerprint request or candidate tags
     * @return derived category
     */
    static BiomeCategory of(ContextFingerprint fingerprint) {
        if (fingerprint == null) {
            return BiomeCategory.UNKNOWN;
        }
        BiomeCategory fromTable = BiomeCategoryTable.categoryOf(
                fingerprint.biomeId(), fingerprint.biomeTags());
        if (fromTable != BiomeCategory.UNKNOWN) {
            return fromTable;
        }
        BiomeCategory fromDimension = fromDimension(fingerprint.dimension());
        if (fromDimension != BiomeCategory.UNKNOWN) {
            return fromDimension;
        }
        if (fingerprint.underground()
                || ContextFingerprint.ENVIRONMENT_CAVE.equals(fingerprint.environment())) {
            return BiomeCategory.UNDERGROUND;
        }
        return BiomeCategory.UNKNOWN;
    }

    private static BiomeCategory fromDimension(String dimension) {
        String token = path(dimension);
        if (token.contains("nether")) {
            return BiomeCategory.NETHER;
        }
        if (token.equals("end") || token.equals("the_end") || token.endsWith(":end")) {
            return BiomeCategory.END;
        }
        return BiomeCategory.UNKNOWN;
    }

    private static String path(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        int colon = trimmed.indexOf(':');
        String path = colon >= 0 ? trimmed.substring(colon + 1) : trimmed;
        if (path.startsWith("#")) {
            path = path.substring(1);
        }
        return AsciiText.lower(path);
    }
}
