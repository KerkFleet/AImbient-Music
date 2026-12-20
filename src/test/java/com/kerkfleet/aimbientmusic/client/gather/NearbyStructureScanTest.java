package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NearbyStructureScanTest {

    @Test
    @DisplayName("The client scan is smaller than the old 289-chunk walk")
    void scanIsSmallerThanTheLegacyRadius() {
        int current = NearbyStructureScan.chunkCount(NearbyStructureScan.CHUNK_RADIUS);
        int legacy = NearbyStructureScan.chunkCount(NearbyStructureScan.LEGACY_CHUNK_RADIUS);

        assertEquals(25, current);
        assertEquals(289, legacy);
        assertTrue(current < legacy);
    }

    @Test
    @DisplayName("Distinct structure ids stay distinct and the nearest is first")
    void nearestRegistryIdWins() {
        List<String> ids = NearbyStructureScan.nearestFirst(List.of(
                new NearbyStructureScan.Sighting("minecraft:ancient_city", 40.0),
                new NearbyStructureScan.Sighting("minecraft:village_plains", 12.0),
                new NearbyStructureScan.Sighting("minecraft:village_plains", 30.0)));

        assertEquals(List.of("minecraft:village_plains", "minecraft:ancient_city"), ids);
        assertNotEquals("minecraft:jigsaw", ids.get(0));
        assertNotEquals(ids.get(0), ids.get(1));
    }

    @Test
    @DisplayName("Equal distances break ties by structure id, then origin chunk")
    void nearestFirstBreaksTiesByIdThenOriginChunk() {
        List<String> byId = NearbyStructureScan.nearestFirst(List.of(
                new NearbyStructureScan.Sighting("minecraft:village_plains", 20.0, 1, 1),
                new NearbyStructureScan.Sighting("minecraft:ancient_city", 20.0, 9, 9)));
        List<String> byOrigin = NearbyStructureScan.nearestFirst(List.of(
                new NearbyStructureScan.Sighting("minecraft:shipwreck", 16.0, 8, 1),
                new NearbyStructureScan.Sighting("minecraft:shipwreck", 16.0, 2, 4)));

        assertEquals(List.of("minecraft:ancient_city", "minecraft:village_plains"), byId);
        assertEquals(List.of("minecraft:shipwreck"), byOrigin);
    }

    @Test
    @DisplayName("Standing inside a structure counts even when the center is farther away")
    void insideCountsAsNearby() {
        assertTrue(NearbyStructureScan.countsAsNearby(true, 200.0));
        assertFalse(NearbyStructureScan.countsAsNearby(false, 200.0));
        assertTrue(NearbyStructureScan.countsAsNearby(false, 48.0));
    }

    @Test
    @DisplayName("The gatherer asks the structure registry and does not use the shared type")
    void gathererDoesNotUseStructureType() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));
        String collector = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/StructureSightingCollector.java"));

        assertTrue(collector.contains("Registries.STRUCTURE"));
        assertFalse(gatherer.contains("STRUCTURE_TYPE"));
        assertFalse(collector.contains("STRUCTURE_TYPE"));
        assertFalse(gatherer.contains("structure.type()"));
        assertFalse(collector.contains("structure.type()"));
        assertTrue(collector.contains("getChunkNow"));
        assertTrue(gatherer.contains("StructureSightingCollector"));
        assertFalse(gatherer.contains("getAllStarts("));
        assertFalse(gatherer.contains(".getTarget("));
    }

    @Test
    @DisplayName("Sightings keep the structure start origin chunk")
    void sightingKeepsOriginChunk() {
        NearbyStructureScan.Sighting sighting =
                new NearbyStructureScan.Sighting("minecraft:village_plains", 12.0, 3, 8);

        assertEquals(3, sighting.originChunkX());
        assertEquals(8, sighting.originChunkZ());
    }

    @Test
    @DisplayName("Structure data is unavailable when neither server nor client starts are present")
    void structureDataUnavailableWithoutStarts() {
        assertFalse(NearbyStructureScan.structureDataAvailable(false));
        assertTrue(NearbyStructureScan.structureDataAvailable(true));
    }
}
