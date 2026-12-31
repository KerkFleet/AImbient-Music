package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.List;
import java.util.Map;

/**
 * Evaluates the combat-music threat table. Engagement timers are per mob and
 * are not summed.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class CombatThreatThreshold {

    private CombatThreatThreshold() {
    }

    /**
     * Returns whether combat music may start.
     *
     * @param intensity           threat table
     * @param countingMobs        currently counting aggro mobs
     * @param engagementById      continuous counting time keyed by entity id
     * @param recentMobDamageHp   mob damage taken within 5 s
     * @return true when at least one table row is met
     */
    public static boolean met(
            CombatIntensity intensity,
            List<CombatThreatMob> countingMobs,
            Map<Integer, Long> engagementById,
            float recentMobDamageHp) {
        CombatIntensity table = intensity == null ? CombatIntensity.DEFAULT : intensity;
        if (recentMobDamageHp + 0.0001f >= table.mobDamageHp()) {
            return true;
        }
        if (countingMobs == null || countingMobs.isEmpty()) {
            return false;
        }
        int towardCount = 0;
        for (CombatThreatMob mob : countingMobs) {
            if (mob == null) {
                continue;
            }
            if (mob.countsTowardMobCount()) {
                towardCount++;
            }
            long engagement = engagementMillis(engagementById, mob.entityId());
            long limit = mob.tough()
                    ? CombatIntensity.TOUGH_ENGAGEMENT_MILLIS
                    : table.basicEngagementMillis();
            if (engagement >= limit) {
                return true;
            }
        }
        return towardCount >= table.countingMobThreshold();
    }

    private static long engagementMillis(Map<Integer, Long> engagementById, int entityId) {
        if (engagementById == null) {
            return 0L;
        }
        Long value = engagementById.get(entityId);
        return value == null || value < 0L ? 0L : value;
    }
}
