package com.kerkfleet.aimbientmusic.client.gather;

/**
 * One mob that currently counts as engaged aggro.
 *
 * @param entityId              client entity id
 * @param entityTypeId          registry id
 * @param countsTowardMobCount  false for split children until they trade damage
 * @param engagementMillis      continuous counting time, or {@code 0} when suppressed
 * @param tough                 true when the tough-mob rule matches
 */
public record CountingAggroMob(
        int entityId,
        String entityTypeId,
        boolean countsTowardMobCount,
        long engagementMillis,
        boolean tough) {

    /**
     * Counting mob without an explicit tough flag.
     */
    public CountingAggroMob(
            int entityId,
            String entityTypeId,
            boolean countsTowardMobCount,
            long engagementMillis) {
        this(entityId, entityTypeId, countsTowardMobCount, engagementMillis, false);
    }
}
