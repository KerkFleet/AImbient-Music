package com.kerkfleet.aimbientmusic.strategy.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.ConfigPath;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Savanna, swamp, and jungle stay distinct, and only the vanilla End path is the End.
 */
class BiomeCategorizationStrategyTest {

    private BiomeCategorizationStrategy strategy;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            return path.getDefaultValue();
        });
        strategy = new BiomeCategorizationStrategy(configManager);
    }

    @Test
    @DisplayName("Should keep a hot dry savanna out of the desert")
    void shouldKeepSavannaOutOfDesert() {
        Set<String> tags = Set.of("minecraft:is_savanna", "forge:is_hot", "forge:is_dry");

        assertEquals(BiomeCategory.SAVANNA, strategy.categorize("minecraft:savanna", tags));
        assertEquals(BiomeCategory.SAVANNA, strategy.categorizeBiomeByTags(tags));
    }

    @Test
    @DisplayName("Should keep a wet swamp out of water and a wet ocean in water")
    void shouldKeepSwampOutOfWater() {
        Set<String> swamp = Set.of("minecraft:is_swamp", "forge:is_wet");
        Set<String> ocean = Set.of("minecraft:is_ocean", "forge:is_wet");

        assertEquals(BiomeCategory.SWAMP, strategy.categorize("minecraft:swamp", swamp));
        assertEquals(BiomeCategory.SWAMP, strategy.categorizeBiomeByTags(swamp));
        assertEquals(BiomeCategory.WATER, strategy.categorize("minecraft:ocean", ocean));
    }

    @Test
    @DisplayName("Should keep jungle distinct from forest")
    void shouldKeepJungleDistinctFromForest() {
        Set<String> tags = Set.of("minecraft:is_jungle", "forge:is_dense", "forge:is_lush");

        assertEquals(BiomeCategory.JUNGLE, strategy.categorize("minecraft:jungle", tags));
        assertNotEquals(BiomeCategory.FOREST, strategy.categorizeBiomeByTags(tags));
    }

    @Test
    @DisplayName("Should treat only the vanilla End path as the End")
    void shouldNotTreatModIdsContainingEndAsTheEnd() {
        assertEquals(BiomeCategory.END, strategy.getDimensionOverride("minecraft:the_end"));
        assertNull(strategy.getDimensionOverride("betterend:end_midlands"));
        assertNull(strategy.getDimensionOverride("somemod:the_ending"));

        IGameState gameState = mock(IGameState.class);
        when(gameState.getBiomeId()).thenReturn("betterend:amber_land");
        when(gameState.getBiomeTags()).thenReturn(Set.of("forge:is_hot"));
        when(gameState.getDimensionId()).thenReturn("betterend:end_midlands");
        when(gameState.getBiomeTemperature()).thenReturn(0.8f);

        assertNotEquals(BiomeCategory.END, strategy.interpretContext(gameState).getCategory());
    }

    @Test
    @DisplayName("Should categorize tagless biomes with the temperature threshold")
    void shouldCategorizeTaglessBiomesWithTheTemperatureThreshold() {
        assertEquals(BiomeCategory.FROZEN, categoryForTemperature(0.25f));
        assertEquals(BiomeCategory.DESERT, categoryForTemperature(0.95f));
        assertEquals(BiomeCategory.PLAINS, categoryForTemperature(0.7f));
        assertEquals(BiomeCategory.FOREST, categoryForTemperature(0.3f));
        assertEquals(BiomeCategory.FOREST, categoryForTemperature(0.6f));

        assertEquals(BiomeCategory.FROZEN, strategy.categorizeBiomeByTemperature(0.25f));
        assertEquals(BiomeCategory.DESERT, strategy.categorizeBiomeByTemperature(0.95f));
    }

    @Test
    @DisplayName("Should read a configured temperature threshold for tagless biomes")
    @SuppressWarnings("unchecked")
    void shouldReadConfiguredTemperatureThreshold() {
        IConfigurationManager configManager = mock(IConfigurationManager.class);
        when(configManager.getConfig(any())).thenAnswer(invocation -> {
            ConfigPath<?> path = invocation.getArgument(0);
            return path.getDefaultValue();
        });
        when(configManager.getConfig(MusicConfigDefaults.BiomeCategorization.TEMPERATURE_THRESHOLD))
                .thenReturn(0.5d);
        BiomeCategorizationStrategy configured = new BiomeCategorizationStrategy(configManager);

        assertEquals(BiomeCategory.FROZEN, configured.categorizeBiomeByTemperature(0.4f));
        assertEquals(BiomeCategory.FROZEN, categoryForTemperature(configured, 0.4f));
        assertEquals(BiomeCategory.FOREST, categoryForTemperature(configured, 0.5f));
    }

    @Test
    @DisplayName("Should keep a cave tag out of the temperature buckets")
    void shouldKeepCaveTagOutOfTemperatureBuckets() {
        Set<String> tags = Set.of("forge:is_cave");
        IGameState gameState = mock(IGameState.class);
        when(gameState.getBiomeId()).thenReturn("minecraft:dripstone_caves");
        when(gameState.getBiomeTags()).thenReturn(tags);
        when(gameState.getDimensionId()).thenReturn("minecraft:overworld");
        when(gameState.getBiomeTemperature()).thenReturn(0.95f);

        assertEquals(BiomeCategory.UNDERGROUND, strategy.categorize("minecraft:dripstone_caves", tags));
        assertEquals(BiomeCategory.UNDERGROUND, strategy.interpretContext(gameState).getCategory());
    }

    private BiomeCategory categoryForTemperature(float temperature) {
        return categoryForTemperature(strategy, temperature);
    }

    private static BiomeCategory categoryForTemperature(BiomeCategorizationStrategy strategy, float temperature) {
        IGameState gameState = mock(IGameState.class);
        when(gameState.getBiomeId()).thenReturn("mod:tagless");
        when(gameState.getBiomeTags()).thenReturn(Set.of());
        when(gameState.getDimensionId()).thenReturn("minecraft:overworld");
        when(gameState.getBiomeTemperature()).thenReturn(temperature);
        return strategy.interpretContext(gameState).getCategory();
    }
}
