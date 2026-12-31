package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Threat-table evaluation with per-mob timers that are not summed.
 */
class CombatThreatThresholdTest {

    @ParameterizedTest
    @EnumSource(CombatIntensity.class)
    @DisplayName("Counting-mob, engagement, and HP rows match the intensity table")
    void tableRowsMatchIntensity(CombatIntensity intensity) {
        int count = intensity.countingMobThreshold();
        List<CombatThreatMob> below = basics(count - 1);
        List<CombatThreatMob> at = basics(count);

        assertFalse(CombatThreatThreshold.met(intensity, below, Map.of(), 0.0f));
        assertTrue(CombatThreatThreshold.met(intensity, at, Map.of(), 0.0f));
        assertTrue(CombatThreatThreshold.met(
                intensity, List.of(CombatThreatMob.basic(1)),
                Map.of(1, intensity.basicEngagementMillis()), 0.0f));
        assertFalse(CombatThreatThreshold.met(
                intensity, List.of(CombatThreatMob.basic(1)),
                Map.of(1, intensity.basicEngagementMillis() - 100L), 0.0f));
        assertTrue(CombatThreatThreshold.met(
                intensity, List.of(CombatThreatMob.tough(1)),
                Map.of(1, CombatIntensity.TOUGH_ENGAGEMENT_MILLIS), 0.0f));
        assertFalse(CombatThreatThreshold.met(
                intensity, List.of(CombatThreatMob.tough(1)),
                Map.of(1, CombatIntensity.TOUGH_ENGAGEMENT_MILLIS - 100L), 0.0f));
        assertTrue(CombatThreatThreshold.met(
                intensity, List.of(CombatThreatMob.basic(1)), Map.of(), intensity.mobDamageHp()));
        assertFalse(CombatThreatThreshold.met(
                intensity,
                List.of(CombatThreatMob.basic(1)),
                Map.of(),
                intensity.mobDamageHp() - 0.1f));
    }

    @Test
    @DisplayName("Two basic timers are not summed")
    void twoBasicTimersAreNotSummed() {
        assertFalse(CombatThreatThreshold.met(
                CombatIntensity.NORMAL,
                List.of(CombatThreatMob.basic(1), CombatThreatMob.basic(2)),
                Map.of(1, 6_000L, 2, 6_000L),
                0.0f));
        assertTrue(CombatThreatThreshold.met(
                CombatIntensity.NORMAL,
                List.of(CombatThreatMob.basic(1), CombatThreatMob.basic(2)),
                Map.of(1, 10_000L, 2, 6_000L),
                0.0f));
    }

    @Test
    @DisplayName("Split children that have not traded damage do not fill the mob-count row")
    void splitChildrenDoNotFillMobCount() {
        assertFalse(CombatThreatThreshold.met(
                CombatIntensity.NORMAL,
                List.of(
                        CombatThreatMob.basic(1),
                        new CombatThreatMob(2, false, false),
                        new CombatThreatMob(3, false, false)),
                Map.of(),
                0.0f));
    }

    private static List<CombatThreatMob> basics(int count) {
        CombatThreatMob[] mobs = new CombatThreatMob[count];
        for (int i = 0; i < count; i++) {
            mobs[i] = CombatThreatMob.basic(i + 1);
        }
        return List.of(mobs);
    }
}
