package com.kerkfleet.aimbientmusic.core.trigger;

/**
 * One counting aggro mob used by the combat-music threat table.
 *
 * @param entityId             client entity id
 * @param tough                true when the tough-mob rule matches
 * @param countsTowardMobCount false for split children until they trade damage
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record CombatThreatMob(
        int entityId,
        boolean tough,
        boolean countsTowardMobCount) {

    /**
     * Counting basic mob used by tests and synthesized snapshots.
     *
     * @param entityId client entity id
     * @return basic counting mob
     */
    public static CombatThreatMob basic(int entityId) {
        return new CombatThreatMob(entityId, false, true);
    }

    /**
     * Counting tough mob used by tests and gather snapshots.
     *
     * @param entityId client entity id
     * @return tough counting mob
     */
    public static CombatThreatMob tough(int entityId) {
        return new CombatThreatMob(entityId, true, true);
    }
}
