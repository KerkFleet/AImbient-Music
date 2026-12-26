package com.kerkfleet.aimbientmusic.client.gather;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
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
 * multiplayer. Single-player reads the integrated server level on the server
 * thread and publishes an atomic snapshot for the client gatherer. When no
 * integrated server level is present, the scan reports empty sightings so
 * structure triggers can disable instead of firing falsely.
 */
@OnlyIn(Dist.CLIENT)
public final class StructureSightingCollector {

    private static final Logger LOGGER = LogManager.getLogger(StructureSightingCollector.class);
    private static final StructureScanCache CACHE = new StructureScanCache();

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
     * Drops the cached server-thread snapshot. Call when the client session ends.
     */
    public static void resetCachedScan() {
        CACHE.reset();
    }

    /**
     * Returns the latest structure snapshot around the player.
     *
     * Chunk reads run on the integrated server thread. This method never waits
     * for that work, so the client tick and render thread stay unblocked.
     *
     * @param minecraft  client instance
     * @param clientLevel client level
     * @param playerPos  player block position
     * @return sightings and availability
     */
    public static ScanResult scan(Minecraft minecraft, Level clientLevel, BlockPos playerPos) {
        if (minecraft == null || clientLevel == null || playerPos == null) {
            resetCachedScan();
            return unavailable();
        }
        try {
            MinecraftServer server = minecraft.getSingleplayerServer();
            ServerLevel serverLevel = integratedServerLevel(server, clientLevel);
            if (!NearbyStructureScan.structureDataAvailable(serverLevel != null)) {
                resetCachedScan();
                return unavailable();
            }
            BlockPos scanPos = playerPos.immutable();
            String dimensionKey = dimensionKey(clientLevel);
            return CACHE.read(
                    true,
                    server.isSameThread(),
                    server::execute,
                    dimensionKey,
                    () -> scanOnServerThread(server, serverLevel, scanPos));
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not scan structures: {}", failure.getMessage());
            return unavailable();
        }
    }

    /**
     * Test and production entry that never reads chunks on the caller thread
     * unless that caller is already the server thread.
     *
     * @param integratedServerPresent true when structure data may be read
     * @param onServerThread          true when the caller is the server thread
     * @param serverExecute           queues work onto the server thread
     * @param dimensionKey            current dimension id
     * @param serverThreadScan        scan that reads loaded chunks
     * @return cached or freshly scanned result
     */
    static ScanResult scanFromIntegratedServer(
            boolean integratedServerPresent,
            boolean onServerThread,
            Consumer<Runnable> serverExecute,
            String dimensionKey,
            Supplier<ScanResult> serverThreadScan) {
        return CACHE.read(
                integratedServerPresent,
                onServerThread,
                serverExecute,
                dimensionKey,
                serverThreadScan);
    }

    private static ScanResult scanOnServerThread(
            MinecraftServer server,
            ServerLevel serverLevel,
            BlockPos playerPos) {
        if (server == null || !server.isSameThread()) {
            LOGGER.debug("Skipped structure chunk reads off the integrated server thread");
            return unavailable();
        }
        return new ScanResult(collect(serverLevel, playerPos), true);
    }

    private static ServerLevel integratedServerLevel(MinecraftServer server, Level clientLevel) {
        if (server == null) {
            return null;
        }
        return server.getLevel(clientLevel.dimension());
    }

    private static String dimensionKey(Level clientLevel) {
        return clientLevel.dimension().location().toString();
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
