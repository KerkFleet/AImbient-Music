package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.core.trigger.ToughMobRule;

/**
 * Armored and leader zombies stay basic because classification uses
 * {@code DefaultAttributes} base values, not live equipment or bonuses.
 */
class ZombieToughClassificationTest {

    @Test
    @DisplayName("Tough classification reads DefaultAttributes base health and armor")
    void classificationUsesDefaultAttributesBaseValues() throws Exception {
        String reader = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/ClientAggroReader.java"));

        assertTrue(reader.contains("DefaultAttributes.getSupplier"));
        assertTrue(reader.contains("getBaseValue(Attributes.MAX_HEALTH)"));
        assertTrue(reader.contains("getBaseValue(Attributes.ARMOR)"));
        assertFalse(reader.contains("getArmorValue()"));
        assertFalse(reader.contains("getMaxHealth()"));
        assertFalse(reader.contains(".getHealth()"));
    }

    @Test
    @DisplayName("Zombie base attributes stay below the tough thresholds")
    void zombieBaseAttributesStayBasic() {
        assertFalse(ToughMobRule.isTough("minecraft:zombie", 20.0f, 2.0f));
        assertTrue(ToughMobRule.isTough("minecraft:zombie", 20.0f, 10.0f));
        assertTrue(ToughMobRule.isTough("minecraft:zombie", 40.0f, 2.0f));
    }
}
