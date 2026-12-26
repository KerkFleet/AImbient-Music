package com.kerkfleet.aimbientmusic.client.gather;

import java.util.List;

/**
 * Client-safe hostile proximity. Combat uses nearby hostile count and
 * nearest distance, not {@code Mob.getTarget()}. Proximity combat also
 * counts Enemy mobs within 12 blocks that have line of sight.
 */
public final class HostileProximity {

    /** Inclusive range for visible-hostile proximity combat, in blocks. */
    public static final double VISIBLE_RANGE_BLOCKS = 12.0;

    private HostileProximity() {
    }

    /**
     * One scanned entity.
     *
     * @param hostile      true when the entity is a hostile mob
     * @param distance     distance to the player in blocks
     * @param lineOfSight  true when a client-safe clip reaches the entity
     */
    public record Sample(boolean hostile, double distance, boolean lineOfSight) {

        /**
         * Sample used when line of sight is not part of the assertion.
         *
         * @param hostile  true when the entity is a hostile mob
         * @param distance distance to the player in blocks
         */
        public Sample(boolean hostile, double distance) {
            this(hostile, distance, true);
        }
    }

    /**
     * Nearby hostile count, nearest hostile distance, and visible close count.
     *
     * @param count                   hostile count
     * @param nearestDistance         nearest hostile distance, or {@link Double#POSITIVE_INFINITY}
     * @param visibleCountWithin12    Enemy count within 12 blocks with line of sight
     */
    public record Result(int count, double nearestDistance, int visibleCountWithin12) {
    }

    /**
     * Counts hostiles, finds the nearest one, and counts visible close hostiles.
     * Non-hostiles are ignored.
     *
     * @param samples scanned entities
     * @return proximity result
     */
    public static Result measure(List<Sample> samples) {
        if (samples == null || samples.isEmpty()) {
            return new Result(0, Double.POSITIVE_INFINITY, 0);
        }
        int count = 0;
        int visibleClose = 0;
        double nearest = Double.POSITIVE_INFINITY;
        for (Sample sample : samples) {
            if (sample == null || !sample.hostile()) {
                continue;
            }
            count++;
            if (sample.distance() >= 0.0 && sample.distance() < nearest) {
                nearest = sample.distance();
            }
            if (sample.lineOfSight()
                    && sample.distance() >= 0.0
                    && sample.distance() <= VISIBLE_RANGE_BLOCKS) {
                visibleClose++;
            }
        }
        if (count == 0) {
            return new Result(0, Double.POSITIVE_INFINITY, 0);
        }
        return new Result(count, nearest, visibleClose);
    }
}
