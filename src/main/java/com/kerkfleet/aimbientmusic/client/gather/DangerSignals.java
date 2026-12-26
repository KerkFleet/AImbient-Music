package com.kerkfleet.aimbientmusic.client.gather;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Single-tick player danger reads. Lane is unchanged.
 *
 * Priority: {@code low_health} &gt; {@code drowning} &gt; {@code on_fire}
 * &gt; {@code freezing}.
 */
public final class DangerSignals {

    /** Health at or below this fraction of real max health is low health. */
    public static final float LOW_HEALTH_FRACTION = 0.30f;

    /** Air supply below this many ticks while eyes are underwater is drowning. */
    public static final int DROWNING_AIR_TICKS = 100;

    private DangerSignals() {
    }

    /**
     * Danger classification for one tick.
     *
     * @param inDanger true when any danger read is true
     * @param reason   priority reason, or empty when safe
     */
    public record Result(boolean inDanger, String reason) {
    }

    /**
     * Classifies danger from single-tick player reads.
     *
     * @param health         current health
     * @param maxHealth      real maximum health
     * @param eyesUnderwater true when eyes are underwater
     * @param airSupply      remaining air ticks
     * @param onFire         true when on fire
     * @param freezing       true when freezing in powder snow
     * @return danger result
     */
    public static Result classify(
            float health,
            float maxHealth,
            boolean eyesUnderwater,
            int airSupply,
            boolean onFire,
            boolean freezing) {
        if (lowHealth(health, maxHealth)) {
            return new Result(true, "low_health");
        }
        if (eyesUnderwater && airSupply < DROWNING_AIR_TICKS) {
            return new Result(true, "drowning");
        }
        if (onFire) {
            return new Result(true, "on_fire");
        }
        if (freezing) {
            return new Result(true, "freezing");
        }
        return new Result(false, "");
    }

    /**
     * True when health is at most 30% of real {@code maxHealth}.
     *
     * @param health current health
     * @param maxHealth real maximum health
     * @return true when health is low
     */
    public static boolean lowHealth(float health, float maxHealth) {
        if (maxHealth <= 0.0f) {
            return false;
        }
        return health <= maxHealth * LOW_HEALTH_FRACTION;
    }

    /**
     * Normalized danger reason, or empty.
     *
     * @param reason raw reason
     * @return known reason or empty
     */
    public static String normalizeReason(String reason) {
        return ContextFingerprint.normalizeDangerReason(reason);
    }
}
