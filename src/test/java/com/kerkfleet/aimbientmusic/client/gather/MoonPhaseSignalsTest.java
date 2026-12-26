package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Moon phase is sent on dawn, dusk, and night, and omitted for day.
 */
class MoonPhaseSignalsTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    @DisplayName("Night, dawn, and dusk send moon phases 0 through 4")
    void nightDawnAndDuskSendMoonPhase(int phase) {
        assertEquals(Integer.valueOf(phase), MoonPhaseSignals.forTimeOfDay("night", phase));
        assertEquals(Integer.valueOf(phase), MoonPhaseSignals.forTimeOfDay("dawn", phase));
        assertEquals(Integer.valueOf(phase), MoonPhaseSignals.forTimeOfDay("dusk", phase));
    }

    @Test
    @DisplayName("Day omits moon phase even when the level reports a phase")
    void dayOmitsMoonPhase() {
        assertNull(MoonPhaseSignals.forTimeOfDay("day", 0));
        assertNull(MoonPhaseSignals.forTimeOfDay("day", 4));
    }

    @Test
    @DisplayName("Phases outside 0 through 4 are omitted")
    void outOfRangePhaseIsOmitted() {
        assertNull(MoonPhaseSignals.forTimeOfDay("night", 5));
        assertNull(MoonPhaseSignals.forTimeOfDay("night", 7));
    }
}
