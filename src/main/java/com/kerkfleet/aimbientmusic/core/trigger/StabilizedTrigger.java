package com.kerkfleet.aimbientmusic.core.trigger;

/**
 * Trigger emitted by {@link ContextStabilizer} after a signal settles.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum StabilizedTrigger {
    BIOME_CHANGE,
    UNDERGROUND_CHANGE,
    ACTIVITY_CHANGE,
    DIMENSION_CHANGE,
    COMBAT_START,
    COMBAT_END,
    BOSS_START,
    BOSS_END,
    STRUCTURE_DISCOVERY
}
