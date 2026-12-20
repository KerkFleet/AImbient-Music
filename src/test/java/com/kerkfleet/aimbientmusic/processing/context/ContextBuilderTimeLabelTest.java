package com.kerkfleet.aimbientmusic.processing.context;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Time labels follow the Minecraft day clock. Sunrise is dawn, noon is day,
 * and sunset is dusk.
 */
class ContextBuilderTimeLabelTest {

    @Test
    @DisplayName("Should label sunrise as dawn and the rest of the morning as day")
    void shouldLabelSunriseThroughNoonAsDayAfterDawn() {
        assertEquals("dawn", ContextBuilder.labelForGameTime(0L));
        assertEquals("dawn", ContextBuilder.labelForGameTime(999L));
        assertEquals("day", ContextBuilder.labelForGameTime(1000L));
        assertEquals("day", ContextBuilder.labelForGameTime(5999L));
        assertEquals("day", ContextBuilder.labelForGameTime(6000L));
        assertEquals("day", ContextBuilder.labelForGameTime(11999L));
    }

    @Test
    @DisplayName("Should label sunset as dusk and the night that follows it as night")
    void shouldLabelSunsetAsDuskAndMidnightAsNight() {
        assertEquals("dusk", ContextBuilder.labelForGameTime(12000L));
        assertEquals("dusk", ContextBuilder.labelForGameTime(12999L));
        assertEquals("night", ContextBuilder.labelForGameTime(13000L));
        assertEquals("night", ContextBuilder.labelForGameTime(17999L));
        assertEquals("night", ContextBuilder.labelForGameTime(18000L));
        assertEquals("night", ContextBuilder.labelForGameTime(23999L));
        assertEquals("dawn", ContextBuilder.labelForGameTime(24000L));
    }
}
