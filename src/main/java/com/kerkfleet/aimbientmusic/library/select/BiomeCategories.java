package com.kerkfleet.aimbientmusic.library.select;

import java.util.Set;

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
        BiomeCategory fromId = fromToken(fingerprint.biomeId());
        if (fromId != BiomeCategory.UNKNOWN) {
            return fromId;
        }
        BiomeCategory fromTags = fromTags(fingerprint.biomeTags());
        if (fromTags != BiomeCategory.UNKNOWN) {
            return fromTags;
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

    private static BiomeCategory fromTags(Set<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return BiomeCategory.UNKNOWN;
        }
        BiomeCategory found = BiomeCategory.UNKNOWN;
        for (String tag : tags) {
            BiomeCategory category = fromToken(tag);
            if (category == BiomeCategory.UNKNOWN) {
                continue;
            }
            if (found == BiomeCategory.UNKNOWN) {
                found = category;
                continue;
            }
            if (found != category) {
                return moreSpecific(found, category);
            }
        }
        return found;
    }

    private static BiomeCategory moreSpecific(BiomeCategory left, BiomeCategory right) {
        if (rank(left) <= rank(right)) {
            return left;
        }
        return right;
    }

    private static int rank(BiomeCategory category) {
        return switch (category) {
            case NETHER, END -> 0;
            case UNDERGROUND -> 1;
            case JUNGLE -> 2;
            case SWAMP -> 3;
            case SAVANNA -> 4;
            case DESERT -> 5;
            case FROZEN -> 6;
            case MOUNTAIN -> 7;
            case WATER -> 8;
            case FOREST -> 9;
            case PLAINS -> 10;
            case UNKNOWN -> 11;
        };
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

    private static BiomeCategory fromToken(String raw) {
        if (raw == null || raw.isBlank()) {
            return BiomeCategory.UNKNOWN;
        }
        BiomeCategory keyed = BiomeCategory.fromConfigKey(raw.trim());
        if (keyed != BiomeCategory.UNKNOWN) {
            return keyed;
        }
        String token = path(raw);
        keyed = BiomeCategory.fromConfigKey(token);
        if (keyed != BiomeCategory.UNKNOWN) {
            return keyed;
        }
        if (containsAny(token, "nether", "crimson", "warped", "soul_sand", "basalt")) {
            return BiomeCategory.NETHER;
        }
        if (token.equals("end") || containsAny(token, "the_end", "end_highlands", "end_midlands",
                "end_barrens", "small_end_islands")) {
            return BiomeCategory.END;
        }
        if (containsAny(token, "cave", "dripstone", "deep_dark", "underground")) {
            return BiomeCategory.UNDERGROUND;
        }
        if (containsAny(token, "jungle", "bamboo")) {
            return BiomeCategory.JUNGLE;
        }
        if (containsAny(token, "swamp", "mangrove")) {
            return BiomeCategory.SWAMP;
        }
        if (containsAny(token, "savanna")) {
            return BiomeCategory.SAVANNA;
        }
        if (containsAny(token, "desert", "badlands")) {
            return BiomeCategory.DESERT;
        }
        if (containsAny(token, "snow", "frozen", "ice", "taiga", "grove")) {
            return BiomeCategory.FROZEN;
        }
        if (containsAny(token, "mountain", "peak", "hill", "windswept", "slope", "stony")) {
            return BiomeCategory.MOUNTAIN;
        }
        if (containsAny(token, "ocean", "river", "beach", "aquatic")) {
            return BiomeCategory.WATER;
        }
        if (containsAny(token, "forest", "birch", "dark_oak", "wooded", "grove")) {
            return BiomeCategory.FOREST;
        }
        if (containsAny(token, "plains", "meadow", "sunflower")) {
            return BiomeCategory.PLAINS;
        }
        if (containsAny(token, "is_nether")) {
            return BiomeCategory.NETHER;
        }
        if (containsAny(token, "is_end")) {
            return BiomeCategory.END;
        }
        if (containsAny(token, "is_cave")) {
            return BiomeCategory.UNDERGROUND;
        }
        if (containsAny(token, "is_jungle")) {
            return BiomeCategory.JUNGLE;
        }
        if (containsAny(token, "is_swamp")) {
            return BiomeCategory.SWAMP;
        }
        if (containsAny(token, "is_savanna")) {
            return BiomeCategory.SAVANNA;
        }
        if (containsAny(token, "is_desert", "is_badlands")) {
            return BiomeCategory.DESERT;
        }
        if (containsAny(token, "is_taiga", "is_snowy", "is_frozen", "is_cold")) {
            return BiomeCategory.FROZEN;
        }
        if (containsAny(token, "is_mountain", "is_peak", "is_hill", "is_windswept")) {
            return BiomeCategory.MOUNTAIN;
        }
        if (containsAny(token, "is_ocean", "is_river", "is_beach", "is_water")) {
            return BiomeCategory.WATER;
        }
        if (containsAny(token, "is_forest")) {
            return BiomeCategory.FOREST;
        }
        if (containsAny(token, "is_plains", "is_meadow")) {
            return BiomeCategory.PLAINS;
        }
        return BiomeCategory.UNKNOWN;
    }

    private static boolean containsAny(String token, String... needles) {
        for (String needle : needles) {
            if (token.contains(needle)) {
                return true;
            }
        }
        return false;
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
