package com.kerkfleet.aimbientmusic.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;

class AsciiTextTest {

    @Test
    @DisplayName("ASCII folding lowercases A-Z and leaves other characters")
    void lowerFoldsAsciiLettersOnly() {
        assertEquals("minecraft:iron_sword", AsciiText.lower("Minecraft:Iron_Sword"));
        assertEquals("forest", AsciiText.lower("FOREST"));
        assertNull(AsciiText.lower(null));
        assertEquals("already", AsciiText.lower("already"));
    }

    @Test
    @DisplayName("Ignore-case equality matches config keys regardless of default locale")
    void equalsIgnoreCaseIsLocaleIndependent() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            assertTrue(AsciiText.equalsIgnoreCase("FOREST", "forest"));
            assertTrue(AsciiText.equalsIgnoreCase("I", "i"));
            assertFalse(AsciiText.equalsIgnoreCase("forest", "desert"));
            assertEquals(BiomeCategory.FOREST, BiomeCategory.fromConfigKey("FOREST"));
            assertEquals(BiomeCategory.FOREST, BiomeCategory.fromConfigKey("Forest"));
        } finally {
            Locale.setDefault(previous);
        }
    }
}
