package com.kerkfleet.aimbientmusic.strategy.context;

import com.kerkfleet.aimbientmusic.foundation.gamestate.IGameState;

/**
 * Strategy interface for detecting combat situations from game state.
 * 
 * Combat detection strategies implement the 3-rule combat detection algorithm
 * specified in Algorithm.md, using configurable thresholds for each rule.
 * All combat detection logic is driven by YAML configuration.
 * 
 * From Algorithm.md, the 3-rule combat detection is:
 * - Rule 1: 5+ mobs targeting = IMMEDIATE COMBAT
 * - Rule 2: 3-4 mobs targeting + (weapon out OR damage taken) = COMBAT
 * - Rule 3: 1-2 mobs targeting + multiple damage exchanges = COMBAT
 * 
 * Boss combat is detected separately based on boss proximity.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface ICombatDetectionStrategy extends IContextInterpretationStrategy<CombatDetectionResult> {

    /**
     * Interprets game state to detect combat situations.
     * 
     * Uses the configured 3-rule combat detection algorithm to determine
     * if the player is currently in combat based on mob counts, damage
     * exchanges, equipment, and other factors.
     * 
     * @param gameState game state containing combat-related information
     * @return combat detection result with combat status and details
     */
    @Override
    CombatDetectionResult interpretContext(IGameState gameState);

    /**
     * Checks if Rule 1 combat conditions are met (immediate combat).
     * 
     * Rule 1: 5+ mobs targeting = IMMEDIATE COMBAT
     * 
     * @param gameState game state to check
     * @return true if Rule 1 combat conditions are met
     */
    boolean isRule1Combat(IGameState gameState);

    /**
     * Checks if Rule 2 combat conditions are met.
     * 
     * Rule 2: 3-4 mobs targeting + (weapon out OR damage taken) = COMBAT
     * 
     * @param gameState game state to check
     * @return true if Rule 2 combat conditions are met
     */
    boolean isRule2Combat(IGameState gameState);

    /**
     * Checks if Rule 3 combat conditions are met.
     * 
     * Rule 3: 1-2 mobs targeting + multiple damage exchanges = COMBAT
     * 
     * @param gameState game state to check
     * @return true if Rule 3 combat conditions are met
     */
    boolean isRule3Combat(IGameState gameState);

    /**
     * Checks if boss combat conditions are met.
     * 
     * Boss combat is based solely on vicinity to a boss entity.
     * 
     * @param gameState game state to check
     * @return true if boss combat conditions are met
     */
    boolean isBossCombat(IGameState gameState);

    /**
     * Checks if the player has a weapon equipped.
     * 
     * Used by Rule 2 combat detection to determine if the player
     * is prepared for combat.
     * 
     * @param gameState game state containing equipment information
     * @return true if player has a combat weapon equipped
     */
    boolean hasWeaponEquipped(IGameState gameState);

    /**
     * Checks if the player has taken damage recently.
     * 
     * Used by Rule 2 combat detection to determine if the player
     * is actively taking damage.
     * 
     * @param gameState game state containing damage timing information
     * @return true if player has taken recent damage
     */
    boolean hasRecentDamage(IGameState gameState);

    /**
     * Checks if there have been multiple damage exchanges.
     * 
     * Used by Rule 3 combat detection to determine if the player
     * is engaged in active combat with damage being dealt and received.
     * 
     * @param gameState game state containing damage history
     * @return true if multiple damage exchanges have occurred
     */
    boolean hasMultipleDamageExchanges(IGameState gameState);

    /**
     * Gets the configured threshold for Rule 1 combat (minimum mob count).
     * 
     * @return Rule 1 mob count threshold (default: 5)
     */
    int getRule1MobCountThreshold();

    /**
     * Gets the configured threshold range for Rule 2 combat.
     * 
     * @return array with [min, max] mob count for Rule 2 (default: [3, 4])
     */
    int[] getRule2MobCountRange();

    /**
     * Gets the configured threshold range for Rule 3 combat.
     * 
     * @return array with [min, max] mob count for Rule 3 (default: [1, 2])
     */
    int[] getRule3MobCountRange();

    /**
     * Gets the configured time window for recent damage detection.
     * 
     * @return time window in milliseconds for "recent" damage
     */
    long getRecentDamageTimeWindow();

    /**
     * Gets the configured minimum damage exchanges for Rule 3.
     * 
     * @return minimum number of damage exchanges for Rule 3 combat
     */
    int getMinimumDamageExchanges();

    /**
     * Gets the configured boss proximity radius.
     * 
     * @return maximum distance to boss for boss combat detection
     */
    double getBossProximityRadius();

    /**
     * Checks if combat detection is currently enabled.
     * 
     * @return true if combat detection is enabled via configuration
     */
    boolean isCombatDetectionEnabled();

    /**
     * Gets the combat detection sensitivity level.
     * 
     * This affects how easily combat is detected and can be
     * configured to make combat detection more or less sensitive.
     * 
     * @return sensitivity level (0.0 = least sensitive, 1.0 = most sensitive)
     */
    float getCombatSensitivity();
}
