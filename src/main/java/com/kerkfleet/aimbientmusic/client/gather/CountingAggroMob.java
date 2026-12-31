package com.kerkfleet.aimbientmusic.client.gather;

/**
 * One mob that currently counts as engaged aggro.
 *
 * @param entityId              client entity id
 * @param entityTypeId          registry id
 * @param countsTowardMobCount  false for split children until they trade damage
 * @param engagementMillis      continuous counting time, or {@code 0} when suppressed
 */
public record CountingAggroMob(
        int entityId,
        String entityTypeId,
        boolean countsTowardMobCount,
        long engagementMillis) {
}
