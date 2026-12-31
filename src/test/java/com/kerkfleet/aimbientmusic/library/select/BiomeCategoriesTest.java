package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.contract.v1.BiomeCategoryTable;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Selector biome categories load exact ids first, then shared fallbacks.
 */
class BiomeCategoriesTest {

    @BeforeEach
    void reloadTable() {
        BiomeCategoryTable.reset();
        com.kerkfleet.aimbientmusic.domain.models.CustomBiomeTagMapping.reset();
    }

    @AfterEach
    void restoreTable() {
        BiomeCategoryTable.reset();
        com.kerkfleet.aimbientmusic.domain.models.CustomBiomeTagMapping.reset();
    }

    @Test
    @DisplayName("reconciled vanilla biomes use the shared exact ids")
    void reconciledVanillaBiomesUseSharedExactIds() {
        assertEquals(BiomeCategory.FOREST, category("minecraft:taiga"));
        assertEquals(BiomeCategory.FROZEN, category("minecraft:grove"));
        assertEquals(BiomeCategory.FOREST, category("minecraft:cherry_grove"));
        assertEquals(BiomeCategory.WATER, category("minecraft:beach"));
        assertEquals(BiomeCategory.MOUNTAIN, category("minecraft:stony_shore"));
        assertEquals(BiomeCategory.FROZEN, category("minecraft:snowy_taiga"));
    }

    @Test
    @DisplayName("modded ids use shared token fallbacks before tags")
    void moddedIdsUseSharedTokenFallbacks() {
        assertEquals(
                BiomeCategory.FOREST,
                BiomeCategories.of(fingerprint("examplemod:pine_taiga", Set.of("minecraft:is_ocean"))));
        assertEquals(BiomeCategory.FOREST, category("examplemod:mystic_grove"));
        assertEquals(BiomeCategory.WATER, category("examplemod:pebble_beach"));
        assertEquals(
                BiomeCategory.WATER,
                BiomeCategories.of(fingerprint("examplemod:zzz", Set.of("minecraft:is_beach"))));
    }

    @Test
    @DisplayName("missing table still maps reconciled biomes from the built-in copy")
    void missingTableUsesBuiltinCopy() {
        BiomeCategoryTable.useMissingForTests();
        assertEquals(BiomeCategory.FOREST, category("minecraft:taiga"));
        assertEquals(BiomeCategory.WATER, category("minecraft:beach"));
        assertEquals(BiomeCategory.MOUNTAIN, category("minecraft:stony_shore"));
    }

    private static BiomeCategory category(String biomeId) {
        return BiomeCategories.of(fingerprint(biomeId, Set.of()));
    }

    private static ContextFingerprint fingerprint(String biomeId, Set<String> tags) {
        return new ContextFingerprint(
                "minecraft:overworld",
                biomeId,
                tags,
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }
}
