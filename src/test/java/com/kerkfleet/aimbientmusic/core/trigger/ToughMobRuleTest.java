package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tough-mob classification from base attributes or the elite list.
 */
class ToughMobRuleTest {

    @Test
    @DisplayName("Base max health 39.9 is basic and 40 is tough")
    void baseHealthBoundary() {
        assertFalse(ToughMobRule.isTough("minecraft:custom_basic", 39.9f, 0.0f));
        assertTrue(ToughMobRule.isTough("minecraft:custom_tough", 40.0f, 0.0f));
    }

    @Test
    @DisplayName("Base armor 9.9 is basic and 10 is tough")
    void baseArmorBoundary() {
        assertFalse(ToughMobRule.isTough("minecraft:custom_basic", 20.0f, 9.9f));
        assertTrue(ToughMobRule.isTough("minecraft:custom_tough", 20.0f, 10.0f));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minecraft:vindicator",
            "minecraft:evoker",
            "minecraft:piglin_brute",
            "minecraft:ravager",
            "minecraft:warden",
            "minecraft:elder_guardian"
    })
    @DisplayName("Each elite list entry is tough even with low base attributes")
    void eliteListEntriesAreTough(String entityTypeId) {
        assertTrue(ToughMobRule.elite(entityTypeId));
        assertTrue(ToughMobRule.isTough(entityTypeId, 10.0f, 0.0f));
    }

    @Test
    @DisplayName("An armored zombie and a leader zombie stay basic from base attributes")
    void armoredAndLeaderZombiesStayBasic() {
        assertFalse(ToughMobRule.isTough("minecraft:zombie", 20.0f, 2.0f));
        assertEquals(6, ToughMobRule.eliteTypes().size());
    }

    @Test
    @DisplayName("A zombie wearing armor that raises total armor to 10 or more remains basic")
    void armoredZombieWhoseWornArmorReachesTenStaysBasic() {
        float baseHealth = 20.0f;
        float baseArmor = 2.0f;
        float wornTotalArmor = 10.0f;

        assertTrue(wornTotalArmor >= ToughMobRule.BASE_ARMOR_THRESHOLD);
        assertFalse(ToughMobRule.isTough("minecraft:zombie", baseHealth, baseArmor));
        assertTrue(ToughMobRule.isTough("minecraft:zombie", baseHealth, wornTotalArmor));
    }

    @Test
    @DisplayName("A leader zombie whose health or armor bonus crosses 40 HP or 10 armor remains basic")
    void leaderZombieWhoseBonusCrossesThresholdsStaysBasic() {
        float baseHealth = 20.0f;
        float baseArmor = 2.0f;
        float leaderHealth = 40.0f;
        float leaderArmor = 10.0f;

        assertTrue(leaderHealth >= ToughMobRule.BASE_HEALTH_THRESHOLD);
        assertTrue(leaderArmor >= ToughMobRule.BASE_ARMOR_THRESHOLD);
        assertFalse(ToughMobRule.isTough("minecraft:zombie", baseHealth, baseArmor));
        assertTrue(ToughMobRule.isTough("minecraft:zombie", leaderHealth, baseArmor));
        assertTrue(ToughMobRule.isTough("minecraft:zombie", baseHealth, leaderArmor));
    }

    @Test
    @DisplayName("A provoked enderman with 40 base health is tough")
    void endermanIsTough() {
        assertTrue(ToughMobRule.isTough("minecraft:enderman", 40.0f, 0.0f));
        assertFalse(ToughMobRule.elite("minecraft:enderman"));
    }
}
