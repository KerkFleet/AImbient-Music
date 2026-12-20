package com.kerkfleet.aimbientmusic.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.gamestate.GameStateGatheringException;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

/**
 * Tests for MinecraftGameStateGatherer biome tag functionality.
 * 
 * This test focuses on verifying that the biome tag retrieval works correctly
 * using the Minecraft 1.20.1 Forge API with Holder<Biome>.
 * 
 * NOTE: These tests are currently disabled due to Mockito limitations with
 * Minecraft classes. They need to be converted to integration tests or
 * use a different testing approach.
 */
@ExtendWith(MockitoExtension.class)
@Disabled("Mockito cannot mock Minecraft classes - needs integration test approach")
class MinecraftGameStateGathererTest {

    @Mock
    private Minecraft minecraft;

    @Mock
    private LocalPlayer player;

    @Mock
    private ClientLevel level;

    @Mock
    private Holder<Biome> biomeHolder;

    @Mock
    private Biome biome;

    @Mock
    private IConfigurationManager configManager;

    private MinecraftGameStateGatherer gatherer;

    @BeforeEach
    void setUp() {
        // Mock the boss proximity radius configuration
        when(configManager.getConfig(MusicConfigDefaults.CombatDetection.BOSS_PROXIMITY_RADIUS_BLOCKS))
                .thenReturn(32.0);

        gatherer = new MinecraftGameStateGatherer(minecraft, configManager);
    }

    @Test
    void testBiomeTagRetrievalWithValidBiome() {
        // Arrange
        BlockPos playerPos = new BlockPos(100, 64, 200);
        ResourceKey<Biome> biomeKey = ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath("minecraft", "plains"));

        // Create mock tags
        Set<TagKey<Biome>> mockTags = new HashSet<>();
        mockTags.add(BiomeTags.IS_OVERWORLD);
        mockTags.add(BiomeTags.HAS_VILLAGE_PLAINS);
        mockTags.add(TagKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath("minecraft", "has_trees")));

        when(minecraft.player).thenReturn(player);
        when(minecraft.level).thenReturn(level);
        when(player.blockPosition()).thenReturn(playerPos);
        when(level.getBiome(playerPos)).thenReturn(biomeHolder);
        when(biomeHolder.tags()).thenReturn(mockTags.stream());
        when(biomeHolder.unwrapKey()).thenReturn(java.util.Optional.of(biomeKey));

        // Act
        IGameState gameState = gatherer.gatherState();

        // Assert
        assertNotNull(gameState);
        assertNotNull(gameState.getBiomeTags());
        assertFalse(gameState.getBiomeTags().isEmpty());

        // Verify that the expected tags are present
        Set<String> biomeTags = gameState.getBiomeTags();
        assertTrue(biomeTags.contains("minecraft:is_overworld"));
        assertTrue(biomeTags.contains("minecraft:has_village_plains"));
        assertTrue(biomeTags.contains("minecraft:has_trees"));

        // Verify biome ID is correctly retrieved
        assertEquals("minecraft:plains", gameState.getBiomeId());
    }

    @Test
    void testBiomeTagRetrievalWithNoTags() {
        // Arrange
        BlockPos playerPos = new BlockPos(100, 64, 200);
        ResourceKey<Biome> biomeKey = ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath("minecraft", "custom_biome"));

        // Empty tags set
        Set<TagKey<Biome>> emptyTags = new HashSet<>();

        when(minecraft.player).thenReturn(player);
        when(minecraft.level).thenReturn(level);
        when(player.blockPosition()).thenReturn(playerPos);
        when(level.getBiome(playerPos)).thenReturn(biomeHolder);
        when(biomeHolder.tags()).thenReturn(emptyTags.stream());
        when(biomeHolder.unwrapKey()).thenReturn(java.util.Optional.of(biomeKey));

        // Act
        IGameState gameState = gatherer.gatherState();

        // Assert
        assertNotNull(gameState);
        assertNotNull(gameState.getBiomeTags());
        assertTrue(gameState.getBiomeTags().isEmpty());
        assertEquals("minecraft:custom_biome", gameState.getBiomeId());
    }

    @Test
    void testBiomeTagRetrievalWithNullLevel() {
        // Arrange
        when(minecraft.player).thenReturn(player);
        when(minecraft.level).thenReturn(null);

        // Act & Assert
        assertThrows(GameStateGatheringException.class, () -> {
            gatherer.gatherState();
        });
    }

    @Test
    void testBiomeTagRetrievalWithNullPlayer() {
        // Arrange
        when(minecraft.player).thenReturn(null);
        when(minecraft.level).thenReturn(level);

        // Act & Assert
        assertThrows(GameStateGatheringException.class, () -> {
            gatherer.gatherState();
        });
    }

    @Test
    void testBiomeTagRetrievalWithExceptionInTagRetrieval() {
        // Arrange
        BlockPos playerPos = new BlockPos(100, 64, 200);

        when(minecraft.player).thenReturn(player);
        when(minecraft.level).thenReturn(level);
        when(player.blockPosition()).thenReturn(playerPos);
        when(level.getBiome(playerPos)).thenThrow(new RuntimeException("Biome access error"));

        // Act & Assert
        // Should not throw exception, but should handle gracefully
        assertDoesNotThrow(() -> {
            IGameState gameState = gatherer.gatherState();
            // Should return empty tags and unknown biome ID
            assertNotNull(gameState);
            assertTrue(gameState.getBiomeTags().isEmpty());
            assertEquals("unknown", gameState.getBiomeId());
        });
    }

    @Test
    void testBiomeTagRetrievalWithUnknownBiomeKey() {
        // Arrange
        BlockPos playerPos = new BlockPos(100, 64, 200);
        Set<TagKey<Biome>> mockTags = new HashSet<>();
        mockTags.add(BiomeTags.IS_OVERWORLD);

        when(minecraft.player).thenReturn(player);
        when(minecraft.level).thenReturn(level);
        when(player.blockPosition()).thenReturn(playerPos);
        when(level.getBiome(playerPos)).thenReturn(biomeHolder);
        when(biomeHolder.tags()).thenReturn(mockTags.stream());
        when(biomeHolder.unwrapKey()).thenReturn(java.util.Optional.empty()); // No key available

        // Act
        IGameState gameState = gatherer.gatherState();

        // Assert
        assertNotNull(gameState);
        assertNotNull(gameState.getBiomeTags());
        assertTrue(gameState.getBiomeTags().contains("minecraft:is_overworld"));
        assertEquals("unknown_biome", gameState.getBiomeId());
    }

    @Test
    void testBiomeTagRetrievalWithMultipleBiomeTypes() {
        // Arrange
        BlockPos playerPos = new BlockPos(100, 64, 200);
        ResourceKey<Biome> biomeKey = ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath("minecraft", "forest"));

        // Create comprehensive tag set
        Set<TagKey<Biome>> mockTags = new HashSet<>();
        mockTags.add(BiomeTags.IS_OVERWORLD);
        mockTags.add(BiomeTags.IS_FOREST);
        mockTags.add(BiomeTags.HAS_VILLAGE_PLAINS);
        mockTags.add(TagKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath("minecraft", "has_trees")));
        mockTags.add(TagKey.create(
                net.minecraft.core.registries.Registries.BIOME,
                ResourceLocation.fromNamespaceAndPath("minecraft", "temperate")));

        when(minecraft.player).thenReturn(player);
        when(minecraft.level).thenReturn(level);
        when(player.blockPosition()).thenReturn(playerPos);
        when(level.getBiome(playerPos)).thenReturn(biomeHolder);
        when(biomeHolder.tags()).thenReturn(mockTags.stream());
        when(biomeHolder.unwrapKey()).thenReturn(java.util.Optional.of(biomeKey));

        // Act
        IGameState gameState = gatherer.gatherState();

        // Assert
        assertNotNull(gameState);
        Set<String> biomeTags = gameState.getBiomeTags();
        assertEquals(5, biomeTags.size());

        // Verify all expected tags are present
        assertTrue(biomeTags.contains("minecraft:is_overworld"));
        assertTrue(biomeTags.contains("minecraft:is_forest"));
        assertTrue(biomeTags.contains("minecraft:has_village_plains"));
        assertTrue(biomeTags.contains("minecraft:has_trees"));
        assertTrue(biomeTags.contains("minecraft:temperate"));

        assertEquals("minecraft:forest", gameState.getBiomeId());
    }
}
