package com.kerkfleet.aimbientmusic.client.gather;

/**
 * Settlement proximity from the existing nearby-entity loop.
 *
 * Two or more villagers count as near a settlement. Wandering traders are
 * excluded. The count does not use structure scanning, so it works when no
 * integrated server is present.
 */
public final class SettlementProximity {

    /** Villager count that marks the player as near a settlement. */
    public static final int SETTLEMENT_VILLAGER_COUNT = 2;

    private SettlementProximity() {
    }

    /**
     * True when {@code villagerCount} is at least two.
     *
     * @param villagerCount villagers in the nearby-entity loop
     * @return true when near a settlement
     */
    public static boolean nearSettlement(int villagerCount) {
        return villagerCount >= SETTLEMENT_VILLAGER_COUNT;
    }

    /**
     * True when the entity type is a villager and not a wandering trader.
     *
     * @param entityTypeId registry id such as {@code minecraft:villager}
     * @return true for villagers
     */
    public static boolean isVillager(String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isBlank()) {
            return false;
        }
        String folded = entityTypeId.trim();
        if (folded.endsWith("wandering_trader") || folded.contains("wandering_trader")) {
            return false;
        }
        return "minecraft:villager".equals(folded) || folded.endsWith(":villager") || "villager".equals(folded);
    }
}
