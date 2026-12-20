package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Objects;

/**
 * One nearby structure start, keyed by registry id and origin chunk.
 *
 * @param structureId  structure registry id
 * @param originChunkX origin chunk X of the structure start
 * @param originChunkZ origin chunk Z of the structure start
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record StructureSighting(String structureId, int originChunkX, int originChunkZ) {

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
     * Builds the session dedup key {@code structureId@chunkX,chunkZ}.
     *
     * @return location-keyed structure id
     */
    public String locationKey() {
        return structureId + "@" + originChunkX + "," + originChunkZ;
    }
}
