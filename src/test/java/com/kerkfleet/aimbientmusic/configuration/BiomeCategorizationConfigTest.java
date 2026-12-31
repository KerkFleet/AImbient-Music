package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Bundled biome tag lists are extra custom mappings and default to empty.
 */
@DisplayName("Biome Categorization Configuration Tests")
class BiomeCategorizationConfigTest {

    @Test
    @DisplayName("All ten biome tag lists default to empty custom mappings")
    void tagListsDefaultToEmpty() {
        assertTrue(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.DESERT_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.SAVANNA_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.WATER_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS.getDefaultValue().isEmpty());
        assertTrue(MusicConfigDefaults.BiomeCategorization.CAVE_TAGS.getDefaultValue().isEmpty());
    }

    @Test
    @DisplayName("ConfigPath definitions keep list types and descriptions")
    void configPathDefinitions() {
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.CAVE_TAGS.getType());
        assertFalse(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getDescription().trim().isEmpty());
        assertEquals(
                "music_system.algorithm.biome_categorization.forest_tags",
                MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getPath());
        assertEquals(
                "music_system.algorithm.biome_categorization.cave_tags",
                MusicConfigDefaults.BiomeCategorization.CAVE_TAGS.getPath());
    }
}
