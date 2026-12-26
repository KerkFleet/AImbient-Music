package com.kerkfleet.aimbientmusic.client.gather;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Collects nearby structure sightings with origin chunks.
 *
 * ClientLevel structure starts are not reliable, especially on vanilla
 * multiplayer. Single-player reads the integrated server level. When no
 * integrated server level is present, the scan reports empty sightings so
 * structure triggers can disable instead of firing falsely.
 */
@OnlyIn(Dist.CLIENT)
public final class StructureSightingCollector {

    private static final Logger LOGGER = LogManager.getLogger(StructureSightingCollector.class);

    private StructureSightingCollector() {
    }

    /**
     * Result of one structure scan.
     *
     * @param sightings               nearby sightings, empty when none or unavailable
     * @param structureDataAvailable  true when starts could be read
     */
    public record ScanResult(List<NearbyStructureScan.Sighting> sightings, boolean structureDataAvailable) {

        /**
         * Copies the sighting list.
         */
        public ScanResult {
            sightings = sightings == null ? List.of() : List.copyOf(sightings);
        }
    }

    /**
     * Empty result used when structure data cannot be trusted.
     *
     * @return unavailable scan
     */
    public static ScanResult unavailable() {
        return new ScanResult(List.of(), false);
    }

    /**
     * Scans already-loaded chunks around the player.
     *
     * @param minecraft  client instance
     * @param clientLevel client level
     * @param playerPos  player block position
     * @return sightings and availability
     */
    public static ScanResult scan(Minecraft minecraft, Level clientLevel, BlockPos playerPos) {
        if (minecraft == null || clientLevel == null || playerPos == null) {
            return unavailable();
        }
        try {
            ServerLevel serverLevel = integratedServerLevel(minecraft, clientLevel);
            if (!NearbyStructureScan.structureDataAvailable(serverLevel != null)) {
                return unavailable();
            }
            return new ScanResult(collect(serverLevel, playerPos), true);
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not scan structures: {}", failure.getMessage());
            return unavailable();
        }
    }

    private static ServerLevel integratedServerLevel(Minecraft minecraft, Level clientLevel) {
        var server = minecraft.getSingleplayerServer();
        if (server == null) {
            return null;
        }
        return server.getLevel(clientLevel.dimension());
    }

    private static List<NearbyStructureScan.Sighting> collect(Level level, BlockPos playerPos) {
        List<NearbyStructureScan.Sighting> sightings = new ArrayList<>();
        int originChunkX = playerPos.getX() >> 4;
        int originChunkZ = playerPos.getZ() >> 4;
        int radius = NearbyStructureScan.CHUNK_RADIUS;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                collectChunk(level, playerPos, originChunkX + dx, originChunkZ + dz, sightings);
            }
        }
        return sightings;
    }

    private static void collectChunk(
            Level level,
            BlockPos playerPos,
            int chunkX,
            int chunkZ,
            List<NearbyStructureScan.Sighting> sightings) {
        try {
            ChunkAccess chunk = loadedChunk(level, chunkX, chunkZ);
            if (chunk == null) {
                return;
            }
            for (Map.Entry<Structure, StructureStart> entry : chunk.getAllStarts().entrySet()) {
                StructureStart structureStart = entry.getValue();
                if (structureStart == null || !structureStart.isValid()
                        || structureStart.getPieces().isEmpty()) {
                    continue;
                }
                String structureId = structureRegistryId(level, entry.getKey());
                if (structureId == null) {
                    continue;
                }
                boolean insideStart = structureStart.getBoundingBox().isInside(playerPos);
                boolean insidePiece = insideStart && insideAnyPiece(structureStart, playerPos);
                if (!NearbyStructureScan.countsAsInside(insideStart, insidePiece)) {
                    continue;
                }
                sightings.add(new NearbyStructureScan.Sighting(
                        structureId,
                        0.0,
                        structureStart.getChunkPos().x,
                        structureStart.getChunkPos().z));
            }
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not read structures in chunk ({}, {}): {}",
                    chunkX, chunkZ, failure.getMessage());
        }
    }

    private static boolean insideAnyPiece(StructureStart structureStart, BlockPos playerPos) {
        for (StructurePiece piece : structureStart.getPieces()) {
            if (piece == null) {
                continue;
            }
            if (piece.getBoundingBox().isInside(playerPos)) {
                return true;
            }
        }
        return false;
    }

    private static ChunkAccess loadedChunk(Level level, int chunkX, int chunkZ) {
        ChunkAccess chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null || !chunk.getStatus().isOrAfter(ChunkStatus.STRUCTURE_STARTS)) {
            return null;
        }
        return chunk;
    }

    private static String structureRegistryId(Level level, Structure structure) {
        if (level == null || structure == null) {
            return null;
        }
        return level.registryAccess()
                .registry(Registries.STRUCTURE)
                .map(registry -> registry.getKey(structure))
                .map(ResourceLocation::toString)
                .orElse(null);
    }
}
