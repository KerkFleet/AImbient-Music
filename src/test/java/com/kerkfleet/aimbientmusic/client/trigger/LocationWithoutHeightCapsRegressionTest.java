package com.kerkfleet.aimbientmusic.client.trigger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Location and flag evaluation must succeed outside vanilla Y -64..320.
 */
class LocationWithoutHeightCapsRegressionTest {

    private static final int MODDED_MIN_BUILD_HEIGHT = -512;
    private static final Instant NOW = Instant.parse("2026-12-20T08:00:00Z");

    @ParameterizedTest
    @ValueSource(ints = {400, 1000, -200, MODDED_MIN_BUILD_HEIGHT})
    @DisplayName("Location and flag evaluation succeeds at tall and deep Y values")
    void locationAndFlagsEvaluateOutsideVanillaHeight(int y) {
        ContextSnapshot snapshot = assertDoesNotThrow(() -> snapshotAt(y));

        assertTrue(isValidEnvironment(snapshot.environment()), "Y=" + y);
        assertEqualsUnderground(snapshot);
        boolean highAltitude = snapshot.highAltitude();
        boolean sheltered = snapshot.sheltered();
        boolean deepUnderground = snapshot.deepUnderground();
        if (y >= 63 + 64) {
            assertTrue(highAltitude, "Y=" + y);
        } else {
            assertFalse(highAltitude, "Y=" + y);
        }
        assertFalse(sheltered && snapshot.underground());
        assertFalse(deepUnderground && !snapshot.underground());
    }

    @Test
    @DisplayName("Minecraft client context source no longer calls UndergroundDetectionStrategy")
    void minecraftSourceDoesNotCallUndergroundDetectionStrategy() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/trigger/MinecraftClientContextSource.java"));

        assertFalse(source.contains("UndergroundDetectionStrategy"));
        assertTrue(source.contains("LocationClassifier.classify("));
        assertTrue(source.contains("getSeaLevel()") || source.contains("LocationClassifier"));
        assertFalse(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/strategy/context/"
                        + "UndergroundDetectionStrategy.java")));
    }

    private static ContextSnapshot snapshotAt(int y) {
        IGameState state = surfaceState(y);
        MinecraftGameStateGatherer gatherer = mock(MinecraftGameStateGatherer.class);
        when(gatherer.isStateAvailable()).thenReturn(true);
        when(gatherer.gatherState()).thenReturn(state);
        when(gatherer.getLastStructureSightings()).thenReturn(List.of());
        MinecraftClientContextSource source = new MinecraftClientContextSource(
                gatherer, mock(IConfigurationManager.class));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));
        return adapter.capture().orElseThrow();
    }

    private static IGameState surfaceState(int y) {
        IGameState state = mock(IGameState.class);
        when(state.isValid()).thenReturn(true);
        when(state.getDimensionId()).thenReturn("modded:tall_world");
        when(state.getBiomeId()).thenReturn("minecraft:plains");
        when(state.getBiomeTags()).thenReturn(Set.of("minecraft:is_overworld"));
        when(state.getYLevel()).thenReturn(y);
        when(state.getSeaLevel()).thenReturn(63);
        when(state.getMinBuildHeight()).thenReturn(MODDED_MIN_BUILD_HEIGHT);
        when(state.getSkyLight()).thenReturn(15);
        when(state.getLightLevel()).thenReturn(15);
        when(state.canSeeSky()).thenReturn(true);
        when(state.isEyesInWater()).thenReturn(false);
        when(state.hasCeiling()).thenReturn(false);
        when(state.getGameTime()).thenReturn(6000L);
        when(state.isRaining()).thenReturn(false);
        when(state.isThundering()).thenReturn(false);
        when(state.getBiomeTemperature()).thenReturn(0.8f);
        when(state.getBiomePrecipitation()).thenReturn("none");
        when(state.isElytraFlying()).thenReturn(false);
        when(state.isFlying()).thenReturn(false);
        when(state.isSailing()).thenReturn(false);
        when(state.isRiding()).thenReturn(false);
        when(state.isSwimming()).thenReturn(false);
        when(state.isFishing()).thenReturn(false);
        when(state.isSleeping()).thenReturn(false);
        when(state.isSprinting()).thenReturn(false);
        when(state.getMovementSpeed()).thenReturn(0.0);
        when(state.getHealth()).thenReturn(20.0f);
        when(state.getMaxHealth()).thenReturn(20.0f);
        when(state.getTimeSinceLastDamage()).thenReturn(-1L);
        when(state.getTimeSinceLastAttack()).thenReturn(-1L);
        when(state.getTimeSinceLastCombatDamage()).thenReturn(-1L);
        when(state.getNearbyHostileMobCount()).thenReturn(0);
        when(state.getDistanceToNearestHostile()).thenReturn(-1.0);
        when(state.isBossBarVisible()).thenReturn(false);
        when(state.getNearbyBossEntities()).thenReturn(List.of());
        when(state.isStructureDataAvailable()).thenReturn(false);
        when(state.isPaused()).thenReturn(false);
        return state;
    }

    private static boolean isValidEnvironment(String environment) {
        return ContextFingerprint.ENVIRONMENT_SURFACE.equals(environment)
                || ContextFingerprint.ENVIRONMENT_CAVE.equals(environment)
                || ContextFingerprint.ENVIRONMENT_UNDERWATER.equals(environment);
    }

    private static void assertEqualsUnderground(ContextSnapshot snapshot) {
        boolean cave = ContextFingerprint.ENVIRONMENT_CAVE.equals(snapshot.environment());
        if (cave != snapshot.underground()) {
            throw new AssertionError("underground must equal environment == CAVE");
        }
    }
}
