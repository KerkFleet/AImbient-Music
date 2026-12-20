package com.kerkfleet.aimbientmusic.client.gather;

/**
 * Live-pipeline combat count for {@code CombatDetectionStrategy}.
 * Client targeting AI is not reliable, so the still-wired strategy reads
 * nearby hostile count until AIM-17 replaces this path.
 */
public final class LiveCombatTargeting {

    private LiveCombatTargeting() {
    }

    /**
     * Maps nearby hostile count onto the targeting field the live pipeline reads.
     *
     * @param nearbyHostileCount client-safe hostile count
     * @return count reported as {@code mobsTargetingPlayer}
     */
    public static int targetingCount(int nearbyHostileCount) {
        return Math.max(0, nearbyHostileCount);
    }
}
