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
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Collects nearby structure sightings with origin chunks.
 *
 * ClientLevel structure starts are not reliable, especially on vanilla
 * multiplayer. Single-player reads the integrated server level. When no
 * trustworthy structure data is present, the scan reports unavailable so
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
     * Scans already-loaded chunks around the player.
     *
     * @param minecraft  client instance
     * @param clientLevel client level
     * @param playerPos  player block position
     * @return sightings and availability
     */
    public static ScanResult scan(Minecraft minecraft, Level clientLevel, BlockPos playerPos) {
        if (clientLevel == null || playerPos == null) {
            return new ScanResult(List.of(), false);
        }
        try {
            Level dataLevel = structureDataLevel(minecraft, clientLevel, playerPos);
            if (dataLevel == null) {
                return new ScanResult(List.of(), false);
            }
            return new ScanResult(collect(dataLevel, playerPos), true);
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not scan structures: {}", failure.getMessage());
            return new ScanResult(List.of(), false);
        }
    }

    private static Level structureDataLevel(Minecraft minecraft, Level clientLevel, BlockPos playerPos) {
        ServerLevel serverLevel = integratedServerLevel(minecraft, clientLevel);
        boolean clientExposed = serverLevel == null && clientChunkExposedStart(clientLevel, playerPos);
        if (!NearbyStructureScan.structureDataAvailable(serverLevel != null, clientExposed)) {
            return null;
        }
        return serverLevel != null ? serverLevel : clientLevel;
    }

    private static ServerLevel integratedServerLevel(Minecraft minecraft, Level clientLevel) {
        if (minecraft == null || clientLevel == null) {
            return null;
        }
        var server = minecraft.getSingleplayerServer();
        if (server == null) {
            return null;
        }
        return server.getLevel(clientLevel.dimension());
    }

    private static boolean clientChunkExposedStart(Level clientLevel, BlockPos playerPos) {
        int originChunkX = playerPos.getX() >> 4;
        int originChunkZ = playerPos.getZ() >> 4;
        int radius = NearbyStructureScan.CHUNK_RADIUS;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (chunkHasStart(clientLevel, originChunkX + dx, originChunkZ + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean chunkHasStart(Level level, int chunkX, int chunkZ) {
        ChunkAccess chunk = loadedChunk(level, chunkX, chunkZ);
        if (chunk == null) {
            return false;
        }
        for (StructureStart start : chunk.getAllStarts().values()) {
            if (start != null && start.isValid()) {
                return true;
            }
        }
        return false;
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
                boolean inside = structureStart.getBoundingBox().isInside(playerPos);
                BlockPos center = structureStart.getBoundingBox().getCenter();
                double distance = Math.sqrt(playerPos.distSqr(center));
                if (!NearbyStructureScan.countsAsNearby(inside, distance)) {
                    continue;
                }
                sightings.add(new NearbyStructureScan.Sighting(
                        structureId,
                        inside ? 0.0 : distance,
                        structureStart.getChunkPos().x,
                        structureStart.getChunkPos().z));
            }
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not read structures in chunk ({}, {}): {}",
                    chunkX, chunkZ, failure.getMessage());
        }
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
