package com.kerkfleet.aimbientmusic.client.gather;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Caches the latest integrated-server structure scan for the client gatherer.
 *
 * Integrated-server chunk reads must run on the server thread.
 * {@code ServerChunkCache.getChunkNow} returns null on any other thread, which
 * would otherwise look like an empty nearby scan. The client thread never waits
 * for the server task; it reads the last completed snapshot.
 */
@OnlyIn(Dist.CLIENT)
public final class StructureScanCache {

    private static final Logger LOGGER = LogManager.getLogger(StructureScanCache.class);

    private final AtomicReference<CachedScan> snapshot = new AtomicReference<>();
    private final AtomicBoolean scanInFlight = new AtomicBoolean(false);
    private final AtomicLong generation = new AtomicLong();

    /**
     * Drops the cached snapshot so a later world cannot reuse old sightings.
     */
    public void reset() {
        generation.incrementAndGet();
        snapshot.set(null);
        scanInFlight.set(false);
    }

    /**
     * Returns the latest snapshot without blocking the caller.
     *
     * When an integrated server is present and the caller is not on the server
     * thread, a scan is queued with {@code serverExecute}. Null chunk reads on
     * the caller thread are never treated as a completed empty scan.
     *
     * @param integratedServerPresent true when a single-player server level exists
     * @param onServerThread          true when the caller is already on the server thread
     * @param serverExecute           queues work onto the integrated server thread
     * @param dimensionKey            current dimension id
     * @param serverThreadScan        scan that may read server chunks
     * @return cached or freshly scanned result
     */
    public StructureSightingCollector.ScanResult read(
            boolean integratedServerPresent,
            boolean onServerThread,
            Consumer<Runnable> serverExecute,
            String dimensionKey,
            Supplier<StructureSightingCollector.ScanResult> serverThreadScan) {
        if (!integratedServerPresent) {
            reset();
            return StructureSightingCollector.unavailable();
        }
        if (onServerThread) {
            StructureSightingCollector.ScanResult result = runScan(serverThreadScan);
            snapshot.set(new CachedScan(dimensionKey, result));
            return result;
        }
        schedule(serverExecute, dimensionKey, serverThreadScan);
        CachedScan cached = snapshot.get();
        if (cached == null || !sameDimension(cached.dimensionKey, dimensionKey)) {
            return StructureSightingCollector.unavailable();
        }
        return cached.result;
    }

    private void schedule(
            Consumer<Runnable> serverExecute,
            String dimensionKey,
            Supplier<StructureSightingCollector.ScanResult> serverThreadScan) {
        if (serverExecute == null || serverThreadScan == null) {
            return;
        }
        if (!scanInFlight.compareAndSet(false, true)) {
            return;
        }
        long scheduledGeneration = generation.get();
        try {
            serverExecute.accept(() -> completeScheduledScan(
                    scheduledGeneration, dimensionKey, serverThreadScan));
        } catch (RuntimeException failure) {
            scanInFlight.set(false);
            LOGGER.debug("Could not queue structure scan: {}", failure.getMessage());
        }
    }

    private void completeScheduledScan(
            long scheduledGeneration,
            String dimensionKey,
            Supplier<StructureSightingCollector.ScanResult> serverThreadScan) {
        try {
            if (scheduledGeneration != generation.get()) {
                return;
            }
            StructureSightingCollector.ScanResult result = runScan(serverThreadScan);
            if (scheduledGeneration == generation.get()) {
                snapshot.set(new CachedScan(dimensionKey, result));
            }
        } finally {
            if (scheduledGeneration == generation.get()) {
                scanInFlight.set(false);
            }
        }
    }

    private static StructureSightingCollector.ScanResult runScan(
            Supplier<StructureSightingCollector.ScanResult> serverThreadScan) {
        if (serverThreadScan == null) {
            return StructureSightingCollector.unavailable();
        }
        try {
            StructureSightingCollector.ScanResult result = serverThreadScan.get();
            return result == null ? StructureSightingCollector.unavailable() : result;
        } catch (RuntimeException failure) {
            LOGGER.debug("Could not scan structures: {}", failure.getMessage());
            return StructureSightingCollector.unavailable();
        }
    }

    private static boolean sameDimension(String cached, String current) {
        return Objects.equals(cached, current);
    }

    private record CachedScan(String dimensionKey, StructureSightingCollector.ScanResult result) {
    }
}
