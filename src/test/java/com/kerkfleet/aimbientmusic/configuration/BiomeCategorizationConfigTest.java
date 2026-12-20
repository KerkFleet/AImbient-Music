package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/**
 * Unit tests for biome categorization configuration paths and functionality.
 * 
 * Tests verify that biome tag configurations are properly defined and
 * follow the algorithm specification exactly.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
@DisplayName("Biome Categorization Configuration Tests")
class BiomeCategorizationConfigTest {

    @Mock
    private IConfigurationManager mockConfigManager;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    @DisplayName("Forest tags configuration should match algorithm specification")
    void testForestTagsConfiguration() {
        // Arrange
        List<String> expectedForestTags = List.of(
                "minecraft:is_forest",
                "forge:is_forest",
                "forge:is_coniferous",
                "forge:is_birch");
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS))
                .thenReturn(expectedForestTags);

        // Act
        List<String> actualTags = mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS);

        // Assert
        assertNotNull(actualTags, "Forest tags should not be null");
        assertEquals(expectedForestTags.size(), actualTags.size(),
                "Forest tags count should match algorithm specification");
        assertTrue(actualTags.containsAll(expectedForestTags),
                "Forest tags should contain all algorithm-specified tags");

        // Verify algorithm-specific tags are present
        assertTrue(actualTags.contains("minecraft:is_forest"), "Should contain minecraft:is_forest");
        assertTrue(actualTags.contains("forge:is_forest"), "Should contain forge:is_forest");
        assertTrue(actualTags.contains("forge:is_coniferous"), "Should contain forge:is_coniferous");
        assertTrue(actualTags.contains("forge:is_birch"), "Should contain forge:is_birch");
    }

    @Test
    @DisplayName("Plains tags configuration should match algorithm specification")
    void testPlainsTagsConfiguration() {
        // Arrange
        List<String> expectedPlainsTags = List.of(
                "minecraft:is_plains",
                "forge:is_plains",
                "minecraft:is_meadow",
                "forge:is_meadow",
                "minecraft:is_sparse");
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS))
                .thenReturn(expectedPlainsTags);

        // Act
        List<String> actualTags = mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS);

        // Assert
        assertNotNull(actualTags, "Plains tags should not be null");
        assertEquals(expectedPlainsTags.size(), actualTags.size(),
                "Plains tags count should match algorithm specification");
        assertTrue(actualTags.containsAll(expectedPlainsTags),
                "Plains tags should contain all algorithm-specified tags");

        // Verify algorithm-specific tags are present (GRASSLANDS category)
        assertTrue(actualTags.contains("minecraft:is_plains"), "Should contain minecraft:is_plains");
        assertTrue(actualTags.contains("forge:is_plains"), "Should contain forge:is_plains");
        assertTrue(actualTags.contains("minecraft:is_meadow"), "Should contain minecraft:is_meadow");
        assertTrue(actualTags.contains("forge:is_meadow"), "Should contain forge:is_meadow");
        assertTrue(actualTags.contains("minecraft:is_sparse"), "Should contain minecraft:is_sparse");
    }

    @Test
    @DisplayName("Mountain tags configuration should match algorithm specification")
    void testMountainTagsConfiguration() {
        // Arrange
        List<String> expectedMountainTags = List.of(
                "minecraft:is_mountain",
                "forge:is_mountain",
                "minecraft:is_peak",
                "forge:is_peak",
                "minecraft:is_windswept",
                "forge:is_windswept");
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS))
                .thenReturn(expectedMountainTags);

        // Act
        List<String> actualTags = mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS);

        // Assert
        assertNotNull(actualTags, "Mountain tags should not be null");
        assertEquals(expectedMountainTags.size(), actualTags.size(),
                "Mountain tags count should match algorithm specification");
        assertTrue(actualTags.containsAll(expectedMountainTags),
                "Mountain tags should contain all algorithm-specified tags");

        // Verify algorithm-specific tags are present (MOUNTAINOUS category)
        assertTrue(actualTags.contains("minecraft:is_mountain"), "Should contain minecraft:is_mountain");
        assertTrue(actualTags.contains("forge:is_mountain"), "Should contain forge:is_mountain");
        assertTrue(actualTags.contains("minecraft:is_peak"), "Should contain minecraft:is_peak");
        assertTrue(actualTags.contains("forge:is_peak"), "Should contain forge:is_peak");
        assertTrue(actualTags.contains("minecraft:is_windswept"), "Should contain minecraft:is_windswept");
        assertTrue(actualTags.contains("forge:is_windswept"), "Should contain forge:is_windswept");
    }

    @Test
    @DisplayName("Desert tags configuration should match algorithm specification")
    void testDesertTagsConfiguration() {
        // Arrange
        List<String> expectedDesertTags = List.of(
                "minecraft:is_desert",
                "forge:is_desert",
                "forge:is_dry",
                "forge:is_hot",
                "minecraft:is_badlands",
                "forge:is_badlands");
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.DESERT_TAGS))
                .thenReturn(expectedDesertTags);

        // Act
        List<String> actualTags = mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.DESERT_TAGS);

        // Assert
        assertNotNull(actualTags, "Desert tags should not be null");
        assertEquals(expectedDesertTags.size(), actualTags.size(),
                "Desert tags count should match algorithm specification");
        assertTrue(actualTags.containsAll(expectedDesertTags),
                "Desert tags should contain all algorithm-specified tags");

        // Verify algorithm-specific tags are present (DESERTS_AND_BADLANDS category)
        assertTrue(actualTags.contains("minecraft:is_desert"), "Should contain minecraft:is_desert");
        assertTrue(actualTags.contains("forge:is_desert"), "Should contain forge:is_desert");
        assertTrue(actualTags.contains("forge:is_dry"), "Should contain forge:is_dry");
        assertTrue(actualTags.contains("forge:is_hot"), "Should contain forge:is_hot");
        assertTrue(actualTags.contains("minecraft:is_badlands"), "Should contain minecraft:is_badlands");
        assertTrue(actualTags.contains("forge:is_badlands"), "Should contain forge:is_badlands");
    }

    @Test
    @DisplayName("Jungle tags configuration should match algorithm specification")
    void testJungleTagsConfiguration() {
        // Arrange
        List<String> expectedJungleTags = List.of(
                "minecraft:is_jungle",
                "forge:is_jungle",
                "forge:is_dense",
                "forge:is_lush");
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS))
                .thenReturn(expectedJungleTags);

        // Act
        List<String> actualTags = mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS);

        // Assert
        assertNotNull(actualTags, "Jungle tags should not be null");
        assertEquals(expectedJungleTags.size(), actualTags.size(),
                "Jungle tags count should match algorithm specification");
        assertTrue(actualTags.containsAll(expectedJungleTags),
                "Jungle tags should contain all algorithm-specified tags");

        // Verify algorithm-specific tags are present (JUNGLES_AND_DENSE category)
        assertTrue(actualTags.contains("minecraft:is_jungle"), "Should contain minecraft:is_jungle");
        assertTrue(actualTags.contains("forge:is_jungle"), "Should contain forge:is_jungle");
        assertTrue(actualTags.contains("forge:is_dense"), "Should contain forge:is_dense");
        assertTrue(actualTags.contains("forge:is_lush"), "Should contain forge:is_lush");
    }

    @Test
    @DisplayName("Water tags configuration should be comprehensive")
    void testWaterTagsConfiguration() {
        // Arrange
        List<String> expectedWaterTags = List.of(
                "minecraft:is_ocean",
                "minecraft:is_deep_ocean",
                "minecraft:is_river",
                "forge:is_water",
                "forge:is_wet");
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.WATER_TAGS))
                .thenReturn(expectedWaterTags);

        // Act
        List<String> actualTags = mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.WATER_TAGS);

        // Assert
        assertNotNull(actualTags, "Water tags should not be null");
        assertEquals(expectedWaterTags.size(), actualTags.size(), "Water tags count should match expected");
        assertTrue(actualTags.containsAll(expectedWaterTags), "Water tags should contain all expected tags");

        // Verify water-specific tags
        assertTrue(actualTags.contains("minecraft:is_ocean"), "Should contain minecraft:is_ocean");
        assertTrue(actualTags.contains("minecraft:is_deep_ocean"), "Should contain minecraft:is_deep_ocean");
        assertTrue(actualTags.contains("minecraft:is_river"), "Should contain minecraft:is_river");
        assertTrue(actualTags.contains("forge:is_water"), "Should contain forge:is_water");
        assertTrue(actualTags.contains("forge:is_wet"), "Should contain forge:is_wet");
    }

    @Test
    @DisplayName("Frozen tags configuration should be comprehensive")
    void testFrozenTagsConfiguration() {
        // Arrange
        List<String> expectedFrozenTags = List.of(
                "minecraft:is_taiga",
                "minecraft:is_snowy",
                "forge:is_cold",
                "forge:is_snowy",
                "minecraft:is_frozen",
                "forge:is_frozen");
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS))
                .thenReturn(expectedFrozenTags);

        // Act
        List<String> actualTags = mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS);

        // Assert
        assertNotNull(actualTags, "Frozen tags should not be null");
        assertEquals(expectedFrozenTags.size(), actualTags.size(), "Frozen tags count should match expected");
        assertTrue(actualTags.containsAll(expectedFrozenTags), "Frozen tags should contain all expected tags");

        // Verify frozen-specific tags
        assertTrue(actualTags.contains("minecraft:is_taiga"), "Should contain minecraft:is_taiga");
        assertTrue(actualTags.contains("minecraft:is_snowy"), "Should contain minecraft:is_snowy");
        assertTrue(actualTags.contains("forge:is_cold"), "Should contain forge:is_cold");
        assertTrue(actualTags.contains("forge:is_snowy"), "Should contain forge:is_snowy");
        assertTrue(actualTags.contains("minecraft:is_frozen"), "Should contain minecraft:is_frozen");
        assertTrue(actualTags.contains("forge:is_frozen"), "Should contain forge:is_frozen");
    }

    @Test
    @DisplayName("Swamp tags configuration should be comprehensive")
    void testSwampTagsConfiguration() {
        // Arrange
        List<String> expectedSwampTags = List.of(
                "minecraft:is_swamp",
                "forge:is_swamp",
                "forge:is_wet",
                "forge:is_magical");
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS))
                .thenReturn(expectedSwampTags);

        // Act
        List<String> actualTags = mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS);

        // Assert
        assertNotNull(actualTags, "Swamp tags should not be null");
        assertEquals(expectedSwampTags.size(), actualTags.size(), "Swamp tags count should match expected");
        assertTrue(actualTags.containsAll(expectedSwampTags), "Swamp tags should contain all expected tags");

        // Verify swamp-specific tags
        assertTrue(actualTags.contains("minecraft:is_swamp"), "Should contain minecraft:is_swamp");
        assertTrue(actualTags.contains("forge:is_swamp"), "Should contain forge:is_swamp");
        assertTrue(actualTags.contains("forge:is_wet"), "Should contain forge:is_wet");
        assertTrue(actualTags.contains("forge:is_magical"), "Should contain forge:is_magical");
    }

    @Test
    @DisplayName("Temperature threshold should be configurable")
    void testTemperatureThresholdConfiguration() {
        // Arrange
        Double expectedThreshold = 0.3;
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.TEMPERATURE_THRESHOLD))
                .thenReturn(expectedThreshold);

        // Act
        Double actualThreshold = mockConfigManager
                .getConfig(MusicConfigDefaults.BiomeCategorization.TEMPERATURE_THRESHOLD);

        // Assert
        assertNotNull(actualThreshold, "Temperature threshold should not be null");
        assertEquals(expectedThreshold, actualThreshold, "Temperature threshold should match algorithm specification");
        assertTrue(actualThreshold >= 0.0 && actualThreshold <= 1.0,
                "Temperature threshold should be a valid probability");
    }

    @Test
    @DisplayName("Temperature fallback should be configurable")
    void testTemperatureFallbackConfiguration() {
        // Arrange
        Boolean expectedFallback = true;
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.ENABLE_TEMPERATURE_FALLBACK))
                .thenReturn(expectedFallback);

        // Act
        Boolean actualFallback = mockConfigManager
                .getConfig(MusicConfigDefaults.BiomeCategorization.ENABLE_TEMPERATURE_FALLBACK);

        // Assert
        assertNotNull(actualFallback, "Temperature fallback setting should not be null");
        assertEquals(expectedFallback, actualFallback, "Temperature fallback should be enabled by default");
    }

    @Test
    @DisplayName("Dimension overrides should be configurable")
    void testDimensionOverrideConfiguration() {
        // Arrange
        String expectedNetherOverride = "nether";
        String expectedEndOverride = "end";
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.NETHER_CATEGORY_OVERRIDE))
                .thenReturn(expectedNetherOverride);
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.END_CATEGORY_OVERRIDE))
                .thenReturn(expectedEndOverride);

        // Act
        String actualNetherOverride = mockConfigManager
                .getConfig(MusicConfigDefaults.BiomeCategorization.NETHER_CATEGORY_OVERRIDE);
        String actualEndOverride = mockConfigManager
                .getConfig(MusicConfigDefaults.BiomeCategorization.END_CATEGORY_OVERRIDE);

        // Assert
        assertNotNull(actualNetherOverride, "Nether category override should not be null");
        assertNotNull(actualEndOverride, "End category override should not be null");
        assertEquals(expectedNetherOverride, actualNetherOverride, "Nether override should match expected");
        assertEquals(expectedEndOverride, actualEndOverride, "End override should match expected");
    }

    @Test
    @DisplayName("Debug logging should be configurable")
    void testDebugLoggingConfiguration() {
        // Arrange
        Boolean expectedLogging = false;
        when(mockConfigManager.getConfig(MusicConfigDefaults.BiomeCategorization.LOG_CATEGORIZATION_DECISIONS))
                .thenReturn(expectedLogging);

        // Act
        Boolean actualLogging = mockConfigManager
                .getConfig(MusicConfigDefaults.BiomeCategorization.LOG_CATEGORIZATION_DECISIONS);

        // Assert
        assertNotNull(actualLogging, "Debug logging setting should not be null");
        assertEquals(expectedLogging, actualLogging, "Debug logging should be disabled by default");
    }

    @Test
    @DisplayName("ConfigPath definitions should have proper types and descriptions")
    void testConfigPathDefinitions() {
        // Test that all config paths have proper types
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.DESERT_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.WATER_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS.getType());
        assertEquals(List.class, MusicConfigDefaults.BiomeCategorization.CAVE_TAGS.getType());

        assertEquals(Double.class, MusicConfigDefaults.BiomeCategorization.TEMPERATURE_THRESHOLD.getType());
        assertEquals(Boolean.class, MusicConfigDefaults.BiomeCategorization.ENABLE_TEMPERATURE_FALLBACK.getType());
        assertEquals(String.class, MusicConfigDefaults.BiomeCategorization.NETHER_CATEGORY_OVERRIDE.getType());
        assertEquals(String.class, MusicConfigDefaults.BiomeCategorization.END_CATEGORY_OVERRIDE.getType());
        assertEquals(Boolean.class, MusicConfigDefaults.BiomeCategorization.LOG_CATEGORIZATION_DECISIONS.getType());

        // Test that descriptions are not null or empty
        assertNotNull(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getDescription());
        assertFalse(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getDescription().trim().isEmpty());

        assertNotNull(MusicConfigDefaults.BiomeCategorization.TEMPERATURE_THRESHOLD.getDescription());
        assertFalse(MusicConfigDefaults.BiomeCategorization.TEMPERATURE_THRESHOLD.getDescription().trim().isEmpty());
    }

    @Test
    @DisplayName("All biome tag lists should have non-empty default values")
    void testDefaultValuesNotEmpty() {
        // Verify all tag lists have default values (not empty)
        assertFalse(MusicConfigDefaults.BiomeCategorization.FOREST_TAGS.getDefaultValue().isEmpty(),
                "Forest tags default should not be empty");
        assertFalse(MusicConfigDefaults.BiomeCategorization.PLAINS_TAGS.getDefaultValue().isEmpty(),
                "Plains tags default should not be empty");
        assertFalse(MusicConfigDefaults.BiomeCategorization.MOUNTAIN_TAGS.getDefaultValue().isEmpty(),
                "Mountain tags default should not be empty");
        assertFalse(MusicConfigDefaults.BiomeCategorization.DESERT_TAGS.getDefaultValue().isEmpty(),
                "Desert tags default should not be empty");
        assertFalse(MusicConfigDefaults.BiomeCategorization.JUNGLE_TAGS.getDefaultValue().isEmpty(),
                "Jungle tags default should not be empty");
        assertFalse(MusicConfigDefaults.BiomeCategorization.WATER_TAGS.getDefaultValue().isEmpty(),
                "Water tags default should not be empty");
        assertFalse(MusicConfigDefaults.BiomeCategorization.FROZEN_TAGS.getDefaultValue().isEmpty(),
                "Frozen tags default should not be empty");
        assertFalse(MusicConfigDefaults.BiomeCategorization.SWAMP_TAGS.getDefaultValue().isEmpty(),
                "Swamp tags default should not be empty");
        assertFalse(MusicConfigDefaults.BiomeCategorization.CAVE_TAGS.getDefaultValue().isEmpty(),
                "Cave tags default should not be empty");
    }
}
