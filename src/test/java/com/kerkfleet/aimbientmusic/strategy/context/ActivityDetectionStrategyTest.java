package com.kerkfleet.aimbientmusic.strategy.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.HashSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;
import com.kerkfleet.aimbientmusic.strategy.validation.StrategyConfiguration;

/**
 * Test class for ActivityDetectionStrategy.
 * 
 * Tests the enhanced activity detection capabilities with various
 * game state scenarios to ensure accurate activity identification.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
class ActivityDetectionStrategyTest {

    @Mock
    private IGameState gameState;

    private ActivityDetectionStrategy strategy;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        strategy = new ActivityDetectionStrategy();

        // Set up default mock behavior
        when(gameState.isValid()).thenReturn(true);
        when(gameState.getStateHash()).thenReturn(12345);
        when(gameState.getYLevel()).thenReturn(64);
        when(gameState.getSeaLevel()).thenReturn(63);
        when(gameState.canSeeSky()).thenReturn(true);
        when(gameState.getLightLevel()).thenReturn(15);
        when(gameState.getMovementSpeed()).thenReturn(0.0);
        when(gameState.getBiomeTags()).thenReturn(new HashSet<>());
        when(gameState.getNearbyStructures()).thenReturn(Arrays.asList());
        when(gameState.getNearbyHostileMobCount()).thenReturn(0);
        when(gameState.getNearbyPassiveMobCount()).thenReturn(0);
        when(gameState.getArmorItems()).thenReturn(Arrays.asList());
        when(gameState.isSprinting()).thenReturn(false);
        when(gameState.isSneaking()).thenReturn(false);
        when(gameState.isSwimming()).thenReturn(false);
        when(gameState.isFlying()).thenReturn(false);
        when(gameState.isRiding()).thenReturn(false);
        when(gameState.getMainHandItem()).thenReturn(null);
        when(gameState.getOffHandItem()).thenReturn(null);
    }

    @Test
    void testMiningDetection() {
        // Setup mining scenario
        when(gameState.getMainHandItem()).thenReturn("minecraft:iron_pickaxe");
        when(gameState.getYLevel()).thenReturn(32); // Underground
        when(gameState.canSeeSky()).thenReturn(false);
        when(gameState.getLightLevel()).thenReturn(5);

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_MINING, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Mining should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("holding pickaxe"));
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("underground"));
    }

    @Test
    void testFishingDetection() {
        // Setup fishing scenario
        when(gameState.getMainHandItem()).thenReturn("minecraft:fishing_rod");
        when(gameState.getBiomeTags()).thenReturn(new HashSet<>(Arrays.asList("minecraft:is_river")));
        when(gameState.getYLevel()).thenReturn(63); // Near sea level

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_FISHING, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Fishing should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("holding fishing rod"));
    }

    @Test
    void testBuildingDetection() {
        // Setup building scenario
        when(gameState.isSneaking()).thenReturn(true);
        when(gameState.getMainHandItem()).thenReturn("minecraft:stone_bricks");
        when(gameState.canSeeSky()).thenReturn(true);

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_BUILDING, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Building should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("sneaking (careful placement)"));
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("holding building block"));
    }

    @Test
    void testFarmingDetection() {
        // Setup farming scenario
        when(gameState.getMainHandItem()).thenReturn("minecraft:iron_hoe");
        when(gameState.getBiomeTags()).thenReturn(new HashSet<>(Arrays.asList("minecraft:is_plains")));
        when(gameState.canSeeSky()).thenReturn(true);

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_FARMING, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Farming should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("holding hoe"));
    }

    @Test
    void testExploringDetection() {
        // Setup exploring scenario
        when(gameState.isSprinting()).thenReturn(true);
        when(gameState.getMovementSpeed()).thenReturn(0.2);
        when(gameState.getMainHandItem()).thenReturn("minecraft:map");
        when(gameState.canSeeSky()).thenReturn(true);

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_EXPLORING, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Exploring should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("sprinting"));
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("holding map"));
    }

    @Test
    void testSwimmingDetection() {
        // Setup swimming scenario
        when(gameState.isSwimming()).thenReturn(true);
        when(gameState.getBiomeTags()).thenReturn(new HashSet<>(Arrays.asList("minecraft:is_ocean")));

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_SWIMMING, result.getActivity());
        assertTrue(result.getConfidence() > 0.7, "Swimming should have very high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("swimming state"));
    }

    @Test
    void testFlyingDetection() {
        // Setup flying scenario
        when(gameState.isFlying()).thenReturn(true);
        when(gameState.getYLevel()).thenReturn(100); // High altitude

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_FLYING, result.getActivity());
        assertTrue(result.getConfidence() > 0.6, "Flying should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("flying state"));
    }

    @Test
    void testTradingDetection() {
        // Setup trading scenario
        when(gameState.getNearbyStructures()).thenReturn(Arrays.asList("minecraft:village"));
        when(gameState.getDistanceToNearestStructure()).thenReturn(5.0); // Close to village
        when(gameState.getNearbyPassiveMobCount()).thenReturn(3);

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_TRADING, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Trading should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("in village"));
    }

    @Test
    void testCavingDetection() {
        // Setup caving scenario
        when(gameState.canSeeSky()).thenReturn(false);
        when(gameState.getYLevel()).thenReturn(32);
        when(gameState.getLightLevel()).thenReturn(3);
        when(gameState.getMainHandItem()).thenReturn("minecraft:torch");

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_CAVING, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Caving should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("underground exploring"));
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("very dark environment"));
    }

    @Test
    void testRidingDetection() {
        // Setup riding scenario
        when(gameState.isRiding()).thenReturn(true);
        when(gameState.getMovementSpeed()).thenReturn(0.2); // Moving fast

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_RIDING, result.getActivity());
        assertTrue(result.getConfidence() > 0.7, "Riding should have very high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("riding vehicle/mount"));
    }

    @Test
    void testGlidingDetection() {
        // Setup gliding scenario
        when(gameState.getArmorItems()).thenReturn(Arrays.asList("", "", "", "minecraft:elytra"));
        when(gameState.getYLevel()).thenReturn(100); // High altitude
        when(gameState.getMovementSpeed()).thenReturn(0.15); // Moving fast enough

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_GLIDING, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Gliding should have high confidence");
        assertTrue(Arrays.asList(result.getSupportingEvidence()).contains("wearing elytra"));
    }

    @Test
    void testIdleDetection() {
        // Setup idle scenario - no special states or equipment
        when(gameState.getMovementSpeed()).thenReturn(0.0);
        when(gameState.getMainHandItem()).thenReturn(null);
        when(gameState.isSprinting()).thenReturn(false);
        when(gameState.isSneaking()).thenReturn(false);
        when(gameState.isSwimming()).thenReturn(false);
        when(gameState.isFlying()).thenReturn(false);

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        assertEquals(ActivityDetectionStrategy.ACTIVITY_IDLE, result.getActivity());
        assertTrue(result.getConfidence() > 0.5, "Idle should have reasonable confidence");
    }

    @Test
    void testConflictingEvidence() {
        // Setup conflicting scenario - mining but swimming
        when(gameState.getMainHandItem()).thenReturn("minecraft:iron_pickaxe");
        when(gameState.getYLevel()).thenReturn(32);
        when(gameState.canSeeSky()).thenReturn(false);
        when(gameState.isSwimming()).thenReturn(true); // Conflicting!

        ActivityDetectionResult result = strategy.detectActivity(gameState);

        // Should detect swimming as it has higher confidence
        assertEquals(ActivityDetectionStrategy.ACTIVITY_SWIMMING, result.getActivity());
        // Swimming should be detected, not mining, because swimming has higher
        // confidence
    }

    @Test
    void testSupportedActivities() {
        String[] supported = strategy.getSupportedActivities();

        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_MINING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_FISHING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_BUILDING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_FARMING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_EXPLORING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_SWIMMING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_FLYING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_TRADING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_CAVING));
        assertTrue(Arrays.asList(supported).contains(ActivityDetectionStrategy.ACTIVITY_IDLE));
    }

    @Test
    void testCanDetectActivity() {
        assertTrue(strategy.canDetectActivity(ActivityDetectionStrategy.ACTIVITY_MINING));
        assertTrue(strategy.canDetectActivity(ActivityDetectionStrategy.ACTIVITY_FISHING));
        assertTrue(strategy.canDetectActivity(ActivityDetectionStrategy.ACTIVITY_BUILDING));
        assertFalse(strategy.canDetectActivity("invalid_activity"));
    }

    @Test
    void testCanInterpret() {
        assertTrue(strategy.canInterpret(gameState));

        when(gameState.isValid()).thenReturn(false);
        assertFalse(strategy.canInterpret(gameState));

        assertFalse(strategy.canInterpret(null));
    }

    @Test
    void testGetConfiguration() {
        StrategyConfiguration config = strategy.getConfiguration();
        assertNotNull(config);
        assertEquals("ActivityDetectionStrategy", config.getName());
        assertNotNull(config.getDescription());
        assertTrue(config.getDescription().contains("Multi-factor activity detection"));
    }
}
