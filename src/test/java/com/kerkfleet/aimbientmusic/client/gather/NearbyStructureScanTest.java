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

    private static final int START_MIN = 0;
    private static final int START_MAX = 40;
    private static final int PIECE_MIN = 16;
    private static final int PIECE_MAX = 24;
    private static final int CENTER = 20;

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
    @DisplayName("Standing inside a piece box counts the structure")
    void insidePieceCounts() {
        boolean insideStart = startContains(CENTER, 12, CENTER);
        boolean insidePiece = pieceContains(CENTER, 12, CENTER);

        assertTrue(insideStart);
        assertTrue(insidePiece);
        assertTrue(NearbyStructureScan.countsAsInside(insideStart, insidePiece));
    }

    @Test
    @DisplayName("Inside the start box but outside every piece does not count")
    void insideStartOutsideEveryPieceDoesNotCount() {
        boolean insideStart = startContains(4, 12, 4);
        boolean insidePiece = pieceContains(4, 12, 4);

        assertTrue(insideStart);
        assertFalse(insidePiece);
        assertFalse(NearbyStructureScan.countsAsInside(insideStart, insidePiece));
    }

    @Test
    @DisplayName("Ten to forty-eight blocks from the center outside the boxes does not count")
    void tenToFortyEightBlocksFromCenterOutsideDoesNotCount() {
        int x = CENTER + 30;
        boolean insideStart = startContains(x, 12, CENTER);
        boolean insidePiece = pieceContains(x, 12, CENTER);
        double distanceToCenter = Math.abs(x - CENTER);

        assertTrue(distanceToCenter >= 10.0 && distanceToCenter <= 48.0);
        assertFalse(insideStart);
        assertFalse(insidePiece);
        assertFalse(NearbyStructureScan.countsAsInside(insideStart, insidePiece));
        assertFalse(NearbyStructureScan.countsAsInside(false, true));
    }

    @Test
    @DisplayName("Standing inside a structure counts only when a piece box also contains the player")
    void insideCountsAsNearby() {
        assertTrue(NearbyStructureScan.countsAsInside(true, true));
        assertFalse(NearbyStructureScan.countsAsInside(true, false));
        assertFalse(NearbyStructureScan.countsAsInside(false, false));
        assertFalse(NearbyStructureScan.countsAsInside(false, true));
    }

    @Test
    @DisplayName("The gatherer asks the structure registry and does not use the shared type")
    void gathererDoesNotUseStructureType() throws Exception {
        String gatherer = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/MinecraftGameStateGatherer.java"));
        String collector = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/StructureSightingCollector.java"));
        String scan = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/NearbyStructureScan.java"));

        assertTrue(collector.contains("Registries.STRUCTURE"));
        assertFalse(gatherer.contains("STRUCTURE_TYPE"));
        assertFalse(collector.contains("STRUCTURE_TYPE"));
        assertFalse(gatherer.contains("structure.type()"));
        assertFalse(collector.contains("structure.type()"));
        assertTrue(collector.contains("getChunkNow"));
        assertTrue(gatherer.contains("StructureSightingCollector"));
        assertFalse(gatherer.contains("getAllStarts("));
        assertFalse(gatherer.contains(".getTarget("));
        assertTrue(collector.contains("countsAsInside"));
        assertTrue(collector.contains("getPieces()"));
        assertFalse(collector.contains("NEARBY_BLOCKS"));
        assertFalse(scan.contains("NEARBY_BLOCKS"));
        assertFalse(collector.contains("countsAsNearby"));
        assertFalse(scan.contains("countsAsNearby"));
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

    private static boolean startContains(int x, int y, int z) {
        return NearbyStructureScan.boxContains(
                START_MIN, 0, START_MIN, START_MAX, 40, START_MAX, x, y, z);
    }

    private static boolean pieceContains(int x, int y, int z) {
        return NearbyStructureScan.boxContains(
                PIECE_MIN, 8, PIECE_MIN, PIECE_MAX, 16, PIECE_MAX, x, y, z);
    }
}
