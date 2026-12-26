package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

class StructureSightingCollectorTest {

    @BeforeEach
    @AfterEach
    void resetCachedScan() {
        StructureSightingCollector.resetCachedScan();
    }

    @Test
    @DisplayName("Vanilla multiplayer with no integrated server reports empty sightings")
    void scanWithoutIntegratedServerReportsEmptySightings() {
        StructureSightingCollector.ScanResult missingMinecraft =
                StructureSightingCollector.scan(null, null, new BlockPos(0, 64, 0));
        StructureSightingCollector.ScanResult missingLevel =
                StructureSightingCollector.scan(null, null, null);

        assertFalse(missingMinecraft.structureDataAvailable());
        assertTrue(missingMinecraft.sightings().isEmpty());
        assertFalse(missingLevel.structureDataAvailable());
        assertTrue(missingLevel.sightings().isEmpty());
    }

    @Test
    @DisplayName("Unavailable helper matches the vanilla multiplayer scan result")
    void unavailableScanIsEmpty() {
        StructureSightingCollector.ScanResult result = StructureSightingCollector.unavailable();

        assertFalse(result.structureDataAvailable());
        assertTrue(result.sightings().isEmpty());
    }

    @Test
    @DisplayName("Collector does not fall back to client structure starts")
    void collectorDoesNotUseClientStructureStarts() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/StructureSightingCollector.java"));

        assertFalse(source.contains("clientChunkExposedStart"));
        assertFalse(source.contains("clientExposed"));
        assertTrue(source.contains("getSingleplayerServer"));
        assertTrue(source.contains("return unavailable()"));
        assertTrue(source.contains("CHUNK_RADIUS"));
        assertTrue(source.contains("countsAsInside"));
        assertTrue(source.contains("insideAnyPiece"));
        assertTrue(source.contains("getPieces()"));
        assertTrue(source.contains("server::execute"));
        assertTrue(source.contains("isSameThread"));
        assertFalse(source.contains("NEARBY_BLOCKS"));
        assertFalse(source.contains("countsAsNearby"));
        assertFalse(source.contains(".join("));
        assertFalse(source.contains("submit("));
    }

    @Test
    @DisplayName("No integrated server keeps structure data unavailable")
    void noIntegratedServerKeepsStructureDataUnavailable() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/StructureSightingCollector.java"));

        assertTrue(source.contains("getSingleplayerServer"));
        assertTrue(source.contains("structureDataAvailable(serverLevel != null)"));
        assertTrue(source.contains("resetCachedScan"));
        assertFalse(NearbyStructureScan.structureDataAvailable(false));
        StructureSightingCollector.ScanResult result =
                StructureSightingCollector.scan(null, null, new BlockPos(8, 70, 8));
        assertFalse(result.structureDataAvailable());
        assertTrue(result.sightings().isEmpty());
    }
}
