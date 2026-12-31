package com.kerkfleet.aimbientmusic.client.gather;

/**
 * Client-safe nearby hostile scan helpers.
 *
 * Zombies and other {@code Enemy} mobs count from proximity. Combat still
 * uses a 16-block range; the gatherer searches farther so nearest distance
 * stays populated.
 */
public final class ClientNearbyMobScan {

    /** Default mob search radius in blocks. */
    public static final double SEARCH_RADIUS_BLOCKS = 32.0;

    /** Default boss proximity radius when config is missing. */
    public static final double DEFAULT_BOSS_RADIUS_BLOCKS = 32.0;

    private ClientNearbyMobScan() {
    }

    /**
     * Boss radius from config, or the default when the value is missing.
     *
     * @param configured configured radius, or null
     * @return usable boss radius
     */
    public static double bossRadius(Double configured) {
        if (configured == null || configured.isNaN() || configured <= 0.0) {
            return DEFAULT_BOSS_RADIUS_BLOCKS;
        }
        return configured;
    }

    /**
     * Entity search radius covering both combat proximity and boss checks.
     *
     * @param bossRadius usable boss radius
     * @return search radius in blocks
     */
    public static double searchRadius(double bossRadius) {
        return Math.max(SEARCH_RADIUS_BLOCKS, bossRadius);
    }

    /**
     * True when a fallback entity is inside the same search radius as the
     * AABB scan.
     *
     * @param distance     distance to the player in blocks
     * @param searchRadius max(32, boss radius)
     * @return true when the fallback may sample the entity
     */
    public static boolean fallbackSamples(double distance, double searchRadius) {
        return distance >= 0.0 && distance <= searchRadius;
    }

    /**
     * True when the AABB query found no hostiles and the client rendering
     * list should be scanned as well.
     *
     * @param proximity result from the AABB query
     * @return true when a rendering-list fallback is needed
     */
    public static boolean needsRenderingFallback(HostileProximity.Result proximity) {
        return proximity == null || proximity.count() <= 0;
    }

    /**
     * Distance reported on {@code IGameState}. Missing hostiles use {@code -1}.
     *
     * @param proximity scan result
     * @return nearest hostile distance, or {@code -1}
     */
    public static double reportedNearest(HostileProximity.Result proximity) {
        if (proximity == null || Double.isInfinite(proximity.nearestDistance())) {
            return -1.0;
        }
        return proximity.nearestDistance();
    }
}
