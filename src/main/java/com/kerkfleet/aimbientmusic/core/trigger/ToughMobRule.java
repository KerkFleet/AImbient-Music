package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Locale;
import java.util.Set;

/**
 * Tough-mob classification from entity-type base attributes or the elite list.
 * Worn equipment, leader-zombie bonuses, and temporary effects are ignored.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ToughMobRule {

    /** Base max health at or above this value is tough. */
    public static final float BASE_HEALTH_THRESHOLD = 40.0f;

    /** Base armor at or above this value is tough. */
    public static final float BASE_ARMOR_THRESHOLD = 10.0f;

    private static final Set<String> ELITE_TYPES = Set.of(
            "minecraft:vindicator",
            "minecraft:evoker",
            "minecraft:piglin_brute",
            "minecraft:ravager",
            "minecraft:warden",
            "minecraft:elder_guardian");

    private ToughMobRule() {
    }

    /**
     * Returns whether the entity type is tough.
     *
     * @param entityTypeId   registry id
     * @param baseMaxHealth  {@code DefaultAttributes} max health
     * @param baseArmor      {@code DefaultAttributes} armor
     * @return true when combat music uses the 6 s tough engagement
     */
    public static boolean isTough(String entityTypeId, float baseMaxHealth, float baseArmor) {
        if (elite(entityTypeId)) {
            return true;
        }
        return baseMaxHealth + 0.0001f >= BASE_HEALTH_THRESHOLD
                || baseArmor + 0.0001f >= BASE_ARMOR_THRESHOLD;
    }

    /**
     * Returns whether the entity type is on the built-in elite list.
     *
     * @param entityTypeId registry id
     * @return true for vindicator, evoker, piglin brute, ravager, warden, or
     *         elder guardian
     */
    public static boolean elite(String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isBlank()) {
            return false;
        }
        return ELITE_TYPES.contains(entityTypeId.toLowerCase(Locale.ROOT));
    }

    /**
     * Elite entity type ids.
     *
     * @return immutable elite set
     */
    public static Set<String> eliteTypes() {
        return ELITE_TYPES;
    }
}
