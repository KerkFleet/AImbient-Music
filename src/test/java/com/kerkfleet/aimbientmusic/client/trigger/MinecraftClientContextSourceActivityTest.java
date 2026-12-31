package com.kerkfleet.aimbientmusic.client.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.client.gather.ActivityDetector;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Client source maps mounts and detector flags onto activity labels.
 */
class MinecraftClientContextSourceActivityTest {

    @Test
    @DisplayName("Source maps minecart, horse, strider, pig, and unknown mounts")
    void sourceMapsSplitMounts() {
        assertEquals("minecart", activityForVehicle("minecraft:minecart", false));
        assertEquals("horse", activityForVehicle("minecraft:donkey", false));
        assertEquals("strider", activityForVehicle("minecraft:strider", false));
        assertEquals("pig", activityForVehicle("minecraft:pig", false));
        assertEquals("riding", activityForVehicle("examplemod:airship", false));
    }

    @Test
    @DisplayName("Source keeps boats as sailing")
    void sourceKeepsBoatsSailing() {
        assertEquals("sailing", activityForVehicle("minecraft:boat", true));
        assertEquals("sailing", activityForVehicle("minecraft:chest_boat", true));
    }

    @Test
    @DisplayName("Source emits sustained sneaking, building, and mining from the detector")
    void sourceReadsDetectorFlags() {
        MutableMillis clock = new MutableMillis(0L);
        ActivityDetector detector = new ActivityDetector(clock::millis);
        IGameState state = idleState();
        when(state.isSneaking()).thenReturn(true);
        MinecraftClientContextSource source = sourceFor(state, detector);

        source.read();
        clock.advance(5_000L);
        assertEquals("sneaking", source.read().activity());

        detector.reset();
        when(state.isSneaking()).thenReturn(false);
        for (int i = 0; i < 5; i++) {
            detector.recordPlacement();
        }
        assertEquals("building", source.read().activity());

        detector.reset();
        for (int i = 0; i < 5; i++) {
            detector.recordBreak();
        }
        assertEquals("mining", source.read().activity());
    }

    private static String activityForVehicle(String vehicleTypeId, boolean sailing) {
        IGameState state = idleState();
        when(state.isRiding()).thenReturn(true);
        when(state.isSailing()).thenReturn(sailing);
        when(state.getVehicleTypeId()).thenReturn(vehicleTypeId);
        return sourceFor(state, new ActivityDetector(() -> 0L)).read().activity();
    }

    private static MinecraftClientContextSource sourceFor(IGameState state, ActivityDetector detector) {
        MinecraftGameStateGatherer gatherer = mock(MinecraftGameStateGatherer.class);
        when(gatherer.isStateAvailable()).thenReturn(true);
        when(gatherer.gatherState()).thenReturn(state);
        when(gatherer.getLastStructureSightings()).thenReturn(List.of());
        return new MinecraftClientContextSource(gatherer, mock(IConfigurationManager.class), detector);
    }

    private static IGameState idleState() {
        IGameState state = mock(IGameState.class);
        when(state.isValid()).thenReturn(true);
        when(state.getDimensionId()).thenReturn("minecraft:overworld");
        when(state.getBiomeId()).thenReturn("minecraft:plains");
        when(state.getBiomeTags()).thenReturn(Set.of("minecraft:is_overworld"));
        when(state.getYLevel()).thenReturn(64);
        when(state.getSeaLevel()).thenReturn(63);
        when(state.getSkyLight()).thenReturn(15);
        when(state.getLightLevel()).thenReturn(15);
        when(state.canSeeSky()).thenReturn(true);
        when(state.hasCeiling()).thenReturn(false);
        when(state.getGameTime()).thenReturn(6000L);
        when(state.isRaining()).thenReturn(false);
        when(state.isThundering()).thenReturn(false);
        when(state.getBiomeTemperature()).thenReturn(0.8f);
        when(state.getBiomePrecipitation()).thenReturn("rain");
        when(state.isElytraFlying()).thenReturn(false);
        when(state.isFlying()).thenReturn(false);
        when(state.isSailing()).thenReturn(false);
        when(state.isRiding()).thenReturn(false);
        when(state.isSwimming()).thenReturn(false);
        when(state.isFishing()).thenReturn(false);
        when(state.isSleeping()).thenReturn(false);
        when(state.isSneaking()).thenReturn(false);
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
        when(state.getMainHandItem()).thenReturn(null);
        when(state.getVehicleTypeId()).thenReturn("");
        when(state.isEyesInWater()).thenReturn(false);
        when(state.getMinBuildHeight()).thenReturn(-64);
        return state;
    }

    private static final class MutableMillis {
        private long millis;

        private MutableMillis(long startMillis) {
            this.millis = startMillis;
        }

        private long millis() {
            return millis;
        }

        private void advance(long deltaMillis) {
            millis += deltaMillis;
        }
    }
}
