package com.kerkfleet.aimbientmusic.client.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.MinecraftGameStateGatherer;
import com.kerkfleet.aimbientmusic.client.gather.NearbyStructureScan;
import com.kerkfleet.aimbientmusic.client.gather.SnapshotLabels;
import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;
import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Snapshot construction from fake client-safe observations.
 */
class ClientContextAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-20T08:00:00Z");

    @Test
    @DisplayName("Snapshot includes pause, Elytra, boss-bar, hostile proximity, and structure origin")
    void snapshotIncludesRequiredClientSafeSignals() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(observation(
                true,
                true,
                true,
                2,
                7.5,
                List.of(new StructureSighting("minecraft:village_plains", 4, 9)),
                true,
                true));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertTrue(snapshot.paused());
        assertTrue(snapshot.elytraFlying());
        assertTrue(snapshot.bossBarVisible());
        assertEquals(2, snapshot.nearbyHostileCount());
        assertEquals(7.5, snapshot.nearestHostileDistance());
        assertEquals(0, snapshot.visibleHostileCountWithin12());
        assertEquals(1, snapshot.structures().size());
        assertEquals("minecraft:village_plains", snapshot.structures().get(0).structureId());
        assertEquals(4, snapshot.structures().get(0).originChunkX());
        assertEquals(9, snapshot.structures().get(0).originChunkZ());
        assertEquals("minecraft:village_plains@4,9", snapshot.structures().get(0).locationKey());
        assertEquals(20.0f, snapshot.maxHealth());
    }

    @Test
    @DisplayName("Adapter does not tick when the player or level is missing")
    void noPlayerOrLevelDoesNotTick() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(RawClientObservation.unavailable());
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        Optional<ContextSnapshot> snapshot = adapter.capture();

        assertTrue(snapshot.isEmpty());
    }

    @Test
    @DisplayName("Missing structure data reports empty sightings")
    void missingStructureDataReportsEmptySightings() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(observation(
                false,
                false,
                false,
                0,
                Double.POSITIVE_INFINITY,
                List.of(new StructureSighting("minecraft:village_plains", 1, 1)),
                false,
                false));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertFalse(snapshot.structureDataAvailable());
        assertTrue(snapshot.structures().isEmpty());
    }

    @Test
    @DisplayName("Two villagers mark near settlement even when structure data is missing")
    void villagersMarkSettlementWithoutStructureData() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(signalObservation(2, false, 20.0f, 20.0f, false, 300, false, false, 18000L, 0));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertFalse(snapshot.structureDataAvailable());
        assertTrue(snapshot.nearSettlement());
        assertEquals(Integer.valueOf(0), snapshot.moonPhase());
    }

    @Test
    @DisplayName("Day snapshots omit moon phase")
    void dayOmitsMoonPhase() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(signalObservation(0, false, 20.0f, 20.0f, false, 300, false, false, 6000L, 3));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertEquals("day", snapshot.timeOfDay());
        assertEquals(null, snapshot.moonPhase());
    }

    @Test
    @DisplayName("Low health marks danger without changing combat or boss flags")
    void dangerDoesNotChangeLaneSignals() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(signalObservation(0, false, 12.0f, 40.0f, false, 300, false, false, 6000L, 0));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertTrue(snapshot.inDanger());
        assertEquals("low_health", snapshot.dangerReason());
        assertFalse(snapshot.bossBarVisible());
        assertEquals(0, snapshot.nearbyHostileCount());
    }

    @Test
    @DisplayName("Damage ages become absolute timestamps on the injected clock")
    void damageTimestampsUseInjectedClock() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(new RawClientObservation(
                true,
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                1000L,
                false,
                false,
                0.8f,
                "exploring",
                false,
                false,
                18.0f,
                1_000L,
                500L,
                1,
                8.0,
                false,
                false,
                List.of(),
                true,
                false));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertEquals(NOW.toEpochMilli() - 1_000L, snapshot.lastDamageTakenMillis());
        assertEquals(NOW.toEpochMilli() - 500L, snapshot.lastDamageDealtMillis());
        assertEquals("day", snapshot.timeOfDay());
        assertEquals("clear", snapshot.weather());
    }

    @Test
    @DisplayName("Dry biome precipitation reports clear weather during rain or thunder")
    void dryBiomePrecipitationReportsClearDuringStorms() {
        FakeClientContextSource rainSource = new FakeClientContextSource();
        rainSource.setObservation(stormObservation(true, false, 0.8f, "none"));
        ClientContextAdapter rainAdapter = new ClientContextAdapter(
                rainSource, Clock.fixed(NOW, ZoneOffset.UTC));

        FakeClientContextSource thunderSource = new FakeClientContextSource();
        thunderSource.setObservation(stormObservation(true, true, 0.8f, "none"));
        ClientContextAdapter thunderAdapter = new ClientContextAdapter(
                thunderSource, Clock.fixed(NOW, ZoneOffset.UTC));

        assertEquals("clear", rainAdapter.capture().orElseThrow().weather());
        assertEquals("clear", thunderAdapter.capture().orElseThrow().weather());
    }

    @Test
    @DisplayName("Cold snow biome keeps snow in rain and thunderstorm in thunder")
    void coldSnowBiomeKeepsSnowAndThunderstorm() {
        FakeClientContextSource rainSource = new FakeClientContextSource();
        rainSource.setObservation(stormObservation(true, false, 0.0f, "snow"));
        ClientContextAdapter rainAdapter = new ClientContextAdapter(
                rainSource, Clock.fixed(NOW, ZoneOffset.UTC));

        FakeClientContextSource thunderSource = new FakeClientContextSource();
        thunderSource.setObservation(stormObservation(true, true, 0.0f, "snow"));
        ClientContextAdapter thunderAdapter = new ClientContextAdapter(
                thunderSource, Clock.fixed(NOW, ZoneOffset.UTC));

        assertEquals("snow", rainAdapter.capture().orElseThrow().weather());
        assertEquals("thunderstorm", thunderAdapter.capture().orElseThrow().weather());
    }

    @Test
    @DisplayName("Snapshot activity equals the ordered helper output")
    void snapshotActivityEqualsOrderedHelperOutput() {
        IGameState state = idleSurfaceState();
        when(state.isSailing()).thenReturn(true);
        when(state.isRiding()).thenReturn(true);
        when(state.getMainHandItem()).thenReturn("minecraft:iron_pickaxe");

        String helper = SnapshotLabels.activity(
                state.isElytraFlying(),
                state.isFlying(),
                state.isSailing(),
                "",
                state.isSwimming(),
                state.isFishing(),
                state.isSleeping(),
                false,
                false,
                false,
                state.isSprinting(),
                state.getMovementSpeed());
        ContextSnapshot snapshot = snapshotFrom(state);

        assertEquals("sailing", helper);
        assertEquals(helper, snapshot.activity());
    }

    @Test
    @DisplayName("Held pickaxe, blocks, or fishing rod without a bobber do not change snapshot activity")
    void heldItemsDoNotChangeSnapshotActivity() {
        IGameState pickaxe = idleSurfaceState();
        when(pickaxe.getMainHandItem()).thenReturn("minecraft:iron_pickaxe");
        IGameState blocks = idleSurfaceState();
        when(blocks.getMainHandItem()).thenReturn("minecraft:oak_planks");
        IGameState rod = idleSurfaceState();
        when(rod.getMainHandItem()).thenReturn("minecraft:fishing_rod");
        when(rod.isFishing()).thenReturn(false);

        assertEquals("idle", snapshotFrom(pickaxe).activity());
        assertEquals("idle", snapshotFrom(blocks).activity());
        assertEquals("idle", snapshotFrom(rod).activity());
        assertEquals(
                SnapshotLabels.activity(false, false, false, false, false, false, false, false, 0.0),
                snapshotFrom(rod).activity());
    }

    @Test
    @DisplayName("Client source copies structure distance onto the snapshot sighting")
    void clientSourceCopiesStructureDistance() {
        IGameState state = idleSurfaceState();
        when(state.isStructureDataAvailable()).thenReturn(true);
        MinecraftGameStateGatherer gatherer = mock(MinecraftGameStateGatherer.class);
        when(gatherer.isStateAvailable()).thenReturn(true);
        when(gatherer.gatherState()).thenReturn(state);
        when(gatherer.getLastStructureSightings()).thenReturn(List.of(
                new NearbyStructureScan.Sighting("minecraft:ancient_city", 40.0, 1, 1),
                new NearbyStructureScan.Sighting("minecraft:village_plains", 0.0, 4, 9)));
        MinecraftClientContextSource source = new MinecraftClientContextSource(
                gatherer, mock(IConfigurationManager.class));

        RawClientObservation observation = source.read();

        assertEquals(2, observation.structures().size());
        assertEquals(40.0, observation.structures().get(0).distance());
        assertEquals(0.0, observation.structures().get(1).distance());
        assertEquals("minecraft:village_plains", observation.structures().get(1).structureId());
    }

    @Test
    @DisplayName("Minecraft client context source no longer calls ActivityDetectionStrategy")
    void minecraftSourceDoesNotCallActivityDetectionStrategy() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/trigger/MinecraftClientContextSource.java"));

        assertFalse(source.contains("ActivityDetectionStrategy"));
        assertTrue(source.contains("SnapshotLabels.activity("));
        assertTrue(source.contains("@OnlyIn(Dist.CLIENT)"));
        assertFalse(source.contains("Mixin"));
        assertFalse(Files.exists(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/strategy/context/"
                        + "ActivityDetectionStrategy.java")));
    }

    @Test
    @DisplayName("Adapter source does not perform disk, HTTP, or decoding")
    void adapterDoesNotTouchDiskHttpOrDecoding() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/trigger/ClientContextAdapter.java"));

        assertFalse(source.contains("java.nio.file"));
        assertFalse(source.contains("java.io.File"));
        assertFalse(source.contains("HttpURLConnection"));
        assertFalse(source.contains("HttpClient"));
        assertFalse(source.contains("AudioSystem"));
        assertTrue(source.contains("@OnlyIn(Dist.CLIENT)"));
    }

    private static ContextSnapshot snapshotFrom(IGameState state) {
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

    private static IGameState idleSurfaceState() {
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
        return state;
    }

    private static RawClientObservation observation(
            boolean paused,
            boolean elytraFlying,
            boolean bossBarVisible,
            int hostileCount,
            double nearestHostile,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean nearbyBoss) {
        return new RawClientObservation(
                true,
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                6000L,
                false,
                false,
                0.8f,
                "exploring",
                elytraFlying,
                false,
                20.0f,
                -1L,
                -1L,
                hostileCount,
                nearestHostile,
                bossBarVisible,
                nearbyBoss,
                structures,
                structureDataAvailable,
                paused);
    }

    private static RawClientObservation signalObservation(
            int villagers,
            boolean raidActive,
            float health,
            float maxHealth,
            boolean eyesInWater,
            int airSupply,
            boolean onFire,
            boolean freezing,
            long gameTime,
            int moonPhase) {
        return new RawClientObservation(
                true,
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                gameTime,
                false,
                false,
                0.8f,
                "exploring",
                false,
                false,
                health,
                maxHealth,
                -1L,
                -1L,
                0,
                Double.POSITIVE_INFINITY,
                raidActive,
                false,
                List.of(),
                false,
                false,
                "SURFACE",
                "",
                "",
                false,
                false,
                false,
                villagers,
                raidActive,
                eyesInWater,
                airSupply,
                onFire,
                freezing,
                moonPhase,
                0);
    }

    private static RawClientObservation stormObservation(
            boolean raining,
            boolean thundering,
            float biomeTemperature,
            String biomePrecipitation) {
        return new RawClientObservation(
                true,
                "minecraft:overworld",
                "minecraft:desert",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                6000L,
                raining,
                thundering,
                biomeTemperature,
                "idle",
                false,
                false,
                20.0f,
                20.0f,
                -1L,
                -1L,
                0,
                Double.POSITIVE_INFINITY,
                false,
                false,
                List.of(),
                false,
                false,
                "SURFACE",
                "",
                biomePrecipitation,
                false,
                false,
                false);
    }
}
