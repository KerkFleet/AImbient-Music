package com.kerkfleet.aimbientmusic.core.trigger;

import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Combat-music threat table selected by {@code combat_intensity}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum CombatIntensity {
    LOW(4, 12_000L, 8.0f),
    NORMAL(3, 10_000L, 6.0f),
    HIGH(2, 8_000L, 4.0f);

    /** Default intensity when the YAML value is missing or invalid. */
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

    /**
     * Parses a YAML or screen value. Matching is case-insensitive.
     *
     * @param raw stored value, may be null
     * @return the matching intensity, or empty when the value is missing or unknown
     */
    public static Optional<CombatIntensity> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = AsciiText.lower(raw.trim());
        for (CombatIntensity intensity : values()) {
            if (intensity.yamlValue().equals(normalized)) {
                return Optional.of(intensity);
            }
        }
        return Optional.empty();
    }

    /**
     * YAML spelling for this intensity.
     *
     * @return lowercase enum name
     */
    public String yamlValue() {
        return AsciiText.lower(name());
    }

    /**
     * Next value in the in-game cycle order.
     *
     * @return the following intensity, wrapping from {@link #HIGH} to {@link #LOW}
     */
    public CombatIntensity next() {
        CombatIntensity[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
