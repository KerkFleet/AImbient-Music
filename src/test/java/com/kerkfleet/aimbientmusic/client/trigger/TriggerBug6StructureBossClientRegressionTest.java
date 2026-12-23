package com.kerkfleet.aimbientmusic.client.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.gather.BossPresence;
import com.kerkfleet.aimbientmusic.client.gather.HostileProximity;
import com.kerkfleet.aimbientmusic.client.gather.NearbyStructureScan;
import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;

/**
 * Client half of trigger bug 6: combat, boss, and structure signals must be
 * client-safe and must not rely on {@code Mob.getTarget()} or client structure
 * starts for correctness.
 */
class TriggerBug6StructureBossClientRegressionTest {

    @Test
    @DisplayName("Hostile proximity counts nearby hostiles without targeting AI")
    void hostileProximityDoesNotUseTargeting() {
        HostileProximity.Result result = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 12.0),
                new HostileProximity.Sample(false, 3.0),
                new HostileProximity.Sample(true, 20.0)));

        assertEquals(2, result.count());
        assertEquals(12.0, result.nearestDistance());
    }

    @Test
    @DisplayName("Boss signal is a visible bar or a nearby dragon, wither, or warden")
    void bossSignalUsesBarOrNearbyBossEntity() {
        assertTrue(BossPresence.signalPresent(true, false));
        assertTrue(BossPresence.nearbyBossEntity("minecraft:warden", 10.0, 32.0));
        assertTrue(BossPresence.nearbyBossEntity("minecraft:ender_dragon", 8.0, 32.0));
        assertTrue(BossPresence.nearbyBossEntity("minecraft:wither", 8.0, 32.0));
        assertFalse(BossPresence.nearbyBossEntity("minecraft:zombie", 4.0, 32.0));
        assertFalse(BossPresence.signalPresent(false, false));
    }

    @Test
    @DisplayName("Missing client structure data is unavailable, not an empty nearby scan")
    void missingClientStructureDataIsUnavailable() {
        assertFalse(NearbyStructureScan.structureDataAvailable(false));
        assertTrue(NearbyStructureScan.structureDataAvailable(true));
    }

    @Test
    @DisplayName("Adapter snapshot carries origin-keyed structures and client-safe combat/boss flags")
    void adapterSnapshotUsesClientSafeCombatBossAndStructures() {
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
                6000L,
                false,
                false,
                0.8f,
                "exploring",
                false,
                false,
                20.0f,
                -1L,
                -1L,
                1,
                9.0,
                true,
                true,
                List.of(new StructureSighting("minecraft:village_plains", 6, 2)),
                true,
                false,
                true));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(Instant.parse("2026-12-20T08:00:00Z"), ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertTrue(snapshot.hostileWithin(16.0));
        assertTrue(snapshot.bossSignalPresent());
        assertEquals("minecraft:village_plains@6,2", snapshot.structures().get(0).locationKey());
    }

    @Test
    @DisplayName("Gatherer combat, boss, and structure correctness paths avoid unsafe client APIs")
    void gathererCorrectnessPathsAvoidUnsafeClientApis() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));
        String collector = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/StructureSightingCollector.java"));

        assertFalse(gatherer.contains(".getTarget("));
        assertFalse(gatherer.contains("getAllStarts("));
        assertTrue(gatherer.contains("HostileProximity"));
        assertTrue(gatherer.contains("BossPresence"));
        assertTrue(gatherer.contains("BossBarVisibility"));
        assertTrue(collector.contains("getSingleplayerServer"));
        assertTrue(collector.contains("structureDataAvailable"));
        assertTrue(collector.contains("originChunk"));
        assertFalse(collector.contains("clientChunkExposedStart"));
        assertTrue(gatherer.contains("LiveCombatTargeting.targetingCount"));
        assertTrue(gatherer.contains("ClientCombatMemory"));
        assertTrue(gatherer.contains("getLastDamageSource()"));
    }

    @Test
    @DisplayName("Wired client tick uses the client-safe adapter")
    void wiredClientPathUsesClientSafeAdapter() throws Exception {
        String events = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java"));
        String adapter = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/trigger/ClientContextAdapter.java"));

        assertTrue(events.contains("ClientContextAdapter"));
        assertTrue(events.contains("MinecraftClientContextSource"));
        assertTrue(events.contains("systemManager.onTick"));
        assertFalse(events.contains(".getTarget("));
        assertFalse(events.contains("getAllStarts("));
        assertFalse(adapter.contains(".getTarget("));
        assertTrue(adapter.contains("@OnlyIn(Dist.CLIENT)"));
    }
}
