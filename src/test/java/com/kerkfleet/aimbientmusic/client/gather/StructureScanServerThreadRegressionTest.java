package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

/**
 * Regression: integrated-server chunk reads must not run on the client thread.
 *
 * {@code ServerChunkCache.getChunkNow} returns null off the server thread, so a
 * client-thread scan would otherwise publish empty sightings while standing
 * inside a mineshaft piece.
 */
class StructureScanServerThreadRegressionTest {

    private static final String DIMENSION = "minecraft:overworld";
    private static final String MINESHAFT = "minecraft:mineshaft";
    private static final int START_CHUNK_X = 7;
    private static final int START_CHUNK_Z = 9;
    private static final BlockPos INSIDE_CORRIDOR = new BlockPos(108, 36, 144);
    private static final BlockPos SURFACE_OVER_MINESHAFT = new BlockPos(112, 72, 144);

    private final ConcurrentLinkedQueue<Runnable> serverQueue = new ConcurrentLinkedQueue<>();
    private final AtomicReference<Thread> serverThread = new AtomicReference<>();
    private final AtomicInteger offThreadChunkReads = new AtomicInteger();
    private final AtomicInteger serverThreadChunkReads = new AtomicInteger();

    @BeforeEach
    void resetCache() {
        StructureSightingCollector.resetCachedScan();
        serverQueue.clear();
        serverThread.set(null);
        offThreadChunkReads.set(0);
        serverThreadChunkReads.set(0);
    }

    @AfterEach
    void clearCache() {
        StructureSightingCollector.resetCachedScan();
    }

    @Test
    @DisplayName("Client-thread scan does not treat off-thread null chunks as no structures")
    void clientThreadCallDoesNotTreatNullChunksAsNoStructures() throws Exception {
        Supplier<StructureSightingCollector.ScanResult> scan = mineshaftScan(INSIDE_CORRIDOR);

        StructureSightingCollector.ScanResult clientResult = StructureSightingCollector.scanFromIntegratedServer(
                true, false, serverQueue::add, DIMENSION, scan);

        assertFalse(clientResult.structureDataAvailable());
        assertTrue(clientResult.sightings().isEmpty());
        assertEquals(0, offThreadChunkReads.get());
        assertEquals(0, serverThreadChunkReads.get());
        assertEquals(1, serverQueue.size());

        StructureSightingCollector.ScanResult naiveOffThread = scan.get();
        assertTrue(naiveOffThread.structureDataAvailable());
        assertTrue(naiveOffThread.sightings().isEmpty());
        assertTrue(offThreadChunkReads.get() >= NearbyStructureScan.chunkCount(
                NearbyStructureScan.CHUNK_RADIUS));

        runQueuedScanOnServerThread();

        StructureSightingCollector.ScanResult afterSnapshot =
                StructureSightingCollector.scanFromIntegratedServer(
                        true, false, serverQueue::add, DIMENSION, scan);

        assertTrue(afterSnapshot.structureDataAvailable());
        assertEquals(1, afterSnapshot.sightings().size());
        assertEquals(MINESHAFT, afterSnapshot.sightings().get(0).id());
        assertEquals(START_CHUNK_X, afterSnapshot.sightings().get(0).originChunkX());
        assertEquals(START_CHUNK_Z, afterSnapshot.sightings().get(0).originChunkZ());
        assertEquals(0.0, afterSnapshot.sightings().get(0).distance());
        assertTrue(serverThreadChunkReads.get() > 0);
    }

    @Test
    @DisplayName("Surface over the same mineshaft stays empty after the server-thread snapshot")
    void surfaceOverMineshaftStaysEmptyAfterServerThreadSnapshot() throws Exception {
        Supplier<StructureSightingCollector.ScanResult> scan = mineshaftScan(SURFACE_OVER_MINESHAFT);

        StructureSightingCollector.ScanResult pending = StructureSightingCollector.scanFromIntegratedServer(
                true, false, serverQueue::add, DIMENSION, scan);
        assertFalse(pending.structureDataAvailable());

        runQueuedScanOnServerThread();

        StructureSightingCollector.ScanResult surface = StructureSightingCollector.scanFromIntegratedServer(
                true, false, serverQueue::add, DIMENSION, scan);

        assertTrue(surface.structureDataAvailable());
        assertTrue(surface.sightings().isEmpty());
        assertEquals(0, offThreadChunkReads.get());
    }

    @Test
    @DisplayName("No integrated server still yields empty sightings and unavailable data")
    void noIntegratedServerYieldsEmptyUnavailableSightings() {
        StructureSightingCollector.ScanResult result = StructureSightingCollector.scanFromIntegratedServer(
                false,
                false,
                serverQueue::add,
                DIMENSION,
                mineshaftScan(INSIDE_CORRIDOR));

        assertFalse(result.structureDataAvailable());
        assertTrue(result.sightings().isEmpty());
        assertTrue(serverQueue.isEmpty());
        assertEquals(0, offThreadChunkReads.get());
        assertEquals(0, serverThreadChunkReads.get());
    }

    private Supplier<StructureSightingCollector.ScanResult> mineshaftScan(BlockPos playerPos) {
        return () -> new StructureSightingCollector.ScanResult(collectMineshaft(playerPos), true);
    }

    private List<NearbyStructureScan.Sighting> collectMineshaft(BlockPos playerPos) {
        List<NearbyStructureScan.Sighting> sightings = new ArrayList<>();
        int originChunkX = playerPos.getX() >> 4;
        int originChunkZ = playerPos.getZ() >> 4;
        int radius = NearbyStructureScan.CHUNK_RADIUS;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                MineshaftChunk chunk = getChunkNow(originChunkX + dx, originChunkZ + dz);
                if (chunk == null) {
                    continue;
                }
                boolean insideStart = NearbyStructureScan.boxContains(
                        chunk.startMinX, chunk.startMinY, chunk.startMinZ,
                        chunk.startMaxX, chunk.startMaxY, chunk.startMaxZ,
                        playerPos.getX(), playerPos.getY(), playerPos.getZ());
                boolean insidePiece = NearbyStructureScan.boxContains(
                        chunk.pieceMinX, chunk.pieceMinY, chunk.pieceMinZ,
                        chunk.pieceMaxX, chunk.pieceMaxY, chunk.pieceMaxZ,
                        playerPos.getX(), playerPos.getY(), playerPos.getZ());
                if (!NearbyStructureScan.countsAsInside(insideStart, insidePiece)) {
                    continue;
                }
                sightings.add(new NearbyStructureScan.Sighting(
                        MINESHAFT, 0.0, chunk.originChunkX, chunk.originChunkZ));
            }
        }
        return sightings;
    }

    /**
     * Mimics {@code ServerChunkCache.getChunkNow}: loaded chunks are visible
     * only on the integrated server thread.
     */
    private MineshaftChunk getChunkNow(int chunkX, int chunkZ) {
        Thread expected = serverThread.get();
        if (expected == null || Thread.currentThread() != expected) {
            offThreadChunkReads.incrementAndGet();
            return null;
        }
        serverThreadChunkReads.incrementAndGet();
        if (chunkX == START_CHUNK_X && chunkZ == START_CHUNK_Z) {
            return MineshaftChunk.savedCorridor();
        }
        return MineshaftChunk.emptyLoaded();
    }

    private void runQueuedScanOnServerThread() throws InterruptedException {
        Runnable task = serverQueue.poll();
        assertTrue(task != null);
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            serverThread.set(Thread.currentThread());
            try {
                task.run();
            } catch (Throwable thrown) {
                failure.set(thrown);
            } finally {
                done.countDown();
            }
        }, "integrated-server");
        thread.start();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        thread.join(TimeUnit.SECONDS.toMillis(5));
        if (failure.get() != null) {
            throw new AssertionError("Server-thread structure scan failed", failure.get());
        }
    }

    private record MineshaftChunk(
            int originChunkX,
            int originChunkZ,
            int startMinX,
            int startMinY,
            int startMinZ,
            int startMaxX,
            int startMaxY,
            int startMaxZ,
            int pieceMinX,
            int pieceMinY,
            int pieceMinZ,
            int pieceMaxX,
            int pieceMaxY,
            int pieceMaxZ) {

        private static MineshaftChunk savedCorridor() {
            return new MineshaftChunk(
                    START_CHUNK_X, START_CHUNK_Z,
                    100, 30, 130, 120, 40, 160,
                    107, 36, 139, 109, 38, 148);
        }

        private static MineshaftChunk emptyLoaded() {
            return new MineshaftChunk(
                    0, 0,
                    0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 0, 0);
        }
    }
}
