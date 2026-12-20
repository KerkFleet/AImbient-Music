package com.kerkfleet.aimbientmusic.foundation.gamestate;

import java.util.List;
import java.util.Set;

/**
 * Interface representing raw game state data without interpretation.
 * 
 * This interface captures the basic, unprocessed game state information
 * that can be gathered from the Minecraft client. The data is intentionally
 * kept as raw as possible to allow for flexible interpretation via strategies.
 * 
 * This interface contains no domain-specific logic or interpretation.
 * All values are basic types that can be easily gathered from the game
 * engine without complex processing.
 * 
 * The Processing Layer will use Strategy Layer components to interpret
 * this raw state into meaningful context for music generation.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IGameState {

    // === TEMPORAL DATA ===

    /**
     * Gets the current game time in ticks.
     * Used for time-of-day calculations.
     * 
     * @return game time in ticks (0-23999 for a full day cycle)
     */
    long getGameTime();

    /**
     * Gets the timestamp when this state was gathered.
     * 
     * @return timestamp in milliseconds since epoch
     */
    long getTimestamp();

    // === SPATIAL DATA ===

    /**
     * Gets the player's current Y coordinate.
     * 
     * @return Y-level (-64 to 320 in modern Minecraft)
     */
    int getYLevel();

    /**
     * Gets the player's current X coordinate.
     * 
     * @return X coordinate
     */
    double getXPosition();

    /**
     * Gets the player's current Z coordinate.
     * 
     * @return Z coordinate
     */
    double getZPosition();

    /**
     * Gets the light level at the player's position.
     * 
     * @return light level (0-15)
     */
    int getLightLevel();

    /**
     * Gets sky light at the player's position.
     *
     * @return sky light (0-15)
     */
    default int getSkyLight() {
        return getLightLevel();
    }

    /**
     * Gets the sea level for the current dimension.
     * 
     * @return sea level Y coordinate
     */
    int getSeaLevel();

    /**
     * Gets the minimum build height for the current dimension.
     *
     * @return min build height from the level
     */
    default int getMinBuildHeight() {
        return 0;
    }

    /**
     * Checks if the player's eyes are in water.
     *
     * @return true when eyes are in water
     */
    default boolean isEyesInWater() {
        return false;
    }

    /**
     * Checks if the player position can see the sky.
     * 
     * @return true if sky is visible from current position
     */
    boolean canSeeSky();

    // === BIOME DATA ===

    /**
     * Gets the biome identifier at the player's position.
     * 
     * @return biome resource location (e.g., "minecraft:forest")
     */
    String getBiomeId();

    /**
     * Gets the biome tags for the current biome.
     * 
     * @return set of biome tags (e.g., "minecraft:is_forest", "forge:is_forest")
     */
    Set<String> getBiomeTags();

    /**
     * Gets the biome temperature.
     * 
     * @return biome temperature as float
     */
    float getBiomeTemperature();

    /**
     * Gets biome precipitation at the player's position.
     *
     * @return {@code none}, {@code rain}, {@code snow}, or empty when unknown
     */
    default String getBiomePrecipitation() {
        return "";
    }

    // === DIMENSION DATA ===

    /**
     * Gets the dimension identifier.
     * 
     * @return dimension resource location (e.g., "minecraft:overworld")
     */
    String getDimensionId();

    /**
     * Checks if the current dimension has a ceiling.
     * 
     * @return true if dimension has natural ceiling (like Nether)
     */
    boolean hasCeiling();

    // === WEATHER DATA ===

    /**
     * Checks if it's currently raining.
     * 
     * @return true if raining
     */
    boolean isRaining();

    /**
     * Checks if there's currently a thunderstorm.
     * 
     * @return true if thundering
     */
    boolean isThundering();

    /**
     * Gets the rain level (0.0 to 1.0).
     * 
     * @return rain intensity
     */
    float getRainLevel();

    // === PLAYER DATA ===

    /**
     * Gets the player's current health.
     * 
     * @return current health points
     */
    float getHealth();

    /**
     * Gets the player's maximum health.
     * 
     * @return maximum health points
     */
    float getMaxHealth();

    /**
     * Gets the time since the player last took damage.
     * 
     * @return milliseconds since last damage, or -1 if never damaged
     */
    long getTimeSinceLastDamage();

    /**
     * Gets the time since the player last dealt damage.
     * 
     * @return milliseconds since last damage dealt, or -1 if never dealt damage
     */
    long getTimeSinceLastAttack();

    /**
     * Checks if the player is sneaking.
     * 
     * @return true if sneaking
     */
    boolean isSneaking();

    /**
     * Checks if the player is sprinting.
     * 
     * @return true if sprinting
     */
    boolean isSprinting();

    /**
     * Checks if the player is swimming.
     * 
     * @return true if swimming
     */
    boolean isSwimming();

    /**
     * Checks if the player is flying.
     * 
     * @return true if flying
     */
    boolean isFlying();

    /**
     * Checks if the player is fall-flying with an Elytra.
     *
     * @return true if Elytra flying
     */
    default boolean isElytraFlying() {
        return false;
    }

    /**
     * Checks if the client is paused, including pause-on-lost-focus.
     *
     * @return true if paused
     */
    default boolean isPaused() {
        return false;
    }

    /**
     * Checks if the game window is focused.
     *
     * @return true if focused
     */
    default boolean isWindowFocused() {
        return true;
    }

    /**
     * Checks if the player is riding a vehicle.
     * 
     * @return true if mounted
     */
    boolean isRiding();

    /**
     * Checks if the player is a passenger in a boat.
     *
     * @return true when mounted in a {@code Boat}, including chest boats
     */
    default boolean isSailing() {
        return false;
    }

    /**
     * Checks if a fishing bobber is currently cast.
     *
     * @return true when the player has a live bobber
     */
    default boolean isFishing() {
        return false;
    }

    /**
     * Checks if the player is sleeping.
     *
     * @return true if sleeping
     */
    default boolean isSleeping() {
        return false;
    }

    /**
     * Gets the player's movement speed.
     * 
     * @return movement speed (blocks per tick)
     */
    double getMovementSpeed();

    // === EQUIPMENT DATA ===

    /**
     * Gets the main hand item identifier.
     * 
     * @return item resource location, or null if empty
     */
    String getMainHandItem();

    /**
     * Gets the off hand item identifier.
     * 
     * @return item resource location, or null if empty
     */
    String getOffHandItem();

    /**
     * Gets armor piece identifiers.
     * 
     * @return list of armor item resource locations (helmet, chestplate, leggings,
     *         boots)
     */
    List<String> getArmorItems();

    // === MOB DATA ===

    /**
     * Gets the count of nearby hostile mobs.
     * 
     * @return number of hostile mobs within default detection range
     */
    int getNearbyHostileMobCount();

    /**
     * Gets the count of nearby passive mobs.
     * 
     * @return number of passive mobs within default detection range
     */
    int getNearbyPassiveMobCount();

    /**
     * Gets the count of mobs currently targeting the player.
     * 
     * @return number of mobs with player as target
     */
    int getMobsTargetingPlayer();

    /**
     * Gets identifiers of nearby boss entities.
     * 
     * @return list of boss entity types nearby, empty if none
     */
    List<String> getNearbyBossEntities();

    /**
     * Checks if a boss bar is visible on the client overlay.
     *
     * @return true if a boss bar is visible
     */
    default boolean isBossBarVisible() {
        return false;
    }

    /**
     * Gets the distance to the nearest hostile mob.
     * 
     * @return distance in blocks, or -1 if no hostile mobs nearby
     */
    double getDistanceToNearestHostile();

    // === STRUCTURE DATA ===

    /**
     * Gets nearby structure identifiers.
     * 
     * @return list of structure types nearby (e.g., "minecraft:village")
     */
    List<String> getNearbyStructures();

    /**
     * Checks if structure start data was readable for this scan.
     *
     * @return true when structure sightings can be trusted
     */
    default boolean isStructureDataAvailable() {
        return false;
    }

    /**
     * Gets the distance to the nearest structure.
     * 
     * @return distance in blocks, or -1 if no structures nearby
     */
    double getDistanceToNearestStructure();

    // === UTILITY METHODS ===

    /**
     * Gets a hash code representing the current state.
     * Used for efficient state comparison.
     * 
     * @return state hash
     */
    int getStateHash();

    /**
     * Checks if this state is considered valid and complete.
     * 
     * @return true if state contains valid data
     */
    boolean isValid();

    /**
     * Gets the age of this state in milliseconds.
     * 
     * @return milliseconds since this state was gathered
     */
    default long getAgeMs() {
        return System.currentTimeMillis() - getTimestamp();
    }

    /**
     * Checks if this state is considered fresh (recently gathered).
     * 
     * @param maxAgeMs maximum age in milliseconds to consider fresh
     * @return true if state age is less than maxAgeMs
     */
    default boolean isFresh(long maxAgeMs) {
        return getAgeMs() < maxAgeMs;
    }
}
