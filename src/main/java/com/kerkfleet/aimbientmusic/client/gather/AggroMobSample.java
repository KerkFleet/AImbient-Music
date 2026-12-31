package com.kerkfleet.aimbientmusic.client.gather;

/**
 * One client-safe mob observation used by aggro counting. Tests fill this
 * record directly; the gatherer fills it from synced entity data.
 *
 * @param entityId               client entity id
 * @param entityTypeId           registry id
 * @param alive                  false when dead or removed
 * @param lineOfSight            client-safe collider clip
 * @param aggressive             {@code Mob.isAggressive}
 * @param creeperSwelling        creeper swell direction &gt; 0
 * @param endermanCreepy         provoked enderman
 * @param ghastCharging          ghast charging
 * @param blazeCharged           blaze charged / on fire
 * @param guardianBeamOnPlayer   guardian beam target is the local player
 * @param shulkerPeek            raw peek amount, or {@code -1}
 * @param vexCharging            vex charging
 * @param slimeSize              slime or magma size, or {@code -1}
 * @param enemy                  implements {@code Enemy}
 * @param neutral                scanned non-{@code Enemy} neutral
 * @param fightingForPlayer      tamed wolf or player-created golem
 */
public record AggroMobSample(
        int entityId,
        String entityTypeId,
        boolean alive,
        boolean lineOfSight,
        boolean aggressive,
        boolean creeperSwelling,
        boolean endermanCreepy,
        boolean ghastCharging,
        boolean blazeCharged,
        boolean guardianBeamOnPlayer,
        int shulkerPeek,
        boolean vexCharging,
        int slimeSize,
        boolean enemy,
        boolean neutral,
        boolean fightingForPlayer) {

    /**
     * Compact sample for flag-based hostiles in tests.
     *
     * @param entityId     client entity id
     * @param entityTypeId registry id
     * @param aggressive   aggressive flag
     * @param lineOfSight  line of sight
     * @return sample
     */
    public static AggroMobSample flagHostile(
            int entityId, String entityTypeId, boolean aggressive, boolean lineOfSight) {
        return new AggroMobSample(
                entityId,
                entityTypeId,
                true,
                lineOfSight,
                aggressive,
                false,
                false,
                false,
                false,
                false,
                -1,
                false,
                -1,
                true,
                false,
                false);
    }
}
