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
    @DisplayName("Standing inside a structure counts even when the center is farther away")
    void insideCountsAsNearby() {
        assertTrue(NearbyStructureScan.countsAsNearby(true, 200.0));
        assertFalse(NearbyStructureScan.countsAsNearby(false, 200.0));
        assertTrue(NearbyStructureScan.countsAsNearby(false, 48.0));
    }

    @Test
    @DisplayName("The gatherer asks the structure registry and does not use the shared type")
    void gathererDoesNotUseStructureType() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));

        assertTrue(source.contains("Registries.STRUCTURE"));
        assertFalse(source.contains("STRUCTURE_TYPE"));
        assertFalse(source.contains("structure.type()"));
        assertTrue(source.contains("getChunkNow"));
    }
}
