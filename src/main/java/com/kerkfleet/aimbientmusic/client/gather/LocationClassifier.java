package com.kerkfleet.aimbientmusic.client.gather;

import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Hard location and atmosphere flags from client-safe signals.
 *
 * Environment is a 3-way choice. First true rule wins: eyes in water,
 * then cave, otherwise surface. A dimension with a ceiling, including
 * the Nether, maps as {@code CAVE} so existing ceiling handling does
 * not regress. Flags never split music lanes.
 */
public final class LocationClassifier {

    static final int HIGH_ALTITUDE_ABOVE_SEA = 64;
    static final int SHELTERED_BLOCK_LIGHT = 8;
    static final int DARK_ENCLOSED_LIGHT_SUM = 3;
    static final int DEEP_UNDERGROUND_ABOVE_MIN = 64;

    private LocationClassifier() {
    }

    /**
     * Classified location used by the client context source.
     *
     * @param environment     {@code SURFACE}, {@code CAVE}, or {@code UNDERWATER}
     * @param underground     true exactly when environment is {@code CAVE}
     * @param highAltitude    sky visible and Y at least sea level + 64
     * @param sheltered       indoors, not a cave, block light at least 8
     * @param deepUnderground cave at Y &lt; 0 or Y at most minBuildHeight + 64
     */
    public record Location(
            String environment,
            boolean underground,
            boolean highAltitude,
            boolean sheltered,
            boolean deepUnderground) {
    }

    /**
     * Evaluates environment and flags. Uses sea level and min build height
     * from the level; there is no hardcoded world-height range.
     *
     * @param eyesInWater     true when the player's eyes are in water
     * @param canSeeSky       sky visibility
     * @param y               player Y
     * @param seaLevel        level sea level
     * @param minBuildHeight  level min build height
     * @param blockLight      block light 0-15
     * @param skyLight        sky light 0-15
     * @param biomeId         biome id
     * @param biomeTags       biome tags
     * @param hasCeiling      dimension ceiling, including the Nether
     * @return classified location
     */
    public static Location classify(
            boolean eyesInWater,
            boolean canSeeSky,
            int y,
            int seaLevel,
            int minBuildHeight,
            int blockLight,
            int skyLight,
            String biomeId,
            Set<String> biomeTags,
            boolean hasCeiling) {
        String environment = environment(
                eyesInWater,
                canSeeSky,
                y,
                seaLevel,
                blockLight,
                skyLight,
                biomeId,
                biomeTags,
                hasCeiling);
        boolean underground = ContextFingerprint.ENVIRONMENT_CAVE.equals(environment);
        boolean highAltitude = canSeeSky && y >= seaLevel + HIGH_ALTITUDE_ABOVE_SEA;
        boolean sheltered = !canSeeSky
                && !ContextFingerprint.ENVIRONMENT_CAVE.equals(environment)
                && blockLight >= SHELTERED_BLOCK_LIGHT;
        boolean deepUnderground = underground
                && (y < 0 || y <= (long) minBuildHeight + DEEP_UNDERGROUND_ABOVE_MIN);
        return new Location(environment, underground, highAltitude, sheltered, deepUnderground);
    }

    static String environment(
            boolean eyesInWater,
            boolean canSeeSky,
            int y,
            int seaLevel,
            int blockLight,
            int skyLight,
            String biomeId,
            Set<String> biomeTags,
            boolean hasCeiling) {
        if (eyesInWater) {
            return ContextFingerprint.ENVIRONMENT_UNDERWATER;
        }
        if (isCave(canSeeSky, y, seaLevel, blockLight, skyLight, biomeId, biomeTags, hasCeiling)) {
            return ContextFingerprint.ENVIRONMENT_CAVE;
        }
        return ContextFingerprint.ENVIRONMENT_SURFACE;
    }

    static boolean isCave(
            boolean canSeeSky,
            int y,
            int seaLevel,
            int blockLight,
            int skyLight,
            String biomeId,
            Set<String> biomeTags,
            boolean hasCeiling) {
        if (hasCeiling) {
            return true;
        }
        if (!canSeeSky && y < seaLevel) {
            return true;
        }
        if (isCaveBiome(biomeId, biomeTags)) {
            return true;
        }
        return !canSeeSky && blockLight + skyLight <= DARK_ENCLOSED_LIGHT_SUM;
    }

    static boolean isCaveBiome(String biomeId, Set<String> biomeTags) {
        if (matchesCaveToken(biomeId)) {
            return true;
        }
        if (biomeTags == null) {
            return false;
        }
        for (String tag : biomeTags) {
            if (matchesCaveToken(tag)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesCaveToken(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String folded = AsciiText.lower(value);
        return folded.contains("cave")
                || folded.contains("dripstone")
                || folded.contains("lush_caves")
                || folded.contains("deep_dark");
    }
}
