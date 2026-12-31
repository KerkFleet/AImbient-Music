package com.kerkfleet.aimbientmusic.core.trigger;

/**
 * Combat-music threat table. The player setting lands later; until then the
 * director uses {@link #NORMAL}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum CombatIntensity {
    LOW(4, 12_000L, 8.0f),
    NORMAL(3, 10_000L, 6.0f),
    HIGH(2, 8_000L, 4.0f);

    /** Default intensity until the player setting exists. */
    public static final CombatIntensity DEFAULT = NORMAL;

    /** Tough-mob engagement required at every intensity. */
    public static final long TOUGH_ENGAGEMENT_MILLIS = 6_000L;

    /** Window for the mob-damage HP row. */
    public static final long MOB_DAMAGE_WINDOW_MILLIS = 5_000L;

    private final int countingMobThreshold;
    private final long basicEngagementMillis;
    private final float mobDamageHp;

    CombatIntensity(int countingMobThreshold, long basicEngagementMillis, float mobDamageHp) {
        this.countingMobThreshold = countingMobThreshold;
        this.basicEngagementMillis = basicEngagementMillis;
        this.mobDamageHp = mobDamageHp;
    }

    /**
     * Counting aggro mobs needed to start combat music immediately.
     *
     * @return mob-count threshold
     */
    public int countingMobThreshold() {
        return countingMobThreshold;
    }

    /**
     * Continuous engagement required for one basic mob.
     *
     * @return milliseconds
     */
    public long basicEngagementMillis() {
        return basicEngagementMillis;
    }

    /**
     * Mob damage within {@link #MOB_DAMAGE_WINDOW_MILLIS} that starts combat music.
     *
     * @return hit points
     */
    public float mobDamageHp() {
        return mobDamageHp;
    }
}
