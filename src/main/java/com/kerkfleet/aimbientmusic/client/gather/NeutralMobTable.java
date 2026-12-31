package com.kerkfleet.aimbientmusic.client.gather;

import java.util.Set;

/**
 * Angry neutral mobs that do not implement {@code Enemy}. They join the scan
 * and count only after damage traded with the player.
 */
public final class NeutralMobTable {

    private static final Set<String> NEUTRALS = Set.of(
            "minecraft:wolf",
            "minecraft:bee",
            "minecraft:polar_bear",
            "minecraft:iron_golem",
            "minecraft:panda");

    private NeutralMobTable() {
    }

    /**
     * True when the type is a scanned non-{@code Enemy} neutral.
     *
     * @param entityTypeId registry id
     * @return true for wolf, bee, polar bear, iron golem, or panda
     */
    public static boolean isNeutral(String entityTypeId) {
        return entityTypeId != null && NEUTRALS.contains(entityTypeId);
    }
}
