package com.kerkfleet.aimbientmusic.client.gather;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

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
        List<Sighting> ordered = new ArrayList<>(sightings);
        ordered.sort(Comparator.comparingDouble(Sighting::distance).thenComparing(Sighting::id));
        List<String> ids = new ArrayList<>();
        for (Sighting sighting : ordered) {
            if (sighting.id() != null && !ids.contains(sighting.id())) {
                ids.add(sighting.id());
            }
        }
        return List.copyOf(ids);
    }

    public record Sighting(String id, double distance) {
    }
}
