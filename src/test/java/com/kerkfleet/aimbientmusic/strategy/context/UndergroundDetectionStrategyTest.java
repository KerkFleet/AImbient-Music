package com.kerkfleet.aimbientmusic.strategy.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.HashSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Unit tests for UndergroundDetectionStrategy.
 * 
 * Tests the multi-factor underground detection logic using various game state
 * scenarios to ensure accurate underground status determination.
 * 
 * @author KerkFleet
 */
@DisplayName("UndergroundDetectionStrategy Tests")
class UndergroundDetectionStrategyTest {

    // Test subject
    private UndergroundDetectionStrategy strategy;

    // Mocked dependencies
    @Mock
    private IConfigurationManager configManager;

    @Mock
    private IGameState gameState;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        setupDefaultConfiguration();
        strategy = new UndergroundDetectionStrategy(configManager);
    }

    private void setupDefaultConfiguration() {
        // Configure default weights
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.SKY_VISIBILITY_WEIGHT))
                .thenReturn(0.5);
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.Y_LEVEL_WEIGHT))
                .thenReturn(0.25);
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.LIGHT_LEVEL_WEIGHT))
                .thenReturn(0.15);
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.BIOME_WEIGHT))
                .thenReturn(0.1);
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.DIMENSION_WEIGHT))
                .thenReturn(0.1);

        // Configure thresholds
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.CONFIDENCE_THRESHOLD))
                .thenReturn(0.6);
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.CHANGE_MIN_CONFIDENCE))
                .thenReturn(0.7);
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.DARK_LIGHT_THRESHOLD))
                .thenReturn(7);
        when(configManager.getConfig(MusicConfigDefaults.UndergroundDetection.AMBIENT_LIGHT_THRESHOLD))
                .thenReturn(11);
    }

    private void setupOverworldSurfaceGameState(boolean canSeeSky, int yLevel, int lightLevel) {
        when(gameState.isValid()).thenReturn(true);
        when(gameState.canSeeSky()).thenReturn(canSeeSky);
        when(gameState.getYLevel()).thenReturn(yLevel);
        when(gameState.getSeaLevel()).thenReturn(63);
        when(gameState.getLightLevel()).thenReturn(lightLevel);
        when(gameState.getBiomeId()).thenReturn("minecraft:plains");
        when(gameState.getDimensionId()).thenReturn("minecraft:overworld");
        when(gameState.hasCeiling()).thenReturn(false);
        when(gameState.getBiomeTags()).thenReturn(new HashSet<>());
    }

    @Nested
    @DisplayName("Basic Underground Detection")
    class BasicUndergroundDetection {

        @Test
        @DisplayName("Should detect deep underground cave with no sky visibility")
        void testDeepUndergroundCave() {
            setupOverworldSurfaceGameState(false, 10, 3); // Y=10, below sea level by 53, should be "deep"

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertTrue(result.isUnderground(), "Should detect deep underground");
            assertTrue(result.getConfidence() > 0.7, "Should have high confidence");
            assertEquals("deep", result.getDepthCategory());
        }

        @Test
        @DisplayName("Should NOT detect surface location with sky visibility")
        void testSurfaceLocation() {
            setupOverworldSurfaceGameState(true, 80, 15);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertFalse(result.isUnderground(), "Should NOT detect surface as underground");
            assertTrue(result.getConfidence() < 0.6, "Should have low underground confidence");
            assertEquals("surface", result.getDepthCategory());
        }

        @Test
        @DisplayName("Should detect shallow underground with no sky and moderate Y-level")
        void testShallowUnderground() {
            setupOverworldSurfaceGameState(false, 50, 8);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertTrue(result.isUnderground(), "Should detect shallow underground");
            assertEquals("shallow", result.getDepthCategory());
        }

        @Test
        @DisplayName("Should detect bedrock level depth")
        void testBedrockLevel() {
            setupOverworldSurfaceGameState(false, -60, 0);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertTrue(result.isUnderground(), "Should detect bedrock level as underground");
            assertEquals("bedrock", result.getDepthCategory());
            assertTrue(result.getConfidence() > 0.8, "Should have very high confidence at bedrock");
        }
    }

    @Nested
    @DisplayName("Cave Biome Detection")
    class CaveBiomeDetection {

        @Test
        @DisplayName("Should detect dripstone cave biome as underground")
        void testDripstoneCaveBiome() {
            setupOverworldSurfaceGameState(false, 30, 5);
            when(gameState.getBiomeId()).thenReturn("minecraft:dripstone_caves");

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertTrue(result.isUnderground(), "Should detect dripstone caves as underground");
            assertTrue(result.getConfidence() > 0.7, "Cave biome should increase confidence");
        }

        @Test
        @DisplayName("Should detect lush caves biome as underground")
        void testLushCavesBiome() {
            setupOverworldSurfaceGameState(false, 35, 7);
            when(gameState.getBiomeId()).thenReturn("minecraft:lush_caves");

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertTrue(result.isUnderground(), "Should detect lush caves as underground");
        }

        @Test
        @DisplayName("Should detect deep dark biome as underground")
        void testDeepDarkBiome() {
            setupOverworldSurfaceGameState(false, -60, 0); // Y=-60, should be "bedrock"
            when(gameState.getBiomeId()).thenReturn("minecraft:deep_dark");

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertTrue(result.isUnderground(), "Should detect deep dark as underground");
            assertEquals("bedrock", result.getDepthCategory());
        }
    }

    @Nested
    @DisplayName("Light Level Analysis")
    class LightLevelAnalysis {

        @Test
        @DisplayName("Very dark area with no sky should have high underground confidence")
        void testVeryDarkArea() {
            setupOverworldSurfaceGameState(false, 40, 2);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertTrue(result.isUnderground(), "Very dark with no sky should be underground");
            assertTrue(result.getConfidence() > 0.7, "Should have high confidence");
        }

        @Test
        @DisplayName("Well-lit cave with torches should still detect underground")
        void testWellLitCave() {
            setupOverworldSurfaceGameState(false, 30, 14);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertTrue(result.isUnderground(), "Well-lit cave should still be detected as underground");
            // Note: Confidence might be lower due to high light level
        }

        @Test
        @DisplayName("Nighttime surface should not be detected as underground")
        void testNighttimeSurface() {
            setupOverworldSurfaceGameState(true, 70, 4);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertFalse(result.isUnderground(), "Dark surface at night should NOT be underground");
        }
    }

    @Nested
    @DisplayName("Dimension Detection")
    class DimensionDetection {

        @Test
        @DisplayName("Nether should be detected as underground-like")
        void testNetherDimension() {
            setupOverworldSurfaceGameState(false, 64, 7);
            when(gameState.getDimensionId()).thenReturn("minecraft:the_nether");
            when(gameState.hasCeiling()).thenReturn(true);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            // Nether should have some underground confidence due to ceiling
            assertTrue(result.getConfidence() > 0.3, "Nether should have some underground confidence");
        }

        @Test
        @DisplayName("End should not automatically be detected as underground")
        void testEndDimension() {
            setupOverworldSurfaceGameState(true, 64, 15);
            when(gameState.getDimensionId()).thenReturn("minecraft:the_end");
            when(gameState.hasCeiling()).thenReturn(false);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            // End with sky visibility should not be underground
            assertFalse(result.isUnderground(), "End with sky should not be underground");
        }
    }

    @Nested
    @DisplayName("Edge Cases and Ambiguous Situations")
    class EdgeCases {

        @Test
        @DisplayName("Should handle overhang/cliff (no sky but high Y-level)")
        void testOverhangSituation() {
            setupOverworldSurfaceGameState(false, 90, 12);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            // This is ambiguous - no sky but high Y-level and good light
            // Confidence should be moderate, not high
            assertTrue(result.getConfidence() < 0.8, "Overhang should have moderate confidence");
        }

        @Test
        @DisplayName("Should handle surface structure with roof")
        void testSurfaceStructureWithRoof() {
            setupOverworldSurfaceGameState(false, 68, 11);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            // Near sea level with decent light - might not be underground
            // The multi-factor analysis should recognize this
        }

        @Test
        @DisplayName("Should detect just below sea level")
        void testJustBelowSeaLevel() {
            setupOverworldSurfaceGameState(false, 62, 10);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertEquals("shallow", result.getDepthCategory());
        }

        @Test
        @DisplayName("Should NOT detect underground when under tree at night (false positive prevention)")
        void testUnderTreeAtNight() {
            // Under a tree: no sky visibility but at surface level with low light
            setupOverworldSurfaceGameState(false, 70, 5);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertFalse(result.isUnderground(),
                    "Should NOT detect under tree at night as underground");
            assertTrue(result.getConfidence() < 0.6,
                    "Confidence should be below threshold due to surface Y-level");
            assertEquals("surface", result.getDepthCategory());
        }

        @Test
        @DisplayName("Should NOT detect underground in mountain overhang (false positive prevention)")
        void testMountainOverhang() {
            // High altitude with no sky (overhang) but well above sea level
            setupOverworldSurfaceGameState(false, 120, 8);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertFalse(result.isUnderground(),
                    "Mountain overhang should NOT be detected as underground");
            assertTrue(result.getConfidence() < 0.6,
                    "High Y-level should strongly prevent false positive");
        }
    }

    @Nested
    @DisplayName("Significant Change Detection")
    class SignificantChangeDetection {

        @Mock
        private IGameState oldState;

        @Mock
        private IGameState newState;

        @BeforeEach
        void setupChangeDetection() {
            MockitoAnnotations.openMocks(this);
            // Setup old state (underground) - deep underground for high confidence
            when(oldState.isValid()).thenReturn(true);
            when(oldState.canSeeSky()).thenReturn(false);
            when(oldState.getYLevel()).thenReturn(10); // Deep underground
            when(oldState.getSeaLevel()).thenReturn(63);
            when(oldState.getLightLevel()).thenReturn(3); // Very dark
            when(oldState.getBiomeId()).thenReturn("minecraft:plains");
            when(oldState.getDimensionId()).thenReturn("minecraft:overworld");
            when(oldState.hasCeiling()).thenReturn(false);

            // Setup new state (surface) - clear surface for high confidence
            when(newState.isValid()).thenReturn(true);
            when(newState.canSeeSky()).thenReturn(true);
            when(newState.getYLevel()).thenReturn(80); // Well above sea level
            when(newState.getSeaLevel()).thenReturn(63);
            when(newState.getLightLevel()).thenReturn(15); // Full daylight
            when(newState.getBiomeId()).thenReturn("minecraft:plains");
            when(newState.getDimensionId()).thenReturn("minecraft:overworld");
            when(newState.hasCeiling()).thenReturn(false);
        }

        @Test
        @DisplayName("Should detect significant change from underground to surface")
        void testUndergroundToSurfaceChange() {
            boolean isSignificant = strategy.isSignificantUndergroundChange(oldState, newState);

            assertTrue(isSignificant, "Should detect transition from underground to surface");
        }

        @Test
        @DisplayName("Should detect significant change from surface to underground")
        void testSurfaceToUndergroundChange() {
            boolean isSignificant = strategy.isSignificantUndergroundChange(newState, oldState);

            assertTrue(isSignificant, "Should detect transition from surface to underground");
        }

        @Test
        @DisplayName("Should NOT detect change when status remains the same")
        void testNoChangeWhenStatusSame() {
            setupChangeDetection();

            boolean isSignificant = strategy.isSignificantUndergroundChange(oldState, oldState);

            assertFalse(isSignificant, "Should NOT detect change when both states are underground");
        }
    }

    @Nested
    @DisplayName("Strategy Configuration")
    class StrategyConfiguration {

        @Test
        @DisplayName("Should have valid strategy name")
        void testStrategyName() {
            String name = strategy.getStrategyName();
            assertNotNull(name);
            assertEquals("UndergroundDetectionStrategy", name);
        }

        @Test
        @DisplayName("Should have meaningful description")
        void testStrategyDescription() {
            String description = strategy.getDescription();
            assertNotNull(description);
            assertTrue(description.contains("multi-factor"), "Description should mention multi-factor analysis");
        }

        @Test
        @DisplayName("Should have valid configuration")
        void testStrategyConfiguration() {
            var config = strategy.getConfiguration();
            assertNotNull(config);
            assertNotNull(config.getName());
            assertNotNull(config.getRequiredSettings());
            assertFalse(config.getRequiredSettings().isEmpty(), "Should have required settings");
        }

        @Test
        @DisplayName("Should be able to interpret valid game state")
        void testCanInterpret() {
            setupOverworldSurfaceGameState(true, 70, 15);

            boolean canInterpret = strategy.canInterpret(gameState);
            assertTrue(canInterpret, "Should be able to interpret valid game state");
        }

        @Test
        @DisplayName("Should NOT interpret invalid game state")
        void testCannotInterpretInvalid() {
            when(gameState.isValid()).thenReturn(false);

            boolean canInterpret = strategy.canInterpret(gameState);
            assertFalse(canInterpret, "Should NOT interpret invalid game state");
        }
    }

    @Nested
    @DisplayName("Result Properties")
    class ResultProperties {

        @Test
        @DisplayName("Result should contain all expected information")
        void testResultCompleteness() {
            setupOverworldSurfaceGameState(false, 30, 5);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);

            assertNotNull(result);
            assertNotNull(result.getDepthCategory());
            assertNotNull(result.getPrimaryReason());
            assertTrue(result.getConfidence() >= 0.0 && result.getConfidence() <= 1.0,
                    "Confidence should be between 0 and 1");
            assertEquals(30, result.getYLevel());
            assertEquals(5, result.getLightLevel());
            assertFalse(result.canSeeSky());
        }

        @Test
        @DisplayName("Result toString should be informative")
        void testResultToString() {
            setupOverworldSurfaceGameState(false, 30, 5);

            UndergroundDetectionResult result = strategy.interpretContext(gameState);
            String toString = result.toString();

            assertNotNull(toString);
            assertTrue(toString.contains("underground"));
            assertTrue(toString.contains("confidence"));
        }
    }
}
