package com.kerkfleet.aimbientmusic.client.gather;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;

/**
 * How far the client looks for structure starts.
 * A 128-block radius is 17×17 chunks (289) and hitches the client thread.
 * Two chunks each way is 5×5 and still sees a structure the player is inside.
 * A start counts only when the player is inside the start box and at least one
 * piece box.
 */
public final class NearbyStructureScan {

    public static final int CHUNK_RADIUS = 2;

    /** Previous scan: {@code ceil(128 / 16)} chunks each way. */
    public static final int LEGACY_CHUNK_RADIUS = 8;

    private NearbyStructureScan() {
    }

    public static int chunkCount(int radius) {
        if (radius < 0) {
            return 0;
        }
        int side = radius * 2 + 1;
        return side * side;
    }

    /**
     * Inclusive axis-aligned box test used by piece-box counting.
     *
     * @param minX box minimum X
     * @param minY box minimum Y
     * @param minZ box minimum Z
     * @param maxX box maximum X
     * @param maxY box maximum Y
     * @param maxZ box maximum Z
     * @param x    player X
     * @param y    player Y
     * @param z    player Z
     * @return true when the point is inside the box
     */
    public static boolean boxContains(
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ,
            int x,
            int y,
            int z) {
        return x >= minX && x <= maxX
                && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    /**
     * A start counts only when the player is inside the start box and at least
     * one piece box.
     *
     * @param insideStartBox     true when the player is inside the start box
     * @param insideAnyPieceBox  true when the player is inside at least one piece
     * @return true when the start should be reported
     */
    public static boolean countsAsInside(boolean insideStartBox, boolean insideAnyPieceBox) {
        return insideStartBox && insideAnyPieceBox;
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
