package com.kerkfleet.aimbientmusic.domain.models;

/**
 * Interface representing the current game context for music evaluation.
 * 
 * This interface encapsulates all the environmental and player state
 * information needed to make music playback decisions.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IGameContext {

    /**
     * Gets the current biome category.
     * 
     * @return the biome category
     */
    BiomeCategory getBiomeCategory();

    /**
     * Gets the current weather condition.
     * 
     * @return the weather (e.g., "clear", "rain", "storm")
     */
    String getWeather();

    /**
     * Gets the current time of day.
     * 
     * @return time of day (e.g., "day", "night", "dawn", "dusk")
     */
    String getTimeOfDay();

    /**
     * Gets the current dimension.
     * 
     * @return the dimension name (e.g., "overworld", "nether", "end")
     */
    String getDimension();

    /**
     * Checks if the player is underground.
     * 
     * @return true if underground (below sea level or in cave)
     */
    boolean isUnderground();

    /**
     * Gets the player's current activity.
     * 
     * @return the activity (e.g., "exploring", "building", "mining", "idle")
     */
    String getCurrentActivity();

    /**
     * Gets the player's current height band.
     * 
     * @return the height band (e.g., "surface", "underground", "bedrock")
     */
    String getHeightBand();

    /**
     * Gets the nearby structure type, if any.
     * 
     * @return structure name, or null if no structure nearby
     */
    String getNearbyStructure();

    /**
     * Checks if the player is currently in combat.
     * 
     * @return true if in combat
     */
    boolean isInCombat();

    /**
     * Checks if a boss is nearby.
     * 
     * @return true if boss is within detection range
     */
    boolean isNearBoss();

    /**
     * Gets the player's health level category.
     * 
     * @return health level (e.g., "high", "medium", "low", "critical")
     */
    String getHealthLevel();

    /**
     * Player health divided by maximum health.
     *
     * Null when this sample has no numeric health. Critical health is this
     * fraction strictly below the configured percentage. Hysteresis compares
     * it with the enter and exit thresholds.
     *
     * @return health fraction from 0 through 1, or null
     */
    default Double getHealthFraction() {
        return null;
    }

    /**
     * Gets the count of nearby mobs.
     * 
     * @return number of mobs within detection range
     */
    int getNearbyMobCount();

    /**
     * Gets the current light level at player position.
     * 
     * @return light level (0-15)
     */
    int getLightLevel();

    /**
     * Gets a summary of the player's equipment.
     * 
     * @return equipment summary (e.g., "combat", "mining", "exploration")
     */
    String getEquipment();

    /**
     * Checks if the player is mounted on a vehicle.
     * 
     * @return true if riding horse, boat, etc.
     */
    boolean isMounted();

    /**
     * Gets a unique hash representing this context state.
     * Used for efficient context comparison.
     * 
     * @return context hash
     */
    int getContextHash();

    /**
     * Gets the timestamp when this context was gathered.
     * 
     * @return timestamp in milliseconds
     */
    long getTimestamp();
}
