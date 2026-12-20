package com.kerkfleet.aimbientmusic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Unit tests for the main AImbient Music mod class.
 */
class AImbientMusicTest {

    @Test
    @DisplayName("Mod ID should be correct")
    void testModId() {
        assertEquals("aimbientmusic", AImbientMusic.MODID);
    }

    @Test
    @DisplayName("Logger should be initialized")
    void testLogger() {
        assertNotNull(AImbientMusic.LOGGER);
        assertEquals("com.kerkfleet.aimbientmusic.AImbientMusic", AImbientMusic.LOGGER.getName());
    }
}
