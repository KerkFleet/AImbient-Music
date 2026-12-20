package com.kerkfleet.aimbientmusic.client.gather;

import java.util.List;

/**
 * Client-safe boss signals: a visible boss bar, or a nearby dragon, wither,
 * or warden. Targeting AI is not used.
 */
public final class BossPresence {

    public static final String ENDER_DRAGON = "minecraft:ender_dragon";
    public static final String WITHER = "minecraft:wither";
    public static final String WARDEN = "minecraft:warden";

    private BossPresence() {
    }

    /**
     * Returns true when the entity type is a client-safe boss entity.
     *
     * @param entityTypeId registry id such as {@code minecraft:warden}
     * @return true for dragon, wither, or warden
     */
    public static boolean isBossEntityType(String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isBlank()) {
            return false;
        }
        return ENDER_DRAGON.equals(entityTypeId)
                || WITHER.equals(entityTypeId)
                || WARDEN.equals(entityTypeId);
    }

    /**
     * Returns true when a nearby entity of this type is inside the boss radius.
     *
     * @param entityTypeId         registry id
     * @param distance             distance to the player
     * @param bossDetectionRadius  configured boss radius
     * @return true when this entity is a nearby boss
     */
    public static boolean nearbyBossEntity(
            String entityTypeId, double distance, double bossDetectionRadius) {
        return isBossEntityType(entityTypeId)
                && distance >= 0.0
                && distance <= bossDetectionRadius;
    }

    /**
     * Combined client-safe boss signal.
     *
     * @param bossBarVisible    true when the boss overlay has a visible bar
     * @param nearbyBossEntity  true when a dragon, wither, or warden is nearby
     * @return true when either signal is present
     */
    public static boolean signalPresent(boolean bossBarVisible, boolean nearbyBossEntity) {
        return bossBarVisible || nearbyBossEntity;
    }

    /**
     * Nearest recognized boss entity type id. The gatherer lists nearby
     * bosses nearest-first.
     *
     * @param nearbyBossEntities nearby boss type ids, nearest first
     * @return namespaced id, or empty when none is present
     */
    public static String nearestBossEntityId(List<String> nearbyBossEntities) {
        if (nearbyBossEntities == null || nearbyBossEntities.isEmpty()) {
            return "";
        }
        for (String entityTypeId : nearbyBossEntities) {
            if (isBossEntityType(entityTypeId)) {
                return entityTypeId;
            }
        }
        return "";
    }
}
