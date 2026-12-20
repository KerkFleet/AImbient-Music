package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Comparator;
import java.util.Objects;

/**
 * One nearby structure start, keyed by registry id and origin chunk.
 *
 * {@code distance} is {@code 0} when the player is inside the structure,
 * otherwise the distance in blocks to the start center.
 *
 * @param structureId  structure registry id
 * @param originChunkX origin chunk X of the structure start
 * @param originChunkZ origin chunk Z of the structure start
 * @param distance     {@code 0} when inside, otherwise blocks to the center
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record StructureSighting(
        String structureId, int originChunkX, int originChunkZ, double distance) {

    /**
     * Inside first (distance {@code 0}), then nearest distance, then structure
     * id, then origin chunk. Shared with {@code NearbyStructureScan.nearestFirst}.
     */
    public static final Comparator<StructureSighting> NEAREST_FIRST =
            Comparator.comparingDouble(StructureSighting::distance)
                    .thenComparing(StructureSighting::structureId)
                    .thenComparingInt(StructureSighting::originChunkX)
                    .thenComparingInt(StructureSighting::originChunkZ);

    /**
     * Rejects a blank structure id.
     */
    public StructureSighting {
        Objects.requireNonNull(structureId, "structureId cannot be null");
        if (structureId.isBlank()) {
            throw new IllegalArgumentException("structureId cannot be blank");
        }
    }

    /**
     * Sighting without a measured distance. Prefer the four-argument constructor
     * when the player distance is known.
     *
     * @param structureId  structure registry id
     * @param originChunkX origin chunk X of the structure start
     * @param originChunkZ origin chunk Z of the structure start
     */
    public StructureSighting(String structureId, int originChunkX, int originChunkZ) {
        this(structureId, originChunkX, originChunkZ, 0.0);
    }

    /**
     * Builds the session dedup key {@code structureId@chunkX,chunkZ}.
     *
     * @return location-keyed structure id
     */
    public String locationKey() {
        return structureId + "@" + originChunkX + "," + originChunkZ;
    }
}
