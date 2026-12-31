package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.client.trigger.MinecraftClientContextSource;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Gatherer wiring for synced aggro reads, fallback radius, and spectator activity.
 */
class AggroGathererWiringTest {

    @Test
    @DisplayName("Gatherer reads synced aggro signals without Mixins, reflection, or getTarget")
    void gathererReadsSyncedSignalsWithoutMixinOrReflection() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));
        String reader = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/ClientAggroReader.java"));
        String transformer = Files.readString(Path.of(
                "src/main/resources/META-INF/accesstransformer.cfg"));

        assertTrue(reader.contains("isAggressive()"));
        assertTrue(reader.contains("getSwellDir()"));
        assertTrue(reader.contains("isCreepy()"));
        assertTrue(reader.contains("isCharging()"));
        assertTrue(reader.contains("isOnFire()"));
        assertTrue(reader.contains("getActiveAttackTarget()"));
        assertTrue(reader.contains("DATA_PEEK_ID"));
        assertTrue(reader.contains("getLastDamageSource()"));
        assertTrue(transformer.contains("DATA_PEEK_ID"));
        assertTrue(transformer.contains("Shulker"));
        assertTrue(gatherer.contains("ClientNearbyMobScan.fallbackSamples"));
        assertTrue(gatherer.contains("NeutralMobTable")
                || reader.contains("NeutralMobTable"));
        assertTrue(gatherer.contains("isSpectator()"));
        assertTrue(gatherer.contains("getDifficulty()"));
        assertTrue(reader.contains("DefaultAttributes"));
        assertTrue(reader.contains("getBaseValue"));
        assertFalse(reader.contains("getArmorValue()"));
        assertFalse(reader.contains("getMaxHealth()"));
        assertFalse(reader.contains(".getHealth()"));
        assertTrue(gatherer.contains("recentMobDamageHp"));
        assertFalse(gatherer.contains(".getTarget("));
        assertFalse(reader.contains(".getTarget("));
        assertFalse(reader.contains("setAccessible"));
        assertFalse(reader.contains("Class.forName"));
        assertFalse(gatherer.contains("Mixin"));
    }

    @Test
    @DisplayName("Spectator gatherer state sets activity spectator")
    void spectatorGathererSetsActivitySpectator() {
        IGameState state = idleState();
        when(state.isSpectator()).thenReturn(true);
        MinecraftGameStateGatherer gatherer = mock(MinecraftGameStateGatherer.class);
        when(gatherer.isStateAvailable()).thenReturn(true);
        when(gatherer.gatherState()).thenReturn(state);
        when(gatherer.getLastStructureSightings()).thenReturn(List.of());
        MinecraftClientContextSource source = new MinecraftClientContextSource(
                gatherer, mock(IConfigurationManager.class));

        assertEquals("spectator", source.read().activity());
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
}
