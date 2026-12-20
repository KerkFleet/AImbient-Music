package com.kerkfleet.aimbientmusic.client.gather;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;

/**
 * How far the client looks for structure starts.
 * A 128-block radius is 17×17 chunks (289) and hitches the client thread.
 * Two chunks each way is 5×5 and still sees a structure the player is in or beside.
 */
public final class NearbyStructureScan {

    public static final int CHUNK_RADIUS = 2;

    /** Previous scan: {@code ceil(128 / 16)} chunks each way. */
    public static final int LEGACY_CHUNK_RADIUS = 8;

    public static final double NEARBY_BLOCKS = 48.0;

    private NearbyStructureScan() {
    }

    public static int chunkCount(int radius) {
        if (radius < 0) {
            return 0;
        }
        int side = radius * 2 + 1;
        return side * side;
    }

    public static boolean countsAsNearby(boolean playerInside, double distanceToCenter) {
        if (playerInside) {
            return true;
        }
        return distanceToCenter >= 0.0 && distanceToCenter <= NEARBY_BLOCKS;
    }

    /**
     * Nearest structure first. The same registry id is kept once.
     * Callers that read only the first id then see the closest structure.
     */
    public static List<String> nearestFirst(List<Sighting> sightings) {
        if (sightings == null || sightings.isEmpty()) {
            return List.of();
        }
        List<Sighting> ordered = new ArrayList<>();
        for (Sighting sighting : sightings) {
            if (sighting != null && sighting.id() != null && !sighting.id().isBlank()) {
                ordered.add(sighting);
            }
        }
        ordered.sort((left, right) -> StructureSighting.NEAREST_FIRST.compare(
                toStructureSighting(left), toStructureSighting(right)));
        List<String> ids = new ArrayList<>();
        for (Sighting sighting : ordered) {
            if (!ids.contains(sighting.id())) {
                ids.add(sighting.id());
            }
        }
        return List.copyOf(ids);
    }

    private static StructureSighting toStructureSighting(Sighting sighting) {
        return new StructureSighting(
                sighting.id(),
                sighting.originChunkX(),
                sighting.originChunkZ(),
                sighting.distance());
    }

    /**
     * One nearby structure. {@code originChunkX}/{@code originChunkZ} are the
     * structure start's origin chunk, used as the session dedup key.
     */
    public record Sighting(String id, double distance, int originChunkX, int originChunkZ) {

        /**
         * Sighting without an origin chunk. Prefer the four-argument constructor
         * when the start's origin is known.
         */
        public Sighting(String id, double distance) {
            this(id, distance, 0, 0);
        }
    }

    /**
     * Client structure starts are not a correctness source. Data is available
     * only when an integrated server level can be read.
     *
     * @param integratedServerLevel true when a single-player server level is readable
     * @return true when structure sightings may be trusted
     */
    public static boolean structureDataAvailable(boolean integratedServerLevel) {
        return integratedServerLevel;
    }
}
