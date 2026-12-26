package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Villager counts map onto {@code near_settlement}.
 */
class SettlementProximityTest {

    @Test
    @DisplayName("Zero or one villager is not near a settlement")
    void zeroOrOneVillagerIsNotNearSettlement() {
        assertFalse(SettlementProximity.nearSettlement(0));
        assertFalse(SettlementProximity.nearSettlement(1));
    }

    @Test
    @DisplayName("Two or more villagers are near a settlement")
    void twoOrMoreVillagersAreNearSettlement() {
        assertTrue(SettlementProximity.nearSettlement(2));
        assertTrue(SettlementProximity.nearSettlement(5));
    }

    @Test
    @DisplayName("Wandering traders are not counted as villagers")
    void wanderingTradersAreExcluded() {
        assertTrue(SettlementProximity.isVillager("minecraft:villager"));
        assertFalse(SettlementProximity.isVillager("minecraft:wandering_trader"));
        assertFalse(SettlementProximity.isVillager("minecraft:iron_golem"));
    }

    @Test
    @DisplayName("Settlement counting does not need structure data")
    void settlementDoesNotNeedIntegratedServer() {
        assertTrue(SettlementProximity.nearSettlement(2));
        assertFalse(SettlementProximity.nearSettlement(1));
    }
}
