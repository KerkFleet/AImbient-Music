package com.kerkfleet.aimbientmusic.client.gather;

import java.util.List;

/**
 * Client-safe hostile proximity. Combat uses nearby hostile count and
 * nearest distance, not {@code Mob.getTarget()}.
 */
public final class HostileProximity {

    private HostileProximity() {
    }

    /**
     * One scanned entity.
     *
     * @param hostile  true when the entity is a hostile mob
     * @param distance distance to the player in blocks
     */
    public record Sample(boolean hostile, double distance) {
    }

    /**
     * Nearby hostile count and nearest hostile distance.
     *
     * @param count            hostile count
     * @param nearestDistance  nearest hostile distance, or {@link Double#POSITIVE_INFINITY}
     */
    public record Result(int count, double nearestDistance) {
    }

    /**
     * Counts hostiles and finds the nearest one. Non-hostiles are ignored.
     *
     * @param samples scanned entities
     * @return proximity result
     */
    public static Result measure(List<Sample> samples) {
        if (samples == null || samples.isEmpty()) {
            return new Result(0, Double.POSITIVE_INFINITY);
        }
        int count = 0;
        double nearest = Double.POSITIVE_INFINITY;
        for (Sample sample : samples) {
            if (sample == null || !sample.hostile()) {
                continue;
            }
            count++;
            if (sample.distance() >= 0.0 && sample.distance() < nearest) {
                nearest = sample.distance();
            }
        }
        if (count == 0) {
            return new Result(0, Double.POSITIVE_INFINITY);
        }
        return new Result(count, nearest);
    }
}
