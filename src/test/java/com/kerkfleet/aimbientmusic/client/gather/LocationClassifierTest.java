package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Hard 3-way location rules and atmosphere flag boundaries.
 */
class LocationClassifierTest {

    private static final int SEA = 63;
    private static final int MIN_BUILD = -64;

    @Test
    @DisplayName("UNDERWATER, CAVE, and SURFACE rules; underground equals CAVE")
    void locationTableMatchesEnvironmentRules() {
        for (Case row : locationTable()) {
            LocationClassifier.Location location = classify(row);
            assertEquals(row.environment, location.environment(), row.name);
            assertEquals(
                    ContextFingerprint.ENVIRONMENT_CAVE.equals(location.environment()),
                    location.underground(),
                    row.name);
        }
    }

    @Test
    @DisplayName("Eyes in water wins over cave and ceiling")
    void underwaterWinsOverCave() {
        LocationClassifier.Location location = LocationClassifier.classify(
                true, false, 20, SEA, MIN_BUILD, 0, 0, "minecraft:lush_caves", Set.of(), true);
        assertEquals(ContextFingerprint.ENVIRONMENT_UNDERWATER, location.environment());
        assertFalse(location.underground());
    }

    @Test
    @DisplayName("Nether ceiling maps as CAVE")
    void ceilingDimensionMapsAsCave() {
        LocationClassifier.Location location = LocationClassifier.classify(
                false, false, 64, 32, 0, 12, 0, "minecraft:nether_wastes", Set.of(), true);
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, location.environment());
        assertTrue(location.underground());
        assertFalse(location.sheltered());
    }

    @Test
    @DisplayName("Flag boundaries match the spec and sheltered is never true in a cave")
    void flagBoundariesMatchSpec() {
        LocationClassifier.Location highAtBoundary = LocationClassifier.classify(
                false, true, SEA + 64, SEA, MIN_BUILD, 15, 15, "minecraft:plains", Set.of(), false);
        assertTrue(highAtBoundary.highAltitude());
        LocationClassifier.Location belowHigh = LocationClassifier.classify(
                false, true, SEA + 63, SEA, MIN_BUILD, 15, 15, "minecraft:plains", Set.of(), false);
        assertFalse(belowHigh.highAltitude());
        LocationClassifier.Location noSkyHigh = LocationClassifier.classify(
                false, false, SEA + 64, SEA, MIN_BUILD, 15, 0, "minecraft:plains", Set.of(), false);
        assertFalse(noSkyHigh.highAltitude());

        LocationClassifier.Location shelteredAtLight = LocationClassifier.classify(
                false, false, 70, SEA, MIN_BUILD, 8, 0, "minecraft:plains", Set.of(), false);
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, shelteredAtLight.environment());
        assertTrue(shelteredAtLight.sheltered());
        LocationClassifier.Location dimIndoors = LocationClassifier.classify(
                false, false, 70, SEA, MIN_BUILD, 7, 0, "minecraft:plains", Set.of(), false);
        assertFalse(dimIndoors.sheltered());

        LocationClassifier.Location caveNeverSheltered = LocationClassifier.classify(
                false, false, 20, SEA, MIN_BUILD, 12, 0, "minecraft:plains", Set.of(), false);
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, caveNeverSheltered.environment());
        assertFalse(caveNeverSheltered.sheltered());

        LocationClassifier.Location deepAtZero = caveAt(0, MIN_BUILD);
        assertTrue(deepAtZero.deepUnderground());
        LocationClassifier.Location deepAtMinPlus = caveAt(MIN_BUILD + 64, MIN_BUILD);
        assertTrue(deepAtMinPlus.deepUnderground());
        LocationClassifier.Location shallowCave = caveAt(1, MIN_BUILD);
        assertFalse(shallowCave.deepUnderground());
        LocationClassifier.Location deepAtRaisedMin = caveAt(64, 0);
        assertTrue(deepAtRaisedMin.deepUnderground());
        LocationClassifier.Location aboveRaisedMin = caveAt(65, 0);
        assertFalse(aboveRaisedMin.deepUnderground());
        LocationClassifier.Location deepModded = caveAt(-200, -512);
        assertTrue(deepModded.deepUnderground());
        LocationClassifier.Location atModdedMin = caveAt(-512, -512);
        assertTrue(atModdedMin.deepUnderground());
    }

    @Test
    @DisplayName("Tall and deep Y values classify without a world-height cap")
    void extremeYValuesReturnValidEnvironment() {
        int[] heights = {400, 1000, -200, -512};
        for (int y : heights) {
            LocationClassifier.Location location = LocationClassifier.classify(
                    false, true, y, 63, -512, 15, 15, "minecraft:plains", Set.of(), false);
            assertTrue(
                    ContextFingerprint.ENVIRONMENT_SURFACE.equals(location.environment())
                            || ContextFingerprint.ENVIRONMENT_CAVE.equals(location.environment())
                            || ContextFingerprint.ENVIRONMENT_UNDERWATER.equals(location.environment()),
                    "Y=" + y);
        }
    }

    private static LocationClassifier.Location caveAt(int y, int minBuildHeight) {
        return LocationClassifier.classify(
                false, false, y, SEA, minBuildHeight, 0, 0, "minecraft:plains", Set.of(), false);
    }

    private static LocationClassifier.Location classify(Case row) {
        return LocationClassifier.classify(
                row.eyesInWater,
                row.canSeeSky,
                row.y,
                SEA,
                MIN_BUILD,
                row.blockLight,
                row.skyLight,
                row.biomeId,
                row.biomeTags,
                row.hasCeiling);
    }

    private static Case[] locationTable() {
        return new Case[] {
            new Case("eyes in water", true, true, 64, 15, 15, "minecraft:ocean", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_UNDERWATER),
            new Case("no sky below sea", false, false, 40, 8, 0, "minecraft:plains", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_CAVE),
            new Case("cave biome", false, true, 80, 15, 15, "minecraft:lush_caves", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_CAVE),
            new Case("dripstone caves", false, true, 80, 15, 15, "minecraft:dripstone_caves", Set.of(),
                    false, ContextFingerprint.ENVIRONMENT_CAVE),
            new Case("deep dark", false, true, 80, 15, 15, "minecraft:deep_dark", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_CAVE),
            new Case("cave tag", false, true, 80, 15, 15, "modded:crystal", Set.of("forge:is_cave"),
                    false, ContextFingerprint.ENVIRONMENT_CAVE),
            new Case("dark enclosed", false, false, 70, 1, 2, "minecraft:plains", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_CAVE),
            new Case("open surface", false, true, 70, 15, 15, "minecraft:plains", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_SURFACE),
            new Case("night surface", false, true, 70, 4, 0, "minecraft:plains", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_SURFACE),
            new Case("under tree", false, false, 70, 5, 0, "minecraft:plains", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_SURFACE),
            new Case("mountain overhang", false, false, 120, 8, 0, "minecraft:plains", Set.of(), false,
                    ContextFingerprint.ENVIRONMENT_SURFACE),
            new Case("nether ceiling", false, false, 64, 12, 0, "minecraft:nether_wastes", Set.of(),
                    true, ContextFingerprint.ENVIRONMENT_CAVE)
        };
    }

    private record Case(
            String name,
            boolean eyesInWater,
            boolean canSeeSky,
            int y,
            int blockLight,
            int skyLight,
            String biomeId,
            Set<String> biomeTags,
            boolean hasCeiling,
            String environment) {
    }
}
